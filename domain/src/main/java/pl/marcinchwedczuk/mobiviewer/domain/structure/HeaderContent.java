package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.List;

/** A binary header (or any other fixed structure) presented as a list of fields. */
public record HeaderContent(List<Field> fields) implements NodeContent {
    public HeaderContent {
        fields = List.copyOf(fields);
    }
}
