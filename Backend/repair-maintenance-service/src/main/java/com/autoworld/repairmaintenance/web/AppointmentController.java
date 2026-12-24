package com.autoworld.repairmaintenance.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.autoworld.repairmaintenance.service.AppointmentService;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

	private final AppointmentService appointmentService;

	public AppointmentController(AppointmentService appointmentService) {
		this.appointmentService = appointmentService;
	}

	@GetMapping
	public List<AppointmentService.AppointmentResponse> list() {
		return appointmentService.list();
	}

	@GetMapping("/{id}")
	public AppointmentService.AppointmentResponse get(@PathVariable UUID id) {
		return appointmentService.get(id);
	}

	/** Atelier 4 / F4 : rendez-vous conditionne par le statut du garage (MS5) et sa reputation (MS6). */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public AppointmentService.AppointmentResponse create(
			@RequestBody AppointmentService.AppointmentRequest request) {
		return appointmentService.create(request);
	}

	@PutMapping("/{id}/cancel")
	public AppointmentService.AppointmentResponse cancel(@PathVariable UUID id) {
		return appointmentService.cancel(id);
	}

}
