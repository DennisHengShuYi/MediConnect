package com.mediconnect.spring.records;

import com.mediconnect.api.IAuthService;

import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * Starts only this module, with a database in memory. The services of the other modules are not here, so the
 * ones this module needs are made up. Add a fake for each one you start to use, such as IAppointmentService.
 */
@SpringBootApplication
class RecordsTestApp {

    @Bean
    IAuthService authService() {
        return Mockito.mock(IAuthService.class);
    }
}
