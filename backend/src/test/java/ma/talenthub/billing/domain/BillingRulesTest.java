package ma.talenthub.billing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BillingRulesTest {

    @Test
    void alertsAtEightyAndOneHundredPercent() {
        assertThat(BillingRules.alertLevel(3, 5)).isZero();
        assertThat(BillingRules.alertLevel(4, 5)).isEqualTo(80);
        assertThat(BillingRules.alertLevel(5, 5)).isEqualTo(100);
        assertThat(BillingRules.alertLevel(12, 10)).isEqualTo(100);
        assertThat(BillingRules.alertLevel(1_000_000, null)).isZero();
    }

    @Test
    void invoicingStartsAfterTheTrialOnAStableDayOfMonth() {
        LocalDate today = LocalDate.of(2026, 12, 10);
        assertThat(BillingRules.firstInvoiceDate(today, LocalDate.of(2026, 12, 20)))
                .isEqualTo(LocalDate.of(2026, 12, 21));
        assertThat(BillingRules.firstInvoiceDate(today, LocalDate.of(2026, 12, 1))).isEqualTo(today);
        assertThat(BillingRules.firstInvoiceDate(today, null)).isEqualTo(today);
        // Le 31 reviendrait à des dates différentes selon le mois : on prend le 28.
        assertThat(BillingRules.firstInvoiceDate(LocalDate.of(2027, 1, 31), null))
                .isEqualTo(LocalDate.of(2027, 1, 28));
    }

    @Test
    void vatIsRoundedToTheCent() {
        assertThat(BillingRules.tax(new BigDecimal("490"), new BigDecimal("20"))).isEqualByComparingTo("98.00");
        assertThat(BillingRules.tax(new BigDecimal("99.99"), new BigDecimal("20"))).isEqualByComparingTo("20.00");
    }
}
