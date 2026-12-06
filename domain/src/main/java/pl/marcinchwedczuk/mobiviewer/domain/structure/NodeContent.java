package pl.marcinchwedczuk.mobiviewer.domain.structure;

/**
 * What is displayed in the details pane when a structure node is selected.
 */
public sealed interface NodeContent
        permits EmptyContent, HeaderContent, TableContent, ImageContent, TextContent, BinaryContent, FontContent {
}
