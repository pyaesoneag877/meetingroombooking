package com.example.meetingroombooking.user.repository;

import com.example.meetingroombooking.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<User> findByOrganizationIdAndEmailIgnoreCase(UUID organizationId, String email);

    Optional<User> findByOrganization_SlugAndEmailIgnoreCase(String slug, String email);

    boolean existsByOrganizationIdAndEmailIgnoreCase(UUID organizationId, String email);

    Page<User> findByOrganizationId(UUID organizationId, Pageable pageable);
}