package com.ruanpablo2.fleet_quote_service.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruanpablo2.fleet_common.dtos.QuoteRequest;
import com.ruanpablo2.fleet_common.dtos.QuoteVehicleRequest;
import com.ruanpablo2.fleet_common.dtos.VehicleCoverageRequest;
import com.ruanpablo2.fleet_common.enums.CoverageType;
import com.ruanpablo2.fleet_quote_service.entities.Quote;
import com.ruanpablo2.fleet_common.exceptions.UnauthorizedAccessException;
import com.ruanpablo2.fleet_quote_service.services.BrokerMessageService;
import com.ruanpablo2.fleet_quote_service.services.QuoteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(QuoteController.class)
class QuoteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private QuoteService quoteService;

    @MockitoBean
    private BrokerMessageService brokerMessageService;

    @Test
    void createQuote_ShouldReturn200_WhenRequestIsValid() throws Exception {

        String brokerName = "Corretora Top Seguros";
        String brokerEmail = "demo@fleetrisk.com";

        VehicleCoverageRequest coverage = new VehicleCoverageRequest(
                CoverageType.RCF_DM,
                null,
                new BigDecimal("50000")
        );

        QuoteVehicleRequest vehicleReq = new QuoteVehicleRequest(
                "ABC-1234",
                "001004-9",
                "2020-1",
                List.of(coverage)
        );

        QuoteRequest request = new QuoteRequest(
                "Viação Estrela",
                "32.508.514/0001-49",
                brokerName,
                List.of(vehicleReq)
        );

        Quote mockQuote = new Quote();
        mockQuote.setId(1L);
        mockQuote.setCustomerName("Viação Estrela");

        when(quoteService.createInitialQuote(any(QuoteRequest.class), eq(brokerName), anyString()))
                .thenReturn(mockQuote);

        mockMvc.perform(post("/api/v1/quotes")
                        .header("X-Broker-Name", brokerName)
                        .header("X-Broker-Email", brokerEmail)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))

                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.customerName").value("Viação Estrela"));
    }

    @Test
    void getQuote_ShouldReturn403_WhenQuoteBelongsToAnotherBroker() throws Exception {
        when(quoteService.getQuoteById(1L, "intruso@example.com"))
                .thenThrow(new UnauthorizedAccessException("Access denied", "QUOTE_403"));

        mockMvc.perform(get("/api/v1/quotes/1").header("X-Broker-Email", "intruso@example.com"))
                .andExpect(status().isForbidden());
    }
}