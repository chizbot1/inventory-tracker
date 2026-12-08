package inventory;

import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Holds the shop's products and contains all business rules for changing them:
 * adding, replacing, removing, adjusting stock, searching and computing totals.
 *
 * <p>The list is observable so the GUI table and summary refresh automatically
 * whenever something changes.</p>
 */
public class InventoryManager {

    private final ObservableList<Product> products = FXCollections.observableArrayList();

    /** @return the live, observable list of products. */
    public ObservableList<Product> getProducts() {
        return products;
    }

    /** @return the next unused product id. */
    public int nextId() {
        int max = 0;
        for (Product p : products) {
            max = Math.max(max, p.getId());
        }
        return max + 1;
    }

    /**
     * Checks whether another product already has the same name and category.
     *
     * @param name     product name
     * @param category category
     * @param ignoreId id of a product to ignore (used while editing), or -1
     * @return {@code true} if a duplicate exists
     */
    public boolean isDuplicate(String name, String category, int ignoreId) {
        String n = name.trim().toLowerCase(Locale.ROOT);
        String c = category.trim().toLowerCase(Locale.ROOT);
        for (Product p : products) {
            if (p.getId() != ignoreId
                    && p.getName().toLowerCase(Locale.ROOT).equals(n)
                    && p.getCategory().toLowerCase(Locale.ROOT).equals(c)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds a new product.
     *
     * @param product product to add
     * @throws InvalidProductException if null or a duplicate name/category exists
     */
    public void add(Product product) {
        if (product == null) {
            throw new InvalidProductException("No product to add.");
        }
        if (isDuplicate(product.getName(), product.getCategory(), -1)) {
            throw new InvalidProductException(
                    "\"" + product.getName() + "\" already exists in " + product.getCategory() + ".");
        }
        products.add(product);
    }

    /**
     * Replaces an existing product (used by the edit dialog).
     *
     * @param old     product currently in the inventory
     * @param updated the new version
     * @throws InvalidProductException if the product is missing or would become a duplicate
     */
    public void replace(Product old, Product updated) {
        int index = products.indexOf(old);
        if (index < 0) {
            throw new InvalidProductException("That product no longer exists.");
        }
        if (isDuplicate(updated.getName(), updated.getCategory(), old.getId())) {
            throw new InvalidProductException(
                    "\"" + updated.getName() + "\" already exists in " + updated.getCategory() + ".");
        }
        products.set(index, updated);
    }

    /**
     * Removes a product.
     *
     * @param product product to delete
     */
    public void remove(Product product) {
        products.remove(product);
    }

    /**
     * Adds or subtracts stock.
     *
     * @param product product to change
     * @param delta   positive to add stock, negative to remove stock
     * @throws InvalidProductException if the result would be below zero or above the maximum
     */
    public void adjustStock(Product product, int delta) {
        int index = products.indexOf(product);
        if (index < 0) {
            throw new InvalidProductException("That product no longer exists.");
        }
        long result = (long) product.getQuantity() + delta;
        if (result < 0) {
            throw new InvalidProductException(
                    "Cannot remove " + Math.abs(delta) + " - only " + product.getQuantity()
                            + " of \"" + product.getName() + "\" in stock.");
        }
        if (result > Product.MAX_QUANTITY) {
            throw new InvalidProductException(
                    String.format("Stock cannot exceed %,d units.", Product.MAX_QUANTITY));
        }
        product.setQuantity((int) result);
        products.set(index, product); // fires a change so the table and totals refresh
    }

    /**
     * Replaces the whole inventory (used after loading a CSV file).
     *
     * @param newProducts products to load
     */
    public void replaceAll(List<Product> newProducts) {
        products.setAll(newProducts);
    }

    /** @return all distinct category names in alphabetical order. */
    public List<String> getCategories() {
        TreeSet<String> set = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Product p : products) {
            set.add(p.getCategory());
        }
        return List.copyOf(set);
    }

    /** @return total retail value of everything in stock. */
    public double getTotalValue() {
        double total = 0;
        for (Product p : products) {
            total += p.getTotalValue();
        }
        return total;
    }

    /** @return total number of units across all products. */
    public long getTotalUnits() {
        long total = 0;
        for (Product p : products) {
            total += p.getQuantity();
        }
        return total;
    }

    /** @return number of products at or below their low-stock level. */
    public int countLowStock() {
        int count = 0;
        for (Product p : products) {
            if (p.isLowStock()) {
                count++;
            }
        }
        return count;
    }

    /** @return number of products that are expired or expiring soon (with stock left). */
    public int countExpiryAlerts() {
        int count = 0;
        for (Product p : products) {
            if (p.getQuantity() > 0 && (p.isExpired() || p.isNearExpiry())) {
                count++;
            }
        }
        return count;
    }

    /**
     * Decides whether a product passes the search and filter controls.
     *
     * @param p          product to test
     * @param search     text typed in the search box (matches name or category), may be null
     * @param category   selected category, or null/empty for all categories
     * @param alertsOnly if true, only products with an alert pass
     * @return {@code true} if the product should be shown
     */
    public static boolean matches(Product p, String search, String category, boolean alertsOnly) {
        if (category != null && !category.isEmpty()
                && !p.getCategory().equalsIgnoreCase(category)) {
            return false;
        }
        if (alertsOnly && !p.hasAlert()) {
            return false;
        }
        if (search == null || search.trim().isEmpty()) {
            return true;
        }
        String q = search.trim().toLowerCase(Locale.ROOT);
        return p.getName().toLowerCase(Locale.ROOT).contains(q)
                || p.getCategory().toLowerCase(Locale.ROOT).contains(q);
    }
}
