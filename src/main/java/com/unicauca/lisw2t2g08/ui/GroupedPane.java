package com.unicauca.lisw2t2g08.ui;

import com.unicauca.lisw2t2g08.domain.Performance;

import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Panel reutilizable del desempeño por grupos (competencia, tema o dificultad): una tabla con
 * respondidas, aciertos y porcentaje, y debajo de ella el mejor y el peor grupo.
 *
 * <p>Solo presenta lo que calcula simulacro-service: un grupo que no alcanzó el mínimo de preguntas
 * respondidas llega sin porcentaje y se muestra como «Sin evaluar».
 */
final class GroupedPane extends VBox {

    private final Label headline = new Label();
    private final TableView<Performance.Group> table = new TableView<>();
    private int minAnswered = 1;

    /** @param nameColumn título de la primera columna, por ejemplo «Competencia». */
    GroupedPane(String nameColumn) {
        super(6);
        headline.setWrapText(true);
        headline.setStyle("-fx-font-weight: bold;");
        table.getColumns().add(Fx.<Performance.Group>column(nameColumn, 190, Performance.Group::name));
        table.getColumns().add(Fx.<Performance.Group>column("Presentadas", 90, g -> String.valueOf(g.total())));
        table.getColumns().add(Fx.<Performance.Group>column("Respondidas", 95, g -> String.valueOf(g.answered())));
        table.getColumns().add(Fx.<Performance.Group>column("Aciertos", 70, g -> String.valueOf(g.correct())));
        table.getColumns().add(Fx.<Performance.Group>column("Porcentaje", 130,
                g -> g.evaluated() ? Fx.percent(g.percentage()) : "Sin evaluar (mín. " + minAnswered + ")"));
        table.setPlaceholder(new Label("Todavía no hay simulacros calificados."));
        VBox.setVgrow(table, Priority.ALWAYS);
        setPadding(new Insets(8));
        getChildren().addAll(headline, table);
    }

    /** Muestra el desempeño recibido, reemplazando lo anterior. */
    void show(Performance.Grouped grouped) {
        minAnswered = grouped.minAnswered();
        table.getItems().setAll(grouped.groups());
        table.refresh();
        headline.setText(headlineOf(grouped));
    }

    /** Vacía el panel (por ejemplo, mientras se carga otra selección). */
    void clear() {
        table.getItems().clear();
        headline.setText("");
    }

    /** @return el texto del mejor y el peor grupo; si no hay con qué contrastar, explica por qué. */
    static String headlineOf(Performance.Grouped grouped) {
        if (grouped.groups().isEmpty()) {
            return "Sin datos todavía.";
        }
        if (grouped.strongest() == null || grouped.weakest() == null) {
            return "Todavía no hay grupos con al menos " + grouped.minAnswered()
                    + " preguntas respondidas para destacar fortalezas y debilidades.";
        }
        return "Mejor resultado: " + grouped.strongest().name() + " (" + Fx.percent(grouped.strongest().percentage())
                + ")   |   Peor resultado: " + grouped.weakest().name() + " (" + Fx.percent(grouped.weakest().percentage()) + ")";
    }
}
