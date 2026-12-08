package inventory;

/**
 * Thrown whenever product data fails validation (blank name, negative price,
 * stock below zero, malformed CSV value, and so on).
 *
 * <p>It extends {@link IllegalArgumentException} so it is unchecked, but the GUI
 * always catches it and shows the message to the user instead of crashing.</p>
 */
public class InvalidProductException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception with a user-friendly message.
     *
     * @param message explanation of what was wrong with the data
     */
    public InvalidProductException(String message) {
        super(message);
    }
}
