package com.unicauca.lisw2t2g08.ui;

import com.unicauca.lisw2t2g08.domain.Performance;
import com.unicauca.lisw2t2g08.service.IPerformanceService;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Reportes de desempeño para docentes y administradores (HU07.3): el resumen de cada estudiante, el
 * detalle de uno por competencia y el desempeño de todos juntos por competencia.
 *
 * <p>Es una vista sin reglas: qué rol puede ver los reportes y que un estudiante no vea los de otros lo
 * decide simulacro-service; aquí se muestra su mensaje si rechaza la consulta. Las llamadas corren en
 * segundo plano ({@link Async}).
 */
public class ReportsView {

    private final Stage stage;
    private final IPerformanceService performance;

    private final TableView<Performance.StudentSummary> students = new TableView<>();
    private final Label studentTitle = new Label("Seleccione un estudiante");
    private final Label studentSummary = new Label();
    private final GroupedPane studentCompetences = new GroupedPane("Competencia");
    private final Label allSummary = new Label();
    private final GroupedPane allCompetences = new GroupedPane("Competencia");
    private final Label statusLabel = new Label();
    private final Button refreshButton = new Button("Actualizar");
    private int pendingCalls;
    private String selectedStudent;

    /**
     * @param stage       ventana donde se dibuja la vista.
     * @param performance casos de uso de seguimiento (simulacro-service).
     */
    public ReportsView(Stage stage, IPerformanceService performance) {
        this.stage = stage;
        this.performance = performance;
        buildScene();
    }

    public Stage getStage() {
        return stage;
    }

    /** Vuelve a consultar el resumen de estudiantes y el reporte por competencia, sin bloquear la ventana. */
    public void reload() {
        call(performance::studentsReport, list -> {
            students.getItems().setAll(list);
            studentTitle.setText(list.isEmpty() ? "Todavía no hay estudiantes con simulacros." : "Seleccione un estudiante");
            studentSummary.setText("");
            studentCompetences.clear();
        });
        call(performance::competencesReport, report -> {
            allSummary.setText(report.simulacros() == 0
                    ? "Todavía no hay simulacros calificados."
                    : "Simulacros calificados: " + report.simulacros() + "   |   Puntaje promedio: " + Fx.percent(report.average()));
            allCompetences.show(report.competences());
        });
    }

    private void buildScene() {
        stage.setTitle("Reportes de desempeño");

        students.getColumns().add(Fx.<Performance.StudentSummary>column("Estudiante", 130, Performance.StudentSummary::student));
        students.getColumns().add(Fx.<Performance.StudentSummary>column("Simulacros", 80, s -> String.valueOf(s.simulacros())));
        students.getColumns().add(Fx.<Performance.StudentSummary>column("Promedio", 80, s -> Fx.percent(s.average())));
        students.getColumns().add(Fx.<Performance.StudentSummary>column("Mejor competencia", 150,
                s -> s.strongest() == null ? "-" : s.strongest().name()));
        students.getColumns().add(Fx.<Performance.StudentSummary>column("Peor competencia", 150,
                s -> s.weakest() == null ? "-" : s.weakest().name()));
        students.setPlaceholder(new Label("Sin estudiantes."));
        students.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            if (selected != null) {
                loadStudent(selected.student());
            }
        });

        studentTitle.setStyle("-fx-font-weight: bold;");
        VBox detail = new VBox(8, studentTitle, studentSummary, studentCompetences);
        detail.setPadding(new Insets(8));
        SplitPane split = new SplitPane(students, detail);
        split.setDividerPositions(0.5);

        VBox allTab = new VBox(8, allSummary, allCompetences);
        allTab.setPadding(new Insets(10));

        TabPane tabs = new TabPane(tab("Estudiantes", split), tab("Todos por competencia", allTab));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        refreshButton.setOnAction(e -> reload());
        HBox bottom = new HBox(10, refreshButton, statusLabel);
        bottom.setPadding(new Insets(10));

        BorderPane root = new BorderPane();
        root.setCenter(tabs);
        root.setBottom(bottom);
        stage.setScene(new Scene(root, 960, 560));
    }

    private static Tab tab(String title, javafx.scene.Node content) {
        Tab tab = new Tab(title, content);
        tab.setClosable(false);
        return tab;
    }

    private void loadStudent(String login) {
        selectedStudent = login;
        studentTitle.setText("Estudiante: " + login);
        studentSummary.setText("");
        studentCompetences.clear();
        call(() -> performance.studentReport(login), report -> {
            if (!login.equals(selectedStudent)) {
                return; // llegó tarde: ya se eligió otro estudiante
            }
            Performance.Progress progress = report.progress();
            studentSummary.setText(progress.simulacros() == 0
                    ? "Sin simulacros calificados."
                    : "Simulacros calificados: " + progress.simulacros() + "   |   Puntaje promedio: " + Fx.percent(progress.average()));
            studentCompetences.show(report.competences());
        });
    }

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
        refreshButton.setDisable(working);
        statusLabel.setText(working ? "Consultando…" : "");
    }
}
