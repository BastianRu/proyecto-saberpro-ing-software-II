package com.unicauca.lisw2t2g08.main;

import com.unicauca.lisw2t2g08.access.RestAuthClient;
import com.unicauca.lisw2t2g08.access.RestQuestionService;
import com.unicauca.lisw2t2g08.access.RestReviewClient;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.service.IAuthClient;
import com.unicauca.lisw2t2g08.service.IReviewService;
import com.unicauca.lisw2t2g08.ui.LoginView;
import com.unicauca.lisw2t2g08.ui.QuestionBankWindows;
import com.unicauca.lisw2t2g08.ui.QuestionController;

import javafx.application.Application;
import javafx.stage.Stage;


// Punto de partida de la app. Es el unico lugar que conoce las direcciones de los servicios.
//
// Direcciones por defecto (las de docker-compose.yml con los puertos publicados); cada una se puede
// cambiar al arrancar con -Dauth.url, -Dbanco.url, -Drevision.url o -Dauditoria.url.

public class MainApp extends Application {

    @Override
    public void start(Stage primaryStage) {
        // Sesion compartida: los clientes REST toman de aqui el token en cada peticion
        CurrentSession session = new CurrentSession();

        // Usuarios y autenticacion viven en auth-service
        IAuthClient authClient = new RestAuthClient(System.getProperty("auth.url", "http://localhost:8081"));

        // Preguntas en banco-service e historial en auditoria-service. RestQuestionService es el modelo del
        // MVC y el sujeto observable; se usa el tipo concreto solo aqui para registrar observadores.
        RestQuestionService questionService = new RestQuestionService(
                System.getProperty("banco.url", "http://localhost:8082"),
                System.getProperty("auditoria.url", "http://localhost:8084"), session);
        QuestionController questionController = new QuestionController(questionService);

        // Revision por pares en revision-service
        IReviewService reviews = new RestReviewClient(
                System.getProperty("revision.url", "http://localhost:8083"), session);

        QuestionBankWindows questionBank =
                new QuestionBankWindows(questionController, questionService, reviews, session);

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
