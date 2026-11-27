package com.societyos.society.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.societyos.society.infrastructure.persistence.SocietyEntity;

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
    public static PublicSocietyResponse from(SocietyEntity entity) {
        return new PublicSocietyResponse(
            entity.getId().toString(),
            entity.getName(),
            entity.getCity(),
            entity.getState(),
            entity.getCategory(),
            entity.getTotalUnits(),
            entity.getImageUrl(),
            entity.isVerified()
        );
    }
}
