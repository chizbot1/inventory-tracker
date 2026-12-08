package inventory;

import java.time.LocalDate;
import java.util.List;

public final class SampleData {
    private SampleData() {}

    public static List<Product> create() {
        return create(LocalDate.now());
    }

    static List<Product> create(LocalDate today) {
        if (today == null) {
            throw new IllegalArgumentException("today must not be null");
        }

        return List.of(
            new PerishableProduct(1, "Pandesal (pack)", "Bakery",
                25.00, 30, 10, today.plusDays(2)),
            new PerishableProduct(2, "Fresh Milk 1L", "Dairy",
                98.50, 12, 5, today.plusDays(20)),
            new PerishableProduct(3, "Sardines 155g", "Canned Goods",
                24.00, 60, 15, today.plusMonths(14)),
            new PerishableProduct(4, "Yogurt Cup", "Dairy",
                32.00, 8, 6, today.minusDays(3)),
            new PerishableProduct(5, "Instant Noodles", "Canned Goods",
                14.00, 4, 20, today.plusMonths(6)),
            new NonPerishableProduct(6, "Bath Soap", "Toiletries",
                38.00, 40, 10),
            new NonPerishableProduct(7, "Shampoo Sachet", "Toiletries",
                8.00, 150, 50),
            new NonPerishableProduct(8, "AA Batteries (2pc)", "Household",
                45.00, 0, 5),
            new NonPerishableProduct(9, "Ballpen (Black)", "School Supplies",
                12.00, 75, 20),
            new NonPerishableProduct(10, "Candle", "Household",
                10.00, 3, 10)
        );
    }
}
