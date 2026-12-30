package com.campusfix;

import com.campusfix.ComplaintAnalysisRepository.*;
import java.time.*;
import java.util.*;
import java.util.stream.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
@EnableConfigurationProperties(PredictLiteProperties.class)
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
class PredictLiteService {
    private final ComplaintAnalysisRepository reports;
    private final PredictLiteProperties policy;
    private final JdbcTemplate db;
    private final AuditLog audit;

    PredictLiteService(ComplaintAnalysisRepository reports, PredictLiteProperties policy, JdbcTemplate db, AuditLog audit) {
        this.reports=reports;
        this.policy=policy;
        this.db=db;
        this.audit=audit;
    }

    PredictLiteQuery query(User actor, Map<String,String> params, String... extras) {
        if (!policy.enabled()) throw ApiError.missing();
        String scope=null;
        if (!actor.role.admin()) {
            if (!actor.role.staff() || actor.department==null || !reports.departments().contains(actor.department))
                throw ApiError.denied();
            scope=actor.department;
        }
        var q=PredictLiteQuery.parse(params,policy.analysisWindowDays(),scope,extras);
        if (q.department()!=null && !"UNASSIGNED".equals(q.department()) && !reports.departments().contains(q.department()))
            throw ApiError.bad("Choose a maintenance department.");
        return q;
    }

    record Summary(long recurringIssues, long highRiskLocations, long hotspots, long recommendedInspections,
                   Map<MaintenanceRisk,Long> distribution) {}
    record Department(String department, long total, long resolved, long unresolved,
                      long highLocations, long criticalLocations, Summary risk, ComplaintTrend trend) {}
    record Category(String category, long complaintCount) {}
    record Overview(Instant updatedAt, LocalDate from, LocalDate to, LocalDate riskFrom, LocalDate riskTo,
                    int riskDays, int recurringThreshold, String staffScope, Summary summary, ComplaintTrend.Series trend,
                    List<Department> departments, List<Category> categories) {}
    record Page<T>(List<T> items, int page, int size, long total) {}
    record Detail(PreventiveRecommendation issue, ComplaintTrend.Series trend, Page<Incident> history) {}

    private Summary summary(List<Group> groups) {
        var distribution=new EnumMap<MaintenanceRisk,Long>(MaintenanceRisk.class);
        for (var level:MaintenanceRisk.values()) distribution.put(level,0L);
        long recurring=0,hotspots=0,active=0;
        var places=new HashSet<String>();
        for (var group:groups) {
            var issue=PreventiveRecommendation.assess(group,policy);
            distribution.merge(issue.riskLevel(),1L,Long::sum);
            if (issue.recurring()) recurring++;
            if (issue.riskLevel().hotspot()) { hotspots++; places.add(group.place()); }
            if (issue.active()) active++;
        }
        return new Summary(recurring,places.size(),hotspots,active,distribution);
    }

    private long locations(List<Group> groups, MaintenanceRisk level) {
        return groups.stream().filter(g->policy.classify(g.count())==level).map(Group::place).distinct().count();
    }

    private List<Department> byDepartment(PredictLiteQuery q, List<Aggregate> history, List<Group> groups) {
        var totals=history.stream().filter(a->a.dimension().equals("department"))
            .collect(Collectors.toMap(Aggregate::key,a->a));
        var assignments=groups.stream().collect(Collectors.groupingBy(Group::department));
        var codes=new ArrayList<>(reports.departments());
        if (totals.containsKey("UNASSIGNED") || assignments.containsKey("UNASSIGNED") || "UNASSIGNED".equals(q.department()))
            codes.add("UNASSIGNED");
        var result=new ArrayList<Department>();
        for (String code:codes) {
            if (q.staffScope()!=null && !code.equals(q.staffScope()) || q.department()!=null && !code.equals(q.department())) continue;
            var counts=totals.getOrDefault(code,new Aggregate("department",code,0,0,0));
            var assigned=assignments.getOrDefault(code,List.of());
            result.add(new Department(code,counts.current(),counts.resolved(),counts.current()-counts.resolved(),
                locations(assigned,MaintenanceRisk.HIGH),locations(assigned,MaintenanceRisk.CRITICAL),summary(assigned),
                ComplaintTrend.compare(counts.current(),counts.previous(),policy.trendTolerancePercent())));
        }
        return result;
    }

    Overview overview(PredictLiteQuery q) {
        var history=reports.history(q,null);
        var groups=reports.groups(q,null);
        var categories=history.stream().filter(a->a.dimension().equals("category") && a.current()>0)
            .map(a->new Category(a.key(),a.current()))
            .sorted(Comparator.comparingLong(Category::complaintCount).reversed().thenComparing(Category::category)).toList();
        return new Overview(Instant.now(),q.from(),q.to(),q.riskStart(),q.today(),q.riskDays(),policy.recurringThreshold(),
            q.staffScope(),summary(groups),ComplaintTrend.series(q,history,policy.trendTolerancePercent()),
            byDepartment(q,history,groups),categories);
    }

    ComplaintTrend.Series trends(PredictLiteQuery q) {
        return ComplaintTrend.series(q,reports.history(q,null),policy.trendTolerancePercent());
    }

    List<Department> departments(PredictLiteQuery q) {
        return byDepartment(q,reports.history(q,null),reports.groups(q,null));
    }

    List<Frequency> frequency(PredictLiteQuery q) { return reports.frequency(q); }

    Page<PreventiveRecommendation> list(PredictLiteQuery q, String section) {
        Comparator<PreventiveRecommendation> rank=switch(q.sort()) {
            case "latest" -> Comparator.comparing(PreventiveRecommendation::latestComplaint).reversed();
            case "location" -> Comparator.comparing(PreventiveRecommendation::location,String.CASE_INSENSITIVE_ORDER);
            case "count" -> Comparator.comparingLong(PreventiveRecommendation::complaintCount).reversed();
            default -> Comparator.comparing(PreventiveRecommendation::riskLevel)
                .thenComparingLong(PreventiveRecommendation::complaintCount)
                .thenComparing(PreventiveRecommendation::latestComplaint).reversed();
        };
        var rows=reports.groups(q,null).stream().map(g->PreventiveRecommendation.assess(g,policy))
            .filter(r->switch(section) {
                case "hotspots" -> r.riskLevel().hotspot();
                case "recurring-issues" -> r.recurring();
                default -> true;
            })
            .filter(r->q.risk()==null || q.risk().equals(r.riskLevel().name()))
            .filter(r->(r.location()+" "+r.category()+" "+r.department()).toLowerCase(Locale.ROOT)
                .replace('_',' ').contains(q.search().replace('_',' ')))
            .sorted(rank.thenComparing(PreventiveRecommendation::id)).toList();
        return new Page<>(rows.stream().skip(q.offset()).limit(q.size()).toList(),q.page(),q.size(),rows.size());
    }

    private PreventiveRecommendation issue(PredictLiteQuery q,String id) {
        if (!id.matches("[a-f0-9]{64}")) throw ApiError.bad("Invalid group identifier.");
        var group=reports.groups(q,id).stream().findFirst().orElseThrow(ApiError::missing);
        return PreventiveRecommendation.assess(group,policy);
    }

    Detail detail(PredictLiteQuery q,String id,boolean hotspot) {
        var issue=issue(q,id);
        if (hotspot && !issue.riskLevel().hotspot()) throw ApiError.missing();
        return new Detail(issue,ComplaintTrend.series(q,reports.history(q,id),policy.trendTolerancePercent()),
            new Page<>(reports.incidents(q,id),q.page(),q.size(),issue.complaintCount()));
    }

    @Transactional
    public PreventiveRecommendation review(User actor, String id, String version, String status, String reason) {
        if (!actor.role.admin()) throw ApiError.denied();
        var q=query(actor,Map.of());
        if ("DISMISSED".equals(status) && (reason==null || reason.isBlank()))
            throw ApiError.bad("Give a dismissal reason.");
        if (!"DISMISSED".equals(status) && reason!=null) throw ApiError.bad("Only a dismissal takes a reason.");
        var current=issue(q,id);
        if (!current.version().equals(version)) throw conflict();
        db.update("insert into predict_lite_state(group_id) values (?) on conflict do nothing",id);
        db.queryForObject("select group_id from predict_lite_state where group_id=? for update",String.class,id);
        current=issue(q,id);
        if (!current.version().equals(version) || !Set.of("OPEN","ACKNOWLEDGED").contains(current.reviewStatus()))
            throw conflict();
        if (current.reviewStatus().equals(status)) return current;
        db.update("""
            update predict_lite_state set review_status=?,review_version=?,reviewed_by=?,reviewed_at=now(),reason=?
            where group_id=?
            """,status,version,actor.id,reason==null?null:reason.strip(),id);
        audit.write(actor,"PREDICT_LITE_"+status,null,"Group "+id+" at "+current.riskLevel());
        return issue(q,id);
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,"Conditions or review changed. Refresh and review the latest information.");
    }
}
