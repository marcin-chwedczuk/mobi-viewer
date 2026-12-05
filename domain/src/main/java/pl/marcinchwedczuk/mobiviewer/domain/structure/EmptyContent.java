package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.Objects;

/** Nothing to show except a short message (e.g. for grouping nodes). */
public record EmptyContent(String message) implements NodeContent {
    public EmptyContent {
        Objects.requireNonNull(message, "message");
    }
}
