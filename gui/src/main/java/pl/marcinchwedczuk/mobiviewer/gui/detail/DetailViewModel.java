package pl.marcinchwedczuk.mobiviewer.gui.detail;

import pl.marcinchwedczuk.mobiviewer.gui.detail.code.CodeViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.empty.EmptyViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.header.HeaderViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.hex.HexViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.image.ImageViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.table.TableDataViewModel;

/**
 * View model of the details (right) pane. Each implementation has a matching view.
 */
public sealed interface DetailViewModel
        permits EmptyViewModel, HeaderViewModel, TableDataViewModel, ImageViewModel, CodeViewModel, HexViewModel {
}
