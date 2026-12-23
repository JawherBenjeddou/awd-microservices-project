package com.autoworld.professional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.autoworld.professional.client.RentalClient;
import com.autoworld.professional.entity.Agence;
import com.autoworld.professional.entity.StatutVerification;
import com.autoworld.professional.repository.AgenceRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContratMs2Test {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AgenceRepository repository;

	@MockitoBean
	private RentalClient rentalClient;

	@Test
	void verifiedRetourneUnBooleenBrut() throws Exception {
		Agence agence = new Agence();
		agence.setNom("Agence Test");
		agence.setVille("Tunis");
		agence.setEmail("contrat@test.tn");
		agence.setStatut(StatutVerification.VERIFIEE);
		Long id = repository.save(agence).getId();

		mockMvc.perform(get("/api/pros/{id}/verified", id))
				.andExpect(status().isOk()).andExpect(content().string("true"));
		mockMvc.perform(get("/api/pros/{id}/verified", 999999))
				.andExpect(status().isOk()).andExpect(content().string("false"));
		mockMvc.perform(get("/api/pros/{id}", id))
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.nom").value("Agence Test"))
				.andExpect(jsonPath("$.ville").value("Tunis"))
				.andExpect(jsonPath("$.verified").value(true));

		when(rentalClient.vehicules(true)).thenReturn(List.of());
		mockMvc.perform(delete("/api/pros/{id}", id)).andExpect(status().isNoContent());
		mockMvc.perform(get("/api/pros/{id}", id)).andExpect(status().isNotFound());
	}

	@Test
	void creationInvalideRetourne400() throws Exception {
		mockMvc.perform(post("/api/pros").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nom\":\"\",\"ville\":\"Tunis\",\"email\":\"x\"}"))
				.andExpect(status().isBadRequest());
	}
}
