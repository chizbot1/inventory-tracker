package inventory;

import java.time.LocalDate;
import java.util.Optional;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

/**
 * The "Add Product" / "Edit Product" pop-up form.
 *
 * <p>Every field is typed as free text so the program can check it itself.
 * Bad input (letters in a number box, negative values, missing dates, duplicates)
 * keeps the dialog open and shows a red message instead of closing or crashing.</p>
 */
public class ProductDialog {

    private static final String PERISHABLE = "Perishable";
    private static final String NON_PERISHABLE = "Non-Perishable";

    private final InventoryManager manager;
    private final Product existing;

    private final ComboBox<String> typeBox = new ComboBox<>();
    private final TextField nameField = new TextField();
    private final ComboBox<String> categoryBox = new ComboBox<>();
    private final TextField priceField = new TextField();
    private final TextField quantityField = new TextField();
    private final TextField thresholdField = new TextField();
    private final DatePicker expiryPicker = new DatePicker();
    private final Label errorLabel = new Label();

    private Product built;

    /**
     * Creates the dialog helper.
     *
     * @param manager  inventory (used for categories and duplicate checks)
     * @param existing product being edited, or {@code null} when adding a new one
     */
    public ProductDialog(InventoryManager manager, Product existing) {
        this.manager = manager;
        this.existing = existing;
    }

    /**
     * Shows the dialog and waits for the user.
     *
     * @param owner window the dialog belongs to
     * @return the validated product, or empty if the user cancelled
     */
    public Optional<Product> showAndWait(Window owner) {
        Dialog<Product> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(existing == null ? "Add Product" : "Edit Product");
        dialog.setHeaderText(existing == null
                ? "Enter the details of the new product."
                : "Update the details of \"" + existing.getName() + "\".");

        ButtonType saveType = new ButtonType("Save", ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        setUpFields();
        dialog.getDialogPane().setContent(buildForm());

        // Validate when Save is pressed; consuming the event keeps the dialog open.
        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveType);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            try {
                built = buildProduct();
            } catch (InvalidProductException | NumberFormatException e) {
                errorLabel.setText(friendlyMessage(e));
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == saveType ? built : null);
        return dialog.showAndWait();
    }

    private void setUpFields() {
        typeBox.getItems().addAll(PERISHABLE, NON_PERISHABLE);
        typeBox.setValue(PERISHABLE);
        categoryBox.setEditable(true);
        categoryBox.getItems().addAll(manager.getCategories());
        nameField.setPromptText("e.g. Sardines 155g");
        priceField.setPromptText("e.g. 24.50");
        quantityField.setPromptText("e.g. 60");
        thresholdField.setText(String.valueOf(Product.DEFAULT_LOW_STOCK));
        errorLabel.setStyle("-fx-text-fill: #c0392b; -fx-font-weight: bold;");
        errorLabel.setWrapText(true);

        typeBox.valueProperty().addListener((obs, old, now) ->
                expiryPicker.setDisable(NON_PERISHABLE.equals(now)));

        if (existing != null) {
            typeBox.setValue(existing.getType());
            nameField.setText(existing.getName());
            categoryBox.setValue(existing.getCategory());
            priceField.setText(String.format("%.2f", existing.getPrice()));
            quantityField.setText(String.valueOf(existing.getQuantity()));
            thresholdField.setText(String.valueOf(existing.getLowStockThreshold()));
            expiryPicker.setValue(existing.getExpiryDate());
        }
    }

    private GridPane buildForm() {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(15));
        String[] labels = {"Type", "Name", "Category", "Price (₱)", "Quantity",
                "Low-stock level", "Expiry date"};
        javafx.scene.Node[] inputs = {typeBox, nameField, categoryBox, priceField,
                quantityField, thresholdField, expiryPicker};
        for (int i = 0; i < labels.length; i++) {
            grid.add(new Label(labels[i]), 0, i);
            grid.add(inputs[i], 1, i);
        }
        typeBox.setPrefWidth(220);
        categoryBox.setPrefWidth(220);
        expiryPicker.setPrefWidth(220);
        grid.add(errorLabel, 0, labels.length, 2, 1);
        return grid;
    }

    /** Reads the form and creates the right subclass, or throws if anything is invalid. */
    private Product buildProduct() {
        String name = nameField.getText();
        String category = categoryBox.getEditor().getText();
        double price = parseDecimal(priceField.getText(), "Price");
        int quantity = parseWholeNumber(quantityField.getText(), "Quantity");
        int threshold = parseWholeNumber(thresholdField.getText(), "Low-stock level");
        int id = existing == null ? manager.nextId() : existing.getId();

        Product product;
        if (PERISHABLE.equals(typeBox.getValue())) {
            LocalDate expiry = expiryPicker.getValue();
            product = new PerishableProduct(id, name, category, price, quantity, threshold, expiry);
        } else {
            product = new NonPerishableProduct(id, name, category, price, quantity, threshold);
        }
        if (manager.isDuplicate(product.getName(), product.getCategory(),
                existing == null ? -1 : existing.getId())) {
            throw new InvalidProductException(
                    "\"" + product.getName() + "\" already exists in " + product.getCategory() + ".");
        }
        return product;
    }

    private static double parseDecimal(String text, String label) {
        String cleaned = text == null ? "" : text.trim().replace(",", "").replace("₱", "");
        if (cleaned.isEmpty()) {
            throw new InvalidProductException(label + " is required.");
        }
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            throw new InvalidProductException(label + " must be a number (example: 24.50).");
        }
    }

    private static int parseWholeNumber(String text, String label) {
        String cleaned = text == null ? "" : text.trim().replace(",", "");
        if (cleaned.isEmpty()) {
            throw new InvalidProductException(label + " is required.");
        }
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException e) {
            throw new InvalidProductException(label + " must be a whole number (example: 25).");
        }
    }

    private static String friendlyMessage(RuntimeException e) {
        return e.getMessage() == null ? "Please check the values you entered." : e.getMessage();
    }
}
