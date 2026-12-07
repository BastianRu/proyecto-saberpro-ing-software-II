package com.unicauca.lisw2t2g08.ui;

import java.util.Optional;

import com.unicauca.lisw2t2g08.domain.Simulacro;
import com.unicauca.lisw2t2g08.domain.SimulacroStatus;
import com.unicauca.lisw2t2g08.service.ISimulacroService;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Ventana para resolver un simulacro (HU06.2): muestra una pregunta a la vez con el tiempo que queda,
 * guarda cada respuesta apenas se marca y, al enviar o al agotarse el tiempo, muestra la calificación.
 *
 * <p>Es una vista sin reglas: que solo se usen preguntas publicadas, el tiempo máximo, que lo vencido
 * se califique solo y que un simulacro calificado no se modifique lo decide simulacro-service. Aquí el
 * reloj solo sirve para mostrar cuánto falta; cuando llega a cero se le pregunta al servicio, que es
 * quien califica. El tiempo restante se cuenta a partir de lo que informó el servicio y de un reloj
 * monotónico local, para no depender de que el reloj de este equipo coincida con el del servidor.
 */
final class SimulacroSolveView {

    private final Stage stage;
    private final ISimulacroService service;
    private final Runnable onChanged;

    private Simulacro simulacro;
    private int index;
    private long remainingAtSync;
    private long syncedAtNanos;
    private boolean rendering;
    private boolean expiring;

    private final Timeline ticker = new Timeline();
    private final Label titleLabel = new Label();
    private final Label timerLabel = new Label();
    private final Label progressLabel = new Label();
    private final Label contextLabel = new Label();
    private final Label statementLabel = new Label();
    private final Label statusLabel = new Label();
    private final VBox optionsBox = new VBox(8);
    private final ToggleGroup optionsGroup = new ToggleGroup();
    private final Button previousButton = new Button("Anterior");
    private final Button nextButton = new Button("Siguiente");
    private final Button submitButton = new Button("Enviar y calificar");
    private final BorderPane root = new BorderPane();
    private final HBox navigation = new HBox(10);

    /**
     * @param stage     ventana donde se dibuja la vista.
     * @param service   casos de uso de simulacros (simulacro-service).
     * @param simulacro simulacro a resolver, o ya calificado para ver su resultado.
     * @param onChanged se invoca cuando el simulacro cambió (respuesta, envío, calificación) para refrescar el historial.
     */
    SimulacroSolveView(Stage stage, ISimulacroService service, Simulacro simulacro, Runnable onChanged) {
        this.stage = stage;
        this.service = service;
        this.onChanged = onChanged;
        buildScene();
        apply(simulacro);
        stage.setOnHidden(e -> {
            ticker.stop();
            onChanged.run();
        });
    }

    Stage getStage() {
        return stage;
    }

    private void buildScene() {
        stage.setTitle("Simulacro");
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        timerLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        HBox info = new HBox(24, timerLabel, progressLabel);
        VBox top = new VBox(6, titleLabel, info);
        top.setPadding(new Insets(10));
        root.setTop(top);

        contextLabel.setWrapText(true);
        statementLabel.setWrapText(true);
        statementLabel.setStyle("-fx-font-weight: bold;");
        VBox question = new VBox(12, contextLabel, statementLabel, optionsBox, statusLabel);
        question.setPadding(new Insets(10));
        root.setCenter(question);

        optionsGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (!rendering && selected != null) {
                saveAnswer((Integer) selected.getUserData());
            }
        });
        previousButton.setOnAction(e -> move(-1));
        nextButton.setOnAction(e -> move(1));
        submitButton.setOnAction(e -> confirmSubmit());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        navigation.getChildren().addAll(previousButton, nextButton, spacer, submitButton);
        navigation.setPadding(new Insets(10));
        root.setBottom(navigation);

        ticker.getKeyFrames().add(new KeyFrame(Duration.seconds(1), e -> tick()));
        ticker.setCycleCount(Timeline.INDEFINITE);
        stage.setScene(new Scene(root, 720, 520));
    }

    // ---- estado que llega del servicio

    /** Toma como vigente el simulacro que entregó el servicio y vuelve a dibujar. */
    private void apply(Simulacro fresh) {
        this.simulacro = fresh;
        this.remainingAtSync = fresh.remainingSeconds();
        this.syncedAtNanos = System.nanoTime();
        this.expiring = false;
        titleLabel.setText("Simulacro " + fresh.id() + " - " + fresh.filter().describe());
        if (fresh.status() == SimulacroStatus.CALIFICADO) {
            showResults();
        } else {
            ticker.play();
            index = Math.min(index, fresh.questions().size() - 1);
            setControlsDisabled(false); // por si venía de un intento de calificar que el servicio aún no acepta
            renderQuestion();
            tick();
        }
    }

    // ---- reloj

    private long remaining() {
        return remainingAtSync - (System.nanoTime() - syncedAtNanos) / 1_000_000_000L;
    }

    private void tick() {
        long left = remaining();
        timerLabel.setText("Tiempo: " + Fx.clock(left));
        if (left <= 0 && !expiring && simulacro.status() == SimulacroStatus.EN_CURSO) {
            expire();
        }
    }

    // Se agotó el tiempo: el servicio es quien califica; aquí solo se le pregunta qué pasó
    private void expire() {
        expiring = true;
        setControlsDisabled(true);
        statusLabel.setText("Se agotó el tiempo. Calificando…");
        Async.run(() -> service.get(simulacro.id()), fresh -> {
            apply(fresh);
            onChanged.run();
        }, failure -> {
            expiring = false;
            setControlsDisabled(false);
            statusLabel.setText("No se pudo consultar el simulacro: " + Async.messageOf(failure));
        });
    }

    // ---- preguntas

    private void renderQuestion() {
        Simulacro.Question q = simulacro.questions().get(index);
        rendering = true;
        try {
            progressLabel.setText("Pregunta " + (index + 1) + " de " + simulacro.questions().size()
                    + "   |   Respondidas: " + SimulacroText.answered(simulacro));
            contextLabel.setText(q.context() == null ? "" : q.context());
            statementLabel.setText(q.statement());
            optionsBox.getChildren().clear();
            optionsGroup.getToggles().clear();
            for (int i = 0; i < q.options().size(); i++) {
                RadioButton option = new RadioButton(SimulacroText.option(i, q.options().get(i)));
                option.setWrapText(true);
                option.setUserData(i);
                option.setToggleGroup(optionsGroup);
                option.setSelected(q.selectedOption() != null && q.selectedOption() == i);
                optionsBox.getChildren().add(option);
            }
        } finally {
            rendering = false;
        }
        previousButton.setDisable(index == 0);
        nextButton.setDisable(index == simulacro.questions().size() - 1);
        statusLabel.setText("");
    }

    private void move(int delta) {
        index = Math.max(0, Math.min(simulacro.questions().size() - 1, index + delta));
        renderQuestion();
    }

    // Cada respuesta se guarda al marcarla: si se cierra la ventana o se cae la conexión, no se pierde lo contestado
    private void saveAnswer(int optionIndex) {
        String simulacroId = simulacro.id();
        String questionId = simulacro.questions().get(index).id();
        statusLabel.setText("Guardando…");
        Async.run(() -> service.answer(simulacroId, questionId, optionIndex), fresh -> {
            Simulacro current = simulacro;
            simulacro = fresh;
            progressLabel.setText("Pregunta " + (index + 1) + " de " + fresh.questions().size()
                    + "   |   Respondidas: " + SimulacroText.answered(fresh));
            statusLabel.setText("Respuesta guardada.");
            if (fresh.status() == SimulacroStatus.CALIFICADO && current.status() != SimulacroStatus.CALIFICADO) {
                apply(fresh);
            }
            onChanged.run();
        }, failure -> {
            statusLabel.setText("No se guardó la respuesta: " + Async.messageOf(failure));
            reloadFromService(); // el servicio puede haber cerrado el simulacro: se vuelve a su estado real
        });
    }

    // ---- envío

    private void confirmSubmit() {
        long answered = SimulacroText.answered(simulacro);
        int total = simulacro.questions().size();
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Respondió " + answered + " de " + total + " preguntas. Las preguntas sin responder cuentan como incorrectas "
                        + "y no podrá modificar el simulacro después. ¿Enviar y calificar?", ButtonType.OK, ButtonType.CANCEL);
        confirm.initOwner(stage);
        confirm.setHeaderText(null);
        Optional<ButtonType> answer = confirm.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }
        setControlsDisabled(true);
        statusLabel.setText("Enviando…");
        Async.run(() -> service.submit(simulacro.id()), fresh -> {
            apply(fresh);
            onChanged.run();
        }, failure -> {
            setControlsDisabled(false);
            statusLabel.setText("");
            Fx.message(stage, Alert.AlertType.ERROR, Async.messageOf(failure));
            reloadFromService();
        });
    }

    private void reloadFromService() {
        Async.run(() -> service.get(simulacro.id()), this::apply, failure -> { });
    }

    private void setControlsDisabled(boolean disabled) {
        optionsBox.setDisable(disabled);
        previousButton.setDisable(disabled || index == 0);
        nextButton.setDisable(disabled || index == simulacro.questions().size() - 1);
        submitButton.setDisable(disabled);
    }

    // ---- resultado

    private void showResults() {
        ticker.stop();
        timerLabel.setText("Calificado");
        progressLabel.setText("Puntaje: " + SimulacroText.score(simulacro.score()));
        TextArea details = new TextArea(SimulacroText.results(simulacro));
        details.setEditable(false);
        details.setWrapText(true);
        root.setCenter(details);
        Button close = new Button("Cerrar");
        close.setOnAction(e -> stage.close());
        navigation.getChildren().setAll(close);
        statusLabel.setText("");
    }
}
