package inventory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Saves and loads the inventory as a plain {@code .csv} file.
 *
 * <p>Loading is forgiving: a damaged line is skipped and reported instead of
 * crashing the program, so one typo in the file never destroys the whole inventory.</p>
 */
public final class CsvStorage {

    /** First line of every saved file. */
    public static final String HEADER =
            "type,id,name,category,price,quantity,lowStockThreshold,expiryDate,batches,lastBatchNumber";

    private CsvStorage() {
        // utility class - no instances
    }

    /** Result of a load: the good products plus a message for every skipped line. */
    public static class LoadResult {
        private final List<Product> products = new ArrayList<>();
        private final List<StoreTransaction> transactions = new ArrayList<>();
        public List<StoreTransaction> getTransactions() { return transactions; }
        private final List<String> errors = new ArrayList<>();

        /** @return products read successfully. */
        public List<Product> getProducts() { return products; }

        /** @return one message per line that had to be skipped. */
        public List<String> getErrors() { return errors; }
    }

    /**
     * Writes all products to a CSV file. The data is written to a temporary file
     * first and then moved into place so a crash cannot leave a half-written file.
     *
     * @param file     destination path
     * @param products products to save
     * @throws IOException if the file cannot be written
     */
    public static void save(Path file, Collection<Product> products) throws IOException {
        save(file, products, List.of());
    }
    public static void save(Path file, Collection<Product> products, Collection<StoreTransaction> transactions) throws IOException {
        Path absolute = file.toAbsolutePath();
        Path temp = absolute.resolveSibling(absolute.getFileName() + ".tmp");
        try (BufferedWriter out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            out.write(HEADER);
            out.newLine();
            for (Product p : products) {
                out.write(p.toCsvRow());
                out.newLine();
            }
            for (StoreTransaction tx : transactions) { out.write(tx.toCsvRow()); out.newLine(); }
        }
        try { Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException e) { Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING); }
    }

    /**
     * Reads products from a CSV file.
     *
     * @param file file to read
     * @return the products found and any per-line errors
     * @throws IOException if the file cannot be opened or read
     */
    public static LoadResult load(Path file) throws IOException {
        LoadResult result = new LoadResult();
        Set<Integer> usedIds = new HashSet<>();
        try (BufferedReader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            int lineNo = 0;
            while ((line = in.readLine()) != null) {
                lineNo++;
                if (line.trim().isEmpty() || (lineNo == 1 && line.startsWith("type,"))) {
                    continue;
                }
                try {
                    if (line.startsWith("@TX,")) { result.transactions.add(StoreTransaction.fromCsv(splitLine(line))); continue; }
                    Product p = parseProduct(line);
                    if (!usedIds.add(p.getId())) {
                        throw new InvalidProductException("duplicate ID " + p.getId());
                    }
                    result.products.add(p);
                } catch (InvalidProductException | DateTimeParseException | NumberFormatException e) {
                    result.errors.add("Line " + lineNo + ": " + e.getMessage());
                }
            }
        }
        return result;
    }

    private static Product parseProduct(String line) {
        List<String> f = splitLine(line);
        if (f.size() != 8 && f.size() != 9 && f.size() != 10) {
            throw new InvalidProductException("expected 8, 9 or 10 columns but found " + f.size());
        }
        String type = f.get(0).trim();
        int id = Integer.parseInt(f.get(1).trim());
        String name = f.get(2);
        String category = f.get(3);
        double price = Double.parseDouble(f.get(4).trim());
        int qty = Integer.parseInt(f.get(5).trim());
        int threshold = Integer.parseInt(f.get(6).trim());

        Product product;
        if (type.equalsIgnoreCase("Perishable")) {
            LocalDate expiry = LocalDate.parse(f.get(7).trim());
            product = new PerishableProduct(id, name, category, price, qty, threshold, expiry);
        } else if (type.equalsIgnoreCase("Non-Perishable")) {
            product = new NonPerishableProduct(id, name, category, price, qty, threshold);
        } else throw new InvalidProductException("Unknown product type: " + type);
        if (f.size() >= 9) {
            List<StockBatch> batches = new ArrayList<>();
            if (!f.get(8).isEmpty()) for (String encoded : f.get(8).split(";")) {
                String[] b = encoded.split("~", -1);
                if (b.length != 5 && b.length != 6) throw new InvalidProductException("Invalid batch columns.");
                batches.add(new StockBatch(b[0], LocalDate.parse(b[1]), b[2].isEmpty()?null:LocalDate.parse(b[2]), Integer.parseInt(b[3]), Double.parseDouble(b[4]), b.length==6?Integer.parseInt(b[5]):0));
            }
            product.restoreBatches(batches, f.size()==10?Integer.parseInt(f.get(9)):0);
            if (product.getQuantity() != qty) throw new InvalidProductException("Batch quantities do not match product total.");
        }
        return product;
    }

    /**
     * Wraps a value in quotes if it contains a comma, quote or line break.
     *
     * @param value raw text
     * @return CSV-safe text
     */
    public static String escape(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /**
     * Splits one CSV line into fields, honouring quoted values.
     *
     * @param line the raw line
     * @return the list of fields
     * @throws InvalidProductException if a quote is never closed
     */
    static List<String> splitLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (inQuotes) {
            throw new InvalidProductException("unclosed quotation mark");
        }
        fields.add(current.toString());
        return fields;
    }
}
