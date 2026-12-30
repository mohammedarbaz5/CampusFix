package com.campusfix;

import com.fasterxml.jackson.databind.*;
import jakarta.servlet.http.Cookie;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    // This suite writes synthetic accounts. Never point it at a developer's PostgreSQL database.
    "spring.datasource.url=jdbc:h2:mem:campus;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.hikari.connection-init-sql=",
    "campus.local-password-policy=false", "campus.frontend=http://localhost:5173", "campus.secure=true", "campus.google-id=",
    "campus.bootstrap-email=", "campus.bootstrap-password="
})
@AutoConfigureMockMvc
class AuthIntegrationTest {
    static final String BASE = "/api/v1";
    static final String AUTH = BASE + "/auth";
    static final String PASS = Tokens.random();

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("campus.jwt-secret", () -> Base64.getEncoder().encodeToString(Tokens.random().getBytes()));
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired AuthService auth;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    @MockBean JavaMailSender mail;

    record Login(String access, Cookie cookie, String id, String email) {}

    MockHttpServletRequestBuilder send(String url, Object payload) throws Exception {
        return post(url).header("X-CampusFix","1").contentType("application/json")
            .content(json.writeValueAsBytes(payload));
    }

    ResultActions call(MockHttpServletRequestBuilder req, Login user) throws Exception {
        return mvc.perform(req.header("Authorization","Bearer " + user.access()).header("X-CampusFix","1"));
    }

    Login session(ResultActions response) throws Exception {
        var result = response.andExpect(status().isOk()).andExpect(cookie().httpOnly("campus_refresh",true))
            .andExpect(cookie().secure("campus_refresh",true)).andExpect(jsonPath("$.user.passwordHash").doesNotExist())
            .andReturn().getResponse();
        var body = json.readTree(result.getContentAsString());
        return new Login(body.path("accessToken").asText(),result.getCookie("campus_refresh"),
            body.at("/user/id").asText(),body.at("/user/email").asText());
    }

    Login register(String role) throws Exception {
        var id = UUID.randomUUID().toString();
        String email = id+"@example.edu";
        if (role.equals("STUDENT")) {
            return session(mvc.perform(send(AUTH+"/register", Map.of("name","Test User","email",email,
                "password",PASS,"rollNumber",id,"department","IT"))));
        }
        var fixture = new User(email, "Test User", Role.valueOf(role));
        fixture.passwordHash = encoder.encode(PASS);
        fixture.department = "IT";
        users.saveAndFlush(fixture);
        return session(mvc.perform(send(AUTH+"/login", Map.of("email",email,"password",PASS))));
    }

    @Test
    void authenticatesAndRotatesOnlyOnce() throws Exception {
        var first = register("STUDENT");
        var stored = users.findByEmail(first.email()).orElseThrow();
        assertThat(stored.passwordHash).startsWith("$2").doesNotContain(PASS);
        var login = session(mvc.perform(send(AUTH+"/login",Map.of("email",first.email().toUpperCase(),"password",PASS))));
        call(get(AUTH+"/me"),login).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STUDENT"));
        mvc.perform(get(AUTH+"/me").header("Authorization","Bearer bad.token")).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/login",Map.of("email",first.email(),"password","wrong"))).andExpect(status().isUnauthorized());
        mvc.perform(post(AUTH+"/refresh").cookie(login.cookie())).andExpect(status().isForbidden());
        var second = session(mvc.perform(send(AUTH+"/refresh",Map.of()).cookie(login.cookie())));
        assertThat(second.cookie().getValue()).isNotEqualTo(login.cookie().getValue());
        mvc.perform(send(AUTH+"/refresh",Map.of()).cookie(login.cookie())).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/refresh",Map.of()).cookie(second.cookie())).andExpect(status().isUnauthorized());
        call(get(AUTH+"/me"),second).andExpect(status().isUnauthorized());
        call(get(AUTH+"/me"),first).andExpect(status().isOk());
        mvc.perform(send(AUTH+"/logout",Map.of()).cookie(first.cookie())).andExpect(status().isNoContent())
            .andExpect(cookie().maxAge("campus_refresh",0));
        call(get(AUTH+"/me"),first).andExpect(status().isUnauthorized());
        assertThat(db.queryForObject("select count(*) from auth_audit where action='REFRESH_REPLAY' and target_email=?",
            Integer.class,first.email())).isOne();
    }

    @Test
    void enforcesRegistrationAndAdminBoundaries() throws Exception {
        var payload = Map.of("email","try@example.edu","name","User","password",PASS,"role","ADMIN");
        mvc.perform(send(AUTH+"/register",payload)).andExpect(status().isForbidden());
        mvc.perform(send(AUTH+"/register/staff",payload)).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/register",Map.of("name","X"))).andExpect(status().isBadRequest());
        var student = register("STUDENT");
        var admin = register("ADMIN");
        call(get(BASE+"/admin/users"),student).andExpect(status().isForbidden());
        call(get(BASE+"/admin/users"),admin).andExpect(status().isOk());
        call(send(BASE+"/admin/users/"+admin.id()+"/toggle",Map.of()),admin).andExpect(status().isForbidden());
        call(send(BASE+"/admin/users/"+student.id()+"/toggle",Map.of()),admin).andExpect(status().isOk());
        call(get(AUTH+"/me"),student).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/login",Map.of("email",student.email(),"password",PASS))).andExpect(status().isUnauthorized());
        call(get(BASE+"/admin/audit"),admin).andExpect(status().isOk());
    }

    @Test
    void recoveryDoesNotRevealAccountsOrAllowReuse() throws Exception {
        var user = register("STUDENT");
        var unknown = mvc.perform(send(AUTH+"/forgot-password",Map.of("email","unknown@example.edu")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(send(AUTH+"/forgot-password",Map.of("email",user.email())))
            .andExpect(status().isOk()).andExpect(content().string(unknown));
        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail,timeout(4000)).send(sent.capture());
        String token = sent.getValue().getText().split("#token=")[1].split("\\n")[0];
        assertThat(db.queryForObject("select digest from password_resets where user_id=?", String.class,UUID.fromString(user.id())))
            .isEqualTo(Tokens.hash(token));
        var payload = Map.of("token",token,"newPassword",Tokens.random());
        mvc.perform(send(AUTH+"/reset-password",payload)).andExpect(status().isOk());
        mvc.perform(send(AUTH+"/reset-password",payload)).andExpect(status().isBadRequest());
        call(get(AUTH+"/me"),user).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/refresh",Map.of()).cookie(user.cookie())).andExpect(status().isUnauthorized());
        session(mvc.perform(send(AUTH+"/login",Map.of("email",user.email(),"password",payload.get("newPassword")))));
    }

    @Test
    void roleAndPasswordChangesInvalidateSessions() throws Exception {
        var admin = register("ADMIN");
        var student = register("STUDENT");
        String url = BASE + "/admin/users/" + student.id() + "/role";
        call(patch(url).contentType("application/json").content("{\"role\":\"SUPER_ADMIN\"}"),admin)
            .andExpect(status().isForbidden());
        call(patch(url).contentType("application/json").content("{\"role\":\"STAFF\"}"),admin)
            .andExpect(status().isOk());
        call(get(AUTH+"/me"),student).andExpect(status().isUnauthorized());
        var staff = session(mvc.perform(send(AUTH+"/login",Map.of("email",student.email(),"password",PASS))));
        call(get(AUTH+"/me"),staff).andExpect(jsonPath("$.role").value("STAFF"));
        call(send(AUTH+"/change-password",Map.of("currentPassword",PASS,"newPassword",Tokens.random())),staff)
            .andExpect(status().isNoContent());
        call(get(AUTH+"/me"),staff).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/login",Map.of("email",staff.email(),"password",PASS))).andExpect(status().isUnauthorized());
    }

    @Test
    void portalAuthorizesOwnersAssignmentsAndEvidence() throws Exception {
        var student = register("STUDENT");
        var other = register("STUDENT");
        var staff = register("STAFF");
        var admin = register("ADMIN");
        String complaints = BASE+"/complaints";
        byte[] png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRkUAAAAASUVORK5CYII=");
        var upload = call(multipart(BASE+"/evidence").file("file",png),student).andExpect(status().isOk()).andReturn();
        var key = json.readTree(upload.getResponse().getContentAsString()).get("key").asText();
        var payload = Map.of("title","Broken network","category","IT","description","WiFi connection","location",Map.of("buildingId","CANTEEN"),
            "reportedBy",other.id(),"evidence",List.of(key));
        call(send(complaints,payload),other).andExpect(status().isForbidden());
        var result = call(send(complaints,payload),student).andExpect(status().isOk())
            .andExpect(jsonPath("$.reported_by").value(student.id())).andReturn();
        String url = complaints + "/" + json.readTree(result.getResponse().getContentAsString()).get("id").asText();
        call(get(url),other).andExpect(status().isNotFound());
        call(get(BASE+"/evidence/"+key),other).andExpect(status().isNotFound());
        call(get(BASE+"/evidence/"+key),admin).andExpect(status().isOk()).andExpect(content().bytes(png));
        call(send(url+"/notes",Map.of("text","private")),admin).andExpect(status().isOk());
        call(get(url),student).andExpect(jsonPath("$.internal_notes").doesNotExist());
        var assign = json.writeValueAsBytes(Map.of("department","IT","assignedTo",staff.id(),"status","ASSIGNED"));
        call(patch(url).contentType("application/json").content(assign),student).andExpect(status().isForbidden());
        call(patch(url).contentType("application/json").content(assign),admin).andExpect(status().isOk());
        call(patch(url).contentType("application/json").content("{\"status\":\"IN_PROGRESS\"}"),staff)
            .andExpect(status().isOk());
        call(get(BASE+"/notifications/unread"),student).andExpect(status().isOk()).andExpect(content().string("2"));
        call(get(BASE+"/notifications/unread"),other).andExpect(content().string("0"));
    }

    @Test
    void expiredSessionDeniesBothCredentials() throws Exception {
        var user = register("STUDENT");
        db.update("update auth_sessions set expires_at=? where user_id=?",
            java.time.OffsetDateTime.now().minusDays(1), UUID.fromString(user.id()));
        call(get(AUTH+"/me"),user).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/refresh",Map.of()).cookie(user.cookie())).andExpect(status().isUnauthorized());
    }

    @Test
    void googleRequiresVerifiedIdentityAndNeverSilentlyLinksLocalAccounts() throws Exception {
        var identity = mock(OidcUser.class);
        when(identity.getSubject()).thenReturn(UUID.randomUUID().toString());
        when(identity.getEmail()).thenReturn(register("ADMIN").email());
        when(identity.getEmailVerified()).thenReturn(true);
        assertThatThrownBy(() -> auth.google(identity)).isInstanceOf(ResponseStatusException.class);
        when(identity.getEmail()).thenReturn(UUID.randomUUID()+"@example.edu");
        when(identity.getEmailVerified()).thenReturn(false);
        assertThatThrownBy(() -> auth.google(identity)).isInstanceOf(ResponseStatusException.class);
        when(identity.getEmailVerified()).thenReturn(true);
        var google = auth.google(identity).body().user();
        assertThat(google.role()).isEqualTo(Role.STUDENT);
        assertThat(auth.google(identity).body().user().id()).isEqualTo(google.id());
    }

    @Test
    void corsAndBearerLogout() throws Exception {
        mvc.perform(options(AUTH+"/login").header("Origin","http://localhost:5173")
            .header("Access-Control-Request-Method","POST").header("Access-Control-Request-Headers","x-campusfix"))
            .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Credentials","true"));
        mvc.perform(send(AUTH+"/refresh",Map.of()).header("Origin","https://other.example"))
            .andExpect(status().isForbidden());
        var student = register("STUDENT");
        call(post(AUTH+"/logout"),student).andExpect(status().isNoContent());
        call(get(AUTH+"/me"),student).andExpect(status().isUnauthorized());
        mvc.perform(send(AUTH+"/refresh",Map.of()).cookie(student.cookie())).andExpect(status().isUnauthorized());
    }

    @Test
    void invitationIsScopedAndSingleUse() throws Exception {
        var admin = register("ADMIN");
        var email = UUID.randomUUID()+"@example.edu";
        String url = BASE+"/admin/invitations";
        call(send(url,Map.of("email",email,"name","A","role","ADMIN")),admin).andExpect(status().isForbidden());
        var result = call(send(url,Map.of("email",email,"name","B","role","STAFF")),admin)
            .andExpect(status().isOk()).andReturn();
        String token = json.readTree(result.getResponse().getContentAsString()).get("token").asText();
        call(get(url),admin).andExpect(jsonPath("$[0].digest").doesNotExist());
        var payload = Map.of("token",token,"password",PASS);
        mvc.perform(send(BASE+"/invitations/accept",payload)).andExpect(status().isOk());
        mvc.perform(send(BASE+"/invitations/accept",payload)).andExpect(status().isBadRequest());
        assertThat(users.findByEmail(email).orElseThrow().role).isEqualTo(Role.STAFF);
    }
}
