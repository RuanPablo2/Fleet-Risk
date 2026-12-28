package com.ruanpablo2.fleet_quote_service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "GEMINI_API_KEY=test")
@ActiveProfiles("test")
class FleetQuoteServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
