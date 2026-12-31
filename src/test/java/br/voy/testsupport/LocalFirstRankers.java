package br.voy.testsupport;

import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.service.LocalFirstRanker;
import br.voy.domain.service.LocalPlaceSignals;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.domain.service.OwnBaseProvenance;
import br.voy.domain.service.VisitPlacePolicy;
import java.util.List;

public final class LocalFirstRankers {

    private LocalFirstRankers() {}

    public static LocalFirstRanker create() {
        LocalScoreCalculator calculator = new LocalScoreCalculator();
        return new LocalFirstRanker(
                new VisitPlacePolicy(),
                new OwnBaseProvenance(),
                new LocalPlaceSignals(calculator),
                calculator,
                new EmptyPlaceSourceLinkRepository(),
                new TouristHotspotRepository() {
                    @Override
                    public List<TouristHotspot> findAll() {
                        return List.of();
                    }

                    @Override
                    public TouristHotspot save(TouristHotspot hotspot) {
                        return hotspot;
                    }

                    @Override
                    public void deleteOsmDerivedByDestinationId(Long destinationId) {}
                });
    }
}
