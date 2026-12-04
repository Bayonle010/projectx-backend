package com.project_x.interaction.enums;

import java.math.BigDecimal;

public enum RentBand {
    BELOW_500_THOUSAND,
    FROM_500_THOUSAND_TO_1_MILLION,
    FROM_1_MILLION_TO_2_MILLION,
    FROM_2_MILLION_TO_5_MILLION,
    FROM_5_MILLION_TO_10_MILLION,
    ABOVE_10_MILLION;

    private static final BigDecimal FIVE_HUNDRED_THOUSAND = BigDecimal.valueOf(500_000);
    private static final BigDecimal ONE_MILLION = BigDecimal.valueOf(1_000_000);
    private static final BigDecimal TWO_MILLION = BigDecimal.valueOf(2_000_000);
    private static final BigDecimal FIVE_MILLION = BigDecimal.valueOf(5_000_000);
    private static final BigDecimal TEN_MILLION = BigDecimal.valueOf(10_000_000);

    public static RentBand from(BigDecimal amount) {
        if (amount.compareTo(FIVE_HUNDRED_THOUSAND) < 0) {
            return BELOW_500_THOUSAND;
        }
        if (amount.compareTo(ONE_MILLION) < 0) {
            return FROM_500_THOUSAND_TO_1_MILLION;
        }
        if (amount.compareTo(TWO_MILLION) < 0) {
            return FROM_1_MILLION_TO_2_MILLION;
        }
        if (amount.compareTo(FIVE_MILLION) < 0) {
            return FROM_2_MILLION_TO_5_MILLION;
        }
        if (amount.compareTo(TEN_MILLION) < 0) {
            return FROM_5_MILLION_TO_10_MILLION;
        }
        return ABOVE_10_MILLION;
    }
}
