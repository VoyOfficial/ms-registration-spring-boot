package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobRun;
import br.voy.domain.entity.JobRunStatus;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.repository.JobRunRepository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcJobRunAdapter implements JobRunRepository {

    private static final RowMapper<JobRun> MAPPER =
            (rows, index) ->
                    JobRun.builder()
                            .id(rows.getLong("id"))
                            .jobName(JobName.valueOf(rows.getString("job_name")))
                            .trigger(JobTrigger.valueOf(rows.getString("trigger")))
                            .status(JobRunStatus.valueOf(rows.getString("status")))
                            .startedAt(toTime(rows.getTimestamp("started_at")))
                            .finishedAt(toTime(rows.getTimestamp("finished_at")))
                            .createdCount(rows.getInt("created_count"))
                            .errorMessage(rows.getString("error_message"))
                            .build();

    private final JdbcTemplate jdbcTemplate;

    public JdbcJobRunAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public JobRun save(JobRun run) {
        if (run.getId() == null) {
            Long id =
                    jdbcTemplate.queryForObject(
                            "INSERT INTO registration.job_run "
                                    + "(job_name, trigger, status, started_at, finished_at, created_count, error_message) "
                                    + "VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id",
                            Long.class,
                            run.getJobName().name(),
                            run.getTrigger().name(),
                            run.getStatus().name(),
                            Timestamp.valueOf(run.getStartedAt()),
                            run.getFinishedAt() == null
                                    ? null
                                    : Timestamp.valueOf(run.getFinishedAt()),
                            run.getCreatedCount(),
                            trim(run.getErrorMessage()));
            return run.toBuilder().id(id).build();
        }
        jdbcTemplate.update(
                "UPDATE registration.job_run SET status = ?, finished_at = ?, created_count = ?, error_message = ? WHERE id = ?",
                run.getStatus().name(),
                run.getFinishedAt() == null ? null : Timestamp.valueOf(run.getFinishedAt()),
                run.getCreatedCount(),
                trim(run.getErrorMessage()),
                run.getId());
        return run;
    }

    @Override
    public Optional<JobRun> findById(Long id) {
        List<JobRun> rows =
                jdbcTemplate.query("SELECT * FROM registration.job_run WHERE id = ?", MAPPER, id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public Optional<JobRun> findLatest(JobName jobName) {
        List<JobRun> rows =
                jdbcTemplate.query(
                        "SELECT * FROM registration.job_run WHERE job_name = ? ORDER BY started_at DESC, id DESC LIMIT 1",
                        MAPPER,
                        jobName.name());
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public List<JobRun> findLatestPerJob() {
        List<JobRun> latest = new ArrayList<>();
        for (JobName name : JobName.values()) {
            findLatest(name).ifPresent(latest::add);
        }
        return latest;
    }

    @Override
    public Optional<JobRun> findLatestSucceeded(JobName jobName) {
        List<JobRun> rows =
                jdbcTemplate.query(
                        "SELECT * FROM registration.job_run WHERE job_name = ? AND status = 'SUCCEEDED' "
                                + "ORDER BY finished_at DESC NULLS LAST, id DESC LIMIT 1",
                        MAPPER,
                        jobName.name());
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public int failStaleRunning(LocalDateTime cutoff, String errorMessage) {
        return jdbcTemplate.update(
                "UPDATE registration.job_run SET status = 'FAILED', finished_at = ?, error_message = ? "
                        + "WHERE status = 'RUNNING' AND started_at < ?",
                Timestamp.valueOf(LocalDateTime.now()),
                trim(errorMessage),
                Timestamp.valueOf(cutoff));
    }

    @Override
    public int failAllRunning(String errorMessage) {
        return jdbcTemplate.update(
                "UPDATE registration.job_run SET status = 'FAILED', finished_at = ?, error_message = ? "
                        + "WHERE status = 'RUNNING'",
                Timestamp.valueOf(LocalDateTime.now()),
                trim(errorMessage));
    }

    private static LocalDateTime toTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private static String trim(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
