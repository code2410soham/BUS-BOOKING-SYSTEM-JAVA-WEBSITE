package com.aeroline.controller;

import com.aeroline.model.*;
import com.aeroline.service.*;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final BookingService bookingService;
    private final BusService     busService;
    private final UserService    userService;
    private final TicketService  ticketService;

    public TicketController(BookingService bookingService, BusService busService,
                             UserService userService, TicketService ticketService) {
        this.bookingService = bookingService;
        this.busService     = busService;
        this.userService    = userService;
        this.ticketService  = ticketService;
    }

    // GET /api/tickets/{bookingId}/html
    @GetMapping("/{bookingId}/html")
    public ResponseEntity<Resource> getHtmlTicket(@PathVariable String bookingId,
                                                   Authentication auth) {
        return bookingService.getBookingById(bookingId).map(bk -> {
            if (!canAccess(auth, bk)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).<Resource>build();
            }

            Optional<byte[]> htmlOpt = ticketService.getHtmlTicketBytes(bookingId);
            if (htmlOpt.isEmpty()) {
                Bus  bus  = busService.findById(bk.busId).orElse(null);
                User user = userService.findByUsername(bk.username).orElse(null);
                ticketService.generateHtmlTicket(bk, bus, user);
                htmlOpt = ticketService.getHtmlTicketBytes(bookingId);
            }

            if (htmlOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).<Resource>build();
            }

            byte[] bytes = htmlOpt.get();
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"ticket_" + bookingId + ".html\"")
                    .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(bytes.length))
                    .body((Resource) new ByteArrayResource(bytes));
        }).orElse(ResponseEntity.notFound().build());
    }

    // GET /api/tickets/{bookingId}/pdf  — downloads PDF ticket
    @GetMapping("/{bookingId}/pdf")
    public ResponseEntity<Resource> getPdfTicket(@PathVariable String bookingId,
                                                  Authentication auth) {
        return bookingService.getBookingById(bookingId).map(bk -> {
            if (!canAccess(auth, bk)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).<Resource>build();
            }

            Optional<byte[]> pdfOpt = ticketService.getPdfTicketBytes(bookingId);
            byte[] pdfBytes;
            if (pdfOpt.isPresent()) {
                pdfBytes = pdfOpt.get();
            } else {
                Bus  bus  = busService.findById(bk.busId).orElse(null);
                User user = userService.findByUsername(bk.username).orElse(null);
                pdfBytes = ticketService.generatePdfTicket(bk, bus, user);
            }

            if (pdfBytes == null || pdfBytes.length == 0) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).<Resource>build();
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"AerolineTicket_" + bookingId + ".pdf\"")
                    .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(pdfBytes.length))
                    .body((Resource) new ByteArrayResource(pdfBytes));
        }).orElse(ResponseEntity.notFound().build());
    }

    // GET /api/tickets/{bookingId}/download  — HTML download
    @GetMapping("/{bookingId}/download")
    public ResponseEntity<Resource> downloadTicket(@PathVariable String bookingId,
                                                    Authentication auth) {
        return bookingService.getBookingById(bookingId).map(bk -> {
            if (!canAccess(auth, bk)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).<Resource>build();
            }

            Optional<byte[]> htmlOpt = ticketService.getHtmlTicketBytes(bookingId);
            if (htmlOpt.isEmpty()) {
                Bus  bus  = busService.findById(bk.busId).orElse(null);
                User user = userService.findByUsername(bk.username).orElse(null);
                ticketService.generateHtmlTicket(bk, bus, user);
                htmlOpt = ticketService.getHtmlTicketBytes(bookingId);
            }

            if (htmlOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).<Resource>build();
            }

            byte[] bytes = htmlOpt.get();
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"ticket_" + bookingId + ".html\"")
                    .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(bytes.length))
                    .body((Resource) new ByteArrayResource(bytes));
        }).orElse(ResponseEntity.notFound().build());
    }

    private boolean canAccess(Authentication auth, Booking bk) {
        if (auth == null) return false;
        String role = auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .findFirst().orElse("CUSTOMER");
        return "ADMIN".equals(role) || "OPERATOR".equals(role)
                || bk.username.equalsIgnoreCase(auth.getName());
    }
}
