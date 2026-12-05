package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.List;
import java.util.Objects;

/**
 * One node of the file structure tree, e.g. "PalmDB Header", "Images" or "Record 163".
 * The structure tree is a presentation-neutral description of a parsed file:
 * the GUI only knows how to display the {@link NodeContent} kinds, nothing about MOBI.
 */
public record StructureNode(String title, NodeContent content, List<StructureNode> children) {
    public StructureNode {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(content, "content");
        children = List.copyOf(children);
    }

    public static StructureNode leaf(String title, NodeContent content) {
        return new StructureNode(title, content, List.of());
    }

    public static StructureNode group(String title, List<StructureNode> children) {
        return new StructureNode(title, new EmptyContent("Select an item on the left."), children);
    }
}
