package com.unicauca.lisw2t2g08.revision.domain;

/**
 * Criterios del formato de evaluación de una pregunta (HU05.3). Salen de los problemas de calidad
 * que describe el enunciado; el equipo puede ajustarlos agregando o quitando constantes aquí: el
 * formato exige valorar exactamente los criterios definidos.
 */
public enum EvaluationCriterion {
    CLARIDAD("Claridad de la pregunta"),
    DISTRACTORES("Credibilidad de los distractores"),
    COHERENCIA("Coherencia entre el contexto y la pregunta"),
    CORRECCION_CONCEPTUAL("Corrección conceptual");

    private final String label;

    EvaluationCriterion(String label) {
        this.label = label;
    }

    /** @return descripción legible del criterio, para mostrarla al revisor. */
    public String label() {
        return label;
    }
}
