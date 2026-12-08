package inventory;

import java.time.LocalDate;

/**
 * A product that does not expire, such as soap, batteries or school supplies.
 * Expiry checks always report "no problem".
 */
public class NonPerishableProduct extends Product {

    /**
     * Creates a non-perishable product.
     *
     * @param id                unique id
     * @param name              product name
     * @param category          category
     * @param price             unit price
     * @param quantity          units in stock
     * @param lowStockThreshold low-stock level
     * @throws InvalidProductException if any value is invalid
     */
    public NonPerishableProduct(int id, String name, String category, double price,
                                int quantity, int lowStockThreshold) {
        super(id, name, category, price, quantity, lowStockThreshold);
        if (quantity > 0) setBatches(java.util.List.of(StockBatch.create(null, quantity, -1)));
    }

    @Override
    public String getType() {
        return "Non-Perishable";
    }

    @Override
    public LocalDate getExpiryDate() {
        return null;
    }

    @Override
    public boolean isExpired() {
        return false;
    }

    @Override
    public boolean isNearExpiry() {
        return false;
    }
}
