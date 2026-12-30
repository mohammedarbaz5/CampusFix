package com.campusfix;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("campusfix.predict-lite")
record PredictLiteProperties(boolean enabled, int analysisWindowDays, int recurringThreshold,
                             int moderateThreshold, int highThreshold, int criticalThreshold,
                             double trendTolerancePercent) {
    PredictLiteProperties {
        if (analysisWindowDays<1 || analysisWindowDays>366 || recurringThreshold<2 ||
            moderateThreshold<2 || moderateThreshold>=highThreshold || highThreshold>=criticalThreshold ||
            !Double.isFinite(trendTolerancePercent) || trendTolerancePercent<0 || trendTolerancePercent>=100)
            throw new IllegalArgumentException("Check Predict-Lite days, recurrence, ordered risk thresholds and trend tolerance.");
    }

    MaintenanceRisk classify(long count) {
        if (count>=criticalThreshold) return MaintenanceRisk.CRITICAL;
        if (count>=highThreshold) return MaintenanceRisk.HIGH;
        if (count>=moderateThreshold) return MaintenanceRisk.MODERATE;
        return MaintenanceRisk.LOW;
    }
}
