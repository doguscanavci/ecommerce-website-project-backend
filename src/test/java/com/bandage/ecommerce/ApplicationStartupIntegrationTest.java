package com.bandage.ecommerce;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starting the context runs Flyway (V1-V4) and Hibernate's ddl-auto=validate,
 * so this checks that the migrations and the entities agree.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresContainerConfig.class)
class ApplicationStartupIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoadsAndMigrationsAreApplied() {
        Integer successfulMigrations = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL",
                Integer.class);
        assertThat(successfulMigrations).isEqualTo(4);

        for (String table : new String[]{"credit_cards", "orders"}) {
            Integer columns = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM information_schema.columns "
                            + "WHERE table_schema = 'public' AND table_name = ? AND column_name = 'card_last4'",
                    Integer.class, table);
            assertThat(columns).as("card_last4 column in %s", table).isEqualTo(1);
        }
    }
}
