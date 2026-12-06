package com.unicauca.lisw2t2g08.simulacro.application;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;

/** Doble en memoria del repositorio. */
public class FakeSimulacroRepository implements ISimulacroRepository {

    public final Map<String, Simulacro> saved = new LinkedHashMap<>();

    @Override
    public void save(Simulacro simulacro) {
        saved.put(simulacro.id(), simulacro);
    }

    @Override
    public Optional<Simulacro> findById(String id) {
        return Optional.ofNullable(saved.get(id));
    }
}
