package com.example.meetingroombooking.organization.entity;

import com.example.meetingroombooking.common.entity.BaseEntity;
import com.example.meetingroombooking.common.enums.ResourceType;
import com.example.meetingroombooking.common.enums.Status;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "organization")
public class Organization extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 30)
    private ResourceType resourceType;

    @Column(name = "organization_name", nullable = false, length = 150)
    private String organizationName;

    @Column(name = "slug", nullable = false, length = 100, unique = true)
    private String slug;

    @Column(name = "time_zone", nullable = false, length = 60)
    private String timeZone = "UTC";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status = Status.ACTIVE;
}