package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;
import pl.marcinchwedczuk.mobiviewer.gui.App;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opens the 40 MB text of a large dictionary from the (git-ignored) samples directory.
 * Skipped when the sample is not there.
 */
public class LargeSampleIT {
    private static final Path SAMPLE = Path.of("../samples/mobi-sample/PONS_German_English.mobi").toAbsolutePath();

    private final FxRobot robot = new FxRobot();

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    private static TreeItem<StructureNode> child(TreeItem<StructureNode> item, String prefix) {
        return item.getChildren().stream().filter(c -> c.getValue().title().startsWith(prefix)).findFirst().orElseThrow();
    }

    @Test
    public void shows_whole_book_text_of_a_large_dictionary_quickly() throws Exception {
        Assumptions.assumeTrue(Files.exists(SAMPLE), "sample file not present");
        ApplicationTest.launch(App.class, SAMPLE.toString());
        WaitForAsyncUtils.waitFor(60, TimeUnit.SECONDS,
                () -> robot.lookup(".structure-tree").queryAs(TreeView.class).getRoot() != null);
        TreeView<StructureNode> tree = robot.lookup(".structure-tree").queryAs(TreeView.class);
        TreeItem<StructureNode> bookText = child(child(child(tree.getRoot(), "MOBI"), "Text Records"), "Book Text");

        long start = System.nanoTime();
        robot.interact(() -> tree.getSelectionModel().select(bookText));
        WaitForAsyncUtils.waitForFxEvents();
        long millis = (System.nanoTime() - start) / 1_000_000;

        CodeArea area = robot.lookup(".code-area").queryAs(CodeArea.class);
        assertThat(millis).as("time to show the book text").isLessThan(10_000);
        assertThat(area.getLength()).isGreaterThan(39_000_000);
        // The first line starts with <html>, highlighted as a tag.
        assertThat(area.getStyleAtPosition(0, 1)).contains("tag");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(WaitForAsyncUtils.asyncFx(area::firstVisibleParToAllParIndex).get()).as("first visible line").isZero();
    }
}
