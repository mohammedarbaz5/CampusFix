package com.campusfix;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.event.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Opt-in only. Use the application's guarded datasource after startup. Roll back all fixtures.
@SpringBootTest(properties={"spring.flyway.enabled=false","campus.bootstrap-email=","campus.bootstrap-password=",
    "campus.local-password-policy=true","spring.datasource.url=jdbc:postgresql://localhost:5432/campusfix_db",
    "spring.datasource.username=campusfix_app"})
@AutoConfigureMockMvc(print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@EnabledIfSystemProperty(named="campus.verify",matches="true")
@RecordApplicationEvents
@Transactional
class AccountRequestPostgresTest {
    static final String BASE="/api/v1", ADMIN="/admin/account-requests";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired ApplicationEvents events;

    MockHttpServletRequestBuilder send(String path, Object data) throws Exception {
        return post(BASE+path).contentType("application/json").header("X-CampusFix","1")
            .content(json.writeValueAsBytes(data));
    }

    String login(String email,String password) throws Exception {
        var result=mvc.perform(send("/auth/login",Map.of("email",email,"password",password)))
            .andExpect(status().isOk()).andReturn();
        return "Bearer "+json.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    String fixture(Role role) throws Exception {
        var user=new User(UUID.randomUUID()+"@example.invalid","Review fixture",role);
        String legacy=Tokens.random();
        user.passwordHash=encoder.encode(legacy);
        users.saveAndFlush(user);
        return login(user.email,legacy);
    }

    @Test void approvals() throws Exception {
        String superAdmin=fixture(Role.SUPER_ADMIN), admin=fixture(Role.ADMIN), staff=fixture(Role.STAFF);
        String email=UUID.randomUUID()+"@example.invalid";
        var data=new HashMap<>(Map.of("name","Request fixture","email",email,"designation","Test","reason","Verification",
            "requestedType","ADMIN"));
        data.put("role","ADMIN");
        mvc.perform(send("/account-requests",data)).andExpect(status().isBadRequest());
        data.remove("role");
        mvc.perform(send("/account-requests",data)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.requestedType").value("ADMIN"));
        data.put("email",email.toUpperCase(Locale.ROOT));
        mvc.perform(send("/account-requests",data)).andExpect(status().isConflict());
        UUID id=db.queryForObject("select id from account_requests where email=? and status='PENDING'",UUID.class,email);
        String path=ADMIN+"/"+id;
        var decision=Map.of("role","ADMIN","department","ADMIN_OFFICE");
        mvc.perform(get(BASE+ADMIN)).andExpect(status().isUnauthorized());
        for(String bearer:List.of(admin,staff)) {
            mvc.perform(get(BASE+ADMIN).header("Authorization",bearer)).andExpect(status().isForbidden());
            mvc.perform(send(path+"/approve",decision).header("Authorization",bearer)).andExpect(status().isForbidden());
        }
        mvc.perform(get(BASE+ADMIN).header("Authorization",superAdmin)).andExpect(status().isOk());
        mvc.perform(get(BASE+path).header("Authorization",superAdmin)).andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.requested_type").value("ADMIN")).andExpect(jsonPath("$.assigned_role").isEmpty());
        assertThat(users.findByEmail(email)).isEmpty();
        mvc.perform(send(path+"/approve",Map.of("role","SUPER_ADMIN","department","ADMIN_OFFICE"))
            .header("Authorization",superAdmin)).andExpect(status().isBadRequest());
        mvc.perform(send(path+"/approve",decision).header("Authorization",superAdmin))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"))
            .andExpect(jsonPath("$.delivery_status").value("PENDING")).andExpect(jsonPath("$.token").doesNotExist());
        assertThat(users.findByEmail(email)).isEmpty();
        mvc.perform(send(path+"/cancel",Map.of()).header("Authorization",superAdmin)).andExpect(status().isConflict());
        var activation=events.stream(InvitationController.Activation.class).findFirst().orElseThrow();
        mvc.perform(send("/admin/invitations/"+activation.id()+"/renew",Map.of()).header("Authorization",admin))
            .andExpect(status().isForbidden());
        String password=Tokens.random().substring(0,6);
        var accept=Map.of("token",activation.token(),"password",password);
        mvc.perform(send("/invitations/accept",accept)).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        mvc.perform(send("/invitations/accept",accept)).andExpect(status().isBadRequest());
        var user=users.findByEmail(email).orElseThrow();
        assertThat(user.department).isEqualTo("ADMIN_OFFICE");
        assertThat(encoder.matches(password,user.passwordHash)).isTrue();
        login(email,password);

        String staffEmail=UUID.randomUUID()+"@example.invalid";
        data.put("email",staffEmail);
        data.put("requestedType","STAFF");
        data.put("department","IT_SERVICES");
        data.put("employeeId",UUID.randomUUID().toString());
        mvc.perform(send("/account-requests",data)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.requestedType").value("STAFF")).andExpect(jsonPath("$.status").value("PENDING"));
        UUID staffId=db.queryForObject("""
            select id from account_requests where email=? and requested_type='STAFF'
            and status='PENDING' and assigned_role is null and invitation_id is null
            """,UUID.class,staffEmail);
        String approveStaff=ADMIN+"/"+staffId+"/approve";
        mvc.perform(send(approveStaff,decision).header("Authorization",superAdmin)).andExpect(status().isBadRequest());
        mvc.perform(send(approveStaff,Map.of("role","DEPARTMENT_STAFF","department","IT_SERVICES"))
            .header("Authorization",superAdmin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.assigned_role").value("DEPARTMENT_STAFF"));
        assertThat(users.findByEmail(staffEmail)).isEmpty();
        var staffActivation=events.stream(InvitationController.Activation.class)
            .filter(event -> staffEmail.equals(event.email())).findFirst().orElseThrow();
        mvc.perform(send("/invitations/accept",Map.of("token",staffActivation.token(),"password",password)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("DEPARTMENT_STAFF"));
        login(staffEmail,password);

        for (String action:List.of("reject","cancel")) {
            String target=UUID.randomUUID()+"@example.invalid";
            data.put("email",target);
            if (action.equals("cancel")) {
                // Existing V4 requests have no requested type.
                db.update("insert into account_requests(id,name,email,designation,reason) values (?,?,?,?,?)",
                    UUID.randomUUID(),"Legacy fixture",target,"Test","Verification");
            } else {
                mvc.perform(send("/account-requests",data)).andExpect(status().isCreated());
            }
            UUID other=db.queryForObject("select id from account_requests where email=?",UUID.class,target);
            mvc.perform(send(ADMIN+"/"+other+"/"+action,Map.of("rejectionReason","Verification"))
                .header("Authorization",superAdmin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(action.equals("reject") ? "REJECTED" : "CANCELLED"));
            assertThat(users.findByEmail(target)).isEmpty();
        }
    }

    @Test void student() throws Exception {
        String id=UUID.randomUUID().toString(), email=id+"@example.invalid", secret=Tokens.random();
        var data=new HashMap<>(Map.of("name","Student fixture","email",email,"department","CSE","rollNumber",id));
        for(int n:List.of(5,7)) {
            data.put("password",secret.substring(0,n));
            mvc.perform(send("/auth/register",data)).andExpect(status().isBadRequest());
        }
        String password=secret.substring(0,6);
        data.put("password",password);
        for (String role:List.of("ADMIN","STAFF","SUPER_ADMIN")) {
            data.put("role",role);
            mvc.perform(send("/auth/register",data)).andExpect(status().isForbidden());
        }
        data.remove("role");
        mvc.perform(send("/auth/register",data)).andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("STUDENT"));
        String bearer=login(email,password);
        String changed=secret.substring(6,12);
        mvc.perform(send("/auth/change-password",Map.of("currentPassword",password,"newPassword",changed))
            .header("Authorization",bearer)).andExpect(status().isNoContent());
        mvc.perform(get(BASE+"/auth/me").header("Authorization",bearer)).andExpect(status().isUnauthorized());
        login(email,changed);
        mvc.perform(send("/auth/forgot-password",Map.of("email",email))).andExpect(status().isOk());
        var recovery=events.stream(PasswordService.Recovery.class).findFirst().orElseThrow();
        mvc.perform(send("/auth/reset-password",Map.of("token",recovery.token(),"newPassword",password)))
            .andExpect(status().isOk());
        login(email,password);
    }
}
