package com.campusfix;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class DepartmentCatalog {
    private final JdbcTemplate db;

    DepartmentCatalog(JdbcTemplate db) {
        this.db = db;
    }

    record Choice(String code, String name) {}

    List<Choice> academic() {
        return db.query("""
            select code, display_name from campus_departments
            where kind = 'ACADEMIC' order by display_order
            """, (rs, i) -> new Choice(rs.getString(1), rs.getString(2)));
    }

    String academicName(String value) {
        // Older clients use the original labels. Never rewrite existing profiles.
        String key = switch (value) {
            case "Computer Science Engineering" -> "CSE";
            case "Electronics & Communication Engineering" -> "ECE";
            default -> value;
        };
        return academic().stream()
            .filter(d -> d.code().equals(key) || d.name().equals(key))
            .map(Choice::name).findFirst()
            .orElseThrow(() -> ApiError.bad("Choose a listed academic department."));
    }
}
