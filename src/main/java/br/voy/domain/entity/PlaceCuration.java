package br.voy.domain.entity;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class PlaceCuration {

    private final Long id;
    private final Long placeId;
    private final Long curatorId;
    private final String verdict;
    private final String note;
    private final LocalDateTime createdAt;
}
