package pl.marcinchwedczuk.mobiviewer.gui.detail.empty;

import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;

import java.util.Objects;

public final class EmptyViewModel implements DetailViewModel {
    private final String message;

    public EmptyViewModel(String message) {
        this.message = Objects.requireNonNull(message, "message");
    }

    public String message() {
        return message;
    }
}
