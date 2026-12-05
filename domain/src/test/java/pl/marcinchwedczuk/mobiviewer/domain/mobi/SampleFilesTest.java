package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import pl.marcinchwedczuk.mobiviewer.domain.structure.HeaderContent;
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

    private static void assertAllHeaderFieldsHaveHelp(StructureNode node) {
        if (node.content() instanceof HeaderContent header) {
            assertThat(header.fields()).allSatisfy(f ->
                    assertThat(f.helpHtml()).as("help for %s / %s", node.title(), f.name()).isNotBlank());
        }
        node.children().forEach(SampleFilesTest::assertAllHeaderFieldsHaveHelp);
    }
}
