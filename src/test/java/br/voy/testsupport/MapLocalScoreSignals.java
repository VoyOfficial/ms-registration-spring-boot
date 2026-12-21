package br.voy.testsupport;

import br.voy.domain.ports.LocalScoreSignalsPort;

public class MapLocalScoreSignals implements LocalScoreSignalsPort {

    @Override
    public double hotspotOf(String localScoreSignals) {
        if (localScoreSignals == null || localScoreSignals.isBlank()) {
            return 0d;
        }
        int key = localScoreSignals.indexOf("hotspot");
        if (key < 0) {
            return 0d;
        }
        int colon = localScoreSignals.indexOf(':', key);
        if (colon < 0) {
            return 0d;
        }
        int end = colon + 1;
        while (end < localScoreSignals.length()
                && (localScoreSignals.charAt(end) == ' ' || localScoreSignals.charAt(end) == '"')) {
            end++;
        }
        int stop = end;
        while (stop < localScoreSignals.length()
                && (Character.isDigit(localScoreSignals.charAt(stop))
                        || localScoreSignals.charAt(stop) == '.'
                        || localScoreSignals.charAt(stop) == '-')) {
            stop++;
        }
        if (stop == end) {
            return 0d;
        }
        return Double.parseDouble(localScoreSignals.substring(end, stop));
    }
}
