package com.autoworld.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.autoworld.profile.config.DemoDataSeeder;
import com.autoworld.profile.messaging.event.BusinessStatusChangedEvent;
import com.autoworld.profile.messaging.event.ReviewPostedEvent;
import com.autoworld.profile.service.ProService;

/**
 * MS5 inside the AutoWorld platform: demo accounts, contracts read by MS1 / MS3 and the events
 * exchanged with MS3 / MS6. Runs on H2, without Eureka, RabbitMQ or Keycloak.
 */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:profile;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost/keys",
        "autoworld.upload-dir=target/test-uploads" })
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProfilesProfessionalsServiceApplicationTests {

    private static final String ATLAS = DemoDataSeeder.ATELIER_ATLAS.toString();
    private static final String PORT = DemoDataSeeder.GARAGE_DU_PORT.toString();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ProService proService;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    /** Token of the Keycloak realm: "sub" is random, "profile_id" names the MS5 profile. */
    private static RequestPostProcessor account(String subject, long profileId, String email, String... roles) {
        var token = jwt().jwt(j -> j.subject(subject).claim("profile_id", profileId).claim("email", email));
        return token.authorities(java.util.Arrays.stream(roles)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toArray(SimpleGrantedAuthority[]::new));
    }

    private static RequestPostProcessor admin() {
        return account("kc-admin", 1, "admin@autoworld.tn", "USER", "PRO", "ADMIN");
    }

    private static RequestPostProcessor user() {
        return account("kc-user", 2, "user@autoworld.tn", "USER");
    }

    @Test
    @Order(1)
    void demoAccountsFindTheirSeededProfile() throws Exception {
        mvc.perform(get("/api/profiles/me")).andExpect(status().isUnauthorized());

        mvc.perform(get("/api/profiles/me").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.keycloakId").value("kc-admin"))
                .andExpect(jsonPath("$.profilProId").value(1));
        mvc.perform(get("/api/profiles/me").with(user()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.profilProId").doesNotExist());
        mvc.perform(get("/api/my-vehicles").with(user()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].marque").value("Peugeot"));
    }

    @Test
    @Order(2)
    void anotherAccountCannotTakeAProfileThatIsAlreadyLinked() throws Exception {
        mvc.perform(get("/api/profiles/me").with(account("kc-intruder", 1, "intruder@example.org", "USER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/profiles/me").with(admin())).andExpect(jsonPath("$.keycloakId").value("kc-admin"));
    }

    @Test
    @Order(3)
    void contractsReadByTheOtherServices() throws Exception {
        // MS3: garage of an appointment (public id = garageId of the MS3 services)
        mvc.perform(get("/api/business-profiles/" + ATLAS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ATLAS))
                .andExpect(jsonPath("$.name").value("Atelier Atlas"))
                .andExpect(jsonPath("$.type").value("GARAGE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.city").value("Tunis"));
        mvc.perform(get("/api/business-profiles/aaaaaaaa-0000-0000-0000-00000000ffff"))
                .andExpect(status().isNotFound());

        // MS1: is the seller of a listing a verified professional?
        mvc.perform(get("/api/profiles/1/pro-verified")).andExpect(status().isOk())
                .andExpect(jsonPath("$").value(true));
        mvc.perform(get("/api/profiles/2/pro-verified")).andExpect(jsonPath("$").value(false));
        mvc.perform(get("/api/profiles/1").with(user()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Admin"))
                .andExpect(jsonPath("$.city").value("Tunis"))
                .andExpect(jsonPath("$.email").doesNotExist());
        mvc.perform(get("/api/profiles/2").with(user())).andExpect(jsonPath("$.email").value("user@autoworld.tn"));

        // MS2: agency of a rental vehicle
        mvc.perform(get("/api/pros/3/verified"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.type").value("AGENCE_LOCATION"))
                .andExpect(jsonPath("$.raisonSociale").value("AutoLoc Tunis"));
        mvc.perform(get("/api/pros/search").param("type", "GARAGE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @Order(4)
    void suspendingAGarageIsPublishedForMs3() throws Exception {
        String suspend = "{\"statut\":\"SUSPENDU\",\"motif\":\"Assurance expirée\"}";
        mvc.perform(put("/api/pros/2/verification").with(user())
                        .contentType(MediaType.APPLICATION_JSON).content(suspend))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/pros/2/verification").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(suspend))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("SUSPENDU"));

        ArgumentCaptor<BusinessStatusChangedEvent> event = ArgumentCaptor.forClass(BusinessStatusChangedEvent.class);
        verify(rabbitTemplate).convertAndSend(eq("autoworld.profiles"), eq("business.status.changed"),
                event.capture());
        assertThat(event.getValue().businessId()).isEqualTo(DemoDataSeeder.GARAGE_DU_PORT);
        assertThat(event.getValue().businessType()).isEqualTo("GARAGE");
        assertThat(event.getValue().status()).isEqualTo("SUSPENDED");
        assertThat(event.getValue().eventId()).isNotNull();
        verify(rabbitTemplate).convertAndSend(eq("autoworld.events"), eq("professional.verified"), any(Object.class));

        mvc.perform(get("/api/business-profiles/" + PORT))
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.verified").value(false));
        // Reactivation of a pro that was already verified
        mvc.perform(put("/api/pros/2/verification").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"statut\":\"VERIFIE\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/business-profiles/" + PORT)).andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @Order(5)
    void aNewProfessionalIsVerifiedOnlyWithADocument() throws Exception {
        String pro = "{\"raisonSociale\":\"Pièces Express\",\"type\":\"VENDEUR_PIECES\",\"ville\":\"Sfax\","
                + "\"latitude\":34.7406,\"longitude\":10.7603}";
        mvc.perform(post("/api/pros").with(user()).contentType(MediaType.APPLICATION_JSON).content(pro))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.publicId").isNotEmpty())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"));
        mvc.perform(post("/api/pros").with(user()).contentType(MediaType.APPLICATION_JSON).content(pro))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/profiles/2/pro-verified")).andExpect(jsonPath("$").value(false));

        String verify = "{\"statut\":\"VERIFIE\"}";
        mvc.perform(put("/api/pros/4/verification").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(verify))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/pros/4/documents")
                        .file(new MockMultipartFile("file", "patente.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                        .param("type", "PATENTE").with(user()))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/pros/pending").with(admin()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].documents.length()").value(1));
        mvc.perform(put("/api/pros/4/verification").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(verify))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VERIFIE"));
        mvc.perform(get("/api/profiles/2/pro-verified")).andExpect(jsonPath("$").value(true));
    }

    @Test
    @Order(6)
    void aReviewPostedInMs6UpdatesTheRatingOfTheGarage() throws Exception {
        proService.applyReview(new ReviewPostedEvent("review-1", null, DemoDataSeeder.ATELIER_ATLAS, 4, Instant.now()));
        proService.applyReview(new ReviewPostedEvent("review-2", null, DemoDataSeeder.ATELIER_ATLAS, 5, Instant.now()));
        mvc.perform(get("/api/pros/1").with(user()))
                .andExpect(jsonPath("$.nombreAvis").value(2))
                .andExpect(jsonPath("$.noteMoyenne").value(4.5));
    }
}
