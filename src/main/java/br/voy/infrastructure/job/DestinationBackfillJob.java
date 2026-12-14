package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.DestinationAssignment;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class DestinationBackfillJob {

    private final PlaceRepository placeRepository;
    private final DestinationAssignment destinationAssignment;

    public DestinationBackfillJob(
            PlaceRepository placeRepository, DestinationAssignment destinationAssignment) {
        this.placeRepository = placeRepository;
        this.destinationAssignment = destinationAssignment;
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
}
