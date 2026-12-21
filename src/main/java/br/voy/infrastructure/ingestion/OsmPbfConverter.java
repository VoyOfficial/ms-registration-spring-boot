package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import crosby.binary.osmosis.OsmosisReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.openstreetmap.osmosis.core.container.v0_6.EntityContainer;
import org.openstreetmap.osmosis.core.domain.v0_6.Entity;
import org.openstreetmap.osmosis.core.domain.v0_6.EntityType;
import org.openstreetmap.osmosis.core.domain.v0_6.Node;
import org.openstreetmap.osmosis.core.domain.v0_6.Relation;
import org.openstreetmap.osmosis.core.domain.v0_6.RelationMember;
import org.openstreetmap.osmosis.core.domain.v0_6.Tag;
import org.openstreetmap.osmosis.core.domain.v0_6.Way;
import org.openstreetmap.osmosis.core.domain.v0_6.WayNode;
import org.openstreetmap.osmosis.core.task.v0_6.Sink;

final class OsmPbfConverter {

    private OsmPbfConverter() {}

    static List<OpenPlaceRecord> parse(byte[] payload, String location) {
        Path temp = null;
        try {
            temp = Files.createTempFile("osm-extract-", ".osm.pbf");
            Files.write(temp, payload);
            return read(temp);
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: " + location, ex);
        } finally {
            deleteQuietly(temp);
        }
    }

    private static List<OpenPlaceRecord> read(Path file) {
        Collector collector = new Collector();
        OsmosisReader reader = new OsmosisReader(file.toFile());
        reader.setSink(collector);
        reader.run();
        return collector.records();
    }

    private static void deleteQuietly(Path temp) {
        if (temp == null) {
            return;
        }
        try {
            Files.deleteIfExists(temp);
        } catch (IOException ex) {
            temp.toFile().deleteOnExit();
        }
    }

    private static final class Collector implements Sink {

        private final Map<Long, double[]> nodeCoordinates = new HashMap<>();
        private final List<Pending> pending = new ArrayList<>();

        @Override
        public void initialize(Map<String, Object> metaData) {
            // Osmosis requires the sink lifecycle; the extract itself carries no job metadata.
        }

        @Override
        public void process(EntityContainer entityContainer) {
            Entity entity = entityContainer.getEntity();
            if (entity instanceof Node) {
                Node node = (Node) entity;
                nodeCoordinates.put(
                        node.getId(), new double[] {node.getLatitude(), node.getLongitude()});
                pending.add(Pending.node(node));
                return;
            }
            if (entity instanceof Way) {
                pending.add(Pending.way((Way) entity));
                return;
            }
            if (entity instanceof Relation) {
                pending.add(Pending.relation((Relation) entity));
            }
        }

        @Override
        public void complete() {
            // Records are assembled after every entity is seen so ways can use node coordinates.
        }

        @Override
        public void close() {
            // Osmosis closes the sink after run(); coordinates stay in memory until records().
        }

        List<OpenPlaceRecord> records() {
            List<OpenPlaceRecord> records = new ArrayList<>();
            for (Pending item : pending) {
                OpenPlaceRecord record = item.toRecord(nodeCoordinates);
                if (record != null) {
                    records.add(record);
                }
            }
            return records;
        }
    }

    private static final class Pending {

        private final String externalId;
        private final Map<String, String> tags;
        private final Double latitude;
        private final Double longitude;
        private final List<Long> nodeIds;

        private Pending(
                String externalId,
                Map<String, String> tags,
                Double latitude,
                Double longitude,
                List<Long> nodeIds) {
            this.externalId = externalId;
            this.tags = tags;
            this.latitude = latitude;
            this.longitude = longitude;
            this.nodeIds = nodeIds;
        }

        static Pending node(Node node) {
            return new Pending(
                    "node/" + node.getId(),
                    tagsOf(node),
                    node.getLatitude(),
                    node.getLongitude(),
                    List.of());
        }

        static Pending way(Way way) {
            List<Long> ids = new ArrayList<>();
            for (WayNode wayNode : way.getWayNodes()) {
                ids.add(wayNode.getNodeId());
            }
            return new Pending("way/" + way.getId(), tagsOf(way), null, null, ids);
        }

        static Pending relation(Relation relation) {
            List<Long> ids = new ArrayList<>();
            for (RelationMember member : relation.getMembers()) {
                if (member.getMemberType() == EntityType.Node) {
                    ids.add(member.getMemberId());
                }
            }
            return new Pending("relation/" + relation.getId(), tagsOf(relation), null, null, ids);
        }

        OpenPlaceRecord toRecord(Map<Long, double[]> nodeCoordinates) {
            String name = tags.get("name");
            if (name == null || name.isBlank()) {
                return null;
            }
            double lat;
            double lon;
            if (latitude != null && longitude != null) {
                lat = latitude;
                lon = longitude;
            } else {
                double[] center = centroid(nodeCoordinates);
                if (center == null) {
                    return null;
                }
                lat = center[0];
                lon = center[1];
            }
            return OpenPlaceRecord.builder()
                    .externalId(externalId)
                    .name(name)
                    .latitude(lat)
                    .longitude(lon)
                    .category(OsmExtractAdapter.osmCategory(tags))
                    .address(OsmExtractAdapter.osmAddress(tags))
                    .source(PlaceSource.OSM)
                    .chain(OsmExtractAdapter.osmChain(tags))
                    .tripadvisorLocationId(OsmExtractAdapter.osmTripadvisor(tags))
                    .build();
        }

        private double[] centroid(Map<Long, double[]> nodeCoordinates) {
            double lat = 0;
            double lon = 0;
            int count = 0;
            for (Long nodeId : nodeIds) {
                double[] point = nodeCoordinates.get(nodeId);
                if (point == null) {
                    continue;
                }
                lat += point[0];
                lon += point[1];
                count++;
            }
            if (count == 0) {
                return null;
            }
            return new double[] {lat / count, lon / count};
        }

        private static Map<String, String> tagsOf(Entity entity) {
            Map<String, String> tags = new LinkedHashMap<>();
            for (Tag tag : entity.getTags()) {
                tags.put(tag.getKey(), tag.getValue());
            }
            return tags;
        }
    }
}
