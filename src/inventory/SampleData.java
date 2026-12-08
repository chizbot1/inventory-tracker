package inventory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Provides a starter inventory of typical sari-sari store items, used the first
 * time the program runs (when no saved CSV file exists yet).
 */
public final class SampleData {

    private SampleData() {
        // utility class - no instances
    }

    /** @return a fresh list of example products, some deliberately triggering alerts. */
    public static List<Product> create() {
        LocalDate today = LocalDate.now();
        List<Product> list = new ArrayList<>();
        list.add(new PerishableProduct(1, "Pandesal (pack)", "Bakery", 25.00, 30, 10, today.plusDays(2)));
        list.add(new PerishableProduct(2, "Fresh Milk 1L", "Dairy", 98.50, 12, 5, today.plusDays(20)));
        list.add(new PerishableProduct(3, "Sardines 155g", "Canned Goods", 24.00, 60, 15, today.plusMonths(14)));
        list.add(new PerishableProduct(4, "Yogurt Cup", "Dairy", 32.00, 8, 6, today.minusDays(3)));
        list.add(new PerishableProduct(5, "Instant Noodles", "Canned Goods", 14.00, 4, 20, today.plusMonths(6)));
        list.add(new NonPerishableProduct(6, "Bath Soap", "Toiletries", 38.00, 40, 10));
        list.add(new NonPerishableProduct(7, "Shampoo Sachet", "Toiletries", 8.00, 150, 50));
        list.add(new NonPerishableProduct(8, "AA Batteries (2pc)", "Household", 45.00, 0, 5));
        list.add(new NonPerishableProduct(9, "Ballpen (Black)", "School Supplies", 12.00, 75, 20));
        list.add(new NonPerishableProduct(10, "Candle", "Household", 10.00, 3, 10));
        // Example costs only, to demonstrate the cost-protected markdown suggestions.
        for (Product p : list) {
            p.setBatches(p.getBatches().stream().map(b -> b.withCost(Math.round(p.getPrice()*0.65*100)/100.0)).toList());
        }
        Product milk = list.get(1);
        milk.setBatches(java.util.List.of(milk.getBatches().get(0).withQuantity(8), StockBatch.create(today.plusDays(4),4,64.03)));
        return list;
    }
}
