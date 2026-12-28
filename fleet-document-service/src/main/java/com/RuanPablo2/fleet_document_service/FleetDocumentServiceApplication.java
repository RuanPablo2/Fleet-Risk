package com.RuanPablo2.fleet_document_service;

import com.ruanpablo2.fleet_common.exceptions.GlobalExceptionHandler;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(GlobalExceptionHandler.class)
public class FleetDocumentServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(FleetDocumentServiceApplication.class, args);
	}

}
