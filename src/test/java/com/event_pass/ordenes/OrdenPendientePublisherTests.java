package com.event_pass.ordenes;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.event_pass.ordenes.model.Orden;
import com.event_pass.ordenes.model.OrdenPendienteEvento;
import com.event_pass.ordenes.repository.OrdenPendienteEventoRepository;
import com.event_pass.ordenes.service.OrdenPendientePublisher;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import software.amazon.awssdk.services.sqs.model.SqsException;

class OrdenPendientePublisherTests {

    @Test
    void publicaContratoYMarcaEventoDespuesDeAceptarSqs() {
        OrdenPendienteEventoRepository repository = mock(OrdenPendienteEventoRepository.class);
        SqsClient sqs = mock(SqsClient.class);
        OrdenPendienteEvento evento = evento();
        when(repository.findFirstByPublicadoEnIsNullOrderByOrdenIdAsc()).thenReturn(Optional.of(evento));
        when(sqs.sendMessage(any(SendMessageRequest.class)))
                .thenReturn(SendMessageResponse.builder().messageId("abc").build());

        new OrdenPendientePublisher(repository, sqs, "https://sqs.example/pendientes")
                .publicarSiguiente();

        ArgumentCaptor<SendMessageRequest> captor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqs).sendMessage(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(
                "{\"version\":1,\"tipo\":\"ORDEN_PENDIENTE\",\"ordenId\":901,\"usuarioId\":12,\"eventoId\":45,\"cantidad\":2}",
                captor.getValue().messageBody());
        assertNotNull(evento.getPublicadoEn());
        verify(repository).save(evento);
    }

    @Test
    void fallaSqsYConservaEventoParaReintento() {
        OrdenPendienteEventoRepository repository = mock(OrdenPendienteEventoRepository.class);
        SqsClient sqs = mock(SqsClient.class);
        OrdenPendienteEvento evento = evento();
        when(repository.findFirstByPublicadoEnIsNullOrderByOrdenIdAsc()).thenReturn(Optional.of(evento));
        when(sqs.sendMessage(any(SendMessageRequest.class)))
                .thenThrow(SqsException.builder().message("SQS no disponible").build());

        new OrdenPendientePublisher(repository, sqs, "https://sqs.example/pendientes")
                .publicarSiguiente();

        assertNull(evento.getPublicadoEn());
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).save(evento);
    }

    private OrdenPendienteEvento evento() {
        Orden orden = new Orden();
        orden.setId(901L);
        orden.setUsuarioId(12L);
        orden.setEventoId(45L);
        orden.setCantidad(2);
        return new OrdenPendienteEvento(orden);
    }
}
