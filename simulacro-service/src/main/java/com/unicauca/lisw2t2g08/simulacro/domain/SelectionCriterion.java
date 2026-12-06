package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * Patrón Strategy (GoF): criterio intercambiable que decide si una pregunta puede entrar en un
 * simulacro. Cada implementación encapsula una regla (competencia, tema, dificultad...).
 * {@link SimulacroBuilder} es el contexto: aplica cualquier criterio sin conocer cuál es, por lo
 * que agregar uno nuevo es crear una clase que implemente esta interfaz, sin modificar el armado.
 */
@FunctionalInterface
public interface SelectionCriterion {

    /**
     * @param question pregunta candidata.
     * @return true si la pregunta cumple el criterio.
     */
    boolean matches(ExamQuestion question);
}
