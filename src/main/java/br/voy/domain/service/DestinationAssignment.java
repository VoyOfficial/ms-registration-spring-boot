package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.repository.DestinationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DestinationAssignment {

    private final DestinationRepository destinationRepository;
    private final DestinationResolver destinationResolver;

    @Autowired
    public DestinationAssignment(
            DestinationRepository destinationRepository, DestinationResolver destinationResolver) {
        this.destinationRepository = destinationRepository;
        this.destinationResolver = destinationResolver;
    }

    public Place assign(Place place) {
        if (place == null || place.getDestinationId() != null || destinationRepository == null) {
            return place;
        }
        Destination match =
                destinationResolver.resolve(
                        place.getLatitude(), place.getLongitude(), destinationRepository.findAll());
        if (match == null || match.getId() == null) {
            return place;
        }
        return place.toBuilder().destinationId(match.getId()).build();
    }
}
