package br.voy.infrastructure.ingestion;

import blue.strategic.parquet.ParquetWriter;
import crosby.binary.file.BlockOutputStream;
import crosby.binary.osmosis.OsmosisSerializer;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.parquet.schema.MessageType;
import org.apache.parquet.schema.MessageTypeParser;
import org.openstreetmap.osmosis.core.container.v0_6.NodeContainer;
import org.openstreetmap.osmosis.core.domain.v0_6.CommonEntityData;
import org.openstreetmap.osmosis.core.domain.v0_6.Node;
import org.openstreetmap.osmosis.core.domain.v0_6.OsmUser;
import org.openstreetmap.osmosis.core.domain.v0_6.Tag;

public final class NativeOpenDataFixtures {

    private NativeOpenDataFixtures() {}

    public static Path osmPbf() throws IOException {
        Path file = Files.createTempFile("osm-native-", ".osm.pbf");
        try (OutputStream output = Files.newOutputStream(file)) {
            BlockOutputStream blocks = new BlockOutputStream(output);
            OsmosisSerializer serializer = new OsmosisSerializer(blocks);
            serializer.initialize(Map.of());
            serializer.process(
                    new NodeContainer(
                            node(
                                    301L,
                                    -29.378,
                                    -50.876,
                                    List.of(
                                            new Tag("name", "Lago PBF"),
                                            new Tag("tourism", "attraction"),
                                            new Tag("brand", "Parque"),
                                            new Tag("ref:tripadvisor", "d301"),
                                            new Tag("addr:street", "Av. PBF")))));
            serializer.process(
                    new NodeContainer(
                            node(
                                    302L,
                                    -29.379,
                                    -50.877,
                                    List.of(
                                            new Tag("name", "Mirante PBF"),
                                            new Tag("tourism", "viewpoint")))));
            serializer.complete();
            blocks.close();
        }
        file.toFile().deleteOnExit();
        return file;
    }

    public static Path osmPbfWithZeroNode() throws IOException {
        Path file = Files.createTempFile("osm-zero-", ".osm.pbf");
        try (OutputStream output = Files.newOutputStream(file)) {
            BlockOutputStream blocks = new BlockOutputStream(output);
            OsmosisSerializer serializer = new OsmosisSerializer(blocks);
            serializer.initialize(Map.of());
            serializer.process(
                    new NodeContainer(
                            node(301L, -29.378, -50.876, List.of(new Tag("name", "Lago PBF")))));
            serializer.process(
                    new NodeContainer(
                            node(302L, -29.379, -50.877, List.of(new Tag("name", "Mirante PBF")))));
            serializer.process(
                    new NodeContainer(node(303L, 0d, 0d, List.of(new Tag("name", "Zero PBF")))));
            serializer.complete();
            blocks.close();
        }
        file.toFile().deleteOnExit();
        return file;
    }

    public static Path fsqParquet() throws IOException {
        Path file = Files.createTempFile("fsq-os-native-", ".parquet");
        MessageType schema =
                MessageTypeParser.parseMessageType(
                        "message fsq {"
                                + " required binary fsq_place_id (UTF8);"
                                + " required binary name (UTF8);"
                                + " required double latitude;"
                                + " required double longitude;"
                                + " optional binary address (UTF8);"
                                + " repeated binary fsq_category_labels (UTF8);"
                                + " repeated binary chains (UTF8);"
                                + " optional binary tripadvisor_id (UTF8);"
                                + "}");
        try (ParquetWriter<Map<String, Object>> writer =
                ParquetWriter.writeFile(
                        schema, file.toFile(), NativeOpenDataFixtures::writeFsqRow)) {
            writer.write(
                    Map.of(
                            "fsq_place_id",
                            "fsq-parquet-1",
                            "name",
                            "Rede Parquet",
                            "latitude",
                            -29.361,
                            "longitude",
                            -50.861,
                            "address",
                            "Rua Parquet",
                            "labels",
                            List.of("Bakery"),
                            "chains",
                            List.of("Padaria Rede"),
                            "tripadvisor_id",
                            "d401"));
            writer.write(
                    Map.of(
                            "fsq_place_id",
                            "fsq-parquet-2",
                            "name",
                            "Padaria Parquet Livre",
                            "latitude",
                            -29.362,
                            "longitude",
                            -50.862,
                            "address",
                            "Rua Livre",
                            "labels",
                            List.of("Bakery"),
                            "chains",
                            List.of(),
                            "tripadvisor_id",
                            ""));
        }
        file.toFile().deleteOnExit();
        return file;
    }

    public static Path fsqParquetBadCoordinate() throws IOException {
        Path file = Files.createTempFile("fsq-os-bad-", ".parquet");
        MessageType schema =
                MessageTypeParser.parseMessageType(
                        "message fsq {"
                                + " required binary fsq_place_id (UTF8);"
                                + " required binary name (UTF8);"
                                + " required binary latitude (UTF8);"
                                + " required binary longitude (UTF8);"
                                + " optional binary address (UTF8);"
                                + " repeated binary fsq_category_labels (UTF8);"
                                + " repeated binary chains (UTF8);"
                                + " optional binary tripadvisor_id (UTF8);"
                                + "}");
        try (ParquetWriter<Map<String, Object>> writer =
                ParquetWriter.writeFile(
                        schema, file.toFile(), NativeOpenDataFixtures::writeFsqRow)) {
            writer.write(
                    Map.of(
                            "fsq_place_id",
                            "fsq-parquet-bad",
                            "name",
                            "Bad Coord",
                            "latitude",
                            "not-a-number",
                            "longitude",
                            "-50.861",
                            "address",
                            "Rua Bad",
                            "labels",
                            List.of("Bakery"),
                            "chains",
                            List.of(),
                            "tripadvisor_id",
                            ""));
            writer.write(
                    Map.of(
                            "fsq_place_id",
                            "fsq-parquet-ok",
                            "name",
                            "Good Coord",
                            "latitude",
                            "-29.361",
                            "longitude",
                            "-50.861",
                            "address",
                            "Rua Ok",
                            "labels",
                            List.of("Bakery"),
                            "chains",
                            List.of(),
                            "tripadvisor_id",
                            ""));
        }
        file.toFile().deleteOnExit();
        return file;
    }

    private static void writeFsqRow(
            Map<String, Object> row, blue.strategic.parquet.ValueWriter out) {
        out.write("fsq_place_id", row.get("fsq_place_id"));
        out.write("name", row.get("name"));
        out.write("latitude", row.get("latitude"));
        out.write("longitude", row.get("longitude"));
        out.write("address", row.get("address"));
        @SuppressWarnings("unchecked")
        List<String> labels = (List<String>) row.get("labels");
        for (String label : labels) {
            out.write("fsq_category_labels", label);
        }
        @SuppressWarnings("unchecked")
        List<String> chains = (List<String>) row.get("chains");
        for (String chain : chains) {
            out.write("chains", chain);
        }
        String tripadvisor = (String) row.get("tripadvisor_id");
        if (tripadvisor != null && !tripadvisor.isBlank()) {
            out.write("tripadvisor_id", tripadvisor);
        }
    }

    private static Node node(long id, double lat, double lon, List<Tag> tags) {
        return new Node(new CommonEntityData(id, 1, new Date(), OsmUser.NONE, 0L, tags), lat, lon);
    }
}
