package com.dentistry;

import org.springframework.boot.SpringApplication;

public class TestDentistryApplication {

	public static void main(String[] args) {
		SpringApplication.from(DentistryApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
