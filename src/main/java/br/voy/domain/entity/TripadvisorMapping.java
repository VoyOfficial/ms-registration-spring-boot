package br.voy.domain.entity;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class TripadvisorMapping {

    private final Long placeId;
    private final String tripadvisorLocationId;
    private final String origin;
    private final LocalDateTime updatedAt;
}
