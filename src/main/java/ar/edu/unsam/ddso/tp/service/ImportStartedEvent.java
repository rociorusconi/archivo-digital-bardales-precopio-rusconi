package ar.edu.unsam.ddso.tp.service;

import java.util.List;

/** Published when an import is registered; its rows are processed once it is committed. */
record ImportStartedEvent(Long jobId, List<ImportRow> rows) {

    ImportStartedEvent {
        rows = List.copyOf(rows);
    }
}
