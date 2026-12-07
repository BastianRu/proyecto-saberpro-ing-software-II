package com.unicauca.lisw2t2g08.ui;
 
import java.util.List;

import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.service.IAuthClient;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

// Menu que se muestra tras un login exitoso

public class MainMenuView {

  private final Stage stage;
  private final Session user;
  private final IAuthClient authClient;
  private final QuestionBankWindows questionBank;
  private final Scene scene;


  public MainMenuView(Stage stage, Session user, IAuthClient authClient, QuestionBankWindows questionBank){
    this.stage = stage;
    this.user = user;
    this.authClient = authClient;
    this.questionBank = questionBank;
    this.scene = buildScene();
  }

  public Scene getScene() {
    return scene;
  }


  private Scene buildScene(){

    Label welcome = new Label("Bienvenido, " + user.getLogin() + " (" + user.getRole() + ")");
    welcome.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");


    VBox layout  = new VBox(10, welcome);
    layout.setAlignment(Pos.CENTER);
    layout.setPadding(new Insets(20));


    for(String option : optionsForRole(user.getRole())){
      Button optionButton  = new Button(option);
      optionButton.setDisable(true);
      layout.getChildren().add(optionButton);
    }

    if (user.getRole() == Role.ESTUDIANTE) {
      Button simulacrosButton = new Button("Simulacros");
      simulacrosButton.setOnAction(e -> {
        questionBank.setCurrentUser(user);
        guarded(questionBank::showSimulacros);
      });
      Button statisticsButton = new Button("Mis estadísticas");
      statisticsButton.setOnAction(e -> {
        questionBank.setCurrentUser(user);
        guarded(questionBank::showStatistics);
      });
      layout.getChildren().addAll(simulacrosButton, statisticsButton);
    }

    if (canSeeReports(user.getRole())) {
      Button reportsButton = new Button("Reportes de desempeño");
      reportsButton.setOnAction(e -> {
        questionBank.setCurrentUser(user);
        guarded(questionBank::showReports);
      });
      layout.getChildren().add(reportsButton);
    }


    if (canManageQuestions(user.getRole())) {
      Button questionBankButton = new Button("Banco de preguntas");
      questionBankButton.setOnAction(e -> {
        questionBank.setCurrentUser(user);
        guarded(questionBank::show);
      });
      layout.getChildren().add(questionBankButton);
    }

    if (canReview(user.getRole())) {
      Button reviewButton = new Button("Revisión por pares");
      reviewButton.setOnAction(e -> {
        questionBank.setCurrentUser(user);
        guarded(questionBank::showReviews);
      });
      layout.getChildren().add(reviewButton);
    }


    Button logoutButton = new Button("Cerrar sesión");
    logoutButton.setOnAction(e -> {
      questionBank.close();
      questionBank.setCurrentUser(null); // los servicios dejan de recibir el token
      LoginView loginView = new LoginView(stage, authClient, questionBank);
      stage.setScene(loginView.getScene());
    });
    layout.getChildren().add(logoutButton);

    return new Scene(layout, 400, 380);
  }

  // Abrir una ventana consulta los servicios; si alguno no responde se avisa en vez de dejar el error sin atender
  private void guarded(Runnable action) {
    try {
      action.run();
    } catch (IllegalStateException | IllegalArgumentException ex) {
      Alert alert = new Alert(Alert.AlertType.ERROR, ex.getMessage());
      alert.initOwner(stage);
      alert.setHeaderText(null);
      alert.showAndWait();
    }
  }

  // Roles que dictaminan revisiones (los mismos que acepta revision-service)
  private boolean canReview(Role role) {
    return role == Role.ADMINISTRADOR || role == Role.REVISOR;
  }

  // Roles que consultan los reportes de desempeño de los estudiantes (los mismos que acepta simulacro-service)
  private boolean canSeeReports(Role role) {
    return role == Role.ADMINISTRADOR || role == Role.DOCENTE;
  }

  // Roles que gestionan el estado de las preguntas del banco
  private boolean canManageQuestions(Role role) {
    return role == Role.ADMINISTRADOR || role == Role.AUTOR_PREGUNTAS || role == Role.REVISOR;
  }

  private List<String> optionsForRole(Role role) {
        switch (role) {
            case ADMINISTRADOR:
                return List.of("Gestionar usuarios", "Configuración del sistema");
            case AUTOR_PREGUNTAS:
                return List.of("Crear pregunta", "Mis preguntas");
            case REVISOR:
                return List.of();
            case DOCENTE:
                return List.of("Mis cursos", "Generar examen");
            case ESTUDIANTE:
                return List.of();
            default:
                return List.of();
        }
    }
}