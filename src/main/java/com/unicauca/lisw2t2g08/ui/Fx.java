package com.unicauca.lisw2t2g08.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Function;

import javafx.beans.property.SimpleStringProperty;
import javafx.scene.control.Alert;
import javafx.scene.control.TableColumn;
import javafx.stage.Stage;

/** Utilidades de presentación compartidas por las ventanas: columnas, formatos y avisos. */
final class Fx {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final Locale ES = Locale.forLanguageTag("es-CO");

    private Fx() {
    }

    /** Columna de texto de una tabla; {@code value} extrae lo que se muestra de cada fila. */
    static <T> TableColumn<T, String> column(String title, double width, Function<T, String> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new SimpleStringProperty(value.apply(cell.getValue())));
        return column;
    }

    /** @return la fecha y hora local, o «-» si no hay. */
    static String when(Instant instant) {
        return instant == null ? "-" : WHEN.format(instant);
    }

    /** @return el porcentaje con un decimal y coma decimal (66,7 %), o «-» si no hay. */
    static String percent(Double value) {
        return value == null ? "-" : String.format(ES, "%.1f %%", value);
    }

    static String dash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    /** @return mm:ss del tiempo restante; nunca negativo. */
    static String clock(long seconds) {
        long safe = Math.max(0, seconds);
        return String.format("%02d:%02d", safe / 60, safe % 60);
    }

    /** Aviso modal; {@code owner} puede ser null. */
    static void message(Stage owner, Alert.AlertType type, String text) {
        Alert alert = new Alert(type, text);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
