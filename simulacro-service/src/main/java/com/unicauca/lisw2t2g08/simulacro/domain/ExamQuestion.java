package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.List;

/**
 * Copia de una pregunta publicada del Banco, tal como queda dentro de un simulacro. Es una copia
 * (snapshot) y no una referencia: si el Banco archiva o cambia la pregunta después, el simulacro
 * ya generado conserva lo que el estudiante vio y la clave con la que se calificará.
 *
 * @param id           identificador de la pregunta en el Banco, por ejemplo "P-001".
 * @param name         nombre corto.
 * @param context      contexto que antecede a la pregunta (puede estar vacío).
 * @param statement    pregunta directa.
 * @param options      opciones de respuesta, en el orden del Banco.
 * @param correctIndex posición (desde 0) de la opción correcta.
 * @param competence   competencia evaluada (vacía si el Banco no la informa).
 * @param topic        tema (vacío si el Banco no lo informa).
 * @param difficulty   dificultad, o null si el Banco no la informa.
 */
public record ExamQuestion(String id, String name, String context, String statement,
                           List<String> options, int correctIndex, String competence,
                           String topic, DifficultyLevel difficulty) {

    /** Valida lo indispensable para presentar y calificar la pregunta y vuelve inmutable la lista. */
    public ExamQuestion {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("El id de la pregunta es obligatorio");
        }
        if (statement == null || statement.isBlank()) {
            throw new IllegalArgumentException("La pregunta " + id + " no tiene enunciado");
        }
        if (options == null || options.size() < 2) {
            throw new IllegalArgumentException("La pregunta " + id + " necesita al menos dos opciones");
        }
        if (correctIndex < 0 || correctIndex >= options.size()) {
            throw new IllegalArgumentException("La opción correcta de la pregunta " + id + " no existe");
        }
        options = List.copyOf(options);
        name = name == null ? "" : name;
        context = context == null ? "" : context;
        competence = competence == null ? "" : competence;
        topic = topic == null ? "" : topic;
    }
}
