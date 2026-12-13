package br.voy.domain.entity;

public enum PlaceSource {
    OSM,
    FSQ_OS,
    CADASTUR,
    CURATOR,
    GOOGLE,
    TRIPADVISOR;

    public PlaceOrigin toOrigin() {
        if (this == TRIPADVISOR) {
            return null;
        }
        return PlaceOrigin.valueOf(name());
    }
}
