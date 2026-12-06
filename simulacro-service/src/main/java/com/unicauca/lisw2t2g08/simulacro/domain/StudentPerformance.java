package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * Desempeño de un estudiante, para los reportes de docentes y administradores.
 *
 * @param student     login del estudiante.
 * @param performance su desempeño sobre los simulacros calificados.
 */
public record StudentPerformance(String student, Performance performance) {
}
