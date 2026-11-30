package dev.financereportsearcher.exchangerate.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.financereportsearcher.ai.exception.AiServiceException;
import dev.financereportsearcher.exchangerate.model.ExchangeRate;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ExchangeRateService {
    private static final Logger log = LoggerFactory.getLogger(ExchangeRateService.class);

    private final McpSyncClient mcpClient;
    private final ObjectMapper objectMapper;

    public ExchangeRateService(List<McpSyncClient> mcpClients, ObjectMapper objectMapper) {
        this.mcpClient = mcpClients.getFirst();
        this.objectMapper = objectMapper;
    }

    public ExchangeRate getUsdTryRate() {
        try {
            log.info("MCP call: frankfurter.get_rates(base=USD, quotes=TRY)");
            var request = new McpSchema.CallToolRequest("get_rates", Map.of("base", "USD", "quotes", "TRY"));
            McpSchema.CallToolResult result = mcpClient.callTool(request);

            if (Boolean.TRUE.equals(result.isError())) {
                throw new IllegalStateException("The exchange rate provider returned an error");
            }

            return readExchangeRate(result);
        } catch (RuntimeException | JsonProcessingException failure) {
            throw new AiServiceException("Could not fetch the USD/TRY exchange rate", failure);
        }
    }

    private ExchangeRate readExchangeRate(McpSchema.CallToolResult result) throws JsonProcessingException {
        for (McpSchema.Content content : result.content()) {
            if (content instanceof McpSchema.TextContent textContent) {
                JsonNode rates = objectMapper.readTree(textContent.text());
                if (!rates.isArray() || rates.isEmpty()) {
                    throw new IllegalStateException("No exchange rate was returned");
                }
                JsonNode rate = rates.get(0);
                return new ExchangeRate(
                        LocalDate.parse(rate.get("date").asText()),
                        rate.get("base").asText(),
                        rate.get("quote").asText(),
                        rate.get("rate").decimalValue(),
                        "Frankfurter");
            }
        }
        throw new IllegalStateException("The provider returned no exchange rate data");
    }
}
