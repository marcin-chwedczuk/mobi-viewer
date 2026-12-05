package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

@FunctionalInterface
public interface ErrorReporter {
    void reportError(String message, Throwable cause);
}
