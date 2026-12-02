package com.societyos.society.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "society")
public class SocietyEntity {

    @Id
    @Column(columnDefinition = "uuid")
    private UUID id;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(nullable = false)
    private String name;

    @Column(name = "legal_name")
    private String legalName;

    @Column(nullable = false)
    private String category;

    @Column(name = "address_line1")
    private String addressLine1;

    @Column(name = "address_line2")
    private String addressLine2;

    @Column(nullable = false)
    private String city;

    @Column(nullable = false)
    private String state;

    private String pincode;

    @Column(nullable = false)
    private String country;

    @Column(name = "total_units", nullable = false)
    private int totalUnits;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "is_publicly_discoverable", nullable = false)
    private boolean publiclyDiscoverable;

    @Column(name = "is_verified", nullable = false)
    private boolean verified;

    @Column(nullable = false)
    private String status;

    @Column(name = "plan_code", nullable = false)
    private String planCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID();
        var now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    // Getters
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
    public String getStatus() { return status; }
    public String getPlanCode() { return planCode; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    // ---- Domain mapping methods ----

    public com.societyos.society.domain.Society toDomain() {
        return new com.societyos.society.domain.Society(
            this.id,
            this.slug,
            this.name,
            this.legalName,
            this.category,
            this.addressLine1,
            this.addressLine2,
            this.city,
            this.state,
            this.pincode,
            this.country,
            this.totalUnits,
            this.imageUrl,
            this.publiclyDiscoverable,
            this.verified,
            com.societyos.society.domain.SocietyStatus.valueOf(this.status),
            this.planCode,
            this.createdAt,
            this.updatedAt
        );
    }

    public static SocietyEntity fromDomain(com.societyos.society.domain.Society society) {
        SocietyEntity entity = new SocietyEntity();
        entity.id = society.getId();
        entity.slug = society.getSlug();
        entity.name = society.getName();
        entity.legalName = society.getLegalName();
        entity.category = society.getCategory();
        entity.addressLine1 = society.getAddressLine1();
        entity.addressLine2 = society.getAddressLine2();
        entity.city = society.getCity();
        entity.state = society.getState();
        entity.pincode = society.getPincode();
        entity.country = society.getCountry();
        entity.totalUnits = society.getTotalUnits();
        entity.imageUrl = society.getImageUrl();
        entity.publiclyDiscoverable = society.isPubliclyDiscoverable();
        entity.verified = society.isVerified();
        entity.status = society.getStatus().name();
        entity.planCode = society.getPlanCode();
        entity.createdAt = society.getCreatedAt();
        entity.updatedAt = society.getUpdatedAt();
        return entity;
    }
}
