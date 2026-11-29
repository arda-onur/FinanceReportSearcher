package dev.financereportsearcher.report.model;

import dev.financereportsearcher.financial.model.Financials;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "reports")
public class Report {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String company;

    @Column(name = "report_period", nullable = false, length = 30)
    private String period;

    @Embedded
    private Financials financials;

    @Lob
    @Column(name = "report_text", nullable = false)
    private String text;

    protected Report() {}

    public Report(UUID id, String company, String period, Financials financials, String text) {
        this.id = id;
        this.company = company;
        this.period = period;
        this.financials = financials;
        this.text = text;
    }

    public UUID getId() {
        return id;
    }

    public String getCompany() {
        return company;
    }

    public String getPeriod() {
        return period;
    }

    public Financials getFinancials() {
        return financials;
    }

    public String getText() {
        return text;
    }
}
