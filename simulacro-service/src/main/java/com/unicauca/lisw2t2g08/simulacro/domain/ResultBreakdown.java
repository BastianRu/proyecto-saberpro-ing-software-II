package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Patrón Template Method (GoF): desglosa los resultados de simulacros calificados por un grupo de
 * preguntas. El algoritmo está fijo en {@link #breakdown} (método plantilla, {@code final}) y las
 * subclases solo deciden <b>por qué se agrupa</b> implementando {@link #groupOf} y {@link #dimension}.
 *
 * <p>Pasos comunes, en un solo lugar:
 * <ol>
 *   <li>Quedarse con los simulacros calificados (uno en curso todavía no tiene resultado).</li>
 *   <li>Contar, por grupo, las preguntas presentadas, respondidas y acertadas; una pregunta sin
 *       responder cuenta como incorrecta.</li>
 *   <li>Evaluar cada grupo: solo si alcanza el mínimo de respondidas.</li>
 *   <li>Destacar el mejor y el peor grupo evaluados, solo si hay al menos dos con porcentajes
 *       distintos; un empate se resuelve por orden alfabético.</li>
 * </ol>
 *
 * <p>Se eligió herencia y no composición porque el algoritmo es el mismo y la variación es un
 * único paso, con una sola forma de variar (la clave de agrupación). Si en el futuro variaran
 * varios pasos a la vez, convendría pasar a Strategy.
 */
public abstract class ResultBreakdown {

    /**
     * Paso variable. Indica a qué grupo pertenece una pregunta de un simulacro.
     *
     * @return nombre del grupo, o null o vacío si la pregunta no se agrupa (por ejemplo, sin competencia informada).
     */
    protected abstract String groupOf(Simulacro simulacro, ExamQuestion question);

    /** @return qué dimensión desglosa, en singular y en minúsculas (por ejemplo {@code "competencia"}). */
    public abstract String dimension();

    /**
     * Método plantilla: ejecuta los pasos comunes en orden. No se puede redefinir.
     *
     * @param simulacros  simulacros a considerar; los no calificados se ignoran.
     * @param minAnswered mínimo de preguntas respondidas para evaluar un grupo; al menos 1.
     * @throws IllegalArgumentException si {@code minAnswered} es menor que 1.
     */
    public final Breakdown breakdown(Collection<Simulacro> simulacros, int minAnswered) {
        if (minAnswered < 1) {
            throw new IllegalArgumentException("El mínimo de preguntas respondidas debe ser al menos 1");
        }
        List<Simulacro> graded = onlyGraded(simulacros);
        Map<String, Tally> tallies = tally(graded);
        List<GroupPerformance> groups = evaluate(tallies, minAnswered);
        return highlight(groups, minAnswered);
    }

    // Paso 1: solo los calificados
    private static List<Simulacro> onlyGraded(Collection<Simulacro> simulacros) {
        return simulacros.stream().filter(s -> s.status() == SimulacroStatus.CALIFICADO).toList();
    }

    /** Conteo de un grupo; {@code name} es el nombre tal como se vio por primera vez. */
    private static final class Tally {
        final String name;
        int total;
        int answered;
        int correct;

        Tally(String name) {
            this.name = name;
        }
    }

    // Paso 2: agrupa ignorando mayúsculas y espacios en los extremos (como SimulacroFilter)
    private Map<String, Tally> tally(List<Simulacro> graded) {
        Map<String, Tally> tallies = new TreeMap<>(); // el orden de las claves es el orden alfabético final
        for (Simulacro simulacro : graded) {
            List<ExamQuestion> questions = simulacro.questions();
            List<QuestionResult> results = simulacro.results(); // mismo orden que las preguntas
            for (int i = 0; i < questions.size(); i++) {
                String name = groupOf(simulacro, questions.get(i));
                if (name == null || name.isBlank()) {
                    continue;
                }
                Tally tally = tallies.computeIfAbsent(name.trim().toLowerCase(Locale.ROOT),
                        key -> new Tally(name.trim()));
                QuestionResult result = results.get(i);
                tally.total++;
                if (result.selectedOption() != null) {
                    tally.answered++;
                }
                if (result.correct()) {
                    tally.correct++;
                }
            }
        }
        return tallies;
    }

    // Paso 3: un grupo se evalúa si alcanza el mínimo de respondidas
    private static List<GroupPerformance> evaluate(Map<String, Tally> tallies, int minAnswered) {
        return tallies.values().stream()
                .map(t -> new GroupPerformance(t.name, t.total, t.answered, t.correct, t.answered >= minAnswered))
                .toList();
    }

    // Paso 4: mejor y peor entre los evaluados, si hay con qué contrastar
    private Breakdown highlight(List<GroupPerformance> groups, int minAnswered) {
        List<GroupPerformance> evaluated = groups.stream().filter(GroupPerformance::evaluated).toList();
        GroupPerformance strongest = null;
        GroupPerformance weakest = null;
        if (evaluated.size() >= 2) {
            // sorted es estable: ante un empate queda primero el que va antes en el orden alfabético
            GroupPerformance best = evaluated.stream()
                    .sorted(Comparator.comparingDouble(GroupPerformance::percentage).reversed())
                    .findFirst().orElseThrow();
            GroupPerformance worst = evaluated.stream()
                    .sorted(Comparator.comparingDouble(GroupPerformance::percentage))
                    .findFirst().orElseThrow();
            if (best.percentage() > worst.percentage()) {
                strongest = best;
                weakest = worst;
            }
        }
        return new Breakdown(dimension(), minAnswered, groups, strongest, weakest);
    }
}
