package com.unicauca.lisw2t2g08.auth.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.unicauca.lisw2t2g08.auth.adapter.out.messaging.RabbitAccessEventPublisher;
import com.unicauca.lisw2t2g08.auth.adapter.out.security.Argon2PasswordHasher;
import com.unicauca.lisw2t2g08.auth.adapter.out.identity.KeycloakIdentityProvider;
import com.unicauca.lisw2t2g08.auth.application.port.out.IAccessEventPublisher;
import com.unicauca.lisw2t2g08.auth.application.port.out.IIdentityProvider;
import com.unicauca.lisw2t2g08.auth.application.port.out.IUserRepository;
import com.unicauca.lisw2t2g08.auth.adapter.out.persistence.SQLiteUserRepository;
import com.unicauca.lisw2t2g08.auth.application.port.out.IPasswordHasher;
import com.unicauca.lisw2t2g08.auth.application.port.in.IUserService;
import com.unicauca.lisw2t2g08.auth.application.TokenSigner;
import com.unicauca.lisw2t2g08.auth.application.UserService;

// Ensamblaje de dependencias (lo que en el monolito hacia MainApp)

@Configuration
public class AuthConfig {

    @Bean(destroyMethod = "close")
    public Connection connection(@Value("${auth.db.url}") String url) throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        initializeSchema(connection);
        return connection;
    }

    @Bean
    public IUserRepository userRepository(Connection connection) {
        return new SQLiteUserRepository(connection);
    }

    @Bean
    public IPasswordHasher passwordHasher() {
        return new Argon2PasswordHasher();
    }

    @Bean
    public TokenSigner tokenSigner(@Value("${auth.token.secret}") String secret,
                                   @Value("${auth.token.ttl-minutes}") long ttlMinutes) {
        // UTC: el vencimiento viaja sin zona y los demas servicios lo verifican contra UTC
        return new TokenSigner(secret, Duration.ofMinutes(ttlMinutes), Clock.systemUTC());
    }

    @Bean
    public IAccessEventPublisher accessEventPublisher(RabbitTemplate rabbitTemplate) {
        return new RabbitAccessEventPublisher(rabbitTemplate);
    }

    @Bean
    public IIdentityProvider identityProvider(@Value("${auth.keycloak.url:}") String url,
                                              @Value("${auth.keycloak.realm}") String realm,
                                              @Value("${auth.keycloak.client-id}") String clientId,
                                              @Value("${auth.keycloak.client-secret:}") String clientSecret) {
        if (url.isBlank()) {
            // Sin Keycloak configurado (pruebas o ejecución local con Maven) el registro solo usa auth.db
            return (login, fullName, role, password) -> { };
        }
        if (clientSecret.isBlank()) {
            throw new IllegalStateException("Falta KEYCLOAK_AUTH_CLIENT_SECRET: Keycloak lo exige para aprovisionar usuarios");
        }
        return new KeycloakIdentityProvider(url, realm, clientId, clientSecret);
    }

    @Bean
    public IUserService userService(IUserRepository repository, IPasswordHasher hasher, TokenSigner signer,
                                    IAccessEventPublisher events, IIdentityProvider identityProvider) {
        return new UserService(repository, hasher, signer, events, identityProvider, Clock.systemUTC());
    }

    private static void initializeSchema(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS users(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "login TEXT NOT NULL UNIQUE," +
                    "full_name TEXT NOT NULL," +
                    "role TEXT NOT NULL," +
                    "status TEXT NOT NULL," +
                    "hashed_password TEXT NOT NULL" +
                    ");");
        }
    }
}
