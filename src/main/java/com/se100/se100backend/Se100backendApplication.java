package com.se100.se100backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableJpaAuditing
@EnableScheduling
public class Se100backendApplication {

	public static void main(String[] args) {
		SpringApplication.run(Se100backendApplication.class, args);
	}

}
