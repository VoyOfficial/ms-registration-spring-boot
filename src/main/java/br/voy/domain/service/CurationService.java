package br.voy.domain.service;

import br.voy.domain.entity.Curator;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceCuration;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.CuratorPlaceDuplicateException;
import br.voy.domain.exception.CuratorPlaceSourceInvalidException;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.PlacePersistenceConflictException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.PlaceCurationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.usecase.CurationUseCase;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CurationService implements CurationUseCase {

    private final CurrentUserPort currentUserPort;
    private final RoleRepository roleRepository;
    private final CuratorRepository curatorRepository;
    private final PlaceRepository placeRepository;
    private final PlaceSourceLinkRepository linkRepository;
    private final PlaceCurationRepository curationRepository;
    private final LocalScoreCalculator localScoreCalculator;
    private final LocalPlaceSignals localPlaceSignals;
    private final TouristHotspotRepository touristHotspotRepository;
    private final DestinationAssignment destinationAssignment;
    private final OwnBasePlaceMatcher ownBasePlaceMatcher;
    private final PublishedPlaceAddressMatcher publishedPlaceAddressMatcher;
    private final PublishedPlaceFinder publishedPlaceFinder;

    public CurationService(
            CurrentUserPort currentUserPort,
            RoleRepository roleRepository,
            CuratorRepository curatorRepository,
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            PlaceCurationRepository curationRepository,
            LocalScoreCalculator localScoreCalculator) {
        this(
                currentUserPort,
                roleRepository,
                curatorRepository,
                placeRepository,
                linkRepository,
                curationRepository,
                localScoreCalculator,
                new LocalPlaceSignals(localScoreCalculator),
                null,
                null,
                new OwnBasePlaceMatcher(placeRepository, linkRepository),
                new PublishedPlaceAddressMatcher(placeRepository),
                new PublishedPlaceFinder(
                        new OwnBasePlaceMatcher(placeRepository, linkRepository),
                        new PublishedPlaceAddressMatcher(placeRepository)));
    }

    @Autowired
    public CurationService(
            CurrentUserPort currentUserPort,
            RoleRepository roleRepository,
            CuratorRepository curatorRepository,
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            PlaceCurationRepository curationRepository,
            LocalScoreCalculator localScoreCalculator,
            LocalPlaceSignals localPlaceSignals,
            TouristHotspotRepository touristHotspotRepository,
            DestinationAssignment destinationAssignment,
            OwnBasePlaceMatcher ownBasePlaceMatcher,
            PublishedPlaceAddressMatcher publishedPlaceAddressMatcher,
            PublishedPlaceFinder publishedPlaceFinder) {
        this.currentUserPort = currentUserPort;
        this.roleRepository = roleRepository;
        this.curatorRepository = curatorRepository;
        this.placeRepository = placeRepository;
        this.linkRepository = linkRepository;
        this.curationRepository = curationRepository;
        this.localScoreCalculator = localScoreCalculator;
        this.localPlaceSignals = localPlaceSignals;
        this.touristHotspotRepository = touristHotspotRepository;
        this.destinationAssignment = destinationAssignment;
        this.ownBasePlaceMatcher = ownBasePlaceMatcher;
        this.publishedPlaceAddressMatcher = publishedPlaceAddressMatcher;
        this.publishedPlaceFinder = publishedPlaceFinder;
    }

    @Override
    public Place curate(Place incoming, String verdict, String note, String externalId) {
        Curator curator = requireActiveCurator();
        Place place = linkOrCreate(incoming, externalId);
        if (curationRepository
                .findByPlaceIdAndCuratorId(place.getId(), curator.getId())
                .isPresent()) {
            throw new CuratorPlaceDuplicateException();
        }
        String storedVerdict = verdict == null || verdict.isBlank() ? "LOCAL" : verdict.trim();
        boolean localProof = "LOCAL".equalsIgnoreCase(storedVerdict);
        var hotspots =
                touristHotspotRepository == null || place.getDestinationId() == null
                        ? List.<br.voy.domain.entity.TouristHotspot>of()
                        : touristHotspotRepository.findByDestinationId(place.getDestinationId());
        Place scored = place.toBuilder().local(place.isLocal() || localProof).build();
        var score = localScoreCalculator.calculate(localPlaceSignals.signals(scored, hotspots));
        Place saved =
                placeRepository.savePlace(
                        place.toBuilder()
                                .local(place.isLocal() || localProof)
                                .inObservation(localPlaceSignals.inObservation(scored, hotspots))
                                .origin(place.getOrigin())
                                .localScore(
                                        localProof ? score.getNormalized() : place.getLocalScore())
                                .localScoreSignals(
                                        localProof
                                                ? score.getSignalsJson()
                                                : place.getLocalScoreSignals())
                                .localScoreUpdatedAt(
                                        localProof
                                                ? LocalDateTime.now()
                                                : place.getLocalScoreUpdatedAt())
                                .build());
        curationRepository.save(
                PlaceCuration.builder()
                        .placeId(saved.getId())
                        .curatorId(curator.getId())
                        .verdict(storedVerdict)
                        .note(note)
                        .createdAt(LocalDateTime.now())
                        .build());
        return saved;
    }

    private Curator requireActiveCurator() {
        Long userId = currentUserPort.getCurrentUserId();
        if (userId == null) {
            throw new UnauthenticatedException();
        }
        if (!roleRepository.hasRole(userId, RoleName.CURATOR)) {
            throw new ForbiddenException();
        }
        return curatorRepository.findActiveByUserId(userId).orElseThrow(ForbiddenException::new);
    }

    private Place linkOrCreate(Place incoming, String externalId) {
        Optional<Place> existing = findExisting(incoming, externalId);
        if (existing.isPresent()) {
            Place current = existing.get();
            Place kept =
                    current.toBuilder()
                            .origin(
                                    current.getOrigin() == null
                                            ? incoming.getOrigin()
                                            : current.getOrigin())
                            .address(current.getAddress() == null ? "" : current.getAddress())
                            .build();
            return assignDestination(kept);
        }
        Place created =
                incoming.toBuilder()
                        .name(PlaceRowDefaults.name(incoming.getName()))
                        .address(PlaceRowDefaults.address(incoming.getAddress()))
                        .origin(PlaceOrigin.CURATOR)
                        .chain(false)
                        .local(false)
                        .visibility(
                                incoming.getVisibility() == null
                                        ? PlaceVisibility.PUBLISHED
                                        : incoming.getVisibility())
                        .build();
        Place saved = placeRepository.savePlace(assignDestination(created));
        saveSourceLink(saved, externalId);
        return saved;
    }

    private void saveSourceLink(Place place, String externalId) {
        if (linkRepository == null || externalId == null || !externalId.contains(":")) {
            return;
        }
        String[] parts = externalId.split(":", 2);
        if (parts[1].isBlank()) {
            return;
        }
        PlaceSource source = parseSource(parts[0]);
        if (linkRepository.findBySourceAndExternalId(source, parts[1]).isPresent()) {
            return;
        }
        linkRepository.save(
                PlaceSourceLink.builder()
                        .placeId(place.getId())
                        .source(source)
                        .externalId(parts[1])
                        .linkedAt(LocalDateTime.now())
                        .build());
    }

    private static PlaceSource parseSource(String raw) {
        try {
            return PlaceSource.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw new CuratorPlaceSourceInvalidException();
        }
    }

    private Place assignDestination(Place place) {
        if (destinationAssignment == null) {
            return place;
        }
        return destinationAssignment.assign(place);
    }

    private Optional<Place> findExisting(Place incoming, String externalId) {
        if (externalId != null && externalId.contains(":")) {
            String[] parts = externalId.split(":", 2);
            PlaceSource source = parseSource(parts[0]);
            Optional<PlaceSourceLink> link =
                    linkRepository.findBySourceAndExternalId(source, parts[1]);
            if (link.isPresent()) {
                Optional<Place> linked = placeRepository.findPlaceById(link.get().getPlaceId());
                if (linked.isEmpty()) {
                    throw new PlacePersistenceConflictException();
                }
                Optional<Place> survivor = ownBasePlaceMatcher.canonicalPublished(linked.get());
                if (survivor.isEmpty()) {
                    throw new PlacePersistenceConflictException();
                }
                return survivor;
            }
        }
        if (publishedPlaceFinder != null) {
            return publishedPlaceFinder.nameThenAddress(incoming);
        }
        Optional<Place> named = ownBasePlaceMatcher.match(incoming);
        if (named.isPresent()) {
            return named;
        }
        if (publishedPlaceAddressMatcher == null) {
            return Optional.empty();
        }
        return publishedPlaceAddressMatcher.match(incoming);
    }
}
