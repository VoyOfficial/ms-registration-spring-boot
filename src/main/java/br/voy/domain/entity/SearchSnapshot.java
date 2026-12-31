package br.voy.domain.entity;

import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class SearchSnapshot {

    private final String id;
    private final List<Long> placeIds;
    private final long expiresAtEpochMillis;
}
