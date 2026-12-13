package com.mediconnect.spring;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

/** Checks that all modules start together. Needs the MySQL from docker-compose.yml. */
@SpringBootTest
@ContextConfiguration(initializers = TestDatabase.class)
class MediConnectApplicationIT {

	@Test
	void startsWithAllModules() {
	}

}
