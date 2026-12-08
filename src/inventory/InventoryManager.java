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

    private final java.util.ArrayList<StoreTransaction> transactions = new java.util.ArrayList<>();
    public List<StoreTransaction> getTransactions() { return List.copyOf(transactions); }
    public void loadState(List<Product> loaded, List<StoreTransaction> history) {
        transactions.clear();
        // Resolve legacy transaction IDs against existing batches where possible.
        for (StoreTransaction t : history) {
            if (t.batchNumber() == 0 && !t.batch().equals("-")) {
                String batchId = t.batch();
                for (Product p : loaded) {
                    StockBatch b = p.getBatches().stream().filter(x -> x.id().equals(batchId)).findFirst().orElse(null);
                    if (b != null) { t = new StoreTransaction(t.time(),t.kind(),t.product(),t.batch(),t.quantity(),t.unitCost(),t.unitPrice(),p.getId(),b.number(),t.note()); break; }
                }
            }
            transactions.add(t);
        }
        replaceAll(loaded);
    }
    private void log(Product p, StockBatch b, String kind, int quantity, double price, String note) {
        transactions.add(new StoreTransaction(java.time.LocalDateTime.now(), kind, p.getName(), b==null?"-":b.id(), quantity, b==null?0:b.cost(), price, p.getId(), b==null?0:b.number(), note + (b!=null && b.expiry()!=null ? " • Expiry " + b.expiry() : "")));
    }
    public void loadSamples(List<Product> samples) {
        transactions.clear();
        for (Product p : samples) for (StockBatch b : p.getBatches()) log(p,b,"OPENING_STOCK",b.quantity(),0,"Sample inventory");
        replaceAll(samples);
    }
    public void removeStock(Product p, StockBatch batch, int qty, String reason) {
        requireProduct(p);
        if (!p.getBatches().contains(batch) || qty <= 0 || qty > batch.quantity()) throw new InvalidProductException("Quantity must fit the selected batch.");
        if (!List.of("Sold", "Expired", "Damaged", "Missing", "Other").contains(reason)) throw new InvalidProductException("Choose a removal reason.");
        if (batch.expired() && reason.equals("Sold")) throw new InvalidProductException("Expired batches cannot be sold.");
        var batches = new java.util.ArrayList<>(p.getBatches()); int i = batches.indexOf(batch);
        if (qty == batch.quantity()) batches.remove(i); else batches.set(i,batch.withQuantity(batch.quantity()-qty));
        p.setBatches(batches); log(p,batch,"REMOVAL",qty,0,reason); refresh(p);
    }
    private void requireProduct(Product product) {
        if (!products.contains(product)) throw new InvalidProductException("Product not found.");
    }
    private void refresh(Product p) { products.set(products.indexOf(p), p); }
    public void receive(Product p, int quantity, double cost, java.time.LocalDate expiry) {
        requireProduct(p);
        if (cost < 0 || quantity < 1 || (long)p.getQuantity()+quantity > Product.MAX_QUANTITY) throw new InvalidProductException("Enter a valid quantity and unit cost.");
        if (p instanceof PerishableProduct && (expiry == null || !expiry.isAfter(java.time.LocalDate.now()))) throw new InvalidProductException("New perishable stock needs a future expiry date.");
        StockBatch b = StockBatch.create(expiry, quantity, cost).withNumber(p.getLastBatchNumber()+1);
        var batches = new java.util.ArrayList<>(p.getBatches()); batches.add(b); p.setBatches(batches);
        log(p,b,"RECEIPT",quantity,0,"Stock received"); refresh(p);
    }
    public void setBatchCost(Product p, StockBatch batch, double cost) {
        requireProduct(p);
        if (batch.cost() >= 0 || cost < 0) throw new InvalidProductException("Only unknown legacy costs can be entered here.");
        var batches = new java.util.ArrayList<>(p.getBatches()); int i = batches.indexOf(batch);
        if (i < 0) throw new InvalidProductException("Batch no longer exists.");
        batches.set(i,batch.withCost(cost)); p.setBatches(batches); log(p,batch.withCost(cost),"COST_UPDATED",0,0,"Acquisition cost set"); refresh(p);
    }
    public void transact(Product p, StockBatch batch, int qty, double price, boolean sale) {
        requireProduct(p);
        if (!p.getBatches().contains(batch) || qty <= 0 || qty > batch.quantity()) throw new InvalidProductException("Quantity must fit the selected batch.");
        if (batch.cost() < 0) throw new InvalidProductException("Enter this batch's acquisition cost first.");
        if (sale && batch.expired()) throw new InvalidProductException("Expired batches cannot be sold. Write them off instead.");
        if (!Double.isFinite(price) || price < 0 || price > Product.MAX_PRICE) throw new InvalidProductException("Invalid sale price.");
        StoreTransaction tx = new StoreTransaction(java.time.LocalDateTime.now(), sale?"SALE":"WRITE_OFF", p.getName(), batch.id(), qty, batch.cost(), sale?Math.round(price*100)/100.0:0,p.getId(),batch.number(),"");
        var batches = new java.util.ArrayList<>(p.getBatches()); int i = batches.indexOf(batch);
        if (qty == batch.quantity()) batches.remove(i); else batches.set(i,batch.withQuantity(batch.quantity()-qty));
        p.setBatches(batches); transactions.add(tx); refresh(p);
    }

    /** @return the live, observable list of products. */
    public ObservableList<Product> getProducts() {
        return products;
    }

    /** @return the next unused product id. */
    public int nextId() {
        int max = transactions.stream().mapToInt(StoreTransaction::productId).max().orElse(0);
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
        if (product.getBatches().stream().anyMatch(b -> b.cost() < 0)) throw new InvalidProductException("Enter acquisition cost for initial stock.");
        log(product,null,"PRODUCT_ADDED",0,0,"Product created");
        for (StockBatch b : product.getBatches()) log(product,b,"RECEIPT",b.quantity(),0,"Initial stock");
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
        updated.restoreBatches(old.getBatches(),old.getLastBatchNumber());
        log(updated,null,"PRODUCT_EDITED",0,0,"Edited product: " + old.getName());
        products.set(index, updated);
    }

    /**
     * Removes a product.
     *
     * @param product product to delete
     */
    public void remove(Product product) {
        if (product.getQuantity() != 0) throw new InvalidProductException("Remove remaining stock before deleting the product.");
        requireProduct(product); log(product,null,"PRODUCT_DELETED",0,0,"Product deleted");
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
        throw new InvalidProductException("Use + Stock or − Stock to select the correct batch.");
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
        return products.stream().mapToInt(p -> (int)p.getBatches().stream().filter(b -> b.expired() || b.nearExpiry()).count()).sum();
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
