package com.unicauca.lisw2t2g08.auditoria.adapter.in.rest;

import java.time.Instant;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.unicauca.lisw2t2g08.auditoria.adapter.in.security.BearerAuthFilter;
import com.unicauca.lisw2t2g08.auditoria.application.UserAuditService;
import com.unicauca.lisw2t2g08.auditoria.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.auditoria.domain.AccessRecord;

/** SCRUM-62: consulta de lo que registró un usuario (accesos y acciones sobre preguntas). Solo administradores. */
@RestController
public class UserAuditController {

    public record AccessEntry(String eventId, boolean successful, String reason, Instant occurredAt) {
        static AccessEntry of(AccessRecord r) {
            return new AccessEntry(r.eventId(), r.successful(), r.reason(), r.occurredAt());
        }
    }

    public record UserActivityView(String login, List<AccessEntry> accesses,
                                   List<AuditController.AuditEntry> actions) {
    }

    private final UserAuditService service;

    public UserAuditController(UserAuditService service) {
        this.service = service;
    }

    // Lista vacía (no 404) si no hay registros: el servicio no conoce la lista de usuarios
    @GetMapping("/auditoria/usuarios/{login}")
    public UserActivityView activity(@PathVariable String login,
                                     @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        UserAuditService.UserActivity activity = service.activityOf(user, login);
        return new UserActivityView(login,
                activity.accesses().stream().map(AccessEntry::of).toList(),
                activity.actions().stream().map(AuditController.AuditEntry::of).toList());
    }
}
