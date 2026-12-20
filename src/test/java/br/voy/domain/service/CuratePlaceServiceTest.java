package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.CuratedPlaceRepository;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.RoleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CuratePlaceServiceTest {

    @Mock CurrentUserPort currentUserPort;

    @Mock RoleRepository roleRepository;

    @Mock CuratorRepository curatorRepository;

    @Mock CuratedPlaceRepository curatedPlaceRepository;

    @InjectMocks CuratePlaceService service;

    @Test
    @DisplayName("Active curator persists the place")
    void activeCuratorPersistsPlace() {
        Place saved = Place.builder().id(4L).name("Cafe do Largo").build();
        when(currentUserPort.getCurrentUserId()).thenReturn(8L);
        when(roleRepository.hasRole(8L, RoleName.CURATOR)).thenReturn(true);
        when(curatorRepository.isActive(8L)).thenReturn(true);
        when(curatedPlaceRepository.save("Cafe do Largo", -29.37, -50.87, 8L, "LOCAL", null))
                .thenReturn(saved);

        Place result = service.curate("Cafe do Largo", -29.37, -50.87, null, null);

        assertEquals(saved, result);
    }

    @Test
    @DisplayName("Missing caller is unauthenticated")
    void missingCallerIsUnauthenticated() {
        when(currentUserPort.getCurrentUserId()).thenReturn(null);

        assertThrows(
                UnauthenticatedException.class,
                () -> service.curate("Cafe do Largo", -29.37, -50.87, null, null));
        verify(curatedPlaceRepository, never())
                .save("Cafe do Largo", -29.37, -50.87, 8L, "LOCAL", null);
    }

    @Test
    @DisplayName("Inactive curator is forbidden")
    void inactiveCuratorIsForbidden() {
        when(currentUserPort.getCurrentUserId()).thenReturn(8L);
        when(roleRepository.hasRole(8L, RoleName.CURATOR)).thenReturn(true);
        when(curatorRepository.isActive(8L)).thenReturn(false);

        assertThrows(
                ForbiddenException.class,
                () -> service.curate("Cafe do Largo", -29.37, -50.87, null, null));
    }

    @Test
    @DisplayName("Authenticated user without CURATOR is forbidden")
    void userWithoutCuratorRoleIsForbidden() {
        when(currentUserPort.getCurrentUserId()).thenReturn(8L);
        when(roleRepository.hasRole(8L, RoleName.CURATOR)).thenReturn(false);

        assertThrows(
                ForbiddenException.class,
                () -> service.curate("Cafe do Largo", -29.37, -50.87, null, null));
    }
}
