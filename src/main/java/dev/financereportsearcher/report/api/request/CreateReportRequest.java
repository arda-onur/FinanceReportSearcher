package dev.financereportsearcher.report.api.request;

import dev.financereportsearcher.financial.model.Financials;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateReportRequest(
        @NotBlank @Size(max = 120) String company,
        @NotBlank @Size(max = 30) String period,
        @NotNull @Valid Financials financials,
        @NotBlank @Size(min = 30, max = 20000) String text) {}
