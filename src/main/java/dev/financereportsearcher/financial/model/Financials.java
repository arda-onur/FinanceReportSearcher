package dev.financereportsearcher.financial.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

@Embeddable
public record Financials(
        @Column(nullable = false, length = 3)
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @Column(nullable = false, precision = 20, scale = 2)
        @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 2) BigDecimal revenue,
        @Column(nullable = false, precision = 20, scale = 2)
        @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 2) BigDecimal previousRevenue,
        @Column(nullable = false, precision = 20, scale = 2)
        @NotNull @Digits(integer = 18, fraction = 2) BigDecimal netProfit,
        @Column(nullable = false, precision = 20, scale = 2)
        @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 2) BigDecimal currentAssets,
        @Column(nullable = false, precision = 20, scale = 2)
        @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 2) BigDecimal currentLiabilities,
        @Column(nullable = false, precision = 20, scale = 2)
        @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 2) BigDecimal totalDebt,
        @Column(nullable = false, precision = 20, scale = 2)
        @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 2) BigDecimal equity) {}
