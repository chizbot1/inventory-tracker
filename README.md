# Small Retail Shop Inventory Tracker

A JavaFX desktop application for managing a small shop's inventory. It provides a searchable and sortable product table, stock adjustments, inventory summaries, alerts, and CSV persistence.

## Project structure

```text
.
├── .gitignore
├── README.md
└── src/
    └── inventory/
        ├── CsvStorage.java
        ├── InvalidProductException.java
        ├── InventoryApp.java
        ├── InventoryManager.java
        ├── Main.java
        ├── NonPerishableProduct.java
        ├── PerishableProduct.java
        ├── Product.java
        ├── ProductDialog.java
        └── SampleData.java
```

All Java files use the `inventory` package.

## Architecture and OOP

- **`Product`** is an abstract base class. It encapsulates product data and validates values in its setters. Its abstract expiry methods are implemented by the product subclasses.
- **`PerishableProduct`** and **`NonPerishableProduct`** inherit from `Product`. They provide different expiry behavior, demonstrating **inheritance** and **polymorphism**. The shared `Product.getStatus()` logic calls these methods without needing to know which concrete subtype it is working with.
- **`InventoryManager`** owns the observable product list and the business rules for adding, editing, removing, adjusting stock, searching, and calculating inventory summaries.
- **`CsvStorage`** loads and saves products in CSV format. It reports malformed rows while retaining valid products and writes through a temporary file before replacing the destination.
- **`InventoryApp`** and **`ProductDialog`** provide the JavaFX user interface. `Main` launches the application; `SampleData` provides a starter inventory.

## Features

- Add, edit, and delete products; adjust stock with quick `+` and `−` controls.
- Search by product name or category, filter by category, and show alerts only.
- View product count, total units, total inventory value, low-stock count, and expiry-alert count.
- Highlight out-of-stock, low-stock, expired, and soon-to-expire items.
- Import and export CSV files. Import replaces the current inventory after confirmation and reports invalid rows.
- Automatically save changes to `inventory.csv` in the application's working directory. When that file does not exist, the app starts with sample products and creates it.

## Requirements

- JDK 17 or newer.
- JavaFX SDK compatible with your JDK. The application uses the `javafx.controls` module.

Download and install the JavaFX SDK for your operating system from [openjfx.io](https://openjfx.io/), then note the path to its `lib` directory. These instructions use `FX_LIB` as a placeholder for that path.

## Compile and run

Run commands from the repository root. Replace `FX_LIB` with the JavaFX SDK's `lib` directory path.

### Linux / macOS

```sh
export FX_LIB=/path/to/javafx-sdk/lib
mkdir -p out
javac --module-path "$FX_LIB" --add-modules javafx.controls -d out src/inventory/*.java
java --module-path "$FX_LIB" --add-modules javafx.controls -cp out inventory.Main
```

### Windows PowerShell

```powershell
$env:FX_LIB = "C:\path\to\javafx-sdk\lib"
New-Item -ItemType Directory -Force out | Out-Null
javac --module-path "$env:FX_LIB" --add-modules javafx.controls -d out src\inventory\*.java
java --module-path "$env:FX_LIB" --add-modules javafx.controls -cp out inventory.Main
```

On systems where JavaFX requires a platform-specific native library path, use the JavaFX SDK distribution matching your operating system and architecture. The application data file is created in the current working directory, so run from the project root if you want it there.
