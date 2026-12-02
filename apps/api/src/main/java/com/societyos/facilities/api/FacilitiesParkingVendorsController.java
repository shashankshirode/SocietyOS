package com.societyos.facilities.api;

import com.societyos.facilities.application.FacilityBookingService;
import com.societyos.facilities.application.FacilityOpsService;
import com.societyos.facilities.application.ParkingAndVehicleService;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for Facilities, Amenity Slot Bookings, Guest Rooms, Parking, Vendors, Assets, Work Orders, Inventory, and Ops Logs.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Facilities, Parking, Vendors, Assets & Ops", description = "Atomic concurrency-safe facility bookings, guest rooms, parking, vendors, AMC, assets, work orders, inventory & compliance ops")
public class FacilitiesParkingVendorsController {

    private final FacilityBookingService bookingService;
    private final ParkingAndVehicleService parkingService;
    private final FacilityOpsService opsService;

    public FacilitiesParkingVendorsController(
            FacilityBookingService bookingService,
            ParkingAndVehicleService parkingService,
            FacilityOpsService opsService) {
        this.bookingService = bookingService;
        this.parkingService = parkingService;
        this.opsService = opsService;
    }

    @GetMapping({"/facilities", "/societies/{societyId}/facilities"})
    @Operation(summary = "List society facilities")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFacilities(
            @PathVariable(required = false) String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.listFacilities(societyId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/facility-bookings", "/facilities/bookings"})
    @Operation(summary = "List facility bookings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBookings(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.listBookings(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/facility-bookings", "/facilities/{facilityId}/book"})
    @Operation(summary = "Book a facility slot with atomic database locking to prevent overlapping double bookings (409 Conflict)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookFacility(
            @PathVariable(required = false) String facilityId,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(bookingService.bookFacility(facilityId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/facility-bookings/{bookingId}/cancel")
    @Operation(summary = "Cancel facility booking and free slot immediately")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelBooking(
            @PathVariable String bookingId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.cancelBooking(bookingId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/facility-bookings/{bookingId}/check-in")
    @Operation(summary = "Verify QR and check into facility booking")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkInBooking(
            @PathVariable String bookingId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.checkInBooking(bookingId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/guest-rooms/bookings")
    @Operation(summary = "List guest room bookings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listGuestRooms(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.listGuestRooms(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/guest-rooms/bookings")
    @Operation(summary = "Reserve society guest suite")
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookGuestRoom(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(bookingService.bookGuestRoom(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/parking/slots", "/societies/{societyId}/parking/slots"})
    @Operation(summary = "List parking slots")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listParkingSlots(
            @PathVariable(required = false) String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.listParkingSlots(societyId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/slots")
    @Operation(summary = "Allocate or create parking slot")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createParkingSlot(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(parkingService.createParkingSlot(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/parking/incidents")
    @Operation(summary = "List parking incidents and violations")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listParkingIncidents(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(parkingService.listParkingIncidents(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/parking/incidents")
    @Operation(summary = "Report parking violation")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reportParkingIncident(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(parkingService.reportParkingIncident(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/facility-ops/dashboard")
    @Operation(summary = "Get Facility Manager live operations summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> facilityOpsDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.getFacilityOpsDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/vendors")
    @Operation(summary = "List registered society vendors")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVendors(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listVendors(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/vendors")
    @Operation(summary = "Register a vendor")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVendor(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(opsService.createVendor(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/amc-contracts")
    @Operation(summary = "List AMC service contracts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAmcs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listAmcs(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/assets")
    @Operation(summary = "List society infrastructure assets")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAssets(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listAssets(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/work-orders")
    @Operation(summary = "List maintenance work orders")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listWorkOrders(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listWorkOrders(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/work-orders")
    @Operation(summary = "Create maintenance work order")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createWorkOrder(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(opsService.createWorkOrder(body), ApiConstants.extractTraceId(request)));
    }

    @PatchMapping("/work-orders/{woId}")
    @Operation(summary = "Update work order status and completion cost")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateWorkOrder(
            @PathVariable String woId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.updateWorkOrder(woId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inventory")
    @Operation(summary = "List facility inventory items")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listInventory(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listInventory(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/purchase-requests")
    @Operation(summary = "List facility purchase requests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPurchaseRequests(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listPurchaseRequests(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/purchase-requests")
    @Operation(summary = "Create purchase request for maintenance supplies or capex")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPurchaseRequest(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(opsService.createPurchaseRequest(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/facility-ops/logs")
    @Operation(summary = "List facility operations logs (housekeeping, waste, lifts, fire, water, DG)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listOpsLogs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(opsService.listOpsLogs(100), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/facility-ops/logs")
    @Operation(summary = "Record daily facility operations log")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordOpsLog(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(opsService.recordOpsLog(body), ApiConstants.extractTraceId(request)));
    }
}
