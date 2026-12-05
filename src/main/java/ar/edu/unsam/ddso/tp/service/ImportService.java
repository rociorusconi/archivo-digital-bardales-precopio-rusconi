package ar.edu.unsam.ddso.tp.service;

import ar.edu.unsam.ddso.tp.dto.ImportErrorDTO;
import ar.edu.unsam.ddso.tp.dto.ImportJobResponseDTO;
import ar.edu.unsam.ddso.tp.exception.ImportJobNotFoundException;
import ar.edu.unsam.ddso.tp.exception.InvalidImportFileException;
import ar.edu.unsam.ddso.tp.model.ImportJob;
import ar.edu.unsam.ddso.tp.repository.ImportJobRepository;
import java.io.IOException;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Entry point of the CSV import (batch process): checks the file, registers the import and starts
 * it in the background ({@link ImportBatchProcessor}); then reports its progress.
 */
@Service
public class ImportService {

    private static final int MAX_FILE_NAME_LENGTH = 255;

    private final ImportJobRepository importJobRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ImportService(ImportJobRepository importJobRepository, ApplicationEventPublisher eventPublisher) {
        this.importJobRepository = importJobRepository;
        this.eventPublisher = eventPublisher;
    }

    // ---------- Queries ----------

    @Transactional(readOnly = true)
    public ImportJobResponseDTO getImport(Long id) {
        return toResponse(importJobRepository.findById(id).orElseThrow(() -> new ImportJobNotFoundException(id)));
    }

    // ---------- Operations ----------

    /**
     * Registers the import and publishes {@link ImportStartedEvent}: {@link ImportBatchProcessor}
     * processes it in the background only after this transaction commits, so the job is always
     * found (and nothing starts if the import could not be saved).
     */
    @Transactional
    public ImportJobResponseDTO startImport(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidImportFileException("The file is empty");
        }
        // The rows are read now: the uploaded file is deleted when this request ends.
        List<ImportRow> rows = CsvImportReader.read(readContent(file));
        ImportJob job = importJobRepository.save(ImportJob.start(fileName(file), rows.size()));
        eventPublisher.publishEvent(new ImportStartedEvent(job.getId(), rows));
        return toResponse(job);
    }

    // ---------- Private ----------

    private byte[] readContent(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new InvalidImportFileException("The file could not be read");
        }
    }

    private String fileName(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return "import.csv";
        }
        return name.length() <= MAX_FILE_NAME_LENGTH ? name : name.substring(0, MAX_FILE_NAME_LENGTH);
    }

    private ImportJobResponseDTO toResponse(ImportJob job) {
        return new ImportJobResponseDTO(
                job.getId(),
                job.getFileName(),
                job.getStatus(),
                job.getTotalRows(),
                job.getProcessedRows(),
                job.getCreatedPieces(),
                job.getCreatedDigitizations(),
                job.getErrors().stream()
                        .map(error -> new ImportErrorDTO(error.getLine(), error.getMessage()))
                        .toList(),
                job.getFailureMessage(),
                job.getCreatedAt(),
                job.getFinishedAt());
    }
}
