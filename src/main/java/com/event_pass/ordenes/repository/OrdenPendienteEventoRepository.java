package com.event_pass.ordenes.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.event_pass.ordenes.model.OrdenPendienteEvento;

import jakarta.persistence.LockModeType;

public interface OrdenPendienteEventoRepository extends JpaRepository<OrdenPendienteEvento, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OrdenPendienteEvento> findFirstByPublicadoEnIsNullOrderByOrdenIdAsc();
}
