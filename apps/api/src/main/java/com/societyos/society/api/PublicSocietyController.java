package com.societyos.society.api;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import com.societyos.shared.api.PageResponse;
import com.societyos.society.api.response.PublicSocietyResponse;
import com.societyos.society.application.SocietyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/societies")
@Tag(name = "Public Society Directory", description = "Publicly accessible society discovery for onboarding")
@Validated
public class PublicSocietyController {

    private final SocietyService societyService;

    public PublicSocietyController(SocietyService societyService) {
        this.societyService = societyService;
    }

    @GetMapping
    @Operation(summary = "Search publicly discoverable societies",
               description = "Returns paginated list of societies marked as publicly discoverable. Used during resident onboarding.")
    public ResponseEntity<ApiResponse<PageResponse<PublicSocietyResponse>>> searchSocieties(
            @Parameter(description = "Search query matching society name, city, or state")
            @RequestParam(required = false) @Size(max = 100) String query,
            @Parameter(description = "Zero-based page number")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size (1-50)")
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            HttpServletRequest request) {

        var result = societyService.searchPublicSocieties(query, page, size);
        return ResponseEntity.ok(ApiResponse.ok(result, ApiConstants.extractTraceId(request)));
    }
}
