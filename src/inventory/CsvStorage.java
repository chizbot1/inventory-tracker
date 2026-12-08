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
            "type,id,name,category,price,quantity,lowStockThreshold,expiryDate";

    private CsvStorage() {
        // utility class - no instances
    }

    /** Result of a load: the good products plus a message for every skipped line. */
    public static class LoadResult {
        private final List<Product> products = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

        /** @return products read successfully. */
        public List<Product> getProducts() {
            return products;
        }

        /** @return one message per line that had to be skipped. */
        public List<String> getErrors() {
            return errors;
        }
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
        Path absolute = file.toAbsolutePath();
        Path parent = absolute.getParent();

        if (parent == null) {
            parent = Path.of(".").toAbsolutePath();
        }

        Files.createDirectories(parent);

        Path temp = Files.createTempFile(
                parent,
                absolute.getFileName().toString(),
                ".tmp");

        try (BufferedWriter out =
                     Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            out.write(HEADER);
            out.newLine();

            for (Product product : products) {
                out.write(product.toCsvRow());
                out.newLine();
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(temp);
            throw e;
        }

        try {
            Files.move(
                    temp,
                    absolute,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (UnsupportedOperationException | IOException e) {
            Files.move(
                    temp,
                    absolute,
                    StandardCopyOption.REPLACE_EXISTING);
        }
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

        try (BufferedReader in =
                     Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            int lineNo = 0;

            while ((line = in.readLine()) != null) {
                lineNo++;

                if (lineNo == 1) {
                    line = line.replaceFirst("^\\uFEFF", "");
                }

                if (line.trim().isEmpty()
                        || (lineNo == 1 && line.startsWith("type,"))) {
                    continue;
                }

                try {
                    Product product = parseProduct(line);

                    if (!usedIds.add(product.getId())) {
                        throw new InvalidProductException(
                                "duplicate ID " + product.getId());
                    }

                    result.products.add(product);
                } catch (InvalidProductException
                         | DateTimeParseException
                         | NumberFormatException e) {
                    result.errors.add(
                            "Line " + lineNo + ": " + e.getMessage());
                }
            }
        }

        return result;
    }

    private static Product parseProduct(String line) {
        List<String> fields = splitLine(line);

        if (fields.size() != 8) {
            throw new InvalidProductException(
                    "expected 8 columns but found " + fields.size());
        }

        String type = fields.get(0).trim();
        int id = Integer.parseInt(fields.get(1).trim());
        String name = fields.get(2);
        String category = fields.get(3);
        double price = Double.parseDouble(fields.get(4).trim());
        int quantity = Integer.parseInt(fields.get(5).trim());
        int threshold = Integer.parseInt(fields.get(6).trim());

        if (name == null || name.trim().isEmpty()) {
            throw new InvalidProductException("name cannot be empty");
        }

        if (!Double.isFinite(price)) {
            throw new InvalidProductException("price must be finite");
        }

        if (price < 0) {
            throw new InvalidProductException("price cannot be negative");
        }

        if (quantity < 0) {
            throw new InvalidProductException("quantity cannot be negative");
        }

        if (threshold < 0) {
            throw new InvalidProductException(
                    "low-stock threshold cannot be negative");
        }

        if (type.equalsIgnoreCase("Perishable")) {
            LocalDate expiry = LocalDate.parse(fields.get(7).trim());
            return new PerishableProduct(
                    id,
                    name,
                    category,
                    price,
                    quantity,
                    threshold,
                    expiry);
        }

        if (type.equalsIgnoreCase("Non-Perishable")) {
            return new NonPerishableProduct(
                    id,
                    name,
                    category,
                    price,
                    quantity,
                    threshold);
        }

        throw new InvalidProductException(
                "unknown product type \"" + type + "\"");
    }

    /**
     * Wraps a value in quotes if it contains a comma, quote or line break.
     *
     * @param value raw text
     * @return CSV-safe text
     */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }

        if (value.contains(",")
                || value.contains("\"")
                || value.contains("\n")
                || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }

        return value;
    }

    /**
     * Splits one CSV line into fields, honouring quoted values.
     *
     * @param line the raw line
     * @return the list of fields
     * @throws InvalidProductException if a quote is never closed or is used incorrectly
     */
    static List<String> splitLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean quoteClosed = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);

            if (inQuotes) {
                if (c == '"' && i + 1 < line.length()
                        && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                    quoteClosed = true;
                } else {
                    current.append(c);
                }

                continue;
            }

            if (quoteClosed) {
                if (c == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                    quoteClosed = false;
                } else if (!Character.isWhitespace(c)) {
                    throw new InvalidProductException(
                            "unexpected character after closing quotation mark");
                }

                continue;
            }

            if (c == '"' && current.length() == 0) {
                inQuotes = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else if (c == '"') {
                throw new InvalidProductException(
                        "unexpected quotation mark");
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
