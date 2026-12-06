package com.unicauca.lisw2t2g08.auditoria.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.unicauca.lisw2t2g08.auditoria.application.port.out.IAccessRepository;
import com.unicauca.lisw2t2g08.auditoria.application.port.out.IAuditRepository;
import com.unicauca.lisw2t2g08.auditoria.adapter.out.persistence.SQLiteAccessRepository;
import com.unicauca.lisw2t2g08.auditoria.application.UserAuditService;
import com.unicauca.lisw2t2g08.auditoria.adapter.out.persistence.SQLiteAuditRepository;
import com.unicauca.lisw2t2g08.auditoria.adapter.in.security.TokenVerifier;
import com.unicauca.lisw2t2g08.auditoria.application.AuditService;

/** Ensamblaje de dependencias del servicio. */
@Configuration
public class AuditConfig {

    @Bean(destroyMethod = "close")
    public Connection connection(@Value("${auditoria.db.url}") String url) throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS audit_records(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "event_id TEXT NOT NULL UNIQUE," +
                    "question_id TEXT NOT NULL," +
                    "event_type TEXT NOT NULL," +
                    "previous_state TEXT," +
                    "new_state TEXT," +
                    "username TEXT NOT NULL," +
                    "occurred_at TEXT NOT NULL" +
                    ");");
            st.execute("CREATE INDEX IF NOT EXISTS idx_audit_question ON audit_records(question_id);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_audit_username ON audit_records(username);");
            st.execute("CREATE TABLE IF NOT EXISTS access_records(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "event_id TEXT NOT NULL UNIQUE," +
                    "username TEXT NOT NULL," +
                    "successful INTEGER NOT NULL," +
                    "reason TEXT," +
                    "occurred_at TEXT NOT NULL" +
                    ");");
            st.execute("CREATE INDEX IF NOT EXISTS idx_access_username ON access_records(username);");
        }
        return connection;
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public IAuditRepository auditRepository(Connection connection) {
        return new SQLiteAuditRepository(connection);
    }

    @Bean
    public IAccessRepository accessRepository(Connection connection) {
        return new SQLiteAccessRepository(connection);
    }

    @Bean
    public UserAuditService userAuditService(IAccessRepository accesses, IAuditRepository audits) {
        return new UserAuditService(accesses, audits);
    }

    @Bean
    public AuditService auditService(IAuditRepository repository) {
        return new AuditService(repository);
    }

    @Bean
    public TokenVerifier tokenVerifier(@Value("${auth.token.secret}") String secret, Clock clock) {
        return new TokenVerifier(secret, clock);
    }
}
