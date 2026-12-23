package br.voy.domain.service;

import br.voy.domain.entity.Curator;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.RoleName;
import br.voy.domain.entity.TripadvisorMapping;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.TripadvisorMappingPlaceNotFoundException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.repository.TripadvisorMappingRepository;
import br.voy.domain.usecase.TripadvisorMappingUseCase;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TripadvisorMappingService implements TripadvisorMappingUseCase {

    private final CurrentUserPort currentUserPort;
    private final RoleRepository roleRepository;
    private final CuratorRepository curatorRepository;
    private final PlaceRepository placeRepository;
    private final TripadvisorMappingRepository mappingRepository;
    private final OwnBasePlaceMatcher ownBasePlaceMatcher;

    public TripadvisorMappingService(
            CurrentUserPort currentUserPort,
            RoleRepository roleRepository,
            CuratorRepository curatorRepository,
            PlaceRepository placeRepository,
            TripadvisorMappingRepository mappingRepository,
            OwnBasePlaceMatcher ownBasePlaceMatcher) {
        this.currentUserPort = currentUserPort;
        this.roleRepository = roleRepository;
        this.curatorRepository = curatorRepository;
        this.placeRepository = placeRepository;
        this.mappingRepository = mappingRepository;
        this.ownBasePlaceMatcher = ownBasePlaceMatcher;
    }

    public TripadvisorMapping correct(Long placeId, String tripadvisorLocationId) {
        requireActiveCurator();
        Place place =
                placeRepository
                        .findPlaceById(placeId)
                        .orElseThrow(TripadvisorMappingPlaceNotFoundException::new);
        Place survivor =
                ownBasePlaceMatcher
                        .canonicalPublished(place)
                        .orElseThrow(TripadvisorMappingPlaceNotFoundException::new);
        return mappingRepository.save(
                TripadvisorMapping.builder()
                        .placeId(survivor.getId())
                        .tripadvisorLocationId(tripadvisorLocationId.trim())
                        .origin("CURATOR")
                        .updatedAt(LocalDateTime.now())
                        .build());
    }

    public void fillFromSource(Long placeId, String tripadvisorLocationId, String origin) {
        if (placeId == null
                || tripadvisorLocationId == null
                || tripadvisorLocationId.isBlank()
                || mappingRepository == null) {
            return;
        }
        var existing = mappingRepository.findByPlaceId(placeId);
        if (existing.isPresent() && "CURATOR".equals(existing.get().getOrigin())) {
            return;
        }
        mappingRepository.save(
                TripadvisorMapping.builder()
                        .placeId(placeId)
                        .tripadvisorLocationId(tripadvisorLocationId.trim())
                        .origin(origin)
                        .updatedAt(LocalDateTime.now())
                        .build());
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
}
