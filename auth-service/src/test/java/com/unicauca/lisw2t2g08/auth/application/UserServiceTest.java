package com.unicauca.lisw2t2g08.auth.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.auth.application.port.out.IIdentityProvider;
import com.unicauca.lisw2t2g08.auth.application.port.out.IUserRepository;
import com.unicauca.lisw2t2g08.auth.application.port.out.LoginEvent;
import com.unicauca.lisw2t2g08.auth.domain.AuthToken;
import com.unicauca.lisw2t2g08.auth.application.port.out.IPasswordHasher;
import com.unicauca.lisw2t2g08.auth.domain.Role;
import com.unicauca.lisw2t2g08.auth.domain.User;
import com.unicauca.lisw2t2g08.auth.domain.UserStatus;

class UserServiceTest {

    private static final class RecordingIdentityProvider implements IIdentityProvider {
        final List<String> provisioned = new java.util.ArrayList<>();
        RuntimeException failWith;

        @Override
        public void provision(String login, String fullName, Role role, String rawPassword) {
            if (failWith != null) {
                throw failWith;
            }
            provisioned.add(login + "|" + role + "|" + rawPassword);
        }
    }

    private IUserRepository repository;
    private TokenSigner signer;
    private UserService service;
    private RecordingAccessEventPublisher events;
    private RecordingIdentityProvider identityProvider;

    @BeforeEach
    void setUp() {
        repository = new FakeUserRepository();
        IPasswordHasher hasher = new IPasswordHasher() {
            public String hash(String p) { return "h:" + p; }
            public boolean matches(String p, String h) { return ("h:" + p).equals(h); }
        };
        Clock clock = Clock.fixed(Instant.parse("2026-10-31T10:00:00Z"), ZoneOffset.UTC);
        signer = new TokenSigner("secreto-de-prueba-123456", Duration.ofMinutes(30), clock);
        events = new RecordingAccessEventPublisher();
        identityProvider = new RecordingIdentityProvider();
        service = new UserService(repository, hasher, signer, events, identityProvider, clock);
    }

    @Test
    void registraUsuarioValidoComoActivoYSinGuardarLaClaveEnClaro() {
        User user = service.register("jperez", "Juan Pérez", Role.DOCENTE, "Clave123!");

        assertEquals(UserStatus.ACTIVO, user.getStatus());
        assertNotEquals("Clave123!", user.getHashedPassword());
    }

    @Test
    void registraTambienEnElProveedorDeIdentidadConRolYContrasena() {
        service.register("jperez", "Juan Pérez", Role.DOCENTE, "Clave123!");

        assertEquals(List.of("jperez|DOCENTE|Clave123!"), identityProvider.provisioned);
    }

    @Test
    void siElProveedorDeIdentidadFallaNoGuardaElUsuario() {
        identityProvider.failWith = new IdentityProviderException("Keycloak caído");

        assertThrows(IdentityProviderException.class,
                () -> service.register("jperez", "Juan Pérez", Role.DOCENTE, "Clave123!"));
        assertFalse(repository.existByLogin("jperez"));
    }

    @Test
    void rechazaLoginDuplicado() {
        service.register("jperez", "Juan Pérez", Role.DOCENTE, "Clave123!");
        assertThrows(UserAlreadyExistsException.class,
                () -> service.register("jperez", "Otro", Role.REVISOR, "Clave123!"));
    }

    @Test
    void rechazaContrasenaQueIncumplePolitica() {
        InvalidPasswordException e = assertThrows(InvalidPasswordException.class,
                () -> service.register("jperez", "Juan", Role.DOCENTE, "abc"));
        assertTrue(e.getErrors().size() > 1);
    }

    @Test
    void rechazaLoginConSeparadorDelToken() {
        assertThrows(IllegalArgumentException.class,
                () -> service.register("a|b", "Juan", Role.DOCENTE, "Clave123!"));
    }

    @Test
    void loginCorrectoEmiteTokenConRolYSujeto() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");

        AuthToken token = service.login("jperez", "Clave123!");

        assertEquals("jperez", token.getSubject());
        assertEquals(Role.REVISOR, token.getRole());
        Optional<AuthToken> verified = signer.verify(signer.compact(token));
        assertTrue(verified.isPresent());
    }

    @Test
    void loginFallaConClaveIncorrecta() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");
        assertThrows(AuthenticationException.class, () -> service.login("jperez", "Otra123!"));
    }

    @Test
    void loginFallaConUsuarioInexistenteConElMismoMensaje() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");
        AuthenticationException noUser = assertThrows(AuthenticationException.class,
                () -> service.login("nadie", "Clave123!"));
        AuthenticationException badPass = assertThrows(AuthenticationException.class,
                () -> service.login("jperez", "Otra123!"));
        assertEquals(badPass.getMessage(), noUser.getMessage());
    }

    @Test
    void loginFallaConUsuarioInactivo() {
        User user = service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");
        user.setStatus(UserStatus.INACTIVO);
        assertThrows(AuthenticationException.class, () -> service.login("jperez", "Clave123!"));
    }

    // ---- SCRUM-62: cada intento de inicio de sesión deja un evento

    @Test
    void unLoginCorrectoPublicaUnEventoConUsuarioYFecha() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");

        service.login("jperez", "Clave123!");

        assertEquals(1, events.published.size());
        LoginEvent event = events.published.get(0);
        assertEquals("jperez", event.username());
        assertTrue(event.successful());
        assertNull(event.reason());
        assertEquals(Instant.parse("2026-10-31T10:00:00Z"), event.occurredAt());
    }

    @Test
    void cadaFalloPublicaSuMotivoPeroLaRespuestaSigueSiendoGenerica() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");
        User inactive = service.register("inactivo", "Otro", Role.REVISOR, "Clave123!");
        inactive.setStatus(UserStatus.INACTIVO);

        assertThrows(AuthenticationException.class, () -> service.login("nadie", "Clave123!"));
        assertThrows(AuthenticationException.class, () -> service.login("jperez", "Otra123!"));
        assertThrows(AuthenticationException.class, () -> service.login("inactivo", "Clave123!"));

        assertEquals(List.of("USUARIO_INEXISTENTE", "CONTRASENA_INCORRECTA", "USUARIO_INACTIVO"),
                events.published.stream().map(LoginEvent::reason).toList());
        assertTrue(events.published.stream().noneMatch(LoginEvent::successful));
        assertEquals(List.of("nadie", "jperez", "inactivo"),
                events.published.stream().map(LoginEvent::username).toList());
    }

    @Test
    void elEventoNuncaLlevaLaContrasena() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");

        assertThrows(AuthenticationException.class, () -> service.login("jperez", "Secreta123!"));
        service.login("jperez", "Clave123!");

        for (LoginEvent event : events.published) {
            assertFalse(event.toString().contains("Secreta123!"));
            assertFalse(event.toString().contains("Clave123!"));
        }
    }

    @Test
    void cadaEventoTieneSuPropioIdentificador() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");

        service.login("jperez", "Clave123!");
        service.login("jperez", "Clave123!");

        assertNotEquals(events.published.get(0).eventId(), events.published.get(1).eventId());
    }

    @Test
    void siElBrokerEstaCaidoElLoginCorrectoSigueFuncionando() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");
        events.failWith = new IllegalStateException("broker caído");

        AuthToken token = service.login("jperez", "Clave123!");

        assertEquals("jperez", token.getSubject());
    }

    @Test
    void siElBrokerEstaCaidoUnLoginFallidoSigueRechazandose() {
        service.register("jperez", "Juan Pérez", Role.REVISOR, "Clave123!");
        events.failWith = new IllegalStateException("broker caído");

        assertThrows(AuthenticationException.class, () -> service.login("jperez", "Otra123!"));
    }

    @Test
    void unNombreDeUsuarioEnormeSeRecortaEnElEvento() {
        String huge = "x".repeat(5_000);

        assertThrows(AuthenticationException.class, () -> service.login(huge, "Clave123!"));

        assertEquals(LoginEvent.MAX_USERNAME, events.published.get(0).username().length());
    }
}
