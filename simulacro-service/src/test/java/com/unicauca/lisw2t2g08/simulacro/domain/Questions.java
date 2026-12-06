package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.ArrayList;
import java.util.List;

/** Fábrica de preguntas de prueba, compartida por las pruebas de todas las capas. */
public final class Questions {

    private Questions() {
    }

    public static ExamQuestion question(String id, String competence, String topic, DifficultyLevel difficulty) {
        return new ExamQuestion(id, "Nombre " + id, "Contexto de " + id, "¿Enunciado de " + id + "?",
                List.of("Opción A", "Opción B", "Opción C", "Opción D", "Opción E"), 2,
                competence, topic, difficulty);
    }

    /** @return n preguntas P-001..P-nnn de la misma competencia, tema y dificultad. */
    public static List<ExamQuestion> many(int n, String competence, String topic, DifficultyLevel difficulty) {
        List<ExamQuestion> questions = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            questions.add(question(String.format("P-%03d", i), competence, topic, difficulty));
        }
        return questions;
    }
}
