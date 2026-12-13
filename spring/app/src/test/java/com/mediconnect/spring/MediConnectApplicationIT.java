package com.mediconnect.spring;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/** Checks that all modules start together. Needs the database from docker-compose.yml. */
@SpringBootTest
class MediConnectApplicationIT {

	@Test
	void startsWithAllModules() {
	}

}
