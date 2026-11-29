package dev.financereportsearcher.financial.api;

import dev.financereportsearcher.financial.model.Financials;
import dev.financereportsearcher.financial.model.Metrics;
import dev.financereportsearcher.financial.service.FinancialCalculator;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analysis")
public class FinancialAnalysisController {
    private final FinancialCalculator calculator;

    public FinancialAnalysisController(FinancialCalculator calculator) {
        this.calculator = calculator;
    }

    @PostMapping
    public Metrics analyze(@Valid @RequestBody Financials financials) {
        return calculator.calculate(financials);
    }
}
