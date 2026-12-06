package com.unicauca.lisw2t2g08.auditoria.application;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.unicauca.lisw2t2g08.auditoria.application.port.in.LoginEventMessage;
import com.unicauca.lisw2t2g08.auditoria.application.port.out.IAccessRepository;
import com.unicauca.lisw2t2g08.auditoria.application.port.out.IAuditRepository;
import com.unicauca.lisw2t2g08.auditoria.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.auditoria.domain.AccessRecord;
import com.unicauca.lisw2t2g08.auditoria.domain.AuditRecord;
import com.unicauca.lisw2t2g08.auditoria.domain.ForbiddenOperationException;

/**
 * SCRUM-62: auditoría por usuario. Registra los intentos de inicio de sesión y entrega, a un
 * administrador, todo lo que dejó un usuario: sus accesos y las acciones que hizo sobre preguntas
 * (tomar, aprobar, rechazar...), que ya llegan como eventos del Banco con el login de quien actuó.
 */
public class UserAuditService {

    public static final String ADMIN_ROLE = "ADMINISTRADOR";

    private static final Logger log = LoggerFactory.getLogger(UserAuditService.class);

    /** Todo lo registrado de un usuario. */
    public record UserActivity(List<AccessRecord> accesses, List<AuditRecord> actions) {
    }

    private final IAccessRepository accesses;
    private final IAuditRepository audits;

    public UserAuditService(IAccessRepository accesses, IAuditRepository audits) {
        this.accesses = accesses;
        this.audits = audits;
    }

    /** Registra un intento de inicio de sesión; idempotente por identificador de evento. */
    public boolean recordLogin(LoginEventMessage message) {
        boolean saved = accesses.saveIfNew(new AccessRecord(message.eventId(), message.username(),
                message.successful(), message.reason(), message.occurredAt()));
        if (!saved) {
            log.info("Evento de acceso duplicado descartado: {}", message.eventId());
        }
        return saved;
    }

    /**
     * Rol: {@code ADMINISTRADOR}. Los intentos fallidos revelan qué usuarios existen y cuáles
     * reciben ataques de adivinación de contraseñas, por eso no los ve cualquier rol.
     *
     * @throws ForbiddenOperationException si quien consulta no es administrador.
     */
    public UserActivity activityOf(AuthenticatedUser requester, String login) {
        if (requester == null || !ADMIN_ROLE.equals(requester.role())) {
            throw new ForbiddenOperationException("Solo un administrador consulta la actividad de un usuario");
        }
        return new UserActivity(accesses.findByUsername(login), audits.findByUsername(login));
    }
}
