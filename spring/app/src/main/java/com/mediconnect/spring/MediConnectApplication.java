package com.mediconnect.spring;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Starts every module. It finds all classes under {@code com.mediconnect.spring}. */
@SpringBootApplication
public class MediConnectApplication {

	public static void main(String[] args) {
		SpringApplication.run(MediConnectApplication.class, args);
	}

}
