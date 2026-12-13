package br.voy.domain.entity;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class PlaceSourceLink {

    private final Long id;
    private final Long placeId;
    private final PlaceSource source;
    private final String externalId;
    private final Double confidence;
    private final LocalDateTime linkedAt;
}
