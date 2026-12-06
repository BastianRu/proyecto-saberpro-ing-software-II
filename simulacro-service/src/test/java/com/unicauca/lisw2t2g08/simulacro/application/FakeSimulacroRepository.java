package com.unicauca.lisw2t2g08.simulacro.application;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;

/**
 * Doble en memoria del repositorio. Guarda y devuelve copias, como lo haría una base de datos:
 * así, si el servicio modifica un simulacro y olvida llamar a {@code update}, la prueba lo detecta.
 */
public class FakeSimulacroRepository implements ISimulacroRepository {

    public final Map<String, Simulacro> saved = new LinkedHashMap<>();

    @Override
    public void save(Simulacro simulacro) {
        saved.put(simulacro.id(), copy(simulacro));
    }

    @Override
    public void update(Simulacro simulacro) {
        if (!saved.containsKey(simulacro.id())) {
            throw new IllegalStateException("No existe el simulacro " + simulacro.id());
        }
        saved.put(simulacro.id(), copy(simulacro));
    }

    @Override
    public Optional<Simulacro> findById(String id) {
        return Optional.ofNullable(saved.get(id)).map(FakeSimulacroRepository::copy);
    }

    private static Simulacro copy(Simulacro s) {
        return Simulacro.reconstitute(s.id(), s.studentLogin(), s.filter(), s.questions(), s.timeLimit(),
                s.createdAt(), s.status(), s.answers(), s.submittedAt());
    }
}
