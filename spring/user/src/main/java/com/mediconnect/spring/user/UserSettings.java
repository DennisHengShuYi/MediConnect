package com.mediconnect.spring.user;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** This module's settings, from application.properties in spring/app. */
@Component
record UserSettings(String adminEmail, String adminPassword, String passwordLinkAddress, int passwordLinkMinutes,
        String mailFrom) {

    UserSettings(@Value("${mediconnect.admin.email:admin@mediconnect.local}") String adminEmail,
            @Value("${mediconnect.admin.password:}") String adminPassword,
            @Value("${mediconnect.password-link.address:http://localhost:8080/user/reset-password.html}")
            String passwordLinkAddress,
            @Value("${mediconnect.password-link.minutes:30}") int passwordLinkMinutes,
            @Value("${mediconnect.mail.from:no-reply@mediconnect.local}") String mailFrom) {
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.passwordLinkAddress = passwordLinkAddress;
        this.passwordLinkMinutes = passwordLinkMinutes;
        this.mailFrom = mailFrom;
    }

    /** The passwords stay out of logs. */
    @Override
    public String toString() {
        return "UserSettings[adminEmail=" + adminEmail + "]";
    }
}
