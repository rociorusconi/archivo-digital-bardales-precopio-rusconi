package ar.edu.unsam.ddso.tp.service;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Runs an import in the background, chunk by chunk, so a large file does not hold a single huge
 * transaction and its progress is visible while it runs.
 */
@Service
public class ImportBatchProcessor {

    static final int CHUNK_SIZE = 100;

    private static final Logger LOG = LoggerFactory.getLogger(ImportBatchProcessor.class);

    private final ImportChunkService importChunkService;

    public ImportBatchProcessor(ImportChunkService importChunkService) {
        this.importChunkService = importChunkService;
    }

    // ---------- Operations ----------

    /** Starts after the import is committed, so the job is always found. */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void process(ImportStartedEvent event) {
        Long jobId = event.jobId();
        List<ImportRow> rows = event.rows();
        try {
            for (int from = 0; from < rows.size(); from += CHUNK_SIZE) {
                importChunkService.importChunk(jobId, rows.subList(from, Math.min(from + CHUNK_SIZE, rows.size())));
            }
            importChunkService.complete(jobId);
        } catch (RuntimeException e) {
            // Row errors are recorded and skipped; this is something else (e.g. the database failed).
            LOG.error("Import {} failed", jobId, e);
            markAsFailed(jobId, "Unexpected error while importing: " + e.getMessage());
        }
    }

    /** An import that was running when the application stopped would stay IN_PROGRESS forever. */
    @EventListener(ApplicationReadyEvent.class)
    public void failInterruptedImports() {
        importChunkService.failInterruptedImports();
    }

    // ---------- Private ----------

    // If the database is down, marking the import as failed can fail too. This runs in the
    // background, so there is nobody to report it to: it is logged, and the next startup fixes it.
    private void markAsFailed(Long jobId, String message) {
        try {
            importChunkService.fail(jobId, message);
        } catch (RuntimeException e) {
            LOG.error("Import {} could not be marked as failed", jobId, e);
        }
    }
}
