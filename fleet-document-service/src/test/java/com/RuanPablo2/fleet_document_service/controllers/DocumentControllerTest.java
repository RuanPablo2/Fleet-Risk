package com.RuanPablo2.fleet_document_service.controllers;

import com.RuanPablo2.fleet_document_service.dtos.QuoteApprovedEventDTO;
import com.RuanPablo2.fleet_document_service.services.DocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
@Import(DocumentService.class)
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DocumentService documentService;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void generateProposal() {
        documentService.generatePdf(new QuoteApprovedEventDTO(
                1L, "Viação Estrela", "32.508.514/0001-49", "Mesma Corretora", "dono@example.com",
                new BigDecimal("1500.00"), new BigDecimal("50000.00"), List.of()));
    }

    @Test
    void download_ShouldReturnPdf_ToOwner() throws Exception {
        mockMvc.perform(get("/api/v1/documents/quotes/1/download").header("X-Broker-Email", "dono@example.com"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
    }

    @Test
    void download_ShouldReturn403_ToAnotherBroker() throws Exception {
        mockMvc.perform(get("/api/v1/documents/quotes/1/download").header("X-Broker-Email", "intruso@example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void download_ShouldReturn404_WhenProposalDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/v1/documents/quotes/99/download").header("X-Broker-Email", "dono@example.com"))
                .andExpect(status().isNotFound());
    }

    @Test
    void generatePdf_ShouldPropagateFailures() {
        assertThrows(IllegalStateException.class, () -> documentService.generatePdf(new QuoteApprovedEventDTO(
                2L, "Cliente", null, null, "dono@example.com", null, null, List.of())));
    }

    @Test
    void download_ShouldReturn400_WithoutIdentity() throws Exception {
        mockMvc.perform(get("/api/v1/documents/quotes/1/download"))
                .andExpect(status().isBadRequest());
    }
}
