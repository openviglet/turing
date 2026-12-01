package com.viglet.turing.sn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.persistence.model.se.TurSEInstance;
import com.viglet.turing.persistence.model.sn.TurSNSite;
import com.viglet.turing.persistence.model.sn.locale.TurSNSiteLocale;
import com.viglet.turing.persistence.repository.se.TurSEInstanceRepository;
import com.viglet.turing.persistence.repository.sn.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.plugins.se.TurSEQueryValidation;
import com.viglet.turing.plugins.se.TurSearchEnginePlugin;
import com.viglet.turing.plugins.se.TurSearchEnginePluginFactory;

/**
 * Unit tests for {@link TurSNSiteQueryValidationService}.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
@ExtendWith(MockitoExtension.class)
class TurSNSiteQueryValidationServiceTest {

    private static final String SORT = "query({!field f=periodo v='NOW/HOUR'},0) asc";
    private static final String BOOST = "periodo:NOW/HOUR^5";

    @Mock
    private TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    @Mock
    private TurSEInstanceRepository turSEInstanceRepository;
    @Mock
    private TurSearchEnginePluginFactory pluginFactory;
    @Mock
    private TurSearchEnginePlugin plugin;

    private TurSNSiteQueryValidationService service;
    private TurSNSite site;
    private TurSEInstance seInstance;

    @BeforeEach
    void setUp() {
        service = new TurSNSiteQueryValidationService(turSNSiteLocaleRepository, turSEInstanceRepository,
                pluginFactory);
        seInstance = new TurSEInstance();
        seInstance.setId("se1");
        site = new TurSNSite();
        site.setId("site1");
        site.setTurSEInstance(seInstance);
    }

    private static TurSNSiteLocale localeWithCore(String core) {
        TurSNSiteLocale locale = new TurSNSiteLocale();
        locale.setCore(core);
        return locale;
    }

    private void withSolrCore() {
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(localeWithCore("site1_pt")));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));
        when(pluginFactory.getPluginForSite(site)).thenReturn(plugin);
    }

    @Test
    void validateSortDelegatesToThePluginOfTheSiteWithTheFirstNonBlankCore() {
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(
                List.of(new TurSNSiteLocale(), localeWithCore("  "), localeWithCore("site1_pt"),
                        localeWithCore("site1_en")));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));
        when(pluginFactory.getPluginForSite(site)).thenReturn(plugin);
        when(plugin.validateSort(seInstance, "site1_pt", SORT)).thenReturn(TurSEQueryValidation.valid());

        assertThat(service.validateSort(site, SORT)).isEqualTo(TurSEQueryValidation.valid());
    }

    @Test
    void validateBoostQueryDelegatesToThePluginOfTheSite() {
        withSolrCore();
        TurSEQueryValidation rejected = TurSEQueryValidation.invalid("undefined field");
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST)).thenReturn(rejected);

        assertThat(service.validateBoostQuery(site, BOOST)).isEqualTo(rejected);
    }

    @Test
    void siteWithoutSearchEngineInstanceIsUnavailable() {
        site.setTurSEInstance(null);
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(localeWithCore("site1_pt")));

        assertThat(service.validateSort(site, SORT)).isEqualTo(
                TurSEQueryValidation.unavailable("The site has no search engine index."));
        assertThat(service.validateBoostQuery(site, BOOST)).isEqualTo(
                TurSEQueryValidation.unavailable("The site has no search engine index."));
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void siteWhoseInstanceIsNoLongerStoredIsUnavailable() {
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(localeWithCore("site1_pt")));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.empty());

        assertThat(service.validateBoostQuery(site, BOOST).status())
                .isEqualTo(TurSEQueryValidation.Status.UNAVAILABLE);
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void siteWithoutCoreIsUnavailable() {
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(localeWithCore(" ")));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));

        assertThat(service.validateSort(site, SORT)).isEqualTo(
                TurSEQueryValidation.unavailable("The site has no search engine index."));
        verifyNoInteractions(pluginFactory);
    }
}
