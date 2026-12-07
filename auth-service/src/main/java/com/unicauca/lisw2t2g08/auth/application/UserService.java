package com.unicauca.lisw2t2g08.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.unicauca.lisw2t2g08.auth.application.port.out.IAccessEventPublisher;
import com.unicauca.lisw2t2g08.auth.application.port.out.LoginEvent;
import com.unicauca.lisw2t2g08.auth.application.port.out.IIdentityProvider;
import com.unicauca.lisw2t2g08.auth.application.port.out.IUserRepository;
import com.unicauca.lisw2t2g08.auth.domain.AuthToken;
import com.unicauca.lisw2t2g08.auth.application.port.out.IPasswordHasher;
import com.unicauca.lisw2t2g08.auth.domain.PasswordPolicy;
import com.unicauca.lisw2t2g08.auth.domain.Role;
import com.unicauca.lisw2t2g08.auth.domain.User;
import com.unicauca.lisw2t2g08.auth.domain.UserStatus;
import com.unicauca.lisw2t2g08.auth.application.port.in.IUserService;


 // Implementación de la lógica de negocio de usuarios.


public class UserService implements IUserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final IUserRepository userRepository;
    private final IPasswordHasher passwordHasher;
    private final TokenSigner tokenSigner;
    private final IAccessEventPublisher events;
    private final IIdentityProvider identityProvider;
    private final Clock clock;

    public UserService(IUserRepository userRepository, IPasswordHasher passwordHasher, TokenSigner tokenSigner,
                       IAccessEventPublisher events, IIdentityProvider identityProvider, Clock clock) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.tokenSigner = tokenSigner;
        this.events = events;
        this.identityProvider = identityProvider;
        this.clock = clock;
    }

    @Override
    public User register(String login, String fullName, Role role, String rawPassword) {
        if (login != null && login.contains("|")) {
            throw new IllegalArgumentException("El login no puede contener el carácter '|'");
        }
        if (userRepository.existByLogin(login)) {
            throw new UserAlreadyExistsException("Ya existe un usuario con el login: " + login);
        }

        List<String> passwordErrors = PasswordPolicy.validate(rawPassword);
        if (!passwordErrors.isEmpty()) {
            throw new InvalidPasswordException(passwordErrors);
        }

        // Primero en Keycloak: si falla, el registro no deja un usuario que no pueda iniciar sesión.
        identityProvider.provision(login, fullName, role, rawPassword);

        String hashedPassword = passwordHasher.hash(rawPassword);
        User newUser = new User(login, fullName, role, UserStatus.ACTIVO, hashedPassword);
        return userRepository.save(newUser);
    }

    /**
     * Inicia sesión y deja constancia del intento, correcto o fallido (SCRUM-62). La respuesta al
     * cliente sigue siendo genérica para no revelar qué falló; el motivo exacto solo viaja en el
     * evento hacia Auditoría, que solo consultan los administradores.
     */
    @Override
    public AuthToken login(String login, String rawPassword) {
        AuthToken token;
        try {
            token = authenticate(login, rawPassword);
        } catch (LoginFailedException e) {
            publishSafely(login, false, e.reason());
            throw new AuthenticationException(e.getMessage());
        }
        publishSafely(login, true, null);
        return token;
    }

    /** Motivo interno de un fallo; no sale de este servicio salvo como dato del evento de auditoría. */
    private static final class LoginFailedException extends RuntimeException {
        private final String reason;

        LoginFailedException(String reason, String message) {
            super(message);
            this.reason = reason;
        }

        String reason() {
            return reason;
        }
    }

    private AuthToken authenticate(String login, String rawPassword) {
        Optional<User> maybeUser = userRepository.findByLogin(login);

        // Mensaje genérico para no revelar si el problema fue el login o la contraseña
        if (maybeUser.isEmpty()) {
            throw new LoginFailedException("USUARIO_INEXISTENTE", "Usuario o contraseña incorrectos");
        }

        User user = maybeUser.get();

        if (!user.isActive()) {
            throw new LoginFailedException("USUARIO_INACTIVO", "El usuario está inactivo");
        }

        if (!passwordHasher.matches(rawPassword, user.getHashedPassword())) {
            throw new LoginFailedException("CONTRASENA_INCORRECTA", "Usuario o contraseña incorrectos");
        }

        return tokenSigner.issue(user);
    }

    // Si el broker no responde, el inicio de sesión no puede fallar por eso: la auditoría es secundaria
    private void publishSafely(String login, boolean successful, String reason) {
        try {
            events.publish(new LoginEvent(UUID.randomUUID().toString(), login, successful, reason, Instant.now(clock)));
        } catch (RuntimeException e) {
            log.warn("No se pudo publicar el evento de inicio de sesión de '{}': {}", login, e.getMessage());
        }
    }

    @Override
    public List<User> listUsers() {
        return userRepository.findAll();
    }
}
