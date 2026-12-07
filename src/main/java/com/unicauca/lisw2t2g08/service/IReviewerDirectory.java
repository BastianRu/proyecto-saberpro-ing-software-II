package com.unicauca.lisw2t2g08.service;

import java.util.List;

/** Directorio de las personas que pueden revisar preguntas, para elegir a quien asignar una revision (HU05.2). */
public interface IReviewerDirectory {

    /** @return los logins de los usuarios activos con rol REVISOR, en orden alfabetico. */
    List<String> reviewerLogins();
}
