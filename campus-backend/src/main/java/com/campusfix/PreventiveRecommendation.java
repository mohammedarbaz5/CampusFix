package com.campusfix;

import java.time.Instant;
import java.util.Locale;
import com.campusfix.ComplaintAnalysisRepository.Group;

record PreventiveRecommendation(String id, String location, String category, String department,
        long complaintCount, long resolvedCount, long unresolvedCount, Instant firstComplaint,
        Instant latestComplaint, int analysisWindowDays, boolean recurring, MaintenanceRisk riskLevel,
        String riskExplanation, String action, String recommendation, String version, String reviewStatus,
        String reason, Instant reviewedAt) {

    static PreventiveRecommendation assess(Group g, PredictLiteProperties policy) {
        var risk=policy.classify(g.count());
        int days=policy.analysisWindowDays();
        String version=g.fingerprint()+"-"+g.resolved()+"-"+risk+"-"+g.department()+"-"+days;
        boolean reviewed=version.equals(g.reviewedVersion());
        String explanation="%s recorded %d %s %s in %d days. %d resolved and %d open. Maintenance priority is %s."
            .formatted(g.location(),g.count(),g.category().toLowerCase(Locale.ROOT).replace('_',' '),
                g.count()==1?"complaint":"complaints",days,g.resolved(),g.count()-g.resolved(),risk.name().toLowerCase(Locale.ROOT));
        String advice=risk.action+".";
        if (risk!=MaintenanceRisk.LOW) {
            if ("UNASSIGNED".equals(g.department())) advice+=" Route the issue to a maintenance department.";
            advice+=" "+inspection(g.category());
            if (g.resolved()>0) advice+=" Review previous repairs for recurring faults.";
            if (g.resolved()<g.count()) advice+=" Coordinate with open work orders.";
        }
        return new PreventiveRecommendation(g.id(),g.location(),g.category(),g.department(),g.count(),g.resolved(),
            g.count()-g.resolved(),g.first(),g.latest(),days,g.count()>=policy.recurringThreshold(),risk,explanation,
            risk.action,advice,version,reviewed?g.reviewStatus():"OPEN",reviewed?g.reason():null,reviewed?g.reviewedAt():null);
    }

    boolean active() {
        return riskLevel!=MaintenanceRisk.LOW && ("OPEN".equals(reviewStatus) || "ACKNOWLEDGED".equals(reviewStatus));
    }

    private static String inspection(String category) {
        return switch(category) {
            case "ELECTRICAL" -> "Inspect electrical equipment and connections.";
            case "PLUMBING" -> "Inspect affected fixtures for recurring plumbing faults.";
            case "CIVIL" -> "Conduct an infrastructure inspection of the affected area.";
            case "FURNITURE" -> "Evaluate affected furniture for repair or replacement.";
            case "IT_NETWORK" -> "Investigate network and equipment faults.";
            case "CLEANLINESS" -> "Review cleaning schedules and recurring sanitation issues.";
            case "HVAC" -> "Inspect ventilation, filters and temperature controls.";
            case "SAFETY" -> "Arrange a site inspection with the campus safety team.";
            default -> "Schedule a preventive maintenance inspection.";
        };
    }
}
