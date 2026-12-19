package top.egon.cola.tianshi.liesi.starter;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import top.egon.cola.tianshi.liesi.infrastructure.config.LiesiSchemaInitializerConfiguration;
import top.egon.cola.tianshi.liesi.infrastructure.config.LiesiSchemaInitializerConfiguration.LiesiSchemaInitializer;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiesiSchemaInitializerTest {

    @Test
    void legacyMigrationLibraryIsAbsentFromClasspath() {
        String legacyClassName = String.join(".", "org", "flywaydb", "core", "Flyway");
        assertThatThrownBy(() -> Class.forName(legacyClassName))
                .isInstanceOf(ClassNotFoundException.class);
    }

    @Test
    void initializesFreshDatabaseIdempotentlyAndRecordsTrackingRows() {
        JdbcDataSource ds = createH2DataSource("liesi_fresh_" + UUID.randomUUID().toString().replace("-", ""));
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        LiesiSchemaInitializer initializer = new LiesiSchemaInitializer(
                ds, LiesiSchemaInitializerConfiguration.DEFAULT_MIGRATION_DIR);
        initializer.initializeSchema();

        List<String> applied = jdbc.queryForList(
                "SELECT script_name FROM liesi_schema_migrations ORDER BY script_name",
                String.class
        );
        assertThat(applied).containsExactly(
                "V1__init_liesi.sql",
                "V2__add_datascope_columns.sql"
        );

        Integer campaignCount = jdbc.queryForObject("SELECT COUNT(*) FROM ls_campaign", Integer.class);
        assertThat(campaignCount).isGreaterThanOrEqualTo(2);

        // V1 has non-idempotent INSERT INTO ls_campaign (id=1,2) without ON CONFLICT; re-run must skip cleanly!
        initializer.initializeSchema();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM liesi_schema_migrations", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void backfillsAndSkipsPreRecordedLegacyHistoryWithoutReExecutingNonIdempotentV1() {
        JdbcDataSource ds = createH2DataSource("liesi_legacy_" + UUID.randomUUID().toString().replace("-", ""));
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        // Simulate existing ziwei-test PostgreSQL schema where V1 was applied under flyway_schema_history_liesi
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
        populator.addScript(new ClassPathResource("db/migration/liesi/V1__init_liesi.sql"));
        populator.execute(ds);

        jdbc.execute("""
                CREATE TABLE flyway_schema_history_liesi (
                    installed_rank INT PRIMARY KEY,
                    script VARCHAR(1000) NOT NULL,
                    success BOOLEAN NOT NULL
                )
                """);
        jdbc.update("INSERT INTO flyway_schema_history_liesi (installed_rank, script, success) VALUES (1, 'V1__init_liesi.sql', TRUE)");
        jdbc.update("INSERT INTO flyway_schema_history_liesi (installed_rank, script, success) VALUES (2, 'V2__add_datascope_columns.sql', FALSE)");

        LiesiSchemaInitializer initializer = new LiesiSchemaInitializer(
                ds, LiesiSchemaInitializerConfiguration.DEFAULT_MIGRATION_DIR);
        initializer.initializeSchema();

        List<String> recorded = jdbc.queryForList(
                "SELECT script_name FROM liesi_schema_migrations ORDER BY script_name",
                String.class
        );
        assertThat(recorded).containsExactly(
                "V1__init_liesi.sql",
                "V2__add_datascope_columns.sql"
        );
        Integer orgColCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = 'ls_campaign' AND COLUMN_NAME = 'org_id'",
                Integer.class
        );
        assertThat(orgColCount).isEqualTo(1);
    }

    @Test
    void sortsNumericAndDottedVersionPrefixesCorrectly() {
        List<String> unsorted = new ArrayList<>(List.of(
                "V10__tenth.sql",
                "V2__second.sql",
                "V1__first.sql"
        ));
        unsorted.sort((a, b) -> LiesiSchemaInitializerConfiguration.compareVersions(
                LiesiSchemaInitializerConfiguration.parseVersionParts(a),
                LiesiSchemaInitializerConfiguration.parseVersionParts(b)
        ));
        assertThat(unsorted).containsExactly(
                "V1__first.sql",
                "V2__second.sql",
                "V10__tenth.sql"
        );
    }

    private static JdbcDataSource createH2DataSource(String dbName) {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + dbName + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        return ds;
    }
}
