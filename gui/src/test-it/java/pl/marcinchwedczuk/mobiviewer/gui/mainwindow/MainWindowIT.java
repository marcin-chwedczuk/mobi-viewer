package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;
import pl.marcinchwedczuk.mobiviewer.gui.demo.DemoStructureLoader;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testfx.matcher.control.LabeledMatchers.hasText;

/**
 * Walks through all detail views using the demo structure.
 * Screenshots of every step are written to {@code target/screenshots}.
 */
public class MainWindowIT {
    private final FxRobot robot = new FxRobot();

    @TempDir Path tempDir;
    private Path bookFile;

    @BeforeEach
    public void setup() throws Exception {
        bookFile = Files.write(tempDir.resolve("book.mobi"),
                "Inwazja_jaszczurow\0\0\0\0BOOKMOBI".getBytes(StandardCharsets.US_ASCII));
        FxToolkit.registerPrimaryStage();
        FxToolkit.setupStage(stage -> {
            var viewModel = new MainWindowViewModel(
                    new DemoStructureLoader(), Runnable::run, Platform::runLater, (message, cause) -> { });
            MainWindow.showOn(stage, viewModel);
            viewModel.openFile(bookFile);
        });
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> tree().getRoot() != null);
        WaitForAsyncUtils.waitForFxEvents();
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void shows_all_kinds_of_details_views() throws Exception {
        assertThat(tree().getRoot().getValue().title()).isEqualTo("book.mobi (demo data)");
        assertThat(robot.lookup(".empty-message").queryLabeled().getText()).contains("Select an item");
        assertThat(robot.lookup(".status-label").queryLabeled().getText()).endsWith("book.mobi · 30 bytes");
        screenshot("01-opened");

        // Header view + help
        clickTreeItem("PalmDB Header");
        TableView<?> fields = robot.lookup(".fields-table").queryTableView();
        assertThat(fields.getItems()).hasSize(14);
        assertThat(helpText()).contains("Database name");
        robot.clickOn(robot.lookup(".fields-table .table-cell").match(hasText("Creation Date")).queryLabeled());
        assertThat(helpText()).contains("Palm OS epoch").contains("• if the highest bit is set");
        screenshot("02-header");

        // Table view
        clickTreeItem("Record List (8)");
        assertThat(robot.lookup(".data-table").queryTableView().getItems()).hasSize(8);
        screenshot("03-table");

        // Hex view, shows real bytes of the file
        clickTreeItem("File Bytes (first 30)");
        ListView<?> hexLines = robot.lookup(".hex-lines").queryListView();
        assertThat(hexLines.getItems()).hasSize(2);
        assertThat((String) hexLines.getItems().getFirst()).startsWith("00000000  49 6E 77 61");
        screenshot("04-hex");

        // Code view, HTML never rendered
        clickTreeItem("RESC");
        assertThat(robot.lookup(".code-area").queryAs(CodeArea.class).getText()).contains("<spine toc=\"ncx\">");
        expand("MOBI 6");
        expand("Text");
        clickTreeItem("Book HTML");
        assertThat(robot.lookup(".code-area").queryAs(CodeArea.class).getText()).contains("<script>");
        screenshot("05-code");

        // Image view
        expand("Images");
        clickTreeItem("Record 164 — PNG");
        assertThat(robot.lookup(".image-view .info-label").queryLabeled().getText())
                .startsWith("PNG · 1600 × 1200 px");
        screenshot("06-image-fit");
        robot.clickOn(robot.lookup(".image-view .check-box").queryAs(CheckBox.class));
        screenshot("07-image-100");
        clickTreeItem("Record 165 — broken JPEG");
        assertThat(robot.lookup(".image-view .info-label").queryLabeled().getText()).contains("not decoded");
        assertThat(robot.lookup(".image-view .empty-message").queryLabeled().getText()).contains("truncated or malformed");

        // Back to the header: the view is reused and still works
        expand("Record 0");
        clickTreeItem("PalmDOC Header");
        assertThat(robot.lookup(".fields-table").queryTableView().getItems()).hasSize(7);
        assertThat(helpText()).contains("Compression of the text records");
        screenshot("08-header-again");
    }

    @SuppressWarnings("unchecked")
    private TreeView<StructureNode> tree() {
        return robot.lookup(".structure-tree").queryAs(TreeView.class);
    }

    private Node treeCell(String text) {
        return robot.lookup(".structure-tree .tree-cell").match(hasText(text)).query();
    }

    private void clickTreeItem(String text) {
        robot.clickOn(treeCell(text));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(robot.lookup(".detail-title").queryLabeled().getText()).isEqualTo(text);
    }

    private void expand(String text) {
        TreeCell<?> cell = (TreeCell<?>) treeCell(text);
        robot.interact(() -> cell.getTreeItem().setExpanded(true));
    }

    private String helpText() {
        TextFlow flow = robot.lookup(".help-text").queryAs(TextFlow.class);
        return flow.getChildren().stream().map(n -> ((Text) n).getText()).collect(Collectors.joining());
    }

    private void screenshot(String name) throws Exception {
        WaitForAsyncUtils.waitForFxEvents();
        Image image = WaitForAsyncUtils.asyncFx(() -> tree().getScene().getRoot().snapshot(null, null)).get();
        Path dir = Files.createDirectories(Path.of("target", "screenshots"));
        Files.write(dir.resolve(name + ".png"), toPng(image));
    }

    /** Minimal PNG encoder, avoids depending on javafx.swing + ImageIO in the module setup. */
    private static byte[] toPng(Image image) throws IOException {
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        PixelReader pixels = image.getPixelReader();
        var raw = new ByteArrayOutputStream();
        try (var deflater = new DeflaterOutputStream(raw)) {
            for (int y = 0; y < h; y++) {
                deflater.write(0);
                for (int x = 0; x < w; x++) {
                    int argb = pixels.getArgb(x, y);
                    deflater.write(argb >> 16 & 0xFF);
                    deflater.write(argb >> 8 & 0xFF);
                    deflater.write(argb & 0xFF);
                }
            }
        }
        var out = new ByteArrayOutputStream();
        var data = new DataOutputStream(out);
        data.write(new byte[] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' });
        var ihdr = new ByteArrayOutputStream();
        var ihdrData = new DataOutputStream(ihdr);
        ihdrData.writeInt(w);
        ihdrData.writeInt(h);
        ihdrData.write(new byte[] { 8, 2, 0, 0, 0 });
        chunk(data, "IHDR", ihdr.toByteArray());
        chunk(data, "IDAT", raw.toByteArray());
        chunk(data, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(DataOutputStream out, String type, byte[] content) throws IOException {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(content);
        out.writeInt(content.length);
        out.write(typeBytes);
        out.write(content);
        out.writeInt((int) crc.getValue());
    }
}
