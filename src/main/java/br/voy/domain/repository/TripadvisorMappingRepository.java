package br.voy.domain.repository;

import br.voy.domain.entity.TripadvisorMapping;
import java.util.Optional;

public interface TripadvisorMappingRepository {

    TripadvisorMapping save(TripadvisorMapping mapping);

    Optional<TripadvisorMapping> findByPlaceId(Long placeId);

    void deleteByPlaceId(Long placeId);
}
