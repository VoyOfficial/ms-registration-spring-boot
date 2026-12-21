package br.voy.domain.entity;

import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DiscoverSnapshot {

    private final String id;
    private final List<Long> placeIds;
    private final List<Long> lastResortIds;
    private final long expiresAtEpochMillis;
}
