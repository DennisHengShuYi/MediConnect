package com.mediconnect.spring.user;

import com.mediconnect.spring.user.fake.FakeClock;
import com.mediconnect.spring.user.fake.FakeEmailSender;
import com.mediconnect.spring.user.fake.ReceivedEvents;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Starts only this module, with a database in memory and nothing that reaches the outside. */
@SpringBootApplication
class UserTestApp {

    @Bean
    @Primary
    FakeEmailSender fakeEmailSender() {
        return new FakeEmailSender();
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
