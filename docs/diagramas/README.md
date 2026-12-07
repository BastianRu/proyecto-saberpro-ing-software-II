# Diagramas como código

Cada diagrama es un archivo `.puml` (PlantUML) versionado; el `.png` junto a él se **genera** a partir del `.puml` y no se edita a mano.

| Archivo | Qué muestra |
|---|---|
| `01-contexto-c4` | C4 nivel 1: personas usuarias, sistema, Keycloak y broker |
| `02-contenedores-c4` | C4 nivel 2: gateway, cinco servicios, cliente JavaFX, Keycloak, RabbitMQ y una base SQLite por servicio |
| `03-componentes-c4` | C4 nivel 3: puertos y adaptadores de cada servicio |
| `04-clases-banco` | Dominio del Banco: State y Pipeline de filtros |
| `05-dominios-servicios` | Dominio de Auth, Revisión, Auditoría y Simulacro |
| `06-er-bases` | Tablas de cada base y sus referencias lógicas |
| `07-secuencia-crear-pregunta` | Crear una pregunta, con el reenvío de eventos |
| `08-secuencia-revision-pares` | Revisión por pares con formato de evaluación |
| `09-estados` | Máquina de estados de la pregunta |
| `10-patrones-iteracion-3` | Strategy, Builder, Template Method y Decorator |
| `11-secuencia-simulacro` | Generar, resolver y calificar un simulacro |
| `12-secuencia-login-auditado` | Inicio de sesión auditado y consulta del administrador |
| `13-despliegue` | Contenedores (gateway, servicios, Keycloak y RabbitMQ), puertos y volúmenes de Docker Compose |

## Regenerar los PNG

Los diagramas C4 usan la librería C4 que **viene dentro de PlantUML** (`!include <C4/C4_Container>`), así que renderizar no descarga nada de internet y el resultado depende solo de la versión del jar. Se generaron con PlantUML **1.2026.10**, sin Graphviz.

```bash
# Jar oficial: https://github.com/plantuml/plantuml/releases/tag/v1.2026.10
# SHA-256 de plantuml-1.2026.10.jar:
#   e9bc9e6b2eb715e8c0c929f3dcb5fc1923be13f37599b09c293c66d354e88686
echo "e9bc9e6b2eb715e8c0c929f3dcb5fc1923be13f37599b09c293c66d354e88686  plantuml-1.2026.10.jar" | sha256sum -c -
java -Djava.awt.headless=true -jar plantuml-1.2026.10.jar -Sdpi=150 -tpng docs/diagramas/*.puml
```

`-Sdpi=150` no cambia el diseño del diagrama, solo le da más píxeles para que se vea nítido al ampliarlo en el PDF del SAD. Las notas se mantienen en líneas de unos 72 caracteres: una línea larga ensancha todo el diagrama y lo deja ilegible en una página.

Al cambiar código que altere un diagrama (un servicio nuevo, una tabla, un puerto), se edita el `.puml` y se regenera su PNG en el mismo commit. Cada diagrama cita en su nota los archivos que lo respaldan.
