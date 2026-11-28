package ar.edu.unsam.ddso.tp.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.unsam.ddso.tp.model.ImportJob;
import ar.edu.unsam.ddso.tp.repository.ImportJobRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.IncorrectResultSizeDataAccessException;

@ExtendWith(MockitoExtension.class)
class ImportChunkServiceTest {

    @Mock private ImportJobRepository importJobRepository;
    @Mock private ImportRowService importRowService;

    private ImportChunkService importChunkService;

    @BeforeEach
    void setUp() {
        importChunkService = new ImportChunkService(importJobRepository, importRowService);
    }

    @Test
    void unexpectedErrorInARowIsRecordedAndTheNextRowsAreStillImported() {
        // Given
        ImportJob job = ImportJob.start("pieces.csv", 2);
        ImportRow failing = row(2);
        ImportRow valid = row(3);
        when(importJobRepository.findById(1L)).thenReturn(Optional.of(job));
        // e.g. the tags "Letters" and "letters" both exist and the search by name finds two.
        when(importRowService.importRow(failing)).thenThrow(new IncorrectResultSizeDataAccessException(1, 2));
        when(importRowService.importRow(valid)).thenReturn(true);

        // When
        importChunkService.importChunk(1L, List.of(failing, valid));

        // Then
        assertEquals(2, job.getProcessedRows());
        assertEquals(1, job.getCreatedDigitizations());
        assertEquals(2, job.getErrors().getFirst().getLine());
        assertEquals(ImportChunkService.UNEXPECTED_ROW_ERROR, job.getErrors().getFirst().getMessage());
        verify(importJobRepository).save(job);
    }

    private ImportRow row(int line) {
        return new ImportRow(line, "Piece " + line, "", "", "https://files.example/" + line + ".pdf", "", List.of());
    }
}
