package pl.marcinchwedczuk.mobiviewer.gui.detail.header;

import pl.marcinchwedczuk.mobiviewer.gui.detail.RecordNavigator;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.domain.structure.HeaderContent;

public final class HeaderViewModel implements DetailViewModel {
    static final String NO_SELECTION_HELP = "<p><i>Select a field to see its description.</i></p>";
    static final String NO_HELP = "<p><i>No description available for this field.</i></p>";

    private final ObservableList<FieldRow> fields;
    private final RecordNavigator navigator;
    private final ObjectProperty<FieldRow> selectedField = new SimpleObjectProperty<>(this, "selectedField");
    private final ReadOnlyStringWrapper helpHtml = new ReadOnlyStringWrapper(this, "helpHtml");

    public HeaderViewModel(HeaderContent content) {
        this(content, RecordNavigator.NONE);
    }

    public HeaderViewModel(HeaderContent content, RecordNavigator navigator) {
        this.navigator = navigator;
        fields = FXCollections.unmodifiableObservableList(FXCollections.observableList(
                content.fields().stream().map(FieldRow::of).toList()));

        helpHtml.bind(Bindings.createStringBinding(() -> {
            FieldRow field = selectedField.get();
            if (field == null) return NO_SELECTION_HELP;
            return field.helpHtml().isBlank() ? NO_HELP : field.helpHtml();
        }, selectedField));
    }

    /** Goes to the record the field points to, if it points to one. */
    public void follow(FieldRow field) {
        field.target().ifPresent(navigator::goToRecord);
    }

    public ObservableList<FieldRow> fields() {
        return fields;
    }

    public ObjectProperty<FieldRow> selectedFieldProperty() {
        return selectedField;
    }

    public ReadOnlyStringProperty helpHtmlProperty() {
        return helpHtml.getReadOnlyProperty();
    }
}
