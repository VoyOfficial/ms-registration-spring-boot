package br.voy.domain.usecase;

import br.voy.domain.entity.TripadvisorMapping;

public interface TripadvisorMappingUseCase {

    TripadvisorMapping correct(Long placeId, String tripadvisorLocationId);
}
