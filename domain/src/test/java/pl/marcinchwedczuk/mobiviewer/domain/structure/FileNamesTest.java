package pl.marcinchwedczuk.mobiviewer.domain.structure;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileNamesTest {
    @Test
    void only_plain_names_are_safe() {
        assertThat(FileNames.isSafe("image00042.jpg")).isTrue();
        assertThat(FileNames.isSafe("part-0001_x.html")).isTrue();
        assertThat(FileNames.isSafe("../evil.html")).isFalse();
        assertThat(FileNames.isSafe("a/b.html")).isFalse();
        assertThat(FileNames.isSafe("a\\b.html")).isFalse();
        assertThat(FileNames.isSafe(".hidden")).isFalse();
        assertThat(FileNames.isSafe("a..b")).isFalse();
        assertThat(FileNames.isSafe("")).isFalse();
        assertThat(FileNames.isSafe("C:x")).isFalse();
    }

    @Test
    void any_text_can_be_made_a_safe_name() {
        assertThat(FileNames.sanitize("Catton, Eleanor - The Rehearsal")).isEqualTo("Catton_Eleanor_-_The_Rehearsal");
        assertThat(FileNames.sanitize("../../etc/passwd")).isEqualTo("etc_passwd");
        assertThat(FileNames.sanitize("...")).isEqualTo("book");
        assertThat(FileNames.sanitize("Zażółć")).isEqualTo("Za_");
        assertThat(FileNames.isSafe(FileNames.sanitize("x".repeat(500)))).isTrue();
    }

    @Test
    void nodes_refuse_unsafe_file_names() {
        StructureNode node = StructureNode.leaf("x", new TextContent("x", TextLanguage.HTML));
        assertThatThrownBy(() -> node.withFileName("../x.html")).isInstanceOf(IllegalArgumentException.class);
        assertThat(node.withFileName("x.html").withRecord(3).withChildren(List.of()).fileName()).hasValue("x.html");
    }

    @Test
    void file_bytes_and_folders() {
        var image = new ImageContent(ByteBuffer.wrap(new byte[] { 1, 2 }), ImageFormat.PNG);
        var font = new FontContent(ByteBuffer.wrap(new byte[] { 3 }), "TrueType");
        var css = new TextContent("p { content: \"ż\" }", TextLanguage.CSS);
        var html = new TextContent("<p>", TextLanguage.HTML);

        assertThat(NodeFiles.bytes(image)).hasValueSatisfying(b -> assertThat(b).containsExactly(1, 2));
        assertThat(NodeFiles.bytes(font)).hasValueSatisfying(b -> assertThat(b).containsExactly(3));
        assertThat(NodeFiles.bytes(css)).hasValueSatisfying(b ->
                assertThat(b).isEqualTo("p { content: \"ż\" }".getBytes(StandardCharsets.UTF_8)));
        assertThat(NodeFiles.bytes(new EmptyContent("x"))).isEmpty();
        assertThat(NodeFiles.hasBytes(new EmptyContent("x"))).isFalse();

        assertThat(NodeFiles.folder(image)).isEqualTo("images");
        assertThat(NodeFiles.folder(font)).isEqualTo("fonts");
        assertThat(NodeFiles.folder(css)).isEqualTo("styles");
        assertThat(NodeFiles.folder(html)).isEqualTo("text");
    }
}
