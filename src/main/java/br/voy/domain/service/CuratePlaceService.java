package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.CuratedPlaceRepository;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.usecase.CuratePlaceUseCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CuratePlaceService implements CuratePlaceUseCase {

    @Autowired private CurrentUserPort currentUserPort;

    @Autowired private RoleRepository roleRepository;

    @Autowired private CuratorRepository curatorRepository;

    @Autowired private CuratedPlaceRepository curatedPlaceRepository;

    @Override
    @Transactional
    public Place curate(
            String name, double latitude, double longitude, String verdict, String note) {
        Long userId = currentUserPort.getCurrentUserId();
        if (userId == null) {
            throw new UnauthenticatedException();
        }
        if (!roleRepository.hasRole(userId, RoleName.CURATOR)
                || !curatorRepository.isActive(userId)) {
            throw new ForbiddenException();
        }
        String storedVerdict = verdict == null || verdict.isBlank() ? "LOCAL" : verdict;
        return curatedPlaceRepository.save(name, latitude, longitude, userId, storedVerdict, note);
    }
}
