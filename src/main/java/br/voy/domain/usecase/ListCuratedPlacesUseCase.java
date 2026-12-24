package br.voy.domain.usecase;

import br.voy.domain.entity.Place;
import java.util.List;

public interface ListCuratedPlacesUseCase {

    List<Place> listMine();
}
