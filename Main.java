import java.util.NoSuchElementException;

public class Main {
    public static void main(String[] args) {
        try {
            // Setup terminal and seed data
            BusBookingSystem system = new BusBookingSystem();
            system.handleStartMenu();
        } catch (NoSuchElementException e) {
            // Stream EOF reached (e.g. non-interactive piping completed)
        }
    }
}
