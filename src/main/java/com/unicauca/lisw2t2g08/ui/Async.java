package com.unicauca.lisw2t2g08.ui;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import com.unicauca.lisw2t2g08.service.ValidationException;

import javafx.application.Platform;

/**
 * Ejecuta el trabajo lento de una ventana (una llamada HTTP) fuera del hilo de JavaFX y entrega el
 * resultado de vuelta en ese hilo.
 *
 * <p>Por qué: JavaFX dibuja y atiende los eventos en un solo hilo (JavaFX Application Thread). Una
 * llamada HTTP bloqueante hecha ahí congela la ventana hasta que responde o vence el tiempo máximo
 * (5 s por petición); con el servicio caído, la ventana quedaba sin responder ese tiempo. Aquí el
 * trabajo corre en un hilo del pool y solo la actualización de los controles vuelve al hilo de JavaFX,
 * que es el único autorizado para tocarlos.
 *
 * <p>Los dos {@link Executor} son sustituibles para que las pruebas no necesiten el toolkit gráfico.
 */
final class Async {

    private static final ExecutorService WORKERS = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "cliente-http");
        thread.setDaemon(true); // no impide que la aplicación termine al cerrar la ventana principal
        return thread;
    });

    private static volatile Executor background = WORKERS;
    private static volatile Executor interfaceThread = Platform::runLater;

    private Async() {
    }

    /**
     * Ejecuta {@code work} en segundo plano.
     *
     * @param work      trabajo lento; puede lanzar cualquier excepción.
     * @param onSuccess recibe el resultado en el hilo de JavaFX.
     * @param onFailure recibe la excepción en el hilo de JavaFX.
     * @param <T>       tipo del resultado.
     */
    static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        background.execute(() -> {
            T result;
            try {
                result = work.call();
            } catch (Throwable failure) {
                interfaceThread.execute(() -> onFailure.accept(failure));
                return;
            }
            interfaceThread.execute(() -> onSuccess.accept(result));
        });
    }

    /**
     * @param failure excepción de una llamada a un servicio.
     * @return el texto que se le muestra a la persona: los errores de validación del servidor, uno por
     *         línea, o el mensaje de la excepción.
     */
    static String messageOf(Throwable failure) {
        if (failure instanceof ValidationException validation) {
            return String.join(System.lineSeparator(), validation.getErrors());
        }
        String message = failure.getMessage();
        return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
    }

    /** Solo para pruebas: reemplaza dónde corre el trabajo y dónde se entrega el resultado. */
    static void useExecutors(Executor backgroundExecutor, Executor interfaceExecutor) {
        background = backgroundExecutor;
        interfaceThread = interfaceExecutor;
    }

    /** Solo para pruebas: vuelve al pool real y al hilo de JavaFX. */
    static void useDefaultExecutors() {
        background = WORKERS;
        interfaceThread = Platform::runLater;
    }
}
