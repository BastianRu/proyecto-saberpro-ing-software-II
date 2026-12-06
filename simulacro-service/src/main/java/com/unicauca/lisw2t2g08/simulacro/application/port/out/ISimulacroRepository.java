package com.unicauca.lisw2t2g08.simulacro.application.port.out;

import java.util.List;
import java.util.Optional;

import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;

/** Puerto de salida de persistencia (DIP): el servicio no sabe que detrás hay SQLite. */
public interface ISimulacroRepository {

    /** Guarda el simulacro completo, con sus preguntas, de forma atómica. */
    void save(Simulacro simulacro);

    /** @return el simulacro con ese id, si existe. */
    Optional<Simulacro> findById(String id);

    /** Guarda el estado actual de un simulacro ya existente (respuestas, estado y calificación) de forma atómica. */
    void update(Simulacro simulacro);

    /** @return los simulacros de ese estudiante, del más reciente al más antiguo (por fecha de generación). */
    List<Simulacro> findByStudent(String studentLogin);

    /** @return todos los simulacros de todos los estudiantes, del más antiguo al más reciente. */
    List<Simulacro> findAll();
}
