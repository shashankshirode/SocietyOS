package com.societyos.facilities.api;

import com.societyos.facilities.application.FacilityBookingService;
import com.societyos.facilities.application.FacilityOpsService;
import com.societyos.facilities.application.ParkingAndVehicleService;
import com.societyos.facilities.domain.FacilityEnums.AmcStatus;
import com.societyos.facilities.domain.FacilityEnums.ParkingIncidentStatus;
import com.societyos.facilities.domain.FacilityEnums.WorkOrderStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for extended Facility Operations, Amenity Availability, and Unit Parking workflows.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Facility Operations & Parking Extensions", description = "FacilityOps workflows, vendors/AMC/assets/work orders/inventory, amenity availability & unit parking")
public class FacilityOpsAndParkingExtensionController {

    private final FacilityBookingService bookingService;
    private final ParkingAndVehicleService parkingService;
    private final FacilityOpsService opsService;

    public FacilityOpsAndParkingExtensionController(
            FacilityBookingService bookingService,
            ParkingAndVehicleService parkingService,
            FacilityOpsService opsService) {
        this.bookingService = bookingService;
        this.parkingService = parkingService;
        this.opsService = opsService;
    }

    @GetMapping("/facility-operations/dashboard")
    @Operation(summary = "Get Facility Manager Operations Home summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFacilityOpsDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getFacilityOperationsHome(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/vendors/{vendorId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getVendor(@PathVariable String vendorId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getVendor(vendorId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/vendors/{vendorId}/documents")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getVendorDocs(@PathVariable String vendorId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getVendorDocs(vendorId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/vendors/{vendorId}/scorecard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getVendorScorecard(@PathVariable String vendorId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getVendorScorecard(vendorId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/amc-contracts/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAmc(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getAmc(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/amc-contracts/{scope}/renewal-reminders")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAmcReminders(@PathVariable String scope, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listAmcReminders(scope), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/amc-contracts/{id}/mark-renewal-started")
    public ResponseEntity<ApiResponse<Map<String, Object>>> startAmcRenewal(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.updateAmcRenewal(id, AmcStatus.RENEWAL_IN_PROGRESS), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/amc-contracts/{id}/mark-renewed")
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeAmcRenewal(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.updateAmcRenewal(id, AmcStatus.ACTIVE), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/assets/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAsset(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getAsset(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/assets/{id}/documents")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAssetDocs(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getAssetDocs(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/preventive-maintenance/schedules")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPreventiveSchedules(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listPreventiveSchedules(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/work-orders/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getWorkOrder(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getWorkOrder(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/work-orders/{id}/assign-vendor")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignWorkOrder(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.transitionWorkOrder(id, WorkOrderStatus.ASSIGNED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/work-orders/{id}/start")
    public ResponseEntity<ApiResponse<Map<String, Object>>> startWorkOrder(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.transitionWorkOrder(id, WorkOrderStatus.IN_PROGRESS), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/work-orders/{id}/complete")
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeWorkOrder(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.transitionWorkOrder(id, WorkOrderStatus.COMPLETED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/work-orders/{id}/verify")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyWorkOrder(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.transitionWorkOrder(id, WorkOrderStatus.VERIFIED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/work-orders/{id}/close")
    public ResponseEntity<ApiResponse<Map<String, Object>>> closeWorkOrder(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.transitionWorkOrder(id, WorkOrderStatus.CLOSED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/work-orders/{id}/reopen")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reopenWorkOrder(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.transitionWorkOrder(id, WorkOrderStatus.OPEN), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/service-history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getServiceHistory(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listOpsLogs(30), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inventory/items")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listInventoryItems(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listInventory(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inventory/transactions")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordInventoryTx(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(opsService.recordInventoryTx(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/facility-operations/compliance-expiry")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> complianceExpiry(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listComplianceExpiry(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/facility-incidents")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reportBreakdown(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(opsService.reportBreakdown(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/facilities/{facilityId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> facilityDetail(
            @PathVariable String societyId, @PathVariable String facilityId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getFacilityDetail(societyId, facilityId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/facilities/{facilityId}/availability")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> facilityAvailability(
            @PathVariable String societyId, @PathVariable String facilityId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getFacilityAvailability(societyId, facilityId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/facilities/{facilityId}/rules")
    public ResponseEntity<ApiResponse<Map<String, Object>>> facilityRules(
            @PathVariable String societyId, @PathVariable String facilityId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getFacilityRules(societyId, facilityId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/facilities/{facilityId}/blocked-slots")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> blockedSlots(
            @PathVariable String societyId, @PathVariable String facilityId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getBlockedSlots(societyId, facilityId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/facilities/calendar")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> facilityCalendar(@PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getFacilityCalendar(societyId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/facility-bookings/{bookingId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookingDetail(@PathVariable String bookingId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getBookingDetail(bookingId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/facility-bookings/{bookingId}/reschedule")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rescheduleBooking(
            @PathVariable String bookingId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.rescheduleBooking(bookingId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/facility-bookings/{bookingId}/deposit-refund", "/facility-bookings/{bookingId}/check-in-pass"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookingMeta(@PathVariable String bookingId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getBookingMeta(bookingId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/guest-room-bookings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createGuestRoom(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(bookingService.createQuickGuestRoom(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/facility-usage-history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> facilityUsageHistory(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getUsageHistory(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/parking/home")
    public ResponseEntity<ApiResponse<Object>> unitParkingHome(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getUnitParking(societyId, unitId, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/parking-slots")
    public ResponseEntity<ApiResponse<Object>> unitParkingSlots(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getUnitParking(societyId, unitId, false), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/societies/{societyId}/units/{unitId}/vehicles", "/societies/{societyId}/units/{unitId}/vehicles/{vehicleId}"})
    public ResponseEntity<ApiResponse<Object>> unitVehicles(
            @PathVariable String societyId,
            @PathVariable String unitId,
            @PathVariable(required = false) String vehicleId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getUnitVehicles(societyId, unitId, vehicleId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/societies/{societyId}/units/{unitId}/vehicles")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addUnitVehicle(
            @PathVariable String societyId,
            @PathVariable String unitId,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(parkingService.addUnitVehicle(societyId, unitId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/parking/slots/{slotId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getParkingSlot(
            @PathVariable String societyId, @PathVariable String slotId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getParkingSlot(societyId, slotId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/societies/{societyId}/parking/slots/{slotId}/request-change")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestSlotChange(
            @PathVariable String societyId, @PathVariable String slotId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.requestSlotChange(societyId, slotId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/parking/visitor-passes")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVisitorParkingPasses(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.listVisitorParkingPasses(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/visitor-passes")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVisitorParkingPass(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(parkingService.createVisitorParkingPass(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/parking/visitor-passes/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getVisitorParkingPass(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getVisitorParkingPass(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/visitor-passes/{id}/cancel")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelVisitorParkingPass(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.updateVisitorParkingPass(id, true), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/visitor-passes/{id}/extend")
    public ResponseEntity<ApiResponse<Map<String, Object>>> extendVisitorParkingPass(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.updateVisitorParkingPass(id, false), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/parking/incidents/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getParkingIncident(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getParkingIncident(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/incidents/{id}/resolve")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolveParkingIncident(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.updateParkingIncidentStatus(id, ParkingIncidentStatus.RESOLVED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/incidents/{id}/escalate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalateParkingIncident(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.updateParkingIncidentStatus(id, ParkingIncidentStatus.ESCALATED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/incidents/{id}/false-resolution")
    public ResponseEntity<ApiResponse<Map<String, Object>>> falseAlarmParkingIncident(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.updateParkingIncidentStatus(id, ParkingIncidentStatus.FALSE_ALARM), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/parking/violations")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listParkingViolations(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.listParkingViolations(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/parking/stickers")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listStickers(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.listVehicleStickers(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/guard/vehicles/lookup")
    public ResponseEntity<ApiResponse<Map<String, Object>>> guardVehicleLookup(
            @RequestParam(defaultValue = "") String q, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.lookupVehicles(q), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/parking/hardware-readiness")
    public ResponseEntity<ApiResponse<Map<String, Object>>> parkingHardwareReadiness(
            @PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getParkingHardwareReadiness(societyId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/parking/rules")
    public ResponseEntity<ApiResponse<Map<String, Object>>> parkingRules(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.getParkingRules(), ApiConstants.extractTraceId(request)));
    }
}
