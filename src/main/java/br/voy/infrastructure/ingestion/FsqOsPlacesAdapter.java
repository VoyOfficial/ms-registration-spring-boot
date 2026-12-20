package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.PlaceSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FsqOsPlacesAdapter extends FileOpenDataAdapter {

    public FsqOsPlacesAdapter(@Value("${voy.opendata.fsq-os.uri:}") String uri) {
        super(PlaceSource.FSQ_OS, uri);
    }
}
