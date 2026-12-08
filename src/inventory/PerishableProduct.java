package inventory;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A product that spoils, such as canned goods, bread or milk.
 * It carries an expiration date and raises expiry alerts.
 */
public final class PerishableProduct extends Product {

    /** Number of days before expiry at which the "expires soon" alert starts. */
    public static final int NEAR_EXPIRY_DAYS = 7;

    private static final LocalDate MIN_EXPIRY_DATE = LocalDate.of(2000, 1, 1);
    private static final int MAX_EXPIRY_YEARS = 20;

    private LocalDate expiryDate;

    /**
     * Creates a perishable product.
     *
     * @param id                unique id
     * @param name              product name
     * @param category          category
     * @param price             unit price
     * @param quantity          units in stock
     * @param lowStockThreshold low-stock level
     * @param expiryDate        expiration date (required)
     * @throws InvalidProductException if any value is invalid
     */
    public PerishableProduct(
            int id,
            String name,
            String category,
            double price,
            int quantity,
            int lowStockThreshold,
            LocalDate expiryDate) {
        super(id, name, category, price, quantity, lowStockThreshold);
        setExpiryDate(expiryDate);
    }

    /**
     * Sets the expiry date.
     *
     * @param expiryDate the new date
     * @throws InvalidProductException if null or outside the allowed range
     */
    public final void setExpiryDate(LocalDate expiryDate) {
        Objects.requireNonNull(expiryDate,
                "Perishable products need an expiry date.");

        LocalDate today = LocalDate.now();
        LocalDate maximumDate = today.plusYears(MAX_EXPIRY_YEARS);

        if (expiryDate.isBefore(MIN_EXPIRY_DATE)
                || expiryDate.isAfter(maximumDate)) {
            throw new InvalidProductException(
                    "Expiry date is out of the allowed range.");
        }

        this.expiryDate = expiryDate;
    }

    @Override
    public String getType() {
        return "Perishable";
    }

    @Override
    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    @Override
    public boolean isExpired() {
        return expiryDate.isBefore(LocalDate.now());
    }

    @Override
    public boolean isNearExpiry() {
        LocalDate today = LocalDate.now();
        return !expiryDate.isBefore(today)
                && !expiryDate.isAfter(today.plusDays(NEAR_EXPIRY_DAYS));
    }
}
