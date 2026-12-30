package com.autoworld.spareparts.catalogue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Status;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PartsHealthIndicatorTest {

    private final CatalogueService catalogue = mock(CatalogueService.class);
    private final PartsHealthIndicator indicator = new PartsHealthIndicator(catalogue);

    @Test
    void accepteUnCatalogueVideLisible() {
        when(catalogue.verifierCatalogue()).thenReturn(0L);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
        assertThat(indicator.health().getDetails()).containsEntry("pieces", 0L);
    }

    @Test
    void masqueLesDetailsInternesUnePanneTechnique() {
        when(catalogue.verifierCatalogue()).thenThrow(new DataAccessResourceFailureException("cause interne"));
        var health = indicator.health();
        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry("cause", "Échec de la lecture du catalogue")
                .doesNotContainKey("simulation");
    }
}
