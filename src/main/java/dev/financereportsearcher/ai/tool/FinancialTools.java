package dev.financereportsearcher.ai.tool;

import dev.financereportsearcher.financial.model.Metrics;
import org.springframework.ai.tool.annotation.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FinancialTools {
    private static final Logger log = LoggerFactory.getLogger(FinancialTools.class);
    private final Metrics metrics;

    public FinancialTools(Metrics metrics) {
        this.metrics = metrics;
    }

    @Tool(description = "Returns Java-calculated financial metrics for the current report. "
            + "Use only for the selected report, never for other companies or cross-company comparisons. Percent fields are already percentages. "
            + "Null means undefined; read notes. Cite these values as [metrics].")
    public Metrics getFinancialMetrics() {
        log.info("Tool called: getFinancialMetrics()");
        return metrics;
    }
}
