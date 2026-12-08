package inventory;

import java.time.LocalDate;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.util.StringConverter;

/** Shared calendar appearance and explicit editor validation for both product forms. */
final class ExpiryDatePicker {
    private ExpiryDatePicker() {}
    static void configure(DatePicker picker, boolean futureOnly) {
        picker.getStyleClass().add("expiry-picker");
        picker.setEditable(true);
        picker.setPromptText("MM/DD/YYYY");
        picker.getEditor().setPromptText("MM/DD/YYYY");
        picker.setAccessibleText("Expiry date, MM/DD/YYYY");
        picker.setShowWeekNumbers(false);
        picker.setConverter(new StringConverter<LocalDate>() {
            @Override public String toString(LocalDate date) { return ExpiryDates.format(date); }
            @Override public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) return null;
                // DatePicker commits on focus changes; do not throw from the skin.
                // The form's read() performs strict validation before any stock mutation.
                try { return ExpiryDates.parse(text); }
                catch (InvalidProductException invalid) { return null; }
            }
        });
        if (futureOnly) picker.setDayCellFactory(control -> new DateCell() {
            @Override public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date == null || !date.isAfter(LocalDate.now()) || date.isAfter(LocalDate.now().plusYears(20)));
            }
        });
    }
    static LocalDate read(DatePicker picker) {
        return ExpiryDates.parse(picker.getEditor().getText());
    }
}
