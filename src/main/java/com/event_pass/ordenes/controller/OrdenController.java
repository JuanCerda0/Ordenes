package com.event_pass.ordenes.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.event_pass.ordenes.dto.CrearOrdenRequestDTO;
import com.event_pass.ordenes.dto.OrdenResponseDTO;
import com.event_pass.ordenes.service.OrdenService;
import org.springframework.beans.factory.annotation.Autowired;

@RestController
@RequestMapping({"/api/v1/ordenes", "/ordenes"})
public class OrdenController {

    private final OrdenService ordenService;

    @Autowired
    public OrdenController(OrdenService ordenService) {
        this.ordenService = ordenService;
    }

    @PostMapping
    public ResponseEntity<OrdenResponseDTO> crearOrden(
        @RequestBody CrearOrdenRequestDTO request,
        @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        OrdenResponseDTO response = ordenService.crearOrden(request, authorization);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/{ordenId}")
    public ResponseEntity<OrdenResponseDTO> obtenerOrden(@PathVariable Long ordenId) {
        return ResponseEntity.ok(ordenService.obtenerOrden(ordenId));
    }
}
