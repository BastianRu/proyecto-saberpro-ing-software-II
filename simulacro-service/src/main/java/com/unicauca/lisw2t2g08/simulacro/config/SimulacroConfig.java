package com.unicauca.lisw2t2g08.simulacro.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.util.Random;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.unicauca.lisw2t2g08.simulacro.adapter.in.security.TokenVerifier;
import com.unicauca.lisw2t2g08.simulacro.adapter.out.client.RestQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.adapter.out.persistence.SQLiteSimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.application.PerformanceService;
import com.unicauca.lisw2t2g08.simulacro.application.SimulacroService;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.IPerformanceService;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.ISimulacroService;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.IQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;

/**
 * Raíz de composición: el único lugar que conoce las clases concretas de ambos lados del
 * hexágono (adaptadores y casos de uso) y las conecta.
 */
@Configuration
public class SimulacroConfig {

    @Bean(destroyMethod = "close")
    public Connection connection(@Value("${simulacro.db.url}") String url) throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS simulacros(" +
                    "id TEXT PRIMARY KEY," +
                    "student_login TEXT NOT NULL," +
                    "competence TEXT," +
                    "topic TEXT," +
                    "difficulty TEXT," +
                    "time_limit_seconds INTEGER NOT NULL," +
                    "created_at TEXT NOT NULL," +
                    "status TEXT NOT NULL," +
                    "submitted_at TEXT" +
                    ");");
            st.execute("CREATE INDEX IF NOT EXISTS idx_simulacros_student ON simulacros(student_login, created_at);");
            // Copia de cada pregunta (snapshot): el simulacro conserva su clave aunque el Banco cambie
            st.execute("CREATE TABLE IF NOT EXISTS simulacro_questions(" +
                    "simulacro_id TEXT NOT NULL REFERENCES simulacros(id)," +
                    "position INTEGER NOT NULL," +
                    "question_id TEXT NOT NULL," +
                    "name TEXT NOT NULL," +
                    "context TEXT NOT NULL," +
                    "statement TEXT NOT NULL," +
                    "options TEXT NOT NULL," +
                    "correct_index INTEGER NOT NULL," +
                    "competence TEXT NOT NULL," +
                    "topic TEXT NOT NULL," +
                    "difficulty TEXT," +
                    "selected_index INTEGER," +
                    "PRIMARY KEY (simulacro_id, position)" +
                    ");");
        }
        return connection;
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public Random random() {
        return new Random(); // java.util.Random es seguro entre hilos
    }

    @Bean
    public ISimulacroRepository simulacroRepository(Connection connection) {
        return new SQLiteSimulacroRepository(connection);
    }

    @Bean
    public IQuestionBankClient questionBankClient(@Value("${simulacro.banco.url}") String url) {
        return new RestQuestionBankClient(url);
    }

    @Bean
    public ISimulacroService simulacroService(IQuestionBankClient questionBank, ISimulacroRepository repository,
                                              Clock clock, Random random,
                                              @Value("${simulacro.time-limit-minutes}") long timeLimitMinutes) {
        return new SimulacroService(questionBank, repository, clock, random, Duration.ofMinutes(timeLimitMinutes));
    }

    @Bean
    public IPerformanceService performanceService(ISimulacroRepository repository, Clock clock,
                                                  @Value("${simulacro.performance.min-answered}") int minAnswered) {
        return new PerformanceService(repository, clock, minAnswered);
    }

    @Bean
    public TokenVerifier tokenVerifier(@Value("${auth.token.secret}") String secret, Clock clock) {
        return new TokenVerifier(secret, clock);
    }
}
