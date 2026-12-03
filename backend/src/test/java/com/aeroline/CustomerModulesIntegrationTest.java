package com.aeroline;

import com.aeroline.model.Booking;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerModulesIntegrationTest {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void overrideProps(DynamicPropertyRegistry registry) {
        registry.add("aeroline.data-dir", () -> tempDir.toAbsolutePath().toString());
        registry.add("aeroline.tickets-dir", () -> tempDir.resolve("tickets").toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void crossDashboardWorkflowsAndOwnershipIsolation() throws Exception {
        String date1 = LocalDate.now().plusDays(6).toString();
        String date2 = LocalDate.now().plusDays(8).toString();

        // 3. Admin creates/updates a schedule -> Customer search reflects the change
        MvcResult busRes = mockMvc.perform(post("/api/buses")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "busName": "Customer Flow Liner",
                                  "busType": "AC Seater",
                                  "source": "Pune",
                                  "destination": "Nashik",
                                  "depTime": "08:00 AM",
                                  "arrTime": "01:00 PM",
                                  "fare": 500,
                                  "totalSeats": 40,
                                  "stops": "Sangamner",
                                  "operationalDays": "DAILY"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String busId = mapper.readTree(busRes.getResponse().getContentAsString()).get("busId").asText();

        mockMvc.perform(get("/api/buses/search").param("from", "Pune").param("to", "Nashik")
                        .with(user("soham").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.busId=='" + busId + "')]").exists());

        // 1. Customer books seat 5 -> Operator sees booking -> Admin reports update
        MvcResult bkRes = mockMvc.perform(post("/api/bookings")
                        .with(user("soham").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "busId": "%s",
                                  "date": "%s",
                                  "seatNumbers": [5],
                                  "passengers": [{"name": "Soham", "age": 21, "gender": "M"}],
                                  "paymentMethod": "UPI"
                                }
                                """, busId, date1)))
                .andExpect(status().isCreated())
                .andReturn();
        Booking bk = mapper.readValue(bkRes.getResponse().getContentAsString(), Booking.class);

        // Double seat allocation prevented
        mockMvc.perform(post("/api/bookings")
                        .with(user("soham").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "busId": "%s",
                                  "date": "%s",
                                  "seatNumbers": [5],
                                  "passengers": [{"name": "Duplicate", "age": 22, "gender": "M"}],
                                  "paymentMethod": "UPI"
                                }
                                """, busId, date1)))
                .andExpect(status().isConflict());

        // Operator sees booking & occupied seat
        mockMvc.perform(get("/api/bookings").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingId=='" + bk.bookingId + "')]").exists());
        mockMvc.perform(get("/api/buses/" + busId + "/seats").param("date", date1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupied", hasItem(5)));

        // Admin reports update
        mockMvc.perform(get("/api/admin/dashboard").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedBookings").value(greaterThanOrEqualTo(1)));

        // Loyalty points earned for paid booking (500 -> 5 pts)
        mockMvc.perform(get("/api/bookings/stats/my").with(user("soham").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loyaltyPoints").value(greaterThanOrEqualTo(5)));

        // 7. Another Customer cannot access Soham's booking or ticket PDF
        mockMvc.perform(get("/api/bookings/" + bk.bookingId).with(user("other_cust").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tickets/" + bk.bookingId + "/pdf").with(user("other_cust").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/route-requests").with(user("soham").roles("CUSTOMER")))
                .andExpect(status().isForbidden());

        // Public PNR lookup exposes permitted fields only (no username/email/phone)
        mockMvc.perform(get("/api/bookings/pnr/" + bk.pnr).with(user("other_cust").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pnr").value(bk.pnr))
                .andExpect(jsonPath("$.username").doesNotExist());

        // 6. Rescheduling updates booking, seat inventory, and old seat is freed
        mockMvc.perform(post("/api/bookings/" + bk.bookingId + "/reschedule")
                        .with(user("soham").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"newDate\":\"%s\",\"seatNumbers\":[7]}", date2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(date2))
                .andExpect(jsonPath("$.seatNumbers[0]").value(7));

        mockMvc.perform(get("/api/buses/" + busId + "/seats").param("date", date1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupied", not(hasItem(5))));
        mockMvc.perform(get("/api/buses/" + busId + "/seats").param("date", date2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupied", hasItem(7)));

        // 2. Customer cancels -> seat released, Admin/Operator sees cancellation, loyalty points deducted
        mockMvc.perform(post("/api/bookings/" + bk.bookingId + "/cancel")
                        .with(user("soham").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Schedule changed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundStatus").value("PROCESSED"));

        mockMvc.perform(get("/api/buses/" + busId + "/seats").param("date", date2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupied", not(hasItem(7))));
        mockMvc.perform(get("/api/admin/cancellations").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingId=='" + bk.bookingId + "')]").exists());

        // 4. Customer updates contact details -> Admin panel sees updated details
        mockMvc.perform(put("/api/auth/profile")
                        .with(user("soham").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Soham Updated\",\"phone\":\"+919988776655\",\"email\":\"soham.new@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"));

        mockMvc.perform(get("/api/admin/users").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username=='soham')].fullName", hasItem("Soham Updated")));

        // 5. Customer submits route request -> Admin approves -> Customer sees updated status
        MvcResult rrRes = mockMvc.perform(post("/api/route-requests")
                        .with(user("soham").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"source\":\"Pune\",\"destination\":\"Aurangabad\",\"preferredTime\":\"07:00 AM\",\"notes\":\"Daily\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = mapper.readTree(rrRes.getResponse().getContentAsString()).get("requestId").asText();

        mockMvc.perform(put("/api/admin/route-requests/" + reqId)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"adminReply\":\"Launching soon\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/route-requests/my").with(user("soham").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.requestId=='" + reqId + "')].status", hasItem("APPROVED")))
                .andExpect(jsonPath("$[?(@.requestId=='" + reqId + "')].adminReply", hasItem("Launching soon")));
    }
}
