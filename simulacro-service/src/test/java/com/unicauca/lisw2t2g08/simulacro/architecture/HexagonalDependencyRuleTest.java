package com.unicauca.lisw2t2g08.simulacro.architecture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Regla de dependencia de la arquitectura hexagonal, comprobada sobre los imports del código
 * fuente: las flechas apuntan hacia el núcleo. Si alguien importa Spring o JDBC en el dominio, o
 * un adaptador en la aplicación, esta prueba falla y no depende de que alguien lo note en el PR.
 */
class HexagonalDependencyRuleTest {

    private static final Path ROOT = Path.of("src/main/java/com/unicauca/lisw2t2g08/simulacro");

    // Tecnologías de infraestructura que el núcleo (dominio y aplicación) no puede conocer
    private static final Pattern INFRASTRUCTURE = Pattern.compile(
            "^import (org\\.springframework|java\\.sql|org\\.sqlite|jakarta\\.|com\\.fasterxml|java\\.net\\.http"
                    + "|org\\.slf4j|org\\.apache)", Pattern.MULTILINE);

    private static final String BASE = "com\\.unicauca\\.lisw2t2g08\\.simulacro\\.";

    private static List<Path> sources(String layer) throws IOException {
        try (Stream<Path> files = Files.walk(ROOT.resolve(layer))) {
            return files.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
        }
    }

    private static List<String> violations(String layer, Pattern forbidden) throws IOException {
        return sources(layer).stream().filter(file -> {
            try {
                return forbidden.matcher(Files.readString(file)).find();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }).map(Path::toString).collect(Collectors.toList());
    }

    @Test
    void elDominioNoImportaInfraestructura() throws IOException {
        assertFalse(sources("domain").isEmpty());
        assertTrue(violations("domain", INFRASTRUCTURE).isEmpty(), violations("domain", INFRASTRUCTURE).toString());
    }

    @Test
    void laAplicacionNoImportaInfraestructura() throws IOException {
        assertFalse(sources("application").isEmpty());
        assertTrue(violations("application", INFRASTRUCTURE).isEmpty(),
                violations("application", INFRASTRUCTURE).toString());
    }

    @Test
    void elDominioNoDependeDeAplicacionNiDeAdaptadoresNiDeConfig() throws IOException {
        Pattern outer = Pattern.compile("^import " + BASE + "(application|adapter|config)", Pattern.MULTILINE);
        assertTrue(violations("domain", outer).isEmpty(), violations("domain", outer).toString());
    }

    @Test
    void laAplicacionNoDependeDeAdaptadoresNiDeConfig() throws IOException {
        Pattern outer = Pattern.compile("^import " + BASE + "(adapter|config)", Pattern.MULTILINE);
        assertTrue(violations("application", outer).isEmpty(), violations("application", outer).toString());
    }

    @Test
    void ningunaClaseDelNucleoUsaAnotacionesDeSpring() throws IOException {
        Pattern annotations = Pattern.compile(
                "@(Component|Service|Repository|Autowired|Configuration|Bean|RestController|Value)\\b");
        assertTrue(violations("domain", annotations).isEmpty());
        assertTrue(violations("application", annotations).isEmpty());
    }
}
