package com.unicauca.lisw2t2g08.ui;

import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.infra.Subject;
import com.unicauca.lisw2t2g08.service.ClientServices;

import javafx.stage.Stage;

/**
 * Abre y cierra las ventanas de la aplicacion que trabajan con los servicios: las tres del banco de
 * preguntas (la vista principal del MVC y las dos observadoras), la de revision por pares y las de
 * simulacros, estadisticas y reportes.
 * Tambien mantiene la sesion activa, de la que los clientes REST toman el token.
 *
 * Las ventanas se crean la primera vez que se abren y las vistas observadoras
 * se suscriben al sujeto en ese momento (patron Observer). La vista principal
 * no conoce a las observadoras: solo habla con el controlador.
 */
public class QuestionBankWindows {

    private final QuestionController controller;
    private final Subject subject;

    private QuestionManagementView managementView;
    private QuestionStatisticsView statisticsView;
    private QuestionChartView chartView;
    private ReviewView reviewView;
    private SimulacroView simulacroView;
    private PerformanceView performanceView;
    private ReportsView reportsView;

    private final ClientServices services;
    private final CurrentSession session;

    /** Usuario con sesión iniciada, usado para auditar los cambios de estado. */
    private Session currentUser;

    /**
     * @param controller controlador del MVC usado por la vista principal.
     * @param subject    sujeto observable que notifica los cambios de estado.
     * @param services   servicios remotos de revision, simulacros, estadisticas y directorio de revisores.
     * @param session    sesion activa que comparten los clientes REST.
     */
    public QuestionBankWindows(QuestionController controller, Subject subject, ClientServices services,
                               CurrentSession session) {
        this.controller = controller;
        this.subject = subject;
        this.services = services;
        this.session = session;
    }

    /**
     * Establece el usuario de la sesión activa para que los cambios de estado
     * queden registrados a su nombre en el historial (HU04-01).
     *
     * @param currentUser usuario que inició sesión; null al cerrar sesión, lo que también deja
     *                    de enviar el token a los servicios.
     */
    public void setCurrentUser(Session currentUser) {
        this.currentUser = currentUser;
        if (currentUser == null) {
            session.clear();
        } else {
            session.set(currentUser);
        }
        if (reviewView != null) {
            reviewView.setCurrentUser(currentUser);
        }
    }

    /**
     * Muestra las tres ventanas, creandolas si es la primera vez.
     */
    public void show() {
        if (managementView == null) {
            managementView = new QuestionManagementView(new Stage(), controller);
            statisticsView = new QuestionStatisticsView(new Stage());
            chartView = new QuestionChartView(new Stage());

            subject.addObserver(statisticsView);
            subject.addObserver(chartView);
        }
        managementView.setCurrentUser(currentUser);

        // Primer render (o refresco) con el estado actual del banco de preguntas
        managementView.reload();
        subject.notifyAllObservers(controller.getStatistics());

        showAt(managementView.getStage(), 30, 30);
        showAt(statisticsView.getStage(), 600, 30);
        showAt(chartView.getStage(), 600, 290);
    }

    /**
     * Muestra la ventana de revision por pares, creandola la primera vez, con la lista actualizada.
     */
    public void showReviews() {
        if (reviewView == null) {
            reviewView = new ReviewView(new Stage(), services.reviews(), services.reviewers(), controller);
        }
        reviewView.setCurrentUser(currentUser);
        reviewView.reload();
        showAt(reviewView.getStage(), 60, 60);
    }

    /** Muestra la ventana de simulacros del estudiante, con su historial actualizado. */
    public void showSimulacros() {
        if (simulacroView == null) {
            simulacroView = new SimulacroView(new Stage(), services.simulacros());
        }
        simulacroView.reload();
        showAt(simulacroView.getStage(), 80, 80);
    }

    /** Muestra las estadisticas individuales del estudiante, actualizadas. */
    public void showStatistics() {
        if (performanceView == null) {
            performanceView = new PerformanceView(new Stage(), services.performance());
        }
        performanceView.reload();
        showAt(performanceView.getStage(), 100, 100);
    }

    /** Muestra los reportes de desempeno de docentes y administradores, actualizados. */
    public void showReports() {
        if (reportsView == null) {
            reportsView = new ReportsView(new Stage(), services.performance());
        }
        reportsView.reload();
        showAt(reportsView.getStage(), 100, 100);
    }

    /**
     * Oculta las ventanas abiertas, por ejemplo al cerrar sesion.
     */
    public void close() {
        for (Stage stage : new Stage[] {
                reviewView == null ? null : reviewView.getStage(),
                simulacroView == null ? null : simulacroView.getStage(),
                performanceView == null ? null : performanceView.getStage(),
                reportsView == null ? null : reportsView.getStage()}) {
            if (stage != null) {
                stage.hide();
            }
        }
        // Al cerrar sesion se descartan las ventanas de otra persona: la siguiente sesion parte de cero
        simulacroView = null;
        performanceView = null;
        reportsView = null;
        if (managementView == null) {
            return;
        }
        managementView.getStage().hide();
        statisticsView.getStage().hide();
        chartView.getStage().hide();
    }

    private void showAt(Stage stage, double x, double y) {
        if (!stage.isShowing()) {
            stage.setX(x);
            stage.setY(y);
            stage.show();
        }
        stage.toFront();
    }
}
