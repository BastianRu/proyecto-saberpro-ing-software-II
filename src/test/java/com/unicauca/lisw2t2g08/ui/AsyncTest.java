package com.unicauca.lisw2t2g08.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.service.ValidationException;

/** Async sin el toolkit grafico: el «hilo de la interfaz» se sustituye por una cola que la prueba vacia a mano. */
class AsyncTest {

    private final List<Runnable> interfaceQueue = new ArrayList<>();

    @AfterEach
    void restore() {
        Async.useDefaultExecutors();
    }

    private void drain() {
        List<Runnable> pending = new ArrayList<>(interfaceQueue);
        interfaceQueue.clear();
        pending.forEach(Runnable::run);
    }

    @Test
    void elResultadoSeEntregaPorElHiloDeLaInterfazNoPorElDeTrabajo() {
        Async.useExecutors(Runnable::run, interfaceQueue::add);
        List<String> delivered = new ArrayList<>();

        Async.run(() -> "listo", delivered::add, f -> delivered.add("fallo"));

        assertTrue(delivered.isEmpty(), "hasta que el hilo de la interfaz lo ejecute no debe haberse entregado nada");
        drain();
        assertEquals(List.of("listo"), delivered);
    }

    @Test
    void unaExcepcionDelTrabajoLlegaALaFuncionDeError() {
        Async.useExecutors(Runnable::run, interfaceQueue::add);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<String> successes = new ArrayList<>();

        Async.<String>run(() -> { throw new IllegalStateException("servicio caido"); }, successes::add, failure::set);
        drain();

        assertEquals("servicio caido", failure.get().getMessage());
        assertTrue(successes.isEmpty());
    }

    @Test
    void elTrabajoCorreEnUnHiloDistintoDelQueLoPide() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> workerThread = new AtomicReference<>();
        Async.useExecutors(task -> {
            Thread thread = new Thread(task, "trabajo-de-prueba");
            thread.start();
        }, Runnable::run);

        Async.run(() -> Thread.currentThread().getName(), name -> {
            workerThread.set(name);
            done.countDown();
        }, f -> done.countDown());

        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals("trabajo-de-prueba", workerThread.get());
        assertNotEquals(Thread.currentThread().getName(), workerThread.get());
    }

    @Test
    void elMensajeDeUnaValidacionListaCadaErrorEnSuPropiaLinea() {
        String message = Async.messageOf(new ValidationException(List.of("RF-08: falta contexto", "RF-09: sin pregunta")));

        assertEquals("RF-08: falta contexto" + System.lineSeparator() + "RF-09: sin pregunta", message);
    }

    @Test
    void sinMensajeSeUsaElNombreDeLaExcepcion() {
        assertEquals("IllegalStateException", Async.messageOf(new IllegalStateException()));
        assertEquals("explotó", Async.messageOf(new RuntimeException("explotó")));
    }
}
