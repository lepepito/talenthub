package ma.talenthub.billing.domain;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Numéros « TH-2026-000001 », continus : un numéro n'est consommé que si la facture est enregistrée. */
@Component
class InvoiceNumbers {

    private final JdbcClient jdbc;

    InvoiceNumbers(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    String next(int year) {
        int value = jdbc.sql("""
                        insert into invoice_counter (year, last) values (:year, 1)
                        on conflict (year) do update set last = invoice_counter.last + 1
                        returning last""")
                .param("year", year)
                .query(Integer.class)
                .single();
        return "TH-%d-%06d".formatted(year, value);
    }
}
