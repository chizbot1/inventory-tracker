package inventory;

import java.time.LocalDateTime;
import java.util.List;

/** Immutable activity record. Legacy finance records remain readable. */
public record StoreTransaction(LocalDateTime time, String kind, String product, String batch, int quantity, double unitCost, double unitPrice, int productId, int batchNumber, String note) {
    public StoreTransaction {
        if (time == null || !List.of("RECEIPT", "SALE", "WRITE_OFF", "REMOVAL", "PRODUCT_ADDED", "PRODUCT_EDITED", "PRODUCT_DELETED", "OPENING_STOCK", "COST_UPDATED").contains(kind) || product == null || product.isBlank() || batch == null || batch.isBlank() || quantity < 0 || quantity > Product.MAX_QUANTITY || !Double.isFinite(unitCost) || unitCost < -1 || unitCost > Product.MAX_PRICE || !Double.isFinite(unitPrice) || unitPrice < 0 || unitPrice > Product.MAX_PRICE || productId < 0 || batchNumber < 0 || note == null || note.contains("\n") || note.contains("\r"))
            throw new InvalidProductException("Invalid activity record.");
    }
    public StoreTransaction(LocalDateTime time, String kind, String product, String batch, int quantity, double unitCost, double unitPrice) { this(time,kind,product,batch,quantity,unitCost,unitPrice,0,0,""); }
    public double revenue() { return kind.equals("SALE") ? quantity * unitPrice : 0; }
    public double cost() { return quantity * unitCost; }
    public double profit() { return kind.equals("SALE") ? revenue() - cost() : kind.equals("WRITE_OFF") ? -cost() : 0; }
    public String batchLabel() { return batchNumber > 0 ? "Batch " + batchNumber : batch.equals("-") ? "—" : "Legacy batch"; }
    public String toCsvRow() { return String.join(",", "@TX", time.toString(), kind, CsvStorage.escape(product), batch, String.valueOf(quantity), String.valueOf(unitCost), String.valueOf(unitPrice), String.valueOf(productId), String.valueOf(batchNumber), CsvStorage.escape(note)); }
    public static StoreTransaction fromCsv(List<String> f) {
        if (f.size()!=8 && f.size()!=11) throw new InvalidProductException("Invalid transaction columns.");
        return new StoreTransaction(LocalDateTime.parse(f.get(1)), f.get(2), f.get(3), f.get(4), Integer.parseInt(f.get(5)), Double.parseDouble(f.get(6)), Double.parseDouble(f.get(7)), f.size()==11?Integer.parseInt(f.get(8)):0, f.size()==11?Integer.parseInt(f.get(9)):0, f.size()==11?f.get(10):"");
    }
}
