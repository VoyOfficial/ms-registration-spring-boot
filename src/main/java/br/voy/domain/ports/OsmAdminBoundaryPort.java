package br.voy.domain.ports;

import br.voy.domain.entity.MunicipalBoundary;
import java.util.Optional;

public interface OsmAdminBoundaryPort {

    Optional<MunicipalBoundary> findMunicipality(double latitude, double longitude);
}
