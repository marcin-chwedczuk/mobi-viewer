package pl.marcinchwedczuk.mobiviewer.gui.detail.hex;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.domain.structure.BinaryContent;

public final class HexViewModel implements DetailViewModel {
    private final ObservableList<String> lines;
    private final String info;

    public HexViewModel(BinaryContent content) {
        // HexDumpLines is a lazy list, the wrapper does not copy it.
        this.lines = FXCollections.unmodifiableObservableList(
                FXCollections.observableList(new HexDumpLines(content.baseOffset(), content.data())));
        int size = content.data().remaining();
        this.info = "%,d bytes · offset 0x%08X – 0x%08X".formatted(
                size, content.baseOffset(), content.baseOffset() + Math.max(0, size - 1));
    }

    public String headerLine() {
        return HexDumpLines.headerLine();
    }

    public ObservableList<String> lines() {
        return lines;
    }

    public String info() {
        return info;
    }
}
