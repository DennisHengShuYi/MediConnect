package com.mediconnect.osgi.user;

import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CreateAdminRequest;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** UC1.1. Only an admin can create an admin, so the system creates the first one when it starts. */
@Component(service = FirstAdminCreator.class, immediate = true)
public class FirstAdminCreator {

    private static final Logger LOG = LoggerFactory.getLogger(FirstAdminCreator.class);

    @Activate
    public FirstAdminCreator(@Reference(name = "users") IUserService users,
            @Reference(name = "tables") UserTables tables, @Reference(name = "settings") UserSettings settings) {
        if (!tables.inTransaction(AccountStore::hasAdmin)) {
            createAdmin(users, settings);
        }
    }

    private static void createAdmin(IUserService users, UserSettings settings) {
        boolean random = settings.adminPassword().isBlank();
        String password = random ? Tokens.create() : settings.adminPassword();
        try {
            users.createAdmin(new CreateAdminRequest("First Admin", settings.adminEmail(), password, "0000000000"));
        } catch (MediConnectException e) {
            LOG.error("The first admin could not be created: {}", e.getMessage());
            return;
        }
        if (random) {
            LOG.warn("Created the first admin. This is shown only once. Email: {} password: {}",
                    settings.adminEmail(), password);
        } else {
            LOG.info("Created the first admin {} with the password from the settings", settings.adminEmail());
        }
    }
}
