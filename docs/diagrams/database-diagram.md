# Database Diagram

Tablas de la base de datos relacional (H2) que genera JPA a partir de las entidades del paquete
`model`. Es una sola base para todo el monolito.

```mermaid
erDiagram
    pieces {
        bigint id PK "identity"
        varchar(255) name "not null"
        varchar(1000) description
        date date
    }
    digitizations {
        bigint id PK "identity"
        varchar(255) url "not null"
        varchar(1000) description
        bigint piece_id FK "not null"
    }
    tags {
        bigint id PK "identity"
        varchar(255) name "not null, unique"
    }
    digitization_tags {
        bigint digitization_id PK, FK
        bigint tag_id PK, FK
    }
    import_jobs {
        bigint id PK "identity"
        varchar(255) file_name "not null"
        enum status "not null: IN_PROGRESS, COMPLETED, FAILED"
        int total_rows "not null"
        int processed_rows "not null"
        int created_pieces "not null"
        int created_digitizations "not null"
        varchar(1000) failure_message
        timestamp created_at "not null"
        timestamp finished_at
    }
    import_job_errors {
        bigint import_job_id FK "not null"
        int line "not null"
        varchar(1000) message "not null"
    }

    pieces ||--o{ digitizations : "tiene"
    digitizations ||--o{ digitization_tags : "clasificada con"
    tags ||--o{ digitization_tags : "asignado en"
    import_jobs ||--o{ import_job_errors : "filas rechazadas"
```

## Tablas

| Tabla | Entidad | Contenido |
|---|---|---|
| `pieces` | `Piece` | Piezas físicas del archivo |
| `digitizations` | `Digitization` | Digitalizaciones (URL + descripción) de cada pieza |
| `tags` | `Tag` | Conjunto cerrado de tags vigentes |
| `digitization_tags` | (tabla intermedia) | Qué tags tiene cada digitalización |
| `import_jobs` | `ImportJob` | Cargas masivas desde CSV: estado y contadores |
| `import_job_errors` | `ImportRowError` (`@ElementCollection`) | Filas rechazadas de cada carga, con su línea y motivo |

## Notas

- **Claves primarias:** `pieces`, `digitizations` y `tags` usan un `id` autoincremental
  (`GenerationType.IDENTITY`). `digitization_tags` usa la clave compuesta
  (`digitization_id`, `tag_id`), así que una digitalización no puede tener dos veces el mismo tag.
- **Pieza → digitalizaciones (1 a N):** `digitizations.piece_id` es obligatorio, porque una
  digitalización siempre pertenece a una pieza (`@ManyToOne(optional = false)`).
- **Digitalización ↔ tag (N a N):** `@ManyToMany` en `Digitization.tags`, guardado en
  `digitization_tags`. La relación es entre tags y **digitalizaciones**, no piezas. Una pieza
  tiene un tag si alguna de sus digitalizaciones lo tiene, y así lo usa la búsqueda.
- **Nombre de tag único:** `tags.name` tiene una restricción `unique`. Además, `TagService`
  rechaza nombres repetidos sin distinguir mayúsculas (`Prensa` y `prensa`).
- **Eliminar un tag:** no se puede borrar un tag que todavía está en `digitization_tags`: la API
  responde `409` (ver `DELETE /api/tags/{id}` en [`api.md`](../api.md)).
- **Cargas masivas:** `import_jobs` guarda cada carga de un CSV (`status`: `IN_PROGRESS`,
  `COMPLETED` o `FAILED`) y `import_job_errors` sus filas rechazadas, sin clave propia: son
  parte de la carga (`@ElementCollection` de `ImportRowError`). No tienen relación con las
  piezas: las piezas, digitalizaciones y tags que crea una carga son iguales a los de la API.
- **Esquema:** lo crea Hibernate al arrancar (`ddl-auto=create-drop` en `local`, `update` en
  `prod`). En `local` se cargan los datos de prueba de `src/main/resources/data.sql`.
