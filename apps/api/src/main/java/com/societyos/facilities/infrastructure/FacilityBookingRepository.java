package com.societyos.facilities.infrastructure;

import com.societyos.facilities.domain.FacilityEnums.BookingStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence repository for amenities, facility bookings, schedules, and guest room reservations.
 */
@Repository
public class FacilityBookingRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String PARAM_USER_ID = "userId";
    private static final String PARAM_IS_MGR = "isMgr";
    private static final String PARAM_FAC_ID = "facId";
    private static final String PARAM_STATUS = "status";
    private static final String COL_FACILITY_ID = "facility_id";
    private static final String COL_FACILITY_NAME = "facility_name";
    private static final String COL_BOOKING_DATE = "booking_date";
    private static final String COL_START_TIME = "start_time";
    private static final String COL_END_TIME = "end_time";
    private static final String COL_LOCATION = "location";
    private static final String COL_HOURLY_RATE = "hourly_rate";
    private static final String COL_DEPOSIT_AMOUNT = "deposit_amount";
    private static final String COL_QR_TOKEN = "qr_token";
    private static final String KEY_CAPACITY = "capacity";
    private static final String KEY_CHARGE_AMOUNT = "chargeAmount";
    private static final String KEY_DEPOSIT_AMOUNT = "depositAmount";
    private static final String KEY_APPROVAL_REQUIRED = "approvalRequired";
    private static final String KEY_PURPOSE = "purpose";
    private static final String DEFAULT_AMENITY = "AMENITY";
    private static final String DEFAULT_AVAILABLE = "AVAILABLE";
    private static final String DEFAULT_CLUBHOUSE = "Clubhouse";
    private static final String DEFAULT_HOURS_OPEN = "06:00";
    private static final String DEFAULT_HOURS_CLOSE = "22:00";
    private static final String ERR_FACILITY_NOT_FOUND = "FACILITY_NOT_FOUND";
    private static final String MSG_FACILITY_NOT_FOUND = "Facility not found";
    private static final String ERR_BOOKING_NOT_FOUND = "BOOKING_NOT_FOUND";
    private static final String MSG_BOOKING_NOT_FOUND = "Booking not found";

    private static final String SQL_FIND_FACILITIES =
        "SELECT * FROM facility WHERE society_id = :sid ORDER BY name";

    private static final String SQL_FIND_FACILITY =
        "SELECT * FROM facility WHERE id = :id AND society_id = :sid";

    private static final String SQL_LOCK_FACILITY =
        "SELECT * FROM facility WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_FIND_BOOKINGS = """
        SELECT fb.*, f.name AS facility_name
        FROM facility_booking fb
        JOIN facility f ON f.id = fb.facility_id
        WHERE fb.society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR fb.unit_id = :uid)
        ORDER BY fb.booking_date DESC, fb.start_time DESC
        """;

    private static final String SQL_FIND_BOOKING_FOR_ACTOR = """
        SELECT fb.*, f.name AS facility_name
        FROM facility_booking fb
        JOIN facility f ON f.id = fb.facility_id
        WHERE fb.id = :id AND fb.society_id = :sid AND (:isMgr = TRUE OR fb.unit_id = :uid OR fb.user_id = :userId)
        """;

    private static final String SQL_FIND_BOOKING_RAW = """
        SELECT fb.*, f.name AS facility_name
        FROM facility_booking fb
        JOIN facility f ON f.id = fb.facility_id
        WHERE fb.id = :id
        """;

    private static final String SQL_COUNT_OVERLAP_LOCKED = """
        SELECT id FROM facility_booking
        WHERE facility_id = :facId AND society_id = :sid AND status IN (:confirmedStatus, :checkedInStatus)
          AND start_at < :endAt AND end_at > :startAt
        FOR UPDATE
        """;

    private static final String SQL_FIND_FACILITY_DAY_BOOKINGS = """
        SELECT fb.id, fb.booking_date, fb.start_time, fb.end_time, fb.status, fb.unit_label
        FROM facility_booking fb
        WHERE fb.society_id = :sid AND fb.facility_id = :facId
          AND fb.booking_date = :bdate AND fb.status != :cancelledStatus
        ORDER BY fb.start_time
        """;

    private static final String SQL_FIND_SOCIETY_CALENDAR_BOOKINGS = """
        SELECT fb.id, fb.facility_id, f.name AS facility_name, fb.booking_date, fb.start_time, fb.end_time,
               fb.status, fb.unit_label, fb.purpose
        FROM facility_booking fb
        JOIN facility f ON f.id = fb.facility_id
        WHERE fb.society_id = :sid
          AND (CAST(:facId AS uuid) IS NULL OR fb.facility_id = :facId)
          AND fb.booking_date >= :fromDate
          AND fb.status != :cancelledStatus
        ORDER BY fb.booking_date ASC, fb.start_time ASC
        LIMIT 100
        """;

    private static final String SQL_INSERT_BOOKING = """
        INSERT INTO facility_booking (id, society_id, facility_id, unit_id, user_id, resident_name, unit_label,
                                      booking_date, start_time, end_time, start_at, end_at, guests_count,
                                      purpose, total_amount, deposit_amount, status, qr_token)
        VALUES (:id, :sid, :facId, :uid, :userId, :rname, :ulabel, :bdate, :st, :et, :startAt, :endAt, :guests,
                :purpose, :total, :deposit, :status, :qr)
        """;

    private static final String SQL_CANCEL_BOOKING = """
        UPDATE facility_booking
        SET status = :status, cancellation_reason = :reason, updated_at = now()
        WHERE id = :id AND society_id = :sid AND (:isMgr = TRUE OR unit_id = :uid OR user_id = :userId)
        """;

    private static final String SQL_CHECKIN_BOOKING = """
        UPDATE facility_booking
        SET status = :status, checked_in_at = now(), updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_RESCHEDULE_BOOKING = """
        UPDATE facility_booking
        SET start_time = COALESCE(:st, start_time),
            end_time = COALESCE(:et, end_time),
            updated_at = now()
        WHERE id = :id AND society_id = :sid AND (:isMgr = TRUE OR unit_id = :uid OR user_id = :userId)
        """;

    private static final String SQL_FIND_GUEST_ROOM_BOOKINGS =
        "SELECT * FROM guest_room_booking WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC";

    private static final String SQL_INSERT_GUEST_ROOM_BOOKING = """
        INSERT INTO guest_room_booking (id, society_id, room_name, unit_id, user_id, guest_name, guest_phone, check_in_date, check_out_date, status, notes)
        VALUES (:id, :sid, :rname, :uid, :userId, :gname, :gphone, :cin, :cout, :status, :notes)
        """;

    private static final String SQL_FIND_GUEST_ROOM_BY_ID =
        "SELECT * FROM guest_room_booking WHERE id = :id";

    private static final String SQL_INSERT_QUICK_GUEST_ROOM = """
        INSERT INTO guest_room_booking (id, society_id, room_name, unit_id, user_id, guest_name, check_in_date, check_out_date, status)
        VALUES (:id, :sid, :rn, :uid, :userId, :gn, CURRENT_DATE, CURRENT_DATE + 1, :status)
        """;

    private static final String SQL_FIND_BOOKING_HISTORY = """
        SELECT fb.*, f.name AS facility_name
        FROM facility_booking fb
        JOIN facility f ON f.id = fb.facility_id
        WHERE fb.society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR fb.unit_id = :uid)
        ORDER BY fb.created_at DESC LIMIT :lim
        """;

    private final DbSupport db;

    public FacilityBookingRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findFacilities(UUID societyId) {
        return db.queryList(SQL_FIND_FACILITIES, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findFacilityOrThrow(UUID facilityId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_FIND_FACILITY,
            Map.of(ApiConstants.KEY_ID, facilityId, PARAM_SID, societyId),
            ERR_FACILITY_NOT_FOUND,
            MSG_FACILITY_NOT_FOUND
        );
    }

    public Map<String, Object> lockFacilityOrThrow(UUID facilityId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_LOCK_FACILITY,
            Map.of(ApiConstants.KEY_ID, facilityId, PARAM_SID, societyId),
            ERR_FACILITY_NOT_FOUND,
            MSG_FACILITY_NOT_FOUND
        );
    }

    public List<Map<String, Object>> findBookings(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_FIND_BOOKINGS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        );
    }

    public Map<String, Object> findBookingForActorOrThrow(
            UUID bookingId, UUID societyId, boolean isMgr, UUID unitId, UUID userId) {
        return db.queryOneOrThrow(
            SQL_FIND_BOOKING_FOR_ACTOR,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, bookingId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_MGR, isMgr)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_USER_ID, userId),
            ERR_BOOKING_NOT_FOUND,
            MSG_BOOKING_NOT_FOUND
        );
    }

    public boolean hasOverlappingBookingsLocked(
            UUID societyId, UUID facilityId, OffsetDateTime startAt, OffsetDateTime endAt) {
        List<Map<String, Object>> overlaps = db.queryList(
            SQL_COUNT_OVERLAP_LOCKED,
            DbSupport.params()
                .addValue(PARAM_FAC_ID, facilityId)
                .addValue(PARAM_SID, societyId)
                .addValue("confirmedStatus", BookingStatus.CONFIRMED.name())
                .addValue("checkedInStatus", BookingStatus.CHECKED_IN.name())
                .addValue("startAt", java.sql.Timestamp.from(startAt.toInstant()))
                .addValue("endAt", java.sql.Timestamp.from(endAt.toInstant()))
        );
        return !overlaps.isEmpty();
    }

    public List<Map<String, Object>> findFacilityBookingsForDate(UUID societyId, UUID facilityId, LocalDate date) {
        return db.queryList(
            SQL_FIND_FACILITY_DAY_BOOKINGS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_FAC_ID, facilityId)
                .addValue("bdate", date)
                .addValue("cancelledStatus", BookingStatus.CANCELLED.name())
        );
    }

    public List<Map<String, Object>> findCalendarBookings(UUID societyId, UUID facilityId, LocalDate fromDate) {
        return db.queryList(
            SQL_FIND_SOCIETY_CALENDAR_BOOKINGS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_FAC_ID, facilityId)
                .addValue("fromDate", fromDate)
                .addValue("cancelledStatus", BookingStatus.CANCELLED.name())
        );
    }

    public Map<String, Object> insertBookingAndFetchRaw(
            UUID id,
            UUID societyId,
            UUID facilityId,
            UUID unitId,
            UUID userId,
            String residentName,
            String unitLabel,
            LocalDate date,
            String startTime,
            String endTime,
            OffsetDateTime startAt,
            OffsetDateTime endAt,
            int guestsCount,
            String purpose,
            BigDecimal totalAmount,
            BigDecimal depositAmount,
            String qrToken) {
        db.update(
            SQL_INSERT_BOOKING,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_FAC_ID, facilityId)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_USER_ID, userId)
                .addValue("rname", residentName)
                .addValue("ulabel", unitLabel)
                .addValue("bdate", date)
                .addValue("st", startTime)
                .addValue("et", endTime)
                .addValue("startAt", java.sql.Timestamp.from(startAt.toInstant()))
                .addValue("endAt", java.sql.Timestamp.from(endAt.toInstant()))
                .addValue("guests", guestsCount)
                .addValue(KEY_PURPOSE, purpose)
                .addValue("total", totalAmount)
                .addValue("deposit", depositAmount)
                .addValue(PARAM_STATUS, BookingStatus.CONFIRMED.name())
                .addValue("qr", qrToken)
        );
        return db.queryOneOrThrow(SQL_FIND_BOOKING_RAW, Map.of(ApiConstants.KEY_ID, id), ERR_BOOKING_NOT_FOUND, MSG_BOOKING_NOT_FOUND);
    }

    public int cancelBooking(
            UUID bookingId, UUID societyId, boolean isMgr, UUID unitId, UUID userId, String reason) {
        return db.update(
            SQL_CANCEL_BOOKING,
            DbSupport.params()
                .addValue(PARAM_STATUS, BookingStatus.CANCELLED.name())
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue(ApiConstants.KEY_ID, bookingId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_MGR, isMgr)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_USER_ID, userId)
        );
    }

    public void checkInBooking(UUID bookingId, UUID societyId) {
        int updated = db.update(
            SQL_CHECKIN_BOOKING,
            Map.of(PARAM_STATUS, BookingStatus.CHECKED_IN.name(), ApiConstants.KEY_ID, bookingId, PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ERR_BOOKING_NOT_FOUND, MSG_BOOKING_NOT_FOUND);
    }

    public void rescheduleBooking(
            UUID bookingId, UUID societyId, boolean isMgr, UUID unitId, UUID userId, String startTime, String endTime) {
        int updated = db.update(
            SQL_RESCHEDULE_BOOKING,
            DbSupport.params()
                .addValue("st", startTime)
                .addValue("et", endTime)
                .addValue(ApiConstants.KEY_ID, bookingId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_MGR, isMgr)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_USER_ID, userId)
        );
        DbSupport.requireUpdated(updated, ERR_BOOKING_NOT_FOUND, MSG_BOOKING_NOT_FOUND);
    }

    public List<Map<String, Object>> findGuestRoomBookings(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_FIND_GUEST_ROOM_BOOKINGS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        );
    }

    public Map<String, Object> insertGuestRoomBooking(
            UUID id,
            UUID societyId,
            String roomName,
            UUID unitId,
            UUID userId,
            String guestName,
            String guestPhone,
            LocalDate checkInDate,
            LocalDate checkOutDate,
            String notes) {
        db.update(
            SQL_INSERT_GUEST_ROOM_BOOKING,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("rname", roomName)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_USER_ID, userId)
                .addValue("gname", guestName)
                .addValue("gphone", guestPhone)
                .addValue("cin", checkInDate)
                .addValue("cout", checkOutDate)
                .addValue(PARAM_STATUS, BookingStatus.CONFIRMED.name())
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
        return db.queryOneOrThrow(SQL_FIND_GUEST_ROOM_BY_ID, Map.of(ApiConstants.KEY_ID, id), ERR_BOOKING_NOT_FOUND, "Guest room booking not found");
    }

    public void insertQuickGuestRoomBooking(
            UUID id, UUID societyId, String roomName, UUID unitId, UUID userId, String guestName) {
        db.update(
            SQL_INSERT_QUICK_GUEST_ROOM,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("rn", roomName)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_USER_ID, userId)
                .addValue("gn", guestName)
                .addValue(PARAM_STATUS, BookingStatus.CONFIRMED.name())
        );
    }

    public List<Map<String, Object>> findBookingHistory(UUID societyId, UUID unitId, int limit) {
        return db.queryList(
            SQL_FIND_BOOKING_HISTORY,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId).addValue("lim", limit)
        );
    }

    public Map<String, Object> mapFacility(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(row.get(ApiConstants.COL_SOCIETY_ID)));
        out.put(ApiConstants.KEY_NAME, DbSupport.str(row.get(ApiConstants.KEY_NAME)));
        out.put(ApiConstants.KEY_CATEGORY, DbSupport.strOrDefault(row.get(ApiConstants.KEY_CATEGORY), DEFAULT_AMENITY));
        out.put(ApiConstants.KEY_STATUS, DbSupport.strOrDefault(row.get(ApiConstants.KEY_STATUS), DEFAULT_AVAILABLE));
        out.put("operatingHours", DbSupport.strOrDefault(row.get("open_time"), DEFAULT_HOURS_OPEN) + " - " + DbSupport.strOrDefault(row.get("close_time"), DEFAULT_HOURS_CLOSE));
        out.put(COL_LOCATION, DbSupport.strOrDefault(row.get(COL_LOCATION), DEFAULT_CLUBHOUSE));
        out.put(KEY_CAPACITY, DbSupport.intVal(row.get(KEY_CAPACITY), 20));
        out.put("bookingType", "HOURLY");
        out.put(KEY_CHARGE_AMOUNT, DbSupport.dec(row.get(COL_HOURLY_RATE)).doubleValue());
        out.put(KEY_DEPOSIT_AMOUNT, DbSupport.dec(row.get(COL_DEPOSIT_AMOUNT)).doubleValue());
        out.put(KEY_APPROVAL_REQUIRED, DbSupport.boolVal(row.get("requires_approval"), false));
        out.put("durationOptions", List.of("1 hour", "2 hours", "4 hours"));
        out.put("cancellationPolicySummary", "Free cancellation up to 4 hours before slot.");
        out.put("rulesSummary", DbSupport.strOrDefault(row.get(ApiConstants.KEY_DESCRIPTION), "Standard clubhouse guidelines apply."));
        out.put("amenitiesIncluded", List.of("Lighting", "Seating", "Drinking Water"));
        out.put("todayAvailabilityPreview", "Available");
        return out;
    }

    public Map<String, Object> mapFacilityDetail(Map<String, Object> row, UUID societyId) {
        return Map.ofEntries(
            Map.entry(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID))),
            Map.entry(ApiConstants.KEY_SOCIETY_ID, societyId.toString()),
            Map.entry(ApiConstants.KEY_NAME, DbSupport.str(row.get(ApiConstants.KEY_NAME))),
            Map.entry(ApiConstants.KEY_CATEGORY, DbSupport.strOrDefault(row.get(ApiConstants.KEY_CATEGORY), DEFAULT_AMENITY)),
            Map.entry(ApiConstants.KEY_STATUS, DbSupport.strOrDefault(row.get(ApiConstants.KEY_STATUS), DEFAULT_AVAILABLE)),
            Map.entry("operatingHours", DbSupport.strOrDefault(row.get("open_time"), DEFAULT_HOURS_OPEN) + " - " + DbSupport.strOrDefault(row.get("close_time"), DEFAULT_HOURS_CLOSE)),
            Map.entry(COL_LOCATION, DbSupport.strOrDefault(row.get(COL_LOCATION), DEFAULT_CLUBHOUSE)),
            Map.entry(KEY_CAPACITY, DbSupport.intVal(row.get(KEY_CAPACITY), 20)),
            Map.entry(KEY_CHARGE_AMOUNT, DbSupport.dec(row.get(COL_HOURLY_RATE)).doubleValue()),
            Map.entry(KEY_DEPOSIT_AMOUNT, DbSupport.dec(row.get(COL_DEPOSIT_AMOUNT)).doubleValue()),
            Map.entry(KEY_APPROVAL_REQUIRED, false)
        );
    }

    public Map<String, Object> mapBooking(Map<String, Object> row) {
        String rawId = DbSupport.strOrDefault(row.get(ApiConstants.KEY_ID), "000000");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put("bookingNumber", "BKG-" + rawId.substring(0, Math.min(6, rawId.length())).toUpperCase());
        out.put("facilityId", DbSupport.str(row.get(COL_FACILITY_ID)));
        out.put("facilityName", DbSupport.strOrDefault(row.get(COL_FACILITY_NAME), "Amenity"));
        out.put("date", DbSupport.str(row.get(COL_BOOKING_DATE)));
        out.put("slot", DbSupport.strOrDefault(row.get(COL_START_TIME), "10:00") + " - " + DbSupport.strOrDefault(row.get(COL_END_TIME), "12:00"));
        out.put(ApiConstants.KEY_STATUS, DbSupport.strOrDefault(row.get(ApiConstants.KEY_STATUS), BookingStatus.CONFIRMED.name()));
        out.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(row.get(ApiConstants.COL_UNIT_ID)));
        out.put("flatNumber", DbSupport.strOrDefault(row.get(ApiConstants.COL_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL));
        out.put("residentName", DbSupport.strOrDefault(row.get("resident_name"), "Resident"));
        out.put(KEY_PURPOSE, DbSupport.str(row.get(KEY_PURPOSE)));
        out.put("guestCount", DbSupport.intVal(row.get("guests_count"), 1));
        out.put(KEY_CHARGE_AMOUNT, DbSupport.dec(row.get("total_amount")).doubleValue());
        out.put(KEY_DEPOSIT_AMOUNT, DbSupport.dec(row.get(COL_DEPOSIT_AMOUNT)).doubleValue());
        out.put(KEY_APPROVAL_REQUIRED, false);
        out.put("qrToken", DbSupport.str(row.get(COL_QR_TOKEN)));
        out.put(ApiConstants.KEY_CREATED_AT, DbSupport.iso(row.get(ApiConstants.COL_CREATED_AT)));
        return out;
    }

    public Map<String, Object> mapBookingSummary(Map<String, Object> row) {
        return Map.of(
            ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)),
            "facilityId", DbSupport.str(row.get(COL_FACILITY_ID)),
            "facilityName", DbSupport.str(row.get(COL_FACILITY_NAME)),
            "date", DbSupport.str(row.get(COL_BOOKING_DATE)),
            "slot", DbSupport.str(row.get(COL_START_TIME)) + " - " + DbSupport.str(row.get(COL_END_TIME)),
            ApiConstants.KEY_STATUS, DbSupport.str(row.get(ApiConstants.KEY_STATUS)),
            "qrToken", DbSupport.str(row.get(COL_QR_TOKEN))
        );
    }
}
