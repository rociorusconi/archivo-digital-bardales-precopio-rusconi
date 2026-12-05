# Sequence Diagram — CSV Import (Batch Process)

Flujo de la carga masiva: `POST /api/imports` revisa el archivo, registra la carga y responde `202` enseguida; el proceso sigue en segundo plano, una transacción por fila, y el cliente consulta el avance con `GET /api/imports/{id}`.

```mermaid
sequenceDiagram
    autonumber
    actor Client
    box Controller layer
        participant IC as ImportController
    end
    box Service layer
        participant IS as ImportService
        participant CSV as CsvImportReader
        participant BP as ImportBatchProcessor
        participant CS as ImportChunkService
        participant RS as ImportRowService
        participant PS as PieceService
        participant DS as DigitizationService
    end
    box Model layer
        participant IJ as ImportJob
    end
    box Repository layer
        participant IJR as ImportJobRepository
        participant TR as TagRepository
        participant PR as PieceRepository
    end

    Client->>IC: POST /api/imports (file)
    IC->>IS: startImport(file) (@Transactional)
    IS->>CSV: read(content)
    Note over CSV: Revisa columnas y arma las filas<br/>con su línea del archivo.<br/>Archivo inválido → 400
    CSV-->>IS: List<ImportRow>
    IS->>IJ: ImportJob.start(fileName, totalRows)
    IS->>IJR: save(job)
    IS->>IS: publishEvent(ImportStartedEvent)
    IS-->>IC: ImportJobResponseDTO (IN_PROGRESS)
    IC-->>Client: 202 Accepted + Location
    Note over IS,BP: Después del commit (AFTER_COMMIT) arranca el proceso en segundo plano
    IS-)BP: process(event) (@Async)

    loop Cada bloque de 100 filas
        BP->>CS: importChunk(jobId, rows)
        loop Cada fila (una transacción por fila, REQUIRES_NEW)
            CS->>RS: importRow(row)
            RS->>RS: validar con las anotaciones de los DTOs
            RS->>TR: findByNameIgnoreCase(tag)
            alt Fila válida
                RS->>PR: findFirstByNameIgnoreCaseAndDateOrderByIdAsc(name, date)
                opt La pieza no existe
                    RS->>PS: createPiece(...)
                end
                RS->>PS: addDigitization(pieceId, ...)
                RS->>DS: addTag(digitizationId, tagId)
                RS-->>CS: createdPiece
                CS->>IJ: recordImported(createdPiece)
            else Fila inválida o error inesperado (se deshace solo esa fila)
                RS--xCS: InvalidImportRowException / otra excepción
                CS->>IJ: recordError(line, message)
            end
        end
        CS->>IJR: save(job) (avance del bloque)
    end
    BP->>CS: complete(jobId)
    CS->>IJ: complete()

    Client->>IC: GET /api/imports/{id}
    IC->>IS: getImport(id)
    IS->>IJR: findById(id)
    IS-->>IC: ImportJobResponseDTO (COMPLETED, contadores y errores)
    IC-->>Client: 200 OK
```

## Notas

- **En segundo plano:** `ImportBatchProcessor.process` es `@Async`, así que `POST` no espera a que se procesen todas las filas. `startImport` es `@Transactional` y publica un `ImportStartedEvent`; el proceso lo escucha con `@TransactionalEventListener(AFTER_COMMIT)`, así que arranca recién cuando la carga ya está guardada y siempre la encuentra.
- **Una fila, una transacción:** `ImportRowService.importRow` es `REQUIRES_NEW` y está en otro bean (si se llamara dentro de la misma clase no pasaría por el proxy de Spring). Si una fila falla, incluso dentro de `PieceService` o `DigitizationService`, se deshace solo esa fila y el proceso sigue.
- **Avance por bloques:** el job se actualiza cada 100 filas, y el avance (`processedRows`) se ve mientras corre.
- **Mismas reglas que la API:** cada fila se valida con las anotaciones de `PieceCreateRequestDTO` y `DigitizationCreateRequestDTO`, y se carga con los mismos services (`PieceService`, `DigitizationService`). Los tags no son libres: un tag que no está en el catálogo rechaza la fila.
- **Primero validar, después crear:** una fila se valida completa antes de crear nada, así una fila rechazada no deja nada a medio crear.
- **Línea del error:** `CsvImportReader` toma la línea del archivo donde empieza cada fila, no el número de registro, así que sigue siendo correcta con líneas en blanco o valores entre comillas con saltos de línea.
- **Errores inesperados** (por ejemplo, la base no responde): la carga queda `FAILED` con el motivo en `failureMessage`; las filas ya guardadas se conservan. Si marcarla como `FAILED` también falla, queda en el log.
- **Reinicios:** al arrancar (`ApplicationReadyEvent`), las cargas que quedaron `IN_PROGRESS` pasan a `FAILED`, porque el proceso que las corría ya no existe.
