package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.Objects;

/**
 * A text resource. Always shown as source code: HTML is never rendered.
 */
public record TextContent(String text, TextLanguage language) implements NodeContent {
    public TextContent {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(language, "language");
    }
}
