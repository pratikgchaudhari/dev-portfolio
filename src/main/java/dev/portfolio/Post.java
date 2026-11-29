package dev.portfolio;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public record Post(
        String slug,
        String title,
        LocalDate date,
        String summary,
        String tag,
        int minutes,
        String html,
        List<String> relatedSlugs,
        String searchText) {
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    public Post {
        relatedSlugs = List.copyOf(relatedSlugs);
    }

    public String displayDate() {
        return date.format(DISPLAY_DATE);
    }
}
