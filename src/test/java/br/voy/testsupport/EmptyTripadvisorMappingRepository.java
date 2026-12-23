package br.voy.testsupport;

import br.voy.domain.entity.TripadvisorMapping;
import br.voy.domain.repository.TripadvisorMappingRepository;
import java.util.Optional;

public class EmptyTripadvisorMappingRepository implements TripadvisorMappingRepository {

    @Override
    public TripadvisorMapping save(TripadvisorMapping mapping) {
        return mapping;
    }

    @Override
    public Optional<TripadvisorMapping> findByPlaceId(Long placeId) {
        return Optional.empty();
    }

    @Override
    public void deleteByPlaceId(Long placeId) {}
}
