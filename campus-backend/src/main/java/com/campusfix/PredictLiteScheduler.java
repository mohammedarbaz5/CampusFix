package com.campusfix;

import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class PredictLiteScheduler {
    record MaintenanceEvent(String type, String groupId, MaintenanceRisk risk) {}
    private final PredictLiteProperties policy;
    private final ComplaintAnalysisRepository reports;
    private final JdbcTemplate db;
    private final PortalEvents notifications;
    private final ApplicationEventPublisher events;

    PredictLiteScheduler(PredictLiteProperties policy, ComplaintAnalysisRepository reports, JdbcTemplate db,
                         PortalEvents notifications, ApplicationEventPublisher events) {
        this.policy=policy;
        this.reports=reports;
        this.db=db;
        this.notifications=notifications;
        this.events=events;
    }

    @Scheduled(cron="${campusfix.predict-lite.cron}",zone="UTC")
    @Transactional
    public void scan() {
        if (!policy.enabled()) return;
        // Serialize scans and state changes. Read-only dashboard requests can continue.
        db.execute("lock table predict_lite_state in share row exclusive mode");
        var q=PredictLiteQuery.parse(Map.of(),policy.analysisWindowDays(),null);
        var current=new HashSet<String>();
        for (var group:reports.groups(q,null)) {
            var risk=policy.classify(group.count());
            boolean recurring=group.count()>=policy.recurringThreshold();
            if (!recurring && !risk.hotspot()) continue;
            current.add(group.id());
            var prior=group.observedRisk()==null ? null : MaintenanceRisk.valueOf(group.observedRisk());
            if (prior==risk && recurring==group.observedRecurring()) continue;
            db.update("""
                insert into predict_lite_state(group_id,observed_risk,observed_recurring,observed_at)
                values(?,?,?,now()) on conflict(group_id) do update set observed_risk=excluded.observed_risk,
                observed_recurring=excluded.observed_recurring, observed_at=now()
                """,group.id(),risk.name(),recurring);
            if (recurring && !group.observedRecurring())
                events.publishEvent(new MaintenanceEvent("RECURRING_ISSUE",group.id(),risk));
            if (prior!=null && risk.compareTo(prior)>0)
                events.publishEvent(new MaintenanceEvent("RISK_INCREASED",group.id(),risk));
            if (risk.hotspot() && (prior==null || risk.compareTo(prior)>0)) {
                if (prior==null || !prior.hotspot())
                    events.publishEvent(new MaintenanceEvent("HOTSPOT_IDENTIFIED",group.id(),risk));
                if (risk==MaintenanceRisk.CRITICAL)
                    events.publishEvent(new MaintenanceEvent("CRITICAL_RECOMMENDATION",group.id(),risk));
                notifications.hotspot(group.latestId(),risk,
                    group.location()+" · "+group.category()+" · "+group.count()+" reports in "+q.riskDays()+" days. "+risk.action+".");
            }
        }
        // A group may have aged out entirely. Let a later recurrence trigger a new alert.
        for (String id:db.queryForList("select group_id from predict_lite_state where observed_risk is not null",String.class))
            if (!current.contains(id))
                db.update("update predict_lite_state set observed_risk=null,observed_recurring=false,observed_at=now() where group_id=?",id);
    }
}
