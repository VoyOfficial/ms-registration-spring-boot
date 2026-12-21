package br.voy.domain.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class TouristHotspot {

    private final Long id;
    private final Long destinationId;
    private final String name;
    private final double latitude;
    private final double longitude;
    private final int radiusMeters;
    private final double weight;
    private final String source;
}
