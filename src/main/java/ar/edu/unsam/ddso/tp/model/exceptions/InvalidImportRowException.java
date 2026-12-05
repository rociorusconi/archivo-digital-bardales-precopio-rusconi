package ar.edu.unsam.ddso.tp.model.exceptions;

import java.util.List;

public class InvalidImportRowException extends RuntimeException {

    public InvalidImportRowException(String column, String reason) {
        this(List.of(column + ": " + reason));
    }

    /** Several errors of the same row, each one as "column: reason". */
    public InvalidImportRowException(List<String> errors) {
        super(String.join(", ", errors));
    }
}
