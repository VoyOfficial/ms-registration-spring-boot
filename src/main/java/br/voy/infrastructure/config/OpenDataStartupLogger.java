package br.voy.infrastructure.config;

import br.voy.domain.entity.JobName;
import br.voy.domain.repository.JobRunRepository;
import br.voy.domain.service.JobPipelineService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
public class OpenDataStartupLogger {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final JobPipelineService jobPipelineService;
    private final JobRunRepository jobRunRepository;
    private final boolean jobsEnabled;
    private final boolean liveEnabled;
    private final String osmUri;
    private final String fsqUri;
    private final String cadasturUri;

    public OpenDataStartupLogger(
            JobPipelineService jobPipelineService,
            JobRunRepository jobRunRepository,
            @Value("${voy.jobs.enabled:false}") boolean jobsEnabled,
            @Value("${voy.opendata.live-enabled:true}") boolean liveEnabled,
            @Value("${voy.opendata.osm.uri:}") String osmUri,
            @Value("${voy.opendata.fsq-os.uri:}") String fsqUri,
            @Value("${voy.opendata.cadastur.uri:}") String cadasturUri) {
        this.jobPipelineService = jobPipelineService;
        this.jobRunRepository = jobRunRepository;
        this.jobsEnabled = jobsEnabled;
        this.liveEnabled = liveEnabled;
        this.osmUri = osmUri;
        this.fsqUri = fsqUri;
        this.cadasturUri = cadasturUri;
    }

    @Order(Ordered.HIGHEST_PRECEDENCE + 1)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        boolean fresh = jobPipelineService.pipelineFresh();
        logger.info(
                "OPEN DATA STARTUP - jobs {} live {} osm {} fsq {} cadastur {} pipelineFresh {} lastPipeline {}",
                jobsEnabled ? "on" : "off",
                liveEnabled,
                mode(osmUri, liveEnabled),
                mode(fsqUri, false),
                mode(cadasturUri, false),
                fresh,
                latestPipelineStatus());
        if (!fresh) {
            logger.info("OPEN DATA STARTUP - pipeline stale");
        }
        if ("OFF".equals(mode(osmUri, liveEnabled))) {
            logger.info("OPEN DATA STARTUP - source OFF osm");
        }
    }

    private String latestPipelineStatus() {
        try {
            return jobRunRepository
                    .findLatest(JobName.PIPELINE)
                    .map(run -> run.getStatus().name())
                    .orElse("none");
        } catch (RuntimeException ex) {
            return "none";
        }
    }

    public static String mode(String uri, boolean live) {
        if (uri != null && !uri.isBlank()) {
            return "FILE";
        }
        return live ? "LIVE" : "OFF";
    }
}
