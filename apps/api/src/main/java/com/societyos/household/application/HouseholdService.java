package com.societyos.household.application;

import com.societyos.communications.application.DocumentVaultService;
import com.societyos.household.domain.HouseholdEnums;
import com.societyos.household.infrastructure.HouseholdRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for household family members, resident vehicles,
 * directory privacy settings, and privacy-filtered flat lookup.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class HouseholdService {

    private static final String KEY_PHONE = "phone";
    private static final String KEY_EMAIL = "email";
    private static final String ERR_UNIT_REQUIRED = "UNIT_REQUIRED";
    private static final String MSG_UNIT_REQUIRED = "No unit assigned to active session";

    private final HouseholdRepository householdRepository;
    private final DocumentVaultService documentVaultService;
    private final AuditService auditService;

    public HouseholdService(
            HouseholdRepository householdRepository,
            DocumentVaultService documentVaultService,
            AuditService auditService) {
        this.householdRepository = householdRepository;
        this.documentVaultService = documentVaultService;
        this.auditService = auditService;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> getHouseholdSummary() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID unitId = actor.unitId();
        if (unitId == null) {
            return Map.of("members", List.of(), "vehicles", List.of());
        }

        var unit = householdRepository.findUnitSummary(societyId, unitId).orElse(Map.of());
        var members = householdRepository.listFamilyMembers(societyId, unitId);
        var vehicles = householdRepository.listVehicles(societyId, unitId);
        var privacy = householdRepository.ensureAndGetPrivacy(actor.userId(), societyId, unitId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("unit", unit);
        out.put("familyMembers", members);
        out.put("members", members);
        out.put("vehicles", vehicles);
        out.put("privacy", privacy);
        out.put("isHouseholdAdmin", actor.householdAdmin());
        return out;
    }

    public List<Map<String, Object>> listFamilyMembers() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        if (actor.unitId() == null) {
            return List.of();
        }
        return householdRepository.listFamilyMembers(societyId, actor.unitId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addFamilyMember(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID unitId = requireActorUnit(actor);
        Map<String, Object> payload = DbSupport.safeBody(body);

        var created = householdRepository.insertFamilyMember(
            societyId,
            unitId,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "Family Member"),
            DbSupport.strOrDefault(payload.get("relation"), "FAMILY"),
            DbSupport.str(payload.get(KEY_PHONE)),
            DbSupport.str(payload.get(KEY_EMAIL)),
            DbSupport.enumOrDefault(payload.get("ageGroup"), HouseholdEnums.AgeGroup.class, HouseholdEnums.AgeGroup.ADULT),
            DbSupport.boolVal(payload.get("canApproveVisitors"), true),
            DbSupport.boolVal(payload.get("canBookFacilities"), true),
            DbSupport.boolVal(payload.get("canViewBills"), false),
            DbSupport.boolVal(payload.get("canRaiseComplaints"), true)
        );
        auditService.record(
            societyId,
            "FAMILY_MEMBER_ADDED",
            "FAMILY_MEMBER",
            DbSupport.str(created.get(ApiConstants.KEY_ID)),
            "Added household family member",
            Map.of()
        );
        return created;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateFamilyMember(String memberId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(memberId, "memberId");
        UUID unitId = requireActorUnit(actor);
        Map<String, Object> payload = DbSupport.safeBody(body);

        return householdRepository.updateFamilyMember(
            societyId,
            unitId,
            id,
            payload.get("canApproveVisitors"),
            payload.get("canBookFacilities"),
            payload.get("canViewBills"),
            payload.get("canRaiseComplaints"),
            DbSupport.str(payload.get(ApiConstants.KEY_STATUS))
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public void removeFamilyMember(String memberId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(memberId, "memberId");
        householdRepository.revokeFamilyMember(societyId, actor.unitId(), id);
    }

    public List<Map<String, Object>> listVehicles() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        return householdRepository.listVehicles(societyId, actor.unitId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> addVehicle(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID unitId = requireActorUnit(actor);
        Map<String, Object> payload = DbSupport.safeBody(body);

        String reg = DbSupport.strOrDefault(
            payload.get("registrationNumber"),
            DbSupport.strOrDefault(payload.get("plateNumber"), "")
        ).toUpperCase().trim();
        if (reg.isBlank()) {
            throw SocietyOsException.badRequest("INVALID_VEHICLE", "Registration number is required");
        }

        return householdRepository.insertVehicle(
            societyId,
            unitId,
            actor.userId(),
            reg,
            DbSupport.enumOrDefault(payload.get("vehicleType"), HouseholdEnums.VehicleType.class, HouseholdEnums.VehicleType.CAR),
            DbSupport.strOrDefault(payload.get("makeModel"), "Passenger Vehicle"),
            DbSupport.str(payload.get("color")),
            DbSupport.str(payload.get("rfidTag")),
            DbSupport.boolVal(payload.get("evCompatible"), false)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updatePrivacy(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);

        householdRepository.ensureAndGetPrivacy(actor.userId(), societyId, actor.unitId());
        householdRepository.updatePrivacy(
            actor.userId(),
            societyId,
            payload.get("directoryVisible"),
            payload.get("sharePhone"),
            payload.get("shareEmail"),
            payload.get("shareVehicle"),
            payload.get("allowInterFlatChat"),
            payload.get("allowMarketplaceContact")
        );
        return householdRepository.ensureAndGetPrivacy(actor.userId(), societyId, actor.unitId());
    }

    public List<Map<String, Object>> listDirectory(String query) {
        UUID societyId = TenantContext.requireSocietyId();
        ActorPrincipal actor = TenantContext.requireActor();
        boolean isPrivileged = actor.hasAnyRole(
            ApiConstants.ROLE_SOCIETY_ADMIN,
            ApiConstants.ROLE_SECRETARY,
            ApiConstants.ROLE_TREASURER,
            ApiConstants.ROLE_SUPER_ADMIN
        );

        var rows = householdRepository.listDirectoryRaw(societyId);
        String filterLower = query != null && !query.isBlank() ? query.trim().toLowerCase() : null;
        List<Map<String, Object>> result = new ArrayList<>();
        for (var r : rows) {
            boolean visible = DbSupport.boolVal(r.get("directory_visible"), true);
            if (!visible && !isPrivileged) {
                continue;
            }
            String name = DbSupport.strOrDefault(r.get(ApiConstants.KEY_NAME), "Resident");
            String unitNum = DbSupport.str(r.get("unit_number"));
            if (filterLower != null && !name.toLowerCase().contains(filterLower)
                    && (unitNum == null || !unitNum.toLowerCase().contains(filterLower))) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
            item.put("unitNumber", unitNum);
            item.put("wing", DbSupport.str(r.get("wing")));
            item.put("floor", DbSupport.intVal(r.get("floor"), 1));
            item.put("occupancyStatus", DbSupport.str(r.get("occupancy_status")));
            item.put(ApiConstants.KEY_USER_ID, DbSupport.str(r.get(ApiConstants.COL_USER_ID)));
            item.put(ApiConstants.KEY_NAME, name);
            item.put(ApiConstants.KEY_ROLE, DbSupport.strOrDefault(r.get(ApiConstants.KEY_ROLE), "OWNER"));
            boolean showPhone = isPrivileged || DbSupport.boolVal(r.get("share_phone"), false);
            boolean showEmail = isPrivileged || DbSupport.boolVal(r.get("share_email"), false);
            item.put(KEY_PHONE, showPhone ? DbSupport.str(r.get("phone_e164")) : DbSupport.maskPhone(DbSupport.str(r.get("phone_e164"))));
            item.put(KEY_EMAIL, showEmail ? DbSupport.str(r.get(KEY_EMAIL)) : DbSupport.maskEmail(DbSupport.str(r.get(KEY_EMAIL))));
            item.put("allowChat", DbSupport.boolVal(r.get("allow_chat"), true));
            result.add(item);
        }
        return result;
    }

    public Map<String, Object> getFlatDetail(String unitIdRef) {
        UUID societyId = TenantContext.requireSocietyId();
        UUID resolvedUnitId = householdRepository.resolveUnitId(societyId, unitIdRef);
        if (resolvedUnitId == null) {
            throw SocietyOsException.notFound("Flat not found in this society");
        }
        return householdRepository.getFlatDetail(societyId, resolvedUnitId);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> uploadHouseholdDocument(Map<String, Object> body) {
        Map<String, Object> payload = DbSupport.safeBody(body);
        Map<String, Object> enriched = new LinkedHashMap<>(payload);
        enriched.putIfAbsent(ApiConstants.KEY_CATEGORY, "TENANT_KYC");
        return documentVaultService.uploadDocument(enriched);
    }

    private UUID requireActorUnit(ActorPrincipal actor) {
        if (actor.unitId() == null) {
            throw SocietyOsException.badRequest(ERR_UNIT_REQUIRED, MSG_UNIT_REQUIRED);
        }
        return actor.unitId();
    }
}
