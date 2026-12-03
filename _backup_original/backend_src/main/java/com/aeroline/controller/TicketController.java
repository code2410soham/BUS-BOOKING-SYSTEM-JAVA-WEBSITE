package com.aeroline.controller;

import com.aeroline.model.*;
import com.aeroline.service.*;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.File;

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

            // Regenerate if missing
            File ticketFile = ticketService.getTicketFile(bookingId);
            if (!ticketFile.exists()) {
                Bus  bus  = busService.findById(bk.busId).orElse(null);
                User user = userService.findByUsername(bk.username).orElse(null);
                ticketService.generateHtmlTicket(bk, bus, user);
            }

            if (!ticketFile.exists()) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).<Resource>build();
            }

            Resource resource = new FileSystemResource(ticketFile);
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"ticket_" + bookingId + ".html\"")
                    .body(resource);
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

            Bus  bus  = busService.findById(bk.busId).orElse(null);
            User user = userService.findByUsername(bk.username).orElse(null);

            // Use cached PDF if available; otherwise generate
            File cached = ticketService.getPdfFile(bookingId);
            byte[] pdfBytes;
            if (cached != null) {
                try { pdfBytes = java.nio.file.Files.readAllBytes(cached.toPath()); }
                catch (Exception e) { pdfBytes = ticketService.generatePdfTicket(bk, bus, user); }
            } else {
                pdfBytes = ticketService.generatePdfTicket(bk, bus, user);
            }

            if (pdfBytes == null || pdfBytes.length == 0) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).<Resource>build();
            }

            Resource resource = new ByteArrayResource(pdfBytes);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"AerolineTicket_" + bookingId + ".pdf\"")
                    .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(pdfBytes.length))
                    .body(resource);
        }).orElse(ResponseEntity.notFound().build());
    }

    // GET /api/tickets/{bookingId}/download  — legacy: HTML download
    @GetMapping("/{bookingId}/download")
    public ResponseEntity<Resource> downloadTicket(@PathVariable String bookingId,
                                                    Authentication auth) {
        return bookingService.getBookingById(bookingId).map(bk -> {
            if (!canAccess(auth, bk)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).<Resource>build();
            }

            File ticketFile = ticketService.getTicketFile(bookingId);
            if (!ticketFile.exists()) {
                Bus  bus  = busService.findById(bk.busId).orElse(null);
                User user = userService.findByUsername(bk.username).orElse(null);
                ticketService.generateHtmlTicket(bk, bus, user);
            }

            if (!ticketFile.exists()) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).<Resource>build();
            }

            Resource resource = new FileSystemResource(ticketFile);
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"ticket_" + bookingId + ".html\"")
                    .body(resource);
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
