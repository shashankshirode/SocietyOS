package com.societyos.society.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.societyos.society.domain.Society;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicSocietyResponse(
    String id,
    String name,
    String city,
    String state,
    String category,
    int totalUnits,
    String imageUrl,
    boolean isVerified
) {
    public static PublicSocietyResponse from(Society domain) {
        return new PublicSocietyResponse(
            domain.getId().toString(),
            domain.getName(),
            domain.getCity(),
            domain.getState(),
            domain.getCategory(),
            domain.getTotalUnits(),
            domain.getImageUrl(),
            domain.isVerified()
        );
    }
}
