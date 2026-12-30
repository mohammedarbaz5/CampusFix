package com.campusfix;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;

@Repository
class ComplaintAnalysisRepository {
    private final NamedParameterJdbcTemplate db;
    ComplaintAnalysisRepository(NamedParameterJdbcTemplate db) { this.db = db; }

    // A similarity warning never excludes a report. Only a trusted link to another stored incident qualifies.
    // Materialize after the indexed range and staff checks to parse the text body once.
    private static final String SOURCE = """
        with records as materialized (
          select id, created_at, department, body::jsonb as doc
          from campus_complaints
          where created_at >= :start and created_at < :end and created_at <= clock_timestamp()
            and (cast(:scope as text) is null or department=:scope)
        ), fields as (
          select id, created_at, coalesce(d.code,'UNASSIGNED') as dept,
                 upper(trim(doc->>'category')) as category, doc->>'status' as status,
                 doc->>'resolved_at' as resolved_at, doc->'timeline' as timeline,
                 coalesce(nullif(trim(loc->>'buildingId'),''),nullif(trim(loc->>'buildingName'),''),nullif(trim(loc->>'building'),'')) as building,
                 coalesce(nullif(trim(loc->>'floorId'),''),nullif(trim(loc->>'floor'),'')) as floor,
                 coalesce(nullif(trim(loc->>'roomId'),''),nullif(trim(loc->>'room'),'')) as room,
                 nullif(trim(loc->>'landmark'),'') as spot
          from records
          cross join lateral (select doc->'location' as loc) l
          left join campus_departments d on d.kind='OPERATIONAL' and d.code=department
          where doc->>'status' <> 'REJECTED' and nullif(trim(doc->>'category'),'') is not null
            and not exists (select 1 from duplicate_reviews r where r.child_id=records.id)
        ), normalized as (
          select *, status in ('RESOLVED','VERIFIED') as resolved,
                 lower(regexp_replace(building,'[[:space:]]+',' ','g')) as b,
                 lower(regexp_replace(floor,'[[:space:]]+',' ','g')) as f,
                 lower(regexp_replace(room,'[[:space:]]+',' ','g')) as r,
                 lower(regexp_replace(spot,'[[:space:]]+',' ','g')) as s
          from fields
        ), incidents as (
          select *, jsonb_build_array(b,f,r,case when r is null and b not in ('canteen','masjid_hall') then s end) as place
          from normalized
          where (cast(:building as text) is null or b=lower(trim(:building)))
            and (cast(:floor as text) is null or f=lower(trim(:floor)))
            and (cast(:room as text) is null or r=lower(trim(:room)))
            and (cast(:category as text) is null or category=upper(trim(:category)))
        ), keyed as (
          select *, encode(sha256(convert_to(jsonb_build_array(place,category)::text,'UTF8')),'hex') as group_id
          from incidents
        )
        """;

    private MapSqlParameterSource params(PredictLiteQuery q, LocalDate start, LocalDate end) {
        return new MapSqlParameterSource()
            .addValue("start",start.atStartOfDay().atOffset(ZoneOffset.UTC))
            .addValue("end",end.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC))
            .addValue("scope",q.staffScope()).addValue("department",q.department())
            .addValue("category",q.category()).addValue("building",q.building())
            .addValue("floor",q.floor()).addValue("room",q.room())
            .addValue("limit",q.size()).addValue("offset",q.offset());
    }

    record Aggregate(String dimension, String key, long current, long previous, long resolved) {}
    List<Aggregate> history(PredictLiteQuery q, String id) {
        var args = params(q,q.previousStart(),q.to()).addValue("fromDate",q.from()).addValue("id",id)
            .addValue("unit",switch(q.bucket()) { case DAILY -> "day"; case WEEKLY -> "week"; case MONTHLY -> "month"; });
        return db.query(SOURCE + """
            , dated as (
              select *, (created_at at time zone 'UTC')::date as day from keyed
              where (cast(:id as text) is null or group_id=:id)
                and (cast(:id as text) is not null or cast(:department as text) is null or dept=:department)
            ), period as (
              select *, day>=:fromDate as recent, date_trunc(:unit, day::timestamp)::date as bucket from dated
            )
            select case when grouping(bucket)=0 then 'bucket' when grouping(dept)=0 then 'department'
                        when grouping(category)=0 then 'category' else 'total' end as dimension,
                   coalesce(bucket::text,dept,category,'') as label,
                   count(*) filter(where recent),count(*) filter(where not recent),
                   count(*) filter(where recent and resolved)
            from period group by grouping sets ((),(bucket),(dept),(category))
            """, args, (rs,i)->new Aggregate(rs.getString(1),rs.getString(2),rs.getLong(3),rs.getLong(4),rs.getLong(5)));
    }

    record Frequency(String location, String category, long complaintCount) {}
    List<Frequency> frequency(PredictLiteQuery q) {
        String key = switch(q.level()) {
            case BUILDING -> "b";
            case FLOOR -> "b,f";
            case ROOM -> "b,f,r";
            case SPECIFIC -> "b,f,r,s";
        };
        return db.query(SOURCE + """
            select min(building),min(floor),min(room),min(spot),category,count(*) as frequency
            from keyed where b is not null and (cast(:department as text) is null or dept=:department)
            group by %s,category order by frequency desc,%s,category limit :limit offset :offset
            """.formatted(key,key),params(q,q.from(),q.to()), (rs,i) -> {
                String site = rs.getString(1), floor = rs.getString(2), room = rs.getString(3);
                String label = switch(q.level()) {
                    case BUILDING -> ComplaintLocation.display(site,null,null,null);
                    case FLOOR -> ComplaintLocation.display(site,floor,null,null);
                    case ROOM -> ComplaintLocation.display(site,floor,room,null);
                    case SPECIFIC -> ComplaintLocation.display(site,floor,room,rs.getString(4));
                };
                return new Frequency(label,rs.getString(5),rs.getLong(6));
            });
    }

    record Group(String id, String place, String location, String category, String department,
                 long count, long resolved, Instant first, Instant latest, String latestId,
                 String fingerprint, String reviewStatus, String reviewedVersion, String reason, Instant reviewedAt,
                 String observedRisk, boolean observedRecurring) {}

    List<Group> groups(PredictLiteQuery q, String id) {
        var args = params(q,q.riskStart(),q.today()).addValue("id",id);
        return db.query(SOURCE + """
            , grouped as (
              select group_id, place::text as place_key, category,
                min(building) as site,min(floor) as floor_label,min(room) as room_label,
                min(spot) filter(where r is null and b not in ('canteen','masjid_hall')) as spot_label,
                count(*) as n, count(*) filter(where resolved) as completed,
                min(created_at) as first_at, max(created_at) as latest_at,
                (array_agg(id order by created_at desc,id desc))[1] as latest_id,
                coalesce((array_agg(dept order by created_at desc,id desc)
                    filter(where dept<>'UNASSIGNED'))[1],'UNASSIGNED') as responsible,
                encode(sha256(convert_to(string_agg(id,',' order by id),'UTF8')),'hex') as fingerprint
              from keyed where b is not null and (cast(:id as text) is null or group_id=:id)
              group by group_id,place,category
            )
            select g.*,p.review_status,p.review_version,p.observed_risk,p.observed_recurring,
                   case when cast(:scope as text) is null then p.reason end as reason,
                   case when cast(:scope as text) is null then p.reviewed_at end as reviewed_at
            from grouped g left join predict_lite_state p on g.group_id=p.group_id
            where cast(:department as text) is null or responsible=:department
            """,args,(rs,i)->new Group(rs.getString("group_id"),rs.getString("place_key"),
                ComplaintLocation.display(rs.getString("site"),rs.getString("floor_label"),
                    rs.getString("room_label"),rs.getString("spot_label")),
                rs.getString("category"),rs.getString("responsible"),rs.getLong("n"),rs.getLong("completed"),
                rs.getTimestamp("first_at").toInstant(),rs.getTimestamp("latest_at").toInstant(),
                rs.getString("latest_id"),rs.getString("fingerprint"),rs.getString("review_status"),
                rs.getString("review_version"),rs.getString("reason"),
                rs.getTimestamp("reviewed_at")==null?null:rs.getTimestamp("reviewed_at").toInstant(),
                rs.getString("observed_risk"),rs.getBoolean("observed_recurring")));
    }

    record Incident(String id, Instant createdAt, String status, String resolvedAt, String department,
                    List<String> resolutions) {}
    List<Incident> incidents(PredictLiteQuery q, String id) {
        return db.query(SOURCE + """
            select id,created_at,status,resolved_at,dept,
              array(select item->>'at' from jsonb_array_elements(timeline) item
                    where item->>'status'='RESOLVED' and item->>'at' is not null)
            from keyed where group_id=:id order by created_at desc,id desc limit :limit offset :offset
            """,params(q,q.riskStart(),q.today()).addValue("id",id),
            (rs,i)->new Incident(rs.getString(1),rs.getTimestamp(2).toInstant(),rs.getString(3),rs.getString(4),
                rs.getString(5),Arrays.asList((String[])rs.getArray(6).getArray())));
    }

    List<String> departments() {
        return db.query("select code from campus_departments where kind='OPERATIONAL' order by display_order",
            (rs,i)->rs.getString(1));
    }
}
