package br.voy.infrastructure.agents.tripadvisor;

import br.voy.domain.ports.TripadvisorPort;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class TripadvisorScoreAdapter implements TripadvisorPort {

    @Override
    public Optional<Double> scoreOnly(String locationId) {
        return Optional.empty();
    }
}
