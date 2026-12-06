package pl.marcinchwedczuk.mobiviewer.gui.detail;

/** Lets detail view models send the user to the node showing a PalmDB record. */
@FunctionalInterface
public interface RecordNavigator {
    RecordNavigator NONE = record -> { };

    void goToRecord(int record);
}
