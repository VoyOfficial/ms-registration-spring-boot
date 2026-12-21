package br.voy.domain.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class OpenPlaceRecord {

    private final String externalId;
    private final String name;
    private final double latitude;
    private final double longitude;
    private final String category;
    private final String address;
    private final PlaceSource source;
    private final boolean chain;
    private final String tripadvisorLocationId;
}
