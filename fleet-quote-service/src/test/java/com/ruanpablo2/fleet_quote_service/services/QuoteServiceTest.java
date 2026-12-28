package com.ruanpablo2.fleet_quote_service.services;

import com.ruanpablo2.fleet_common.dtos.QuoteCreatedEventDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteRequest;
import com.ruanpablo2.fleet_common.dtos.QuoteVehicleRequest;
import com.ruanpablo2.fleet_common.dtos.VehicleCoverageRequest;
import com.ruanpablo2.fleet_common.enums.CoverageType;
import com.ruanpablo2.fleet_common.exceptions.BusinessRuleException;
import com.ruanpablo2.fleet_common.exceptions.IntegrationException;
import com.ruanpablo2.fleet_common.exceptions.ResourceNotFoundException;
import com.ruanpablo2.fleet_common.exceptions.UnauthorizedAccessException;
import com.ruanpablo2.fleet_quote_service.clients.VehicleClient;
import com.ruanpablo2.fleet_quote_service.dtos.VehicleFipeResponseDTO;
import com.ruanpablo2.fleet_quote_service.entities.Quote;
import com.ruanpablo2.fleet_quote_service.entities.QuoteVehicle;
import com.ruanpablo2.fleet_quote_service.entities.VehicleCoverage;
import com.ruanpablo2.fleet_quote_service.entities.enums.QuoteStatus;
import com.ruanpablo2.fleet_quote_service.repositories.QuoteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuoteServiceTest {

    @Mock
    private QuoteRepository repository;

    @Mock
    private VehicleClient vehicleClient;

    @InjectMocks
    private QuoteService quoteService;

    @Mock
    private org.springframework.amqp.rabbit.core.RabbitTemplate rabbitTemplate;

    @Captor
    private ArgumentCaptor<QuoteCreatedEventDTO> eventCaptor;

    @Test
    void createInitialQuote_ShouldCreateDraftAndFreezeFipeValue() {

        String brokerName = "Corretora Top Seguros";
        String brokerEmail = "corretora@topseguros.com";

        VehicleCoverageRequest coverage = new VehicleCoverageRequest(
                CoverageType.RCF_DM, null, new BigDecimal("50000")
        );

        QuoteVehicleRequest vehicleReq = new QuoteVehicleRequest(
                "ABC-1234", "001004-9", "2020-1", List.of(coverage)
        );

        QuoteRequest request = new QuoteRequest(
                "Viação Estrela", "12.345.678/0001-99", brokerName, List.of(vehicleReq)
        );

        VehicleFipeResponseDTO mockFipeResponse = new VehicleFipeResponseDTO("Fiat Uno", "R$ 35.500,00");
        when(vehicleClient.getVehicleDetails("001004-9", "2020-1")).thenReturn(mockFipeResponse);

        Quote mockSavedQuote = new Quote();
        mockSavedQuote.setId(1L);
        mockSavedQuote.setCustomerName("Viação Estrela");
        mockSavedQuote.setStatus(QuoteStatus.PENDING);

        when(repository.save(any(Quote.class))).thenReturn(mockSavedQuote);

        Quote result = quoteService.createInitialQuote(request, brokerName, brokerEmail);

        assertNotNull(result);
        assertEquals(QuoteStatus.PENDING, result.getStatus());
        verify(repository, times(1)).save(any(Quote.class));
        verify(vehicleClient, times(1)).getVehicleDetails("001004-9", "2020-1");
    }

    @Test
    void createInitialQuote_ShouldFallbackToZeroWhenFipeIsDown() {

        String brokerName = "Corretora Top Seguros";
        String brokerEmail = "corretora@topseguros.com";

        VehicleCoverageRequest coverage = new VehicleCoverageRequest(
                CoverageType.RCF_DM, null, new BigDecimal("80000")
        );

        QuoteVehicleRequest vehicleReq = new QuoteVehicleRequest(
                "XYZ-9876", "004001-2", "2022-1", List.of(coverage)
        );
        QuoteRequest request = new QuoteRequest(
                "Transportes Rápidos", "98.765.432/0001-11", brokerName, List.of(vehicleReq)
        );

        when(vehicleClient.getVehicleDetails(anyString(), anyString())).thenThrow(new RuntimeException("FIPE API Offline"));

        Quote mockSavedQuote = new Quote();
        mockSavedQuote.setStatus(QuoteStatus.PENDING);
        when(repository.save(any(Quote.class))).thenReturn(mockSavedQuote);

        Quote result = quoteService.createInitialQuote(request, brokerName, brokerEmail);

        assertNotNull(result);
        verify(repository, times(1)).save(any(Quote.class));
    }

    @Test
    void calculateQuote_ShouldUpdateDraftAndSendEventToRabbitMQ() {
        Long quoteId = 1L;
        String brokerName = "Corretora Top Seguros";
        String brokerEmail = "corretora@topseguros.com";

        VehicleCoverageRequest coverageReq = new VehicleCoverageRequest(
                CoverageType.RCF_DM, null, new BigDecimal("50000")
        );

        QuoteVehicleRequest vehicleReq = new QuoteVehicleRequest(
                "ABC-1234", "001004-9", "2020-1", List.of(coverageReq)
        );
        QuoteRequest request = new QuoteRequest(
                "Viação Estrela", "12.345.678/0001-99", brokerName, List.of(vehicleReq)
        );

        Quote existingQuote = new Quote();
        existingQuote.setId(quoteId);
        existingQuote.setCustomerName("Viação Estrela");
        existingQuote.setBrokerName(brokerName);
        existingQuote.setBrokerEmail(brokerEmail);
        existingQuote.setStatus(QuoteStatus.PENDING);

        QuoteVehicle existingVehicle = new QuoteVehicle();
        existingVehicle.setId(100L);
        existingVehicle.setFipeCode("001004-9");
        existingVehicle.setYearId("2020-1");

        VehicleCoverage covEntity = new VehicleCoverage();
        covEntity.setType(CoverageType.RCF_DM);
        covEntity.setLimitAmount(new BigDecimal("50000"));
        existingVehicle.addCoverage(covEntity);

        existingQuote.addVehicle(existingVehicle);

        when(repository.findById(quoteId)).thenReturn(Optional.of(existingQuote));
        when(repository.save(any(Quote.class))).thenReturn(existingQuote);

        VehicleFipeResponseDTO mockFipeResponse = new VehicleFipeResponseDTO("Fiat Uno", "R$ 35.500,00");
        when(vehicleClient.getVehicleDetails("001004-9", "2020-1")).thenReturn(mockFipeResponse);

        quoteService.calculateQuote(quoteId, request, brokerEmail);

        verify(rabbitTemplate, times(1)).convertAndSend(
                eq("fleet.quote.events"),
                eq("quote.created.key"),
                eventCaptor.capture()
        );

        QuoteCreatedEventDTO capturedEvent = eventCaptor.getValue();

        assertEquals(quoteId, capturedEvent.quoteId());
        assertFalse(capturedEvent.vehicles().isEmpty());
        assertEquals("001004-9", capturedEvent.vehicles().get(0).fipeCode());
    }

    @Test
    void approveQuote_ShouldThrowException_WhenStatusIsNotCalculated() {

        Long quoteId = 1L;
        String brokerEmail = "corretora@topseguros.com";

        Quote pendingQuote = new Quote();
        pendingQuote.setId(quoteId);
        pendingQuote.setBrokerEmail(brokerEmail);
        pendingQuote.setStatus(QuoteStatus.PENDING);

        when(repository.findById(quoteId)).thenReturn(Optional.of(pendingQuote));

        BusinessRuleException exception = assertThrows(BusinessRuleException.class, () -> {
            quoteService.approveQuote(quoteId, brokerEmail);
        });

        assertEquals("Cannot approve a quote that is not in CALCULATED status.", exception.getMessage());
        verify(repository, never()).save(any(Quote.class));
        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    @Test
    void quoteOperations_ShouldDenyBrokerWithSameNameButDifferentEmail() {
        Quote quote = new Quote();
        quote.setId(1L);
        quote.setBrokerName("Corretora Top Seguros");
        quote.setBrokerEmail("corretora@topseguros.com");
        quote.setStatus(QuoteStatus.CALCULATED);

        when(repository.findById(1L)).thenReturn(Optional.of(quote));

        String intruder = "intruso@example.com";

        assertThrows(UnauthorizedAccessException.class, () -> quoteService.getQuoteById(1L, intruder));
        assertThrows(UnauthorizedAccessException.class, () -> quoteService.updateQuote(1L, null, intruder));
        assertThrows(UnauthorizedAccessException.class, () -> quoteService.calculateQuote(1L, null, intruder));
        assertThrows(UnauthorizedAccessException.class, () -> quoteService.approveQuote(1L, intruder));
        assertThrows(UnauthorizedAccessException.class, () -> quoteService.resendDocument(1L, intruder));
        assertSame(quote, quoteService.getQuoteById(1L, "corretora@topseguros.com"));

        verify(repository, never()).save(any(Quote.class));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void createInitialQuote_ShouldThrowNotFound_WhenVehicleDoesNotExistInFipe() {
        when(vehicleClient.getVehicleDetails(anyString(), anyString())).thenThrow(
                HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        assertThrows(ResourceNotFoundException.class, () -> quoteService.createInitialQuote(
                requestWith(new VehicleCoverageRequest(CoverageType.CASCO, new BigDecimal("100"), null)),
                "Corretora", "corretora@topseguros.com"));
        verify(repository, never()).save(any(Quote.class));
    }

    @Test
    void calculateQuote_ShouldNotSendCascoToPricing_WhenFipeIsDown() {
        prepareOwnedQuoteWithFipeDown();

        assertThrows(IntegrationException.class, () -> quoteService.calculateQuote(1L,
                requestWith(new VehicleCoverageRequest(CoverageType.CASCO, new BigDecimal("100"), null)),
                "corretora@topseguros.com"));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void calculateQuote_ShouldProceedWithoutCasco_WhenFipeIsDown() {
        prepareOwnedQuoteWithFipeDown();

        quoteService.calculateQuote(1L,
                requestWith(new VehicleCoverageRequest(CoverageType.RCF_DM, null, new BigDecimal("50000"))),
                "corretora@topseguros.com");
        verify(rabbitTemplate).convertAndSend(eq("fleet.quote.events"), eq("quote.created.key"), any(Object.class));
    }

    private void prepareOwnedQuoteWithFipeDown() {
        Quote quote = new Quote();
        quote.setId(1L);
        quote.setBrokerEmail("corretora@topseguros.com");
        when(repository.findById(1L)).thenReturn(Optional.of(quote));
        when(repository.save(any(Quote.class))).thenReturn(quote);
        when(vehicleClient.getVehicleDetails(anyString(), anyString())).thenThrow(new RuntimeException("offline"));
        quote.setStatus(QuoteStatus.PENDING);
    }

    private QuoteRequest requestWith(VehicleCoverageRequest coverage) {
        return new QuoteRequest("Viação Estrela", "32.508.514/0001-49", "Corretora",
                List.of(new QuoteVehicleRequest("ABC-1234", "001004-9", "2020-1", List.of(coverage))));
    }

    @Test
    void getQuoteById_ShouldDenyAccess_WhenQuoteHasNoOwnerEmail() {
        Quote quote = new Quote();
        when(repository.findById(1L)).thenReturn(Optional.of(quote));

        assertThrows(UnauthorizedAccessException.class, () -> quoteService.getQuoteById(1L, null));
        assertThrows(UnauthorizedAccessException.class, () -> quoteService.getQuoteById(1L, "corretora@topseguros.com"));
    }
}