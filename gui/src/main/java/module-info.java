module pl.marcinchwedczuk.mobiviewer.gui {
    requires pl.marcinchwedczuk.mobiviewer.domain;

    requires javafx.controls;
    requires javafx.fxml;

    exports pl.marcinchwedczuk.mobiviewer.gui;
    exports pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

    // Allow @FXML injection to private fields.
    opens pl.marcinchwedczuk.mobiviewer.gui.mainwindow;
}