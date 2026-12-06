package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Desempeño calculado sobre un conjunto de simulacros: cuántos hay, su puntaje promedio, cómo
 * evolucionó y cómo le fue en cada competencia. Es un cálculo puro (sin E/S): sirve igual para las
 * estadísticas de un estudiante (HU07.1 y HU07.2) y para los reportes del docente (HU07.3), que
 * solo cambian el conjunto de simulacros que le entregan.
 *
 * <p>Reglas:
 * <ul>
 *   <li>Solo cuentan los simulacros {@code CALIFICADO}; uno en curso todavía no tiene resultado.</li>
 *   <li>El promedio es el de los porcentajes de cada simulacro: cada simulacro pesa lo mismo sin
 *       importar cuántas preguntas tenga.</li>
 *   <li>La evolución va en orden cronológico de calificación.</li>
 *   <li>Una competencia se evalúa solo si el estudiante respondió al menos {@code minAnswered}
 *       preguntas de ella; las preguntas sin competencia no se agrupan.</li>
 *   <li>La más fuerte y la más débil se destacan solo si hay al menos dos competencias evaluadas
 *       con porcentajes distintos; con una sola, o con todas iguales, no hay nada que contrastar.
 *       Un empate se resuelve por orden alfabético.</li>
 * </ul>
 *
 * @param minAnswered   mínimo de preguntas respondidas para evaluar una competencia.
 * @param simulacros    cantidad de simulacros calificados considerados.
 * @param average       puntaje promedio (0 a 100, un decimal), o null si no hay simulacros calificados.
 * @param evolution     puntaje de cada simulacro calificado, del más antiguo al más reciente.
 * @param competences   desempeño por competencia, en orden alfabético.
 * @param strongest     competencia evaluada con mejor porcentaje, o null.
 * @param weakest       competencia evaluada con peor porcentaje, o null.
 */
public record Performance(int minAnswered, int simulacros, Double average, List<ProgressPoint> evolution,
                          List<GroupPerformance> competences, GroupPerformance strongest,
                          GroupPerformance weakest) {

    /**
     * Calcula el desempeño sobre los simulacros dados; los que no están calificados se ignoran.
     *
     * @param simulacros  simulacros a considerar (de un estudiante o de varios).
     * @param minAnswered mínimo de preguntas respondidas para evaluar una competencia; al menos 1.
     * @throws IllegalArgumentException si {@code minAnswered} es menor que 1.
     */
    public static Performance of(Collection<Simulacro> simulacros, int minAnswered) {
        if (minAnswered < 1) {
            throw new IllegalArgumentException("El mínimo de preguntas respondidas debe ser al menos 1");
        }
        List<Simulacro> graded = simulacros.stream()
                .filter(s -> s.status() == SimulacroStatus.CALIFICADO)
                .sorted(Comparator.comparing(Simulacro::submittedAt).thenComparing(Simulacro::id))
                .toList();

        List<ProgressPoint> evolution = graded.stream()
                .map(s -> new ProgressPoint(s.id(), s.submittedAt(), s.score().orElseThrow().percentage()))
                .toList();
        // Las competencias las calcula la plantilla ResultBreakdown (la misma que usa cualquier otro desglose)
        Breakdown byCompetence = new CompetenceBreakdown().breakdown(graded, minAnswered);
        return new Performance(minAnswered, graded.size(), average(graded), evolution, byCompetence.groups(),
                byCompetence.strongest(), byCompetence.weakest());
    }

    // Promedio de los porcentajes sin redondear de cada simulacro; el redondeo se hace una sola vez al final
    private static Double average(List<Simulacro> graded) {
        if (graded.isEmpty()) {
            return null;
        }
        double mean = graded.stream().mapToDouble(s -> {
            Score score = s.score().orElseThrow();
            return score.correct() * 100.0 / score.total();
        }).average().orElseThrow();
        return Math.round(mean * 10) / 10.0;
    }
}
