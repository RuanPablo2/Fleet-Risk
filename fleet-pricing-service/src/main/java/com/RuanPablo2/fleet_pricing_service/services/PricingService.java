package com.RuanPablo2.fleet_pricing_service.services;

import com.RuanPablo2.fleet_pricing_service.clients.VehicleClient;
import com.ruanpablo2.fleet_common.dtos.QuoteCalculatedEventDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteCreatedEventDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteVehicleCalculatedEventDTO;
import com.ruanpablo2.fleet_common.dtos.QuoteVehicleEventDTO;
import com.ruanpablo2.fleet_common.dtos.VehicleCoverageCalculatedEventDTO;
import com.ruanpablo2.fleet_common.dtos.VehicleCoverageEventDTO;
import com.ruanpablo2.fleet_common.enums.CoverageType;
import com.ruanpablo2.fleet_common.exceptions.BusinessRuleException;
import com.ruanpablo2.fleet_common.exceptions.IntegrationException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class PricingService {

    private static final BigDecimal CASCO_BASE_RATE = new BigDecimal("0.03"); // 3% sobre o valor ajustado da FIPE
    private static final BigDecimal RCF_BASE_RATE = new BigDecimal("0.005");  // 0.5% sobre o LMI (Danos Materiais/Corporais/Morais)
    private static final BigDecimal APP_BASE_RATE = new BigDecimal("0.002");  // 0.2% sobre o LMI (Acidentes Pessoais)

    private static final BigDecimal AGE_SURCHARGE = new BigDecimal("500.00"); // Agravo para carros antigos
    private static final int AGE_THRESHOLD = 2020;

    private final RabbitTemplate rabbitTemplate;
    private final VehicleClient vehicleClient;

    public PricingService(RabbitTemplate rabbitTemplate, VehicleClient vehicleClient) {
        this.rabbitTemplate = rabbitTemplate;
        this.vehicleClient = vehicleClient;
    }

    public void calculateRisk(QuoteCreatedEventDTO event) {
        System.out.println("🧮 [PRICING] Starting calculation for Quote ID: " + event.quoteId());

        BigDecimal totalFleetPremium = BigDecimal.ZERO;
        List<QuoteVehicleCalculatedEventDTO> calculatedVehicles = new ArrayList<>();

        for (QuoteVehicleEventDTO vehicle : event.vehicles()) {

            boolean hasCasco = vehicle.coverages().stream().anyMatch(c -> c.type() == CoverageType.CASCO);
            BigDecimal realFipeValue = hasCasco ? fetchFipeValue(vehicle) : BigDecimal.ZERO;

            BigDecimal vehicleTotalPremium = BigDecimal.ZERO;
            List<VehicleCoverageCalculatedEventDTO> calculatedCoverages = new ArrayList<>();

            for (VehicleCoverageEventDTO coverage : vehicle.coverages()) {
                BigDecimal coveragePremium = BigDecimal.ZERO;

                switch (coverage.type()) {
                    case CASCO:
                        BigDecimal percentualFator = coverage.fipePercentage().divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
                        BigDecimal adjustedFipe = realFipeValue.multiply(percentualFator);
                        coveragePremium = adjustedFipe.multiply(CASCO_BASE_RATE);
                        break;

                    case RCF_DM:
                    case RCF_DC:
                    case RCF_DMO:
                        coveragePremium = coverage.limitAmount().multiply(RCF_BASE_RATE);
                        break;

                    case APP_MORTE:
                    case APP_INVALIDEZ:
                        coveragePremium = coverage.limitAmount().multiply(APP_BASE_RATE);
                        break;
                }

                calculatedCoverages.add(new VehicleCoverageCalculatedEventDTO(
                        coverage.type(),
                        coveragePremium.setScale(2, RoundingMode.HALF_UP)
                ));

                vehicleTotalPremium = vehicleTotalPremium.add(coveragePremium);
            }

            if (extractYear(vehicle.yearId()) < AGE_THRESHOLD) {
                vehicleTotalPremium = vehicleTotalPremium.add(AGE_SURCHARGE);
            }

            BigDecimal finalVehiclePremium = vehicleTotalPremium.setScale(2, RoundingMode.HALF_UP);

            calculatedVehicles.add(new QuoteVehicleCalculatedEventDTO(
                    vehicle.id(),
                    finalVehiclePremium,
                    calculatedCoverages
            ));

            totalFleetPremium = totalFleetPremium.add(finalVehiclePremium);
        }

        System.out.println("💰 Total Fleet Premium for Quote " + event.quoteId() + ": R$ " + totalFleetPremium);

        QuoteCalculatedEventDTO responseEvent = new QuoteCalculatedEventDTO(
                event.quoteId(),
                totalFleetPremium,
                calculatedVehicles
        );

        rabbitTemplate.convertAndSend(
                "fleet.quote.events",
                "quote.calculated.key",
                responseEvent
        );
        System.out.println("📤 Published calculated prices back to RabbitMQ.");
    }

    private BigDecimal fetchFipeValue(QuoteVehicleEventDTO vehicle) {
        BigDecimal fipeValue;
        try {
            System.out.println("☁️ [REST-CLIENT] Fetching real price for FIPE: " + vehicle.fipeCode());
            String cleanPrice = vehicleClient.getVehicleDetails(vehicle.fipeCode(), vehicle.yearId()).price()
                    .replace("R$", "")
                    .replace(".", "")
                    .replace(",", ".")
                    .trim();
            fipeValue = new BigDecimal(cleanPrice);
        } catch (Exception e) {
            System.err.println("🚨 [CRITICAL] Could not get the FIPE value from Vehicle Service: " + e.getMessage());
            throw new IntegrationException("FIPE value unavailable for vehicle " + vehicle.fipeCode(), "PRICING_502");
        }

        if (fipeValue.signum() <= 0) {
            throw new IntegrationException("FIPE value unavailable for vehicle " + vehicle.fipeCode(), "PRICING_502");
        }
        return fipeValue;
    }

    private int extractYear(String yearId) {
        try {
            String[] parts = yearId.split("-");
            return Integer.parseInt(parts[0]);
        } catch (Exception e) {
            throw new BusinessRuleException("Invalid year format received: " + yearId, "PRICING_422");
        }
    }
}