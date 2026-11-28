# Architecture Diagram — Components and Packages

Vista interna del monolito: los componentes de cada capa y cómo se comunican. Es el nivel que
sigue a las vistas C4 de contexto y de contenedores de `ARCHITECTURE.md` (secciones 5 y 6).

## Componentes por capa

Cada columna es un módulo del dominio y cada franja es una capa. Las flechas indican quién usa a
quién: una capa solo llama a la de abajo.

```mermaid
flowchart TB
    operador(["Operador / Catalogador / Administrador"])
    usuario(["Usuario final"])
    telegram["Telegram<br/>(Bot API)"]

    subgraph app["Aplicación Archivo Digital (Spring Boot)"]
        direction TB

        subgraph bot["bot · Visualización"]
            TB["TelegramBot<br/>(adapter)"]
            TWC["TelegramWebhookController"]
            BCH["BotCommandHandler"]
            AAC["ArchiveApiClient"]
        end

        subgraph controller["controller"]
            PC["PieceController"]
            TC["TagController"]
            DC["DigitizationController"]
            PSC["PieceSearchController"]
            IMC["ImportController"]
        end

        GEH["GlobalExceptionHandler<br/>(exception)"]

        subgraph service["service"]
            PS["PieceService"]
            TS["TagService"]
            DS["DigitizationService"]
            PSS["PieceSearchService"]
            IMS["ImportService"]
            IBP["ImportBatchProcessor<br/>(@Async)"]
            ICS["ImportChunkService"]
            IRS["ImportRowService"]
        end

        subgraph repository["repository"]
            PR["PieceRepository"]
            DR["DigitizationRepository"]
            TR["TagRepository"]
            IJR["ImportJobRepository"]
        end

        subgraph model["model"]
            ENT["Piece · Digitization · Tag<br/>PieceSearchCriteria · ImportJob"]
        end
    end

    db[("H2<br/>(JPA)")]

    operador -- "HTTP/JSON" --> controller
    usuario --> telegram
    TB -- "long polling (local)" --> telegram
    telegram -- "webhook (servidor)" --> TWC
    TWC --> TB
    TB --> BCH
    BCH --> AAC
    AAC -- "HTTP/JSON" --> controller

    PC --> PS
    TC --> TS
    DC --> DS
    PSC --> PSS
    IMC --> IMS
    controller -. "excepciones" .-> GEH

    PS --> PR
    PS --> DR
    TS --> TR
    TS --> DR
    DS --> DR
    DS --> TR
    PSS --> PR
    IMS -. "evento, después del commit" .-> IBP
    IMS --> IJR
    IBP --> ICS
    ICS --> IJR
    ICS --> IRS
    IRS --> PS
    IRS --> DS
    IRS --> PR
    IRS --> TR
    IRS --> DR

    service --> model
    repository --> db
```

| Módulo | Controller | Service | Repository |
|---|---|---|---|
| Digitalización | `PieceController` | `PieceService` | `PieceRepository`, `DigitizationRepository` |
| Catalogación | `TagController`, `DigitizationController` | `TagService`, `DigitizationService` | `TagRepository`, `DigitizationRepository` |
| Disponibilización | `PieceSearchController` | `PieceSearchService` | `PieceRepository` |
| Visualización | (bot: `TelegramBot`, `TelegramWebhookController`) | `BotCommandHandler` | — (usa la API por HTTP) |
| Carga masiva | `ImportController` | `ImportService`, `ImportBatchProcessor`, `ImportChunkService`, `ImportRowService` (usa `PieceService` y `DigitizationService`) | `ImportJobRepository`, `PieceRepository`, `TagRepository`, `DigitizationRepository` |

## Paquetes

Organización por capa definida en `AGENTS.md`, todo bajo `ar.edu.unsam.ddso.tp`:

```mermaid
flowchart LR
    controller["controller<br/>@RestController"]
    dto["dto<br/>records Request/Response"]
    service["service<br/>@Service"]
    repository["repository<br/>Spring Data JPA"]
    model["model<br/>@Entity + reglas de negocio"]
    modelex["model.exceptions<br/>reglas de negocio"]
    exception["exception<br/>no encontrado + GlobalExceptionHandler"]
    config["config<br/>OpenApiConfig (Swagger)<br/>AsyncConfig (@EnableAsync)"]
    bot["bot<br/>Telegram"]

    controller --> service
    controller --> dto
    service --> repository
    service --> model
    service --> dto
    service --> exception
    model --> modelex
    repository --> model
    exception --> dto
    exception --> modelex
    bot --> dto
```

## Notas

- **Monolito en capas:** `controller` → `service` → `repository` → base de datos. Los
  controllers no tienen lógica de negocio ni acceden a los repositories. Las reglas propias de
  cada entidad viven en `model` (por ejemplo `Digitization.addTag` o la validación de fechas de
  `PieceSearchCriteria`).
- **Las entidades no salen de la aplicación:** los services devuelven DTOs (`dto`) y los
  controllers solo exponen DTOs.
- **Errores en un solo lugar:** las excepciones que lanzan los services y el modelo llegan a
  `GlobalExceptionHandler`, que las traduce a una respuesta HTTP con el status que corresponde.
- **El bot es un cliente más de la API:** `ArchiveApiClient` llama por HTTP a los controllers, así
  que el bot pasa por las mismas validaciones y errores que cualquier cliente. `TelegramBot` es el
  único componente que conoce Telegram (ver [`bot.md`](../bot.md#diseño)).
- **Swagger UI:** `config.OpenApiConfig` agrupa los endpoints por módulo en
  `/swagger-ui.html` (ver [`api.md`](../api.md)).
- **Carga masiva (batch):** `ImportService` registra la carga y publica un evento; cuando la
  transacción hace commit, `ImportBatchProcessor` procesa las filas en segundo plano (`@Async`,
  habilitado por `config.AsyncConfig`). `ImportRowService` importa cada fila en su propia
  transacción y reutiliza `PieceService` y `DigitizationService`, así el CSV pasa por las mismas
  reglas que la API. Es el único caso en que un service usa a otros services (ver
  [`sequence-import-csv.md`](sequence-import-csv.md)).
