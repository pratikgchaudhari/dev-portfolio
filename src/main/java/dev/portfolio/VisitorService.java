package dev.portfolio;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.UUID;

/**
 * Counts unique site visitors. Stored separately from article views, likes, and shares.
 */
@Service
public class VisitorService {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Autowired
    public VisitorService(JdbcTemplate jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    VisitorService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM site_visitors", Long.class);
    }

    /**
     * Counts a visitor the first time they are seen; later visits leave the total unchanged.
     */
    public long record(UUID visitor) {
        try {
            jdbc.update("INSERT INTO site_visitors (visitor_id, first_seen) VALUES (?, ?)", visitor, clock.millis());
        } catch (DuplicateKeyException alreadyCounted) {
            // Returning visitor, including simultaneous first requests from several tabs.
        }
        return count();
    }
}
