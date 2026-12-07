# Escenarios de calidad (iteración 3)

> **Todos los valores de este documento son una propuesta del equipo y no han sido validados con el profesor.** Ninguna de las medidas es una medición hecha con usuarios: son metas razonadas a partir del trabajo realizado, y cada una se confirmará o se ajustará al validarla. Los escenarios QS1 a QS6 conservan su identificador del SAD de la iteración 2 para que las referencias sigan siendo válidas; QS5 y QS6 se reescribieron porque el sistema cambió.

**Cómo leerlos.** Cada escenario dice qué pasa, qué debe hacer el sistema y cuánto cuesta o cuánto tarda, medido en **personas-hora** (trabajo de una persona del equipo durante una hora) o en **minutos de la persona usuaria** (lo que tarda quien usa el sistema en lograr su objetivo). Una columna final indica dónde se puede comprobar.

## Seguridad

| ID | Qué pasa | Qué debe hacer el sistema | Medida (propuesta) | Se comprueba en |
|---|---|---|---|---|
| QS1 | Alguien sin sesión, o con un rol que no le corresponde (por ejemplo un docente), intenta crear una pregunta, cambiar su estado o ver resultados de estudiantes. | Rechazarlo con un aviso claro y sin cambiar ningún dato. | La persona entiende el motivo en **menos de 1 minuto**. Dejar protegido un servicio nuevo cuesta **menos de 1 persona-hora**: se agrega una fila a la tabla de roles de la prueba de acceso, que obliga a declarar quién puede usarlo. | Pruebas de acceso de cada servicio; `RULES.md` U-05, S-01 y S-15 |
| QS7 | Se necesita cambiar la clave con la que se firman las sesiones (por una sospecha de filtración o porque se pasa a otro entorno). | Aceptar la clave nueva sin tocar el código ni el repositorio; y no arrancar nunca con una clave por defecto. | **Menos de 0,5 persona-hora** por entorno. Un servicio sin clave configurada se niega a iniciar en **menos de 1 minuto**, en vez de funcionar de forma insegura. | ADR-018; `RULES.md` U-07; `scripts/verificar-secretos.sh` |
| QS8 | Una persona administradora sospecha que alguien intenta entrar con la cuenta de otra persona. | Mostrar los intentos de ingreso correctos y fallidos de esa cuenta, con fecha y motivo, solo a administradores. | La persona administradora encuentra los intentos de una cuenta en **menos de 5 minutos**, sin pedirle nada al equipo técnico. | ADR-020; `RULES.md` E-08 |

## Usabilidad

| ID | Qué pasa | Qué debe hacer el sistema | Medida (propuesta) | Se comprueba en |
|---|---|---|---|---|
| QS2 | Una persona autora escribe una pregunta que no cumple las reglas de redacción (por ejemplo «todas las anteriores» como opción). | Avisar de **todas** las faltas a la vez, indicando cuál es cada una. | La persona corrige una pregunta rechazada en **menos de 15 minutos**. Por confirmar con una prueba de uso real. | Pruebas del filtro de validación; `RULES.md`, sección «Validación estructural» |
| QS9 | Una persona revisora debe aprobar o rechazar una pregunta. | Pedirle el formato de evaluación completo (los cuatro criterios) antes de aceptar el dictamen, y no dejar la revisión a medias. | La persona completa la evaluación y emite su dictamen en **menos de 10 minutos** por pregunta. | ADR-017; `RULES.md` R-01 a R-05 |

## Modificabilidad

| ID | Qué pasa | Qué debe hacer el sistema | Medida (propuesta) | Se comprueba en |
|---|---|---|---|---|
| QS3 | Se pide una regla nueva de redacción de preguntas, o cambiar una expresión prohibida. | Agregar la regla sin cambiar la base de datos ni los demás servicios. | **Menos de 4 personas-hora**, incluida su prueba. | `docs/patrones.md` (Pipeline de filtros) |
| QS4 | Se quiere un servicio nuevo que reaccione a los cambios de las preguntas (por ejemplo, avisar por correo). | Que el servicio nuevo se suscriba a los eventos sin modificar el Banco. | **0 personas-hora** de cambio en el Banco; integración en **menos de 8 personas-hora**. | ADR-001, ADR-008 |
| QS10 | Se pide una forma nueva de ver los resultados de un simulacro (por ejemplo por subtema) o un criterio nuevo para elegir las preguntas. | Agregarla como una pieza nueva, sin modificar el resto del cálculo ni la lógica de los simulacros. | **Menos de 2 personas-hora** cada una, incluidas sus pruebas. | ADR-014, ADR-019; `docs/patrones.md` |
| QS15 | Se decide cambiar la tecnología de almacenamiento de un servicio. | Que el cambio se concentre en una pieza del servicio y las reglas de negocio no se reescriban. | **De 4 a 6 personas-hora** en Auditoría y Auth; mayor en Banco y Revisión, donde además cambia cómo se evitan los conflictos (ver QS14). | ADR-013; `docs/analisis-almacenamiento.md` |

## Trazabilidad y disponibilidad

| ID | Qué pasa | Qué debe hacer el sistema | Medida (propuesta) | Se comprueba en |
|---|---|---|---|---|
| QS5 | Una pregunta cambia de estado, o alguien inicia sesión. | Dejar constancia con quién lo hizo y cuándo, sin duplicados aunque el aviso llegue dos veces, y poder consultarla por pregunta o por usuario. | La persona administradora reconstruye lo que pasó con una pregunta en **menos de 5 minutos**. | ADR-008, ADR-020; `RULES.md` E-03, E-04 |
| QS6 | El servicio de mensajería no responde mientras alguien guarda un cambio. | Guardar el cambio y responder con normalidad; reenviar solos los avisos pendientes, en orden, cuando la mensajería vuelva. | **0 personas-hora** de recuperación manual. Con la mensajería de nuevo disponible, los avisos pendientes salen en **menos de 1 minuto** (se reintenta cada 5 segundos). Límite conocido: si el servicio se apaga justo entre guardar el cambio y guardar el aviso, ese aviso se pierde. | ADR-021; `RULES.md` E-06, E-10, E-11 |

## Simulacros

| ID | Qué pasa | Qué debe hacer el sistema | Medida (propuesta) | Se comprueba en |
|---|---|---|---|---|
| QS11 | Una persona estudiante quiere practicar con un simulacro de una competencia, un tema o una dificultad. | Armarlo solo con preguntas publicadas y entregarlo listo para responder, sin mostrar las respuestas correctas. | La persona pasa de pedirlo a estar respondiendo en **menos de 1 minuto**. | ADR-014; `RULES.md` S-01 a S-07 |
| QS12 | Una persona estudiante no envía su simulacro y se acaba el tiempo; lo abre días después. | Calificarlo como si se hubiera cerrado en el momento exacto del vencimiento, para que el resultado no dependa de cuándo se consulte. | Diferencia de resultado entre consultarlo al vencer y días después: **0**. La persona ve su calificación al abrirlo en **menos de 1 minuto**. | ADR-015; `RULES.md` S-09, S-13 y S-18 |
| QS13 | Una persona docente quiere saber en qué competencias flaquea un grupo. | Mostrar el desempeño por competencia, sin mezclar a quienes no han respondido lo suficiente. | La persona docente identifica la competencia más débil en **menos de 5 minutos**. | ADR-016, ADR-019; `RULES.md` S-16 a S-23 |

## Escalabilidad

| ID | Qué pasa | Qué debe hacer el sistema | Medida (propuesta) | Se comprueba en |
|---|---|---|---|---|
| QS14 | Aumenta el número de personas usuarias y hace falta ejecutar dos copias de un mismo servicio. | Que las dos copias trabajen a la vez sin duplicar ni perder datos. **Hoy no es posible**: cada servicio guarda en un archivo propio y varias reglas dependen de que haya una sola copia. | Piloto en un servicio: **de 16 a 24 personas-hora**. Los cinco servicios: **de 54 a 80 personas-hora** (estimaciones, por validar con el piloto). El piloto se da por bueno si dos copias procesan los mismos avisos sin guardar ningún registro repetido. | ADR-022; `docs/analisis-almacenamiento.md` |

## Pendiente de validar

- Todas las medidas anteriores con el profesor, y las de usabilidad (QS2, QS9, QS11, QS13) con una prueba con personas usuarias reales.
- QS14 queda **no cumplido por decisión**: el equipo mantiene SQLite y una sola copia por servicio (ADR-022). Las cifras de esfuerzo son la estimación de la alternativa no adoptada.
