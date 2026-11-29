package dev.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

/**
 * The home page career timeline, newest chapter first. Loaded once at startup from {@code portfolio.experience-file}
 * (bundled in the JAR by default), so an invalid file stops startup instead of breaking the home page.
 */
@Service
public class ExperienceService {
    public record Chapter(
            String dates,
            String company,
            boolean current,
            String title,
            String role,
            String summary,
            List<String> highlights,
            String stack) {
        public Chapter {
            requireText(dates, "dates");
            requireText(company, "company");
            requireText(title, "title");
            highlights = highlights == null ? List.of() : List.copyOf(highlights);
        }
    }

    record Timeline(List<Chapter> chapters) {}

    private final List<Chapter> chapters;

    public ExperienceService(ObjectMapper mapper, ResourceLoader resources, PortfolioProperties properties) {
        var resource = resources.getResource(properties.experienceFile());
        try (var input = resource.getInputStream()) {
            var timeline = mapper.readValue(input, Timeline.class);
            if (timeline.chapters() == null || timeline.chapters().isEmpty()) {
                throw new IllegalArgumentException("At least one chapter is required");
            }
            this.chapters = List.copyOf(timeline.chapters());
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Cannot read career timeline: " + properties.experienceFile(), e);
        }
    }

    public List<Chapter> chapters() {
        return chapters;
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Every chapter needs a " + field);
        }
    }
}
