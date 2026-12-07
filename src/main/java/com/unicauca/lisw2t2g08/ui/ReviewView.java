package com.unicauca.lisw2t2g08.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.unicauca.lisw2t2g08.domain.Assignment;
import com.unicauca.lisw2t2g08.domain.CriterionRating;
import com.unicauca.lisw2t2g08.domain.Question;
import com.unicauca.lisw2t2g08.domain.Review;
import com.unicauca.lisw2t2g08.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.domain.ReviewFormat;
import com.unicauca.lisw2t2g08.domain.ReviewStatus;
import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.service.IReviewService;
import com.unicauca.lisw2t2g08.service.IReviewerDirectory;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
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
 * el dictamen con el formato de evaluacion completo. El administrador asigna revisores (HU05.2) y
 * cada revisor puede ver solo las revisiones que le asignaron.
 *
 * <p>Es una vista sin reglas: que rol puede revisar, que no se revise la propia pregunta y que el
 * formato este completo lo decide revision-service, y esta vista muestra su mensaje si rechaza la
 * operacion. El formulario se arma con los criterios y la escala que publica el servicio. Todas las
 * llamadas al servicio corren en segundo plano ({@link Async}) para no congelar la ventana.
 */
public class ReviewView {

    private static final String ALL = "Todas";
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final Stage stage;
    private final IReviewService reviews;
    private final IReviewerDirectory reviewers;
    private final QuestionController questions;

    private Session currentUser;
    private int pendingCalls;
    private Long shownReviewId;

    private final TableView<Review> table = new TableView<>();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final TextArea detailArea = new TextArea();
    private final Button takeButton = new Button("Tomar revisión");
    private final Button verdictButton = new Button("Emitir dictamen…");
    private final Button assignButton = new Button("Asignar revisor…");
    private final Button refreshButton = new Button("Actualizar");
    private final CheckBox mineOnly = new CheckBox("Solo las asignadas a mí");
    private final Label busyLabel = new Label();

    /**
     * @param stage     ventana donde se dibuja la vista.
     * @param reviews   casos de uso de revision (revision-service).
     * @param reviewers directorio de revisores que se pueden asignar (auth-service).
     * @param questions controlador del banco, para mostrar la pregunta que se revisa.
     */
    public ReviewView(Stage stage, IReviewService reviews, IReviewerDirectory reviewers,
                      QuestionController questions) {
        this.stage = stage;
        this.reviews = reviews;
        this.reviewers = reviewers;
        this.questions = questions;
        buildScene();
    }

    public Stage getStage() {
        return stage;
    }

    /**
     * Establece el usuario de la sesión: solo el administrador ve el botón de asignar revisores. Es solo
     * comodidad de la interfaz; revision-service rechaza la asignación de cualquier otro rol.
     *
     * @param user usuario con sesión iniciada; null al cerrar sesión.
     */
    public void setCurrentUser(Session user) {
        this.currentUser = user;
        boolean admin = user != null && user.getRole() == Role.ADMINISTRADOR;
        assignButton.setVisible(admin);
        assignButton.setManaged(admin);
    }

    /** Vuelve a consultar la lista con el filtro actual, sin bloquear la ventana. */
    public void reload() {
        ReviewStatus status = selectedStatus();
        boolean mine = mineOnly.isSelected();
        call(() -> mine ? reviews.listAssignedToMe(status) : reviews.list(status), list -> {
            table.getItems().setAll(list);
            showDetail(null);
        });
    }

    private void buildScene() {
        stage.setTitle("Revisión por pares");

        statusFilter.getItems().add(ALL);
        for (ReviewStatus status : ReviewStatus.values()) {
            statusFilter.getItems().add(status.getLabel());
        }
        statusFilter.setValue(ReviewStatus.PENDIENTE.getLabel());
        statusFilter.setOnAction(e -> reload());

        refreshButton.setOnAction(e -> reload());
        mineOnly.setOnAction(e -> reload());
        HBox top = new HBox(10, new Label("Estado:"), statusFilter, mineOnly, refreshButton, busyLabel);
        top.setPadding(new Insets(10));

        table.getColumns().add(Fx.<Review>column("Id", 50, r -> String.valueOf(r.id())));
        table.getColumns().add(Fx.<Review>column("Pregunta", 80, Review::questionId));
        table.getColumns().add(Fx.<Review>column("Solicitada por", 110, Review::requestedBy));
        table.getColumns().add(Fx.<Review>column("Fecha", 110, r -> format(r.requestedAt())));
        table.getColumns().add(Fx.<Review>column("Estado", 90, r -> r.status().getLabel()));
        table.getColumns().add(Fx.<Review>column("Asignada a", 130, r -> assignedNames(r)));
        table.getColumns().add(Fx.<Review>column("Revisor", 100, r -> nullToDash(r.reviewer())));
        table.getColumns().add(Fx.<Review>column("Dictamen", 80, r -> r.decision() == null ? "-" : r.decision().getLabel()));
        table.setPrefHeight(220);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> showDetail(selected));

        detailArea.setEditable(false);
        detailArea.setWrapText(true);
        detailArea.setPrefRowCount(16);

        takeButton.setOnAction(e -> take());
        verdictButton.setOnAction(e -> submitVerdict());
        assignButton.setOnAction(e -> assign());
        takeButton.setDisable(true);
        verdictButton.setDisable(true);
        assignButton.setDisable(true);
        setCurrentUser(currentUser); // oculta el botón hasta saber quién inició sesión
        HBox actions = new HBox(10, takeButton, verdictButton, assignButton);
        actions.setPadding(new Insets(10, 0, 0, 0));

        VBox center = new VBox(8, table, new Label("Pregunta e historial de revisiones"), detailArea, actions);
        center.setPadding(new Insets(0, 10, 10, 10));

        BorderPane root = new BorderPane();
        root.setTop(top);
        root.setCenter(center);
        stage.setScene(new Scene(root, 860, 640));
    }

    // ---- acciones

    private void take() {
        Review selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        call(() -> reviews.take(selected.id()), taken -> reload());
    }

    private void submitVerdict() {
        Review selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        // Primero se pide el formato al servicio; el formulario se arma y se muestra ya en el hilo de la interfaz
        call(reviews::format, format -> {
            VerdictForm form = askVerdict(selected, format);
            if (form == null) {
                return; // el revisor cancelo
            }
            call(() -> reviews.submitVerdict(selected.id(), form.decision(), form.observations(), form.ratings()),
                    done -> reload());
        });
    }

    /**
     * Asignación de un revisor a la revisión elegida (HU05.2). La lista de candidatos sale de
     * auth-service (solo REVISOR activos) y se excluye a quienes ya están asignados; quién puede asignar y
     * que el revisor no sea quien envió la pregunta lo decide revision-service.
     */
    private void assign() {
        Review selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        call(reviewers::reviewerLogins, logins -> {
            List<String> candidates = new ArrayList<>(logins);
            candidates.removeIf(selected::isAssignedTo);
            if (candidates.isEmpty()) {
                showMessage(Alert.AlertType.INFORMATION, "No hay más revisores activos para asignar a esta revisión.");
                return;
            }
            ChoiceDialog<String> dialog = new ChoiceDialog<>(candidates.get(0), candidates);
            dialog.initOwner(stage);
            dialog.setTitle("Asignar revisor");
            dialog.setHeaderText("Revisión " + selected.id() + " (pregunta " + selected.questionId() + ")");
            dialog.setContentText("Revisor:");
            dialog.showAndWait().ifPresent(login ->
                    call(() -> reviews.assign(selected.id(), login), assigned -> reload()));
        });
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
        assignButton.setDisable(!pending);
        shownReviewId = selected == null ? null : selected.id();
        if (selected == null) {
            detailArea.clear();
            return;
        }
        detailArea.setText("Consultando…");
        String questionId = selected.questionId();
        long reviewId = selected.id();
        // La pregunta y el historial se consultan fuera del hilo de la interfaz; si mientras tanto se eligió
        // otra revisión, la respuesta tardía se descarta para no pisar el detalle vigente.
        Async.run(() -> detailOf(questionId), text -> {
            if (shownReviewId != null && shownReviewId == reviewId) {
                detailArea.setText(text);
                detailArea.positionCaret(0);
            }
        }, failure -> {
            if (shownReviewId != null && shownReviewId == reviewId) {
                detailArea.setText("No se pudo consultar el detalle: " + Async.messageOf(failure));
            }
        });
    }

    // Corre fuera del hilo de la interfaz: arma el texto con la pregunta y su historial de revisiones
    private String detailOf(String questionId) {
        StringBuilder text = new StringBuilder();
        appendQuestion(text, questionId);
        text.append(System.lineSeparator()).append("HISTORIAL DE REVISIONES").append(System.lineSeparator());
        try {
            for (Review review : reviews.historyOf(questionId)) {
                appendReview(text, review);
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            text.append("No se pudo consultar el historial: ").append(e.getMessage());
        }
        return text.toString();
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
        for (Assignment assignment : review.assignments()) {
            text.append("    Asignada a ").append(assignment.reviewer()).append(" por ").append(assignment.assignedBy())
                    .append(" (").append(format(assignment.assignedAt())).append(")").append(System.lineSeparator());
        }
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

    private static String assignedNames(Review review) {
        return review.assignments().isEmpty() ? "-"
                : review.assignments().stream().map(Assignment::reviewer).collect(java.util.stream.Collectors.joining(", "));
    }

    /**
     * Ejecuta una llamada al servicio en segundo plano. Mientras haya llamadas en curso se bloquean las
     * acciones de la lista y se avisa; un error del servicio se muestra con su mensaje.
     */
    private <T> void call(java.util.concurrent.Callable<T> work, java.util.function.Consumer<T> onSuccess) {
        setBusy(true);
        Async.run(work, result -> {
            setBusy(false);
            onSuccess.accept(result);
        }, failure -> {
            setBusy(false);
            showMessage(Alert.AlertType.ERROR, Async.messageOf(failure));
        });
    }

    private void setBusy(boolean busy) {
        pendingCalls += busy ? 1 : -1;
        boolean working = pendingCalls > 0;
        table.setDisable(working);
        refreshButton.setDisable(working);
        statusFilter.setDisable(working);
        mineOnly.setDisable(working);
        busyLabel.setText(working ? "Consultando…" : "");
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
