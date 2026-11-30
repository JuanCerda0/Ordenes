package com.event_pass.ordenes.dto;

import com.event_pass.ordenes.model.EstadoOrden;

public record ActualizarEstadoRequestDTO(EstadoOrden estado, String motivo) {
}
