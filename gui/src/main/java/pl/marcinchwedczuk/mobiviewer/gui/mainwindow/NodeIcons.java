package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

/** The icon shown next to a node of the structure tree, chosen from what the node shows. */
final class NodeIcons {
    private NodeIcons() { }

    /** Title of the nodes that describe a problem with the file. */
    static final String ERROR_TITLE = "Error";

    /** @param root whether the node is the root of the tree (the opened file) */
    static Ikon iconFor(StructureNode node, boolean root) {
        if (root) return FontAwesomeSolid.BOOK;
        return switch (node.content()) {
            case EmptyContent c when node.title().equals(ERROR_TITLE) -> FontAwesomeSolid.EXCLAMATION_TRIANGLE;
            case EmptyContent c -> node.children().isEmpty() ? FontAwesomeSolid.FILE : FontAwesomeSolid.FOLDER;
            case HeaderContent c -> FontAwesomeSolid.LIST_ALT;
            case TableContent c -> FontAwesomeSolid.TABLE;
            case ImageContent c -> FontAwesomeSolid.IMAGE;
            case FontContent c -> FontAwesomeSolid.FONT;
            case TextContent c -> switch (c.language()) {
                case HTML, XML -> FontAwesomeSolid.FILE_CODE;
                case CSS -> FontAwesomeSolid.PALETTE;
                case PLAIN -> FontAwesomeSolid.FILE_ALT;
            };
            case BinaryContent c -> FontAwesomeSolid.CUBE;
        };
    }

    static boolean isError(StructureNode node) {
        return node.content() instanceof EmptyContent && node.title().equals(ERROR_TITLE);
    }
}
