package com.unicauca.lisw2t2g08.main;

import com.unicauca.lisw2t2g08.access.RestAuthClient;
import com.unicauca.lisw2t2g08.access.RestQuestionService;
import com.unicauca.lisw2t2g08.access.RestPerformanceClient;
import com.unicauca.lisw2t2g08.access.RestReviewClient;
import com.unicauca.lisw2t2g08.access.RestSimulacroClient;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.service.ClientServices;
import com.unicauca.lisw2t2g08.service.IAuthClient;
import com.unicauca.lisw2t2g08.service.IReviewService;
import com.unicauca.lisw2t2g08.ui.LoginView;
import com.unicauca.lisw2t2g08.ui.QuestionBankWindows;
import com.unicauca.lisw2t2g08.ui.QuestionController;

import javafx.application.Application;
import javafx.stage.Stage;


// Punto de partida de la app. Es el unico lugar que conoce las direcciones de los servicios.
//
// Direcciones por defecto: el API Gateway (ADR-024) en docker-compose.yml. El gateway enruta hacia
// los servicios y valida el JWT de Keycloak; el cliente no habla con los servicios directamente.
// Cada URL se puede cambiar al arrancar con -Dauth.url, -Dbanco.url, -Drevision.url,
// -Dauditoria.url o -Dsimulacro.url (por ejemplo, para apuntar a otro gateway).

public class MainApp extends Application {

    @Override
    public void start(Stage primaryStage) {
        // Sesion compartida: los clientes REST toman de aqui el token en cada peticion
        CurrentSession session = new CurrentSession();

        // Usuarios y autenticacion viven en auth-service
        RestAuthClient authClient = new RestAuthClient(System.getProperty("auth.url", "http://localhost:8080"));

        // Preguntas en banco-service e historial en auditoria-service. RestQuestionService es el modelo del
        // MVC y el sujeto observable; se usa el tipo concreto solo aqui para registrar observadores.
        RestQuestionService questionService = new RestQuestionService(
                System.getProperty("banco.url", "http://localhost:8080"),
                System.getProperty("auditoria.url", "http://localhost:8080"), session);
        QuestionController questionController = new QuestionController(questionService);

        // Revision por pares en revision-service
        IReviewService reviews = new RestReviewClient(
                System.getProperty("revision.url", "http://localhost:8080"), session);

        // Simulacros, estadisticas y reportes en simulacro-service
        String simulacroUrl = System.getProperty("simulacro.url", "http://localhost:8080");

        // RestAuthClient tambien es el directorio de revisores que el administrador usa para asignar
        ClientServices services = new ClientServices(reviews,
                new RestSimulacroClient(simulacroUrl, session),
                new RestPerformanceClient(simulacroUrl, session),
                authClient);

        QuestionBankWindows questionBank =
                new QuestionBankWindows(questionController, questionService, services, session);

        primaryStage.setTitle("Aplicación de Banco de Preguntas");
        LoginView loginView = new LoginView(primaryStage, authClient, questionBank);
        primaryStage.setScene(loginView.getScene());
        // Al cerrar la ventana principal se cierran tambien las del banco de preguntas
        primaryStage.setOnHidden(e -> questionBank.close());
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
