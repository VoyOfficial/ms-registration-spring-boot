package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.PlaceSource;
import org.springframework.stereotype.Component;

@Component
public class FsqOsPlacesAdapter extends FileOpenDataAdapter {

    public FsqOsPlacesAdapter() {
        super(PlaceSource.FSQ_OS, "opendata/fsq-os-sample.json");
    }
}
