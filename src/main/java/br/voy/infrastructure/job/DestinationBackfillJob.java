package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.DestinationAssignment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DestinationBackfillJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final PlaceRepository placeRepository;
    private final DestinationAssignment destinationAssignment;
    private JobScheduleRecorder jobScheduleRecorder;

    public DestinationBackfillJob(
            PlaceRepository placeRepository, DestinationAssignment destinationAssignment) {
        this.placeRepository = placeRepository;
        this.destinationAssignment = destinationAssignment;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setJobScheduleRecorder(JobScheduleRecorder jobScheduleRecorder) {
        this.jobScheduleRecorder = jobScheduleRecorder;
    }

    public int run() {
        int updated = 0;
        for (Place place : placeRepository.findPlacesMissingDestination()) {
            Place assigned = destinationAssignment.assign(place);
            if (assigned.getDestinationId() == null) {
                continue;
            }
            placeRepository.savePlace(assigned);
            updated++;
        }
        return updated;
    }

    @Scheduled(cron = "${voy.jobs.destination-backfill.cron:0 30 4 * * *}")
    public void scheduled() {
        if (jobScheduleRecorder != null) {
            jobScheduleRecorder.record(br.voy.domain.entity.JobName.DESTINATION_BACKFILL);
            return;
        }
        logger.info("DESTINATION BACKFILL JOB - updated {}", run());
    }
}
