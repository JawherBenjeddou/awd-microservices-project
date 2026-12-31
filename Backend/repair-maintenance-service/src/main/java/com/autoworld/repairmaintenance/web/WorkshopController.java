package com.autoworld.repairmaintenance.web;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.autoworld.repairmaintenance.domain.*;
import com.autoworld.repairmaintenance.repository.RepairRequestRepository;
import com.autoworld.repairmaintenance.service.*;

@RestController
@RequestMapping("/api")
public class WorkshopController {
    @io.swagger.v3.oas.annotations.Hidden
    @GetMapping("/internal/notification-owner")
    public java.util.Map<String, UUID> notificationOwner() {
        return java.util.Map.of("customerId", CurrentUser.id());
    }

    private final AppointmentService appointments;
    private final RepairRequestRepository requests;
    private final RepairQuoteService quotes;

    public WorkshopController(AppointmentService appointments, RepairRequestRepository requests,
                              RepairQuoteService quotes) {
        this.appointments = appointments;
        this.requests = requests;
        this.quotes = quotes;
    }

    @GetMapping("/workshop/garages/{garageId}/slots")
    public List<LocalDateTime> slots(@PathVariable UUID garageId, @RequestParam UUID serviceId,
                                     @RequestParam LocalDate date) {
        return appointments.slots(garageId, serviceId, date);
    }

    @PostMapping("/appointments/{id}/quote")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Object quote(@PathVariable UUID id, @RequestBody RepairRequestController.QuoteRequest body) {
        var appointment = appointments.get(id);
        if (appointment.status() != AppointmentStatus.CONFIRMED || appointment.repairRequestId() == null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Rendez-vous sans demande active");
        var key = appointment.repairRequestId();
        requests.lockRequest(key).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (body.parts() == null || body.parts().isEmpty()) return quotes.estimate(key, appointment.garageServiceId());
        return quotes.fullQuote(key, appointment.garageServiceId(), body.parts());
    }

    public record Decision(Boolean accepted) {}
    @PutMapping("/quotes/{id}/decision")
    @Transactional
    public Object decide(@PathVariable UUID id, @RequestBody Decision body) {
        RepairRequest request = requests.lockRequest(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!CurrentUser.id().equals(request.getCustomerId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (body.accepted() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (request.getStatus() != RepairRequestStatus.QUOTED) throw new ResponseStatusException(HttpStatus.CONFLICT);
        request.setStatus(body.accepted() ? RepairRequestStatus.ACCEPTED : RepairRequestStatus.REJECTED);
        return RepairRequestController.RepairRequestResponse.from(request, null);
    }

    public record Progress(AppointmentStatus status) {}
    @PutMapping("/appointments/{id}/status")
    public Object start(@PathVariable UUID id, @RequestBody Progress body) {
        if (body.status() != AppointmentStatus.IN_PROGRESS) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return appointments.advance(id, body.status(), null, null);
    }

    public record Intervention(String work, Integer mileageKm) {}
    @PostMapping("/appointments/{id}/intervention")
    @ResponseStatus(HttpStatus.CREATED)
    public Object finish(@PathVariable UUID id, @RequestBody Intervention body) {
        return appointments.advance(id, AppointmentStatus.COMPLETED, body.work(), body.mileageKm());
    }

    @GetMapping("/vehicles/{id}/maintenance-history")
    public List<RepairRequestController.RepairRequestResponse> history(@PathVariable Long id) {
        return requests.findAll().stream().filter(r -> id.equals(r.getVehicleListingId())
                && r.getStatus() == RepairRequestStatus.COMPLETED)
                .map(r -> RepairRequestController.RepairRequestResponse.from(r, null)).toList();
    }

    // Internal view for MS1. Omit customer identities and free-form customer notes.
    @GetMapping("/internal/vehicle-history")
    public List<RepairRequestController.RepairRequestResponse> history() {
        return requests.findAll().stream().map(r -> {
            var row = RepairRequestController.RepairRequestResponse.from(r, null);
            return new RepairRequestController.RepairRequestResponse(row.id(), null, row.garageId(),
                    row.vehicleListingId(), null, null, row.problemDescription().startsWith("Inspection")
                    ? "Inspection avant achat" : row.garageServiceName(), row.urgency(), row.status(),
                    row.quotedPrice(), row.currency(), null, row.garageServiceId(), row.garageServiceName(),
                    row.vehicle(), row.createdAt(), row.updatedAt());
        }).toList();
    }

    @GetMapping("/internal/review/{id}")
    public Object review(@PathVariable UUID id) {
        var appointment = appointments.get(id);
        if (!CurrentUser.id().equals(appointment.customerId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (appointment.status() != AppointmentStatus.COMPLETED) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return appointment;
    }

    @PostMapping("/internal/inspections/{id}/rollback")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rollback(@PathVariable UUID id) {
        var request = requests.lockRequest(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!CurrentUser.id().equals(request.getCustomerId()) || request.getStatus() != RepairRequestStatus.SUBMITTED)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        requests.delete(request);
    }
}
