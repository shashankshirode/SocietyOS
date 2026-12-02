package com.societyos.workforce.application;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.security.TenantContext;
import com.societyos.workforce.domain.WorkforceEnums.DomesticHelpType;
import com.societyos.workforce.infrastructure.StaffAndHelpRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Staff Roster and Domestic Help Registry management.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class StaffAndHelpService {

    private static final String KEY_STAFF_ID = "staffId";
    private static final String PARAM_HELP_ID = "helpId";
    private static final String KEY_EMPLOYEE_CODE = "employeeCode";
    private static final String KEY_FULL_NAME = "fullName";

    private final StaffAndHelpRepository repository;
    private final TenantScopeSupport tenantScope;

    public StaffAndHelpService(StaffAndHelpRepository repository, TenantScopeSupport tenantScope) {
        this.repository = repository;
        this.tenantScope = tenantScope;
    }

    public List<Map<String, Object>> listStaff() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findAllStaff(TenantContext.requireSocietyId()).stream()
            .map(repository::mapStaff)
            .toList();
    }

    public Map<String, Object> getStaffProfile(String staffId) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        return repository.mapStaffProfile(
            repository.findStaffOrThrow(DbSupport.requireUuid(staffId, KEY_STAFF_ID), sid, false)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createStaff(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String code = DbSupport.strOrDefault(
            safeBody.get(KEY_EMPLOYEE_CODE),
            CodeGenerator.nextReference(CodeGenerator.CodePrefix.EMP)
        );
        String name = DbSupport.strOrDefault(
            safeBody.get(KEY_FULL_NAME),
            DbSupport.strOrDefault(safeBody.get(ApiConstants.KEY_NAME), "Staff Member")
        );
        Map<String, Object> created = repository.insertStaff(
            id,
            sid,
            code,
            name,
            DbSupport.strOrDefault(safeBody.get("phone"), "+919000000000"),
            DbSupport.strOrDefault(safeBody.get(ApiConstants.KEY_ROLE), "HOUSEKEEPING"),
            DbSupport.strOrDefault(safeBody.get("department"), "FACILITY"),
            DbSupport.strOrDefault(safeBody.get("shiftName"), "MORNING"),
            DbSupport.str(safeBody.get("assignedGate")),
            DbSupport.str(safeBody.get("vendorName"))
        );
        return repository.mapStaff(created);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> markStaffInactive(String staffId) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        repository.markStaffInactive(DbSupport.requireUuid(staffId, KEY_STAFF_ID), sid);
        return Map.of(ApiConstants.KEY_SUCCESS, true);
    }

    public List<Map<String, Object>> listDomesticHelp() {
        return repository.findDomesticHelp(TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> listUnitDomesticHelp(String unitId) {
        UUID sid = TenantContext.requireSocietyId();
        UUID uid = DbSupport.requireUuid(unitId, ApiConstants.KEY_UNIT_ID);
        tenantScope.resolveUnitIdNullable(sid, uid.toString());
        return repository.findDomesticHelpByUnit(sid, uid).stream()
            .map(repository::mapDomesticHelp)
            .toList();
    }

    public Map<String, Object> getDomesticHelp(String helpId) {
        UUID sid = TenantContext.requireSocietyId();
        return repository.mapDomesticHelp(
            repository.findDomesticHelpOrThrow(DbSupport.requireUuid(helpId, PARAM_HELP_ID), sid)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addDomesticHelp(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        DomesticHelpType helpType = DbSupport.enumOrDefault(
            safeBody.get("helpType"), DomesticHelpType.class, DomesticHelpType.MAID
        );
        return repository.insertDomesticHelp(
            UUID.randomUUID(),
            sid,
            DbSupport.strOrDefault(safeBody.get(KEY_FULL_NAME), DbSupport.strOrDefault(safeBody.get(ApiConstants.KEY_NAME), "Domestic Help")),
            DbSupport.strOrDefault(safeBody.get("phone"), "+919000011223"),
            helpType.name(),
            DbSupport.boolVal(safeBody.get("policeVerified"), true),
            CodeGenerator.nextReference(CodeGenerator.CodePrefix.DH)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateDomesticHelp(String helpId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(helpId, PARAM_HELP_ID);
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        return repository.mapDomesticHelp(repository.updateDomesticHelpStatus(id, sid, DbSupport.str(safeBody.get(ApiConstants.KEY_STATUS))));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> transitionDomesticHelp(String helpId, boolean block) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        repository.verifyOrBlockDomesticHelp(DbSupport.requireUuid(helpId, PARAM_HELP_ID), sid, block);
        return Map.of(ApiConstants.KEY_SUCCESS, true);
    }
}
