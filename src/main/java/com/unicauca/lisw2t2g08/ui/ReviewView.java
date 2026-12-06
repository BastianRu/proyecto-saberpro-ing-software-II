package com.unicauca.lisw2t2g08.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.unicauca.lisw2t2g08.domain.CriterionRating;
import com.unicauca.lisw2t2g08.domain.Question;
import com.unicauca.lisw2t2g08.domain.Review;
import com.unicauca.lisw2t2g08.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.domain.ReviewFormat;
import com.unicauca.lisw2t2g08.domain.ReviewStatus;
import com.unicauca.lisw2t2g08.service.IReviewService;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Ventana de revision por pares (HU05): lista las revisiones, permite tomar una pendiente y emitir
 * el dictamen con el formato de evaluacion completo.
 *
 * <p>Es una vista sin reglas: que rol puede revisar, que no se revise la propia pregunta y que el
 * formato este completo lo decide revision-service, y esta vista muestra su mensaje si rechaza la
 * operacion. El formulario se arma con los criterios y la escala que publica el servicio.
 */
public class ReviewView {

    private static final String ALL = "Todas";
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final Stage stage;
    private final IReviewService reviews;
    private final QuestionController questions;

    private final TableView<Review> table = new TableView<>();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final TextArea detailArea = new TextArea();
    private final Button takeButton = new Button("Tomar revisión");
    private final Button verdictButton = new Button("Emitir dictamen…");

    /**
     * @param stage     ventana donde se dibuja la vista.
     * @param reviews   casos de uso de revision (revision-service).
     * @param questions controlador del banco, para mostrar la pregunta que se revisa.
     */
    public ReviewView(Stage stage, IReviewService reviews, QuestionController questions) {
        this.stage = stage;
        this.reviews = reviews;
        this.questions = questions;
        buildScene();
    }

    public Stage getStage() {
        return stage;
    }

    /** Vuelve a consultar la lista con el filtro actual. */
    public void reload() {
        try {
            table.getItems().setAll(reviews.list(selectedStatus()));
            showDetail(null);
        } catch (IllegalStateException | IllegalArgumentException e) {
            showMessage(Alert.AlertType.ERROR, e.getMessage());
        }
    }

    private void buildScene() {
        stage.setTitle("Revisión por pares");

        statusFilter.getItems().add(ALL);
        for (ReviewStatus status : ReviewStatus.values()) {
            statusFilter.getItems().add(status.getLabel());
        }
        statusFilter.setValue(ReviewStatus.PENDIENTE.getLabel());
        statusFilter.setOnAction(e -> reload());

        Button refreshButton = new Button("Actualizar");
        refreshButton.setOnAction(e -> reload());
        HBox top = new HBox(10, new Label("Estado:"), statusFilter, refreshButton);
        top.setPadding(new Insets(10));

        table.getColumns().add(column("Id", 60, r -> String.valueOf(r.id())));
        table.getColumns().add(column("Pregunta", 90, Review::questionId));
        table.getColumns().add(column("Solicitada por", 120, Review::requestedBy));
        table.getColumns().add(column("Fecha", 120, r -> format(r.requestedAt())));
        table.getColumns().add(column("Estado", 100, r -> r.status().getLabel()));
        table.getColumns().add(column("Revisor", 110, r -> nullToDash(r.reviewer())));
        table.getColumns().add(column("Dictamen", 90, r -> r.decision() == null ? "-" : r.decision().getLabel()));
        table.setPrefHeight(220);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> showDetail(selected));

        detailArea.setEditable(false);
        detailArea.setWrapText(true);
        detailArea.setPrefRowCount(16);

        takeButton.setOnAction(e -> take());
        verdictButton.setOnAction(e -> submitVerdict());
        takeButton.setDisable(true);
        verdictButton.setDisable(true);
        HBox actions = new HBox(10, takeButton, verdictButton);
        actions.setPadding(new Insets(10, 0, 0, 0));

        VBox center = new VBox(8, table, new Label("Pregunta e historial de revisiones"), detailArea, actions);
        center.setPadding(new Insets(0, 10, 10, 10));

        BorderPane root = new BorderPane();
        root.setTop(top);
        root.setCenter(center);
        stage.setScene(new Scene(root, 760, 640));
    }

    // ---- acciones

    private void take() {
        Review selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        try {
            reviews.take(selected.id());
            reload();
        } catch (IllegalStateException | IllegalArgumentException e) {
            showMessage(Alert.AlertType.ERROR, e.getMessage());
        }
    }

    private void submitVerdict() {
        Review selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        try {
            ReviewFormat format = reviews.format();
            VerdictForm form = askVerdict(selected, format);
            if (form == null) {
                return; // el revisor cancelo
            }
            reviews.submitVerdict(selected.id(), form.decision(), form.observations(), form.ratings());
            reload();
        } catch (IllegalStateException | IllegalArgumentException e) {
            showMessage(Alert.AlertType.ERROR, e.getMessage());
        }
    }

    /** Lo que el revisor diligencio en el dialogo. */
    private record VerdictForm(ReviewDecision decision, String observations, List<CriterionRating> ratings) { }

    /**
     * Muestra el formulario de dictamen. Las comprobaciones de aqui solo evitan viajes inutiles al
     * servicio (decision elegida, una valoracion por criterio, observaciones al rechazar); la regla
     * vigente es la del servicio, que vuelve a validarlo todo.
     *
     * @return lo diligenciado, o {@code null} si se cancelo.
     */
    private VerdictForm askVerdict(Review review, ReviewFormat format) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Dictamen de la revisión " + review.id());
        dialog.setHeaderText("Pregunta " + review.questionId() + ": valore cada criterio de "
                + format.minRating() + " (deficiente) a " + format.maxRating() + " (excelente)");

        ComboBox<ReviewDecision> decisionBox = new ComboBox<>();
        decisionBox.getItems().setAll(ReviewDecision.values());
        decisionBox.setPromptText("Decisión");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(10));
        grid.add(new Label("Decisión"), 0, 0);
        grid.add(decisionBox, 1, 0);

        List<ComboBox<Integer>> ratingBoxes = new ArrayList<>();
        List<TextField> noteFields = new ArrayList<>();
        int row = 1;
        for (ReviewFormat.Criterion criterion : format.criteria()) {
            ComboBox<Integer> rating = new ComboBox<>();
            for (int value = format.minRating(); value <= format.maxRating(); value++) {
                rating.getItems().add(value);
            }
            rating.setPromptText("Valoración");
            TextField note = new TextField();
            note.setPromptText("Observación (opcional)");
            note.setPrefColumnCount(24);
            grid.add(new Label(criterion.label()), 0, row);
            grid.add(rating, 1, row);
            grid.add(note, 2, row);
            ratingBoxes.add(rating);
            noteFields.add(note);
            row++;
        }

        TextArea observations = new TextArea();
        observations.setPromptText("Observaciones generales (obligatorias si rechaza)");
        observations.setWrapText(true);
        observations.setPrefRowCount(4);
        grid.add(new Label("Observaciones"), 0, row);
        grid.add(observations, 1, row, 2, 1);

        Label error = new Label();
        error.setStyle("-fx-text-fill: red;");
        error.setWrapText(true);
        grid.add(error, 0, row + 1, 3, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, event -> {
            String problem = problemWith(decisionBox, ratingBoxes, observations);
            if (problem != null) {
                error.setText(problem);
                event.consume(); // el dialogo sigue abierto para corregir
            }
        });

        Optional<ButtonType> answer = dialog.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return null;
        }
        List<CriterionRating> ratings = new ArrayList<>();
        for (int i = 0; i < format.criteria().size(); i++) {
            ratings.add(CriterionRating.of(format.criteria().get(i).code(), ratingBoxes.get(i).getValue(),
                    noteFields.get(i).getText()));
        }
        return new VerdictForm(decisionBox.getValue(), observations.getText(), ratings);
    }

    private static String problemWith(ComboBox<ReviewDecision> decision, List<ComboBox<Integer>> ratings,
                                      TextArea observations) {
        if (decision.getValue() == null) {
            return "Elija si aprueba o rechaza la pregunta.";
        }
        if (ratings.stream().anyMatch(r -> r.getValue() == null)) {
            return "Valore todos los criterios: no se puede dictaminar con el formato incompleto.";
        }
        if (decision.getValue() == ReviewDecision.RECHAZAR && observations.getText().isBlank()) {
            return "Al rechazar debe escribir observaciones.";
        }
        return null;
    }

    // ---- detalle

    /** Muestra la pregunta que se revisa y las revisiones que ya tiene, con su formato diligenciado. */
    private void showDetail(Review selected) {
        boolean pending = selected != null && selected.status() == ReviewStatus.PENDIENTE;
        boolean inProgress = selected != null && selected.status() == ReviewStatus.EN_CURSO;
        takeButton.setDisable(!pending);
        verdictButton.setDisable(!inProgress);
        if (selected == null) {
            detailArea.clear();
            return;
        }
        StringBuilder text = new StringBuilder();
        appendQuestion(text, selected.questionId());
        text.append(System.lineSeparator()).append("HISTORIAL DE REVISIONES").append(System.lineSeparator());
        try {
            for (Review review : reviews.historyOf(selected.questionId())) {
                appendReview(text, review);
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            text.append("No se pudo consultar el historial: ").append(e.getMessage());
        }
        detailArea.setText(text.toString());
        detailArea.positionCaret(0);
    }

    private void appendQuestion(StringBuilder text, String questionId) {
        try {
            Optional<Question> found = questions.findById(questionId);
            if (found.isEmpty()) {
                text.append("La pregunta ").append(questionId).append(" ya no existe en el banco.")
                        .append(System.lineSeparator());
                return;
            }
            Question q = found.get();
            text.append(q.getId()).append(" - ").append(q.getName()).append(System.lineSeparator())
                    .append("Contexto: ").append(q.getContext()).append(System.lineSeparator())
                    .append("Pregunta: ").append(q.getStatement()).append(System.lineSeparator());
            for (int i = 0; i < q.getDistractors().getOptions().size(); i++) {
                text.append("  ").append(q.getDistractors().getLabeledOption(i)).append(System.lineSeparator());
            }
            text.append("Respuesta correcta: ").append(q.getDistractors().getCorrectLetter()).append(". ")
                    .append(q.getCorrectAnswer()).append(System.lineSeparator())
                    .append("Justificación: ").append(q.getJustification()).append(System.lineSeparator());
        } catch (IllegalStateException | IllegalArgumentException e) {
            text.append("No se pudo consultar la pregunta: ").append(e.getMessage()).append(System.lineSeparator());
        }
    }

    private static void appendReview(StringBuilder text, Review review) {
        text.append("#").append(review.id()).append(" ").append(review.status().getLabel())
                .append(" - solicitada por ").append(review.requestedBy())
                .append(" (").append(format(review.requestedAt())).append(")");
        if (review.reviewer() != null) {
            text.append(" - revisor ").append(review.reviewer());
        }
        if (review.decision() != null) {
            text.append(" - ").append(review.decision().getLabel());
        }
        text.append(System.lineSeparator());
        for (CriterionRating rating : review.evaluation()) {
            text.append("    ").append(rating.label()).append(": ").append(rating.rating());
            if (rating.observations() != null) {
                text.append(" (").append(rating.observations()).append(")");
            }
            text.append(System.lineSeparator());
        }
        if (review.observations() != null && !review.observations().isBlank()) {
            text.append("    Observaciones: ").append(review.observations()).append(System.lineSeparator());
        }
    }

    // ---- utilidades

    private ReviewStatus selectedStatus() {
        String label = statusFilter.getValue();
        for (ReviewStatus status : ReviewStatus.values()) {
            if (status.getLabel().equals(label)) {
                return status;
            }
        }
        return null; // "Todas"
    }

    private static TableColumn<Review, String> column(String title, double width,
                                                      java.util.function.Function<Review, String> value) {
        TableColumn<Review, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new javafx.beans.property.SimpleStringProperty(value.apply(cell.getValue())));
        return column;
    }

    private static String format(Instant instant) {
        return instant == null ? "-" : WHEN.format(instant);
    }

    private static String nullToDash(String value) {
        return value == null ? "-" : value;
    }

    private void showMessage(Alert.AlertType type, String message) {
        Alert alert = new Alert(type, message);
        alert.initOwner(stage);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
