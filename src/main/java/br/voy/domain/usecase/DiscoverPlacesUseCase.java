package br.voy.domain.usecase;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;

public interface DiscoverPlacesUseCase {

    NearbyPlaces discover(
            Coordinates coordinates, Integer radiusMeters, String placeType, String nextPageToken);
}
