package com.unicauca.lisw2t2g08.simulacro.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.unicauca.lisw2t2g08.simulacro.application.port.in.IPerformanceService;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.Breakdown;
import com.unicauca.lisw2t2g08.simulacro.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.simulacro.domain.Performance;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.StudentPerformance;

/**
 * Casos de uso de seguimiento. Comprueba el rol, carga los simulacros que correspondan y delega el
 * cálculo en {@link Performance}, que vive en el dominio.
 *
 * <p>Es de solo lectura: los simulacros vencidos sin enviar se cierran en memoria, con la hora del
 * vencimiento, para que cuenten; no se guarda nada. Así un reporte nunca modifica datos ni compite
 * con un estudiante que está resolviendo, y el resultado es el mismo que tendrá el simulacro
 * cuando alguien lo abra y quede guardado.
 */
public class PerformanceService implements IPerformanceService {

    static final String STUDENT_ROLE = "ESTUDIANTE";
    /** Roles que ven resultados de otras personas. */
    static final Set<String> REPORT_ROLES = Set.of("DOCENTE", "ADMINISTRADOR");

    private final ISimulacroRepository repository;
    private final Clock clock;
    private final int minAnswered;

    /**
     * @param minAnswered mínimo de preguntas respondidas de una competencia para evaluarla.
     */
    public PerformanceService(ISimulacroRepository repository, Clock clock, int minAnswered) {
        if (minAnswered < 1) {
            throw new IllegalArgumentException("El mínimo de preguntas respondidas debe ser al menos 1");
        }
        this.repository = repository;
        this.clock = clock;
        this.minAnswered = minAnswered;
    }

    @Override
    public Performance myPerformance(AuthenticatedUser user) {
        if (!STUDENT_ROLE.equals(user.role())) {
            throw new ForbiddenOperationException(
                    "Solo un estudiante tiene estadísticas propias; el rol " + user.role() + " no puede");
        }
        return Performance.of(settled(repository.findByStudent(user.login())), minAnswered);
    }

    @Override
    public Breakdown myBreakdown(AuthenticatedUser user, BreakdownDimension dimension) {
        if (!STUDENT_ROLE.equals(user.role())) {
            throw new ForbiddenOperationException(
                    "Solo un estudiante tiene estadísticas propias; el rol " + user.role() + " no puede");
        }
        if (dimension == null) {
            throw new IllegalArgumentException("Falta la dimensión del desglose");
        }
        return dimension.create().breakdown(settled(repository.findByStudent(user.login())), minAnswered);
    }

    @Override
    public List<StudentPerformance> studentsReport(AuthenticatedUser user) {
        requireReportRole(user);
        Map<String, List<Simulacro>> byStudent = settled(repository.findAll()).stream()
                .collect(Collectors.groupingBy(Simulacro::studentLogin, TreeMap::new, Collectors.toList()));
        // El TreeMap ya ordena por login
        return byStudent.entrySet().stream()
                .map(e -> new StudentPerformance(e.getKey(), Performance.of(e.getValue(), minAnswered)))
                .toList();
    }

    @Override
    public Performance studentReport(AuthenticatedUser user, String studentLogin) {
        requireReportRole(user);
        return Performance.of(settled(repository.findByStudent(studentLogin)), minAnswered);
    }

    @Override
    public Performance competencesReport(AuthenticatedUser user) {
        requireReportRole(user);
        return Performance.of(settled(repository.findAll()), minAnswered);
    }

    private static void requireReportRole(AuthenticatedUser user) {
        if (!REPORT_ROLES.contains(user.role())) {
            throw new ForbiddenOperationException(
                    "Solo docentes y administradores consultan reportes; el rol " + user.role() + " no puede");
        }
    }

    // Cierra en memoria los vencidos: son copias recién leídas, nadie más las comparte
    private List<Simulacro> settled(List<Simulacro> simulacros) {
        Instant now = clock.instant();
        simulacros.forEach(s -> s.closeIfExpired(now));
        return simulacros;
    }
}
