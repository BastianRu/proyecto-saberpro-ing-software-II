package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.unicauca.lisw2t2g08.simulacro.application.FakeQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.application.MutableClock;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.Questions;

/**
 * Contrato REST de historial (HU06.3), estadísticas (HU07.1, HU07.2) y reportes (HU07.3), con el
 * mínimo de respondidas en 2. Datos de cada prueba (min-answered = 2):
 * <ul>
 *   <li>ana: Lectura 3 de 4 (75 %) y Ciudadanas 0 de 2 (0 %) -> promedio 37,5.</li>
 *   <li>beto: Lectura 2 de 2 (100 %).</li>
 *   <li>carla: Lectura 1 de 4 con una sola respondida (25 %, no evaluable) y Ciudadanas 2 de 2 (100 %).</li>
 * </ul>
 */
@SpringBootTest(properties = {
        "simulacro.db.url=jdbc:sqlite::memory:",
        "auth.token.secret=" + TestTokens.SECRET,
        "simulacro.performance.min-answered=2"})
@AutoConfigureMockMvc
@Import(SimulacroControllerTest.TestBanco.class)
class PerformanceControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private FakeQuestionBankClient bank;
    @Autowired
    private Clock clock;
    @Autowired
    private Connection connection;

    private String anaFirst;

    @BeforeEach
    void seed() throws Exception {
        wipe(connection);
        MutableClock mutable = (MutableClock) clock;
        mutable.set(Instant.now());
        bank.published.clear();
        bank.published.addAll(pool("L", "Lectura", 8));
        bank.published.addAll(pool("C", "Ciudadanas", 8));
        bank.failWith = null;

        anaFirst = solve("ana", "Lectura", 4, 3, 1, 0);
        mutable.advance(Duration.ofMinutes(5));
        solve("ana", "Ciudadanas", 2, 0, 2, 0);
        mutable.advance(Duration.ofMinutes(5));
        solve("beto", "Lectura", 2, 2, 0, 0);
        mutable.advance(Duration.ofMinutes(5));
        solve("carla", "Lectura", 4, 1, 0, 3);
        solve("carla", "Ciudadanas", 2, 2, 0, 0);
    }

    static void wipe(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("DELETE FROM simulacro_questions");
            st.execute("DELETE FROM simulacros");
        }
    }

    private static List<ExamQuestion> pool(String prefix, String competence, int n) {
        List<ExamQuestion> questions = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            questions.add(Questions.question(prefix + "-" + i, competence, "Tema", DifficultyLevel.MEDIA));
        }
        return questions;
    }

    /**
     * Genera un simulacro de una competencia y lo resuelve y envía: las primeras {@code correct}
     * preguntas bien, las siguientes {@code wrong} mal y las últimas {@code unanswered} sin responder.
     *
     * @return el id del simulacro.
     */
    private String solve(String login, String competence, int quantity, int correct, int wrong, int unanswered)
            throws Exception {
        String auth = TestTokens.bearer(login, "ESTUDIANTE");
        String body = mvc.perform(post("/simulacros").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"competence\":\"" + competence + "\",\"quantity\":" + quantity + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        for (int i = 0; i < correct + wrong; i++) {
            String questionId = JsonPath.read(body, "$.questions[" + i + "].id");
            mvc.perform(put("/simulacros/" + id + "/respuestas/" + questionId).header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"option\":" + (i < correct ? 2 : 0) + "}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/simulacros/" + id + "/enviar").header("Authorization", auth)).andExpect(status().isOk());
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions as(String login, String role, String path)
            throws Exception {
        return mvc.perform(get(path).header("Authorization", TestTokens.bearer(login, role)));
    }

    // ---- HU06.3: historial

    @Test
    void elHistorialListaMisSimulacrosDelMasRecienteAlMasAntiguoConFechaFiltrosYPuntaje() throws Exception {
        as("ana", "ESTUDIANTE", "/simulacros")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].filter.competence").value("Ciudadanas"))
                .andExpect(jsonPath("$[0].score.correct").value(0))
                .andExpect(jsonPath("$[0].score.total").value(2))
                .andExpect(jsonPath("$[0].score.percentage").value(0.0))
                .andExpect(jsonPath("$[0].status").value("CALIFICADO"))
                .andExpect(jsonPath("$[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$[0].submittedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].quantity").value(2))
                .andExpect(jsonPath("$[1].id").value(anaFirst))
                .andExpect(jsonPath("$[1].filter.competence").value("Lectura"))
                .andExpect(jsonPath("$[1].score.percentage").value(75.0))
                // el historial es un listado: las preguntas están en el detalle
                .andExpect(jsonPath("$[0]", not(hasKey("questions"))));
    }

    @Test
    void elHistorialNoMuestraSimulacrosDeOtros() throws Exception {
        as("beto", "ESTUDIANTE", "/simulacros")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].filter.competence").value("Lectura"));
        as("nuevo", "ESTUDIANTE", "/simulacros")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void unSimulacroEnCursoSeListaSinPuntaje() throws Exception {
        mvc.perform(post("/simulacros").header("Authorization", TestTokens.bearer("dana", "ESTUDIANTE"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}")).andExpect(status().isCreated());

        as("dana", "ESTUDIANTE", "/simulacros")
                .andExpect(jsonPath("$[0].status").value("EN_CURSO"))
                .andExpect(jsonPath("$[0]", not(hasKey("score"))))
                .andExpect(jsonPath("$[0]", not(hasKey("submittedAt"))));
    }

    @Test
    void desdeElHistorialSeAbreElDetalle() throws Exception {
        as("ana", "ESTUDIANTE", "/simulacros/" + anaFirst)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(4))
                .andExpect(jsonPath("$.score.correct").value(3))
                .andExpect(jsonPath("$.questions[0].correctOption").value(2));
    }

    // ---- HU07.1: estadísticas

    @Test
    void misEstadisticasMuestranCantidadPromedioYEvolucion() throws Exception {
        as("ana", "ESTUDIANTE", "/estadisticas/mias")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacros").value(2))
                .andExpect(jsonPath("$.averagePercentage").value(37.5))
                .andExpect(jsonPath("$.evolution.length()").value(2))
                .andExpect(jsonPath("$.evolution[0].percentage").value(75.0)) // el más antiguo primero
                .andExpect(jsonPath("$.evolution[1].percentage").value(0.0))
                .andExpect(jsonPath("$.evolution[0].simulacroId").value(anaFirst))
                .andExpect(jsonPath("$.evolution[0].submittedAt").isNotEmpty());
    }

    @Test
    void sinSimulacrosCalificadosNoHayPromedio() throws Exception {
        as("nuevo", "ESTUDIANTE", "/estadisticas/mias")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacros").value(0))
                .andExpect(jsonPath("$", not(hasKey("averagePercentage"))))
                .andExpect(jsonPath("$.evolution.length()").value(0));
    }

    // ---- HU07.2: fortalezas y debilidades

    @Test
    void misCompetenciasMuestranElPorcentajeYDestacanLaMejorYLaPeor() throws Exception {
        as("ana", "ESTUDIANTE", "/estadisticas/mias/competencias")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minAnswered").value(2))
                .andExpect(jsonPath("$.competences.length()").value(2))
                .andExpect(jsonPath("$.competences[0].competence").value("Ciudadanas"))
                .andExpect(jsonPath("$.competences[0].percentage").value(0.0))
                .andExpect(jsonPath("$.competences[1].competence").value("Lectura"))
                .andExpect(jsonPath("$.competences[1].percentage").value(75.0))
                .andExpect(jsonPath("$.competences[1].total").value(4))
                .andExpect(jsonPath("$.competences[1].answered").value(4))
                .andExpect(jsonPath("$.competences[1].correct").value(3))
                .andExpect(jsonPath("$.strongest.competence").value("Lectura"))
                .andExpect(jsonPath("$.weakest.competence").value("Ciudadanas"));
    }

    @Test
    void unaCompetenciaConPocasRespondidasNoSeEvaluaNiMuestraPorcentaje() throws Exception {
        as("carla", "ESTUDIANTE", "/estadisticas/mias/competencias")
                .andExpect(jsonPath("$.competences[1].competence").value("Lectura"))
                .andExpect(jsonPath("$.competences[1].evaluated").value(false))
                .andExpect(jsonPath("$.competences[1].answered").value(1))
                .andExpect(jsonPath("$.competences[1]", not(hasKey("percentage"))))
                .andExpect(jsonPath("$.competences[0].evaluated").value(true))
                .andExpect(jsonPath("$.competences[0].percentage").value(100.0))
                // una sola competencia evaluada: no hay mejor ni peor
                .andExpect(jsonPath("$", not(hasKey("strongest"))))
                .andExpect(jsonPath("$", not(hasKey("weakest"))));
    }

    // ---- HU07.3: reportes

    @Test
    void elDocenteVeElResumenDeCadaEstudiante() throws Exception {
        as("profe", "DOCENTE", "/reportes/estudiantes")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].student").value("ana"))
                .andExpect(jsonPath("$[0].simulacros").value(2))
                .andExpect(jsonPath("$[0].averagePercentage").value(37.5))
                .andExpect(jsonPath("$[0].strongest.competence").value("Lectura"))
                .andExpect(jsonPath("$[0].weakest.competence").value("Ciudadanas"))
                .andExpect(jsonPath("$[1].student").value("beto"))
                .andExpect(jsonPath("$[1].averagePercentage").value(100.0))
                .andExpect(jsonPath("$[1]", not(hasKey("strongest"))))
                .andExpect(jsonPath("$[2].student").value("carla"));
    }

    @Test
    void elAdministradorVeElDetalleDeUnEstudiantePorCompetencia() throws Exception {
        as("admin", "ADMINISTRADOR", "/reportes/estudiantes/ana")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student").value("ana"))
                .andExpect(jsonPath("$.progress.simulacros").value(2))
                .andExpect(jsonPath("$.progress.averagePercentage").value(37.5))
                .andExpect(jsonPath("$.progress.evolution.length()").value(2))
                .andExpect(jsonPath("$.competences.strongest.competence").value("Lectura"))
                .andExpect(jsonPath("$.competences.weakest.competence").value("Ciudadanas"))
                .andExpect(jsonPath("$.competences.competences.length()").value(2));
    }

    @Test
    void elDetalleDeUnEstudianteSinSimulacrosVieneVacio() throws Exception {
        as("profe", "DOCENTE", "/reportes/estudiantes/fantasma")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progress.simulacros").value(0))
                .andExpect(jsonPath("$.competences.competences.length()").value(0));
    }

    @Test
    void elReportePorCompetenciaAcumulaATodosLosEstudiantes() throws Exception {
        // Lectura: 10 presentadas, 7 respondidas, 6 acertadas (60 %). Ciudadanas: 4 de 4 respondidas, 2 acertadas (50 %)
        as("profe", "DOCENTE", "/reportes/competencias")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacros").value(5))
                .andExpect(jsonPath("$.averagePercentage").value(60.0))
                .andExpect(jsonPath("$.competences.competences[1].competence").value("Lectura"))
                .andExpect(jsonPath("$.competences.competences[1].total").value(10))
                .andExpect(jsonPath("$.competences.competences[1].percentage").value(60.0))
                .andExpect(jsonPath("$.competences.competences[0].competence").value("Ciudadanas"))
                .andExpect(jsonPath("$.competences.competences[0].percentage").value(50.0))
                .andExpect(jsonPath("$.competences.strongest.competence").value("Lectura"))
                .andExpect(jsonPath("$.competences.weakest.competence").value("Ciudadanas"));
    }

    // ---- desglose por dimensión (Template Method)

    @Test
    void elDesglosePorCompetenciaCoincideConLaVistaDeCompetencias() throws Exception {
        as("ana", "ESTUDIANTE", "/estadisticas/mias/desglose?por=competencia")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dimension").value("competencia"))
                .andExpect(jsonPath("$.minAnswered").value(2))
                .andExpect(jsonPath("$.groups.length()").value(2))
                .andExpect(jsonPath("$.groups[0].name").value("Ciudadanas"))
                .andExpect(jsonPath("$.groups[0].percentage").value(0.0))
                .andExpect(jsonPath("$.groups[1].name").value("Lectura"))
                .andExpect(jsonPath("$.groups[1].percentage").value(75.0))
                .andExpect(jsonPath("$.strongest.name").value("Lectura"))
                .andExpect(jsonPath("$.weakest.name").value("Ciudadanas"));
    }

    @Test
    void elDesglosePorTemaYPorDificultadUsaLasMismasReglas() throws Exception {
        // Todas las preguntas de prueba tienen el tema «Tema» y dificultad MEDIA: un solo grupo en cada caso
        as("ana", "ESTUDIANTE", "/estadisticas/mias/desglose?por=tema")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dimension").value("tema"))
                .andExpect(jsonPath("$.groups.length()").value(1))
                .andExpect(jsonPath("$.groups[0].name").value("Tema"))
                .andExpect(jsonPath("$.groups[0].total").value(6))
                .andExpect(jsonPath("$.groups[0].correct").value(3))
                .andExpect(jsonPath("$", not(hasKey("strongest"))));
        as("ana", "ESTUDIANTE", "/estadisticas/mias/desglose?por=DIFICULTAD")
                .andExpect(jsonPath("$.dimension").value("dificultad"))
                .andExpect(jsonPath("$.groups[0].name").value("MEDIA"));
    }

    @Test
    void unaDimensionInvalidaOAusenteEs400() throws Exception {
        as("ana", "ESTUDIANTE", "/estadisticas/mias/desglose?por=color").andExpect(status().isBadRequest());
        as("ana", "ESTUDIANTE", "/estadisticas/mias/desglose").andExpect(status().isBadRequest());
    }
}
