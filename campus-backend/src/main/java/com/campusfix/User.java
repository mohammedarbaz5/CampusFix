package com.campusfix;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "campus_users")
public class User {
    @Id UUID id = UUID.randomUUID();
    @Column(nullable=false, unique=true, length=254) String email;
    @JsonIgnore @Column(length=100) String passwordHash;
    @JsonIgnore @Column(unique=true) String googleSubject;
    @Column(nullable=false, length=120) String name;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=32) Role role;
    @Column(nullable=false) boolean active = true;
    @Column(length=120) String department;
    @Column(unique=true, length=64) String rollNumber;
    @Column(unique=true, length=64) String employeeId;
    @Column(length=120) String designation;
    @Column(length=120) String program;
    @Column(length=40) String academicYear;
    @Column(length=40) String section;
    @Column(length=40) String semester;
    @Column(length=32) String phone;
    @Column(nullable=false) Instant createdAt = Instant.now();

    protected User() {}

    User(String email, String name, Role role) {
        this.email = email;
        this.name = name.strip();
        this.role = role;
    }
}
