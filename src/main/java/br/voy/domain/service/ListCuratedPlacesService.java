package br.voy.domain.service;

import br.voy.domain.entity.Curator;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceCuration;
import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.PlaceCurationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.usecase.ListCuratedPlacesUseCase;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ListCuratedPlacesService implements ListCuratedPlacesUseCase {

    private final CurrentUserPort currentUserPort;
    private final RoleRepository roleRepository;
    private final CuratorRepository curatorRepository;
    private final PlaceRepository placeRepository;
    private final PlaceCurationRepository curationRepository;

    public ListCuratedPlacesService(
            CurrentUserPort currentUserPort,
            RoleRepository roleRepository,
            CuratorRepository curatorRepository,
            PlaceRepository placeRepository,
            PlaceCurationRepository curationRepository) {
        this.currentUserPort = currentUserPort;
        this.roleRepository = roleRepository;
        this.curatorRepository = curatorRepository;
        this.placeRepository = placeRepository;
        this.curationRepository = curationRepository;
    }

    @Override
    public List<Place> listMine() {
        Curator curator = requireActiveCurator();
        List<Long> ids = new ArrayList<>();
        for (PlaceCuration curation : curationRepository.findByCuratorId(curator.getId())) {
            if (curation.getPlaceId() != null) {
                ids.add(curation.getPlaceId());
            }
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        return placeRepository.findPlacesByIds(ids);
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
