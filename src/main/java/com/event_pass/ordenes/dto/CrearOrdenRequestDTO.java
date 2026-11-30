package com.event_pass.ordenes.dto;

import lombok.Data;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Data 
public class CrearOrdenRequestDTO {
    @NotNull @Positive
    private Long usuarioId;
    @NotNull @Positive
    private Long eventoId;
    @NotNull @Positive
    private Integer cantidad;
    
}
