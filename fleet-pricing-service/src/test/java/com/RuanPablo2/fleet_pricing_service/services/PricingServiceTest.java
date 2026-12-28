package com.RuanPablo2.fleet_pricing_service.services;

import com.RuanPablo2.fleet_pricing_service.clients.VehicleClient;
import com.RuanPablo2.fleet_pricing_service.dtos.VehicleFipeResponseDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteCalculatedEventDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteCreatedEventDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteVehicleEventDTO;
import com.ruanpablo2.fleet_common.dtos.VehicleCoverageEventDTO;
import com.ruanpablo2.fleet_common.enums.CoverageType;
import com.ruanpablo2.fleet_common.exceptions.IntegrationException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PricingServiceTest {

    private static final VehicleCoverageEventDTO CASCO =
            new VehicleCoverageEventDTO(CoverageType.CASCO, new BigDecimal("100"), null);
    private static final VehicleCoverageEventDTO RCF_DM =
            new VehicleCoverageEventDTO(CoverageType.RCF_DM, null, new BigDecimal("100000"));

    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final VehicleClient vehicleClient = mock(VehicleClient.class);
    private final PricingService service = new PricingService(rabbitTemplate, vehicleClient);

    @Test
    void shouldCalculateCascoAndLiabilityPremiums() {
        when(vehicleClient.getVehicleDetails("001004-9", "2022-1")).thenReturn(fipe("R$ 50.000,00"));

        service.calculateRisk(event("2022-1", CASCO, RCF_DM));

        assertEquals(new BigDecimal("2000.00"), publishedTotal());
    }

    @Test
    void shouldAddSurchargeForOldVehicles() {
        when(vehicleClient.getVehicleDetails("001004-9", "2015-1")).thenReturn(fipe("R$ 50.000,00"));

        service.calculateRisk(event("2015-1", CASCO, RCF_DM));

        assertEquals(new BigDecimal("2500.00"), publishedTotal());
    }

    @Test
    void shouldNeverPublishCascoWithoutFipeValue() {
        when(vehicleClient.getVehicleDetails("001004-9", "2022-1"))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null))
                .thenThrow(new RuntimeException("offline"))
                .thenReturn(null)
                .thenReturn(fipe(null))
                .thenReturn(fipe("R$ 0,00"));

        for (int i = 0; i < 5; i++) {
            assertThrows(IntegrationException.class, () -> service.calculateRisk(event("2022-1", CASCO)));
        }
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void shouldNotDependOnFipeWithoutCasco() {
        service.calculateRisk(event("2022-1", RCF_DM));

        assertEquals(new BigDecimal("500.00"), publishedTotal());
        verifyNoInteractions(vehicleClient);
    }

    private BigDecimal publishedTotal() {
        ArgumentCaptor<QuoteCalculatedEventDTO> captor = ArgumentCaptor.forClass(QuoteCalculatedEventDTO.class);
        verify(rabbitTemplate).convertAndSend(eq("fleet.quote.events"), eq("quote.calculated.key"), captor.capture());
        return captor.getValue().totalPremium();
    }

    private QuoteCreatedEventDTO event(String yearId, VehicleCoverageEventDTO... coverages) {
        return new QuoteCreatedEventDTO(1L,
                List.of(new QuoteVehicleEventDTO(1L, "001004-9", yearId, List.of(coverages))));
    }

    private VehicleFipeResponseDTO fipe(String price) {
        return new VehicleFipeResponseDTO("Uno", "Fiat", "001004-9", "2022-1", price, "Gasolina");
    }
}
