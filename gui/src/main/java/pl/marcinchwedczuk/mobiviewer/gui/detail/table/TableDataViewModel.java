package pl.marcinchwedczuk.mobiviewer.gui.detail.table;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.RecordNavigator;

import java.util.List;

public final class TableDataViewModel implements DetailViewModel {
    static final String NO_HELP = "<p><i>No description available for this table.</i></p>";

    private final TableContent content;
    private final ObservableList<List<String>> rows;
    private final RecordNavigator navigator;

    public TableDataViewModel(TableContent content) {
        this(content, RecordNavigator.NONE);
    }

    public TableDataViewModel(TableContent content, RecordNavigator navigator) {
        this.content = content;
        this.navigator = navigator;
        this.rows = FXCollections.unmodifiableObservableList(FXCollections.observableList(content.rows()));
    }

    public List<String> columns() {
        return content.columns();
    }

    public ObservableList<List<String>> rows() {
        return rows;
    }

    public String helpHtml() {
        return content.helpHtml().isBlank() ? NO_HELP : content.helpHtml();
    }

    /** True when the row describes a record the user can go to. */
    public boolean canOpen(int row) {
        return row >= 0 && row < rows.size() && content.rowRecord(row).isPresent();
    }

    /** Goes to the record the row describes, if it describes one. */
    public void open(int row) {
        if (canOpen(row)) navigator.goToRecord(content.rowRecord(row).getAsInt());
    }
}
