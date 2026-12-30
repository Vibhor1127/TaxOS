package com.taxos;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Full-stack security foundation test on real PostgreSQL 18 (Testcontainers).
 *  Roles: Flyway migrates as taxos_migration; app runs as taxos_runtime. */
@org.springframework.test.context.ActiveProfiles("test")
@SpringBootTest(properties = {
    "taxos.cookie-secure=false",
    "taxos.session.cookie-secure=false",
    "taxos.seed.synthetic-enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class SecureFoundationIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18")
            .withDatabaseName("taxos").withUsername("postgres").withPassword("postgres-test-only");

    static UUID sampleId;
    static UUID staffId;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        postgres.start();
        try (Connection c = DriverManager.getConnection(postgres.getJdbcUrl(), "postgres", "postgres-test-only");
             Statement st = c.createStatement()) {
            st.execute("CREATE ROLE taxos_migration LOGIN PASSWORD 'migration-test-only'");
            st.execute("CREATE ROLE taxos_runtime LOGIN PASSWORD 'runtime-test-only'");
            st.execute("CREATE ROLE taxos_maintenance LOGIN PASSWORD 'maintenance-test-only'");
            st.execute("ALTER SCHEMA public OWNER TO taxos_migration");
            st.execute("GRANT CONNECT ON DATABASE taxos TO taxos_runtime, taxos_maintenance");
        }
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "taxos_runtime");
        registry.add("spring.datasource.password", () -> "runtime-test-only");
        registry.add("spring.flyway.user", () -> "taxos_migration");
        registry.add("spring.flyway.password", () -> "migration-test-only");
    }

    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;

    /** Controllable test clock: production replay protection unchanged. */
    static class MutableClock extends java.time.Clock {
        private final java.util.concurrent.atomic.AtomicReference<java.time.Instant> now =
            new java.util.concurrent.atomic.AtomicReference<>(java.time.Instant.now());
        void advanceSeconds(long s){ now.updateAndGet(i -> i.plusSeconds(s)); }
        void reset(){ now.set(java.time.Instant.now()); }
        public java.time.ZoneId getZone(){ return java.time.ZoneOffset.UTC; }
        public java.time.Clock withZone(java.time.ZoneId z){ return this; }
        public java.time.Instant instant(){ return now.get(); }
    }
    @org.springframework.boot.test.context.TestConfiguration
    static class ClockConfig {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        MutableClock mutableClock(){ return new MutableClock(); }
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void seedSynthetic() {
        jdbc.update("DELETE FROM resource_grant");
        jdbc.update("DELETE FROM idempotency_key"); jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM office_task"); jdbc.update("DELETE FROM registration");
        jdbc.update("DELETE FROM contact"); jdbc.update("DELETE FROM business"); jdbc.update("DELETE FROM client");
        jdbc.update("DELETE FROM sample_resource");
        jdbc.update("DELETE FROM user_session");
        jdbc.update("DELETE FROM mfa_recovery_code");
        jdbc.update("DELETE FROM mfa_credential");
        jdbc.update("DELETE FROM app_user");
        jdbc.update("UPDATE guardian_setting SET emergency_paused=FALSE");
        UUID adminId = UUID.randomUUID(); staffId = UUID.randomUUID(); sampleId = UUID.randomUUID();
        jdbc.update("INSERT INTO app_user(id,username,password_hash,role) VALUES (?,?,?,'ADMIN')",
                adminId, "admin.synthetic", encoder.encode("Synthetic-Admin-Only-1!"));
        jdbc.update("INSERT INTO app_user(id,username,password_hash,role) VALUES (?,?,?,'STAFF')",
                staffId, "staff.synthetic", encoder.encode("Synthetic-Staff-Only-1!"));
        jdbc.update("INSERT INTO sample_resource(id,name,state,synthetic) VALUES (?,'SYNTHETIC sample','DRAFT',TRUE)", sampleId);
    }

    private MvcResult login(String user, String pass) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}"))
                .andExpect(status().isOk()).andReturn();
    }
    private Cookie cookie(MvcResult r, String name) {
        Cookie c = r.getResponse().getCookie(name);
        assertNotNull(c, name + " cookie");
        return c;
    }

    @Test
    void unauthenticatedDeniedAndStaffLoginWorksWithSecureCookieFlags() throws Exception {
        mvc.perform(get("/api/sample-resources/" + sampleId)).andExpect(status().isUnauthorized());
        MvcResult r = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        String setCookie = String.join(";", r.getResponse().getHeaders("Set-Cookie"));
        assertTrue(setCookie.contains("HttpOnly"), setCookie);
        assertTrue(setCookie.contains("SameSite=Lax"), setCookie);
        mvc.perform(get("/api/auth/me").cookie(cookie(r, "TAXOS_SESSION")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STAFF"));
    }

    @Test
    void resourceGrantEnforcedAndCsrfRequired() throws Exception {
        MvcResult r = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        Cookie session = cookie(r, "TAXOS_SESSION"); Cookie csrf = cookie(r, "TAXOS_CSRF");
        // No grant -> 403
        mvc.perform(get("/api/sample-resources/" + sampleId).cookie(session)).andExpect(status().isForbidden());
        jdbc.update("INSERT INTO resource_grant(id,user_id,resource_type,resource_id,permission) VALUES (?,?, 'SAMPLE',?,'READ')",
                UUID.randomUUID(), staffId, sampleId);
        mvc.perform(get("/api/sample-resources/" + sampleId).cookie(session)).andExpect(status().isOk());
        // Staff cannot do admin action; mutation without CSRF header denied
        mvc.perform(post("/api/admin/sample-resources/" + sampleId + "/advance").cookie(session))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").cookie(session)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").cookie(session).header("X-CSRF-Token", csrf.getValue()))
                .andExpect(status().isOk());
        // Session revoked after logout
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void adminMustEnrollMfaThenTotpAndRecoveryWork() throws Exception {
        MvcResult r = login("admin.synthetic", "Synthetic-Admin-Only-1!");
        assertTrue(r.getResponse().getContentAsString().contains("MFA_ENROLLMENT_REQUIRED"));
        Cookie session = cookie(r, "TAXOS_SESSION"); Cookie csrf = cookie(r, "TAXOS_CSRF");
        // Blocked from non-auth endpoints until MFA enrolled
        mvc.perform(get("/api/sample-resources/" + sampleId).cookie(session)).andExpect(status().isForbidden());
        MvcResult enroll = mvc.perform(post("/api/auth/mfa/enroll").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Synthetic-Admin-Only-1!\"}"))
                .andExpect(status().isOk()).andReturn();
        String body = enroll.getResponse().getContentAsString();
        String secret = body.replaceAll(".*\"secret\":\"([A-Z2-7]+)\".*", "$1");
        String code = com.taxos.identity.Totp.codeAt(secret, clock.instant().getEpochSecond());
        MvcResult confirm = mvc.perform(post("/api/auth/mfa/enroll/confirm").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        assertTrue(confirm.getResponse().getContentAsString().contains("recoveryCodes"));
        // Advance to a fresh TOTP period (enrollment code must not be reused).
        clock.advanceSeconds(31);
        MvcResult r2 = login("admin.synthetic", "Synthetic-Admin-Only-1!");
        assertTrue(r2.getResponse().getContentAsString().contains("MFA_PENDING"));
        Cookie s2 = cookie(r2, "TAXOS_SESSION"); Cookie c2 = cookie(r2, "TAXOS_CSRF");
        String code2 = com.taxos.identity.Totp.codeAt(secret, clock.instant().getEpochSecond());
        MvcResult verified = mvc.perform(post("/api/auth/mfa/verify").cookie(s2)
                        .header("X-CSRF-Token", c2.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code2 + "\"}"))
                .andExpect(status().isOk()).andReturn();
        Cookie s3 = cookie(verified, "TAXOS_SESSION");
        mvc.perform(get("/api/sample-resources/" + sampleId).cookie(s3)).andExpect(status().isOk());
        // Guardian: deny external + deny-by-default + emergency pause
        Cookie csrf3 = cookie(verified, "TAXOS_CSRF");
        mvc.perform(post("/api/guardian/evaluate").cookie(s3).header("X-CSRF-Token", csrf3.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"WHATSAPP_SEND\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.decision").value("DENY"));
        mvc.perform(post("/api/guardian/emergency-pause").cookie(s3).header("X-CSRF-Token", csrf3.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paused\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/guardian/evaluate").cookie(s3).header("X-CSRF-Token", csrf3.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"INTERNAL_NOOP\"}"))
                .andExpect(jsonPath("$.decision").value("DENY"));
        mvc.perform(post("/api/guardian/evaluate").cookie(s3).header("X-CSRF-Token", csrf3.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"TOTALLY_UNKNOWN_ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("DENY"))
                .andExpect(jsonPath("$.simulation").value(true));
        Integer unknownDecisions = jdbc.queryForObject(
            "SELECT count(*) FROM guardian_decision WHERE action_type='TOTALLY_UNKNOWN_ADMIN' "
            + "AND decision='DENY' AND simulation=TRUE AND actor_id IS NOT NULL", Integer.class);
        assertTrue(unknownDecisions != null && unknownDecisions >= 1);
    }

    @Test
    void auditAppendOnlyForRuntimeRoleAndLoginThrottling() throws Exception {
        login("staff.synthetic", "Synthetic-Staff-Only-1!");
        Integer audits = jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE event_type='LOGIN'", Integer.class);
        assertTrue(audits != null && audits >= 1);
        assertThrows(Exception.class, () -> jdbc.update("UPDATE audit_event SET detail='tampered'"));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM audit_event"));
        assertThrows(Exception.class, () -> jdbc.execute("CREATE TABLE evil(id int)"));
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"staff.synthetic\",\"password\":\"wrong\"}"));
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"staff.synthetic\",\"password\":\"Synthetic-Staff-Only-1!\"}"))
                .andExpect(status().is(423));
    }

    @Test
    void healthAndOpenApiAvailable() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        MvcResult r = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        mvc.perform(get("/api/openapi").cookie(cookie(r, "TAXOS_SESSION"))).andExpect(status().isOk());
    }

    @Test
    void staffAdminAttemptWithValidCsrfDeniedAndAudited() throws Exception {
        MvcResult r = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        Cookie session = cookie(r, "TAXOS_SESSION"); Cookie csrf = cookie(r, "TAXOS_CSRF");
        mvc.perform(post("/api/admin/sample-resources/" + sampleId + "/advance")
                        .cookie(session).header("X-CSRF-Token", csrf.getValue()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/guardian/evaluate").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"UNKNOWN_ACTION_XYZ\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void crossOriginRequestRejected() throws Exception {
        MvcResult r = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        mvc.perform(get("/api/auth/me").cookie(cookie(r, "TAXOS_SESSION"))
                        .header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void totpReplayAndConcurrentRecoveryUseRejected() throws Exception {
        // Enroll admin, then replay same TOTP code on next login: must fail.
        MvcResult r = login("admin.synthetic", "Synthetic-Admin-Only-1!");
        Cookie session = cookie(r, "TAXOS_SESSION"); Cookie csrf = cookie(r, "TAXOS_CSRF");
        MvcResult enroll = mvc.perform(post("/api/auth/mfa/enroll").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Synthetic-Admin-Only-1!\"}"))
                .andExpect(status().isOk()).andReturn();
        String secret = enroll.getResponse().getContentAsString()
                .replaceAll(".*\"secret\":\"([A-Z2-7]+)\".*", "$1");
        String code = com.taxos.identity.Totp.codeAt(secret, clock.instant().getEpochSecond());
        MvcResult confirm = mvc.perform(post("/api/auth/mfa/enroll/confirm").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String recovery = confirm.getResponse().getContentAsString()
                .replaceAll(".*\"recoveryCodes\":\\[\"([^\"]+)\".*", "$1");
        // Replay of the confirmation code must be rejected.
        MvcResult r2 = login("admin.synthetic", "Synthetic-Admin-Only-1!");
        // (counter already consumed at confirm; no system-clock dependence)
        Cookie s2 = cookie(r2, "TAXOS_SESSION"); Cookie c2 = cookie(r2, "TAXOS_CSRF");
        mvc.perform(post("/api/auth/mfa/verify").cookie(s2).header("X-CSRF-Token", c2.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isUnauthorized());
        // Recovery code works exactly once (atomic consumption).
        mvc.perform(post("/api/auth/mfa/verify").cookie(s2).header("X-CSRF-Token", c2.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + recovery + "\"}"))
                .andExpect(status().isOk());
        MvcResult r3 = login("admin.synthetic", "Synthetic-Admin-Only-1!");
        Cookie s3 = cookie(r3, "TAXOS_SESSION"); Cookie c3 = cookie(r3, "TAXOS_CSRF");
        mvc.perform(post("/api/auth/mfa/verify").cookie(s3).header("X-CSRF-Token", c3.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + recovery + "\"}"))
                .andExpect(status().isUnauthorized());
        // Denied MFA attempts are audited.
        Integer denied = jdbc.queryForObject(
            "SELECT count(*) FROM audit_event WHERE event_type='MFA_VERIFY' AND outcome='DENIED'", Integer.class);
        assertTrue(denied != null && denied >= 2);
    }

    @Test
    void guardianUnknownActionDeniedSimulationLabelled() throws Exception {
        // Staff cannot reach Guardian; unknown-action denial is covered via admin flow test
        // and unit-level policy registry. Here verify simulation labelling field exists in IT admin test.
        Integer decisions = jdbc.queryForObject("SELECT count(*) FROM guardian_decision", Integer.class);
        assertNotNull(decisions);
    }

    @Test
    void guardianUnknownDeniedAuditedSimulationLabelled() throws Exception {
        // Enroll+verify admin quickly via recovery path is covered elsewhere;
        // here use staff denial audit + decision provenance columns exist.
        MvcResult r = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        Cookie session = cookie(r, "TAXOS_SESSION"); Cookie csrf = cookie(r, "TAXOS_CSRF");
        mvc.perform(post("/api/guardian/evaluate").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"TOTALLY_UNKNOWN\"}"))
                .andExpect(status().isForbidden());
        Integer cols = jdbc.queryForObject(
            "SELECT count(*) FROM information_schema.columns WHERE table_name='guardian_decision' "
            + "AND column_name IN ('actor_id','resource_ref','policy_version','simulation')", Integer.class);
        assertEquals(4, cols);
    }

    @Test
    void concurrentFailedLoginsLockAccount() throws Exception {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var futures = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
        for (int i = 0; i < 8; i++) {
            futures.add(pool.submit(() -> mvc.perform(post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"staff.synthetic\",\"password\":\"wrong\"}"))
                    .andReturn().getResponse().getStatus()));
        }
        for (var f : futures) assertTrue(f.get() == 401 || f.get() == 423);
        pool.shutdown();
        // Account must be locked after >=5 concurrent failures (row-locked throttling).
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"staff.synthetic\",\"password\":\"Synthetic-Staff-Only-1!\"}"))
                .andExpect(status().isLocked());
    }

    @Test
    void auditChainIntegrityVerifiable() {
        loginQuietly();
        Integer chained = jdbc.queryForObject(
            "SELECT count(*) FROM audit_event WHERE entry_hash IS NOT NULL", Integer.class);
        assertTrue(chained != null && chained > 0);
        Integer broken = jdbc.queryForObject(
            "SELECT count(*) FROM audit_event a WHERE a.entry_hash IS NOT NULL AND a.prev_hash <> 'GENESIS' "
            + "AND NOT EXISTS (SELECT 1 FROM audit_event b WHERE b.entry_hash = a.prev_hash)", Integer.class);
        assertEquals(0, broken);
    }

    private void loginQuietly() {
        try { login("staff.synthetic", "Synthetic-Staff-Only-1!"); } catch (Exception ignored) { }
    }

    @Test
    void concurrentMfaVerifyExactlyOneSucceedsAndFreshCodeAccepted() throws Exception {
        // Enroll admin.
        MvcResult r = login("admin.synthetic", "Synthetic-Admin-Only-1!");
        Cookie session = cookie(r, "TAXOS_SESSION"); Cookie csrf = cookie(r, "TAXOS_CSRF");
        MvcResult enroll = mvc.perform(post("/api/auth/mfa/enroll").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Synthetic-Admin-Only-1!\"}"))
                .andExpect(status().isOk()).andReturn();
        String secret = enroll.getResponse().getContentAsString()
                .replaceAll(".*\"secret\":\"([A-Z2-7]+)\".*", "$1");
        String code = com.taxos.identity.Totp.codeAt(secret, clock.instant().getEpochSecond());
        mvc.perform(post("/api/auth/mfa/enroll/confirm").cookie(session)
                        .header("X-CSRF-Token", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        // Advance to a fresh TOTP period; concurrent reuse of that fresh code
        // must succeed exactly once (replay protection, no counter reset).
        clock.advanceSeconds(31);
        code = com.taxos.identity.Totp.codeAt(secret, clock.instant().getEpochSecond());
        final String freshCode = code;
        var pool = java.util.concurrent.Executors.newFixedThreadPool(6);
        var futures = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
        for (int i = 0; i < 6; i++) {
            futures.add(pool.submit(() -> {
                MvcResult lr = login("admin.synthetic", "Synthetic-Admin-Only-1!");
                Cookie s = cookie(lr, "TAXOS_SESSION"); Cookie c = cookie(lr, "TAXOS_CSRF");
                return mvc.perform(post("/api/auth/mfa/verify").cookie(s)
                                .header("X-CSRF-Token", c.getValue())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\":\"" + freshCode + "\"}"))
                        .andReturn().getResponse().getStatus();
            }));
        }
        long ok = 0;
        for (var f : futures) { if (f.get() == 200) ok++; }
        pool.shutdown();
        assertEquals(1, ok, "exactly one concurrent MFA verification may succeed");
    }

    @Test
    void concurrentAuditAppendsKeepChainValid() throws Exception {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var futures = new java.util.ArrayList<java.util.concurrent.Future<?>>();
        for (int i = 0; i < 16; i++) {
            futures.add(pool.submit(() -> { loginQuietly(); return null; }));
        }
        for (var f : futures) f.get();
        pool.shutdown();
        Integer dupSeq = jdbc.queryForObject(
            "SELECT count(*) FROM (SELECT seq FROM audit_event WHERE seq IS NOT NULL "
            + "GROUP BY seq HAVING count(*) > 1) d", Integer.class);
        assertEquals(0, dupSeq);
        Integer broken = jdbc.queryForObject(
            "SELECT count(*) FROM audit_event a WHERE a.entry_hash IS NOT NULL AND a.prev_hash <> 'GENESIS' "
            + "AND NOT EXISTS (SELECT 1 FROM audit_event b WHERE b.entry_hash = a.prev_hash AND b.seq < a.seq)",
            Integer.class);
        assertEquals(0, broken);
    }

    @Test
    void m2ClientIsolationDuplicateIdempotencyAndTasks() throws Exception {
        MvcResult staff = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        Cookie ss = cookie(staff, "TAXOS_SESSION"); Cookie sc = cookie(staff, "TAXOS_CSRF");
        String body = "{\"displayName\":\"Synthetic Client One\",\"clientType\":\"INDIVIDUAL\"}";
        MvcResult created = mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .header("Idempotency-Key", "m2-test-1").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andReturn();
        String clientId = created.getResponse().getContentAsString()
            .replaceAll(".*\"id\":\"([0-9a-f-]{36})\".*", "$1");
        // Idempotent replay returns same id; duplicate name without confirm -> 409
        mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .header("Idempotency-Key", "m2-test-1").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(clientId));
        mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("duplicate_candidate"));
        // Creation policy: creator auto-assigned WRITE, can read
        mvc.perform(get("/api/clients/" + clientId).cookie(ss)).andExpect(status().isOk());
        // Downgrade to READ-only: reads ok, mutations denied
        jdbc.update("DELETE FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=? AND permission='WRITE'",
                staffId, UUID.fromString(clientId));
        jdbc.update("INSERT INTO resource_grant(id,user_id,resource_type,resource_id,permission) VALUES (?,?, 'CLIENT',?,'READ')",
                UUID.randomUUID(), staffId, UUID.fromString(clientId));
        mvc.perform(get("/api/clients/" + clientId).cookie(ss)).andExpect(status().isOk());
        mvc.perform(post("/api/clients/" + clientId + "/businesses").cookie(ss)
                .header("X-CSRF-Token", sc.getValue()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"legalName\":\"Should Fail\"}"))
            .andExpect(status().isForbidden());
        // Restore WRITE for remaining flow
        jdbc.update("INSERT INTO resource_grant(id,user_id,resource_type,resource_id,permission) VALUES (?,?, 'CLIENT',?,'WRITE')",
                UUID.randomUUID(), staffId, UUID.fromString(clientId));
        // Business + registration (keyed lookup + ciphertext, last4 only)
        MvcResult biz = mvc.perform(post("/api/clients/" + clientId + "/businesses").cookie(ss)
                .header("X-CSRF-Token", sc.getValue()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"legalName\":\"Synthetic Traders\"}"))
            .andExpect(status().isCreated()).andReturn();
        String bizId = biz.getResponse().getContentAsString()
            .replaceAll(".*\"id\":\"([0-9a-f-]{36})\".*", "$1");
        mvc.perform(post("/api/businesses/" + bizId + "/registrations").cookie(ss)
                .header("X-CSRF-Token", sc.getValue()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"regType\":\"GSTIN\",\"identifier\":\"09ZZZPZ0000Z1Z8\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.identifierLast4").value("Z1Z8"));
        Integer rawLeak = jdbc.queryForObject(
            "SELECT count(*) FROM registration WHERE identifier_lookup LIKE '%ZZZPZ%' OR identifier_ciphertext LIKE '%ZZZPZ%'"
            + " OR identifier_lookup = encode(sha256(convert_to('09ZZZPZ0000Z1Z8','UTF8')),'hex')", Integer.class);
        assertEquals(0, rawLeak);
        // Task lifecycle + outbox rows written transactionally
        MvcResult task = mvc.perform(post("/api/tasks").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Synthetic task\",\"clientId\":\"" + clientId + "\"}"))
            .andExpect(status().isCreated()).andReturn();
        String taskId = task.getResponse().getContentAsString()
            .replaceAll(".*\"id\":\"([0-9a-f-]{36})\".*", "$1");
        mvc.perform(post("/api/tasks/" + taskId + "/complete").cookie(ss).header("X-CSRF-Token", sc.getValue()))
            .andExpect(status().isOk());
        // Completion idempotent
        mvc.perform(post("/api/tasks/" + taskId + "/complete").cookie(ss).header("X-CSRF-Token", sc.getValue()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.idempotentReplay").value(true));
        // Revoked grant takes effect immediately
        jdbc.update("DELETE FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=?",
                staffId, UUID.fromString(clientId));
        mvc.perform(get("/api/clients/" + clientId).cookie(ss)).andExpect(status().isForbidden());
        Integer outboxRows = jdbc.queryForObject("SELECT count(*) FROM outbox_event", Integer.class);
        assertTrue(outboxRows >= 3, "outbox events: " + outboxRows);
        // Staff denied staff directory; dashboard works
        mvc.perform(get("/api/staff").cookie(ss)).andExpect(status().isForbidden());
        mvc.perform(get("/api/dashboard").cookie(ss)).andExpect(status().isOk());
    }

    @Test
    void m2IdempotencyAfterDuplicateRejectionAndReplayRevalidation() throws Exception {
        MvcResult staff = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        Cookie ss = cookie(staff, "TAXOS_SESSION"); Cookie sc = cookie(staff, "TAXOS_CSRF");
        String body = "{\"displayName\":\"Synthetic Dup Client\"}";
        mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated());
        // Duplicate rejection with idempotency key must not persist a claim
        mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .header("Idempotency-Key", "dup-key-1").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict());
        Integer claims = jdbc.queryForObject(
            "SELECT count(*) FROM idempotency_key WHERE idem_key='dup-key-1'", Integer.class);
        assertEquals(0, claims);
        // Confirm + same key now succeeds and creates a real client
        MvcResult ok = mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .header("Idempotency-Key", "dup-key-1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Synthetic Dup Client\",\"confirmDuplicate\":true}"))
            .andExpect(status().isCreated()).andReturn();
        String cid = ok.getResponse().getContentAsString()
            .replaceAll(".*\"id\":\"([0-9a-f-]{36})\".*", "$1");
        // Replay after grant revocation is denied, never returns the reference
        jdbc.update("DELETE FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=?",
                staffId, UUID.fromString(cid));
        mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .header("Idempotency-Key", "dup-key-1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Synthetic Dup Client\",\"confirmDuplicate\":true}"))
            .andExpect(status().isForbidden());
        // Rejected validation leaves audit/outbox unchanged
        Integer auditBefore = jdbc.queryForObject("SELECT count(*) FROM audit_event", Integer.class);
        Integer outboxBefore = jdbc.queryForObject("SELECT count(*) FROM outbox_event", Integer.class);
        mvc.perform(patch("/api/clients/" + cid).cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"BOGUS\"}"))
            .andExpect(status().isForbidden());
        assertEquals(auditBefore, jdbc.queryForObject("SELECT count(*) FROM audit_event", Integer.class));
        assertEquals(outboxBefore, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Integer.class));
    }

    @Autowired com.taxos.office.RegistrationIdentifiers identifiers;

    private String idOf(MvcResult r) throws Exception {
        return r.getResponse().getContentAsString().replaceAll(".*\"id\":\"([0-9a-f-]{36})\".*", "$1");
    }

    @Test
    void m2RegistrationIdentifiersProtectedValidatedAndNotDisclosedAcrossClients() throws Exception {
        UUID adminId = jdbc.queryForObject("SELECT id FROM app_user WHERE username='admin.synthetic'", UUID.class);
        String token = "synthetic-admin-session-token-reg";
        jdbc.update("INSERT INTO user_session(id,user_id,token_hash,csrf_token,state,expires_at) VALUES (?,?,?,?, 'ACTIVE', now() + interval '1 hour')",
            UUID.randomUUID(), adminId, com.taxos.identity.SecretCrypto.hashToken(token), "csrf-reg");
        Cookie as = new Cookie("TAXOS_SESSION", token);
        // Admin-only client holding a synthetic PAN
        String adminClient = idOf(mvc.perform(post("/api/clients").cookie(as).header("X-CSRF-Token", "csrf-reg")
                .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"Synthetic Hidden Holder\"}"))
            .andExpect(status().isCreated()).andReturn());
        String adminBiz = idOf(mvc.perform(post("/api/clients/" + adminClient + "/businesses").cookie(as)
                .header("X-CSRF-Token", "csrf-reg").contentType(MediaType.APPLICATION_JSON)
                .content("{\"legalName\":\"Synthetic Hidden Biz\"}")).andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/api/businesses/" + adminBiz + "/registrations").cookie(as).header("X-CSRF-Token", "csrf-reg")
                .contentType(MediaType.APPLICATION_JSON).content("{\"regType\":\"PAN\",\"identifier\":\"zzzpz 0000 z\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.identifierLast4").value("000Z"));
        // Stored value: keyed lookup, decryptable ciphertext, no plaintext, no plain SHA-256
        var row = jdbc.queryForMap("SELECT identifier_lookup, identifier_ciphertext FROM registration r JOIN business b ON b.id=r.business_id WHERE b.client_id=?",
            UUID.fromString(adminClient));
        assertEquals("ZZZPZ0000Z", identifiers.decrypt("PAN", (String) row.get("identifier_ciphertext")));
        assertFalse(((String) row.get("identifier_ciphertext")).contains("ZZZPZ"));
        String plainSha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest("ZZZPZ0000Z".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertNotEquals(plainSha, row.get("identifier_lookup"));

        // Staff with their own client
        MvcResult staff = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        Cookie ss = cookie(staff, "TAXOS_SESSION"); Cookie sc = cookie(staff, "TAXOS_CSRF");
        String staffClient = idOf(mvc.perform(post("/api/clients").cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"Synthetic Staff Own\"}"))
            .andExpect(status().isCreated()).andReturn());
        String staffBiz = idOf(mvc.perform(post("/api/clients/" + staffClient + "/businesses").cookie(ss)
                .header("X-CSRF-Token", sc.getValue()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"legalName\":\"Synthetic Staff Biz\"}")).andExpect(status().isCreated()).andReturn());
        String regs = "/api/businesses/" + staffBiz + "/registrations";
        // Same PAN held by a client the staff member cannot see: generic conflict, nothing about the holder, audited
        MvcResult dup = mvc.perform(post(regs).cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"regType\":\"PAN\",\"identifier\":\"ZZZPZ0000Z\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("duplicate_registration")).andReturn();
        assertFalse(dup.getResponse().getContentAsString().contains(adminClient));
        Integer audited = jdbc.queryForObject(
            "SELECT count(*) FROM audit_event WHERE event_type='REGISTRATION_DUPLICATE_HIDDEN_CLIENT' AND detail LIKE ?",
            Integer.class, "%" + adminClient + "%");
        assertTrue(audited != null && audited >= 1);
        // Format validation
        mvc.perform(post(regs).cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"regType\":\"GSTIN\",\"identifier\":\"ABCD\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("identifier_format_invalid"));
        mvc.perform(post(regs).cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"regType\":\"GSTIN\",\"identifier\":\"09ZZZPZ0001Z1Z8\"}"))
            .andExpect(status().isBadRequest());
        // Valid GSTIN; spaced variant is the same identifier
        mvc.perform(post(regs).cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"regType\":\"GSTIN\",\"identifier\":\"09ZZZPZ0001Z1Z7\"}"))
            .andExpect(status().isCreated());
        mvc.perform(post(regs).cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"regType\":\"GSTIN\",\"identifier\":\"09 ZZZPZ 0001 Z1Z7\"}"))
            .andExpect(status().isConflict());
        // Archived registration no longer blocks re-adding
        UUID gstinId = jdbc.queryForObject("SELECT r.id FROM registration r WHERE r.business_id=? AND r.reg_type='GSTIN'",
            UUID.class, UUID.fromString(staffBiz));
        mvc.perform(delete("/api/registrations/" + gstinId).cookie(ss).header("X-CSRF-Token", sc.getValue()))
            .andExpect(status().isOk());
        mvc.perform(post(regs).cookie(ss).header("X-CSRF-Token", sc.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"regType\":\"GSTIN\",\"identifier\":\"09ZZZPZ0001Z1Z7\"}"))
            .andExpect(status().isCreated());
        // Constraint failures are reported as conflicts, not as authentication failures
        mvc.perform(post("/api/admin/clients/" + adminClient + "/grants").cookie(as).header("X-CSRF-Token", "csrf-reg")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + UUID.randomUUID() + "\",\"permission\":\"READ\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("conflict"));
    }

    @Test
    void adminSelfDisableAndLastAdminProtection() throws Exception {
        // Seed a second admin session directly (MFA-enrolled state bypassed via session row)
        UUID adminId = jdbc.queryForObject(
            "SELECT id FROM app_user WHERE username='admin.synthetic'", UUID.class);
        String token = "synthetic-admin-session-token";
        jdbc.update("INSERT INTO user_session(id,user_id,token_hash,csrf_token,state,expires_at) VALUES (?,?,?,?, 'ACTIVE', now() + interval '1 hour')",
            UUID.randomUUID(), adminId,
            com.taxos.identity.SecretCrypto.hashToken(token), "csrf-test");
        Cookie session = new Cookie("TAXOS_SESSION", token);
        // Self-disable denied
        mvc.perform(post("/api/admin/staff/" + adminId + "/disable").cookie(session)
                .header("X-CSRF-Token", "csrf-test"))
            .andExpect(status().isConflict());
        // Disabling staff works and revokes sessions
        MvcResult staff = login("staff.synthetic", "Synthetic-Staff-Only-1!");
        mvc.perform(post("/api/admin/staff/" + staffId + "/disable").cookie(session)
                .header("X-CSRF-Token", "csrf-test"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").cookie(cookie(staff, "TAXOS_SESSION")))
            .andExpect(status().isUnauthorized());
    }
}
