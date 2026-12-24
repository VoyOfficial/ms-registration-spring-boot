package br.voy.infrastructure.repository.relational;

import br.voy.domain.ports.LocalScoreSignalsPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class JacksonLocalScoreSignalsAdapter implements LocalScoreSignalsPort {

    private static final ObjectMapper SIGNALS = new ObjectMapper();

    @Override
    public double hotspotOf(String localScoreSignals) {
        if (localScoreSignals == null || localScoreSignals.isBlank()) {
            return 0d;
        }
        try {
            JsonNode hotspot = SIGNALS.readTree(localScoreSignals).get("hotspot");
            if (hotspot == null || !hotspot.isNumber()) {
                return 0d;
            }
            return hotspot.asDouble();
        } catch (Exception ex) {
            return 0d;
        }
    }
}
