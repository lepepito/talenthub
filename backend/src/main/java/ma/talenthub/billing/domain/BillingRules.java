package ma.talenthub.billing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Calculs de la facturation, sans accès aux données. */
final class BillingRules {

    /** Premier seuil d'alerte, en pourcentage de la limite. */
    static final int WARNING = 80;

    private BillingRules() {
    }

    /** 100 si la limite est atteinte, 80 si elle est proche, 0 sinon (ou si elle est illimitée). */
    static int alertLevel(long used, Integer limit) {
        if (limit == null) {
            return 0;
        }
        if (used >= limit) {
            return 100;
        }
        return used * 100 >= (long) limit * WARNING ? WARNING : 0;
    }

    /**
     * Premier jour facturé : aujourd'hui, ou le lendemain de la fin de l'essai s'il court encore. Le
     * jour est ramené à 28 au plus, pour que les mois suivants tombent toujours à la même date.
     */
    static LocalDate firstInvoiceDate(LocalDate today, LocalDate trialEndsOn) {
        LocalDate start = trialEndsOn != null && !today.isAfter(trialEndsOn) ? trialEndsOn.plusDays(1) : today;
        return start.getDayOfMonth() > 28 ? start.withDayOfMonth(28) : start;
    }

    static BigDecimal tax(BigDecimal amount, BigDecimal rate) {
        return amount.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }
}
