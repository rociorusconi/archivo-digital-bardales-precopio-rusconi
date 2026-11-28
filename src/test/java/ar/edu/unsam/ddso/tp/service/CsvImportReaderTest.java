package ar.edu.unsam.ddso.tp.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class CsvImportReaderTest {

    @Test
    void eachRowKeepsTheLineOfTheFileEvenWithBlankLinesAndValuesWithLineBreaks() {
        // Given: a blank line after the header and a description with an Enter inside (lines 3-4).
        String csv = """
                piece_name,piece_description,piece_date,url,digitization_description,tags

                Piece A,"Description
                with Enter",1980-01-01,https://files.example/a.pdf,,Letters
                Piece B,Desc,1980-01-01,not-a-url,,Letters
                Piece C,Desc,1980-01-01,https://files.example/c.pdf,,MissingTag
                """;

        // When
        List<ImportRow> rows = CsvImportReader.read(csv.getBytes(StandardCharsets.UTF_8));

        // Then
        assertEquals(List.of(3, 5, 6), rows.stream().map(ImportRow::line).toList());
        assertEquals("Description\nwith Enter", rows.getFirst().pieceDescription());
    }
}
