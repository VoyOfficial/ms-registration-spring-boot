package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.PlaceSource;
import org.springframework.stereotype.Component;

@Component
public class OsmExtractAdapter extends FileOpenDataAdapter {

    public OsmExtractAdapter() {
        super(PlaceSource.OSM, "opendata/osm-sample.json");
    }
}
