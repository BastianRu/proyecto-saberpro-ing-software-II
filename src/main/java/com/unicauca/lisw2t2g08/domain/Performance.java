package com.unicauca.lisw2t2g08.domain;

import java.time.Instant;
import java.util.List;

/**
 * Formas de los resultados de seguimiento (HU07) que entrega simulacro-service. Son solo datos: los
 * porcentajes, el mínimo de respondidas y qué grupo es el mejor o el peor los calcula el servicio.
 */
public final class Performance {

    private Performance() {
    }

    /**
     * Un grupo (competencia, tema o dificultad).
     *
     * @param evaluated  {@code false} si no alcanzó el mínimo de preguntas respondidas.
     * @param percentage {@code null} si no está evaluado.
     */
    public record Group(String name, int total, int answered, int correct, boolean evaluated, Double percentage) { }

    /** Un punto de la evolución del puntaje. */
    public record ProgressPoint(String simulacroId, Instant submittedAt, double percentage) { }

    /**
     * Cantidad de simulacros calificados, promedio y evolución cronológica.
     *
     * @param average {@code null} si no hay simulacros calificados.
     */
    public record Progress(int simulacros, Double average, List<ProgressPoint> evolution) {
        public Progress {
            evolution = evolution == null ? List.of() : List.copyOf(evolution);
        }
    }

    /**
     * Desempeño por grupos de una dimensión, con el mejor y el peor cuando hay con qué contrastar.
     *
     * @param dimension    qué se agrupa: «competencia», «tema» o «dificultad».
     * @param minAnswered  respondidas mínimas para evaluar un grupo.
     */
    public record Grouped(String dimension, int minAnswered, List<Group> groups, Group strongest, Group weakest) {
        public Grouped {
            groups = groups == null ? List.of() : List.copyOf(groups);
        }
    }

    /** Fila de la lista de estudiantes del reporte docente. */
    public record StudentSummary(String student, int simulacros, Double average, Group strongest, Group weakest) { }

    /** Detalle de un estudiante: progreso y competencias. */
    public record StudentReport(String student, Progress progress, Grouped competences) { }

    /** Todos los estudiantes juntos, por competencia. */
    public record CompetencesReport(int simulacros, Double average, Grouped competences) { }
}
