package com.RuanPablo2.fleet_document_service.services;

import com.RuanPablo2.fleet_document_service.dtos.QuoteApprovedEventDTO;
import com.RuanPablo2.fleet_document_service.dtos.QuoteVehicleApprovedDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteCoverageApprovedDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.IContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentServiceTest {

    private final Locale originalLocale = Locale.getDefault();

    @BeforeEach
    void useEnglishServer() {
        Locale.setDefault(Locale.US);
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    @Test
    void formatIssueDate_ShouldUsePortugueseMonths() {
        assertEquals("06 de junho de 2026", DocumentService.formatIssueDate(LocalDate.of(2026, 6, 6)));
    }

    @Test
    void formatProposalNumber_ShouldUseTheIssueYear() {
        assertEquals("2026-01299", DocumentService.formatProposalNumber(1299L, LocalDate.of(2026, 12, 31)));
        assertEquals("2027-01299", DocumentService.formatProposalNumber(1299L, LocalDate.of(2027, 1, 1)));
    }

    @Test
    void generatePdf_ShouldUseBrazilianNumbers() {
        TemplateEngine templateEngine = mock(TemplateEngine.class);
        ArgumentCaptor<IContext> context = ArgumentCaptor.forClass(IContext.class);
        when(templateEngine.process(eq("proposta"), context.capture())).thenReturn("<html><body>PDF</body></html>");
        DocumentService documentService = new DocumentService(templateEngine, mock(RabbitTemplate.class));

        documentService.generatePdf(new QuoteApprovedEventDTO(
                1L, "Transporte BR", "11.111.111/0001-11", "Corretora", "dono@example.com",
                new BigDecimal("7047.33"), new BigDecimal("50000.00"),
                List.of(new QuoteVehicleApprovedDTO("Modelo", "2019-5", "ABC-1234",
                        new BigDecimal("50000.00"), new BigDecimal("7047.33"),
                        List.of(new QuoteCoverageApprovedDTO("CASCO", new BigDecimal("100.00"), null))))));

        assertEquals("7.047,33", context.getValue().getVariable("totalPremium"));
        assertTrue(context.getValue().getVariable("vehicles").toString().contains("100% da FIPE"));
    }
}
