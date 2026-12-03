package com.aeroline.config;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import com.aeroline.security.AerolineSecurityManager;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Seeds default users and buses if data files are empty.
 * Preserves all existing records – only adds missing defaults.
 */
@Configuration
public class DataSeeder {

    @Bean
    public CommandLineRunner seedData(DataStore dataStore) {
        return args -> {
            // ── Users ──────────────────────────────────────────────
            List<User> users = dataStore.loadUsers();
            if (users.isEmpty()) {
                users.add(new User("admin",    AerolineSecurityManager.hashPassword("Admin@123"),
                        "System Admin",       "+919876543210", "admin@aeroline.com",    "ADMIN"));
                users.add(new User("operator", AerolineSecurityManager.hashPassword("Operator@123"),
                        "Booking Operator 1", "+919876543211", "ops@aeroline.com",      "OPERATOR"));
                users.add(new User("soham",    AerolineSecurityManager.hashPassword("Soham@123"),
                        "Soham Bahirat",      "+918055352323", "soham@example.com",     "CUSTOMER"));
                dataStore.saveUsers(users);
            } else {
                // Ensure at least one OPERATOR exists (backward compat)
                boolean hasOperator = users.stream().anyMatch(u -> "OPERATOR".equalsIgnoreCase(u.role));
                if (!hasOperator) {
                    users.add(new User("operator", AerolineSecurityManager.hashPassword("Operator@123"),
                            "Booking Operator 1", "+919876543211", "ops@aeroline.com", "OPERATOR"));
                    dataStore.saveUsers(users);
                }
            }

            // ── Buses ──────────────────────────────────────────────
            List<Bus> buses = dataStore.loadBuses();
            if (buses.isEmpty()) {
                buses.add(new Bus("BUS-101", "Fallback Express",   "AC Seater",     "Mumbai",    "Pune",      "10:00 AM", "02:00 PM", 500.0,  40));
                buses.add(new Bus("BUS-102", "Deccan Queen",       "AC Seater",     "Pune",      "Mumbai",    "07:30 AM", "11:30 AM", 380.0,  40));
                buses.add(new Bus("BUS-201", "Night Rider",        "AC Sleeper",    "Mumbai",    "Nashik",    "11:00 PM", "04:00 AM", 650.0,  36));
                buses.add(new Bus("BUS-301", "City Shuttle",       "Non-AC Seater", "Pune",      "Kolhapur",  "06:00 AM", "12:00 PM", 320.0,  54));
                buses.add(new Bus("BUS-401", "Sahyadri Express",   "Non-AC Sleeper","Mumbai",    "Goa",       "09:00 PM", "07:00 AM", 900.0,  36));
                dataStore.saveBuses(buses);
            }
        };
    }
}
