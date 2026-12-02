package com.societyos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.security.JwtTokenService;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EndToEndPlatformIntegrationTest {

    private static final @NonNull MediaType APPLICATION_JSON = new MediaType("application", "json");
    private static final String HEADER_AUTH = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String JSON_DATA_NODE = "$.data";
    private static final String JSON_DATA_STATUS = "$.data.status";
    private static final String JSON_ERROR_CODE = "$.error.code";
    private static final String PATH_FACILITY_BOOKINGS = "/api/v1/facility-bookings";
    private static final String PATH_LEDGER = "/api/v1/accounting/ledger";
    private static final String PATH_NOC_REQUESTS = "/api/v1/noc-requests";
    private static final String PATH_EMERGENCY_INCIDENTS = "/api/v1/emergency/incidents";
    private static final String KEY_ACCOUNT_CODE = "accountCode";
    private static final String KEY_DEBIT = "debit";
    private static final String KEY_CREDIT = "credit";
    private static final String ROLE_RESIDENT_OWNER = "RESIDENT_OWNER";
    private static final String ROLE_SOCIETY_ADMIN = "SOCIETY_ADMIN";
    private static final String ROHAN_USER_ID = "33333333-3333-4333-8333-000000000001";
    private static final String VIKRAM_GUARD_ID = "33333333-3333-4333-8333-000000000005";
    private static final String MEERA_TREASURER_ID = "33333333-3333-4333-8333-000000000007";
    private static final String SURESH_ADMIN_ID = "33333333-3333-4333-8333-000000000008";
    private static final String SUPER_ADMIN_ID = "33333333-3333-4333-8333-000000000099";
    private static final String PALM_GROVE_ID = "11111111-1111-4111-8111-000000000001";
    private static final String UNIT_A101_ID = "55555555-5555-4555-8555-000000000101";
    private static final String UNIT_ADMIN_B202_ID = "55555555-5555-4555-8555-000000000202";
    private static final String BANQUET_FACILITY_ID = "88888888-8888-4888-8888-000000000001";
    private static final String HARDWARE_API_SECRET = "super-secret-token-9876";

    @NonNull
    private static String nonNull(String value) {
        return DbSupport.nonNull(value, "payload");
    }

    @NonNull
    private static <T> Matcher<T> nonNullMatcher(Matcher<T> matcher) {
        return DbSupport.nonNull(matcher, "matcher");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private DbSupport db;

    private String tokenFor(String userId, String role, String unitId) {
        return jwtTokenService.createAccessToken(unitId != null
            ? Map.of("sub", userId, "societyId", PALM_GROVE_ID, "unitId", unitId, "role", role)
            : Map.of("sub", userId, "societyId", PALM_GROVE_ID, "role", role));
    }

    @Test
    void crossTenantIsolation_rejectsUnauthorizedSocietyAccess() throws Exception {
        String rohanJwt = tokenFor(ROHAN_USER_ID, ROLE_RESIDENT_OWNER, UNIT_A101_ID);
        mockMvc.perform(get("/api/v1/societies/greenwood-heights/units")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .header("X-Society-Id", "greenwood-heights"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/dashboard")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt))
            .andExpect(status().isForbidden());
    }

    @Test
    void visitorLifecycleAndOfflineGateSync_enforcesConflictsAndDeduplication() throws Exception {
        String rohanJwt = tokenFor(ROHAN_USER_ID, ROLE_RESIDENT_OWNER, UNIT_A101_ID);
        String guardJwt = tokenFor(VIKRAM_GUARD_ID, "SECURITY_GUARD", null);

        var passRes = mockMvc.perform(post("/api/v1/visitors")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .header("Idempotency-Key", "idem-vis-e2e-1")
                .contentType(APPLICATION_JSON)
                .content("{\"visitorName\":\"E2E Guest\",\"visitorPhone\":\"+919988776655\",\"visitorType\":\"GUEST\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.passCode").exists())
            .andReturn();

        String passId = objectMapper.readTree(passRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/visitors/" + passId + "/cancel")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("CANCELLED"));

        String syncPayload = nonNull(objectMapper.writeValueAsString(Map.of(
            "items", List.of(
                Map.of("clientEventId", "offline-ev-1", "gateName", "Main Gate", "actionType", "CHECK_IN", "personName", "Walk-in Plumber", "unitLabel", "A-101"),
                Map.of("clientEventId", "offline-ev-2", "gateName", "Main Gate", "actionType", "CHECK_IN", "passId", passId, "personName", "E2E Guest", "unitLabel", "A-101")
            )
        )));

        mockMvc.perform(post("/api/v1/gate/offline-queue/sync")
                .header(HEADER_AUTH, BEARER_PREFIX + guardJwt)
                .contentType(APPLICATION_JSON)
                .content(syncPayload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.syncedCount").value(1))
            .andExpect(jsonPath("$.data.conflictCount").value(1))
            .andExpect(jsonPath("$.data.conflicts[0].conflictReason").value("PASS_CANCELLED"));
    }

    @Test
    void facilityBooking_preventsOverlappingSlotAndFreesOnCancel() throws Exception {
        String rohanJwt = tokenFor(ROHAN_USER_ID, ROLE_RESIDENT_OWNER, UNIT_A101_ID);
        String bookingDate = LocalDate.now().plusDays(15).toString();

        var first = mockMvc.perform(post(PATH_FACILITY_BOOKINGS)
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .contentType(APPLICATION_JSON)
                .content(facilityBookingJson(bookingDate, "10:00", "12:00", "Birthday")))
            .andExpect(status().isCreated())
            .andReturn();

        String bookingId = objectMapper.readTree(first.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post(PATH_FACILITY_BOOKINGS)
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .contentType(APPLICATION_JSON)
                .content(facilityBookingJson(bookingDate, "11:00", "13:00", "Overlap")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath(JSON_ERROR_CODE).value("SLOT_ALREADY_BOOKED"));

        mockMvc.perform(post(PATH_FACILITY_BOOKINGS + "/" + bookingId + "/cancel")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt))
            .andExpect(status().isOk());

        mockMvc.perform(post(PATH_FACILITY_BOOKINGS)
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .contentType(APPLICATION_JSON)
                .content(facilityBookingJson(bookingDate, "11:00", "13:00", "Rebooked")))
            .andExpect(status().isCreated());
    }

    @NonNull
    private String facilityBookingJson(String bookingDate, String startTime, String endTime, String purpose) throws Exception {
        return nonNull(objectMapper.writeValueAsString(Map.of(
            "facilityId", BANQUET_FACILITY_ID,
            "bookingDate", bookingDate,
            "startTime", startTime,
            "endTime", endTime,
            "purpose", purpose
        )));
    }

    @Test
    void accountingGlNocGateAndReconciliation_enforcesAllFinancialInvariants() throws Exception {
        String treasurerJwt = tokenFor(MEERA_TREASURER_ID, "TREASURER", "55555555-5555-4555-8555-000000000301");
        String adminJwt = tokenFor(SURESH_ADMIN_ID, ROLE_SOCIETY_ADMIN, UNIT_ADMIN_B202_ID);
        String rohanJwt = tokenFor(ROHAN_USER_ID, ROLE_RESIDENT_OWNER, UNIT_A101_ID);

        // Unbalanced GL entry must be rejected (422)
        String unbalancedGl = nonNull(objectMapper.writeValueAsString(Map.of(
            "description", "Invalid GL",
            "lines", List.of(
                Map.of(KEY_ACCOUNT_CODE, "1020", KEY_DEBIT, 1000, KEY_CREDIT, 0),
                Map.of(KEY_ACCOUNT_CODE, "4010", KEY_DEBIT, 0, KEY_CREDIT, 500)
            )
        )));
        mockMvc.perform(post(PATH_LEDGER)
                .header(HEADER_AUTH, BEARER_PREFIX + treasurerJwt)
                .contentType(APPLICATION_JSON)
                .content(unbalancedGl))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath(JSON_ERROR_CODE).value("UNBALANCED_LEDGER_ENTRY"));

        // Balanced GL entry + Reversal
        String balancedGl = nonNull(objectMapper.writeValueAsString(Map.of(
            "description", "Clubhouse deposit adjustment",
            "lines", List.of(
                Map.of(KEY_ACCOUNT_CODE, "1020", KEY_DEBIT, 2500, KEY_CREDIT, 0),
                Map.of(KEY_ACCOUNT_CODE, "2010", KEY_DEBIT, 0, KEY_CREDIT, 2500)
            )
        )));
        var glRes = mockMvc.perform(post(PATH_LEDGER)
                .header(HEADER_AUTH, BEARER_PREFIX + treasurerJwt)
                .contentType(APPLICATION_JSON)
                .content(balancedGl))
            .andExpect(status().isCreated())
            .andReturn();
        String txId = objectMapper.readTree(glRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post(PATH_LEDGER + "/" + txId + "/reverse")
                .header(HEADER_AUTH, BEARER_PREFIX + treasurerJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"reason\":\"Audit test reversal\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.totalDebit").value(2500));

        // NOC for unit A-101 must fail with 422 while bill is unpaid, then succeed after bill payment, and verify publicly
        var nocRes = mockMvc.perform(post(PATH_NOC_REQUESTS)
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"nocType\":\"PASSPORT_AND_ADDRESS\",\"purpose\":\"Passport Renewal\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("BLOCKED_BY_DUES"))
            .andReturn();
        String nocId = objectMapper.readTree(nocRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post(PATH_NOC_REQUESTS + "/" + nocId + "/approve")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath(JSON_ERROR_CODE).value("DUES_CLEARANCE_REQUIRED"));

        mockMvc.perform(post("/api/v1/payments")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"billId\":\"99999999-9999-4999-8999-100000000101\",\"amount\":5200,\"paymentMode\":\"UPI\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("COMPLETED"));

        var approvedNoc = mockMvc.perform(post(PATH_NOC_REQUESTS + "/" + nocId + "/approve")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("ISSUED"))
            .andReturn();
        String vcode = objectMapper.readTree(approvedNoc.getResponse().getContentAsString()).path("data").path("verification_code").asText();

        mockMvc.perform(get("/api/v1/public/verify/" + vcode))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.valid").value(true));

        // Direct mutation on immutable ledger_transaction must throw SQL exception (trigger enforced)
        assertThrows(Exception.class, () ->
            db.update("DELETE FROM ledger_transaction WHERE id = :id::uuid", Map.of("id", txId)));
    }

    @Test
    void configurableHardwareEngine_acceptsAnyVendorCustomMappingAndWebhook() throws Exception {
        String adminJwt = tokenFor(SURESH_ADMIN_ID, ROLE_SOCIETY_ADMIN, UNIT_ADMIN_B202_ID);

        mockMvc.perform(get("/api/v1/hardware/vendor-templates")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(nonNullMatcher(org.hamcrest.Matchers.greaterThanOrEqualTo(10))));

        String customDeviceBody = nonNull(objectMapper.writeValueAsString(Map.ofEntries(
            Map.entry("deviceCode", "DEV-CUSTOM-ANPR-99"),
            Map.entry("name", "East Gate Uniview ANPR"),
            Map.entry("deviceType", "ANPR_CAMERA"),
            Map.entry("vendorName", "Uniview"),
            Map.entry("modelName", "IPC-HFW-ANPR"),
            Map.entry("protocol", "REST_WEBHOOK"),
            Map.entry("endpointUrl", "https://uniview-gw.palmgrove.local/api"),
            Map.entry("authType", "API_KEY"),
            Map.entry("credentialSecret", HARDWARE_API_SECRET),
            Map.entry("location", "East Gate Lane 2"),
            Map.entry("payloadMapping", Map.of("plateField", "vehicle.meta.plate", "confidenceField", "vehicle.meta.score"))
        )));

        var created = mockMvc.perform(post("/api/v1/hardware/devices")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt)
                .contentType(APPLICATION_JSON)
                .content(customDeviceBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.vendorName").value("Uniview"))
            .andExpect(jsonPath("$.data.credentialRefMasked").value("key_***9876"))
            .andReturn();

        JsonNode devJson = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        assertFalse(devJson.toString().contains(HARDWARE_API_SECRET), "Raw credential must never leak in API responses");
        String deviceId = devJson.path("id").asText();

        mockMvc.perform(post("/api/v1/hardware/webhooks/DEV-CUSTOM-ANPR-99")
                .contentType(APPLICATION_JSON)
                .content("{\"vehicle\":{\"meta\":{\"plate\":\"MH12DE5555\",\"score\":96}}}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath(JSON_ERROR_CODE).value("INVALID_HARDWARE_SIGNATURE"));

        mockMvc.perform(post("/api/v1/hardware/webhooks/DEV-CUSTOM-ANPR-99")
                .header("X-Hardware-Api-Key", HARDWARE_API_SECRET)
                .contentType(APPLICATION_JSON)
                .content("{\"vehicle\":{\"meta\":{\"plate\":\"MH12DE5555\",\"score\":96}}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accepted").value(true))
            .andExpect(jsonPath("$.data.normalized.plateField").value("MH12DE5555"));

        mockMvc.perform(post("/api/v1/hardware/devices/" + deviceId + "/test")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"command\":\"STATUS\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("EXECUTED"));
    }

    @Test
    void emergencyGovernanceAndSuperAdmin_completeEndToEndWorkflows() throws Exception {
        String rohanJwt = tokenFor(ROHAN_USER_ID, ROLE_RESIDENT_OWNER, UNIT_A101_ID);
        String guardJwt = tokenFor(VIKRAM_GUARD_ID, "SECURITY_GUARD", null);
        String superJwt = tokenFor(SUPER_ADMIN_ID, "SUPER_ADMIN", null);

        var sos = mockMvc.perform(post(PATH_EMERGENCY_INCIDENTS)
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"emergencyType\":\"MEDICAL\",\"location\":\"Tower A Lift 2\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        String incidentId = objectMapper.readTree(sos.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post(PATH_EMERGENCY_INCIDENTS + "/" + incidentId + "/acknowledge")
                .header(HEADER_AUTH, BEARER_PREFIX + guardJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("ACKNOWLEDGED"));

        mockMvc.perform(post(PATH_EMERGENCY_INCIDENTS + "/" + incidentId + "/escalate")
                .header(HEADER_AUTH, BEARER_PREFIX + guardJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"reason\":\"Ambulance dispatch needed\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.escalationLevel").value(2));

        // SuperAdmin support ticket escalation + DR backup verify
        mockMvc.perform(get("/api/v1/platform/dashboard")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.systemHealth").value("HEALTHY"));

        mockMvc.perform(post("/api/v1/platform/backups/verify")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.verification_status").value("VERIFIED"));
    }

    @Test
    void splitModuleRoutesAndReporting_workEndToEndWithoutUriSniffing() throws Exception {
        String rohanJwt = tokenFor(ROHAN_USER_ID, ROLE_RESIDENT_OWNER, UNIT_A101_ID);
        String adminJwt = tokenFor(SURESH_ADMIN_ID, ROLE_SOCIETY_ADMIN, UNIT_ADMIN_B202_ID);
        String treasurerJwt = tokenFor(MEERA_TREASURER_ID, "TREASURER", null);

        // 1. Real GST return calculation from live billed taxes and taxable bases
        mockMvc.perform(post("/api/v1/accounting/tax/returns/generate")
                .header(HEADER_AUTH, BEARER_PREFIX + treasurerJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"taxType\":\"GST\",\"periodLabel\":\"2026-Q4\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.tax_type").value("GST"))
            .andExpect(jsonPath("$.data.taxable_amount").isNumber());

        mockMvc.perform(get("/api/v1/accounting/tax/gst-returns")
                .header(HEADER_AUTH, BEARER_PREFIX + treasurerJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_NODE).isArray());

        // 2. Split Communications complaint lifecycle (explicit resolve & reopen routes)
        var complaintRes = mockMvc.perform(post("/api/v1/complaints")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"category\":\"PLUMBING\",\"title\":\"Pressure valve check\",\"description\":\"Tower A riser 2 pressure drop\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("OPEN"))
            .andReturn();
        String complaintId = objectMapper.readTree(complaintRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/complaints/" + complaintId + "/resolve")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.success").value(true));

        mockMvc.perform(get("/api/v1/complaints/" + complaintId)
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("RESOLVED"));

        // 3. Split Workforce attendance reporting & review queries (real SQL aggregations)
        mockMvc.perform(get("/api/v1/attendance/reports/monthly")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_NODE).isArray());

        mockMvc.perform(get("/api/v1/attendance/review/duplicates")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_NODE).isArray());

        // 4. Split Community Connect settings & Hardware dead-letter listing
        mockMvc.perform(get("/api/v1/inter-flat/settings")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_NODE).isMap());

        mockMvc.perform(get("/api/v1/hardware/dead-letters")
                .header(HEADER_AUTH, BEARER_PREFIX + adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_DATA_NODE).isArray());
    }

    @Test
    void multiSocietyOnboarding_gokhaleParkAndRohanAnanta_isolateAdminsUnitsAndPackages() throws Exception {
        String superJwt = tokenFor(SUPER_ADMIN_ID, "SUPER_ADMIN", null);

        // 1. Public self-registration for Gokhale Park (Nashik) and Rohan Ananta (Pune)
        var gokhaleDraftRes = mockMvc.perform(post("/api/v1/public/societies/register-request")
                .contentType(APPLICATION_JSON)
                .content("""
                    {
                      "societyName": "Gokhale Park",
                      "societyType": "RESIDENTIAL_APARTMENT",
                      "city": "Nashik",
                      "state": "Maharashtra",
                      "address": "Gangapur Road, Nashik",
                      "numberOfTowersWings": 3,
                      "approximateUnitCount": 140,
                      "primaryContactName": "Amol Deshmukh",
                      "primaryContactMobile": "9822001122",
                      "primaryContactEmail": "amol@gokhalepark.in",
                      "enabledModuleTemplate": "FULL_ENTERPRISE"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("REVIEW"))
            .andReturn();
        String gokhaleDraftId = objectMapper.readTree(gokhaleDraftRes.getResponse().getContentAsString()).path("data").path("id").asText();

        var rohanAnantaDraftRes = mockMvc.perform(post("/api/v1/public/societies/register-request")
                .contentType(APPLICATION_JSON)
                .content("""
                    {
                      "societyName": "Rohan Ananta",
                      "societyType": "RESIDENTIAL_APARTMENT",
                      "city": "Pune",
                      "state": "Maharashtra",
                      "address": "Tathawade, Pune",
                      "numberOfTowersWings": 4,
                      "approximateUnitCount": 260,
                      "primaryContactName": "Kiran Joshi",
                      "primaryContactMobile": "9822003344",
                      "primaryContactEmail": "kiran@rohanananta.in",
                      "enabledModuleTemplate": "STARTER"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath(JSON_DATA_STATUS).value("REVIEW"))
            .andReturn();
        String rohanAnantaDraftId = objectMapper.readTree(rohanAnantaDraftRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 2. Product Owner (SUPER_ADMIN) activates both drafts -> creates societies, SOCIETY_ADMINs, towers, GL & flags
        var gokhaleActivated = mockMvc.perform(post("/api/v1/platform/onboarding-drafts/" + gokhaleDraftId + "/activate")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.activated").value(true))
            .andExpect(jsonPath("$.data.adminRole").value(ROLE_SOCIETY_ADMIN))
            .andExpect(jsonPath("$.data.towersCreated").value(3))
            .andExpect(jsonPath("$.data.glAccountsSeeded").value(9))
            .andReturn();
        String gokhaleId = objectMapper.readTree(gokhaleActivated.getResponse().getContentAsString()).path("data").path("societyId").asText();

        var rohanActivated = mockMvc.perform(post("/api/v1/platform/onboarding-drafts/" + rohanAnantaDraftId + "/activate")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.activated").value(true))
            .andExpect(jsonPath("$.data.packageTemplate").value("STARTER"))
            .andReturn();
        String rohanAnantaId = objectMapper.readTree(rohanActivated.getResponse().getContentAsString()).path("data").path("societyId").asText();

        // 3. Public directory discovers newly activated societies
        mockMvc.perform(get("/api/v1/public/societies?query=Gokhale"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].name").value("Gokhale Park"))
            .andExpect(jsonPath("$.data.items[0].city").value("Nashik"));

        // 4. Gokhale Park's new admin logs in via OTP -> auto-routed to Gokhale Park SOCIETY_ADMIN context
        var otpReq = mockMvc.perform(post("/api/v1/auth/otp/request")
                .contentType(APPLICATION_JSON)
                .content("{\"mobileNumber\":\"9822001122\"}"))
            .andExpect(status().isOk())
            .andReturn();
        String challengeId = objectMapper.readTree(otpReq.getResponse().getContentAsString()).path("data").path("challengeId").asText();
        db.update(
            "UPDATE otp_challenge SET otp_hash = :hash WHERE id = :id::uuid",
            Map.of("hash", DbSupport.sha256Hex("654321"), "id", challengeId)
        );

        var otpVerify = mockMvc.perform(post("/api/v1/auth/otp/verify")
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of(
                    "challengeId", challengeId,
                    "mobileNumber", "9822001122",
                    "otp", "654321"
                )))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.isNewUser").value(false))
            .andExpect(jsonPath("$.data.session.societyId").value(gokhaleId))
            .andExpect(jsonPath("$.data.session.societyName").value("Gokhale Park"))
            .andExpect(jsonPath("$.data.session.role").value(ROLE_SOCIETY_ADMIN))
            .andExpect(jsonPath("$.data.session.memberships[0].societyName").value("Gokhale Park"))
            .andReturn();
        String gokhaleAdminJwt = objectMapper.readTree(otpVerify.getResponse().getContentAsString())
            .path("data").path("session").path("token").asText();

        // 5. Gokhale Park admin manages their own society, but is blocked from Rohan Ananta
        mockMvc.perform(put("/api/v1/societies/" + gokhaleId)
                .header(HEADER_AUTH, BEARER_PREFIX + gokhaleAdminJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"name\":\"Gokhale Park Co-op\",\"totalUnits\":145}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("Gokhale Park Co-op"));

        mockMvc.perform(post("/api/v1/admin/units")
                .header(HEADER_AUTH, BEARER_PREFIX + gokhaleAdminJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"unitNumber\":\"GP-A101\",\"wing\":\"A\",\"floor\":1,\"unitType\":\"3BHK\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.unitNumber").value("GP-A101"));

        mockMvc.perform(get("/api/v1/societies/" + rohanAnantaId)
                .header(HEADER_AUTH, BEARER_PREFIX + gokhaleAdminJwt))
            .andExpect(status().isForbidden());

        // 5b. Rohan Ananta (STARTER) exposes Included vs Missing entitlements & blocks disabled modules
        var rohanOtpReq = mockMvc.perform(post("/api/v1/auth/otp/request")
                .contentType(APPLICATION_JSON)
                .content("{\"mobileNumber\":\"9822003344\"}"))
            .andExpect(status().isOk())
            .andReturn();
        String rohanChallengeId = objectMapper.readTree(rohanOtpReq.getResponse().getContentAsString())
            .path("data").path("challengeId").asText();
        db.update(
            "UPDATE otp_challenge SET otp_hash = :hash WHERE id = :id::uuid",
            Map.of("hash", DbSupport.sha256Hex("654321"), "id", rohanChallengeId)
        );
        var rohanOtpVerify = mockMvc.perform(post("/api/v1/auth/otp/verify")
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of(
                    "challengeId", rohanChallengeId,
                    "mobileNumber", "9822003344",
                    "otp", "654321"
                )))))
            .andExpect(status().isOk())
            .andReturn();
        String rohanAdminJwt = objectMapper.readTree(rohanOtpVerify.getResponse().getContentAsString())
            .path("data").path("session").path("token").asText();

        mockMvc.perform(get("/api/v1/features/my")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanAdminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.planCode").value("STARTER"))
            .andExpect(jsonPath("$.data.flagsMap['resident.visitorPasses']").value(true))
            .andExpect(jsonPath("$.data.flagsMap['resident.facilityBooking']").value(false))
            .andExpect(jsonPath("$.data.flagsMap['facilityBooking']").value(false));

        mockMvc.perform(get("/api/v1/facilities")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanAdminJwt))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error.code").value("FEATURE_DISABLED"));

        mockMvc.perform(put("/api/v1/admin/features")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanAdminJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"flagKey\":\"resident.facilityBooking\",\"enabled\":true,\"category\":\"MODULE\"}"))
            .andExpect(status().isForbidden());

        // 6. Product Owner invites a Treasurer for Rohan Ananta and upgrades package template
        mockMvc.perform(post("/api/v1/platform/societies/" + rohanAnantaId + "/admins")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Sneha Kulkarni\",\"mobileNumber\":\"9822005566\",\"email\":\"sneha@rohanananta.in\",\"role\":\"TREASURER\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.role").value("TREASURER"));

        mockMvc.perform(put("/api/v1/platform/societies/" + rohanAnantaId + "/features")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"packageTemplate\":\"GROWTH\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.packageTemplate").value("GROWTH"));

        // 7. After GROWTH upgrade, facilities unlock immediately while PRO emergency remains missing
        mockMvc.perform(get("/api/v1/features/my")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanAdminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.planCode").value("GROWTH"))
            .andExpect(jsonPath("$.data.flagsMap['resident.facilityBooking']").value(true))
            .andExpect(jsonPath("$.data.flagsMap['facilityBooking']").value(true))
            .andExpect(jsonPath("$.data.flagsMap['resident.emergency']").value(false));

        mockMvc.perform(get("/api/v1/facilities")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanAdminJwt))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/emergency/incidents")
                .header(HEADER_AUTH, BEARER_PREFIX + rohanAdminJwt))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error.code").value("FEATURE_DISABLED"));
    }

    @Test
    void societyAdminGeneratesUsers_uploadsEncryptedDocsOnBehalf_andReflectsBackgroundVerificationFlags() throws Exception {
        String superJwt = tokenFor(SUPER_ADMIN_ID, "SUPER_ADMIN", null);

        // 1. Create unit A-502 & generate Flat Owner + Tenant via Society Admin API
        var unitRes = mockMvc.perform(post("/api/v1/admin/units")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"unitNumber\":\"A-502\",\"wing\":\"A\",\"floor\":5,\"unitType\":\"3BHK\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        String unitId = objectMapper.readTree(unitRes.getResponse().getContentAsString()).path("data").path("id").asText();

        var ownerRes = mockMvc.perform(post("/api/v1/admin/residents")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt)
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Asha Deshmukh",
                    "mobileNumber", "9823001100",
                    "email", "asha@example.in",
                    "role", "OWNER",
                    "unitNumber", "A-502"
                )))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.role").value("RESIDENT_OWNER"))
            .andExpect(jsonPath("$.data.loginReadyForOtp").value(true))
            .andReturn();
        String ownerPhone = objectMapper.readTree(ownerRes.getResponse().getContentAsString()).path("data").path("phone").asText();

        var tenantRes = mockMvc.perform(post("/api/v1/admin/residents")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt)
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Vikram Kulkarni",
                    "mobileNumber", "9823002200",
                    "email", "vikram@example.in",
                    "role", "TENANT",
                    "unitNumber", "A-502"
                )))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.role").value("RESIDENT_TENANT"))
            .andReturn();
        String tenantMembershipId = objectMapper.readTree(tenantRes.getResponse().getContentAsString()).path("data").path("id").asText();
        String tenantPhone = objectMapper.readTree(tenantRes.getResponse().getContentAsString()).path("data").path("phone").asText();

        // Admin cannot escalate & create SUPER_ADMIN
        mockMvc.perform(post("/api/v1/admin/residents")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt)
                .contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Rogue\",\"mobileNumber\":\"9823009999\",\"role\":\"SUPER_ADMIN\"}"))
            .andExpect(status().isForbidden());

        // 2. Society Admin uploads a valid multi-layer encrypted PDF on behalf of Tenant
        byte[] samplePdfBytes;
        try (var pdfDoc = new org.apache.pdfbox.pdmodel.PDDocument();
             var baos = new java.io.ByteArrayOutputStream()) {
            pdfDoc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdfDoc.save(baos);
            samplePdfBytes = baos.toByteArray();
        }
        String pdfBase64 = java.util.Base64.getEncoder().encodeToString(samplePdfBytes);

        var uploadRes = mockMvc.perform(post("/api/v1/admin/residents/" + tenantMembershipId + "/documents")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt)
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of(
                    "title", "Registered Lease Agreement A-502",
                    "category", "RENT_AGREEMENT",
                    "fileName", "lease_a502.pdf",
                    "mimeType", "application/pdf",
                    "unitId", unitId,
                    "contentBase64", pdfBase64,
                    "verifySynchronously", true
                )))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.uploadedOnBehalf").value(true))
            .andExpect(jsonPath("$.data.isEncrypted").value(true))
            .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
            .andExpect(jsonPath("$.data.verificationFlag").value("VERIFIED_AUTHENTIC"))
            .andReturn();
        String docId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 3. Download endpoint decrypts multi-layer envelope cleanly back to exact PDF bytes
        var downloadResult = mockMvc.perform(get("/api/v1/documents/" + docId + "/download")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt))
            .andExpect(status().isOk())
            .andReturn();
        org.junit.jupiter.api.Assertions.assertArrayEquals(samplePdfBytes, downloadResult.getResponse().getContentAsByteArray());

        // 4. Flat Owner & Tenant Resident BOTH see verified status flag & notifications, plus Society Admin queue
        String ownerJwt = loginViaOtp(ownerPhone);
        mockMvc.perform(get("/api/v1/documents/" + docId)
                .header(HEADER_AUTH, BEARER_PREFIX + ownerJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
            .andExpect(jsonPath("$.data.verificationFlag").value("VERIFIED_AUTHENTIC"));

        String tenantJwt = loginViaOtp(tenantPhone);
        mockMvc.perform(get("/api/v1/documents/" + docId)
                .header(HEADER_AUTH, BEARER_PREFIX + tenantJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
            .andExpect(jsonPath("$.data.verificationFlag").value("VERIFIED_AUTHENTIC"));

        mockMvc.perform(get("/api/v1/admin/documents/verification?status=VERIFIED")
                .header(HEADER_AUTH, BEARER_PREFIX + superJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[?(@.id=='" + docId + "')].verificationFlag").exists());

        // 5. Suspicious script/spoofed payload uploaded by tenant is REJECTED with SECURITY_RISK_BLOCKED flag
        String unsafeB64 = java.util.Base64.getEncoder().encodeToString("<script>alert('xss')</script>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/resident/household/documents")
                .header(HEADER_AUTH, BEARER_PREFIX + tenantJwt)
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of(
                    "title", "Unsafe Spoofed File",
                    "category", "TENANT_KYC",
                    "fileName", "payload.sh",
                    "mimeType", "application/x-sh",
                    "contentBase64", unsafeB64,
                    "verifySynchronously", true
                )))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.verificationStatus").value("REJECTED"))
            .andExpect(jsonPath("$.data.verificationFlag").value("SECURITY_RISK_BLOCKED"));
    }

    private String loginViaOtp(String phone) throws Exception {
        var req = mockMvc.perform(post("/api/v1/auth/otp/request")
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of("mobileNumber", phone)))))
            .andExpect(status().isOk())
            .andReturn();
        String challengeId = objectMapper.readTree(req.getResponse().getContentAsString()).path("data").path("challengeId").asText();
        db.update(
            "UPDATE otp_challenge SET otp_hash = :hash WHERE id = :id::uuid",
            Map.of("hash", DbSupport.sha256Hex("654321"), "id", challengeId)
        );
        var verify = mockMvc.perform(post("/api/v1/auth/otp/verify")
                .contentType(APPLICATION_JSON)
                .content(nonNull(objectMapper.writeValueAsString(Map.of(
                    "challengeId", challengeId,
                    "mobileNumber", phone,
                    "otp", "654321"
                )))))
            .andExpect(status().isOk())
            .andReturn();
        return objectMapper.readTree(verify.getResponse().getContentAsString()).path("data").path("session").path("token").asText();
    }
}
