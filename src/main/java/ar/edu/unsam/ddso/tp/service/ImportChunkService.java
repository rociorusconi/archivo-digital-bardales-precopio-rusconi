package ar.edu.unsam.ddso.tp.service;

import ar.edu.unsam.ddso.tp.exception.ImportJobNotFoundException;
import ar.edu.unsam.ddso.tp.model.ImportJob;
import ar.edu.unsam.ddso.tp.model.enums.ImportStatus;
import ar.edu.unsam.ddso.tp.model.exceptions.InvalidImportRowException;
import ar.edu.unsam.ddso.tp.repository.ImportJobRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the progress of an import: imports a chunk of rows (each one in its own transaction, see
 * {@link ImportRowService}) and updates the job once per chunk.
 */
@Service
public class ImportChunkService {

    static final String UNEXPECTED_ROW_ERROR = "unexpected error while importing the row";
    static final String INTERRUPTED = "The application restarted before the import finished";

    private static final Logger LOG = LoggerFactory.getLogger(ImportChunkService.class);

    private final ImportJobRepository importJobRepository;
    private final ImportRowService importRowService;

    public ImportChunkService(ImportJobRepository importJobRepository, ImportRowService importRowService) {
        this.importJobRepository = importJobRepository;
        this.importRowService = importRowService;
    }

    // ---------- Operations ----------

    /**
     * Imports a chunk of rows. A row with errors is skipped and recorded; the others are saved. A
     * row that fails only rolls back itself, because each row runs in its own transaction.
     */
    @Transactional
    public void importChunk(Long jobId, List<ImportRow> rows) {
        ImportJob job = findJob(jobId);
        for (ImportRow row : rows) {
            try {
                job.recordImported(importRowService.importRow(row));
            } catch (InvalidImportRowException e) {
                job.recordError(row.line(), e.getMessage());
            } catch (RuntimeException e) {
                LOG.warn("Import {}: unexpected error in line {}", jobId, row.line(), e);
                job.recordError(row.line(), UNEXPECTED_ROW_ERROR);
            }
        }
        importJobRepository.save(job);
    }

    @Transactional
    public void complete(Long jobId) {
        ImportJob job = findJob(jobId);
        job.complete();
        importJobRepository.save(job);
    }

    @Transactional
    public void fail(Long jobId, String message) {
        ImportJob job = findJob(jobId);
        job.fail(message);
        importJobRepository.save(job);
    }

    /** Imports left in progress by a restart will never finish: they are marked as failed. */
    @Transactional
    public void failInterruptedImports() {
        List<ImportJob> interrupted = importJobRepository.findByStatus(ImportStatus.IN_PROGRESS);
        interrupted.forEach(job -> job.fail(INTERRUPTED));
        importJobRepository.saveAll(interrupted);
    }

    // ---------- Private ----------

    private ImportJob findJob(Long jobId) {
        return importJobRepository.findById(jobId).orElseThrow(() -> new ImportJobNotFoundException(jobId));
    }
}
