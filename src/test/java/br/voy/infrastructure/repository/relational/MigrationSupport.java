package br.voy.infrastructure.repository.relational;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

final class MigrationSupport {

    private MigrationSupport() {}

    static void apply(Connection connection, String script) throws Exception {
        String sql = read(script);
        for (String raw : sql.split(";")) {
            String statement = raw.trim();
            if (statement.isEmpty()) {
                continue;
            }
            try (Statement jdbc = connection.createStatement()) {
                jdbc.execute(statement);
            }
        }
    }

    static String read(String script) throws Exception {
        try (InputStream in =
                MigrationSupport.class.getResourceAsStream("/db/migration/" + script)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
