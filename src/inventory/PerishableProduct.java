package inventory;

import java.time.LocalDate;

/**
 * A product that spoils, such as canned goods, bread or milk.
 * It carries an expiration date and raises expiry alerts.
 */
public class PerishableProduct extends Product {

    /** Number of days before expiry at which the "expires soon" alert starts. */
    public static final int NEAR_EXPIRY_DAYS = 7;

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
    public PerishableProduct(int id, String name, String category, double price,
                             int quantity, int lowStockThreshold, LocalDate expiryDate) {
        super(id, name, category, price, quantity, lowStockThreshold);
        setExpiryDate(expiryDate);
        if (quantity > 0) setBatches(java.util.List.of(StockBatch.create(expiryDate, quantity, -1)));
    }

    /**
     * Sets the expiry date.
     *
     * @param expiryDate the new date
     * @throws InvalidProductException if null or unrealistic (before 2000 or over 20 years ahead)
     */
    public final void setExpiryDate(LocalDate expiryDate) {
        if (expiryDate == null) {
            throw new InvalidProductException("Perishable products need an expiry date.");
        }
        if (expiryDate.isBefore(LocalDate.of(2000, 1, 1))
                || expiryDate.isAfter(LocalDate.now().plusYears(20))) {
            throw new InvalidProductException("Expiry date is out of the allowed range.");
        }
        this.expiryDate = expiryDate;
    }

    @Override
    public String getType() {
        return "Perishable";
    }

    @Override
    public LocalDate getExpiryDate() {
        return getBatches().stream().map(StockBatch::expiry).min(LocalDate::compareTo).orElse(expiryDate);
    }

    @Override
    public boolean isExpired() {
        return getBatches().stream().anyMatch(StockBatch::expired);
    }

    @Override
    public boolean isNearExpiry() {
        return getBatches().stream().anyMatch(StockBatch::nearExpiry);
    }
}
