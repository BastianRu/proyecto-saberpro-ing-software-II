package com.unicauca.lisw2t2g08.simulacro.application;

import static com.unicauca.lisw2t2g08.simulacro.domain.GradedSimulacros.graded;
import static com.unicauca.lisw2t2g08.simulacro.domain.GradedSimulacros.inProgress;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.Breakdown;
import com.unicauca.lisw2t2g08.simulacro.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.simulacro.domain.GradedSimulacros;
import com.unicauca.lisw2t2g08.simulacro.domain.Performance;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroStatus;
import com.unicauca.lisw2t2g08.simulacro.domain.StudentPerformance;

/** Casos de uso de seguimiento: quién puede ver qué y que los reportes no modifiquen datos. */
class PerformanceServiceTest {

    private static final Instant DAY1 = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant DAY2 = Instant.parse("2026-12-02T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    private static final AuthenticatedUser ANA = new AuthenticatedUser("ana", "ESTUDIANTE", "t");
    private static final AuthenticatedUser BETO = new AuthenticatedUser("beto", "ESTUDIANTE", "t");
    private static final AuthenticatedUser DOCENTE = new AuthenticatedUser("profe", "DOCENTE", "t");
    private static final AuthenticatedUser ADMIN = new AuthenticatedUser("admin", "ADMINISTRADOR", "t");

    private FakeSimulacroRepository repository;
    private MutableClock clock;
    private PerformanceService service;

    @BeforeEach
    void setUp() {
        repository = new FakeSimulacroRepository();
        clock = new MutableClock(NOW);
        service = new PerformanceService(repository, clock, 2);
        // ana: a1 = 50 % (Lectura 1 de 2); a2 = 100 % (Lectura 1 de 1, Ciudadanas 2 de 2)
        //   -> Lectura 2 de 3 (66,7 %), Ciudadanas 2 de 2 (100 %), promedio 75
        // beto: b1 = 0 % (Lectura 0 de 2)
        repository.save(graded("a1", "ana", DAY1, "Lectura:2", "Lectura:0"));
        repository.save(graded("a2", "ana", DAY2, "Lectura:2", "Ciudadanas:2", "Ciudadanas:2"));
        repository.save(graded("b1", "beto", DAY1, "Lectura:0", "Lectura:0"));
    }

    // ---- estadísticas propias (HU07.1 y HU07.2)

    @Test
    void elEstudianteVeSoloLoSuyo() {
        Performance ana = service.myPerformance(ANA);
        Performance beto = service.myPerformance(BETO);

        assertEquals(2, ana.simulacros());
        assertEquals(75.0, ana.average()); // (50 + 100) / 2
        assertEquals(1, beto.simulacros());
        assertEquals(0.0, beto.average());
    }

    @Test
    void unEstudianteSinSimulacrosTieneUnDesempenoVacio() {
        Performance p = service.myPerformance(new AuthenticatedUser("nuevo", "ESTUDIANTE", "t"));

        assertEquals(0, p.simulacros());
        assertNull(p.average());
    }

    @Test
    void elMinimoConfiguradoLlegaAlCalculo() {
        // Con mínimo 2 se evalúan Lectura (3 respondidas) y Ciudadanas (2); con 3, Ciudadanas ya no
        assertTrue(service.myPerformance(ANA).competences().stream().allMatch(c -> c.evaluated()));

        Performance exigente = new PerformanceService(repository, clock, 3).myPerformance(ANA);

        assertEquals(3, exigente.minAnswered());
        // en orden alfabético: Ciudadanas, Lectura
        assertEquals(List.of(false, true), exigente.competences().stream().map(c -> c.evaluated()).toList());
    }

    @Test
    void soloUnEstudianteTieneEstadisticasPropias() {
        for (AuthenticatedUser user : List.of(DOCENTE, ADMIN,
                new AuthenticatedUser("x", "AUTOR_PREGUNTAS", "t"), new AuthenticatedUser("y", "REVISOR", "t"))) {
            assertThrows(ForbiddenOperationException.class, () -> service.myPerformance(user), user.role());
        }
    }

    @Test
    void unSimulacroVencidoSinAbrirYaCuentaPeroNoSeGuardaNada() {
        repository.save(inProgress("a3", "ana", DAY2, "Lectura:2", "Lectura:2")); // 100 % al vencer
        clock.set(DAY2.plus(GradedSimulacros.LIMIT).plusSeconds(1));

        Performance p = service.myPerformance(ANA);

        assertEquals(3, p.simulacros());
        assertEquals(SimulacroStatus.EN_CURSO, repository.saved.get("a3").status(),
                "un reporte no modifica los datos: el cierre se guarda al abrir el simulacro");
    }

    @Test
    void unSimulacroQueTodaviaCorreNoCuenta() {
        repository.save(inProgress("a3", "ana", NOW.minus(Duration.ofMinutes(5)), "Lectura:2"));

        assertEquals(2, service.myPerformance(ANA).simulacros());
    }

    // ---- reportes (HU07.3)

    @Test
    void docenteYAdministradorVenElResumenDeCadaEstudianteOrdenado() {
        for (AuthenticatedUser user : List.of(DOCENTE, ADMIN)) {
            List<StudentPerformance> report = service.studentsReport(user);

            assertEquals(List.of("ana", "beto"), report.stream().map(StudentPerformance::student).toList());
            assertEquals(75.0, report.get(0).performance().average());
            assertEquals(0.0, report.get(1).performance().average());
        }
    }

    @Test
    void elResumenIncluyeAlEstudianteQueSoloTieneSimulacrosEnCurso() {
        repository.save(inProgress("c1", "carla", NOW.minus(Duration.ofMinutes(5)), "Lectura:2"));

        StudentPerformance carla = service.studentsReport(DOCENTE).stream()
                .filter(s -> s.student().equals("carla")).findFirst().orElseThrow();

        assertEquals(0, carla.performance().simulacros());
        assertNull(carla.performance().average());
    }

    @Test
    void elDetalleDeUnEstudianteTraeSusCompetencias() {
        Performance p = service.studentReport(DOCENTE, "ana");

        assertEquals(2, p.simulacros());
        assertEquals(List.of("Ciudadanas", "Lectura"),
                p.competences().stream().map(c -> c.name()).toList());
        assertEquals("Ciudadanas", p.strongest().name()); // 100 % frente a 50 %
        assertEquals("Lectura", p.weakest().name());
    }

    @Test
    void elDetalleDeUnEstudianteSinSimulacrosEsVacio() {
        assertEquals(0, service.studentReport(ADMIN, "nadie").simulacros());
    }

    @Test
    void elReportePorCompetenciaAcumulaATodosLosEstudiantes() {
        Performance p = service.competencesReport(DOCENTE);

        assertEquals(3, p.simulacros());
        // Lectura: 5 presentadas y 2 acertadas (ana 2 de 3, beto 0 de 2); Ciudadanas: 2 de 2
        var lectura = p.competences().stream().filter(c -> c.name().equals("Lectura")).findFirst().orElseThrow();
        assertEquals(5, lectura.total());
        assertEquals(2, lectura.correct());
        assertEquals("Ciudadanas", p.strongest().name());
        assertEquals("Lectura", p.weakest().name());
    }

    @Test
    void unEstudianteNoPuedeVerReportesNiLosDeOtros() {
        assertThrows(ForbiddenOperationException.class, () -> service.studentsReport(ANA));
        assertThrows(ForbiddenOperationException.class, () -> service.studentReport(ANA, "beto"));
        assertThrows(ForbiddenOperationException.class, () -> service.studentReport(ANA, "ana"));
        assertThrows(ForbiddenOperationException.class, () -> service.competencesReport(ANA));
    }

    @Test
    void autoresYRevisoresNoVenResultadosDeEstudiantes() {
        for (String role : List.of("AUTOR_PREGUNTAS", "REVISOR")) {
            AuthenticatedUser user = new AuthenticatedUser("x", role, "t");

            assertThrows(ForbiddenOperationException.class, () -> service.studentsReport(user), role);
            assertThrows(ForbiddenOperationException.class, () -> service.studentReport(user, "ana"), role);
            assertThrows(ForbiddenOperationException.class, () -> service.competencesReport(user), role);
        }
    }

    @Test
    void elMinimoDeRespondidasDebeSerAlMenosUno() {
        assertThrows(IllegalArgumentException.class, () -> new PerformanceService(repository, clock, 0));
    }

    // ---- desglose por dimensión

    @Test
    void elEstudianteDesglosaSoloLoSuyoPorLaDimensionPedida() {
        Breakdown b = service.myBreakdown(ANA, BreakdownDimension.COMPETENCIA);

        assertEquals("competencia", b.dimension());
        assertEquals(List.of("Ciudadanas", "Lectura"), b.groups().stream().map(g -> g.name()).toList());
        // Lectura de ana: 2 de 3; la de beto (0 de 2) no se mezcla
        assertEquals(2, b.groups().get(1).correct());
        assertEquals(3, b.groups().get(1).total());
    }

    @Test
    void elDesgloseSeAplicaConLaMismaReglaDeMinimo() {
        Breakdown exigente = new PerformanceService(repository, clock, 3).myBreakdown(ANA, BreakdownDimension.TEMA);

        assertEquals(3, exigente.minAnswered());
    }

    @Test
    void soloUnEstudiantePuedeDesglosarYLaDimensionEsObligatoria() {
        assertThrows(ForbiddenOperationException.class, () -> service.myBreakdown(DOCENTE, BreakdownDimension.TEMA));
        assertThrows(IllegalArgumentException.class, () -> service.myBreakdown(ANA, null));
    }
}
