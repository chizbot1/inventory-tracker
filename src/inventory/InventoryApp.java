package inventory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import javafx.application.Application;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

/**
 * The JavaFX window of the Small Retail Shop Inventory Tracker.
 *
 * <p>It only deals with what the user sees and clicks. All business rules live in
 * {@link InventoryManager} and the product classes, and file handling lives in
 * {@link CsvStorage}.</p>
 */
public class InventoryApp extends Application {

    private static final Path DATA_FILE = Paths.get("inventory.csv");
    private static final String ALL_CATEGORIES = "All Categories";
    private static final int MAX_STEP = 10_000;

    private final InventoryManager manager = new InventoryManager();

    private Stage stage;
    private TableView<Product> table;
    private FilteredList<Product> filtered;
    private TextField searchField;
    private ComboBox<String> categoryBox;
    private CheckBox alertsOnlyBox;
    private Spinner<Integer> stepSpinner;
    private Label valueLabel;
    private Label itemsLabel;
    private Label unitsLabel;
    private Label lowStockLabel;
    private Label expiryLabel;
    private Label statusLabel;

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        loadInitialData();

        BorderPane root = new BorderPane();
        root.setTop(buildTopBar());
        root.setCenter(buildTable());
        root.setBottom(buildBottomBar());

        // keep totals, categories and the CSV file up to date after every change
        manager.getProducts().addListener((ListChangeListener<Product>) change -> onDataChanged());
        refreshCategories();
        updateSummary();

        stage.setTitle("Small Retail Shop Inventory Tracker");
        stage.setScene(new Scene(root, 1180, 680));
        stage.setMinWidth(980);
        stage.setMinHeight(480);
        stage.show();
    }

    // ================================================================== start-up

    private void loadInitialData() {
        if (Files.exists(DATA_FILE)) {
            try {
                CsvStorage.LoadResult result = CsvStorage.load(DATA_FILE);
                manager.replaceAll(result.getProducts());
                if (!result.getErrors().isEmpty()) {
                    showSkippedLines(result.getErrors());
                }
            } catch (IOException e) {
                showError("Could not read " + DATA_FILE + ":\n" + e.getMessage()
                        + "\n\nStarting with an empty inventory.");
            }
        } else {
            manager.replaceAll(SampleData.create());
            saveToFile(DATA_FILE, false);
        }
    }

    // ================================================================== layout

    private VBox buildTopBar() {
        Label title = new Label("🛒  Small Retail Shop Inventory Tracker");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: white;");
        HBox titleBar = new HBox(title);
        titleBar.setPadding(new Insets(14, 16, 14, 16));
        titleBar.setStyle("-fx-background-color: #2c3e50;");

        searchField = new TextField();
        searchField.setPromptText("🔍 Search name or category…");
        searchField.setPrefWidth(260);

        categoryBox = new ComboBox<>();
        categoryBox.setPrefWidth(180);

        alertsOnlyBox = new CheckBox("Show alerts only");

        stepSpinner = new Spinner<>(1, MAX_STEP, 1);
        stepSpinner.setEditable(true);
        stepSpinner.setPrefWidth(95);

        Button addButton = new Button("➕ Add");
        Button editButton = new Button("✏ Edit");
        Button deleteButton = new Button("🗑 Delete");
        Button importButton = new Button("📂 Import CSV");
        Button exportButton = new Button("💾 Export CSV");
        addButton.setOnAction(e -> addProduct());
        editButton.setOnAction(e -> editSelected());
        deleteButton.setOnAction(e -> deleteSelected());
        importButton.setOnAction(e -> importCsv());
        exportButton.setOnAction(e -> exportCsv());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox tools = new HBox(10, searchField, categoryBox, alertsOnlyBox, spacer,
                new Label("+/- step:"), stepSpinner);
        tools.setAlignment(Pos.CENTER_LEFT);
        HBox buttons = new HBox(8, addButton, editButton, deleteButton,
                new Region(), importButton, exportButton);
        buttons.setAlignment(Pos.CENTER_LEFT);

        VBox controls = new VBox(10, tools, buttons);
        controls.setPadding(new Insets(12, 16, 10, 16));
        return new VBox(titleBar, controls);
    }

    private TableView<Product> buildTable() {
        table = new TableView<>();
        table.setPlaceholder(new Label("No products match. Click “Add” to create one."));

        table.getColumns().add(column("ID", Product::getId, 50));
        table.getColumns().add(column("Name", Product::getName, 190));
        table.getColumns().add(column("Category", Product::getCategory, 120));
        table.getColumns().add(column("Type", Product::getType, 105));
        table.getColumns().add(moneyColumn("Price", Product::getPrice, 85));
        table.getColumns().add(column("Qty", Product::getQuantity, 65));
        table.getColumns().add(moneyColumn("Total Value", Product::getTotalValue, 110));
        table.getColumns().add(column("Expiry", p -> p.getExpiryDate() == null
                ? "—" : p.getExpiryDate().toString(), 95));
        table.getColumns().add(column("Status", Product::getStatus, 115));
        table.getColumns().add(stockButtonsColumn());

        filtered = new FilteredList<>(manager.getProducts(), p -> true);
        SortedList<Product> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);

        table.setRowFactory(tv -> {
            TableRow<Product> row = new TableRow<Product>() {
                @Override
                protected void updateItem(Product p, boolean empty) {
                    super.updateItem(p, empty);
                    setStyle(empty || p == null ? "" : rowStyle(p));
                }
            };
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    editProduct(row.getItem());
                }
            });
            return row;
        });
        table.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE) {
                deleteSelected();
            }
        });

        searchField.textProperty().addListener((o, a, b) -> applyFilter());
        categoryBox.valueProperty().addListener((o, a, b) -> applyFilter());
        alertsOnlyBox.selectedProperty().addListener((o, a, b) -> applyFilter());
        return table;
    }

    private HBox buildBottomBar() {
        itemsLabel = summaryLabel();
        unitsLabel = summaryLabel();
        valueLabel = summaryLabel();
        lowStockLabel = summaryLabel();
        expiryLabel = summaryLabel();
        statusLabel = new Label();
        statusLabel.setStyle("-fx-text-fill: #7f8c8d;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(22, itemsLabel, unitsLabel, valueLabel, lowStockLabel,
                expiryLabel, spacer, statusLabel);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 16, 10, 16));
        bar.setStyle("-fx-background-color: #ecf0f1; -fx-border-color: #bdc3c7; "
                + "-fx-border-width: 1 0 0 0;");
        return bar;
    }

    private Label summaryLabel() {
        Label label = new Label();
        label.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");
        return label;
    }

    // ================================================================== table helpers

    private <T> TableColumn<Product, T> column(String title, Function<Product, T> getter, double width) {
        TableColumn<Product, T> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(getter.apply(c.getValue())));
        col.setPrefWidth(width);
        return col;
    }

    private TableColumn<Product, Double> moneyColumn(String title,
                                                     Function<Product, Double> getter, double width) {
        TableColumn<Product, Double> col = column(title, getter, width);
        col.setCellFactory(c -> new TableCell<Product, Double>() {
            @Override
            protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : formatMoney(value));
                setAlignment(Pos.CENTER_RIGHT);
            }
        });
        return col;
    }

    /** The column holding the quick "−" and "+" stock buttons. */
    private TableColumn<Product, Void> stockButtonsColumn() {
        TableColumn<Product, Void> col = new TableColumn<>("Stock +/−");
        col.setPrefWidth(110);
        col.setSortable(false);
        col.setCellFactory(c -> new TableCell<Product, Void>() {
            private final Button minus = new Button("−");
            private final Button plus = new Button("+");
            private final HBox box = new HBox(6, minus, plus);

            {
                box.setAlignment(Pos.CENTER);
                minus.setPrefWidth(36);
                plus.setPrefWidth(36);
                minus.setOnAction(e -> adjustStock(getTableRow().getItem(), -1));
                plus.setOnAction(e -> adjustStock(getTableRow().getItem(), +1));
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });
        return col;
    }

    private String rowStyle(Product p) {
        String color;
        switch (p.getStatus()) {
            case "OUT OF STOCK":
            case "EXPIRED":
                color = "#f8d7da";
                break;
            case "EXPIRES SOON":
                color = "#ffe5cc";
                break;
            case "LOW STOCK":
                color = "#fff3cd";
                break;
            default:
                return "";
        }
        return "-fx-control-inner-background: " + color + "; -fx-control-inner-background-alt: " + color + ";";
    }

    // ================================================================== actions

    private void addProduct() {
        Optional<Product> result = new ProductDialog(manager, null).showAndWait(stage);
        result.ifPresent(p -> {
            try {
                manager.add(p);
            } catch (InvalidProductException e) {
                showError(e.getMessage());
            }
        });
    }

    private void editSelected() {
        Product selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showInfo("Select a product in the table first.");
            return;
        }
        editProduct(selected);
    }

    private void editProduct(Product product) {
        Optional<Product> result = new ProductDialog(manager, product).showAndWait(stage);
        result.ifPresent(updated -> {
            try {
                manager.replace(product, updated);
            } catch (InvalidProductException e) {
                showError(e.getMessage());
            }
        });
    }

    private void deleteSelected() {
        Product selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showInfo("Select a product in the table first.");
            return;
        }
        Alert confirm = new Alert(AlertType.CONFIRMATION,
                "Delete \"" + selected.getName() + "\" from the inventory?",
                ButtonType.YES, ButtonType.NO);
        confirm.initOwner(stage);
        confirm.setHeaderText("Confirm delete");
        if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            manager.remove(selected);
        }
    }

    private void adjustStock(Product product, int direction) {
        if (product == null) {
            return;
        }
        int step = readStep();
        if (step < 0) {
            return;
        }
        try {
            manager.adjustStock(product, direction * step);
        } catch (InvalidProductException e) {
            showError(e.getMessage());
        }
    }

    /** Reads the "step" box safely; returns -1 (after showing a message) if it is invalid. */
    private int readStep() {
        String text = stepSpinner.getEditor().getText().trim();
        try {
            int step = Integer.parseInt(text);
            if (step < 1 || step > MAX_STEP) {
                throw new NumberFormatException();
            }
            stepSpinner.getValueFactory().setValue(step);
            return step;
        } catch (NumberFormatException e) {
            showError("The +/- step must be a whole number from 1 to " + MAX_STEP + ".");
            stepSpinner.getValueFactory().setValue(1);
            return -1;
        }
    }

    private void importCsv() {
        FileChooser chooser = csvChooser("Import inventory from CSV");
        File file = chooser.showOpenDialog(stage);
        if (file == null) {
            return;
        }
        try {
            CsvStorage.LoadResult result = CsvStorage.load(file.toPath());
            if (result.getProducts().isEmpty()) {
                showError("No valid products were found in that file.");
                if (!result.getErrors().isEmpty()) {
                    showSkippedLines(result.getErrors());
                }
                return;
            }
            Alert confirm = new Alert(AlertType.CONFIRMATION,
                    "This will replace the current inventory with "
                            + result.getProducts().size() + " product(s). Continue?",
                    ButtonType.YES, ButtonType.NO);
            confirm.initOwner(stage);
            if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
                manager.replaceAll(result.getProducts());
                if (!result.getErrors().isEmpty()) {
                    showSkippedLines(result.getErrors());
                }
            }
        } catch (IOException e) {
            showError("Could not read the file:\n" + e.getMessage());
        }
    }

    private void exportCsv() {
        FileChooser chooser = csvChooser("Export inventory to CSV");
        chooser.setInitialFileName("inventory_export.csv");
        File file = chooser.showSaveDialog(stage);
        if (file != null) {
            saveToFile(file.toPath(), true);
        }
    }

    private FileChooser csvChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        return chooser;
    }

    // ================================================================== refresh logic

    private void onDataChanged() {
        updateSummary();
        refreshCategories();
        saveToFile(DATA_FILE, false);
    }

    private void applyFilter() {
        String category = categoryBox.getValue();
        String chosen = ALL_CATEGORIES.equals(category) ? null : category;
        filtered.setPredicate(p -> InventoryManager.matches(
                p, searchField.getText(), chosen, alertsOnlyBox.isSelected()));
    }

    private void refreshCategories() {
        String previous = categoryBox.getValue();
        categoryBox.getItems().setAll(ALL_CATEGORIES);
        categoryBox.getItems().addAll(manager.getCategories());
        categoryBox.setValue(categoryBox.getItems().contains(previous) ? previous : ALL_CATEGORIES);
    }

    private void updateSummary() {
        itemsLabel.setText("Products: " + manager.getProducts().size());
        unitsLabel.setText(String.format("Units: %,d", manager.getTotalUnits()));
        valueLabel.setText("Total value: " + formatMoney(manager.getTotalValue()));
        lowStockLabel.setText("⚠ Low stock: " + manager.countLowStock());
        expiryLabel.setText("⏰ Expiry alerts: " + manager.countExpiryAlerts());
        lowStockLabel.setStyle(alertStyle(manager.countLowStock()));
        expiryLabel.setStyle(alertStyle(manager.countExpiryAlerts()));
    }

    private String alertStyle(int count) {
        return "-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: "
                + (count > 0 ? "#c0392b" : "#27ae60") + ";";
    }

    private void saveToFile(Path file, boolean announce) {
        try {
            CsvStorage.save(file, manager.getProducts());
            if (statusLabel != null) {
                statusLabel.setText("Saved to " + file.getFileName());
            }
            if (announce) {
                showInfo("Inventory saved to:\n" + file.toAbsolutePath());
            }
        } catch (IOException e) {
            showError("Could not save the inventory file:\n" + e.getMessage());
        }
    }

    // ================================================================== message boxes

    private static String formatMoney(double amount) {
        return String.format("₱%,.2f", amount);
    }

    private void showError(String message) {
        Alert alert = new Alert(AlertType.ERROR, message, ButtonType.OK);
        alert.initOwner(stage);
        alert.setHeaderText("Something needs fixing");
        alert.showAndWait();
    }

    private void showInfo(String message) {
        Alert alert = new Alert(AlertType.INFORMATION, message, ButtonType.OK);
        alert.initOwner(stage);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private void showSkippedLines(List<String> errors) {
        StringBuilder sb = new StringBuilder();
        int shown = Math.min(errors.size(), 8);
        for (int i = 0; i < shown; i++) {
            sb.append("• ").append(errors.get(i)).append('\n');
        }
        if (errors.size() > shown) {
            sb.append("…and ").append(errors.size() - shown).append(" more.");
        }
        Alert alert = new Alert(AlertType.WARNING, sb.toString(), ButtonType.OK);
        alert.initOwner(stage);
        alert.setHeaderText(errors.size() + " line(s) in the CSV were skipped");
        alert.showAndWait();
    }
}
