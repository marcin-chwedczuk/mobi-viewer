package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import org.junit.jupiter.api.Test;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.nio.ByteBuffer;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NodeIconsTest {
    private static final ByteBuffer BYTES = ByteBuffer.wrap(new byte[] { 1, 2, 3 });

    @Test
    void icon_follows_the_content_of_the_node() {
        assertThat(icon(StructureNode.leaf("MOBI Header", new HeaderContent(List.of())))).isEqualTo(FontAwesomeSolid.LIST_ALT);
        assertThat(icon(StructureNode.leaf("Image", new ImageContent(BYTES, ImageFormat.PNG)))).isEqualTo(FontAwesomeSolid.IMAGE);
        assertThat(icon(StructureNode.leaf("Font", new FontContent(BYTES, "TrueType")))).isEqualTo(FontAwesomeSolid.FONT);
        assertThat(icon(StructureNode.leaf("part0000.html", new TextContent("<p/>", TextLanguage.HTML)))).isEqualTo(FontAwesomeSolid.FILE_CODE);
        assertThat(icon(StructureNode.leaf("Flow 1", new TextContent("p {}", TextLanguage.CSS)))).isEqualTo(FontAwesomeSolid.PALETTE);
        assertThat(icon(StructureNode.leaf("Record 5", new BinaryContent(0, BYTES)))).isEqualTo(FontAwesomeSolid.CUBE);
        assertThat(icon(StructureNode.leaf("Entries", new TableContent(List.of("#"), List.of())))).isEqualTo(FontAwesomeSolid.TABLE);
    }

    @Test
    void groups_errors_and_the_file_have_their_own_icons() {
        StructureNode leaf = StructureNode.leaf("Image", new ImageContent(BYTES, ImageFormat.PNG));
        StructureNode group = StructureNode.group("Images (1)", List.of(leaf));
        StructureNode error = StructureNode.leaf("Error", new EmptyContent("Broken."));

        assertThat(icon(group)).isEqualTo(FontAwesomeSolid.FOLDER);
        assertThat(icon(error)).isEqualTo(FontAwesomeSolid.EXCLAMATION_TRIANGLE);
        assertThat(NodeIcons.isError(error)).isTrue();
        assertThat(NodeIcons.isError(group)).isFalse();
        assertThat(NodeIcons.iconFor(group, true)).isEqualTo(FontAwesomeSolid.BOOK);
    }

    private static Object icon(StructureNode node) {
        return NodeIcons.iconFor(node, false);
    }
}
