package inventory;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** A delivery lot with its own acquisition cost and expiry. Cost -1 means legacy/unknown. */
public record StockBatch(String id, LocalDate received, LocalDate expiry, int quantity, double cost, int number) {
    public StockBatch {
        if (number < 0 || id == null || !id.matches("[A-Za-z0-9-]{1,64}") || received == null || quantity < 1 || quantity > Product.MAX_QUANTITY)
            throw new InvalidProductException("Invalid batch ID, receipt date or quantity.");
        if (cost != -1 && (!Double.isFinite(cost) || cost < 0 || cost > Product.MAX_PRICE))
            throw new InvalidProductException("Unit cost must be between 0 and 1,000,000.");
        if (cost >= 0) cost = Math.round(cost * 100) / 100.0;
        if (expiry != null && (expiry.isBefore(LocalDate.of(2000,1,1)) || expiry.isAfter(LocalDate.now().plusYears(20))))
            throw new InvalidProductException("Expiry date is out of range.");
    }
    public StockBatch(String id, LocalDate received, LocalDate expiry, int quantity, double cost) { this(id, received, expiry, quantity, cost, 0); }
    public StockBatch withNumber(int n) { return new StockBatch(id, received, expiry, quantity, cost, n); }
    public String label() { return number > 0 ? "Batch " + number : "Legacy batch"; }
    public static StockBatch create(LocalDate expiry, int quantity, double cost) {
        return new StockBatch(UUID.randomUUID().toString(), LocalDate.now(), expiry, quantity, cost);
    }
    public String shortId() { return id.substring(0, Math.min(8, id.length())); }
    public boolean expired() { return expiry != null && !expiry.isAfter(LocalDate.now()); }
    public long daysLeft() { return expiry == null ? Long.MAX_VALUE : ChronoUnit.DAYS.between(LocalDate.now(), expiry); }
    public boolean nearExpiry() { return !expired() && daysLeft() <= 7; }
    public StockBatch withQuantity(int n) { return new StockBatch(id, received, expiry, n, cost, number); }
    public StockBatch withCost(double c) { return new StockBatch(id, received, expiry, quantity, c, number); }
    public int discountPercent() { long d = daysLeft(); return expired() || d > 7 ? 0 : d <= 2 ? 30 : d <= 4 ? 20 : 10; }
    /** No automatic below-cost markdown. Unknown-cost stock must be configured first. */
    public double suggestedPrice(double retail) {
        if (cost < 0 || expired()) throw new InvalidProductException("Set cost first; expired goods must not be sold.");
        if (cost > retail) return retail; // do not suggest a further markdown on an existing negative margin
        return Math.min(retail, Math.max(cost, Math.round(retail * (100-discountPercent())) / 100.0));
    }
}
