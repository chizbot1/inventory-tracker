package inventory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.time.LocalDate;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ButtonBar;
import javafx.animation.Timeline;
import javafx.animation.KeyFrame;
import javafx.util.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Comparator;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.ColumnConstraints;
import java.util.Optional;
import java.util.function.Function;
import javafx.application.Application;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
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
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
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


    private final InventoryManager manager = new InventoryManager();

    private Stage stage;
    private TableView<Product> table;
    private FilteredList<Product> filtered;
    private TextField searchField;
    private ComboBox<String> categoryBox;
    private CheckBox alertsOnlyBox;

    private Label valueLabel;
    private Label itemsLabel;
    private Label unitsLabel;
    private Label lowStockLabel;
    private Label expiryLabel;
    private Label statusLabel;
    private Label resultCount;
    private ComboBox<String> statusBox;
    private BorderPane root;
    private StackPane workspace;
    private StackPane activeStockOverlay;
    private VBox inventoryPage;
    private VBox menuPage;
    private VBox analyticsPage;
    private VBox historyPage;
    private final Map<String, Button> navigation = new LinkedHashMap<>();
    private TableView<StoreTransaction> historyTable;
    private ComboBox<String> historyType;
    private TextField historySearch;
    private Label historyCount;
    private Timeline expiryRefresh;
    private boolean dataReadOnly;
    private VBox categoryChart;
    private VBox statusChart;
    private VBox alertList;
    private Label alertHeading;
    private Label menuHistorySummary;
    private Label menuStockSummary;
    private Label menuUnitSummary;
    private static final String ALL_STATUS = "All statuses";
    private static final List<String> ALERT_STATUSES = List.of(ALL_STATUS, "LOW STOCK", "OUT OF STOCK", "EXPIRED", "EXPIRES SOON");
    private static final List<String> ALL_STATUSES = List.of(ALL_STATUS, "OK", "LOW STOCK", "OUT OF STOCK", "EXPIRED", "EXPIRES SOON");

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        loadInitialData();

        root = new BorderPane();
        root.getStyleClass().add("app-root");
        root.setLeft(buildSidebar());
        root.setTop(buildHeader());
        inventoryPage = buildInventoryPage();
        menuPage = buildMenuPage();
        analyticsPage = buildAnalyticsPage();
        historyPage = buildHistoryPage();
        root.setBottom(buildBottomBar());
        statusLabel.setText("Stockpile • " + DATA_FILE.toAbsolutePath().getFileName());
        manager.getProducts().addListener((ListChangeListener<Product>) change -> onDataChanged());
        refreshCategories();
        updateSummary();
        showPage("Home");
        workspace = new StackPane(root);
        workspace.getStyleClass().add("app-root");
        Scene scene = new Scene(workspace, 1440, 850);
        scene.getStylesheets().add(stylesheetUrl());
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(KeyCode.N,
                javafx.scene.input.KeyCombination.SHORTCUT_DOWN), () -> {
            if (activeStockOverlay == null) addProduct();
        });
        stage.setTitle("Stockpile");
        stage.setScene(scene);
        stage.setMinWidth(1200);
        stage.setMinHeight(660);
        stage.show();
        expiryRefresh = new Timeline(new KeyFrame(Duration.minutes(1), e -> { table.refresh(); applyFilter(); updateSummary(); }));
        expiryRefresh.setCycleCount(Timeline.INDEFINITE); expiryRefresh.play();
    }

    // ================================================================== start-up

    private void loadInitialData() {
        if (Files.exists(DATA_FILE)) {
            try {
                CsvStorage.LoadResult result = CsvStorage.load(DATA_FILE);
                manager.loadState(result.getProducts(), result.getTransactions());
                if (!result.getErrors().isEmpty()) {
                    dataReadOnly = true; showSkippedLines(result.getErrors());
                    showError("The source file has damaged rows. Autosave is disabled to protect it. Repair the local inventory.csv before continuing.");
                }
            } catch (IOException e) {
                dataReadOnly = true; showError("Could not read " + DATA_FILE + ":\n" + e.getMessage()
                        + "\n\nStarting with an empty inventory.");
            }
        } else {
            manager.loadSamples(SampleData.create());
            saveToFile(DATA_FILE, false);
        }
    }

    // ================================================================== layout

    private HBox buildHeader() {
        StackPane logo = new StackPane(icon(ICON_BOX, 23));
        logo.getStyleClass().add("logo");
        Label brand = label("Stockpile", "app-title");
        Button add = iconButton("Add product", ICON_ADD, "primary");
        add.setOnAction(e -> addProduct());
        HBox bar = new HBox(14, logo, brand, spacer(), add);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("app-header");
        return bar;
    }

    private VBox buildSidebar() {
        VBox side = new VBox(8);
        side.getStyleClass().add("sidebar");
        side.setPrefWidth(190);
        side.setMinWidth(190);
        side.getChildren().add(label("WORKSPACE", "eyebrow"));
        nav(side, "Home", ICON_HOME);
        nav(side, "Inventory", ICON_BOX);
        nav(side, "Analytics", ICON_CHART);
        nav(side, "History", ICON_HISTORY);
        Region space = new Region();
        VBox.setVgrow(space, Priority.ALWAYS);
        VBox info = new VBox(5, label("LOCAL WORKSPACE", "eyebrow"),
                label("Local data", "section-title"), label("Changes save automatically to this computer.", "muted"));
        ((Label) info.getChildren().get(2)).setWrapText(true);
        info.getStyleClass().add("sidebar-info");
        side.getChildren().addAll(space, info);
        return side;
    }

    private void nav(VBox parent, String name, String glyph) {
        Button button = iconButton(name, glyph, "nav-button");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setOnAction(e -> showPage(name));
        navigation.put(name, button);
        parent.getChildren().add(button);
    }

    private void showPage(String name) {
        navigation.forEach((key, button) -> {
            button.getStyleClass().remove("nav-active");
            if (key.equals(name)) button.getStyleClass().add("nav-active");
        });
        switch (name) {
            case "Inventory":
                root.setCenter(inventoryPage); break;
            case "Analytics":
                root.setCenter(scrollPage(analyticsPage)); break;
            case "History":
                root.setCenter(historyPage); break;
            default:
                root.setCenter(scrollPage(menuPage));
        }
    }

    private ScrollPane scrollPage(VBox page) {
        // Reuse the same scroll container so revisiting a page preserves its scroll position.
        return pageScrolls.computeIfAbsent(page, p -> {
            ScrollPane scroll = new ScrollPane(p);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scroll.getStyleClass().add("page-scroll");
            return scroll;
        });
    }
    private final Map<VBox, ScrollPane> pageScrolls = new LinkedHashMap<>();

    private static Label label(String text, String... styles) {
        Label l = new Label(text);
        l.getStyleClass().addAll(styles);
        return l;
    }
    private static Region spacer() {
        Region r = new Region(); HBox.setHgrow(r, Priority.ALWAYS); return r;
    }
    private static VBox page(String title) {
        VBox page = new VBox(18);
        page.getStyleClass().add("page");
        page.getChildren().add(label(title, "page-title"));
        return page;
    }
    private static HBox equalRow(Node... nodes) {
        HBox row = new HBox(14, nodes);
        for (Node n : nodes) {
            HBox.setHgrow(n, Priority.ALWAYS);
            if (n instanceof Region) ((Region)n).setMaxWidth(Double.MAX_VALUE);
        }
        return row;
    }
    private VBox panel(String title, String subtitle, Node... nodes) {
        VBox box = new VBox(12, label(title, "section-title"));
        if (subtitle != null && !subtitle.isBlank()) {
            Label desc = label(subtitle, "muted"); desc.setWrapText(true);
            box.getChildren().add(desc);
        }
        box.getStyleClass().add("panel");
        box.getChildren().addAll(nodes);
        return box;
    }
    private Button action(String text, String glyph, Runnable work, String... style) {
        Button button = iconButton(text, glyph, style);
        button.setOnAction(e -> work.run()); return button;
    }

    private VBox buildMenuPage() {
        VBox page = page("Welcome to Stockpile");
        itemsLabel = label("0", "kpi-value"); unitsLabel = label("0", "kpi-value");
        valueLabel = label("₱0.00", "hero-value"); lowStockLabel = label("0", "kpi-value"); expiryLabel = label("0", "kpi-value");
        VBox hero = new VBox(10, label("TOTAL RETAIL VALUE", "hero-caption"), valueLabel,
                label("Stock on hand × selling price", "hero-caption"), action("Manage inventory", ICON_BOX, () -> showInventory(false), "hero-button"));
        hero.getStyleClass().add("hero-card"); hero.setMaxWidth(Double.MAX_VALUE); hero.setMinWidth(0);
        page.getChildren().add(hero);
        GridPane metrics = uniformGrid(4, 108);
        metrics.add(kpiCard("Products", itemsLabel, ICON_BOX),0,0);
        metrics.add(kpiCard("Units in stock", unitsLabel, ICON_BOX),1,0);
        metrics.add(kpiCard("Low stock", lowStockLabel, ICON_ALERT),2,0);
        metrics.add(kpiCard("Expiry batches", expiryLabel, ICON_ALERT),3,0);
        page.getChildren().add(metrics);
        menuStockSummary = label("", "tile-detail"); menuUnitSummary = label("", "tile-detail"); menuHistorySummary = label("", "tile-detail");
        page.getChildren().add(label("Quick actions", "section-title"));
        GridPane grid = uniformGrid(2, 166);
        grid.add(menuTile("Inventory", "Browse products and manage batches", ICON_BOX, menuStockSummary, () -> showInventory(false)), 0, 0);
        grid.add(menuTile("Add product", "Register a new item in your shop", ICON_ADD, label("New item", "tile-detail"), this::addProduct), 1, 0);
        grid.add(menuTile("Analytics", "Stock health, expiry alerts and discounts", ICON_CHART, menuUnitSummary, () -> showPage("Analytics")), 0, 1);
        grid.add(menuTile("History", "Review stock movements and product changes", ICON_HISTORY, menuHistorySummary, () -> showPage("History")), 1, 1);
        page.getChildren().add(grid);
        return page;
    }
    private GridPane uniformGrid(int columns, double height) {
        GridPane grid = new GridPane(); grid.setHgap(12); grid.setVgap(12);
        for (int i=0;i<columns;i++) { ColumnConstraints c = new ColumnConstraints(); c.setPercentWidth(100.0/columns); c.setMinWidth(0); c.setHgrow(Priority.ALWAYS); c.setFillWidth(true); grid.getColumnConstraints().add(c); }
        // Each row uses identical height; both cards and tiles fill their cell.
        grid.getChildren().addListener((ListChangeListener<Node>) change -> {
            while (change.next()) for (Node n : change.getAddedSubList()) if (n instanceof Region r) {
                r.setMinWidth(0); r.setMaxWidth(Double.MAX_VALUE); r.setMinHeight(height); r.setPrefHeight(height); r.setMaxHeight(height);
                GridPane.setFillWidth(r,true); GridPane.setFillHeight(r,true);
            }
        });
        return grid;
    }

    private Button menuTile(String title, String detail, String glyph, Label metric, Runnable action) {
        StackPane badge = new StackPane(icon(glyph, 22)); badge.getStyleClass().add("tile-icon");
        VBox content = new VBox(7, badge, label(title, "tile-title"), label(detail, "muted"), metric);
        ((Label) content.getChildren().get(2)).setWrapText(true);
        content.setAlignment(Pos.CENTER_LEFT); content.setMouseTransparent(true); content.setMinWidth(0);
        ((Label) content.getChildren().get(2)).setMinWidth(0);
        Button button = new Button(); button.setGraphic(content); button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT); button.getStyleClass().add("menu-tile");
        content.prefWidthProperty().bind(javafx.beans.binding.Bindings.max(0, button.widthProperty().subtract(42)));
        button.setAccessibleText(title + ": " + detail); button.setOnAction(e -> action.run());
        return button;
    }

    private VBox kpiCard(String caption, Label value, String glyph) {
        HBox top = new HBox(7, icon(glyph, 16), label(caption, "kpi-caption")); top.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(6, top, value);
        card.getStyleClass().add("kpi-card"); card.setPrefWidth(170); card.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(card, Priority.ALWAYS); return card;
    }

    private VBox buildInventoryPage() {
        VBox page = page("Inventory");
        searchField = new TextField(); searchField.setPromptText("Search name or category");
        searchField.setAccessibleText("Search products"); searchField.setPrefWidth(220); HBox.setHgrow(searchField, Priority.ALWAYS);
        categoryBox = new ComboBox<>(); categoryBox.setPrefWidth(150); categoryBox.setAccessibleText("Category filter");
        statusBox = new ComboBox<>(); statusBox.getItems().setAll(ALL_STATUSES);
        statusBox.setValue(ALL_STATUS); statusBox.setPrefWidth(145); statusBox.setAccessibleText("Status filter");
        alertsOnlyBox = new CheckBox("Alerts only");
        Button reset = new Button("Reset"); reset.setOnAction(e -> resetFilters());
        HBox filters = new HBox(9, searchField, categoryBox, statusBox, alertsOnlyBox, reset);
        filters.setAlignment(Pos.CENTER_LEFT);
        resultCount = label("", "muted");
        Button edit = action("Edit", ICON_EDIT, this::editSelected);
        Button delete = action("Delete", ICON_DELETE, this::deleteSelected, "danger");
        Button add = action("Add product", ICON_ADD, this::addProduct, "primary");
        Button receive = action("+ Stock", null, () -> withSelected(this::receiveStock), "primary");
        Button minus = action("− Stock", null, () -> withSelected(this::removeStock), "danger");
        Button batches = action("Batches", null, () -> withSelected(this::manageBatches));
        HBox actions = new HBox(9, resultCount, spacer(), receive, minus, batches, edit, delete, add);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox toolbar = new VBox(10, filters, actions); toolbar.getStyleClass().add("toolbar");
        TableView<Product> view = buildTable(); VBox.setVgrow(view, Priority.ALWAYS);
        page.getChildren().addAll(toolbar, view);
        edit.disableProperty().bind(view.getSelectionModel().selectedItemProperty().isNull());
        delete.disableProperty().bind(view.getSelectionModel().selectedItemProperty().isNull());
        receive.disableProperty().bind(view.getSelectionModel().selectedItemProperty().isNull());
        minus.disableProperty().bind(view.getSelectionModel().selectedItemProperty().isNull());
        batches.disableProperty().bind(view.getSelectionModel().selectedItemProperty().isNull());
        return page;
    }
    private void resetFilters() {
        searchField.clear(); categoryBox.setValue(ALL_CATEGORIES); statusBox.setValue(ALL_STATUS); alertsOnlyBox.setSelected(false);
    }
    private void showInventory(boolean alerts) {
        resetFilters(); alertsOnlyBox.setSelected(alerts); showPage("Inventory");
    }
    private VBox buildAnalyticsPage() {
        VBox page = page("Analytics");
        categoryChart = new VBox(14); statusChart = new VBox(14);
        VBox categories = panel("Value by category", "Share of total retail inventory value", categoryChart);
        VBox statuses = panel("Stock health", "Product count by current status", statusChart);
        categories.setPrefWidth(420); statuses.setPrefWidth(420);
        alertHeading = label("", "section-title"); alertList = new VBox(10);
        VBox alerts = panel("Stock alerts", null, alertHeading, alertList,
                action("Open alerts in inventory", ICON_BOX, () -> showInventory(true), "primary"));
        page.getChildren().addAll(equalRow(categories, statuses), alerts);
        return page;
    }

    private HBox alertRow(Product product) {
        Label name = label(product.getName(), "tile-title");
        Label detail = label(product.getCategory() + "  •  " + product.getQuantity() + " units" + (product.getExpiryDate() == null ? "" : "  •  Earliest expiry " + ExpiryDates.format(product.getExpiryDate())), "muted");
        Label status = label(product.getStatus(), "badge", badgeClass(product.getStatus()));
        Button edit = action("Review batches", ICON_EDIT, () -> manageBatches(product));
        HBox row = new HBox(12, new VBox(3, name, detail), spacer(), status, edit);
        row.getStyleClass().add("alert-row"); row.setAlignment(Pos.CENTER_LEFT); return row;
    }
    private VBox chartRow(String name, String value, double fraction) {
        HBox line = new HBox(8, label(name, "chart-label"), spacer(), label(value, "chart-value"));
        ProgressBar bar = new ProgressBar(Math.max(0, Math.min(1, fraction))); bar.setMaxWidth(Double.MAX_VALUE);
        bar.setAccessibleText(name + ": " + value);
        return new VBox(6, line, bar);
    }
    private void updateViews() {
        List<Product> products = manager.getProducts();
        List<Product> alerts = products.stream().filter(Product::hasAlert)
                .sorted(Comparator.comparingInt(p -> switch(p.getStatus()) { case "EXPIRED" -> 0; case "OUT OF STOCK" -> 1; case "EXPIRES SOON" -> 2; default -> 3; })).toList();
        menuStockSummary.setText(products.size() + " products"); menuUnitSummary.setText(manager.getTotalUnits() + " units");
        menuHistorySummary.setText(manager.getTransactions().size() + " activity records"); alertHeading.setText(alerts.size() + " products need attention");
        alertList.getChildren().clear();
        if (alerts.isEmpty()) alertList.getChildren().add(label("All clear — no active stock alerts.", "muted"));
        else alerts.forEach(p -> alertList.getChildren().add(alertRow(p)));
        for (Product p : products) for (StockBatch b : p.getBatches()) if (b.expired() || b.nearExpiry()) alertList.getChildren().add(batchAlert(p,b));
        updateHistory();
        Map<String, Double> values = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("OK", "LOW STOCK", "OUT OF STOCK", "EXPIRES SOON", "EXPIRED")) counts.put(status, 0);
        for (Product p : products) { values.merge(p.getCategory(), p.getTotalValue(), Double::sum); counts.merge(p.getStatus(), 1, Integer::sum); }
        categoryChart.getChildren().clear(); statusChart.getChildren().clear();
        double total = manager.getTotalValue();
        values.entrySet().stream().sorted(Map.Entry.<String,Double>comparingByValue().reversed()).forEach(e -> categoryChart.getChildren().add(chartRow(e.getKey(), formatMoney(e.getValue()), total == 0 ? 0 : e.getValue()/total)));
        if (values.isEmpty()) categoryChart.getChildren().add(label("Add products to see category data.", "muted"));
        counts.forEach((name, count) -> statusChart.getChildren().add(chartRow(name, count + " products", products.isEmpty() ? 0 : (double)count/products.size())));
    }

    private TableView<Product> buildTable() {
        table = new TableView<>();
        table.getStyleClass().add("inventory-table");
        table.setPlaceholder(new Label("No products match. Click “Add product” to create one."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<Product, Integer> idColumn = column("ID", Product::getId, 55);
        idColumn.getStyleClass().add("id-column");
        idColumn.setStyle("-fx-alignment: CENTER;");
        table.getColumns().add(idColumn);
        table.getColumns().add(column("Name", Product::getName, 200));
        table.getColumns().add(column("Category", Product::getCategory, 120));
        table.getColumns().add(column("Type", Product::getType, 110));
        table.getColumns().add(moneyColumn("Price", Product::getPrice, 90));
        table.getColumns().add(rightAligned(column("Qty", Product::getQuantity, 65)));
        table.getColumns().add(moneyColumn("Total Value", Product::getTotalValue, 115));
        table.getColumns().add(rightAligned(column("Batches", Product::getBatchCount, 70)));
        TableColumn<Product, LocalDate> expiryColumn = column("Next expiry", p -> p.getQuantity() == 0 ? null : p.getExpiryDate(), 112);
        expiryColumn.setCellFactory(c -> new TableCell<Product, LocalDate>() {
            @Override protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty ? null : date == null ? "—" : ExpiryDates.format(date));
            }
        });
        table.getColumns().add(expiryColumn);
        table.getColumns().add(statusColumn());


        filtered = new FilteredList<>(manager.getProducts(), p -> true);
        SortedList<Product> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);

        table.setRowFactory(tv -> {
            TableRow<Product> row = new TableRow<Product>() {
                @Override
                protected void updateItem(Product p, boolean empty) {
                    super.updateItem(p, empty);
                    getStyleClass().removeAll("row-danger", "row-warn", "row-low");
                    String css = empty || p == null ? null : rowClass(p);
                    if (css != null) {
                        getStyleClass().add(css);
                    }
                }
            };
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    editProduct(row.getItem());
                }
            });
            return row;
        });
        table.setAccessibleText("Inventory products");
        table.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE) {
                deleteSelected();
                e.consume();
            }
        });

        searchField.textProperty().addListener((o, a, b) -> applyFilter());
        categoryBox.valueProperty().addListener((o, a, b) -> applyFilter());
        alertsOnlyBox.selectedProperty().addListener((o, a, b) -> {
            String previous = statusBox.getValue();
            List<String> choices = b ? ALERT_STATUSES : ALL_STATUSES;
            statusBox.getItems().setAll(choices);
            statusBox.setValue(previous != null && choices.contains(previous) ? previous : ALL_STATUS);
            applyFilter();
        });
        statusBox.valueProperty().addListener((o, a, b) -> applyFilter());
        filtered.addListener((ListChangeListener<Product>) change -> updateResultCount());
        return table;
    }

    private HBox buildBottomBar() {
        Label hint = new Label("Ctrl+N: Add product   •   Inventory: double-click to edit / Delete to remove");
        hint.getStyleClass().add("status-text");
        statusLabel = new Label();
        statusLabel.getStyleClass().add("status-text");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(hint, spacer, statusLabel);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    // ================================================================== icons

    // Simple filled 24x24 icon outlines (Material Design icon set, Apache 2.0).
    private static final String ICON_HOME = "M3 10L12 2l9 8v11h-6v-7H9v7H3z";
    private static final String ICON_ALERT = "M12 2L1 22h22L12 2zm-1 7h2v6h-2zm0 8h2v2h-2z";
    private static final String ICON_CHART = "M3 3h2v16h16v2H3zm4 8h3v6H7zm5-5h3v11h-3zm5 3h3v8h-3z";
    private static final String ICON_HISTORY = "M12 3a9 9 0 1 1-8.5 12H6a6.5 6.5 0 1 0 1-7L10 11H2V3l3 3a9 9 0 0 1 7-3zm-1 4h2v5l4 2-1 2-5-3z";
    private static final String ICON_MINUS = "M5 11h14v2H5z";
    private static final String ICON_ADD = "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z";
    private static final String ICON_EDIT = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04"
            + "c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z";
    private static final String ICON_DELETE = "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z";
    private static final String ICON_BOX = "M12 2.5l8 4-8 4-8-4 8-4zM4 8.3l7 3.5V21l-7-3.5V8.3zm16 0v9.2L13 21v-9.2l7-3.5z";

    /** A small flat vector icon; its colour comes from the CSS class "icon". */
    private static Region icon(String svgPath, double size) {
        SVGPath shape = new SVGPath();
        shape.setContent(svgPath);
        Region region = new Region();
        region.setShape(shape);
        region.getStyleClass().add("icon");
        region.setMinSize(size, size);
        region.setPrefSize(size, size);
        region.setMaxSize(size, size);
        return region;
    }

    private static Button iconButton(String text, String svgPath, String... styleClasses) {
        Button button = new Button(text);
        if (svgPath != null) {
            button.setGraphic(icon(svgPath, 15));
            button.setGraphicTextGap(8);
        }
        button.getStyleClass().addAll(styleClasses);
        return button;
    }

    // ================================================================== table helpers

    private <T> TableColumn<Product, T> column(String title, Function<Product, T> getter, double width) {
        TableColumn<Product, T> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(getter.apply(c.getValue())));
        col.setPrefWidth(width);
        col.setMinWidth(Math.min(width, Math.max(46, width * 0.72)));
        return col;
    }

    private <T> TableColumn<Product, T> rightAligned(TableColumn<Product, T> col) {
        col.setStyle("-fx-alignment: CENTER-RIGHT;");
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

    /** The Status column shows a coloured pill instead of plain text. */
    private TableColumn<Product, String> statusColumn() {
        TableColumn<Product, String> col = column("Status", Product::getStatus, 130);
        col.setMinWidth(116);
        col.setCellFactory(c -> new TableCell<Product, String>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                setText(null);
                if (empty || status == null) {
                    setGraphic(null);
                    return;
                }
                badge.setText(status);
                badge.getStyleClass().setAll("badge", badgeClass(status));
                setGraphic(badge);
            }
        });
        return col;
    }

    /** CSS class that tints a whole row, or null for a healthy product. */
    private static String rowClass(Product p) {
        switch (p.getStatus()) {
            case "OUT OF STOCK":
            case "EXPIRED":
                return "row-danger";
            case "EXPIRES SOON":
                return "row-warn";
            case "LOW STOCK":
                return "row-low";
            default:
                return null;
        }
    }

    /** CSS class for the status pill. */
    private static String badgeClass(String status) {
        switch (status) {
            case "OUT OF STOCK":
            case "EXPIRED":
                return "badge-danger";
            case "EXPIRES SOON":
                return "badge-warn";
            case "LOW STOCK":
                return "badge-low";
            default:
                return "badge-ok";
        }
    }

    // ================================================================== styling helpers

    /** Location of the stylesheet (src/main/resources/inventory.css). */
    static String stylesheetUrl() {
        return InventoryApp.class.getResource("/inventory.css").toExternalForm();
    }

    /** Gives a dialog or alert the same look as the main window. */
    static void styleDialog(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().add(stylesheetUrl());

    }

    // ================================================================== actions

    private void addProduct() {
        if (!canChange()) return;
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
        if (!canChange()) return;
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
        if (!canChange()) return;
        Product selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showInfo("Select a product in the table first.");
            return;
        }
        Alert confirm = new Alert(AlertType.CONFIRMATION,
                "Delete \"" + selected.getName() + "\" from the inventory?",
                ButtonType.YES, ButtonType.NO);
        confirm.initOwner(stage);
        styleDialog(confirm);
        confirm.setHeaderText("Confirm delete");
        if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            try { manager.remove(selected); } catch (InvalidProductException e) { showError(e.getMessage()); }
        }
    }

    private void withSelected(java.util.function.Consumer<Product> work) {
        Product p = table.getSelectionModel().getSelectedItem();
        if (p != null) work.accept(p); else showInfo("Select a product first.");
    }
    private boolean canChange() {
        if (!dataReadOnly) return true;
        showError("The current inventory.csv could not be loaded safely. Repair the file before making changes."); return false;
    }
    private void form(String title, String description, GridPane fields, Runnable commit) {
        form(title, description, fields, "Confirm", commit);
    }
    private void form(String title, String description, GridPane fields, String confirmText, Runnable commit) {
        // Keep the stock form in the existing, already-rendering main scene.
        // No secondary Stage, DialogPane or nested showAndWait event loop.
        if (activeStockOverlay != null) return;
        Node previousFocus = workspace.getScene().getFocusOwner();
        StackPane overlay = new StackPane();
        overlay.getStyleClass().add("stock-overlay");
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        overlay.setPickOnBounds(true);
        Runnable close = () -> {
            workspace.getChildren().remove(overlay);
            activeStockOverlay = null;
            root.setDisable(false);
            if (previousFocus != null && previousFocus.getScene() == workspace.getScene()) {
                previousFocus.requestFocus();
            }
        };
        overlay.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                close.run();
                event.consume();
            }
        });

        Label titleLabel = label(title, "stock-window-title");
        Label heading = label(description, "stock-window-heading");
        heading.setWrapText(true);
        heading.setMaxWidth(Double.MAX_VALUE);
        Label error = label("", "form-error");
        error.setWrapText(true);
        error.setMaxWidth(Double.MAX_VALUE);
        error.visibleProperty().bind(error.textProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());
        fields.setHgap(14);
        fields.setVgap(14);
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(132);
        ColumnConstraints inputs = new ColumnConstraints();
        inputs.setHgrow(Priority.ALWAYS);
        inputs.setFillWidth(true);
        fields.getColumnConstraints().setAll(labels, inputs);

        Button cancel = new Button("Cancel");
        cancel.setCancelButton(true);
        cancel.setOnAction(e -> close.run());
        Button confirm = new Button(confirmText);
        confirm.getStyleClass().add(title.equals("− Stock") ? "danger" : "primary");
        confirm.setDefaultButton(true);
        HBox buttons = new HBox(10, cancel, confirm);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        buttons.getStyleClass().add("stock-window-actions");
        VBox body = new VBox(16, titleLabel, heading, fields, error, buttons);
        body.getStyleClass().add("stock-window");
        body.setPrefWidth(580);
        body.setMaxWidth(580);
        body.setMaxHeight(Region.USE_PREF_SIZE);
        overlay.getChildren().add(body);
        confirm.setOnAction(e -> {
            error.setText("");
            try {
                commit.run();
                close.run();
            } catch (InvalidProductException ex) {
                error.setText(ex.getMessage() == null ? "Invalid input." : ex.getMessage());
            }
        });
        activeStockOverlay = overlay;
        root.setDisable(true);
        workspace.getChildren().add(overlay);
        javafx.application.Platform.runLater(() -> {
            if (activeStockOverlay == overlay) {
                fields.getChildren().stream()
                    .filter(node -> node instanceof TextField)
                    .findFirst().ifPresent(Node::requestFocus);
            }
        });
    }

    private void field(GridPane grid, int row, String title, Node node) {
        Label l = label(title, "form-label"); l.setLabelFor(node); grid.add(l,0,row); grid.add(node,1,row);
        if (node instanceof Region r) { r.setPrefWidth(300); r.setMaxWidth(Double.MAX_VALUE); }
    }
    private int quantity(TextField field) {
        try { int q = Integer.parseInt(field.getText().trim()); if(q<=0) throw new NumberFormatException(); return q; }
        catch(NumberFormatException e) { throw new InvalidProductException("Quantity must be a positive whole number."); }
    }
    private double amount(TextField field) {
        try { double d = Double.parseDouble(field.getText().trim()); if (!Double.isFinite(d) || d<0 || d>Product.MAX_PRICE) throw new NumberFormatException(); return d; }
        catch(NumberFormatException e) { throw new InvalidProductException("Enter an amount between 0 and 1,000,000."); }
    }
    private void receiveStock(Product p) {
        if (!canChange()) return;
        GridPane grid = new GridPane(); TextField qty = new TextField(); TextField cost = new TextField();
        DatePicker expiry = new DatePicker();
        ExpiryDatePicker.configure(expiry, true);
        qty.setPromptText("e.g. 10"); cost.setPromptText("e.g. 25.00");
        field(grid,0,"Quantity",qty); field(grid,1,"Unit cost (₱)",cost);
        boolean perishable = p instanceof PerishableProduct;
        if (perishable) field(grid,2,"Batch expiry date",expiry);
        form("Receive Stock", p.getName()+" — Batch "+(p.getLastBatchNumber()+1),grid,"Receive Stock", () -> {
            int units = quantity(qty);
            double unitCost = amount(cost);
            LocalDate date = perishable ? ExpiryDatePicker.read(expiry) : null;
            manager.receive(p, units, unitCost, date);
            if (table.getItems().contains(p)) table.getSelectionModel().select(p);
        });
    }
    private List<StockBatch> sortedBatches(Product p) {
        return p.getBatches().stream().sorted(Comparator.comparing(StockBatch::expiry, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(StockBatch::received)).toList();
    }
    private void manageBatches(Product p) {
        if (!canChange()) return;
        Dialog<ButtonType> dialog = new Dialog<>(); dialog.initOwner(stage); dialog.setTitle("Manage batches"); dialog.setHeaderText(p.getName()+" • "+p.getQuantity()+" total / "+p.getSellableQuantity()+" sellable"); styleDialog(dialog);
        VBox rows = new VBox(8); rows.setPrefWidth(710);
        List<StockBatch> batches = sortedBatches(p);
        if (batches.isEmpty()) rows.getChildren().add(label("No stock. Receive a new batch to get started.","muted"));
        for (StockBatch b : batches) {
            String state = b.expired()?"EXPIRED":b.nearExpiry()?"EXPIRES SOON":"AVAILABLE";
            Label desc = label(b.quantity()+" units • "+(b.expiry()==null?"No expiry":"Expiry: "+ExpiryDates.format(b.expiry()))+" • Cost: "+(b.cost()<0?"Not set":formatMoney(b.cost())),"muted"); desc.setWrapText(true);
            VBox info = new VBox(4,label(b.label()+"  /  "+state,"tile-title"),desc,label(discountText(p,b),"muted"));
            HBox row = new HBox(8,info,spacer()); row.setAlignment(Pos.CENTER_LEFT); row.getStyleClass().add("alert-row");
            if (b.cost()<0) row.getChildren().add(action("Set cost",ICON_EDIT,()->{dialog.close(); setLegacyCost(p,b); }));
            row.getChildren().add(action("− Stock",null,()->{dialog.close(); removeStockForm(p,b);},"danger"));
            rows.getChildren().add(row);
        }
        ScrollPane scroll = new ScrollPane(rows); scroll.setFitToWidth(true); scroll.setPrefViewportHeight(Math.min(440,Math.max(100,batches.size()*105)));
        Button receive = action("Receive new batch",null,()->{dialog.close(); receiveStock(p);},"primary");
        dialog.getDialogPane().setContent(new VBox(12,label("Earliest expiry first. Batch numbers remain fixed as stock is removed.","muted"),scroll,receive));
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); dialog.showAndWait();
    }
    private void setLegacyCost(Product p, StockBatch b) {
        GridPane grid = new GridPane(); TextField cost = new TextField(); field(grid,0,"Actual unit cost (₱)",cost);
        form("Set opening stock cost","Enter the original acquisition cost. This does not create a new purchase.",grid,()->manager.setBatchCost(p,b,amount(cost)));
    }
    private String discountText(Product p, StockBatch b) {
        if (b.expired()) return "Do not sell — remove expired units.";
        if (!b.nearExpiry()) return "Regular price: "+formatMoney(p.getPrice());
        if (b.cost()<0) return "Suggested target: "+b.discountPercent()+"% off — set cost to check margin.";
        if (p.getPrice()<b.cost()) return "Already priced below cost; no further discount suggested.";
        double suggested = b.suggestedPrice(p.getPrice());
        double actual = p.getPrice()==0?0:100*(1-suggested/p.getPrice());
        return String.format(java.util.Locale.ROOT,"Suggested: %.1f%% off → %s (cost floor %s)",actual,formatMoney(suggested),formatMoney(b.cost()));
    }
    private HBox batchAlert(Product p, StockBatch b) {
        String detail = b.expired()?"Expired / do not sell":b.daysLeft()+" day(s) until expiry";
        Label suggestion = label(discountText(p,b),"muted"); suggestion.setWrapText(true);
        VBox info = new VBox(4,label(p.getName()+" • "+b.label(),"tile-title"),label(b.quantity()+" units • "+ExpiryDates.format(b.expiry())+" • "+detail,"muted"),suggestion);
        HBox row = new HBox(12,info,spacer(),action(b.expired()?"Remove expired":"Review batch",ICON_EDIT,()->{if(!canChange())return; if(b.expired()) removeStockForm(p,b); else manageBatches(p);}));
        row.setAlignment(Pos.CENTER_LEFT); row.getStyleClass().add("alert-row"); return row;
    }
    private void removeStock(Product p) {
        if (!canChange()) return;
        List<StockBatch> batches = sortedBatches(p);
        if (batches.isEmpty()) { showInfo("This product has no stock to remove."); return; }
        if (batches.size()==1) { removeStockForm(p,batches.get(0)); return; }
        GridPane grid = new GridPane(); ComboBox<StockBatch> choice = new ComboBox<>();
        choice.setConverter(new javafx.util.StringConverter<StockBatch>() {
            public String toString(StockBatch b) { return b==null?"":b.label()+" • "+b.quantity()+" units"+(b.expiry()==null?"":" • "+ExpiryDates.format(b.expiry())); }
            public StockBatch fromString(String text) { return null; }
        });
        choice.getItems().setAll(batches);
        choice.getSelectionModel().selectFirst();
        TextField qty = new TextField("1"); ComboBox<String> reason = removalReasons();
        Runnable sync = () -> {
            StockBatch selected = choice.getValue();
            reason.setValue(selected != null && selected.expired() ? "Expired" : "Other");
        };
        choice.valueProperty().addListener((o,a,b)->sync.run()); sync.run();
        field(grid,0,"Batch",choice); field(grid,1,"Quantity",qty); field(grid,2,"Reason",reason);
        form("− Stock", p.getName(), grid, "Remove Stock", () -> {
            StockBatch selected = choice.getValue();
            if (selected == null) throw new InvalidProductException("Choose a batch.");
            manager.removeStock(p, selected, quantity(qty), reason.getValue());
        });
    }
    private ComboBox<String> removalReasons() {
        ComboBox<String> reasons = new ComboBox<>(); reasons.getItems().addAll("Sold","Expired","Damaged","Missing","Other"); return reasons;
    }
    private void removeStockForm(Product p, StockBatch b) {
        if (!canChange()) return;
        GridPane grid = new GridPane(); TextField qty = new TextField("1"); ComboBox<String> reason = removalReasons();
        reason.setValue(b.expired()?"Expired":"Other");
        field(grid,0,"Quantity (max "+b.quantity()+")",qty); field(grid,1,"Reason",reason);
        form("− Stock",p.getName()+" / "+b.label()+(b.expiry()==null?"":" / Expiry "+ExpiryDates.format(b.expiry())),grid,"Remove Stock",()->manager.removeStock(p,b,quantity(qty),reason.getValue()));
    }
    private String activityName(StoreTransaction t) {
        return switch(t.kind()) { case "RECEIPT" -> "Stock received"; case "REMOVAL" -> "Stock removed"; case "OPENING_STOCK" -> "Opening stock"; case "PRODUCT_ADDED" -> "Product added"; case "PRODUCT_EDITED" -> "Product edited"; case "PRODUCT_DELETED" -> "Product deleted"; case "COST_UPDATED" -> "Cost updated"; case "SALE" -> "Stock sold (legacy)"; case "WRITE_OFF" -> "Stock written off (legacy)"; default -> t.kind(); };
    }
    private <T> TableColumn<StoreTransaction,T> historyColumn(String name, Function<StoreTransaction,T> getter, double width) {
        TableColumn<StoreTransaction,T> c = new TableColumn<>(name); c.setCellValueFactory(row->new ReadOnlyObjectWrapper<>(getter.apply(row.getValue()))); c.setPrefWidth(width); return c;
    }
    private VBox buildHistoryPage() {
        VBox page = page("History");
        historySearch = new TextField(); historySearch.setPromptText("Search product, batch or reason"); HBox.setHgrow(historySearch,Priority.ALWAYS);
        historyType = new ComboBox<>(); historyType.getItems().addAll("All activity","Stock received","Stock removed","Product changes","Opening stock","Cost updated"); historyType.setValue("All activity");
        historyCount = label("", "muted"); HBox filters = new HBox(12,historySearch,historyType,historyCount); filters.setAlignment(Pos.CENTER_LEFT); filters.getStyleClass().add("toolbar");
        historyTable = new TableView<>(); historyTable.setPlaceholder(label("No matching activity.","muted")); historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        historyTable.getColumns().addAll(historyColumn("Date & time",t->t.time().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),170), historyColumn("Activity",this::activityName,175), historyColumn("Product",StoreTransaction::product,210), historyColumn("Batch",StoreTransaction::batchLabel,95), historyColumn("Units",t->t.quantity()==0?"—":(t.kind().equals("REMOVAL")||t.kind().equals("SALE")||t.kind().equals("WRITE_OFF")?"−":"+")+t.quantity(),70), historyColumn("Details / reason",StoreTransaction::note,225));
        VBox.setVgrow(historyTable,Priority.ALWAYS); page.getChildren().addAll(filters,historyTable);
        historySearch.textProperty().addListener((o,a,b)->updateHistory()); historyType.valueProperty().addListener((o,a,b)->updateHistory()); return page;
    }
    private void updateHistory() {
        if (historyTable==null) return;
        String query = historySearch.getText().trim().toLowerCase(java.util.Locale.ROOT); String type = historyType.getValue();
        List<StoreTransaction> records = manager.getTransactions().stream().filter(t->switch(type) {
            case "Stock received" -> t.kind().equals("RECEIPT"); case "Stock removed" -> List.of("REMOVAL","SALE","WRITE_OFF").contains(t.kind()); case "Product changes" -> t.kind().startsWith("PRODUCT_"); case "Opening stock" -> t.kind().equals("OPENING_STOCK"); case "Cost updated" -> t.kind().equals("COST_UPDATED"); default -> true;
        }).filter(t->(t.product()+" "+t.batchLabel()+" "+activityName(t)+" "+t.note()).toLowerCase(java.util.Locale.ROOT).contains(query)).sorted(Comparator.comparing(StoreTransaction::time).reversed()).toList();
        historyTable.getItems().setAll(records); historyCount.setText(records.size()+" records");
    }

    // ================================================================== refresh logic

    private void onDataChanged() {
        updateSummary();
        refreshCategories();
        table.refresh();
        applyFilter();
        saveToFile(DATA_FILE, false);
    }

    @Override public void stop() { if (expiryRefresh != null) expiryRefresh.stop(); }

    private void applyFilter() {
        String category = categoryBox.getValue();
        String chosen = ALL_CATEGORIES.equals(category) ? null : category;
        String selectedStatus = statusBox.getValue();
        String status = alertsOnlyBox.isSelected() && "OK".equals(selectedStatus) ? ALL_STATUS : selectedStatus;
        filtered.setPredicate(p -> InventoryManager.matches(p, searchField.getText(), chosen, alertsOnlyBox.isSelected())
                && (status == null || ALL_STATUS.equals(status) || status.equals(p.getStatus())));
        updateResultCount();
    }

    private void updateResultCount() {
        if (resultCount != null && filtered != null) resultCount.setText(filtered.size() + " of " + manager.getProducts().size() + " products");
    }

    private void refreshCategories() {
        String previous = categoryBox.getValue();
        categoryBox.getItems().setAll(ALL_CATEGORIES);
        categoryBox.getItems().addAll(manager.getCategories());
        categoryBox.setValue(categoryBox.getItems().contains(previous) ? previous : ALL_CATEGORIES);
    }

    private void updateSummary() {
        int low = manager.countLowStock();
        int expiring = manager.countExpiryAlerts();
        itemsLabel.setText(String.valueOf(manager.getProducts().size()));
        unitsLabel.setText(String.format("%,d", manager.getTotalUnits()));
        valueLabel.setText(formatMoney(manager.getTotalValue()));
        lowStockLabel.setText(String.valueOf(low));
        expiryLabel.setText(String.valueOf(expiring));
        setAlertState(lowStockLabel, low);
        setAlertState(expiryLabel, expiring);
        updateViews();
        updateResultCount();
    }

    /** Red number when there is something to act on, green when all is well. */
    private void setAlertState(Label label, int count) {
        label.getStyleClass().removeAll("kpi-alert", "kpi-ok");
        label.getStyleClass().add(count > 0 ? "kpi-alert" : "kpi-ok");
    }

    private void saveToFile(Path file, boolean announce) {
        try {
            if (dataReadOnly && file.toAbsolutePath().normalize().equals(DATA_FILE.toAbsolutePath().normalize())) { if (statusLabel != null) statusLabel.setText("Autosave disabled — damaged source file"); return; }
            CsvStorage.save(file, manager.getProducts(), manager.getTransactions());
            if (statusLabel != null) {
                statusLabel.setText("Saved to " + file.getFileName());
            }
            if (announce) {
                showInfo("Inventory saved to:\n" + file.toAbsolutePath());
            }
        } catch (IOException e) {
            if (statusLabel != null) statusLabel.setText("Save failed — check file permissions");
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
        styleDialog(alert);
        alert.setHeaderText("Something needs fixing");
        alert.showAndWait();
    }

    private void showInfo(String message) {
        Alert alert = new Alert(AlertType.INFORMATION, message, ButtonType.OK);
        alert.initOwner(stage);
        styleDialog(alert);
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
        styleDialog(alert);
        alert.setHeaderText(errors.size() + " line(s) in the CSV were skipped");
        alert.showAndWait();
    }
}
