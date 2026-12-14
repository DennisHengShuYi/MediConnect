package com.mediconnect.osgi.user;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;

/**
 * This module's settings, from etc/com.mediconnect.user.cfg in the Karaf folder. When that file changes,
 * Karaf restarts this component and everything that uses it, so the new settings work straight away.
 */
@Component(service = UserSettings.class, configurationPid = "com.mediconnect.user")
public record UserSettings(String adminEmail, String adminPassword, String passwordLinkAddress,
        int passwordLinkMinutes, Mail mail) {

    /** The names in the file, with "." instead of "_", and the values used when the file has none. */
    public @interface Config {

        String admin_email() default "admin@mediconnect.local";

        String admin_password() default "";

        String password_link_address() default "http://localhost:8181/user/reset-password.html";

        int password_link_minutes() default 30;

        String mail_host() default "";

        int mail_port() default 587;

        String mail_username() default "";

        String mail_password() default "";

        String mail_from() default "no-reply@mediconnect.local";
    }

    /** The mail server. Without a host, emails are written to the log. */
    public record Mail(String host, int port, String username, String password, String from) {

        /** The password stays out of logs. */
        @Override
        public String toString() {
            return "Mail[host=" + host + "]";
        }
    }

    @Activate
    public UserSettings(Config config) {
        this(config.admin_email(), config.admin_password(), config.password_link_address(),
                config.password_link_minutes(), new Mail(config.mail_host(), config.mail_port(),
                        config.mail_username(), config.mail_password(), config.mail_from()));
    }

    /** The passwords stay out of logs. */
    @Override
    public String toString() {
        return "UserSettings[adminEmail=" + adminEmail + "]";
    }
}
