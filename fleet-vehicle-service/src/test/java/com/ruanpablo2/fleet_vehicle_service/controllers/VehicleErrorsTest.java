package com.ruanpablo2.fleet_vehicle_service.controllers;

import tools.jackson.databind.ObjectMapper;
import com.ruanpablo2.fleet_common.exceptions.GlobalExceptionHandler;
import com.ruanpablo2.fleet_vehicle_service.clients.FipeClient;
import com.ruanpablo2.fleet_vehicle_service.repositories.VehicleModelRepository;
import com.ruanpablo2.fleet_vehicle_service.services.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VehicleErrorsTest {

    private MockRestServiceServer fipe;
    private MockMvc mockMvc;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        fipe = MockRestServiceServer.bindTo(builder).build();
        RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
        when(redis.opsForValue()).thenReturn(mock(ValueOperations.class));
        VehicleService service = new VehicleService(new FipeClient(builder), redis, new ObjectMapper(),
                mock(RabbitTemplate.class), mock(VehicleModelRepository.class));
        mockMvc = MockMvcBuilders.standaloneSetup(new VehicleController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/vehicles/999999-9/years/2020-1", "/api/v1/vehicles/999999-9/years"})
    void unknownVehicle_ShouldReturn404(String url) throws Exception {
        fipe.expect(anything()).andRespond(withStatus(HttpStatus.NOT_FOUND));

        mockMvc.perform(get(url)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/vehicles/001004-9/years/2020-1", "/api/v1/vehicles/001004-9/years"})
    void fipeOffline_ShouldReturn502(String url) throws Exception {
        fipe.expect(anything()).andRespond(withException(new IOException("offline")));

        mockMvc.perform(get(url))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("FIPE_502"));
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 503})
    void fipeFailure_ShouldReturn502(int fipeStatus) throws Exception {
        fipe.expect(anything()).andRespond(withStatus(HttpStatus.valueOf(fipeStatus)));

        mockMvc.perform(get("/api/v1/vehicles/001004-9/years/2020-1")).andExpect(status().isBadGateway());
    }
}
