package dev.financereportsearcher.financial.model;

import java.math.BigDecimal;
import java.util.List;

public record Metrics(String currency, BigDecimal revenueGrowthPercent, BigDecimal netMarginPercent,
                      BigDecimal currentRatio, BigDecimal debtToEquity, List<String> notes) {}
