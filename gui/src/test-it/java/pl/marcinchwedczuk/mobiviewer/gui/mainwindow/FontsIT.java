package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.application.Platform;
import javafx.scene.control.TableCell;
import javafx.scene.control.TreeView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;
import pl.marcinchwedczuk.mobiviewer.gui.demo.DemoStructureLoader;
import pl.marcinchwedczuk.mobiviewer.gui.settings.FontSettings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

public class FontsIT {
    private final FxRobot robot = new FxRobot();
    private MainWindowViewModel viewModel;

    @TempDir Path tempDir;

    @BeforeEach
    public void setup() throws Exception {
        Path book = Files.write(tempDir.resolve("book.mobi"), new byte[100]);
        FxToolkit.registerPrimaryStage();
        FxToolkit.setupStage(stage -> {
            viewModel = new MainWindowViewModel(new DemoStructureLoader(), Runnable::run, Platform::runLater, (m, c) -> { });
            MainWindow.showOn(stage, viewModel);
            viewModel.openFile(book);
        });
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> robot.lookup(".structure-tree").queryAs(TreeView.class).getRoot() != null);
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    private TableCell<?, ?> cell(boolean mono) {
        return robot.lookup(".fields-table .table-cell").queryAllAs(TableCell.class).stream()
                .filter(c -> c.getStyleClass().contains("mono") == mono && c.getText() != null && !c.getText().isEmpty())
                .findFirst().orElseThrow();
    }

    @Test
    public void chosen_fonts_apply_to_regular_and_monospace_text() throws Exception {
        @SuppressWarnings("unchecked")
        TreeView<StructureNode> tree = robot.lookup(".structure-tree").queryAs(TreeView.class);
        robot.interact(() -> tree.getSelectionModel().select(tree.getRoot().getChildren().getFirst())); // PalmDB Header
        WaitForAsyncUtils.waitForFxEvents();

        robot.interact(() -> viewModel.fontSettingsProperty().set(new FontSettings("System", 17, "Monospaced", 19)));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(cell(true).getFont().getSize()).isEqualTo(19.0);
        assertThat(cell(false).getFont().getSize()).isEqualTo(17.0);

        robot.interact(() -> viewModel.fontSettingsProperty().set(FontSettings.DEFAULTS));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(cell(true).getFont().getSize()).isEqualTo(12.0);
        assertThat(robot.lookup(".main-window").queryAs(javafx.scene.Parent.class).getStylesheets())
                .filteredOn(url -> url.startsWith("data:")).hasSize(1); // replaced, not added up
    }
}
