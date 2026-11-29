package dev.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class BooksService {
    public record Book(String title, String url) {}

    public record Shelf(List<Book> currentlyReading, List<Book> finished) {}

    private final ObjectMapper mapper;
    private final Path file;

    public BooksService(ObjectMapper mapper, PortfolioProperties properties) {
        this.mapper = mapper;
        this.file = Path.of(properties.booksFile());
    }

    public Shelf shelf() {
        try {
            return mapper.readValue(file.toFile(), Shelf.class);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read bookshelf: " + file.toAbsolutePath(), e);
        }
    }
}
