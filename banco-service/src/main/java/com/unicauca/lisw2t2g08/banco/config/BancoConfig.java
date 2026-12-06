package com.unicauca.lisw2t2g08.banco.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.Map;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.banco.adapter.out.persistence.SQLiteEventOutbox;
import com.unicauca.lisw2t2g08.banco.application.ReliableEventPublisher;
import com.unicauca.lisw2t2g08.banco.application.port.out.IEventOutbox;

import com.unicauca.lisw2t2g08.banco.application.port.out.IQuestionRepository;
import com.unicauca.lisw2t2g08.banco.adapter.out.persistence.QuestionSampleData;
import com.unicauca.lisw2t2g08.banco.adapter.out.persistence.SQLiteQuestionRepository;
import com.unicauca.lisw2t2g08.banco.application.port.out.IEventPublisher;
import com.unicauca.lisw2t2g08.banco.adapter.out.messaging.RabbitEventPublisher;
import com.unicauca.lisw2t2g08.banco.domain.pipeline.QuestionPipeline;
import com.unicauca.lisw2t2g08.banco.application.security.AdministratorTransitionStrategy;
import com.unicauca.lisw2t2g08.banco.application.security.AuthorTransitionStrategy;
import com.unicauca.lisw2t2g08.banco.application.security.ReviewerTransitionStrategy;
import com.unicauca.lisw2t2g08.banco.adapter.in.security.TokenVerifier;
import com.unicauca.lisw2t2g08.banco.application.security.TransitionAuthorizer;
import com.unicauca.lisw2t2g08.banco.application.port.in.IQuestionService;
import com.unicauca.lisw2t2g08.banco.application.QuestionService;

/** Ensamblaje de dependencias (lo que en el monolito hacía MainApp). */
@Configuration
@EnableScheduling
public class BancoConfig {

    @Bean(destroyMethod = "close")
    public Connection connection(@Value("${banco.db.url}") String url) throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        initializeSchema(connection);
        SQLiteEventOutbox.createSchema(connection);
        return connection;
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public IQuestionRepository questionRepository(Connection connection) {
        return new SQLiteQuestionRepository(connection);
    }

    // Opt-in: las preguntas de ejemplo no publican eventos (ver QuestionSampleData)
    @Bean
    public ApplicationRunner sampleDataLoader(IQuestionRepository repository,
                                              @Value("${banco.sample-data.enabled:false}") boolean enabled) {
        return args -> {
            if (enabled) {
                QuestionSampleData.loadIfEmpty(repository);
            }
        };
    }

    @Bean
    public QuestionPipeline questionPipeline() {
        return new QuestionPipeline();
    }

    @Bean
    public IEventOutbox eventOutbox(Connection connection, ObjectMapper mapper) {
        return new SQLiteEventOutbox(connection, mapper);
    }

    // Publicador con reenvío: es el único IEventPublisher del contexto; el real (RabbitMQ) queda dentro
    @Bean
    public ReliableEventPublisher eventPublisher(IEventOutbox outbox, RabbitTemplate rabbitTemplate) {
        return new ReliableEventPublisher(new RabbitEventPublisher(rabbitTemplate), outbox);
    }

    @Bean
    public TokenVerifier tokenVerifier(@Value("${auth.token.secret}") String secret, Clock clock) {
        return new TokenVerifier(secret, clock);
    }

    @Bean
    public TransitionAuthorizer transitionAuthorizer() {
        return new TransitionAuthorizer(Map.of(
                "AUTOR_PREGUNTAS", new AuthorTransitionStrategy(),
                "REVISOR", new ReviewerTransitionStrategy(),
                "ADMINISTRADOR", new AdministratorTransitionStrategy()));
    }

    @Bean
    public IQuestionService questionService(IQuestionRepository repository, QuestionPipeline pipeline,
                                            IEventPublisher events, Clock clock,
                                            TransitionAuthorizer authorizer) {
        return new QuestionService(repository, pipeline, events, clock, authorizer);
    }

    private static void initializeSchema(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS questions(" +
                    "id TEXT PRIMARY KEY," +
                    "name TEXT NOT NULL," +
                    "statement TEXT NOT NULL," +
                    "correct_index INTEGER NOT NULL," +
                    "state TEXT NOT NULL," +
                    "context TEXT NOT NULL DEFAULT ''," +
                    "justification TEXT NOT NULL DEFAULT ''," +
                    "bibliography TEXT NOT NULL DEFAULT ''," +
                    "competence TEXT NOT NULL DEFAULT ''," +
                    "topic TEXT NOT NULL DEFAULT ''," +
                    "subtopic TEXT NOT NULL DEFAULT ''," +
                    "difficulty TEXT NOT NULL DEFAULT ''" +
                    ");");
            st.execute("CREATE TABLE IF NOT EXISTS question_options(" +
                    "question_id TEXT NOT NULL REFERENCES questions(id)," +
                    "position INTEGER NOT NULL," +
                    "text TEXT NOT NULL," +
                    "PRIMARY KEY (question_id, position)" +
                    ");");
        }
    }
}
