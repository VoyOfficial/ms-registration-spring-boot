package br.voy.infrastructure.config;

import br.voy.domain.entity.JobName;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.JobRunRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component("openData")
public class OpenDataHealthIndicator implements HealthIndicator {

    private final JdbcTemplate jdbcTemplate;
    private final DestinationRepository destinationRepository;
    private final JobRunRepository jobRunRepository;
    private final boolean jobsEnabled;
    private final boolean liveEnabled;
    private final String osmUri;
    private final String fsqUri;
    private final String cadasturUri;

    public OpenDataHealthIndicator(
            JdbcTemplate jdbcTemplate,
            DestinationRepository destinationRepository,
            JobRunRepository jobRunRepository,
            @Value("${voy.jobs.enabled:false}") boolean jobsEnabled,
            @Value("${voy.opendata.live-enabled:true}") boolean liveEnabled,
            @Value("${voy.opendata.osm.uri:}") String osmUri,
            @Value("${voy.opendata.fsq-os.uri:}") String fsqUri,
            @Value("${voy.opendata.cadastur.uri:}") String cadasturUri) {
        this.jdbcTemplate = jdbcTemplate;
        this.destinationRepository = destinationRepository;
        this.jobRunRepository = jobRunRepository;
        this.jobsEnabled = jobsEnabled;
        this.liveEnabled = liveEnabled;
        this.osmUri = osmUri;
        this.fsqUri = fsqUri;
        this.cadasturUri = cadasturUri;
    }

    @Override
    public Health health() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("jobsEnabled", jobsEnabled);
        details.put("liveEnabled", liveEnabled);
        details.put("osmMode", OpenDataStartupLogger.mode(osmUri, liveEnabled));
        details.put("fsqMode", OpenDataStartupLogger.mode(fsqUri, false));
        details.put("cadasturMode", OpenDataStartupLogger.mode(cadasturUri, false));
        details.put("destinations", destinationRepository.findAll().size());
        details.put("origins", originCounts());
        try {
            jobRunRepository
                    .findLatestSucceeded(JobName.PIPELINE)
                    .ifPresent(
                            run ->
                                    details.put(
                                            "lastPipelineSuccess",
                                            run.getFinishedAt() == null
                                                    ? null
                                                    : run.getFinishedAt().toString()));
        } catch (RuntimeException ignored) {
            details.put("lastPipelineSuccess", null);
        }
        return Health.up().withDetails(details).build();
    }

    private Map<String, Integer> originCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("OSM", 0);
        counts.put("FSQ_OS", 0);
        counts.put("CADASTUR", 0);
        counts.put("CURATOR", 0);
        counts.put("GOOGLE", 0);
        try {
            jdbcTemplate.query(
                    "SELECT origin, COUNT(*) FROM registration.place WHERE merged_into_id IS NULL GROUP BY origin",
                    rows -> {
                        String origin = rows.getString(1);
                        if (origin != null) {
                            counts.put(origin, rows.getInt(2));
                        }
                    });
        } catch (RuntimeException ignored) {
            return counts;
        }
        return counts;
    }
}
