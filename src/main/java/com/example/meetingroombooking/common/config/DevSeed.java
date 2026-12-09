package com.example.meetingroombooking.common.config;

import com.example.meetingroombooking.common.enums.ResourceType;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("dev-seed")
@RequiredArgsConstructor
public class DevSeed implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (organizationRepository.existsBySlug("demo")) {
            log.info("DEV-SEED demo organization already exists");
            return;
        }

        Organization organization = new Organization();
        organization.setResourceType(ResourceType.MEETING_ROOM);
        organization.setOrganizationName("Demo Company");
        organization.setSlug("demo");
        organization = organizationRepository.save(organization);

        User owner = new User();
        owner.setOrganization(organization);
        owner.setName("Demo Owner");
        owner.setEmail("owner@demo.com");
        owner.setPasswordHash(passwordEncoder.encode("Password123!"));
        owner.setRole(Role.OWNER);
        userRepository.save(owner);

        log.info("DEV-SEED created demo organization and owner@demo.com");
    }
}