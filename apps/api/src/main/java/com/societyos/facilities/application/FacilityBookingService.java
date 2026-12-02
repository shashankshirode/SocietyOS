package com.societyos.facilities.application;

import com.societyos.facilities.domain.FacilityEnums.BookingStatus;
import com.societyos.facilities.infrastructure.FacilityBookingRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Society Facilities, Availability, Slot Bookings, and Guest Rooms.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class FacilityBookingService {

    private static final String KEY_FACILITY_ID = "facilityId";
    private static final String KEY_BOOKING_ID = "bookingId";
    private static final String KEY_START_TIME = "startTime";
    private static final String KEY_END_TIME = "endTime";
    private static final String COL_START_TIME = "start_time";
    private static final String COL_END_TIME = "end_time";

    private final FacilityBookingRepository repository;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public FacilityBookingService(
            FacilityBookingRepository repository,
            TenantScopeSupport tenantScope,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.repository = repository;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
        this.featureFlagService = featureFlagService;
    }

    public List<Map<String, Object>> listFacilities(String societyId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        featureFlagService.requireEnabled(sid, FeatureCatalog.FACILITY_BOOKING.flagKey());
        return repository.findFacilities(sid).stream()
            .map(repository::mapFacility)
            .toList();
    }

    public Map<String, Object> getFacilityDetail(String societyId, String facilityId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        featureFlagService.requireEnabled(sid, FeatureCatalog.FACILITY_BOOKING.flagKey());
        UUID facId = DbSupport.requireUuid(facilityId, KEY_FACILITY_ID);
        Map<String, Object> row = repository.findFacilityOrThrow(facId, sid);
        return repository.mapFacilityDetail(row, sid);
    }

    public List<Map<String, Object>> getFacilityAvailability(String societyId, String facilityId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        featureFlagService.requireEnabled(sid, FeatureCatalog.FACILITY_BOOKING.flagKey());
        UUID facId = DbSupport.requireUuid(facilityId, KEY_FACILITY_ID);
        Map<String, Object> facility = repository.findFacilityOrThrow(facId, sid);
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> bookedToday = repository.findFacilityBookingsForDate(sid, facId, today);
        int openHour = parseHourOrDefault(DbSupport.str(facility.get("open_time")), 6);
        int closeHour = parseHourOrDefault(DbSupport.str(facility.get("close_time")), 22);
        List<Map<String, Object>> slots = new java.util.ArrayList<>();
        for (int hour = openHour; hour + 2 <= closeHour; hour += 2) {
            String start = String.format("%02d:00", hour);
            String end = String.format("%02d:00", hour + 2);
            boolean overlaps = bookedToday.stream().anyMatch(b -> {
                String bs = DbSupport.strOrDefault(b.get(COL_START_TIME), "");
                String be = DbSupport.strOrDefault(b.get(COL_END_TIME), "");
                return !bs.isEmpty() && !be.isEmpty() && bs.compareTo(end) < 0 && be.compareTo(start) > 0;
            });
            slots.add(Map.of(
                KEY_START_TIME, start,
                KEY_END_TIME, end,
                "available", !overlaps,
                "date", today.toString(),
                "slot", start + " - " + end
            ));
        }
        return slots;
    }

    public Map<String, Object> getFacilityRules(String societyId, String facilityId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        UUID facId = DbSupport.requireUuid(facilityId, KEY_FACILITY_ID);
        Map<String, Object> facility = repository.findFacilityOrThrow(facId, sid);
        return Map.of(
            KEY_FACILITY_ID, facilityId,
            "rules", List.of(
                DbSupport.strOrDefault(facility.get(ApiConstants.KEY_DESCRIPTION), "Standard clubhouse guidelines apply."),
                "Keep noise within permissible levels after 10:00 PM",
                "Leave premise tidy after slot"
            )
        );
    }

    public List<Map<String, Object>> getBlockedSlots(String societyId, String facilityId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        UUID facId = DbSupport.tryParseUuid(facilityId);
        return repository.findCalendarBookings(sid, facId, LocalDate.now()).stream()
            .map(row -> Map.<String, Object>of(
                ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)),
                KEY_FACILITY_ID, DbSupport.str(row.get("facility_id")),
                "facilityName", DbSupport.str(row.get("facility_name")),
                "date", DbSupport.str(row.get("booking_date")),
                KEY_START_TIME, DbSupport.str(row.get(COL_START_TIME)),
                KEY_END_TIME, DbSupport.str(row.get(COL_END_TIME)),
                ApiConstants.KEY_STATUS, DbSupport.str(row.get(ApiConstants.KEY_STATUS))
            ))
            .toList();
    }

    public List<Map<String, Object>> getFacilityCalendar(String societyId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        return repository.findCalendarBookings(sid, null, LocalDate.now()).stream()
            .map(row -> Map.<String, Object>of(
                ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)),
                KEY_FACILITY_ID, DbSupport.str(row.get("facility_id")),
                "facilityName", DbSupport.str(row.get("facility_name")),
                "date", DbSupport.str(row.get("booking_date")),
                KEY_START_TIME, DbSupport.str(row.get(COL_START_TIME)),
                KEY_END_TIME, DbSupport.str(row.get(COL_END_TIME)),
                "unitLabel", DbSupport.strOrDefault(row.get("unit_label"), ApiConstants.DEFAULT_UNIT_LABEL),
                ApiConstants.KEY_STATUS, DbSupport.str(row.get(ApiConstants.KEY_STATUS))
            ))
            .toList();
    }

    public List<Map<String, Object>> listBookings() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean isMgr = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findBookings(sid, isMgr ? null : actor.unitId()).stream()
            .map(repository::mapBooking)
            .toList();
    }

    public Map<String, Object> getBookingDetail(String bookingId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID bid = DbSupport.requireUuid(bookingId, KEY_BOOKING_ID);
        boolean isMgr = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.mapBookingSummary(
            repository.findBookingForActorOrThrow(bid, sid, isMgr, actor.unitId(), actor.userId())
        );
    }

    public Map<String, Object> getBookingMeta(String bookingId) {
        return Map.of(KEY_BOOKING_ID, bookingId, "qrReady", true, "checkInWindowMinutes", 15);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.SERIALIZABLE)
    public Map<String, Object> bookFacility(String facilityId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.FACILITY_BOOKING.flagKey());
        Map<String, Object> payload = DbSupport.safeBody(body);
        String rawFacilityId = facilityId != null && !facilityId.isBlank()
                ? facilityId
                : DbSupport.str(payload.get(KEY_FACILITY_ID));
        UUID facId = DbSupport.requireUuid(rawFacilityId, KEY_FACILITY_ID);

        Map<String, Object> facility = repository.lockFacilityOrThrow(facId, sid);
        LocalDate date = DbSupport.parseLocalDateOrDefault(
                payload.getOrDefault("bookingDate", payload.get("date")),
                LocalDate.now().plusDays(1));
        String startTime = DbSupport.strOrDefault(payload.get(KEY_START_TIME), "10:00");
        String endTime = DbSupport.strOrDefault(payload.get(KEY_END_TIME), "12:00");
        LocalTime st = parseTime(startTime, KEY_START_TIME);
        LocalTime et = parseTime(endTime, KEY_END_TIME);
        if (!et.isAfter(st)) {
            throw SocietyOsException.of(ErrorCode.INVALID_TIME_WINDOW, "endTime must be after startTime");
        }
        OffsetDateTime startAt = OffsetDateTime.of(date, st, ZoneOffset.ofHoursMinutes(5, 30));
        OffsetDateTime endAt = OffsetDateTime.of(date, et, ZoneOffset.ofHoursMinutes(5, 30));

        if (repository.hasOverlappingBookingsLocked(sid, facId, startAt, endAt)) {
            throw SocietyOsException.of(
                ErrorCode.SLOT_ALREADY_BOOKED,
                "Selected facility slot overlaps with an existing reservation"
            );
        }

        BigDecimal hours = BigDecimal.valueOf(Duration.between(st, et).toMinutes())
            .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = DbSupport.dec(facility.get("hourly_rate")).multiply(hours).setScale(2, RoundingMode.HALF_UP);
        UUID unitId = tenantScope.resolveActorOrDefaultUnitId(actor, sid);
        if (unitId == null) {
            throw SocietyOsException.of(ErrorCode.UNIT_NUMBER_REQUIRED, "No unit found in society for facility booking");
        }

        UUID bookingId = UUID.randomUUID();
        String qrToken = CodeGenerator.nextReference(CodeGenerator.CodePrefix.VRF);
        Map<String, Object> created = repository.insertBookingAndFetchRaw(
            bookingId,
            sid,
            facId,
            unitId,
            actor.userId(),
            actor.fullName(),
            actor.unitLabel() != null ? actor.unitLabel() : ApiConstants.DEFAULT_UNIT_LABEL,
            date,
            startTime,
            endTime,
            startAt,
            endAt,
            DbSupport.intVal(payload.get("guestsCount"), 2),
            DbSupport.str(payload.get("purpose")),
            totalAmount,
            DbSupport.dec(facility.get("deposit_amount")),
            qrToken
        );

        auditService.record(
            sid, AuditAction.FACILITY_BOOKED, AuditResourceType.FACILITY_BOOKING, bookingId.toString(),
            "Booked facility " + facility.get(ApiConstants.KEY_NAME), Map.of()
        );
        return repository.mapBooking(created);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> cancelBooking(String bookingId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(bookingId, KEY_BOOKING_ID);
        String reason = body != null ? DbSupport.str(body.get(ApiConstants.KEY_REASON)) : "Cancelled by user";
        boolean isMgr = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        int updated = repository.cancelBooking(id, sid, isMgr, actor.unitId(), actor.userId(), reason);
        DbSupport.requireUpdated(updated, ErrorCode.BOOKING_NOT_FOUND.name(), "Booking not found");
        return Map.of(ApiConstants.KEY_STATUS, BookingStatus.CANCELLED.name());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> checkInBooking(String bookingId) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(bookingId, KEY_BOOKING_ID);
        repository.checkInBooking(id, sid);
        return Map.of(ApiConstants.KEY_STATUS, BookingStatus.CHECKED_IN.name());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> rescheduleBooking(String bookingId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID bid = DbSupport.requireUuid(bookingId, KEY_BOOKING_ID);
        Map<String, Object> payload = DbSupport.safeBody(body);
        boolean isMgr = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        repository.rescheduleBooking(
            bid, sid, isMgr, actor.unitId(), actor.userId(),
            DbSupport.str(payload.get(KEY_START_TIME)),
            DbSupport.str(payload.get(KEY_END_TIME))
        );
        return Map.of(ApiConstants.KEY_ID, bookingId, ApiConstants.KEY_STATUS, BookingStatus.CONFIRMED.name());
    }

    public List<Map<String, Object>> listGuestRooms() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean isMgr = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findGuestRoomBookings(sid, isMgr ? null : actor.unitId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> bookGuestRoom(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        LocalDate inDate = DbSupport.parseLocalDateOrDefault(payload.get("checkInDate"), LocalDate.now().plusDays(1));
        LocalDate outDate = DbSupport.parseLocalDateOrDefault(payload.get("checkOutDate"), inDate.plusDays(1));
        if (!outDate.isAfter(inDate)) {
            throw SocietyOsException.of(ErrorCode.INVALID_DATE_RANGE, "checkOutDate must be after checkInDate");
        }
        UUID id = UUID.randomUUID();
        UUID unitId = tenantScope.resolveActorOrDefaultUnitId(actor, sid);
        return repository.insertGuestRoomBooking(
            id,
            sid,
            DbSupport.strOrDefault(payload.get("roomName"), "Guest Suite A"),
            unitId,
            actor.userId(),
            DbSupport.strOrDefault(payload.get("guestName"), "Family Guest"),
            DbSupport.str(payload.get("guestPhone")),
            inDate,
            outDate,
            DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createQuickGuestRoom(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        UUID unitId = tenantScope.resolveActorOrDefaultUnitId(actor, sid);
        if (unitId != null) {
            repository.insertQuickGuestRoomBooking(
                id,
                sid,
                DbSupport.strOrDefault(payload.get("roomName"), "Clubhouse Suite 1"),
                unitId,
                actor.userId(),
                DbSupport.strOrDefault(payload.get("guestName"), "Guest")
            );
        }
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, BookingStatus.CONFIRMED.name());
    }

    public List<Map<String, Object>> getUsageHistory() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        return repository.findBookingHistory(sid, actor.unitId(), 25);
    }

    private static LocalTime parseTime(String raw, String fieldName) {
        try {
            return LocalTime.parse(raw);
        } catch (Exception _) {
            throw SocietyOsException.of(ErrorCode.INVALID_TIME_WINDOW, "Invalid HH:MM format for " + fieldName);
        }
    }

    private static int parseHourOrDefault(String hhmm, int defaultHour) {
        if (hhmm == null || hhmm.length() < 2) {
            return defaultHour;
        }
        try {
            return Math.clamp(Integer.parseInt(hhmm.substring(0, 2)), 0, 23);
        } catch (NumberFormatException _) {
            return defaultHour;
        }
    }
}
