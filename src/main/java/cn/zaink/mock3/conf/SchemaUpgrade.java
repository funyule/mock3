package cn.zaink.mock3.conf;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Adds matching columns to databases created before this slice,
 * and refreshes path-parameter regexes so a path segment can contain more than word characters.
 */
@Slf4j
@Component
public class SchemaUpgrade implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public SchemaUpgrade(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        addColumn("mock_response", "priority", "INT NOT NULL DEFAULT 0");
        addColumn("mock_response", "fallback", "INT NOT NULL DEFAULT 0");
        addColumn("mock_response", "match_rules", "TEXT");
        addColumn("mock_log", "matched_rule", "VARCHAR(128) DEFAULT NULL");
        addColumn("mock_log", "duration_ms", "INT DEFAULT NULL");
        refreshPathRegex();
    }

    private void addColumn(String table, String column, String definition) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                Integer.class, table, column);
        if (count != null && count == 0) {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            log.info("Added {}.{}", table, column);
        }
    }

    private void refreshPathRegex() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT u.url AS url, l.id AS logic_id, l.sub_url AS sub_url FROM mock_url u "
                        + "JOIN mock_url_logic l ON l.id = u.logic WHERE u.url LIKE '%{%}%'");
        for (Map<String, Object> row : rows) {
            String url = String.valueOf(row.get("url"));
            String next = pathRegex(url);
            String current = row.get("sub_url") == null ? "" : String.valueOf(row.get("sub_url"));
            if (!next.equals(current)) {
                jdbcTemplate.update("UPDATE mock_url_logic SET sub_url = ? WHERE id = ?", next, row.get("logic_id"));
                log.info("Updated path regex for {}", url);
            }
        }
    }

    static String pathRegex(String url) {
        return url
                .replaceFirst("/", "\\\\/")
                .replaceAll("\\.", "\\\\.")
                .replaceAll("\\/\\{([^{}]+)\\}", "\\\\\\/([^/]+)");
    }
}
