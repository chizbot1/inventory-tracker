package inventory;

/**
 * Thrown when product data is malformed or violates validation rules.
 */
public final class InvalidProductException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public InvalidProductException(String message) {
        super(message);
    }

    public InvalidProductException(String message, Throwable cause) {
        super(message, cause);
    }
}
