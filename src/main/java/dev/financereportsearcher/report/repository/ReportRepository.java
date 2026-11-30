package dev.financereportsearcher.report.repository;

import dev.financereportsearcher.report.model.Report;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, UUID> {
    List<Report> findAllByOrderByCompanyAscPeriodAsc();
}
