package inventory;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;

/** User-facing date format only; CSV storage continues to use ISO dates. */
final class ExpiryDates {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter
            .ofPattern("MM/dd/uuuu", Locale.US).withResolverStyle(ResolverStyle.STRICT);
    private ExpiryDates() {}
    static String format(LocalDate date) { return date == null ? "" : FORMAT.format(date); }
    static LocalDate parse(String text) {
        if (text == null || text.isBlank()) throw new InvalidProductException("Enter an expiry date (MM/DD/YYYY).");
        try { return LocalDate.parse(text.trim(), FORMAT); }
        catch (DateTimeParseException e) { throw new InvalidProductException("Enter a valid expiry date in MM/DD/YYYY format."); }
    }
}
