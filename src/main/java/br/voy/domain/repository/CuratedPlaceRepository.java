package br.voy.domain.repository;

import br.voy.domain.entity.Place;

public interface CuratedPlaceRepository {

    Place save(
            String name,
            double latitude,
            double longitude,
            Long userId,
            String verdict,
            String note);
}
