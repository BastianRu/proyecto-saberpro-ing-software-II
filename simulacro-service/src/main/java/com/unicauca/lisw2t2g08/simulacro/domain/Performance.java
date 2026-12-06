package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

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
                          List<CompetencePerformance> competences, CompetencePerformance strongest,
                          CompetencePerformance weakest) {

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
        List<CompetencePerformance> competences = byCompetence(graded, minAnswered);

        List<CompetencePerformance> evaluated = competences.stream().filter(CompetencePerformance::evaluated).toList();
        CompetencePerformance strongest = null;
        CompetencePerformance weakest = null;
        if (evaluated.size() >= 2) {
            // sorted es estable: ante un empate queda primero la que va antes en el orden alfabético
            CompetencePerformance best = evaluated.stream()
                    .sorted(Comparator.comparingDouble(CompetencePerformance::percentage).reversed()).findFirst().orElseThrow();
            CompetencePerformance worst = evaluated.stream()
                    .sorted(Comparator.comparingDouble(CompetencePerformance::percentage)).findFirst().orElseThrow();
            if (best.percentage() > worst.percentage()) {
                strongest = best;
                weakest = worst;
            }
        }
        return new Performance(minAnswered, graded.size(), average(graded), evolution, competences, strongest, weakest);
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

    // Agrupa por competencia ignorando mayúsculas y espacios en los extremos (como SimulacroFilter)
    private static List<CompetencePerformance> byCompetence(List<Simulacro> graded, int minAnswered) {
        Map<String, String> displayNames = new TreeMap<>();
        Map<String, int[]> counts = new HashMap<>(); // [presentadas, respondidas, acertadas]
        for (Simulacro simulacro : graded) {
            List<ExamQuestion> questions = simulacro.questions();
            List<QuestionResult> results = simulacro.results(); // mismo orden que las preguntas
            for (int i = 0; i < questions.size(); i++) {
                String name = questions.get(i).competence().trim();
                if (name.isEmpty()) {
                    continue;
                }
                String key = name.toLowerCase(Locale.ROOT);
                displayNames.putIfAbsent(key, name);
                int[] tally = counts.computeIfAbsent(key, k -> new int[3]);
                QuestionResult result = results.get(i);
                tally[0]++;
                if (result.selectedOption() != null) {
                    tally[1]++;
                }
                if (result.correct()) {
                    tally[2]++;
                }
            }
        }
        return displayNames.entrySet().stream().map(e -> {
            int[] tally = counts.get(e.getKey());
            return new CompetencePerformance(e.getValue(), tally[0], tally[1], tally[2], tally[1] >= minAnswered);
        }).toList();
    }
}
