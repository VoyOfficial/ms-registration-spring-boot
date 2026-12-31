package br.voy.domain.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class MunicipalBoundary {

    private final String relationId;
    private final String name;
    private final double centroidLatitude;
    private final double centroidLongitude;
    private final String polygonGeoJson;
}
