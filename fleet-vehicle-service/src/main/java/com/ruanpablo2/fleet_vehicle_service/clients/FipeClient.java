package com.ruanpablo2.fleet_vehicle_service.clients;

import com.ruanpablo2.fleet_vehicle_service.dtos.BrandDTO;
import com.ruanpablo2.fleet_vehicle_service.dtos.ModelDTO;
import com.ruanpablo2.fleet_vehicle_service.dtos.VehicleFipeResponse;
import com.ruanpablo2.fleet_vehicle_service.dtos.VehicleYearDTO;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class FipeClient {

    private final RestClient restClient;

    public FipeClient(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://parallelum.com.br/fipe/api/v2")
                .defaultHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .build();
    }

    public VehicleFipeResponse fetchVehicleData(String fipeCode, String yearId) {
        try {
            return restClient.get()
                    .uri("/cars/{fipeCode}/years/{yearId}", fipeCode, yearId)
                    .retrieve()
                    .body(VehicleFipeResponse.class);
        } catch (HttpClientErrorException.NotFound e) {
            System.err.println("Vehicle not found in FIPE: " + fipeCode);
            return null;
        }
    }

    public List<BrandDTO> getAllBrands() {
        return restClient.get()
                .uri("/cars/brands")
                .retrieve()
                .body(new ParameterizedTypeReference<List<BrandDTO>>() {});
    }

    public List<ModelDTO> getModelsByBrand(String brandCode) {
        return restClient.get()
                .uri("/cars/brands/{brandCode}/models", brandCode)
                .retrieve()
                .body(new ParameterizedTypeReference<List<ModelDTO>>() {});
    }

    public List<VehicleYearDTO> getYearsByFipeCode(String fipeCode) {
        try {
            return restClient.get()
                    .uri("/cars/{fipeCode}/years", fipeCode)
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<VehicleYearDTO>>() {});
        } catch (HttpClientErrorException.NotFound e) {
            System.err.println("Years not found in FIPE: " + fipeCode);
            return null;
        }
    }
}