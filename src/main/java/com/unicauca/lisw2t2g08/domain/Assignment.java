package com.unicauca.lisw2t2g08.domain;

import java.time.Instant;

/** Revisor asignado a una revisión (HU05.2): a quién, quién lo asignó y cuándo. */
public record Assignment(String reviewer, String assignedBy, Instant assignedAt) { }
