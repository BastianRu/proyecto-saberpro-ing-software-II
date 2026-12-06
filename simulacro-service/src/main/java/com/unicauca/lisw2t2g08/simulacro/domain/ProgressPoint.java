package com.unicauca.lisw2t2g08.simulacro.domain;

import java.time.Instant;

/**
 * Un punto de la evolución del puntaje: el resultado de un simulacro calificado en el momento en
 * que se calificó.
 *
 * @param simulacroId simulacro al que corresponde.
 * @param submittedAt momento de calificación.
 * @param percentage  porcentaje de aciertos del simulacro, con un decimal.
 */
public record ProgressPoint(String simulacroId, Instant submittedAt, double percentage) {
}
