package br.voy.domain.usecase;

import br.voy.domain.entity.Place;

public interface CuratePlaceUseCase {

    Place curate(String name, double latitude, double longitude, String verdict, String note);
}
