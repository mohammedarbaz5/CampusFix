package com.campusfix;

import com.fasterxml.jackson.databind.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.event.*;
import org.springframework.test.web.servlet.*;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties={"spring.flyway.enabled=true","spring.flyway.target=8","spring.datasource.hikari.maximum-pool-size=3","spring.datasource.hikari.minimum-idle=0","campus.bootstrap-email=","campus.bootstrap-password=",
    "campusfix.predict-lite.cron=-","spring.datasource.url=jdbc:postgresql://localhost:5432/campusfix_db",
    "spring.datasource.username=campusfix_app"})
@AutoConfigureMockMvc(print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@EnabledIfSystemProperty(named="campus.verify",matches="true")
@RecordApplicationEvents
@Transactional
class PredictLitePostgresTest {
    @org.springframework.boot.test.context.TestConfiguration
    static class Preflight {
        static Map<String,Object> counts(JdbcTemplate db) {
            return db.queryForMap("""
              select (select count(*) from campus_users) users,(select count(*) from campus_complaints) complaints,
              (select count(*) from campus_evidence) evidence,(select count(*) from campus_notifications) notifications,
              (select count(*) from auth_sessions) sessions,(select count(*) from refresh_tokens) tokens,
              (select count(*) from auth_audit) audit,(select count(*) from predict_lite_state) insights,
              (select count(*) from account_requests) requests,(select count(*) from invitations) invitations,
              (select count(*) from password_resets) resets,(select count(*) from campus_departments) departments
              """);
        }
        static Map<String,Object> before,relations;
        @org.springframework.context.annotation.Bean
        org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy verifyTarget() {
            return flyway -> {
                var jdbc=new JdbcTemplate(flyway.getConfiguration().getDataSource());
                var identity=jdbc.queryForMap("SELECT current_database(), current_user, session_user");
                assertThat(identity.values()).containsExactly("campusfix_db","campusfix_app","campusfix_app");
                assertThat(jdbc.queryForObject("select current_schema()",String.class)).isEqualTo("public");
                System.out.println("Confirmed application identity on guarded datasource");
                var history=jdbc.queryForList("select version from flyway_schema_history where success order by installed_rank",String.class);
                before=counts(jdbc);
                System.out.println("Preflight "+history+" "+before);
                if(Boolean.getBoolean("campus.migrate8")) {
                    assertThat(history).isIn(List.of("1","2","3","4","5","6"),List.of("1","2","3","4","5","6","7"),List.of("1","2","3","4","5","6","7","8"));
                    if(history.size()<8) {
                        assertThat(before.get("complaints")).isEqualTo(0L);
                        assertThat(jdbc.queryForObject("""
                          select count(*) from pg_class where relnamespace=current_schema()::regnamespace
                          and relname in ('complaint_support','duplicate_reviews','effective_support','duplicate_pair','complaint_active_place',
                          'duplicate_queue','duplicate_parent','support_student','complaint_submission_once')
                          """,Integer.class)).isZero();
                    }
                    flyway.migrate();
                }
                flyway.validate();
                assertThat(jdbc.queryForList("select version from flyway_schema_history where success order by installed_rank",String.class))
                    .containsExactly("1","2","3","4","5","6","7","8");
                assertThat(counts(jdbc)).isEqualTo(before);
                relations=jdbc.queryForMap("select (select count(*) from complaint_support) as supports,(select count(*) from duplicate_reviews) as reviews");
            };
        }
    }
    @org.springframework.test.context.transaction.AfterTransaction
    void preserved() {
        assertThat(Preflight.counts(db)).isEqualTo(Preflight.before);
        assertThat(db.queryForMap("select (select count(*) from complaint_support) as supports,(select count(*) from duplicate_reviews) as reviews")).isEqualTo(Preflight.relations);
        System.out.println("Verified rollback and preserved application counts");
    }
    @Test void originalPhotos() throws Exception {
        var student=account(Role.STUDENT,null);
        var other=account(Role.STUDENT,null);
        var img=new java.awt.image.BufferedImage(36,24,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img,"png",bytes);
        var report=new HashMap<String,Object>();
        report.put("title","Leaking pipe");
        report.put("category","PLUMBING");
        report.put("description","Water dripping from the pipe near the sink");
        report.put("location",Map.of("buildingId","CANTEEN","landmark",UUID.randomUUID().toString()));
        for(var actor:List.of(student,other)) {
            var photo=result(mvc.perform(multipart("/api/v1/evidence").file("file",bytes.toByteArray())
                .header("Authorization",actor.bearer()).header("X-CampusFix","1")));
            report.put("evidence",List.of(photo.path("key").asText()));
            if(actor==student) {
                submit(other,"/check-duplicates",report).andExpect(status().isForbidden());
                result(submit(student,"",report));
                mvc.perform(get(photo.path("url").asText().replace("/evidence/","/api/v1/evidence/"))
                    .header("Authorization",other.bearer())).andExpect(status().isNotFound());
            } else {
                var preview=result(submit(other,"/check-duplicates",report));
                assertThat(preview.at("/matches/0/evidence/reasons").toString()).contains("Identical original file");
                assertThat(preview.toString()).doesNotContain("/evidence/");
            }
        }
    }

    @Test void supportAndDecisions() throws Exception {
        var admin=account(Role.ADMIN,null);
        var student=account(Role.STUDENT,null);
        var other=account(Role.STUDENT,null);
        var follower=account(Role.STUDENT,null);
        String room=UUID.randomUUID().toString().substring(0,8).toUpperCase(Locale.ROOT);
        var report=new HashMap<String,Object>();
        report.put("title","Broken ceiling fan");
        report.put("description","The fan stopped rotating near the door");
        report.put("category","ELECTRICAL");
        report.put("location",Map.of("buildingId","MAIN_BLOCK","room",room,"floorId","GROUND_FLOOR"));
        report.put("submissionKey",UUID.randomUUID());
        var original=result(submit(student,"",report));
        String id=original.get("id").asText();
        assertThat(result(submit(student,"",report)).get("id").asText()).isEqualTo(id);
        submit(follower,"/"+id+"/support",Map.of()).andExpect(status().isForbidden());
        submit(admin,"/check-duplicates",report).andExpect(status().isForbidden());
        var different=new HashMap<>(report);
        for(var place:List.of(Map.of("buildingId","MAIN_BLOCK","room",room+"X","floorId","GROUND_FLOOR"),
            Map.of("buildingId","FIRST_YEAR_BLOCK","room",room,"floorId","GROUND_FLOOR"))) {
            different.put("location",place);
            assertThat(result(submit(follower,"/check-duplicates",different)).path("matches").size()).isZero();
        }
        db.update("update campus_complaints set created_at=now()-interval '45 days' where id=?",id);
        var matches=result(submit(follower,"/check-duplicates",report));
        db.update("update campus_complaints set created_at=now() where id=?",id);
        assertThat(matches.at("/matches/0/complaint/id").asText()).isEqualTo(id);
        assertThat(matches.at("/matches/0/complaint").toString()).doesNotContain("reporter","reported_by","description","email","evidence");
        for(int i=0;i<2;i++) submit(follower,"/"+id+"/support",Map.of()).andExpect(status().isOk());
        String supported="/api/v1/complaints/supported";
        assertThat(result(mvc.perform(get(supported).header("Authorization",follower.bearer()))).at("/0/complaint/supporters").asInt()).isOne();
        report.put("submissionKey",UUID.randomUUID());
        var incoming=result(submit(other,"",report));
        String root="/api/v1/admin/duplicates";
        var staff=account(Role.STAFF,DEPT);
        mvc.perform(get(root).header("Authorization",staff.bearer())).andExpect(status().isForbidden());
        mvc.perform(get(root).header("Authorization",student.bearer())).andExpect(status().isForbidden());
        var pair=result(mvc.perform(get(root).header("Authorization",admin.bearer()))).get(0);
        assertThat(pair.get("incoming").get("id")).isEqualTo(incoming.get("id"));
        var decision=Map.of("reason","Same equipment","canonical",id,"originalVersion",original.get("updated_at").asText(),
            "incomingVersion",incoming.get("updated_at").asText());
        String url=root+"/"+pair.get("id").asText();
        for(var actor:List.of(student,admin)) mvc.perform(post(url+"/confirm").header("Authorization",actor.bearer())
            .header("X-CampusFix","1").contentType("application/json").content(json.writeValueAsBytes(decision)))
            .andExpect(actor==admin?status().isOk():status().isForbidden());
        assertThat(read(admin,"frequency?room="+room).at("/0/complaintCount").asInt()).isOne();
        mvc.perform(post(url+"/confirm").header("Authorization",admin.bearer()).header("X-CampusFix","1")
            .contentType("application/json").content(json.writeValueAsBytes(decision))).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/complaints/"+id).header("Authorization",follower.bearer())).andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/complaints/"+incoming.get("id").asText()).header("Authorization",admin.bearer())
            .header("X-CampusFix","1").contentType("application/json").content("{\"status\":\"UNDER_REVIEW\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/v1/complaints/"+id).header("Authorization",admin.bearer())
            .header("X-CampusFix","1").contentType("application/json").content("{\"status\":\"UNDER_REVIEW\"}")).andExpect(status().isOk());
        assertThat(db.queryForObject("select count(*) from campus_notifications where recipient_id=? and complaint_id=? and title like 'Following%'",Integer.class,follower.id(),id)).isOne();
        assertThat(result(mvc.perform(get(supported).header("Authorization",other.bearer()))).at("/0/linked").asBoolean()).isTrue();
        assertThat(result(mvc.perform(get(root+"/metrics").header("Authorization",admin.bearer()))).path("confirmed").asInt()).isPositive();
        var confirmed=result(mvc.perform(get(root+"?state=CONFIRMED").header("Authorization",admin.bearer()))).get(0);
        var correction=new HashMap<>(decision);
        correction.put("originalVersion",confirmed.at("/original/updated_at").asText());
        correction.put("incomingVersion",confirmed.at("/incoming/updated_at").asText());
        mvc.perform(post(url+"/correct").header("Authorization",admin.bearer()).header("X-CampusFix","1")
            .contentType("application/json").content(json.writeValueAsBytes(correction))).andExpect(status().isOk());
        assertThat(read(admin,"frequency?room="+room).at("/0/complaintCount").asInt()).isEqualTo(2);
        mvc.perform(delete("/api/v1/complaints/"+id+"/support").header("Authorization",follower.bearer())
            .header("X-CampusFix","1")).andExpect(status().isOk());
        assertThat(result(mvc.perform(get(supported).header("Authorization",follower.bearer()))).size()).isZero();
        report.put("submissionKey",UUID.randomUUID());
        result(submit(follower,"",report));
        var pending=result(mvc.perform(get(root).header("Authorization",admin.bearer()))).get(0);
        correction.put("originalVersion",pending.at("/original/updated_at").asText());
        correction.put("incomingVersion",pending.at("/incoming/updated_at").asText());
        mvc.perform(post(root+"/"+pending.path("id").asText()+"/reject").header("Authorization",admin.bearer()).header("X-CampusFix","1")
            .contentType("application/json").content(json.writeValueAsBytes(correction))).andExpect(status().isOk());
        assertThat(db.queryForObject("select count(*) from auth_audit where actor_id=? and action like 'DUPLICATE_%'",Integer.class,admin.id())).isEqualTo(3);
    }
    static final String BASE="/api/v1/predict-lite/";
    static final String DEPT="ELECTRICAL_DEPT";
    // Prevent periodic session cleanup outside the rollback transaction.
    @MockBean TaskScheduler taskScheduler;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired PredictLiteScheduler scheduler;
    @Autowired ApplicationEvents events;

    record Fixture(UUID id,String bearer) {}
    private Fixture account(Role role,String department) throws Exception {
        var user=new User(UUID.randomUUID()+"@example.invalid","Test account",role);
        String secret=Tokens.random();
        user.passwordHash=encoder.encode(secret);
        user.department=department;
        users.saveAndFlush(user);
        var response=mvc.perform(post("/api/v1/auth/login").header("X-CampusFix","1")
            .contentType("application/json").content(json.writeValueAsBytes(Map.of("email",user.email,"password",secret))))
            .andExpect(status().isOk()).andReturn().getResponse();
        return new Fixture(user.id,"Bearer "+json.readTree(response.getContentAsByteArray()).get("accessToken").asText());
    }

    private JsonNode read(Fixture account,String path) throws Exception {
        var response=mvc.perform(get(BASE+path).header("Authorization",account.bearer()))
            .andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    private ResultActions review(Fixture account, JsonNode issue, String action, String reason) throws Exception {
        var body=new HashMap<>(Map.of("version",issue.get("version").asText(),"status",action));
        if (reason!=null) body.put("reason",reason);
        return mvc.perform(post(BASE+"recommendations/"+issue.get("id").asText()+"/review")
            .header("Authorization",account.bearer()).header("X-CampusFix","1").contentType("application/json")
            .content(json.writeValueAsBytes(body)));
    }

    private void add(Fixture actor,String building,String room,String category,String department,int days,String status)
            throws Exception {
        var at=OffsetDateTime.now(ZoneOffset.UTC).minusDays(days);
        var body=json.createObjectNode().put("category",category).put("status",status).put("reported_by_name","PRIVATE");
        if (building!=null) body.putObject("location").put("building",building).put("floor","First Floor").put("room",room);
        if (status.equals("REOPENED") || status.equals("RESOLVED")) {
            body.put("resolved_at",at.toString());
            body.putArray("timeline").addObject().put("status","RESOLVED").put("at",at.toString()).put("by","PRIVATE");
        }
        db.update("insert into campus_complaints(id,reporter,body,department,created_at) values(?,?,?,?,?)",
            "CF-"+UUID.randomUUID(),actor.id(),body.toString(),department,at);
    }

    private int alerts(Fixture account) {
        return db.queryForObject("select count(*) from campus_notifications where recipient_id=? and title like 'Predict-Lite%'",Integer.class,account.id());
    }

    private ResultActions submit(Fixture actor, String path, Map<String,?> body) throws Exception {
        return mvc.perform(post("/api/v1/complaints"+path).header("Authorization",actor.bearer())
            .header("X-CampusFix","1").contentType("application/json").content(json.writeValueAsBytes(body)));
    }

    private JsonNode result(ResultActions request) throws Exception {
        return json.readTree(request.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    @Test void structuredLocationsAndPrivateDuplicateWarnings() throws Exception {
        var student=account(Role.STUDENT,null);
        var other=account(Role.STUDENT,null);
        var admin=account(Role.ADMIN,null);
        String room="B-"+UUID.randomUUID().toString().substring(0,8).toUpperCase(Locale.ROOT);
        var location=Map.of("buildingId","MAIN_BLOCK","floorId","THIRD_FLOOR","room"," "+room.toLowerCase(Locale.ROOT)+" ");
        var check=new HashMap<String,Object>();
        check.put("category","ELECTRICAL");
        check.put("description","Ceiling fan makes a loud rattling noise");
        check.put("location",location);
        String path="/check-duplicate";
        mvc.perform(post("/api/v1/complaints"+path).header("X-CampusFix","1").contentType("application/json")
            .content(json.writeValueAsBytes(check))).andExpect(status().isUnauthorized());
        submit(admin,path,check).andExpect(status().isForbidden());
        submit(student,path,Map.of("category","ELECTRICAL","description","Test","location",Map.of("building","Legacy")))
            .andExpect(status().isBadRequest());
        var report=new HashMap<>(check);
        report.put("title","Noisy ceiling fan");
        report.put("location",Map.of("buildingId","CANTEEN","floorId","FIRST_FLOOR"));
        submit(student,"",report).andExpect(status().isBadRequest());
        report.put("location",location);
        var created=result(submit(student,"",report));
        assertThat(created.at("/location/room").asText()).isEqualTo(room);
        String label="Main Block — Third Floor — Room "+room;
        assertThat(db.queryForObject("select message from campus_notifications where complaint_id=? and recipient_id=?",
            String.class,created.get("id").asText(),admin.id())).startsWith(label);
        check.put("description","Rattling noise! Ceiling fan makes a loud noise.");
        var yes=json.createObjectNode().put("possibleDuplicate",true);
        var no=json.createObjectNode().put("possibleDuplicate",false);
        assertThat(result(submit(other,path,check))).isEqualTo(yes);
        check.put("location",Map.of("buildingId","MAIN_BLOCK","floorId","FIRST_FLOOR","room",room));
        assertThat(result(submit(other,path,check))).isEqualTo(no);
        check.put("location",location);
        check.put("category","OTHER");
        assertThat(result(submit(other,path,check))).isEqualTo(no);
        check.put("category","ELECTRICAL");
        check.put("description","The switch has stopped working");
        assertThat(result(submit(other,path,check))).isEqualTo(no);

        // An advisory match does not block creation or remove a row from Predict-Lite.
        result(submit(other,"",report));
        String filters="?building=MAIN_BLOCK&floor=THIRD_FLOOR&room="+room;
        var frequency=read(admin,"frequency"+filters);
        assertThat(frequency.at("/0/location").asText()).isEqualTo(label);
        assertThat(frequency.at("/0/complaintCount").asInt()).isEqualTo(2);
        assertThat(read(admin,"recurring-issues"+filters).at("/items/0/location").asText()).isEqualTo(label);

        check.put("category","OTHER");
        check.put("description","Water is leaking near the entrance "+room);
        check.put("location",Map.of("buildingId","MASJID_HALL","landmark","East door"));
        report.putAll(check);
        var hall=result(submit(student,"",report));
        assertThat(hall.at("/location/room").isNull() || hall.at("/location/room").isMissingNode()).isTrue();
        assertThat(result(submit(other,path,check))).isEqualTo(yes);
        check.put("location",Map.of("buildingId","MASJID_HALL","landmark","West door"));
        assertThat(result(submit(other,path,check))).isEqualTo(no);
        db.update("update campus_complaints set body=jsonb_set(body::jsonb,'{status}',to_jsonb('RESOLVED'::text))::text where id=?",
            hall.get("id").asText());
        check.put("location",report.get("location"));
        assertThat(result(submit(other,path,check))).isEqualTo(no);
    }

    @Test void insightsAndReview() throws Exception {
        var admin=account(Role.ADMIN,null);
        var supervisor=account(Role.SUPER_ADMIN,null);
        var staff=account(Role.MAINTENANCE_STAFF,DEPT);
        var student=account(Role.STUDENT,null);
        var unassigned=account(Role.STAFF,null);
        mvc.perform(get(BASE+"overview").header("Authorization",unassigned.bearer())).andExpect(status().isForbidden());
        var building="Block A "+UUID.randomUUID();
        String scope="?room=A-101&building="+building;
        mvc.perform(get(BASE+"overview")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE+"overview").header("Authorization",student.bearer())).andExpect(status().isForbidden());
        mvc.perform(get(BASE+"overview?department=IT_SERVICES").header("Authorization",staff.bearer())).andExpect(status().isForbidden());
        for (String path:List.of("overview?days=12","overview?from=2023-03-01&to=2023-02-01","overview?bucket=bad",
            "hotspots?page=-1","hotspots?size=101","hotspots?risk=bad","overview?department=CSE","overview?bad=true"))
            mvc.perform(get(BASE+path).header("Authorization",admin.bearer())).andExpect(status().isBadRequest());
        var empty=read(admin,"overview?building="+UUID.randomUUID());
        assertThat(empty.at("/summary/hotspots").asLong()).isZero();
        assertThat(empty.at("/trend/comparison/direction").asText()).isEqualTo("INSUFFICIENT_DATA");

        for (int i=1;i<=4;i++)
            add(student,i==1?" "+building.toLowerCase(Locale.ROOT).replace(" ","   ")+" ":building,"A-101","ELECTRICAL",DEPT,i,
                i==2?"RESOLVED":i==1?"REOPENED":"SUBMITTED");
        add(student,building,"A-101","ELECTRICAL",DEPT,30,"RESOLVED");
        add(student,building,"A-101","ELECTRICAL",DEPT,2,"REJECTED");
        for (int i=1;i<=2;i++) add(student,building,"A-101","IT_NETWORK","IT_SERVICES",i+8,"VERIFIED");
        add(student,building,"A-101","CIVIL",null,8,"SUBMITTED");
        add(student,null,null,"PLUMBING",null,2,"SUBMITTED");
        for (int i=1;i<=6;i++) add(student,building,"A-102","FURNITURE","CIVIL_MAINTENANCE",i+5,"SUBMITTED");

        var overview=read(supervisor,"overview"+scope);
        assertThat(overview.at("/summary/recurringIssues").asInt()).isEqualTo(2);
        assertThat(overview.at("/summary/hotspots").asInt()).isEqualTo(1);
        assertThat(overview.at("/summary/highRiskLocations").asInt()).isEqualTo(1);
        assertThat(overview.at("/summary/recommendedInspections").asInt()).isEqualTo(2);
        assertThat(overview.at("/trend/comparison/current").asInt()).isEqualTo(7);
        assertThat(overview.at("/trend/comparison/previous").asInt()).isEqualTo(1);
        assertThat(overview.at("/trend/points").size()).isEqualTo(30);
        var week=read(admin,"overview"+scope+"&days=7&bucket=WEEKLY");
        assertThat(week.at("/trend/comparison/current").asInt()).isEqualTo(4);
        assertThat(week.at("/trend/comparison/previous").asInt()).isEqualTo(3);
        assertThat(week.at("/summary").equals(overview.at("/summary"))).isTrue();
        assertThat(read(admin,"trends"+scope+"&days=90&bucket=MONTHLY").at("/comparison/current").asInt()).isEqualTo(8);
        var yesterday=LocalDate.now(ZoneOffset.UTC).minusDays(1);
        assertThat(read(admin,"trends"+scope+"&from="+yesterday+"&to="+yesterday).at("/comparison/current").asInt()).isEqualTo(1);
        assertThat(read(staff,"overview"+scope).at("/trend/comparison/current").asInt()).isEqualTo(4);
        var dept=read(admin,"departments"+scope+"&department="+DEPT).get(0);
        assertThat(dept.get("total").asInt()).isEqualTo(4);
        assertThat(dept.get("resolved").asInt()).isEqualTo(1);
        assertThat(dept.get("unresolved").asInt()).isEqualTo(3);
        assertThat(dept.get("highLocations").asInt()).isEqualTo(1);
        for (var level:PredictLiteQuery.Level.values())
            assertThat(read(admin,"frequency"+scope+"&level="+level).get(0).get("complaintCount").asInt()).isEqualTo(4);
        var ranked=read(admin,"hotspots?floor=First Floor&size=1&building="+building);
        assertThat(ranked.at("/items/0/riskLevel").asText()).isEqualTo("CRITICAL");
        assertThat(read(admin,"hotspots?q=A-10&size=1&page=1&building="+building).at("/items/0/riskLevel").asText()).isEqualTo("HIGH");
        var issue=read(admin,"hotspots"+scope).at("/items/0");
        assertThat(issue.get("recommendation").asText()).contains("electrical","previous repairs");
        assertThat(issue.get("unresolvedCount").asInt()).isEqualTo(3);
        var detail=read(admin,"hotspots/"+issue.get("id").asText());
        assertThat(detail.at("/history/items").size()).isEqualTo(4);
        assertThat(detail.at("/history/items/0/resolutions").size()).isEqualTo(1);
        assertThat(detail.toString()).doesNotContain("PRIVATE","reported_by","email");
        var moderate=read(admin,"recurring-issues"+scope+"&risk=MODERATE").at("/items/0");
        assertThat(moderate.get("recommendation").asText()).contains("network");
        mvc.perform(get(BASE+"recommendations/"+moderate.get("id").asText()).header("Authorization",staff.bearer()))
            .andExpect(status().isNotFound());
        review(staff,issue,"REVIEWED",null).andExpect(status().isForbidden());
        review(admin,issue,"DISMISSED","   ").andExpect(status().isBadRequest());
        review(admin,issue,"ACKNOWLEDGED",null).andExpect(status().isOk());
        review(supervisor,issue,"REVIEWED",null).andExpect(status().isOk());
        review(admin,issue,"DISMISSED","Already reviewed").andExpect(status().isConflict());
        review(admin,moderate,"DISMISSED","Scheduled elsewhere").andExpect(status().isOk());
        assertThat(read(admin,"overview"+scope).at("/summary/recommendedInspections").asInt()).isZero();
        assertThat(read(staff,"overview"+scope).at("/summary/recommendedInspections").asInt()).isZero();
        scheduler.scan();
        int first=alerts(admin);
        assertThat(first).isGreaterThanOrEqualTo(2);
        scheduler.scan();
        assertThat(alerts(admin)).isEqualTo(first);
        assertThat(alerts(student)+alerts(staff)).isZero();
        for (int i=0;i<2;i++) add(student,building,"A-101","ELECTRICAL",DEPT,1,"SUBMITTED");
        scheduler.scan();
        assertThat(alerts(admin)).isEqualTo(first+1);
        assertThat(events.stream(PredictLiteScheduler.MaintenanceEvent.class).anyMatch(e->e.type().equals("RISK_INCREASED"))).isTrue();
        review(admin,issue,"REVIEWED",null).andExpect(status().isConflict());
        var changed=read(admin,"recommendations"+scope).at("/items/0");
        assertThat(changed.get("reviewStatus").asText()).isEqualTo("OPEN");
        review(admin,changed,"DISMISSED","Admin-only reason").andExpect(status().isOk());
        var scoped=read(staff,"recommendations"+scope);
        assertThat(scoped.at("/items/0/reviewStatus").asText()).isEqualTo("DISMISSED");
        assertThat(scoped.toString()).doesNotContain("Admin-only reason");
        var created=mvc.perform(post("/api/v1/complaints").header("Authorization",student.bearer()).header("X-CampusFix","1")
            .contentType("application/json").content(json.writeValueAsBytes(Map.of("title","Test","description","Test","category","OTHER","location",Map.of("buildingId","CANTEEN")))))
            .andExpect(status().isOk()).andReturn().getResponse();
        var id=json.readTree(created.getContentAsByteArray()).get("id").asText();
        mvc.perform(get("/api/v1/complaints/"+id).header("Authorization",admin.bearer())).andExpect(status().isOk());
    }
}
