package com.unicauca.lisw2t2g08.banco.adapter.in.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import com.unicauca.lisw2t2g08.banco.application.ReliableEventPublisher;
import com.unicauca.lisw2t2g08.banco.application.port.out.IEventOutbox;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionCreatedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionEvent;

/**
 * SCRUM-70 de punta a punta dentro de Spring, con el adaptador RabbitMQ real y solo el
 * {@code RabbitTemplate} sustituido: con el broker caído el evento se guarda y, cuando el broker
 * vuelve, el scheduler lo entrega solo, sin que nadie llame al reenvío.
 */
@SpringBootTest(properties = {
        "banco.db.url=jdbc:sqlite::memory:",
        "auth.token.secret=secreto-de-prueba-0123456789",
        "banco.outbox.retry-interval-ms=50"})
@Import(OutboxRelaySchedulerTest.FlakyBrokerConfig.class)
class OutboxRelaySchedulerTest {

    /** «Broker» de prueba: rechaza como una conexión caída o acepta y anota ruta y evento. */
    static class FlakyRabbitTemplate extends RabbitTemplate {
        volatile boolean down = true;
        final List<String> delivered = new CopyOnWriteArrayList<>();

        FlakyRabbitTemplate() {
            // Requerido por RabbitTemplate; nunca se abre una conexión porque el envío está sobrescrito
            super(new CachingConnectionFactory("localhost"));
        }

        @Override
        public void convertAndSend(String exchange, String routingKey, Object message) throws AmqpException {
            if (down) {
                throw new AmqpConnectException(new java.net.ConnectException("Connection refused"));
            }
            delivered.add(exchange + "/" + routingKey + "/" + ((QuestionEvent) message).eventId());
        }
    }

    @TestConfiguration
    static class FlakyBrokerConfig {
        @Bean
        @Primary
        FlakyRabbitTemplate rabbitTemplate() {
            return new FlakyRabbitTemplate();
        }
    }

    @Autowired
    private ReliableEventPublisher publisher;
    @Autowired
    private IEventOutbox outbox;
    @Autowired
    private FlakyRabbitTemplate broker;

    @Test
    void elSchedulerEntregaSoloElEventoPendienteCuandoElBrokerSeRecupera() throws Exception {
        publisher.publish(new QuestionCreatedEvent("sched-1", "P-900", "ana", Instant.parse("2026-12-06T10:00:00Z")));
        assertTrue(outbox.hasPending(), "con el broker caído el evento debe quedar guardado");
        Thread.sleep(300); // varias pasadas del scheduler con el broker todavía caído
        assertTrue(outbox.hasPending(), "mientras siga caído no se pierde");
        assertTrue(broker.delivered.isEmpty());

        broker.down = false; // el broker se recupera

        long deadline = System.currentTimeMillis() + 5_000;
        while (outbox.hasPending() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25);
        }
        assertEquals(List.of("saberpro.events/question.created/sched-1"), broker.delivered);
        assertFalse(outbox.hasPending());
    }
}
