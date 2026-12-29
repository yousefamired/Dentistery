package com.dentistry.billing.internal;

import java.util.Locale;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The next receipt number. The update locks the counter until the transaction ends, so the second of two people waits
 * for the first. If issuing fails, the counter goes back too: no gaps and no doubles. (A database sequence would be
 * faster, but it leaves a gap after every failure.)
 */
@Repository
class ReceiptNumberRepository {

    private final JdbcClient jdbc;

    ReceiptNumberRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String take() {
        long number = jdbc.sql("update receipt_counter set next_number = next_number + 1 where id = 1 returning next_number - 1")
                .query(Long.class).single();
        return String.format(Locale.ROOT, "%05d", number); // ROOT: an Arabic computer would write ٠٠٠٠١
    }
}
