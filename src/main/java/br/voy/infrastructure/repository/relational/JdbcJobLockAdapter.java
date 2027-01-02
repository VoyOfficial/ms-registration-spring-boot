package br.voy.infrastructure.repository.relational;

import br.voy.domain.ports.JobLockPort;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcJobLockAdapter implements JobLockPort {

    static final String LOCK_NAME = "jobs";

    private final JdbcTemplate jdbcTemplate;

    public JdbcJobLockAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean tryAcquire(String owner, Duration ttl) {
        LocalDateTime until = LocalDateTime.now().plus(ttl == null ? Duration.ofMinutes(45) : ttl);
        List<String> acquired =
                jdbcTemplate.query(
                        "INSERT INTO registration.job_lock (lock_name, locked_until, owner) VALUES (?, ?, ?) "
                                + "ON CONFLICT (lock_name) DO UPDATE SET locked_until = EXCLUDED.locked_until, owner = EXCLUDED.owner "
                                + "WHERE registration.job_lock.locked_until < ? "
                                + "RETURNING lock_name",
                        (rows, index) -> rows.getString(1),
                        LOCK_NAME,
                        Timestamp.valueOf(until),
                        owner,
                        Timestamp.valueOf(LocalDateTime.now()));
        return !acquired.isEmpty();
    }

    @Override
    public void release(String owner) {
        jdbcTemplate.update(
                "DELETE FROM registration.job_lock WHERE lock_name = ? AND owner = ?",
                LOCK_NAME,
                owner);
    }

    @Override
    public boolean expired() {
        List<Timestamp> rows =
                jdbcTemplate.query(
                        "SELECT locked_until FROM registration.job_lock WHERE lock_name = ?",
                        (result, index) -> result.getTimestamp(1),
                        LOCK_NAME);
        if (rows.isEmpty() || rows.get(0) == null) {
            return true;
        }
        return rows.get(0).toLocalDateTime().isBefore(LocalDateTime.now());
    }

    @Override
    public void releaseAll() {
        jdbcTemplate.update("DELETE FROM registration.job_lock WHERE lock_name = ?", LOCK_NAME);
    }
}
