package br.voy.domain.usecase;

import br.voy.domain.entity.Place;

public interface CurationUseCase {

    Place curate(Place place, String verdict, String note, String externalId);

    java.util.List<Place> listMine();
}
