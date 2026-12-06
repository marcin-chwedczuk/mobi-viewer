package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.stage.Stage;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextLanguage;

import static org.assertj.core.api.Assertions.assertThat;

public class CodeViewIT {
    private final FxRobot robot = new FxRobot();

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    private int linesOfFirstParagraph() throws Exception {
        WaitForAsyncUtils.waitForFxEvents();
        CodeArea area = robot.lookup(".code-area").queryAs(CodeArea.class);
        return WaitForAsyncUtils.asyncFx(() -> area.getParagraphLinesCount(0)).get();
    }

    @Test
    public void wrapping_turned_off_and_on_again_wraps_at_the_view_width() throws Exception {
        Stage stage = FxToolkit.registerPrimaryStage();
        var loader = new FXMLLoader(CodeView.class.getResource("CodeView.fxml"));
        WaitForAsyncUtils.asyncFx(() -> {
            stage.setScene(new Scene(loader.load(), 600, 400));
            CodeView view = loader.getController();
            // Many long lines: unwrapped, more of them fit on screen than wrapped, and Flowless remembered
            // the widths of those that scroll out of view once wrapping is back on.
            String line = "<p>" + "word ".repeat(600) + "</p>\n";
            view.bind(new CodeViewModel(new TextContent(line.repeat(100), TextLanguage.HTML)));
            stage.show();
            return null;
        }).get();
        CheckBox wrap = robot.lookup(".code-view .check-box").queryAllAs(CheckBox.class).stream()
                .filter(c -> c.getText().equals("Wrap lines")).findFirst().orElseThrow();

        int wrapped = linesOfFirstParagraph();
        assertThat(wrap.isSelected()).isTrue();
        assertThat(wrapped).isGreaterThan(5);

        robot.interact(() -> wrap.setSelected(false));
        assertThat(linesOfFirstParagraph()).isEqualTo(1);

        robot.interact(() -> wrap.setSelected(true));
        assertThat(linesOfFirstParagraph()).isEqualTo(wrapped);
    }
}
