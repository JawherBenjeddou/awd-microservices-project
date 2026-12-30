package com.autoworld.repairmaintenance.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.http.HttpStatus;

import com.autoworld.repairmaintenance.domain.GarageService;
import com.autoworld.repairmaintenance.domain.ServiceCategory;
import com.autoworld.repairmaintenance.repository.GarageServiceRepository;
import com.autoworld.repairmaintenance.repository.ServiceCategoryRepository;

@RestController
@RequestMapping({"/api/garage-services", "/api/workshop/services"})
public class GarageServiceController {

	private final GarageServiceRepository repository;

	private final ServiceCategoryRepository categoryRepository;

	public GarageServiceController(GarageServiceRepository repository,
			ServiceCategoryRepository categoryRepository) {
		this.repository = repository;
		this.categoryRepository = categoryRepository;
	}

	@GetMapping
	public List<GarageServiceResponse> list() {
		return repository.findAll().stream()
				.sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
				.map(GarageServiceResponse::from)
				.toList();
	}

	@GetMapping("/{id}")
	public GarageServiceResponse get(@PathVariable UUID id) {
		return repository.findById(id)
				.map(GarageServiceResponse::from)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Prestation introuvable: " + id));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public GarageServiceResponse create(@RequestBody GarageServiceRequest request) {
		GarageService service = new GarageService();
		apply(service, request, true);
		return GarageServiceResponse.from(repository.save(service));
	}

	@PutMapping("/{id}")
	public GarageServiceResponse update(@PathVariable UUID id, @RequestBody GarageServiceRequest request) {
		GarageService service = repository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Prestation introuvable: " + id));
		apply(service, request, false);
		return GarageServiceResponse.from(repository.save(service));
	}

	private void apply(GarageService service, GarageServiceRequest request, boolean creating) {
		if (request.garageId() == null && creating) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "garageId est obligatoire");
		}
		if (request.name() == null || request.name().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le nom de la prestation est obligatoire");
		}
		if (request.basePrice() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "basePrice est obligatoire");
		}
		if (request.basePrice().signum() < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "basePrice doit etre positif");
		}
		if (request.estimatedDurationMinutes() != null &&
                (request.estimatedDurationMinutes() <= 0 || request.estimatedDurationMinutes() > 540))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Durée invalide");
        if (request.garageId() != null) service.setGarageId(request.garageId());
		service.setName(request.name().trim());
		service.setDescription(request.description());
		service.setBasePrice(request.basePrice());
		service.setCurrency(request.currency() == null || request.currency().isBlank() ? "TND" : request.currency());
		service.setEstimatedDurationMinutes(
				request.estimatedDurationMinutes() == null ? 60 : request.estimatedDurationMinutes());
		service.setActive(request.active() == null ? (creating || service.isActive()) : request.active());
		service.setCategory(resolveCategory(request.categoryId()));
	}

	private ServiceCategory resolveCategory(UUID categoryId) {
		if (categoryId == null) {
			return null;
		}
		return categoryRepository.findById(categoryId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Categorie inconnue: " + categoryId));
	}

	public record GarageServiceRequest(UUID garageId, String name, String description, BigDecimal basePrice,
			String currency, Integer estimatedDurationMinutes, UUID categoryId, Boolean active) {
	}

	public record GarageServiceResponse(UUID id, UUID garageId, String name, String description,
			BigDecimal basePrice, String currency, Integer estimatedDurationMinutes, boolean active,
			UUID categoryId, String categoryName) {

		static GarageServiceResponse from(GarageService service) {
			return new GarageServiceResponse(service.getId(), service.getGarageId(), service.getName(),
					service.getDescription(), service.getBasePrice(), service.getCurrency(),
					service.getEstimatedDurationMinutes(), service.isActive(),
					service.getCategory() == null ? null : service.getCategory().getId(),
					service.getCategory() == null ? null : service.getCategory().getName());
		}

	}

}
