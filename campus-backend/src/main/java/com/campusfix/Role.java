package com.campusfix;

public enum Role {
    STUDENT, STAFF, MAINTENANCE_STAFF, DEPARTMENT_STAFF, ADMIN, SUPER_ADMIN;

    public boolean admin() {
        return this == ADMIN || this == SUPER_ADMIN;
    }

    public boolean staff() {
        return this == STAFF || this == MAINTENANCE_STAFF || this == DEPARTMENT_STAFF;
    }
}
