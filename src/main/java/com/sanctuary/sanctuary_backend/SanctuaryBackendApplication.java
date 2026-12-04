package com.sanctuary.sanctuary_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SanctuaryBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(SanctuaryBackendApplication.class, args);
	}

}
