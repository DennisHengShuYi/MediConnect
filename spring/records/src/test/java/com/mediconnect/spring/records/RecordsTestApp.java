package com.mediconnect.spring.records;

import com.mediconnect.api.IAppointmentService;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;

import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * Starts only this module, with a database in memory. The services of the other modules are not here, so the
 * ones this module needs are made up. Each test sets what the made-up service answers. When a module is
 * ready, replace its mock with the real thing or keep the mock for fast tests.
 */
@SpringBootApplication
class RecordsTestApp {

    @Bean
    IAuthService authService() {
        return Mockito.mock(IAuthService.class);
    }

    @Bean
    IUserService userService() {
        return Mockito.mock(IUserService.class);
    }

    @Bean
    IAppointmentService appointmentService() {
        return Mockito.mock(IAppointmentService.class);
    }
}
