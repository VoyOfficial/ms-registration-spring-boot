package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.PlaceSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OsmExtractAdapter extends FileOpenDataAdapter {

    public OsmExtractAdapter(@Value("${voy.opendata.osm.uri:}") String uri) {
        super(PlaceSource.OSM, uri);
    }
}
