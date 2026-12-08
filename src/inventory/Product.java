package inventory;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Abstract base class for every item sold in the shop.
 *
 * <p><b>OOP concepts shown here</b></p>
 * <ul>
 *   <li><b>Abstraction</b> - a generic {@code Product} cannot be created; only
 *       concrete kinds ({@link PerishableProduct}, {@link NonPerishableProduct}).</li>
 *   <li><b>Encapsulation</b> - all fields are private and every setter validates
 *       its input, so a {@code Product} can never hold invalid data.</li>
 *   <li><b>Polymorphism</b> - expiration rules are abstract methods that each
 *       subclass implements differently; {@link #getStatus()} works for both.</li>
 * </ul>
 */
public abstract class Product {

    /** Longest allowed product name or category. */
    public static final int MAX_TEXT_LENGTH = 50;
    /** Largest allowed stock quantity. */
    public static final int MAX_QUANTITY = 1_000_000;
    /** Largest allowed unit price (in pesos). */
    public static final double MAX_PRICE = 1_000_000.0;
    /** Default quantity at or below which a product is considered "low stock". */
    public static final int DEFAULT_LOW_STOCK = 5;

    private final int id;
    private String name;
    private String category;
    private double price;
    private int quantity;
    private java.util.List<StockBatch> batches = java.util.List.of();
    private int lowStockThreshold;
    private int lastBatchNumber;
    public int getLastBatchNumber() { return lastBatchNumber; }
    public void restoreBatches(java.util.List<StockBatch> loaded, int last) {
        lastBatchNumber = 0; setBatches(loaded); lastBatchNumber = Math.max(last, lastBatchNumber);
    }

    /**
     * Creates a product after validating every value.
     *
     * @param id                unique positive id
     * @param name              product name (1-50 characters, single line)
     * @param category          category name (1-50 characters, single line)
     * @param price             unit price, 0 to {@value #MAX_PRICE}
     * @param quantity          units in stock, 0 to {@value #MAX_QUANTITY}
     * @param lowStockThreshold quantity at or below which a low-stock alert shows
     * @throws InvalidProductException if any value is out of range or invalid
     */
    protected Product(int id, String name, String category, double price,
                      int quantity, int lowStockThreshold) {
        if (id <= 0) {
            throw new InvalidProductException("Product ID must be a positive number.");
        }
        this.id = id;
        setName(name);
        setCategory(category);
        setPrice(price);
        setQuantity(quantity);
        setLowStockThreshold(lowStockThreshold);
    }

    public java.util.List<StockBatch> getBatches() { return batches; }
    public final void setBatches(java.util.List<StockBatch> newBatches) {
        long total = 0;
        java.util.Set<String> ids = new java.util.HashSet<>();
        java.util.List<StockBatch> normalized = new java.util.ArrayList<>();
        java.util.Set<Integer> numbers = new java.util.HashSet<>();
        int next = lastBatchNumber;
        for (StockBatch b : newBatches) next = Math.max(next, b.number());
        for (StockBatch raw : newBatches) {
            StockBatch b = raw.number() == 0 ? raw.withNumber(++next) : raw;
            if (!numbers.add(b.number())) throw new InvalidProductException("Duplicate batch number.");
            normalized.add(b);
            if ((this instanceof PerishableProduct) != (b.expiry() != null) || !ids.add(b.id()))
                throw new InvalidProductException("Invalid or duplicate batch for this product.");
            total += b.quantity();
        }
        if (total > MAX_QUANTITY) throw new InvalidProductException("Stock exceeds maximum quantity.");
        batches = java.util.List.copyOf(normalized);
        lastBatchNumber = next;
        setQuantity((int) total);
    }
    public int getSellableQuantity() { return batches.stream().filter(b -> !b.expired()).mapToInt(StockBatch::quantity).sum(); }
    public double getKnownStockCost() { return batches.stream().filter(b -> b.cost() >= 0).mapToDouble(b -> b.quantity()*b.cost()).sum(); }
    public int getUnknownCostQuantity() { return batches.stream().filter(b -> b.cost() < 0).mapToInt(StockBatch::quantity).sum(); }
    public int getBatchCount() { return batches.size(); }

    // ------------------------------------------------------------------ abstract

    /** @return the display name of the product type, e.g. "Perishable". */
    public abstract String getType();

    /** @return the expiration date, or {@code null} if the product never expires. */
    public abstract LocalDate getExpiryDate();

    /** @return {@code true} if the product is already past its expiration date. */
    public abstract boolean isExpired();

    /** @return {@code true} if the product expires within the next few days. */
    public abstract boolean isNearExpiry();

    // ------------------------------------------------------------------ behaviour

    /**
     * Computes the retail value of the stock on hand.
     *
     * @return price multiplied by quantity
     */
    public double getTotalValue() {
        return price * quantity;
    }

    /** @return {@code true} if the stock is at or below the low-stock threshold. */
    public boolean isLowStock() {
        return getSellableQuantity() <= lowStockThreshold;
    }

    /**
     * Gives the single most important alert for this product. The same code works
     * for every subclass because it relies on the polymorphic expiry methods.
     *
     * @return "OUT OF STOCK", "EXPIRED", "EXPIRES SOON", "LOW STOCK" or "OK"
     */
    public String getStatus() {
        if (quantity == 0) {
            return "OUT OF STOCK";
        }
        if (isExpired()) {
            return "EXPIRED";
        }
        if (isNearExpiry()) {
            return "EXPIRES SOON";
        }
        if (isLowStock()) {
            return "LOW STOCK";
        }
        return "OK";
    }

    /** @return {@code true} if the product needs the shop owner's attention. */
    public boolean hasAlert() {
        return !"OK".equals(getStatus());
    }

    /**
     * Converts the product to one CSV line (without a trailing newline).
     *
     * @return comma separated, properly quoted text
     */
    public String toCsvRow() {
        LocalDate expiry = getExpiryDate();
        return String.join(",",
                CsvStorage.escape(getType()),
                String.valueOf(id),
                CsvStorage.escape(name),
                CsvStorage.escape(category),
                String.format(Locale.ROOT, "%.2f", price),
                String.valueOf(quantity),
                String.valueOf(lowStockThreshold),
                expiry == null ? "" : expiry.toString(),
                batches.stream().map(b -> String.join("~", b.id(), b.received().toString(), b.expiry()==null ? "" : b.expiry().toString(), String.valueOf(b.quantity()), String.valueOf(b.cost()), String.valueOf(b.number()))).collect(java.util.stream.Collectors.joining(";")), String.valueOf(lastBatchNumber));
    }

    // ------------------------------------------------------------------ getters

    /** @return the unique id. */
    public int getId() { return id; }

    /** @return the product name. */
    public String getName() { return name; }

    /** @return the category. */
    public String getCategory() { return category; }

    /** @return the unit price. */
    public double getPrice() { return price; }

    /** @return the units in stock. */
    public int getQuantity() { return quantity; }

    /** @return the low-stock threshold. */
    public int getLowStockThreshold() { return lowStockThreshold; }

    // ------------------------------------------------------------------ validating setters

    /**
     * Sets the name.
     *
     * @param name new name (trimmed)
     * @throws InvalidProductException if blank, too long or multi-line
     */
    public final void setName(String name) {
        this.name = cleanText(name, "Product name");
    }

    /**
     * Sets the category.
     *
     * @param category new category (trimmed)
     * @throws InvalidProductException if blank, too long or multi-line
     */
    public final void setCategory(String category) {
        this.category = cleanText(category, "Category");
    }

    /**
     * Sets the unit price, rounded to centavos.
     *
     * @param price new price
     * @throws InvalidProductException if not a number, negative or above the maximum
     */
    public final void setPrice(double price) {
        if (Double.isNaN(price) || Double.isInfinite(price)) {
            throw new InvalidProductException("Price must be a valid number.");
        }
        if (price < 0 || price > MAX_PRICE) {
            throw new InvalidProductException(
                    String.format("Price must be between 0 and %,.0f.", MAX_PRICE));
        }
        this.price = Math.round(price * 100.0) / 100.0;
    }

    /**
     * Sets the stock quantity.
     *
     * @param quantity new quantity
     * @throws InvalidProductException if negative or above the maximum
     */
    public final void setQuantity(int quantity) {
        if (quantity < 0 || quantity > MAX_QUANTITY) {
            throw new InvalidProductException(
                    String.format("Quantity must be between 0 and %,d.", MAX_QUANTITY));
        }
        this.quantity = quantity;
    }

    /**
     * Sets the low-stock threshold.
     *
     * @param threshold new threshold
     * @throws InvalidProductException if negative or above the maximum quantity
     */
    public final void setLowStockThreshold(int threshold) {
        if (threshold < 0 || threshold > MAX_QUANTITY) {
            throw new InvalidProductException(
                    String.format("Low-stock level must be between 0 and %,d.", MAX_QUANTITY));
        }
        this.lowStockThreshold = threshold;
    }

    private static String cleanText(String text, String label) {
        if (text == null || text.trim().isEmpty()) {
            throw new InvalidProductException(label + " cannot be empty.");
        }
        String trimmed = text.trim();
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw new InvalidProductException(
                    label + " must be at most " + MAX_TEXT_LENGTH + " characters.");
        }
        if (trimmed.matches("(?s).*\\R.*")) {
            throw new InvalidProductException(label + " must be on a single line.");
        }
        return trimmed;
    }

    @Override
    public String toString() {
        return getType() + "[" + id + ", " + name + ", qty=" + quantity + "]";
    }
}
