package com.aeroline;

import com.aeroline.model.Booking;
import com.aeroline.model.CancellationRecord;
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
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class OperatorModulesIntegrationTest {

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
    void operatorModulesAndCrossDashboardSync() throws Exception {
        // Ensure TRBAC emergency override is ON during test so operator shift works at any hour
        mockMvc.perform(put("/api/admin/temporal")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "operatorStartHour": 6,
                                  "operatorStartMinute": 0,
                                  "operatorEndHour": 23,
                                  "operatorEndMinute": 0,
                                  "operatorAllowedDays": ["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY"],
                                  "maxAdvanceBookingDays": 60,
                                  "bookingCutoffMinutes": 30,
                                  "cancellationCutoffHours": 2,
                                  "rescheduleCutoffHours": 4,
                                  "emergencyOverride24x7": true
                                }
                                """))
                .andExpect(status().isOk());

        // Security: Operator cannot edit/delete fleet or access Admin endpoints
        mockMvc.perform(post("/api/buses")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"busName\":\"OpHack\",\"busType\":\"AC\",\"source\":\"A\",\"destination\":\"B\",\"depTime\":\"08:00 AM\",\"arrTime\":\"12:00 PM\",\"fare\":100,\"totalSeats\":30}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/dashboard").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/operator/passengers").with(user("soham").roles("CUSTOMER")))
                .andExpect(status().isForbidden());

        // 1. Operator registers a new Passenger -> visible in Operator & Admin panels
        mockMvc.perform(post("/api/operator/passengers")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "op_reg_pax",
                                  "password": "PaxUser@123",
                                  "fullName": "Counter Passenger",
                                  "phone": "+919111222333",
                                  "email": "pax@example.com"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        // Duplicate registration rejected (409)
        mockMvc.perform(post("/api/operator/passengers")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "op_reg_pax",
                                  "password": "PaxUser@123",
                                  "fullName": "Counter Passenger",
                                  "phone": "+919111222333"
                                }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/admin/users").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username=='op_reg_pax')]").exists())
                .andExpect(jsonPath("$[?(@.username=='op_reg_pax')].passwordHash").doesNotExist());

        // Admin creates bus -> Operator fleet schedule reflects it
        MvcResult busRes = mockMvc.perform(post("/api/buses")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "busName": "Operator Counter Express",
                                  "busType": "Volvo Multi-Axle",
                                  "source": "Mumbai",
                                  "destination": "Pune",
                                  "depTime": "09:00 AM",
                                  "arrTime": "12:30 PM",
                                  "fare": 550,
                                  "totalSeats": 40,
                                  "stops": "Lonavala",
                                  "operationalDays": "DAILY"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String busId = mapper.readTree(busRes.getResponse().getContentAsString()).get("busId").asText();

        mockMvc.perform(get("/api/buses").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.busId=='" + busId + "')]").exists());

        // 2. Operator books ticket for op_reg_pax -> Customer sees ticket, Admin reports update
        String date1 = LocalDate.now().plusDays(5).toString();
        String date2 = LocalDate.now().plusDays(7).toString();
        MvcResult bkRes = mockMvc.perform(post("/api/bookings")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "busId": "%s",
                                  "date": "%s",
                                  "seatNumbers": [3],
                                  "passengers": [{"name": "Counter Passenger", "age": 32, "gender": "M"}],
                                  "paymentMethod": "CASH",
                                  "customerUsername": "op_reg_pax"
                                }
                                """, busId, date1)))
                .andExpect(status().isCreated())
                .andReturn();
        Booking bk = mapper.readValue(bkRes.getResponse().getContentAsString(), Booking.class);

        mockMvc.perform(get("/api/bookings/my").with(user("op_reg_pax").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingId=='" + bk.bookingId + "')]").exists());

        // 3 & 4. Operator verifies ticket by PNR
        mockMvc.perform(get("/api/operator/tickets/verify/" + bk.pnr).with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketState").value("VALID"))
                .andExpect(jsonPath("$.validForTravel").value(true));

        // 6. Operator WhatsApp dispatch & duplicate-safe retry
        MvcResult wa1 = mockMvc.perform(post("/api/whatsapp/send")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bk.bookingId + "\",\"force\":false}"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult wa2 = mockMvc.perform(post("/api/whatsapp/send")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bk.bookingId + "\",\"force\":true}"))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(
                mapper.readTree(wa1.getResponse().getContentAsString()).get("deliveryId").asText(),
                mapper.readTree(wa2.getResponse().getContentAsString()).get("deliveryId").asText()
        );

        // 7. Operator reschedules booking -> Customer & Admin see updated date & seat
        mockMvc.perform(post("/api/bookings/" + bk.bookingId + "/reschedule")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"newDate\":\"%s\",\"seatNumbers\":[9]}", date2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(date2))
                .andExpect(jsonPath("$.seatNumbers[0]").value(9));

        // 5. Operator cancels ticket -> refund is PENDING (never paid before Admin processing)
        MvcResult cancelRes = mockMvc.perform(post("/api/bookings/" + bk.bookingId + "/cancel")
                        .with(user("operator").roles("OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Counter cancellation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundStatus").value("PENDING"))
                .andReturn();
        CancellationRecord cr = mapper.readValue(cancelRes.getResponse().getContentAsString(), CancellationRecord.class);

        // Seat 9 released
        mockMvc.perform(get("/api/buses/" + busId + "/seats").param("date", date2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupied", not(hasItem(9))));

        // Admin sees PENDING refund and processes it
        mockMvc.perform(get("/api/admin/cancellations").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.cancelRef=='" + cr.cancelRef + "')].refundStatus", hasItem("PENDING")));

        mockMvc.perform(put("/api/admin/cancellations/" + cr.cancelRef + "/process-refund")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refundAmount\":495,\"transactionRef\":\"RFD-OP-1\",\"status\":\"PROCESSED\",\"notes\":\"Settled\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundStatus").value("PROCESSED"));

        // Operator PNR verify now shows CANCELLED
        mockMvc.perform(get("/api/operator/tickets/verify/" + bk.pnr).with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketState").value("CANCELLED"))
                .andExpect(jsonPath("$.validForTravel").value(false));
    }
}
