package com.campusfix;

enum MaintenanceRisk {
    LOW("Routine monitoring"),
    MODERATE("Schedule an inspection"),
    HIGH("Recommend preventive maintenance"),
    CRITICAL("Prioritize investigation by the responsible maintenance department");

    final String action;
    MaintenanceRisk(String action) { this.action=action; }
    boolean hotspot() { return this==HIGH || this==CRITICAL; }
}
