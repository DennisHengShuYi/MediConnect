package com.mediconnect.spring;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.env.Environment;

/**
 * Gives a test its own empty MySQL database and deletes it afterwards, so tests never touch the data you
 * work with. Add it to every test in this folder that starts the app:
 * {@code @ContextConfiguration(initializers = TestDatabase.class)}.
 *
 * <p>It uses the same MySQL as the app, from docker-compose.yml or from SPRING_DATASOURCE_URL.
 */
class TestDatabase implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext app) {
        Environment settings = app.getEnvironment();
        String name = "mediconnect_test_" + UUID.randomUUID().toString().replace("-", "");
        String address = settings.getRequiredProperty("spring.datasource.url")
                .replaceFirst("(jdbc:mysql://[^/]+/)[^?]*", "$1" + name);
        String user = settings.getRequiredProperty("spring.datasource.username");
        String password = settings.getRequiredProperty("spring.datasource.password");
        if (!address.contains(name)) {
            throw new IllegalStateException("spring.datasource.url must look like jdbc:mysql://host:port/database");
        }

        TestPropertyValues.of("spring.datasource.url=" + address).applyTo(app);
        app.addApplicationListener(event -> {
            if (event instanceof ContextClosedEvent closed && closed.getApplicationContext() == app) {
                delete(name, address, user, password);
            }
        });
    }

    private static void delete(String name, String address, String user, String password) {
        try (Connection connection = DriverManager.getConnection(address, user, password);
                Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE " + name);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not delete the test database " + name, e);
        }
    }
}
