package br.voy.domain.ports;

import java.util.Optional;

public interface TripadvisorPort {

    Optional<Double> scoreOnly(String locationId);
}
