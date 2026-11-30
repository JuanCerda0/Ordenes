package com.event_pass.ordenes.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.event_pass.ordenes.dto.ActualizarEstadoRequestDTO;
import com.event_pass.ordenes.dto.CrearOrdenRequestDTO;
import com.event_pass.ordenes.dto.OrdenResponseDTO;
import com.event_pass.ordenes.model.EstadoOrden;
import com.event_pass.ordenes.model.Orden;
import com.event_pass.ordenes.model.OrdenPendienteEvento;
import com.event_pass.ordenes.repository.OrdenPendienteEventoRepository;
import com.event_pass.ordenes.repository.OrdenRepository;
import com.event_pass.ordenes.security.JwtTokenService;

@Service
public class OrdenService {

    private final OrdenRepository ordenRepository;
    private final OrdenPendienteEventoRepository pendienteRepository;
    private final JwtTokenService jwtTokenService;

    @Autowired
    public OrdenService(OrdenRepository ordenRepository,
                        OrdenPendienteEventoRepository pendienteRepository,
                        JwtTokenService jwtTokenService) {
        this.ordenRepository = ordenRepository;
        this.pendienteRepository = pendienteRepository;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public OrdenResponseDTO crearOrden(CrearOrdenRequestDTO request, String authorization) {
        validarSolicitud(request);
        jwtTokenService.validarComprador(authorization, request.getUsuarioId());

        Orden orden = new Orden();
        orden.setUsuarioId(request.getUsuarioId());
        orden.setEventoId(request.getEventoId());
        orden.setCantidad(request.getCantidad());
        orden.setEstado(EstadoOrden.PENDIENTE);
        orden = ordenRepository.save(orden);
        pendienteRepository.save(new OrdenPendienteEvento(orden));
        return respuesta(orden, null);
    }

    private void validarSolicitud(CrearOrdenRequestDTO request) {
        if (request == null || request.getUsuarioId() == null || request.getUsuarioId() <= 0
            || request.getEventoId() == null || request.getEventoId() <= 0
            || request.getCantidad() == null || request.getCantidad() <= 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "usuarioId, eventoId y cantidad deben ser valores positivos"
            );
        }
    }

    private OrdenResponseDTO respuesta(Orden orden, String motivo) {
        return OrdenResponseDTO.builder()
            .ordenId(orden.getId())
            .usuarioId(orden.getUsuarioId())
            .eventoId(orden.getEventoId())
            .cantidad(orden.getCantidad())
            .estado(orden.getEstado())
            .fecha(orden.getFecha())
            .motivo(motivo)
            .tickets(null)
            .build();
    }

    @Transactional
    public OrdenResponseDTO actualizarEstado(Long ordenId, ActualizarEstadoRequestDTO request) {
        if (request == null || (request.estado() != EstadoOrden.EMITIDA
                && request.estado() != EstadoOrden.RECHAZADA)
                || (request.estado() == EstadoOrden.RECHAZADA
                    && !"AFORO_INSUFICIENTE".equals(request.motivo()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Estado o motivo no permitido");
        }
        Orden orden = ordenRepository.buscarParaActualizar(ordenId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Orden no encontrada"));
        if (orden.getEstado() == request.estado()) {
            return respuesta(orden, orden.getEstado() == EstadoOrden.RECHAZADA ? "AFORO_INSUFICIENTE" : null);
        }
        if (orden.getEstado() != EstadoOrden.PENDIENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La orden ya está finalizada");
        }
        orden.setEstado(request.estado());
        ordenRepository.save(orden);
        return respuesta(orden, request.motivo());
    }

    public OrdenResponseDTO obtenerOrden(Long ordenId) {
        Orden orden = ordenRepository.findById(ordenId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Orden no encontrada"));
        return respuesta(orden, orden.getEstado() == EstadoOrden.RECHAZADA ? "AFORO_INSUFICIENTE" : null);
    }
}
