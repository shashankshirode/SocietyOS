package com.societyos.society.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class Society {

    private final UUID id;
    private final String slug;
    private final String name;
    private final String legalName;
    private final String category;
    private final String addressLine1;
    private final String addressLine2;
    private final String city;
    private final String state;
    private final String pincode;
    private final String country;
    private final int totalUnits;
    private final String imageUrl;
    private final boolean publiclyDiscoverable;
    private final boolean verified;
    private final SocietyStatus status;
    private final String planCode;
    private final Instant createdAt;
    private final Instant updatedAt;

    public Society(
            UUID id,
            String slug,
            String name,
            String legalName,
            String category,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String pincode,
            String country,
            int totalUnits,
            String imageUrl,
            boolean publiclyDiscoverable,
            boolean verified,
            SocietyStatus status,
            String planCode,
            Instant createdAt,
            Instant updatedAt) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Society name must not be blank");
        }
        if (city == null || city.isBlank()) {
            throw new IllegalArgumentException("City must not be blank");
        }
        if (state == null || state.isBlank()) {
            throw new IllegalArgumentException("State must not be blank");
        }
        if (totalUnits < 0) {
            throw new IllegalArgumentException("Total units must not be negative");
        }
        this.id = id != null ? id : UUID.randomUUID();
        this.slug = (slug != null && !slug.isBlank())
                ? slug
                : name.toLowerCase().replaceAll("[^a-z0-9]+", "-");
        this.name = name.trim();
        this.legalName = legalName;
        this.category = (category != null && !category.isBlank()) ? category : "Residential Community";
        this.addressLine1 = addressLine1;
        this.addressLine2 = addressLine2;
        this.city = city.trim();
        this.state = state.trim();
        this.pincode = pincode;
        this.country = (country != null && !country.isBlank()) ? country : "India";
        this.totalUnits = totalUnits;
        this.imageUrl = imageUrl;
        this.publiclyDiscoverable = publiclyDiscoverable;
        this.verified = verified;
        this.status = status != null ? status : SocietyStatus.PENDING;
        this.planCode = (planCode != null && !planCode.isBlank()) ? planCode : "STANDARD";
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : Instant.now();
    }

    public boolean isDiscoverableForOnboarding() {
        return this.publiclyDiscoverable && this.status.isActive();
    }

    public UUID getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getLegalName() { return legalName; }
    public String getCategory() { return category; }
    public String getAddressLine1() { return addressLine1; }
    public String getAddressLine2() { return addressLine2; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPincode() { return pincode; }
    public String getCountry() { return country; }
    public int getTotalUnits() { return totalUnits; }
    public String getImageUrl() { return imageUrl; }
    public boolean isPubliclyDiscoverable() { return publiclyDiscoverable; }
    public boolean isVerified() { return verified; }
    public SocietyStatus getStatus() { return status; }
    public String getPlanCode() { return planCode; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Society society)) return false;
        return Objects.equals(id, society.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
