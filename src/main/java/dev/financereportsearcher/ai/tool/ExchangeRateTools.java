package dev.financereportsearcher.ai.tool;

import dev.financereportsearcher.exchangerate.model.ExchangeRate;
import dev.financereportsearcher.exchangerate.service.ExchangeRateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class ExchangeRateTools {
    private static final Logger log = LoggerFactory.getLogger(ExchangeRateTools.class);

    private final ExchangeRateService exchangeRateService;

    public ExchangeRateTools(ExchangeRateService exchangeRateService) {
        this.exchangeRateService = exchangeRateService;
    }

    @Tool(description = "Gets the latest available USD to TRY reference exchange rate from Frankfurter over MCP. "
            + "Use for dollar exchange rate questions, such as how much one US dollar is in Turkish lira. "
            + "The rate means 1 USD equals rate TRY. Return the effective date and source. "
            + "This is a reference rate, not a live bank buy/sell quote.")
    public ExchangeRate getUsdTryRate() {
        log.info("Tool called: getUsdTryRate()");
        return exchangeRateService.getUsdTryRate();
    }
}
