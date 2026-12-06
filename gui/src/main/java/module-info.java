module pl.marcinchwedczuk.mobiviewer.gui {
    requires pl.marcinchwedczuk.mobiviewer.domain;

    requires javafx.controls;
    requires javafx.fxml;
    requires org.fxmisc.richtext;
    requires org.fxmisc.flowless;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.fontawesome6;
    requires java.prefs;

    exports pl.marcinchwedczuk.mobiviewer.gui;

    // FXML controllers: allow FXMLLoader to instantiate them and inject @FXML private fields.
    opens pl.marcinchwedczuk.mobiviewer.gui.mainwindow to javafx.fxml;
    opens pl.marcinchwedczuk.mobiviewer.gui.detail.empty to javafx.fxml;
    opens pl.marcinchwedczuk.mobiviewer.gui.detail.header to javafx.fxml;
    opens pl.marcinchwedczuk.mobiviewer.gui.detail.table to javafx.fxml;
    opens pl.marcinchwedczuk.mobiviewer.gui.detail.image to javafx.fxml;
    opens pl.marcinchwedczuk.mobiviewer.gui.detail.code to javafx.fxml;
    opens pl.marcinchwedczuk.mobiviewer.gui.detail.hex to javafx.fxml;
}
