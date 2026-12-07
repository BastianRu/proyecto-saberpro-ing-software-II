package com.unicauca.lisw2t2g08.service;

/**
 * Los servicios remotos que usan las ventanas del cliente, agrupados para no repetirlos en cada
 * constructor. Cada uno es una abstraccion: las ventanas no saben que detras hay HTTP.
 *
 * @param reviews     revision por pares.
 * @param simulacros  simulacros del estudiante.
 * @param performance estadisticas y reportes.
 * @param reviewers   directorio de revisores para asignar.
 */
public record ClientServices(IReviewService reviews, ISimulacroService simulacros,
                             IPerformanceService performance, IReviewerDirectory reviewers) { }
