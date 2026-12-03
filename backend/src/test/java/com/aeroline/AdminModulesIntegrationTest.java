package com.aeroline;

import com.aeroline.model.Booking;
import com.aeroline.model.CancellationRecord;
import com.aeroline.model.RouteRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AdminModulesIntegrationTest {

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
    @WithMockUser(username = "soham", roles = {"CUSTOMER"})
    void customerIsBlockedFromAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/bookings/export")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/reports/bus-utility")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/reports/monthly")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/bookings/purge")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":\"CANCELLED_ONLY\",\"confirmPhrase\":\"PURGE BOOKING HISTORY\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/buses")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"busName\":\"Hack\",\"busType\":\"AC\",\"source\":\"A\",\"destination\":\"B\",\"depTime\":\"08:00 AM\",\"arrTime\":\"12:00 PM\",\"fare\":100,\"totalSeats\":30}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void operatorIsBlockedFromAdminOnlyEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/bookings/export")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/users/soham/role")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void allAdminModulesWorkAndReflectAcrossSystems() throws Exception {
        // 1. Add New Bus Schedule
        MvcResult createBusRes = mockMvc.perform(post("/api/buses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "busName": "Admin Test Liner",
                                  "busType": "AC Sleeper",
                                  "source": "AlphaCity",
                                  "destination": "BetaCity",
                                  "depTime": "09:00 AM",
                                  "arrTime": "03:00 PM",
                                  "fare": 600,
                                  "totalSeats": 32,
                                  "stops": "MidStop",
                                  "operationalDays": "DAILY"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String busId = mapper.readTree(createBusRes.getResponse().getContentAsString()).get("busId").asText();

        // Verify visible in Customer search
        mockMvc.perform(get("/api/buses/search").param("from", "AlphaCity").param("to", "BetaCity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.busId=='" + busId + "')]").exists());

        // 2 & 3. View & Edit Bus Schedule / Status
        mockMvc.perform(get("/api/buses")).andExpect(status().isOk());
        mockMvc.perform(put("/api/buses/" + busId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "busName": "Admin Test Liner V2",
                                  "busType": "AC Sleeper",
                                  "source": "AlphaCity",
                                  "destination": "BetaCity",
                                  "depTime": "09:30 AM",
                                  "arrTime": "03:30 PM",
                                  "fare": 650,
                                  "totalSeats": 32,
                                  "status": "ACTIVE",
                                  "stops": "MidStop",
                                  "operationalDays": "DAILY"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fare").value(650.0));

        // Create a booking on this bus (Admin on behalf of customer 'soham')
        String travelDate = LocalDate.now().plusDays(4).toString();
        MvcResult bkRes = mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "busId": "%s",
                                  "date": "%s",
                                  "seatNumbers": [1, 2],
                                  "passengers": [
                                    {"name": "Alice", "age": 28, "gender": "F"},
                                    {"name": "Bob", "age": 30, "gender": "M"}
                                  ],
                                  "paymentMethod": "UPI",
                                  "customerUsername": "soham"
                                }
                                """, busId, travelDate)))
                .andExpect(status().isCreated())
                .andReturn();
        Booking bk = mapper.readValue(bkRes.getResponse().getContentAsString(), Booking.class);

        // 4. Safe Delete Bus with Booking References -> Must DEACTIVATE, not delete!
        mockMvc.perform(delete("/api/buses/" + busId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("DEACTIVATED"))
                .andExpect(jsonPath("$.deactivated").value(true));

        // Deactivated bus is hidden from Customer search
        mockMvc.perform(get("/api/buses/search").param("from", "AlphaCity").param("to", "BetaCity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.busId=='" + busId + "')]").doesNotExist());

        // 5-8. Reports & Analytics
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBookings").value(greaterThanOrEqualTo(1)));
        mockMvc.perform(get("/api/admin/reports/revenue")).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reports/bus-utility")).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reports/monthly")).andExpect(status().isOk());

        // 9. Manage Users & Operators (create, role update, lock/unlock, reset password)
        mockMvc.perform(post("/api/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "op_test_user",
                                  "password": "OpTest@123",
                                  "fullName": "Op Test",
                                  "phone": "+919000011111",
                                  "email": "optest@aeroline.com",
                                  "role": "OPERATOR"
                                }
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/admin/users/op_test_user/role")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/users/op_test_user/lock")).andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/users/op_test_user/unlock")).andExpect(status().isOk());

        // 15. Verify Ticket by PNR
        mockMvc.perform(get("/api/admin/tickets/verify/" + bk.pnr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validForTravel").value(true))
                .andExpect(jsonPath("$.booking.bookingId").value(bk.bookingId));

        // 10 & 11. Force Cancel & Process Refund
        MvcResult cancelRes = mockMvc.perform(post("/api/bookings/" + bk.bookingId + "/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Admin E2E Override\"}"))
                .andExpect(status().isOk())
                .andReturn();
        CancellationRecord cr = mapper.readValue(cancelRes.getResponse().getContentAsString(), CancellationRecord.class);

        mockMvc.perform(put("/api/admin/cancellations/" + cr.cancelRef + "/process-refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "refundAmount": 500,
                                  "transactionRef": "RFD-TEST-99",
                                  "status": "PROCESSED",
                                  "notes": "Verified"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundStatus").value("PROCESSED"))
                .andExpect(jsonPath("$.refundAmount").value(500.0));

        // 12. WhatsApp Audit & Duplicate-Safe Retry
        MvcResult wa1 = mockMvc.perform(post("/api/whatsapp/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bk.bookingId + "\",\"force\":false}"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult wa2 = mockMvc.perform(post("/api/whatsapp/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bk.bookingId + "\",\"force\":true}"))
                .andExpect(status().isOk())
                .andReturn();
        String id1 = mapper.readTree(wa1.getResponse().getContentAsString()).get("deliveryId").asText();
        String id2 = mapper.readTree(wa2.getResponse().getContentAsString()).get("deliveryId").asText();
        assertEquals(id1, id2, "Queued WhatsApp delivery must not duplicate on retry");

        // 13. Export Bookings CSV
        mockMvc.perform(get("/api/admin/bookings/export"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BookingID,PNR")))
                .andExpect(content().string(containsString(bk.pnr)));

        // 14. Route Request Review
        MvcResult rrRes = mockMvc.perform(post("/api/route-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"source\":\"Pune\",\"destination\":\"Goa\",\"preferredTime\":\"08:00 PM\",\"notes\":\"Night sleeper\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        RouteRequest rr = mapper.readValue(rrRes.getResponse().getContentAsString(), RouteRequest.class);
        mockMvc.perform(put("/api/admin/route-requests/" + rr.requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"adminReply\":\"Scheduled next week\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // 16. TRBAC Policy Update
        mockMvc.perform(get("/api/admin/temporal")).andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/temporal")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "operatorStartHour": 7,
                                  "operatorStartMinute": 0,
                                  "operatorEndHour": 22,
                                  "operatorEndMinute": 0,
                                  "operatorAllowedDays": ["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY"],
                                  "maxAdvanceBookingDays": 45,
                                  "bookingCutoffMinutes": 30,
                                  "cancellationCutoffHours": 2,
                                  "rescheduleCutoffHours": 4,
                                  "emergencyOverride24x7": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatorStartHour").value(7));

        // 17. Purge Booking History (rejects wrong phrase, creates backup on valid phrase)
        mockMvc.perform(post("/api/admin/bookings/purge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scope\":\"CANCELLED_ONLY\",\"confirmPhrase\":\"WRONG\"}"))
                .andExpect(status().isBadRequest());

        MvcResult purgeRes = mockMvc.perform(post("/api/admin/bookings/purge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scope\":\"CANCELLED_ONLY\",\"confirmPhrase\":\"PURGE BOOKING HISTORY\",\"reason\":\"E2E test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purgedBookings").value(greaterThanOrEqualTo(1)))
                .andReturn();
        JsonNode purgeJson = mapper.readTree(purgeRes.getResponse().getContentAsString());
        assertTrue(new File(purgeJson.get("backupPath").asText()).exists(), "Backup directory must exist");
    }
}
