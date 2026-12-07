package com.unicauca.lisw2t2g08.service;

import java.util.List;

import com.unicauca.lisw2t2g08.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.domain.Performance;

/**
 * Abstraccion del seguimiento academico para la capa de presentacion (HU07): estadisticas propias del
 * estudiante y reportes de docentes y administradores. La implementacion vigente
 * ({@code RestPerformanceClient}) la delega en simulacro-service, que calcula y decide quien ve que.
 *
 * <p>Las operaciones lanzan {@link IllegalStateException} con el mensaje del servicio si el rol no
 * corresponde (por ejemplo, un estudiante pidiendo los reportes).
 */
public interface IPerformanceService {

    /** HU07.1. @return mis simulacros calificados, mi promedio y como cambio mi puntaje. */
    Performance.Progress myProgress();

    /** HU07.2. @return mi porcentaje de aciertos por competencia, con la mejor y la peor. */
    Performance.Grouped myCompetences();

    /** @return mi desglose por la dimension elegida. */
    Performance.Grouped myBreakdown(BreakdownDimension dimension);

    /** HU07.3. @return el resumen de cada estudiante. */
    List<Performance.StudentSummary> studentsReport();

    /** HU07.3. @return el detalle de un estudiante. */
    Performance.StudentReport studentReport(String login);

    /** HU07.3. @return todos los estudiantes juntos, por competencia. */
    Performance.CompetencesReport competencesReport();
}
