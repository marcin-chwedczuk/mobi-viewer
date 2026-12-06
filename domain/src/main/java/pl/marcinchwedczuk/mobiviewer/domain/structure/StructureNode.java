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
public record StructureNode(String title, NodeContent content, List<StructureNode> children, OptionalInt record) {
    public StructureNode {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(record, "record");
        children = List.copyOf(children);
    }

    public StructureNode(String title, NodeContent content, List<StructureNode> children) {
        this(title, content, children, OptionalInt.empty());
    }

    /** Marks this node as the one showing the given PalmDB record, the target of links to that record. */
    public StructureNode withRecord(int index) {
        return new StructureNode(title, content, children, OptionalInt.of(index));
    }

    public StructureNode withChildren(List<StructureNode> newChildren) {
        return new StructureNode(title, content, newChildren, record);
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
