package com.unicauca.lisw2t2g08.ui;

import com.unicauca.lisw2t2g08.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.domain.Performance;
import com.unicauca.lisw2t2g08.service.IPerformanceService;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Estadísticas individuales del estudiante (HU07.1 y HU07.2): cuántos simulacros lleva, su promedio y
 * cómo ha cambiado su puntaje; su porcentaje de aciertos por competencia con la mejor y la peor; y un
 * desglose por competencia, tema o dificultad.
 *
 * <p>Es una vista sin cálculos: los porcentajes, el mínimo de respondidas y qué grupo es el mejor o el
 * peor los entrega simulacro-service. Las llamadas corren en segundo plano ({@link Async}).
 */
public class PerformanceView {

    private final Stage stage;
    private final IPerformanceService performance;

    private final Label summaryLabel = new Label();
    private final NumberAxis xAxis = new NumberAxis();
    private final NumberAxis yAxis = new NumberAxis(0, 100, 10);
    private final LineChart<Number, Number> evolutionChart = new LineChart<>(xAxis, yAxis);
    private final GroupedPane competencesPane = new GroupedPane("Competencia");
    private final GroupedPane breakdownPane = new GroupedPane("Grupo");
    private final ComboBox<BreakdownDimension> dimensionBox = new ComboBox<>();
    private final Label statusLabel = new Label();
    private final Button refreshButton = new Button("Actualizar");
    private int pendingCalls;

    /**
     * @param stage       ventana donde se dibuja la vista.
     * @param performance casos de uso de seguimiento (simulacro-service).
     */
    public PerformanceView(Stage stage, IPerformanceService performance) {
        this.stage = stage;
        this.performance = performance;
        buildScene();
    }

    public Stage getStage() {
        return stage;
    }

    /** Vuelve a consultar las tres pestañas, en paralelo y sin bloquear la ventana. */
    public void reload() {
        call(performance::myProgress, this::showProgress);
        call(performance::myCompetences, competencesPane::show);
        loadBreakdown();
    }

    private void buildScene() {
        stage.setTitle("Mis estadísticas");

        xAxis.setLabel("Simulacro calificado (en orden cronológico)");
        xAxis.setTickUnit(1);
        xAxis.setMinorTickVisible(false);
        yAxis.setLabel("Puntaje (%)");
        evolutionChart.setLegendVisible(false);
        evolutionChart.setAnimated(false);
        evolutionChart.setCreateSymbols(true);
        VBox summaryTab = new VBox(8, summaryLabel, evolutionChart);
        summaryTab.setPadding(new Insets(10));

        dimensionBox.getItems().setAll(BreakdownDimension.values());
        dimensionBox.setValue(BreakdownDimension.TEMA);
        dimensionBox.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(BreakdownDimension dimension) {
                return dimension == null ? "" : dimension.getLabel();
            }

            @Override
            public BreakdownDimension fromString(String text) {
                return null; // el cuadro no es editable
            }
        });
        dimensionBox.setOnAction(e -> loadBreakdown());
        VBox breakdownTab = new VBox(8, new HBox(10, new Label("Desglosar por:"), dimensionBox), breakdownPane);
        breakdownTab.setPadding(new Insets(10));

        TabPane tabs = new TabPane(
                tab("Resumen", summaryTab), tab("Por competencia", competencesPane), tab("Desglose", breakdownTab));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        refreshButton.setOnAction(e -> reload());
        HBox bottom = new HBox(10, refreshButton, statusLabel);
        bottom.setPadding(new Insets(10));

        BorderPane root = new BorderPane();
        root.setCenter(tabs);
        root.setBottom(bottom);
        stage.setScene(new Scene(root, 760, 560));
    }

    private static Tab tab(String title, javafx.scene.Node content) {
        Tab tab = new Tab(title, content);
        tab.setClosable(false);
        return tab;
    }

    // ---- carga

    private void loadBreakdown() {
        BreakdownDimension dimension = dimensionBox.getValue();
        breakdownPane.clear();
        call(() -> performance.myBreakdown(dimension), breakdownPane::show);
    }

    private void showProgress(Performance.Progress progress) {
        summaryLabel.setText(progress.simulacros() == 0
                ? "Todavía no tiene simulacros calificados."
                : "Simulacros calificados: " + progress.simulacros() + "   |   Puntaje promedio: " + Fx.percent(progress.average()));
        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        int position = 1;
        for (Performance.ProgressPoint point : progress.evolution()) {
            series.getData().add(new XYChart.Data<>(position++, point.percentage()));
        }
        xAxis.setLowerBound(1);
        xAxis.setUpperBound(Math.max(2, position - 1));
        xAxis.setAutoRanging(false);
        evolutionChart.getData().setAll(java.util.List.of(series));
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
