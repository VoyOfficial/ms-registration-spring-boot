package br.voy.domain.entity;

public enum JobName {
    OPEN_DATA_SYNC("open-data-sync"),
    CADASTUR_SYNC("cadastur-sync"),
    ENTITY_RESOLUTION("entity-resolution"),
    DESTINATION_BACKFILL("destination-backfill"),
    TOURIST_HOTSPOT("tourist-hotspot"),
    LOCAL_SCORE("local-score"),
    COVERAGE_REPORT("coverage-report"),
    GOOGLE_REVALIDATION("google-revalidation"),
    PIPELINE("pipeline");

    private final String path;

    JobName(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    public static JobName fromPath(String value) {
        if (value == null) {
            return null;
        }
        for (JobName name : values()) {
            if (name.path.equals(value) || name.name().equalsIgnoreCase(value)) {
                return name;
            }
        }
        return null;
    }
}
