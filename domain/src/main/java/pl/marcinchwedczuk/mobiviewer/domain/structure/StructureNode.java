package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One node of the file structure tree, e.g. "PalmDB Header", "Images" or "Record 163".
 * The structure tree is a presentation-neutral description of a parsed file:
 * the GUI only knows how to display the {@link NodeContent} kinds, nothing about MOBI.
 */
public record StructureNode(String title, NodeContent content, List<StructureNode> children, OptionalInt record,
                            Optional<String> fileName) {
    public StructureNode {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(record, "record");
        Objects.requireNonNull(fileName, "fileName");
        children = List.copyOf(children);
        fileName.ifPresent(name -> {
            if (!FileNames.isSafe(name)) throw new IllegalArgumentException("Unsafe file name: " + name);
        });
    }

    public StructureNode(String title, NodeContent content, List<StructureNode> children, OptionalInt record) {
        this(title, content, children, record, Optional.empty());
    }

    public StructureNode(String title, NodeContent content, List<StructureNode> children) {
        this(title, content, children, OptionalInt.empty());
    }

    /** Marks this node as the one showing the given PalmDB record, the target of links to that record. */
    public StructureNode withRecord(int index) {
        return new StructureNode(title, content, children, OptionalInt.of(index), fileName);
    }

    public StructureNode withChildren(List<StructureNode> newChildren) {
        return new StructureNode(title, content, newChildren, record, fileName);
    }

    /**
     * Marks the content of this node as a file that can be saved (an image, a font, a whole HTML or CSS
     * file), under the given name. Names are made by the parser, never taken from the file.
     */
    public StructureNode withFileName(String name) {
        return new StructureNode(title, content, children, record, Optional.of(name));
    }

    /** The node showing the given record, searched depth-first. */
    public Optional<StructureNode> findRecord(int index) {
        if (record.isPresent() && record.getAsInt() == index) return Optional.of(this);
        for (StructureNode child : children) {
            Optional<StructureNode> found = child.findRecord(index);
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    public static StructureNode leaf(String title, NodeContent content) {
        return new StructureNode(title, content, List.of());
    }

    public static StructureNode group(String title, List<StructureNode> children) {
        return new StructureNode(title, new EmptyContent("Select an item on the left."), children);
    }
}
