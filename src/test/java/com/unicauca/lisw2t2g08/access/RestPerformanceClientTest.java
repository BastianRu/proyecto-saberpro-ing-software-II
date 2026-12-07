package com.unicauca.lisw2t2g08.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.Performance;
import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.service.ServiceUnavailableException;

/** RestPerformanceClient contra un servidor falso que imita las estadisticas y reportes de simulacro-service. */
class RestPerformanceClientTest {

    private static final String COMPETENCES = """
            {"minAnswered":2,
             "competences":[
               {"competence":"Ciudadanas","total":2,"answered":2,"correct":2,"evaluated":true,"percentage":100.0},
               {"competence":"Lectura","total":3,"answered":3,"correct":2,"evaluated":true,"percentage":66.6},
               {"competence":"Ingles","total":1,"answered":1,"correct":0,"evaluated":false}],
             "strongest":{"competence":"Ciudadanas","total":2,"answered":2,"correct":2,"evaluated":true,"percentage":100.0},
             "weakest":{"competence":"Lectura","total":3,"answered":3,"correct":2,"evaluated":true,"percentage":66.6}}""";

    private FakeHttpService server;
    private CurrentSession session;
    private RestPerformanceClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new FakeHttpService();
        session = new CurrentSession();
        session.set(new Session("ana", Role.ESTUDIANTE, "tok.ana"));
        client = new RestPerformanceClient(server.url(), session);
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void misEstadisticasTraenCantidadPromedioYEvolucion() {
        server.reply("GET", "/estadisticas/mias", 200, """
                {"simulacros":2,"averagePercentage":75.0,"evolution":[
                  {"simulacroId":"S-1","submittedAt":"2026-12-01T10:00:00Z","percentage":50.0},
                  {"simulacroId":"S-2","submittedAt":"2026-12-02T10:00:00Z","percentage":100.0}]}""");

        Performance.Progress p = client.myProgress();

        assertEquals("Bearer tok.ana", server.last().authorization());
        assertEquals(2, p.simulacros());
        assertEquals(75.0, p.average());
        assertEquals(2, p.evolution().size());
        assertEquals(new Performance.ProgressPoint("S-2", Instant.parse("2026-12-02T10:00:00Z"), 100.0), p.evolution().get(1));
    }

    @Test
    void sinSimulacrosElPromedioEsNulo() {
        server.reply("GET", "/estadisticas/mias", 200, "{\"simulacros\":0,\"evolution\":[]}");

        Performance.Progress p = client.myProgress();

        assertEquals(0, p.simulacros());
        assertNull(p.average());
        assertTrue(p.evolution().isEmpty());
    }

    @Test
    void lasCompetenciasTraenLaMejorLaPeorYLasNoEvaluadasSinPorcentaje() {
        server.reply("GET", "/estadisticas/mias/competencias", 200, COMPETENCES);

        Performance.Grouped g = client.myCompetences();

        assertEquals("competencia", g.dimension());
        assertEquals(2, g.minAnswered());
        assertEquals(List.of("Ciudadanas", "Lectura", "Ingles"), g.groups().stream().map(Performance.Group::name).toList());
        assertEquals("Ciudadanas", g.strongest().name());
        assertEquals("Lectura", g.weakest().name());
        assertEquals(100.0, g.groups().get(0).percentage());
        Performance.Group notEvaluated = g.groups().get(2);
        assertFalse(notEvaluated.evaluated());
        assertNull(notEvaluated.percentage());
    }

    @Test
    void elDesglosePideLaDimensionPorSuCodigo() {
        server.reply("GET", "/estadisticas/mias/desglose?por=tema", 200, """
                {"dimension":"tema","minAnswered":2,"groups":[
                  {"name":"DDD","total":4,"answered":4,"correct":3,"evaluated":true,"percentage":75.0}]}""");

        Performance.Grouped g = client.myBreakdown(BreakdownDimension.TEMA);

        assertEquals("/estadisticas/mias/desglose?por=tema", server.last().pathAndQuery());
        assertEquals("tema", g.dimension());
        assertEquals("DDD", g.groups().get(0).name());
        assertNull(g.strongest());
        assertNull(g.weakest());
    }

    @Test
    void elReporteDeEstudiantesTraeUnResumenPorCadaUno() {
        server.reply("GET", "/reportes/estudiantes", 200, """
                [{"student":"ana","simulacros":2,"averagePercentage":75.0,
                  "strongest":{"competence":"Ciudadanas","total":2,"answered":2,"correct":2,"evaluated":true,"percentage":100.0}},
                 {"student":"nuevo","simulacros":0}]""");
        session.set(new Session("doc", Role.DOCENTE, "tok.doc"));

        List<Performance.StudentSummary> students = client.studentsReport();

        assertEquals("Bearer tok.doc", server.last().authorization());
        assertEquals(List.of("ana", "nuevo"), students.stream().map(Performance.StudentSummary::student).toList());
        assertEquals(75.0, students.get(0).average());
        assertEquals("Ciudadanas", students.get(0).strongest().name());
        assertNull(students.get(0).weakest());
        assertNull(students.get(1).average());
    }

    @Test
    void elDetalleDeUnEstudianteTraeProgresoYCompetencias() {
        server.reply("GET", "/reportes/estudiantes/ana", 200, "{\"student\":\"ana\",\"progress\":"
                + "{\"simulacros\":1,\"averagePercentage\":50.0,\"evolution\":[]},\"competences\":" + COMPETENCES + "}");

        Performance.StudentReport report = client.studentReport("ana");

        assertEquals("ana", report.student());
        assertEquals(50.0, report.progress().average());
        assertEquals("Lectura", report.competences().weakest().name());
    }

    @Test
    void elReportePorCompetenciaAcumulaATodos() {
        server.reply("GET", "/reportes/competencias", 200,
                "{\"simulacros\":3,\"averagePercentage\":58.3,\"competences\":" + COMPETENCES + "}");

        Performance.CompetencesReport report = client.competencesReport();

        assertEquals(3, report.simulacros());
        assertEquals(58.3, report.average());
        assertEquals(3, report.competences().groups().size());
    }

    @Test
    void unEstudianteNoVeLosReportesYElMensajeDelServicioLlega() {
        server.reply("GET", "/reportes/estudiantes", 403, "{\"message\":\"Solo docentes y administradores\"}");

        assertEquals("Solo docentes y administradores",
                assertThrows(IllegalStateException.class, client::studentsReport).getMessage());
    }

    @Test
    void conElServicioCaidoSeAvisa() {
        server.close();

        assertThrows(ServiceUnavailableException.class, client::myProgress);
    }

    @Test
    void sinSesionNoSeEnviaNingunaPeticion() {
        session.clear();

        assertThrows(IllegalStateException.class, client::myProgress);
        assertTrue(server.requests().isEmpty());
    }
}
