package com.se100.se100backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
// Tắt job leo thang SOS: test này nối Neon dùng chung, job chạy sẽ ghi Notifications/System_Logs thật
@TestPropertySource(locations = "file:.env", properties = "app.sos.escalation.enabled=false")
class Se100backendApplicationTests {

	@Test
	void contextLoads() {
	}

}
