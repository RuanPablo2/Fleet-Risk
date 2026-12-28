package com.ruanpablo2.fleet_notification_service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"MAIL_USERNAME=test@example.com", "MAIL_PASSWORD=test"})
class FleetNotificationServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
