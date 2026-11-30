package com.event_pass.ordenes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.event_pass.ordenes.repository.OrdenPendienteEventoRepository;
import com.event_pass.ordenes.repository.OrdenRepository;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class OrdenAsincronaTests {

    private static final String KEY = "eventpass-service-test-key-32-chars";

    @Autowired private MockMvc mvc;
    @Autowired private OrdenRepository ordenRepository;
    @Autowired private OrdenPendienteEventoRepository pendienteRepository;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void compraPendienteYActualizacionIdempotente() throws Exception {
        String created = mvc.perform(post("/api/v1/ordenes")
                .header("Authorization", "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuarioId\":12,\"eventoId\":45,\"cantidad\":2}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.estado").value("PENDIENTE"))
            .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).get("ordenId").asLong();
        assertTrue(ordenRepository.findById(id).isPresent());
        assertTrue(pendienteRepository.findById(id).isPresent());

        mvc.perform(get("/api/v1/ordenes/{id}", id))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/ordenes/{id}", id)
                .header("Authorization", "Bearer " + token()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("PENDIENTE"));

        mvc.perform(get("/api/v1/interno/ordenes/{id}", id))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/interno/ordenes/{id}", id)
                .header("X-EventPass-Service-Key", KEY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cantidad").value(2));

        String body = "{\"estado\":\"EMITIDA\"}";
        mvc.perform(patch("/api/v1/interno/ordenes/{id}/estado", id)
                .header("X-EventPass-Service-Key", KEY)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("EMITIDA"));
        mvc.perform(patch("/api/v1/interno/ordenes/{id}/estado", id)
                .header("X-EventPass-Service-Key", KEY)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/interno/ordenes/{id}/estado", id)
                .header("X-EventPass-Service-Key", KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"RECHAZADA\",\"motivo\":\"AFORO_INSUFICIENTE\"}"))
            .andExpect(status().isConflict());
        assertEquals("EMITIDA", ordenRepository.findById(id).orElseThrow().getEstado().name());
    }

    private String token() {
        byte[] secret = Base64.getDecoder().decode(
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        SecretKey key = Keys.hmacShaKeyFor(secret);
        return Jwts.builder().subject("12").issuer("eventpass-users")
            .claim("rol", "COMPRADOR")
            .issuedAt(java.util.Date.from(Instant.now()))
            .expiration(java.util.Date.from(Instant.now().plusSeconds(600)))
            .signWith(key).compact();
    }
}
