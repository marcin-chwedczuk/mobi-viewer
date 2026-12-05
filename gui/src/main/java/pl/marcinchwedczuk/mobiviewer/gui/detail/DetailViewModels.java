package pl.marcinchwedczuk.mobiviewer.gui.detail;

import pl.marcinchwedczuk.mobiviewer.gui.detail.code.CodeViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.empty.EmptyViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.header.HeaderViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.hex.HexViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.image.ImageViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.table.TableDataViewModel;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

public final class DetailViewModels {
    private DetailViewModels() { }

    public static DetailViewModel forContent(NodeContent content) {
        return switch (content) {
            case EmptyContent c -> new EmptyViewModel(c.message());
            case HeaderContent c -> new HeaderViewModel(c);
            case TableContent c -> new TableDataViewModel(c);
            case ImageContent c -> new ImageViewModel(c);
            case TextContent c -> new CodeViewModel(c);
            case BinaryContent c -> new HexViewModel(c);
        };
    }
}
