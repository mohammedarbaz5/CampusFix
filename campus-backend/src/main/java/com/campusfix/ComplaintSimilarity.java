package com.campusfix;

import com.fasterxml.jackson.databind.*;
import java.time.*;
import java.util.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.context.ApplicationEventPublisher;

@Component
@EnableConfigurationProperties(DuplicateRules.class)
class ComplaintSimilarity {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final DuplicateRules rules;
    private final AiSimilarityClient ai;
    private final ApplicationEventPublisher events;
    ComplaintSimilarity(JdbcTemplate db,ObjectMapper json,DuplicateRules rules,AiSimilarityClient ai,ApplicationEventPublisher events) {
        this.db=db; this.json=json; this.rules=rules; this.ai=ai; this.events=events;
    }
    record Signal(String type,String complaintId) {}
    record Photo(String exact,String perceptual) {}
    record Candidate(String id,UUID reporter,JsonNode doc,Instant created,long count,boolean supported,List<Photo> photos) {}
    record Summary(String id,String title,String category,String location,String status,Instant created,String updated,
                   String resolved,long supporters,boolean supported,boolean own) {}
    record Match(Summary complaint,DuplicateRules.Score evidence) {}
    record Result(List<Match> matches,String mode,boolean degraded) {}
    record Batch(Map<String,Double> values,String mode) {}
    record Access(UUID student,String complaint) {}
    private final Map<Access,Instant> access=Collections.synchronizedMap(new LinkedHashMap<>() {
        protected boolean removeEldestEntry(Map.Entry<Access,Instant> e) { return size()>4096; }
    });
    boolean eligible(UUID user,String id) {
        return access.getOrDefault(new Access(user,id),Instant.EPOCH).isAfter(Instant.now());
    }
    JsonNode parse(String s) {
        try {return json.readTree(s);} catch(Exception e){throw new IllegalStateException("Invalid complaint data",e);}
    }
    static String safe(String text) {
        return text.replaceAll("(?i)\\S+@\\S+|https?://\\S+|\\+?\\d[\\d ()-]{6,}\\d|\\b(?:roll|phone|mobile|student id)\\s*(?:no)?[.:# -]*[\\w-]+","[private]");
    }
    private static String publicText(JsonNode doc,String text) {
        String name=doc.path("reported_by_name").asText("").strip();
        if(!name.isBlank()) text=text.replaceAll("(?iu)"+java.util.regex.Pattern.quote(name),"[private]");
        return safe(text);
    }
    static Summary summary(String id,UUID reporter,JsonNode d,Instant created,long count,boolean supported,UUID actor) {
        return new Summary(id,publicText(d,d.path("title").asText()),publicText(d,d.path("category").asText()),
            publicText(d,ComplaintLocation.display(d.path("location"))),d.path("status").asText(),created,
            d.path("updated_at").asText(null),d.path("resolved_at").asText(null),count,supported,actor.equals(reporter));
    }
    static boolean active(String status) {
        return Set.of("SUBMITTED","UNDER_REVIEW","ASSIGNED","IN_PROGRESS","REOPENED").contains(status);
    }
    private List<Candidate> candidates(ComplaintLocation l,String category,UUID user) {
        String spot=ComplaintLocation.isBlock(l.buildingId()) || l.landmark()==null?null:l.landmark().replaceAll("\\s+"," ");
        return db.query("""
            with selected as materialized (
              select id,reporter,body::jsonb doc,created_at from campus_complaints c
              where body::jsonb->'location'->>'buildingId'=? and upper(trim(body::jsonb->>'category'))=upper(trim(?))
                and body::jsonb->>'status' in ('SUBMITTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS','REOPENED')
                and body::jsonb->'location'->>'floorId' is not distinct from cast(? as text)
                and upper(trim(body::jsonb->'location'->>'room')) is not distinct from cast(? as text)
                and not exists(select 1 from duplicate_reviews r where r.child_id=c.id)
                and (cast(? as text) is null or body::jsonb->'location'->>'landmark' is null
                    or lower(regexp_replace(trim(body::jsonb->'location'->>'landmark'),'[[:space:]]+',' ','g'))=lower(?))
                and created_at<=clock_timestamp()
              order by (created_at>=now()-make_interval(days=>?)) desc,created_at desc,id limit ?
            )
            select s.*, (select count(*) from effective_support where complaint_id=s.id) supporters,
              exists(select 1 from effective_support where complaint_id=s.id and student_id=?) supported,
              (select json_agg(json_build_array(original_sha256,difference_hash)) from campus_evidence where complaint_id=s.id) photos
            from selected s
            """,(rs,n)->{
                var photos=new ArrayList<Photo>();
                if(rs.getString("photos")!=null) for(var p:parse(rs.getString("photos")))
                    photos.add(new Photo(p.path(0).asText(null),p.path(1).asText(null)));
                return new Candidate(rs.getString("id"),rs.getObject("reporter",UUID.class),parse(rs.getString("doc")),
                    rs.getTimestamp("created_at").toInstant(),rs.getLong("supporters"),rs.getBoolean("supported"),photos);
            },l.buildingId(),category,l.floorId(),l.room(),spot,spot,rules.days(),rules.candidates(),user);
    }
    // Called before opening the creation transaction. New concurrent arrivals get the local fallback.
    Batch prepare(ComplaintController.Report report,UUID user) {
        var l=ComplaintLocation.validate(report.location());
        var list=candidates(l,report.category(),user);
        if(list.isEmpty()) return new Batch(Map.of(),"NO_CANDIDATES");
        var response=ai.request("batch",Map.of("query",AiSimilarityClient.excerpt(report.title()+" "+report.description()),
            "candidates",list.stream().map(c->AiSimilarityClient.excerpt(publicText(c.doc,c.doc.path("title").asText()+" "+c.doc.path("description").asText()))).toList()));
        var scores=response.path("scores");
        var values=new HashMap<String,Double>();
        if(scores.isArray() && scores.size()==list.size()) for(int i=0;i<list.size();i++) {
            double v=scores.path(i).asDouble(Double.NaN);
            if(v>=-1 && v<=1) values.put(list.get(i).id,v);
        }
        return new Batch(values,values.isEmpty()?"BASIC":"MiniLM-L6-v2");
    }
    static Double image(List<Photo> left,List<Photo> right) {
        Double best=null;
        for(var a:left) for(var b:right) {
            if(a.exact!=null && a.exact.equals(b.exact)) return 1.;
            if(a.perceptual!=null && b.perceptual!=null) {
                int distance=Long.bitCount(Long.parseUnsignedLong(a.perceptual,16)^Long.parseUnsignedLong(b.perceptual,16));
                best=Math.max(best==null?0:best,Math.min(.99,1.-distance/64.));
            }
        }
        return best;
    }
    static Set<String> labels(JsonNode analysis) {
        var labels=new HashSet<String>();
        if(analysis==null || Set.of("POOR","LOW","BLURRY").contains(analysis.at("/image_quality/quality_status").asText(analysis.path("qualityStatus").asText("")))) return labels;
        for(String field:List.of("/object_detection/detections","/damage_analysis/indicators"))
            for(var item:analysis.at(field)) if(item.hasNonNull("label")) labels.add(item.get("label").asText());
        return labels;
    }
    Result check(ComplaintController.Report report,UUID user,Batch batch,boolean preview) {
        var l=ComplaintLocation.validate(report.location());
        var photos=new ArrayList<Photo>();
        if(report.evidence()!=null) for(UUID id:report.evidence())
            photos.add(db.query("select original_sha256,difference_hash from campus_evidence where id=? and owner_id=? and complaint_id is null",
                (rs,n)->new Photo(rs.getString(1),rs.getString(2)),id,user).stream().findFirst().orElseThrow(ApiError::denied));
        var matches=new ArrayList<Match>();
        boolean degraded=false;
        for(var c:candidates(l,report.category(),user)) {
            var d=c.doc;
            var semantic=batch.values.get(c.id);
            var visual=image(photos,c.photos);
            boolean shared=!Collections.disjoint(labels(report.aiAnalysis()),labels(d.path("ai_analysis")));
            if(semantic==null || (!photos.isEmpty() && !c.photos.isEmpty() && visual==null)) degraded=true;
            var score=rules.score(report.title(),report.description(),d.path("title").asText(),d.path("description").asText(),
                semantic,visual,Duration.between(c.created,Instant.now()).toDays(),ComplaintLocation.isBlock(l.buildingId()),shared);
            if(score!=null) matches.add(new Match(summary(c.id,c.reporter,d,c.created,c.count,c.supported,user),score));
        }
        matches.sort(Comparator.comparingInt((Match m)->m.evidence.score()).reversed()
            .thenComparing(m->m.complaint.created,Comparator.reverseOrder()));
        var top=matches.stream().limit(rules.suggestions()).toList();
        if(preview) for(var m:top) access.put(new Access(user,m.complaint.id),Instant.now().plusSeconds(900));
        return new Result(top,batch.mode+(degraded?"_DEGRADED":""),degraded);
    }
    void record(String id,Result result,String explanation) {
        for(var m:result.matches) {
            db.update("""
              insert into duplicate_reviews(id,original_id,incoming_id,score,reasons,analysis_mode,explanation)
              values(?,?,?,?,cast(? as jsonb),?,?) on conflict do nothing
              """,UUID.randomUUID(),m.complaint.id,id,m.evidence.score(),json.valueToTree(m.evidence.reasons()).toString(),
              result.mode,explanation);
            events.publishEvent(new Signal("POTENTIAL_DUPLICATE",id));
        }
    }
    void repeated(String id){events.publishEvent(new Signal("REPEATED_SUBMISSION",id));}
}
