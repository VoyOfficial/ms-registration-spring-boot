package br.voy.domain.entity;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class MergeResult {

    private final Place survivor;
    private final Place merged;
    private final List<PlaceSourceLink> links;
}
