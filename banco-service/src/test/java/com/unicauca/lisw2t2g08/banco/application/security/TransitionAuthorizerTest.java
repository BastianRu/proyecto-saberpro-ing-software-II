package com.unicauca.lisw2t2g08.banco.application.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Verifica la tabla de permisos completa: cada rol contra cada uno de los diez cambios. */
class TransitionAuthorizerTest {

    private static final List<String> TRANSICIONES = List.of(
            "BORRADOR->PENDIENTE_REVISION",
            "PENDIENTE_REVISION->BORRADOR",
            "RECHAZADA->BORRADOR",
            "PENDIENTE_REVISION->EN_REVISION",
            "EN_REVISION->APROBADA",
            "EN_REVISION->RECHAZADA",
            "APROBADA->PUBLICADA",
            "APROBADA->ARCHIVADA",
            "RECHAZADA->ARCHIVADA",
            "PUBLICADA->ARCHIVADA");

    private static final Map<String, Set<String>> PERMITIDAS = Map.of(
            "AUTOR_PREGUNTAS", Set.of(
                    "BORRADOR->PENDIENTE_REVISION",
                    "PENDIENTE_REVISION->BORRADOR",
                    "RECHAZADA->BORRADOR"),
            "REVISOR", Set.of(
                    "PENDIENTE_REVISION->EN_REVISION",
                    "EN_REVISION->APROBADA",
                    "EN_REVISION->RECHAZADA"),
            "ADMINISTRADOR", Set.copyOf(TRANSICIONES));

    private final TransitionAuthorizer authorizer = new TransitionAuthorizer(Map.of(
            "AUTOR_PREGUNTAS", new AuthorTransitionStrategy(),
            "REVISOR", new ReviewerTransitionStrategy(),
            "ADMINISTRADOR", new AdministratorTransitionStrategy()));

    static Stream<Arguments> tablaDePermisos() {
        return PERMITIDAS.entrySet().stream()
                .flatMap(entry -> TRANSICIONES.stream().map(transicion -> {
                    String[] estados = transicion.split("->");
                    return Arguments.of(entry.getKey(), estados[0], estados[1],
                            entry.getValue().contains(transicion));
                }));
    }

    @ParameterizedTest(name = "{0}: {1} -> {2} = {3}")
    @MethodSource("tablaDePermisos")
    void aplicaLaTablaDePermisos(String role, String from, String to, boolean expected) {
        assertEquals(expected, authorizer.allows(role, from, to));
    }

    @Test
    void rolDesconocidoONuloSeDeniega() {
        assertFalse(authorizer.allows("DOCENTE", "BORRADOR", "PENDIENTE_REVISION"));
        assertFalse(authorizer.allows("ESTUDIANTE", "BORRADOR", "PENDIENTE_REVISION"));
        assertFalse(authorizer.allows(null, "BORRADOR", "PENDIENTE_REVISION"));
    }

    @Test
    void cambioNoListadoSeDeniega() {
        assertFalse(authorizer.allows("ADMINISTRADOR", "BORRADOR", "APROBADA"));
        assertFalse(authorizer.allows("REVISOR", "BORRADOR", "PENDIENTE_REVISION"));
        assertFalse(authorizer.allows("AUTOR_PREGUNTAS", "EN_REVISION", "APROBADA"));
    }
}
