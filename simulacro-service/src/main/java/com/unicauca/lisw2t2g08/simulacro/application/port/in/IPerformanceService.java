package com.unicauca.lisw2t2g08.simulacro.application.port.in;

import java.util.List;

import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.Breakdown;
import com.unicauca.lisw2t2g08.simulacro.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.simulacro.domain.Performance;
import com.unicauca.lisw2t2g08.simulacro.domain.StudentPerformance;

/**
 * Puerto de entrada de seguimiento: estadísticas del estudiante (HU07.1, HU07.2) y reportes para
 * docentes y administradores (HU07.3). Es un puerto aparte de {@link ISimulacroService} porque lo
 * usan otros roles y no modifica nada (principio de segregación de interfaces).
 *
 * <p>Los cálculos consideran solo simulacros calificados; uno vencido sin enviar cuenta como
 * calificado con la hora del vencimiento, aunque nadie lo haya abierto todavía.
 *
 * <p>Todas las operaciones lanzan {@code ForbiddenOperationException} si el rol no corresponde.
 */
public interface IPerformanceService {

    /**
     * HU07.1 y HU07.2: desempeño propio del estudiante. Rol: {@code ESTUDIANTE}; cada uno ve solo el suyo.
     */
    Performance myPerformance(AuthenticatedUser user);

    /**
     * Desglose del desempeño propio por una dimensión (competencia, tema o dificultad) con la misma
     * regla de mínimo de respondidas y destacando el mejor y el peor grupo. Rol: {@code ESTUDIANTE}.
     *
     * @throws IllegalArgumentException si la dimensión es nula.
     */
    Breakdown myBreakdown(AuthenticatedUser user, BreakdownDimension dimension);

    /**
     * HU07.3: desempeño de cada estudiante que tiene simulacros, ordenado por login. Roles:
     * {@code DOCENTE} y {@code ADMINISTRADOR}.
     */
    List<StudentPerformance> studentsReport(AuthenticatedUser user);

    /**
     * HU07.3: desempeño de un estudiante. Roles: {@code DOCENTE} y {@code ADMINISTRADOR}. Si el
     * estudiante no tiene simulacros, el resultado es un desempeño vacío (este servicio no conoce
     * la lista de usuarios).
     */
    Performance studentReport(AuthenticatedUser user, String studentLogin);

    /**
     * HU07.3: desempeño por competencia acumulando los simulacros de todos los estudiantes. Roles:
     * {@code DOCENTE} y {@code ADMINISTRADOR}.
     */
    Performance competencesReport(AuthenticatedUser user);
}
