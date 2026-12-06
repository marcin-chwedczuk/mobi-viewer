package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BookExtractorTest {
    @TempDir Path temp;

    private static StructureNode file(String name, NodeContent content) {
        return StructureNode.leaf(name, content).withFileName(name);
    }

    private static final StructureNode IMAGE = StructureNode.group("Images (1)", List.of(
            StructureNode.leaf("Record 5 — PNG", new BinaryContent(0, ByteBuffer.allocate(1))).withChildren(List.of(
                    file("image00005.png", new ImageContent(ByteBuffer.wrap(new byte[] { 1, 2, 3 }), ImageFormat.PNG))))));

    private static StructureNode section(String title, StructureNode... children) {
        return StructureNode.group(title, List.of(children));
    }

    @Test
    void files_go_to_folders_by_kind() throws Exception {
        StructureNode root = StructureNode.group("book.azw3", List.of(section("KF8",
                StructureNode.group("XHTML Parts (1)", List.of(file("part0000.html", new TextContent("<p>ż</p>", TextLanguage.HTML)))),
                file("flow0001.css", new TextContent("p {}", TextLanguage.CSS)),
                file("font00009.ttf", new FontContent(ByteBuffer.wrap(new byte[] { 0, 1, 0, 0 }), "TrueType")),
                IMAGE)));

        List<String> progress = new ArrayList<>();
        BookExtractor.Result result = BookExtractor.extract(root, "My Book.azw3", temp, (done, total) -> progress.add(done + "/" + total));

        assertThat(result.folder().getFileName().toString()).isEqualTo("My_Book");
        assertThat(result.files()).isEqualTo(4);
        assertThat(result.notes()).isEmpty();
        assertThat(progress).containsExactly("1/4", "2/4", "3/4", "4/4");
        Path folder = result.folder();
        assertThat(Files.readString(folder.resolve("text/part0000.html"), StandardCharsets.UTF_8)).isEqualTo("<p>ż</p>");
        assertThat(Files.readString(folder.resolve("styles/flow0001.css"))).isEqualTo("p {}");
        assertThat(Files.readAllBytes(folder.resolve("fonts/font00009.ttf"))).containsExactly(0, 1, 0, 0);
        assertThat(Files.readAllBytes(folder.resolve("images/image00005.png"))).containsExactly(1, 2, 3);
        assertThat(result.bytes()).isEqualTo("<p>ż</p>".getBytes(StandardCharsets.UTF_8).length + 4 + 4 + 3);
    }

    @Test
    void never_writes_into_an_existing_folder() throws Exception {
        StructureNode root = StructureNode.group("book.mobi", List.of(section("MOBI 6", IMAGE)));
        Files.createDirectory(temp.resolve("book"));

        Path first = BookExtractor.extract(root, "book.mobi", temp, (d, t) -> { }).folder();
        Path second = BookExtractor.extract(root, "book.mobi", temp, (d, t) -> { }).folder();

        assertThat(first.getFileName().toString()).isEqualTo("book-2");
        assertThat(second.getFileName().toString()).isEqualTo("book-3");
        assertThat(temp.resolve("book")).isEmptyDirectory();
    }

    @Test
    void text_of_each_part_has_its_own_folder_when_both_have_text() {
        StructureNode root = StructureNode.group("book.mobi", List.of(
                section("MOBI 7", StructureNode.group("Text Records (1)", List.of(file("book.html", new TextContent("a", TextLanguage.HTML)))), IMAGE),
                section("KF8", StructureNode.group("XHTML Parts (1)", List.of(file("part0000.html", new TextContent("b", TextLanguage.HTML)))),
                        file("flow0001.css", new TextContent("p {}", TextLanguage.CSS)))));

        assertThat(BookExtractor.plan(root).items()).extracting(BookExtractor.Item::path).containsExactly(
                "text/mobi-7/book.html", "images/image00005.png", "text/kf8/part0000.html", "styles/kf8/flow0001.css");
    }

    @Test
    void text_that_cannot_be_read_is_noted() {
        StructureNode root = StructureNode.group("book.azw", List.of(section("MOBI 6",
                StructureNode.group("Text Records (1)", List.of(
                        StructureNode.leaf("Book Text", new EmptyContent("The text is encrypted (DRM) and cannot be shown.")))),
                IMAGE)));

        BookExtractor.Plan plan = BookExtractor.plan(root);
        assertThat(plan.items()).extracting(BookExtractor.Item::path).containsExactly("images/image00005.png");
        assertThat(plan.notes()).containsExactly("MOBI 6: the text is not extracted. The text is encrypted (DRM) and cannot be shown.");
    }

    @Test
    void folder_name_comes_from_the_book_file_name() {
        assertThat(BookExtractor.folderName("Takami, Koushun - Battle Royale.mobi")).isEqualTo("Takami_Koushun_-_Battle_Royale");
        assertThat(BookExtractor.folderName("../../x.mobi")).isEqualTo("x");
        assertThat(BookExtractor.folderName(".mobi")).isEqualTo("mobi");
    }
}
