package com.event_pass.ordenes.service;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.event_pass.ordenes.model.OrdenPendienteEvento;
import com.event_pass.ordenes.repository.OrdenPendienteEventoRepository;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@Component
@ConditionalOnProperty(name = "app.sqs.enabled", havingValue = "true")
public class OrdenPendientePublisher {

    private static final Logger LOG = LoggerFactory.getLogger(OrdenPendientePublisher.class);
    private final OrdenPendienteEventoRepository repository;
    private final SqsClient sqsClient;
    private final String queueUrl;

    @Autowired
    public OrdenPendientePublisher(OrdenPendienteEventoRepository repository, SqsClient sqsClient,
                                   @Value("${app.sqs.queue-url:}") String queueUrl) {
        if (queueUrl.isBlank()) {
            throw new IllegalArgumentException("SQS_QUEUE_URL es obligatorio cuando SQS_ENABLED=true");
        }
        this.repository = repository;
        this.sqsClient = sqsClient;
        this.queueUrl = queueUrl;
    }

    @Scheduled(fixedDelayString = "${app.sqs.publish-delay-ms:5000}")
    @Transactional
    public void publicarSiguiente() {
        repository.findFirstByPublicadoEnIsNullOrderByOrdenIdAsc().ifPresent(evento -> {
            try {
                sqsClient.sendMessage(SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(mensaje(evento))
                    .build());
                evento.marcarPublicado();
                repository.save(evento);
                LOG.info("Orden {} publicada en SQS", evento.getOrdenId());
            } catch (RuntimeException exception) {
                LOG.warn("SQS no recibió la orden {}; se reintentará", evento.getOrdenId(), exception);
            }
        });
    }

    private String mensaje(OrdenPendienteEvento evento) {
        return String.format(Locale.ROOT,
            "{\"version\":1,\"tipo\":\"ORDEN_PENDIENTE\",\"ordenId\":%d,\"usuarioId\":%d,\"eventoId\":%d,\"cantidad\":%d}",
            evento.getOrdenId(), evento.getUsuarioId(), evento.getEventoId(), evento.getCantidad());
    }
}
