package br.voy.infrastructure.repository.relational;

import br.voy.domain.ports.DestinationQuotaPort;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDestinationQuotaAdapter implements DestinationQuotaPort {

    private static final String UPSERT =
            "INSERT INTO registration.google_call_usage (destination_id, usage_date, calls) "
                    + "VALUES (?, ?, 1) "
                    + "ON CONFLICT (destination_id, usage_date) DO UPDATE "
                    + "SET calls = registration.google_call_usage.calls + 1 "
                    + "WHERE registration.google_call_usage.calls < ? "
                    + "RETURNING calls";

    private final JdbcTemplate jdbcTemplate;

    public JdbcDestinationQuotaAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean tryConsume(long destinationId, LocalDate usageDate, int limit) {
        if (limit <= 0) {
            return false;
        }
        List<Integer> consumed =
                jdbcTemplate.query(
                        UPSERT, (rows, index) -> rows.getInt(1), destinationId, usageDate, limit);
        return !consumed.isEmpty();
    }
}
