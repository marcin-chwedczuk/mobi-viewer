package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.scene.control.TableView;
import javafx.scene.control.TreeView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;
import pl.marcinchwedczuk.mobiviewer.gui.App;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.matcher.control.LabeledMatchers.hasText;

/** Starts the real application (real MOBI loader) with a minimal PalmDB file. */
public class RealFileIT {
    private final FxRobot robot = new FxRobot();

    @TempDir Path tempDir;

    @BeforeEach
    public void setup() throws Exception {
        Path file = Files.write(tempDir.resolve("tiny.mobi"), tinyPalmDb());
        ApplicationTest.launch(App.class, file.toString());
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> robot.lookup(".structure-tree").queryAs(TreeView.class).getRoot() != null);
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void shows_palmdb_header_of_opened_file() {
        robot.clickOn(robot.lookup(".structure-tree .tree-cell").match(hasText("PalmDB Header")).queryLabeled());
        TableView<?> fields = robot.lookup(".fields-table").queryTableView();
        assertThat(fields.getItems()).hasSize(14);
        assertThat(fields.getItems().getFirst().toString()).contains("\"Tiny_Book\"");
    }

    @Test
    public void double_click_in_record_list_goes_to_the_record() {
        robot.clickOn(robot.lookup(".structure-tree .tree-cell").match(hasText("Record List (1)")).queryLabeled());
        robot.doubleClickOn(robot.lookup(".data-table .table-row-cell").nth(0).queryAs(javafx.scene.Node.class));
        WaitForAsyncUtils.waitForFxEvents();

        TreeView<StructureNode> tree = robot.lookup(".structure-tree").queryAs(TreeView.class);
        assertThat(tree.getSelectionModel().getSelectedItem().getValue().title()).isEqualTo("Record 0");
    }

    /** Header + one 4-byte record. */
    private static byte[] tinyPalmDb() {
        ByteBuffer buf = ByteBuffer.allocate(78 + 8 + 2 + 4);
        buf.put("Tiny_Book".getBytes(StandardCharsets.US_ASCII));
        buf.position(60).put("BOOKMOBI".getBytes(StandardCharsets.US_ASCII));
        buf.position(76).putShort((short) 1);
        buf.putInt(78 + 8 + 2);
        buf.position(78 + 8 + 2).put("DATA".getBytes(StandardCharsets.US_ASCII));
        return buf.array();
    }
}
