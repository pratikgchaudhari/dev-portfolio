package dev.portfolio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class VisitorServiceTests {
    JdbcTemplate jdbc;
    VisitorService service;
    Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach
    void setup() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(source);
        jdbc = new JdbcTemplate(source);
        service = new VisitorService(jdbc, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void startsAtZero() {
        assertThat(service.count()).isZero();
    }

    @Test
    void countsEachVisitorOnceEver() {
        var first = UUID.randomUUID();
        assertThat(service.record(first)).isEqualTo(1);
        assertThat(service.record(first)).isEqualTo(1);
        assertThat(service.record(UUID.randomUUID())).isEqualTo(2);
        assertThat(service.record(first)).isEqualTo(2);
        assertThat(service.count()).isEqualTo(2);
    }

    @Test
    void returningVisitorsKeepTheirFirstVisitTime() {
        var visitor = UUID.randomUUID();
        service.record(visitor);
        new VisitorService(jdbc, Clock.fixed(now.plusSeconds(86_400), ZoneOffset.UTC)).record(visitor);
        assertThat(jdbc.queryForObject(
                        "SELECT first_seen FROM site_visitors WHERE visitor_id = ?", Long.class, visitor))
                .isEqualTo(now.toEpochMilli());
    }

    @Test
    void simultaneousFirstVisitsFromOneBrowserCountOnce() throws Exception {
        var visitor = UUID.randomUUID();
        var executor = Executors.newFixedThreadPool(8);
        try {
            var tasks = IntStream.range(0, 16)
                    .<Callable<Long>>mapToObj(i -> () -> service.record(visitor))
                    .toList();
            for (var result : executor.invokeAll(tasks)) result.get();
        } finally {
            executor.shutdownNow();
        }
        assertThat(service.count()).isEqualTo(1);
    }

    @Test
    void visitorsAreIndependentOfArticleEngagement() {
        service.record(UUID.randomUUID());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article_stats", Long.class))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article_visits", Long.class))
                .isZero();
        jdbc.update("INSERT INTO article_stats (slug, views) VALUES ('article', 5)");
        assertThat(service.count()).isEqualTo(1);
    }
}
