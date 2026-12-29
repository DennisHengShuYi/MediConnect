package com.mediconnect.spring.doctor;

import com.mediconnect.api.IAuthService;
import com.mediconnect.spring.doctor.fake.FakeClock;
import com.mediconnect.spring.doctor.fake.FakeUserService;
import com.mediconnect.spring.doctor.fake.ReceivedEvents;

import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** Starts only this module, with a database in memory and a fake Module 1. */
@SpringBootApplication
class DoctorTestApp {

    @Bean
    FakeUserService fakeUserService() {
        return new FakeUserService();
    }

    /** Only the controller needs it, and DoctorControllerTest has its own. */
    @Bean
    IAuthService fakeAuthService() {
        return Mockito.mock(IAuthService.class);
    }

    @Bean
    FakeClock fakeClock() {
        return new FakeClock();
    }

    @Bean
    ReceivedEvents receivedEvents() {
        return new ReceivedEvents();
    }
}
