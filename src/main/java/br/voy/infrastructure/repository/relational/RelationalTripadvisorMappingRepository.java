package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.TripadvisorMapping;
import br.voy.domain.repository.TripadvisorMappingRepository;
import br.voy.infrastructure.model.TripadvisorMappingModel;
import br.voy.infrastructure.repository.jpa.TripadvisorMappingJpaRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalTripadvisorMappingRepository implements TripadvisorMappingRepository {

    private final TripadvisorMappingJpaRepository tripadvisorMappingJpaRepository;

    public RelationalTripadvisorMappingRepository(
            TripadvisorMappingJpaRepository tripadvisorMappingJpaRepository) {
        this.tripadvisorMappingJpaRepository = tripadvisorMappingJpaRepository;
    }

    @Override
    public TripadvisorMapping save(TripadvisorMapping mapping) {
        return tripadvisorMappingJpaRepository
                .save(TripadvisorMappingModel.fromDomain(mapping))
                .toDomain();
    }

    @Override
    public Optional<TripadvisorMapping> findByPlaceId(Long placeId) {
        return tripadvisorMappingJpaRepository
                .findById(placeId)
                .map(TripadvisorMappingModel::toDomain);
    }

    @Override
    public void deleteByPlaceId(Long placeId) {
        tripadvisorMappingJpaRepository.deleteById(placeId);
    }
}
