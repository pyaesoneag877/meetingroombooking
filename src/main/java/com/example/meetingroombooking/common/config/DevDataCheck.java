package com.example.meetingroombooking.common.config;

import com.example.meetingroombooking.common.enums.ResourceType;
import com.example.meetingroombooking.organization.entity.Branch;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.BranchRepository;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("dev-check")
@RequiredArgsConstructor
public class DevDataCheck implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;

    @Override
    public void run(String... args) {
        Organization org = null;
        Branch branch = null;
        User user = null;
        try {
            org = new Organization();
            org.setResourceType(ResourceType.MEETING_ROOM);
            org.setOrganizationName("Check Org");
            org.setSlug("check-org-" + System.currentTimeMillis());
            org = organizationRepository.save(org);

            branch = new Branch();
            branch.setBranchName("HQ");
            branch.setOrganization(org);
            branch = branchRepository.save(branch);

            user = new User();
            user.setOrganization(org);
            user.setBranch(branch);
            user.setName("Check User");
            user.setEmail("  Check@Example.COM ");
            user.setPasswordHash("dummy");
            user.setRole(Role.OWNER);
            user = userRepository.save(user);

            log.info("DEV-CHECK user email = [{}]", user.getEmail());
            log.info("DEV-CHECK createdAt = {}", user.getCreatedAt());
            log.info("DEV-CHECK found by email = {}",
                    userRepository.findByOrganizationIdAndEmailIgnoreCase(
                            org.getId(), "CHECK@example.com").isPresent());
            log.info("DEV-CHECK found by slug+email = {}",
                    userRepository.findByOrganization_SlugAndEmailIgnoreCase(
                            org.getSlug(), "check@example.com").isPresent());
        } finally {
            if (user != null) userRepository.delete(user);
            if (branch != null) branchRepository.delete(branch);
            if (org != null) organizationRepository.delete(org);
            log.info("DEV-CHECK cleanup done");
        }
    }
}