package com.se100.se100backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(locations = "file:.env")
class Se100backendApplicationTests {

	@Test
	void contextLoads() {
	}

}
