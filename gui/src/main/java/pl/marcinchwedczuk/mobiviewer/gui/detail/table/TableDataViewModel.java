package pl.marcinchwedczuk.mobiviewer.gui.detail.table;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.util.List;

public final class TableDataViewModel implements DetailViewModel {
    private final List<String> columns;
    private final ObservableList<List<String>> rows;

    public TableDataViewModel(TableContent content) {
        this.columns = content.columns();
        this.rows = FXCollections.unmodifiableObservableList(FXCollections.observableList(content.rows()));
    }

    public List<String> columns() {
        return columns;
    }

    public ObservableList<List<String>> rows() {
        return rows;
    }
}
