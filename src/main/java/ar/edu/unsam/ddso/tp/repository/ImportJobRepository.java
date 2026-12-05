package ar.edu.unsam.ddso.tp.repository;

import ar.edu.unsam.ddso.tp.model.ImportJob;
import ar.edu.unsam.ddso.tp.model.enums.ImportStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportJobRepository extends JpaRepository<ImportJob, Long> {

    List<ImportJob> findByStatus(ImportStatus status);
}
