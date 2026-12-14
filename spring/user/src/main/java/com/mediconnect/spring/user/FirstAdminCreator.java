package com.mediconnect.spring.user;

import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.Role;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** UC1.1. Only an admin can create an admin, so the system creates the first one when it starts. */
@Component
class FirstAdminCreator implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(FirstAdminCreator.class);

    private final IUserService users;
    private final UserAccountRepository accounts;
    private final UserSettings settings;

    FirstAdminCreator(IUserService users, UserAccountRepository accounts, UserSettings settings) {
        this.users = users;
        this.accounts = accounts;
        this.settings = settings;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (accounts.existsByRole(Role.ADMIN)) {
            return;
        }
        boolean random = settings.adminPassword().isBlank();
        String password = random ? Tokens.create() : settings.adminPassword();
        try {
            users.createAdmin(new CreateAdminRequest("First Admin", settings.adminEmail(), password, "0000000000"));
        } catch (MediConnectException e) {
            LOG.error("The first admin could not be created: {}", e.getMessage());
            return;
        }
        if (random) {
            LOG.warn("Created the first admin. This is shown only once.\n  email: {}\n  password: {}",
                    settings.adminEmail(), password);
        } else {
            LOG.info("Created the first admin {} with the password from the settings", settings.adminEmail());
        }
    }
}
