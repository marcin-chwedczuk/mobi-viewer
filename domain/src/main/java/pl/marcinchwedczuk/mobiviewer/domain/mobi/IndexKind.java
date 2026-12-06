package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.util.Map;
import java.util.Set;

/**
 * What an INDX index holds, named after the MOBI header field that points to it.
 * Gives names to the entry identifiers and tags, and says which tags are CNCX string offsets.
 */
enum IndexKind {
    NCX("NCX Index", "Entry", Map.ofEntries(
            Map.entry(1, "Text Offset"), Map.entry(2, "Text Length"), Map.entry(3, "Label"),
            Map.entry(4, "Depth"), Map.entry(5, "Class"), Map.entry(6, "Position (fid, offset)"),
            Map.entry(21, "Parent"), Map.entry(22, "First Child"), Map.entry(23, "Last Child"),
            Map.entry(69, "Image Index"), Map.entry(70, "Description"), Map.entry(71, "Author"),
            Map.entry(72, "Image Caption"), Map.entry(73, "Image Attribution")),
            Set.of(3, 5, 70, 71, 72, 73)),
    FRAGMENT("Fragment Index", "Insert Position", Map.of(
            2, "Selector", 3, "Skeleton", 4, "Sequence Number", 6, "Position (start, length)"),
            Set.of(2)),
    SKELETON("Skeleton Index", "Name", Map.of(
            1, "Fragment Count", 6, "Position (start, length)"),
            Set.of()),
    GUIDE("Guide Index", "Type", Map.of(
            1, "Title", 6, "Position (fid, offset)"),
            Set.of(1)),
    /**
     * Dictionary headwords. Tag meanings were worked out from sample dictionaries: tag 1 positions land
     * on the headword's article, tag 22 entries name the headword the entry refers to, and tag 42
     * values are entry numbers of the inflection index.
     */
    ORTHOGRAPHIC("Orthographic Index", "Headword", Map.of(
            1, "Text Offset", 2, "Text Length", 22, "Refers to Entry", 42, "Inflection Groups"),
            Set.of(), Set.of(22)),
    OTHER("", "Name", Map.of(), Set.of());

    private final String headerField;
    private final String identColumn;
    private final Map<Integer, String> tagNames;
    private final Set<Integer> cncxTags;
    private final Set<Integer> entryTags;

    IndexKind(String headerField, String identColumn, Map<Integer, String> tagNames, Set<Integer> cncxTags) {
        this(headerField, identColumn, tagNames, cncxTags, Set.of());
    }

    IndexKind(String headerField, String identColumn, Map<Integer, String> tagNames, Set<Integer> cncxTags,
              Set<Integer> entryTags) {
        this.headerField = headerField;
        this.identColumn = identColumn;
        this.tagNames = tagNames;
        this.cncxTags = cncxTags;
        this.entryTags = entryTags;
    }

    static IndexKind forHeaderField(String name) {
        for (IndexKind kind : values()) {
            if (kind.headerField.equals(name)) return kind;
        }
        return OTHER;
    }

    String identColumn() { return identColumn; }

    /** E.g. {@code Label (tag 3)}, or {@code Tag 3} for unknown tags. */
    String tagColumn(int tag) {
        String name = tagNames.get(tag);
        return name != null ? "%s (tag %d)".formatted(name, tag) : "Tag " + tag;
    }

    /** Short description for TAGX entries, e.g. {@code tag 3 (Label)}. */
    String describeTag(int tag) {
        String name = tagNames.get(tag);
        return name != null ? "tag %d (%s)".formatted(tag, name) : "tag " + tag;
    }

    boolean isCncxTag(int tag) { return cncxTags.contains(tag); }

    /** Whether the values of the tag are numbers of other entries of the same index. */
    boolean isEntryTag(int tag) { return entryTags.contains(tag); }
}
