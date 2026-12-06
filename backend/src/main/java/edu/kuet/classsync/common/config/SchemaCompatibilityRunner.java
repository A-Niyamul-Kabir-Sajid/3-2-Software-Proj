package edu.kuet.classsync.common.config;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Applies idempotent DDL/backfill fixes for legacy PostgreSQL databases upgraded from earlier epics
 * where Hibernate {@code ddl-auto=update} preserves stale {@code NOT NULL} constraints.
 */
@Component
@Order(1)
public class SchemaCompatibilityRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaCompatibilityRunner.class);

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;

    public SchemaCompatibilityRunner(DataSource dataSource, JdbcTemplate jdbc) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!isPostgreSql()) {
            return;
        }
        runSilently("ALTER TABLE IF EXISTS assignments ALTER COLUMN subject_id DROP NOT NULL");
        runSilently("ALTER TABLE IF EXISTS notices ALTER COLUMN archived SET DEFAULT false");
        runSilently("UPDATE notices SET archived = false WHERE archived IS NULL");
        runSilently("ALTER TABLE IF EXISTS forms ALTER COLUMN archived SET DEFAULT false");
        runSilently("UPDATE forms SET archived = false WHERE archived IS NULL");
        runSilently("ALTER TABLE IF EXISTS classroom_notifications ALTER COLUMN private_targeted SET DEFAULT false");
        runSilently("UPDATE classroom_notifications SET private_targeted = false WHERE private_targeted IS NULL");
    }

    private boolean isPostgreSql() {
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String product = meta == null ? "" : meta.getDatabaseProductName();
            return product != null && product.toLowerCase().contains("postgresql");
        } catch (Exception ex) {
            log.debug("Could not inspect database product name: {}", ex.getMessage());
            return false;
        }
    }

    private void runSilently(String sql) {
        try {
            jdbc.execute(sql);
        } catch (DataAccessException ex) {
            log.debug("Skipped compatibility statement [{}]: {}", sql, ex.getMessage());
        }
    }
}
