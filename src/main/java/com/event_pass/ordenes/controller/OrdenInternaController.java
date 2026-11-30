package com.event_pass.ordenes.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.event_pass.ordenes.dto.ActualizarEstadoRequestDTO;
import com.event_pass.ordenes.dto.OrdenResponseDTO;
import com.event_pass.ordenes.security.ServicioInternoAuth;
import com.event_pass.ordenes.service.OrdenService;

@RestController
@RequestMapping("/api/v1/interno/ordenes")
public class OrdenInternaController {

    private final OrdenService ordenService;
    private final ServicioInternoAuth auth;

    @Autowired
    public OrdenInternaController(OrdenService ordenService, ServicioInternoAuth auth) {
        this.ordenService = ordenService;
        this.auth = auth;
    }

    @GetMapping("/{ordenId}")
    public ResponseEntity<OrdenResponseDTO> obtener(@PathVariable Long ordenId,
            @RequestHeader(value = "X-EventPass-Service-Key", required = false) String key) {
        auth.requireKey(key);
        return ResponseEntity.ok(ordenService.obtenerOrden(ordenId));
    }

    @PatchMapping("/{ordenId}/estado")
    public ResponseEntity<OrdenResponseDTO> actualizar(@PathVariable Long ordenId,
            @RequestHeader(value = "X-EventPass-Service-Key", required = false) String key,
            @RequestBody ActualizarEstadoRequestDTO request) {
        auth.requireKey(key);
        return ResponseEntity.ok(ordenService.actualizarEstado(ordenId, request));
    }
}
