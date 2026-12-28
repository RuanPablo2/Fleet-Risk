package com.ruanpablo2.fleet_quote_service;

import com.ruanpablo2.fleet_common.exceptions.GlobalExceptionHandler;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
@Import(GlobalExceptionHandler.class)
public class FleetQuoteServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(FleetQuoteServiceApplication.class, args);
	}

}
