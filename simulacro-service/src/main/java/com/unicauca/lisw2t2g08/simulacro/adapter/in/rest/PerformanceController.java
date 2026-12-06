package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import java.time.Instant;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.unicauca.lisw2t2g08.simulacro.adapter.in.security.BearerAuthFilter;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.IPerformanceService;
import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.Breakdown;
import com.unicauca.lisw2t2g08.simulacro.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.simulacro.domain.GroupPerformance;
import com.unicauca.lisw2t2g08.simulacro.domain.Performance;
import com.unicauca.lisw2t2g08.simulacro.domain.ProgressPoint;
import com.unicauca.lisw2t2g08.simulacro.domain.StudentPerformance;

/**
 * Punto de entrada REST del seguimiento: estadísticas del estudiante (HU07.1, HU07.2) y reportes de
 * docentes y administradores (HU07.3). Solo traduce HTTP a {@link IPerformanceService}.
 */
@RestController
public class PerformanceController {

    /** Un punto de la evolución del puntaje. */
    public record ProgressPointView(String simulacroId, Instant submittedAt, double percentage) {
        static ProgressPointView of(ProgressPoint p) {
            return new ProgressPointView(p.simulacroId(), p.submittedAt(), p.percentage());
        }
    }

    /** Cantidad de simulacros calificados, promedio (ausente si no hay) y evolución cronológica. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ProgressView(int simulacros, Double averagePercentage, List<ProgressPointView> evolution) {
        static ProgressView of(Performance p) {
            return new ProgressView(p.simulacros(), p.average(),
                    p.evolution().stream().map(ProgressPointView::of).toList());
        }
    }

    /** Una competencia; si no alcanzó el mínimo de respondidas, {@code percentage} se omite. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CompetenceView(String competence, int total, int answered, int correct, boolean evaluated,
                                 Double percentage) {
        static CompetenceView of(GroupPerformance c) {
            return new CompetenceView(c.name(), c.total(), c.answered(), c.correct(), c.evaluated(),
                    c.evaluated() ? c.percentage() : null);
        }
    }

    /** Desempeño por competencia, con la mejor y la peor destacadas cuando hay con qué contrastar. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CompetencesView(int minAnswered, List<CompetenceView> competences, CompetenceView strongest,
                                  CompetenceView weakest) {
        static CompetencesView of(Performance p) {
            return new CompetencesView(p.minAnswered(), p.competences().stream().map(CompetenceView::of).toList(),
                    p.strongest() == null ? null : CompetenceView.of(p.strongest()),
                    p.weakest() == null ? null : CompetenceView.of(p.weakest()));
        }
    }

    /** Un grupo del desglose (competencia, tema o dificultad); sin porcentaje si no alcanzó el mínimo. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GroupView(String name, int total, int answered, int correct, boolean evaluated, Double percentage) {
        static GroupView of(GroupPerformance g) {
            return new GroupView(g.name(), g.total(), g.answered(), g.correct(), g.evaluated(),
                    g.evaluated() ? g.percentage() : null);
        }
    }

    /** Desglose por una dimensión elegida: {@code dimension} dice cuál. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BreakdownView(String dimension, int minAnswered, List<GroupView> groups, GroupView strongest,
                                GroupView weakest) {
        static BreakdownView of(Breakdown b) {
            return new BreakdownView(b.dimension(), b.minAnswered(), b.groups().stream().map(GroupView::of).toList(),
                    b.strongest() == null ? null : GroupView.of(b.strongest()),
                    b.weakest() == null ? null : GroupView.of(b.weakest()));
        }
    }

    /** Fila de la lista de estudiantes: lo justo para comparar. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record StudentSummaryView(String student, int simulacros, Double averagePercentage,
                                     CompetenceView strongest, CompetenceView weakest) {
        static StudentSummaryView of(StudentPerformance s) {
            Performance p = s.performance();
            return new StudentSummaryView(s.student(), p.simulacros(), p.average(),
                    p.strongest() == null ? null : CompetenceView.of(p.strongest()),
                    p.weakest() == null ? null : CompetenceView.of(p.weakest()));
        }
    }

    /** Detalle de un estudiante: progreso y competencias. */
    public record StudentReportView(String student, ProgressView progress, CompetencesView competences) { }

    /** Reporte por competencia con los simulacros de todos los estudiantes. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CompetencesReportView(int simulacros, Double averagePercentage, CompetencesView competences) { }

    private final IPerformanceService service;

    public PerformanceController(IPerformanceService service) {
        this.service = service;
    }

    /** HU07.1: cuántos simulacros llevo, mi promedio y cómo ha cambiado mi puntaje. */
    @GetMapping("/estadisticas/mias")
    public ProgressView myProgress(@RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return ProgressView.of(service.myPerformance(user));
    }

    /** HU07.2: porcentaje de aciertos por competencia, con la mejor y la peor. */
    @GetMapping("/estadisticas/mias/competencias")
    public CompetencesView myCompetences(@RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return CompetencesView.of(service.myPerformance(user));
    }

    /** Desglose propio por {@code por} = competencia, tema o dificultad (400 si es otra cosa). */
    @GetMapping("/estadisticas/mias/desglose")
    public BreakdownView myBreakdown(@RequestParam(name = "por", required = false) String dimension,
                                     @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return BreakdownView.of(service.myBreakdown(user, BreakdownDimension.parse(dimension)));
    }

    /** HU07.3: resumen de cada estudiante. */
    @GetMapping("/reportes/estudiantes")
    public List<StudentSummaryView> students(@RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return service.studentsReport(user).stream().map(StudentSummaryView::of).toList();
    }

    /** HU07.3: detalle de un estudiante, por competencia. */
    @GetMapping("/reportes/estudiantes/{login}")
    public StudentReportView student(@PathVariable String login,
                                     @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        Performance performance = service.studentReport(user, login);
        return new StudentReportView(login, ProgressView.of(performance), CompetencesView.of(performance));
    }

    /** HU07.3: desempeño por competencia de todos los estudiantes juntos. */
    @GetMapping("/reportes/competencias")
    public CompetencesReportView competences(@RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        Performance performance = service.competencesReport(user);
        return new CompetencesReportView(performance.simulacros(), performance.average(),
                CompetencesView.of(performance));
    }
}
