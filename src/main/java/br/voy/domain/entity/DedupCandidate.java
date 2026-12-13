package br.voy.domain.entity;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class DedupCandidate {

    private final Long id;
    private final Long placeAId;
    private final Long placeBId;
    private final Long placeLowId;
    private final Long placeHighId;
    private final double score;
    private final DedupState state;
    private final LocalDateTime createdAt;
    private final Long resolvedBy;
    private final LocalDateTime resolvedAt;

    public static long low(long left, long right) {
        return Math.min(left, right);
    }

    public static long high(long left, long right) {
        return Math.max(left, right);
    }
}
