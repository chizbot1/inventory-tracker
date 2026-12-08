package inventory;

import javafx.application.Application;

/**
 * Program entry point. It only launches the JavaFX application; keeping it
 * separate from {@link InventoryApp} lets the program also run from a plain jar.
 */
public class Main {

    /**
     * Starts the Small Retail Shop Inventory Tracker.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {
        Application.launch(InventoryApp.class, args);
    }
}
