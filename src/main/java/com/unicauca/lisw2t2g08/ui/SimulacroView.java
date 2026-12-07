package com.unicauca.lisw2t2g08.ui;

import java.util.ArrayList;
import java.util.List;

import com.unicauca.lisw2t2g08.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.domain.Simulacro;
import com.unicauca.lisw2t2g08.domain.SimulacroSummary;
import com.unicauca.lisw2t2g08.service.ISimulacroService;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Ventana de simulacros del estudiante (HU06): genera un simulacro con filtros, muestra el historial
 * de los que ha hecho y abre uno para resolverlo o ver su resultado.
 *
 * <p>Es una vista sin reglas: cuántas preguntas publicadas hay, el tiempo máximo y que cada estudiante
 * vea solo los suyos lo decide simulacro-service; si rechaza algo, aquí se muestra su mensaje. Todas las
 * llamadas corren en segundo plano ({@link Async}) para que la ventana no se congele.
 */
public class SimulacroView {

    private static final String ANY = "Cualquiera";

    private final Stage stage;
    private final ISimulacroService simulacros;

    private final TextField competenceField = new TextField();
    private final TextField topicField = new TextField();
    private final ComboBox<String> difficultyBox = new ComboBox<>();
    private final Spinner<Integer> quantitySpinner = new Spinner<>(1, 100, 5);
    private final Button generateButton = new Button("Generar simulacro");
    private final Button openButton = new Button("Abrir");
    private final Button refreshButton = new Button("Actualizar");
    private final TableView<SimulacroSummary> table = new TableView<>();
    private final Label statusLabel = new Label();
    private int pendingCalls;

    /**
     * @param stage      ventana donde se dibuja la vista.
     * @param simulacros casos de uso de simulacros (simulacro-service).
     */
    public SimulacroView(Stage stage, ISimulacroService simulacros) {
        this.stage = stage;
        this.simulacros = simulacros;
        buildScene();
    }

    public Stage getStage() {
        return stage;
    }

    /** Vuelve a consultar el historial, sin bloquear la ventana. */
    public void reload() {
        call(simulacros::history, history -> {
            table.getItems().setAll(history);
            openButton.setDisable(table.getSelectionModel().isEmpty());
        });
    }

    private void buildScene() {
        stage.setTitle("Simulacros");

        competenceField.setPromptText("Todas");
        topicField.setPromptText("Todos");
        difficultyBox.getItems().add(ANY);
        for (DifficultyLevel level : DifficultyLevel.values()) {
            difficultyBox.getItems().add(level.getLabel());
        }
        difficultyBox.setValue(ANY);
        quantitySpinner.setEditable(true);
        quantitySpinner.setPrefWidth(90);

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(8);
        form.add(new Label("Competencia"), 0, 0);
        form.add(competenceField, 1, 0);
        form.add(new Label("Tema"), 2, 0);
        form.add(topicField, 3, 0);
        form.add(new Label("Dificultad"), 0, 1);
        form.add(difficultyBox, 1, 1);
        form.add(new Label("Preguntas"), 2, 1);
        form.add(quantitySpinner, 3, 1);
        form.add(generateButton, 4, 1);
        generateButton.setOnAction(e -> generate());
        VBox top = new VBox(6, new Label("Nuevo simulacro (solo con preguntas publicadas, elegidas al azar)"), form);
        top.setPadding(new Insets(10));

        table.getColumns().add(Fx.<SimulacroSummary>column("Fecha", 120, s -> Fx.when(s.createdAt())));
        table.getColumns().add(Fx.<SimulacroSummary>column("Estado", 90, s -> s.status().getLabel()));
        table.getColumns().add(Fx.<SimulacroSummary>column("Filtros", 240, s -> s.filter().describe()));
        table.getColumns().add(Fx.<SimulacroSummary>column("Preguntas", 80, s -> String.valueOf(s.quantity())));
        table.getColumns().add(Fx.<SimulacroSummary>column("Puntaje", 150, s -> SimulacroText.score(s.score())));
        table.setPlaceholder(new Label("Todavía no ha hecho simulacros."));
        table.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, selected) -> openButton.setDisable(selected == null));
        table.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                open();
            }
        });
        VBox.setVgrow(table, Priority.ALWAYS);

        openButton.setDisable(true);
        openButton.setOnAction(e -> open());
        refreshButton.setOnAction(e -> reload());
        HBox actions = new HBox(10, openButton, refreshButton, statusLabel);
        VBox center = new VBox(8, new Label("Mis simulacros"), table, actions);
        center.setPadding(new Insets(0, 10, 10, 10));

        BorderPane root = new BorderPane();
        root.setTop(top);
        root.setCenter(center);
        stage.setScene(new Scene(root, 780, 560));
    }

    // ---- acciones

    private void generate() {
        Integer quantity = quantityOrNull();
        if (quantity == null) {
            Fx.message(stage, Alert.AlertType.WARNING, "Indique cuántas preguntas quiere (un número entero entre 1 y 100).");
            return;
        }
        DifficultyLevel difficulty = selectedDifficulty();
        String competence = competenceField.getText();
        String topic = topicField.getText();
        call(() -> simulacros.generate(competence, topic, difficulty, quantity), this::openSolving);
    }

    private void open() {
        SimulacroSummary selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        call(() -> simulacros.get(selected.id()), this::openSolving);
    }

    // Un simulacro en curso se resuelve; uno ya calificado muestra su resultado (la ventana decide por su estado)
    private void openSolving(Simulacro simulacro) {
        SimulacroSolveView view = new SimulacroSolveView(new Stage(), simulacros, simulacro, this::reload);
        view.getStage().initOwner(stage);
        view.getStage().show();
        reload();
    }

    // ---- utilidades

    private Integer quantityOrNull() {
        try {
            int value = Integer.parseInt(quantitySpinner.getEditor().getText().trim());
            return value >= 1 && value <= 100 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private DifficultyLevel selectedDifficulty() {
        for (DifficultyLevel level : DifficultyLevel.values()) {
            if (level.getLabel().equals(difficultyBox.getValue())) {
                return level;
            }
        }
        return null; // "Cualquiera"
    }

    /**
     * Ejecuta una llamada al servicio en segundo plano. Mientras haya llamadas en curso se bloquean los
     * botones y se avisa; los errores del servicio se muestran con su mensaje.
     */
    private <T> void call(java.util.concurrent.Callable<T> work, java.util.function.Consumer<T> onSuccess) {
        setBusy(true);
        Async.run(work, result -> {
            setBusy(false);
            onSuccess.accept(result);
        }, failure -> {
            setBusy(false);
            Fx.message(stage, Alert.AlertType.ERROR, Async.messageOf(failure));
        });
    }

    private void setBusy(boolean busy) {
        pendingCalls += busy ? 1 : -1;
        boolean working = pendingCalls > 0;
        generateButton.setDisable(working);
        refreshButton.setDisable(working);
        statusLabel.setText(working ? "Consultando…" : "");
    }

    /** Solo para depuración y pruebas: filas mostradas. */
    List<SimulacroSummary> rows() {
        return new ArrayList<>(table.getItems());
    }
}
