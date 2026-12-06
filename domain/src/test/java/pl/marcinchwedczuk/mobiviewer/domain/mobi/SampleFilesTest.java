package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import pl.marcinchwedczuk.mobiviewer.domain.structure.BinaryContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;
import pl.marcinchwedczuk.mobiviewer.domain.structure.HeaderContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Parses every book in the (git-ignored) {@code samples/} directory at the repository root.
 * Skipped when there are no samples, e.g. on CI.
 */
class SampleFilesTest {
    private static final Path SAMPLES = Path.of("..", "samples");

    @TestFactory
    Stream<DynamicTest> parses_sample_files() throws IOException {
        List<Path> files = sampleFiles();
        Assumptions.assumeFalse(files.isEmpty(), "No sample files in " + SAMPLES.toAbsolutePath().normalize());

        return files.stream().map(file -> DynamicTest.dynamicTest(SAMPLES.relativize(file).toString(), () -> {
            StructureNode root = new MobiStructureLoader().load(file);
            assertAllHeaderFieldsHaveHelp(root);
            assertNoErrors(root);
            assertRecordsFullyCovered(root);
            assertLinksLeadToNodes(root, root);
            assertTablesHaveHelp(root);
        }));
    }

    private static List<Path> sampleFiles() throws IOException {
        if (!Files.isDirectory(SAMPLES)) return List.of();
        try (Stream<Path> paths = Files.walk(SAMPLES)) {
            return paths.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().matches("(?i).*\\.(mobi|azw|azw3|prc)"))
                    .sorted()
                    .toList();
        }
    }

    private static void assertNoErrors(StructureNode node) {
        assertThat(node.title()).as("error node").isNotEqualTo("Error");
        node.children().forEach(SampleFilesTest::assertNoErrors);
    }

    /**
     * A record whose children include field tables (header record, text, HUFF, CDIC, INDX records):
     * the fields must describe all of its bytes, without gaps or overlaps.
     */
    private static void assertRecordsFullyCovered(StructureNode node) {
        boolean hasFields = node.content() instanceof BinaryContent
                && node.children().stream().anyMatch(c -> c.content() instanceof HeaderContent);
        if (hasFields) {
            BinaryContent record = (BinaryContent) node.content();
            long expected = record.baseOffset();
            for (StructureNode child : node.children()) {
                if (!(child.content() instanceof HeaderContent header)) continue;
                for (Field f : header.fields()) {
                    assertThat(f.offset()).as("%s: offset of %s / %s", node.title(), child.title(), f.name())
                            .isEqualTo(expected);
                    expected += f.size();
                }
            }
            assertThat(expected).as("%s: end of last field", node.title())
                    .isEqualTo(record.baseOffset() + record.data().remaining());
        }
        node.children().forEach(SampleFilesTest::assertRecordsFullyCovered);
    }

    /** Every field or table row pointing to a record must lead to the node of that record. */
    private static void assertLinksLeadToNodes(StructureNode root, StructureNode node) {
        if (node.content() instanceof HeaderContent header) {
            for (Field f : header.fields()) {
                f.targetRecord().ifPresent(r -> assertThat(root.findRecord(r))
                        .as("%s / %s points to record %d", node.title(), f.name(), r).isPresent());
            }
        }
        if (node.content() instanceof TableContent table) {
            table.rowRecords().forEach(r -> r.ifPresent(i -> assertThat(root.findRecord(i))
                    .as("%s row points to record %d", node.title(), i).isPresent()));
        }
        node.children().forEach(c -> assertLinksLeadToNodes(root, c));
    }

    private static void assertTablesHaveHelp(StructureNode node) {
        if (node.content() instanceof TableContent table) {
            assertThat(table.helpHtml()).as("help for table %s", node.title()).isNotBlank();
        }
        node.children().forEach(SampleFilesTest::assertTablesHaveHelp);
    }

    private static void assertAllHeaderFieldsHaveHelp(StructureNode node) {
        if (node.content() instanceof HeaderContent header) {
            assertThat(header.fields()).allSatisfy(f ->
                    assertThat(f.helpHtml()).as("help for %s / %s", node.title(), f.name()).isNotBlank());
        }
        node.children().forEach(SampleFilesTest::assertAllHeaderFieldsHaveHelp);
    }
}
