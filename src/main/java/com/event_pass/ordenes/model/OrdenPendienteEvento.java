package com.event_pass.ordenes.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ordenes_sqs_pendientes")
public class OrdenPendienteEvento {

    @Id
    private Long ordenId;

    @Column(nullable = false)
    private Long usuarioId;

    @Column(nullable = false)
    private Long eventoId;

    @Column(nullable = false)
    private Integer cantidad;

    private LocalDateTime publicadoEn;

    protected OrdenPendienteEvento() {
    }

    public OrdenPendienteEvento(Orden orden) {
        this.ordenId = orden.getId();
        this.usuarioId = orden.getUsuarioId();
        this.eventoId = orden.getEventoId();
        this.cantidad = orden.getCantidad();
    }

    public Long getOrdenId() { return ordenId; }
    public Long getUsuarioId() { return usuarioId; }
    public Long getEventoId() { return eventoId; }
    public Integer getCantidad() { return cantidad; }
    public LocalDateTime getPublicadoEn() { return publicadoEn; }

    public void marcarPublicado() {
        this.publicadoEn = LocalDateTime.now();
    }
}
