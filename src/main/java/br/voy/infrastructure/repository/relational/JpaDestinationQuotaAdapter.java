package br.voy.infrastructure.repository.relational;

import br.voy.domain.ports.DestinationQuotaPort;
import java.time.LocalDate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JpaDestinationQuotaAdapter implements DestinationQuotaPort {

    private static final String UPDATE =
            "UPDATE registration.google_call_usage SET calls = calls + 1 "
                    + "WHERE destination_id = ? AND usage_date = ? AND calls < ?";

    private static final String INSERT =
            "INSERT INTO registration.google_call_usage (destination_id, usage_date, calls) "
                    + "VALUES (?, ?, 1)";

    private final JdbcTemplate jdbcTemplate;

    public JpaDestinationQuotaAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean tryConsume(long destinationId, LocalDate usageDate, int limit) {
        if (limit <= 0) {
            return false;
        }
        int updated = jdbcTemplate.update(UPDATE, destinationId, usageDate, limit);
        if (updated == 1) {
            return true;
        }
        try {
            jdbcTemplate.update(INSERT, destinationId, usageDate);
            return true;
        } catch (DataIntegrityViolationException ex) {
            return jdbcTemplate.update(UPDATE, destinationId, usageDate, limit) == 1;
        }
    }
}
