package com.viglet.turing.api.sn.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.api.sn.console.TurSNSiteSearchRuleAPI.TurSNSiteBoostQueryRequest;
import com.viglet.turing.persistence.model.se.TurSEInstance;
import com.viglet.turing.persistence.model.sn.TurSNSite;
import com.viglet.turing.persistence.model.sn.locale.TurSNSiteLocale;
import com.viglet.turing.persistence.repository.se.TurSEInstanceRepository;
import com.viglet.turing.persistence.repository.sn.TurSNSiteRepository;
import com.viglet.turing.persistence.repository.sn.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.persistence.repository.sn.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.persistence.repository.sn.searchrule.TurSNSiteSearchRuleRepository;
import com.viglet.turing.plugins.se.TurSEQueryValidation;
import com.viglet.turing.plugins.se.TurSearchEnginePlugin;
import com.viglet.turing.plugins.se.TurSearchEnginePluginFactory;
import com.viglet.turing.sn.TurSNSiteQueryValidationService;

/**
 * Unit tests for {@link TurSNSiteSearchRuleAPI} — the {@code validate-boost-query} endpoint.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
@ExtendWith(MockitoExtension.class)
class TurSNSiteSearchRuleAPITest {

    private static final String SITE_ID = "site1";
    private static final String BOOST = "periodo:NOW/HOUR^5";

    @Mock
    private TurSNSiteRepository turSNSiteRepository;
    @Mock
    private TurSNSiteSearchRuleRepository turSNSiteSearchRuleRepository;
    @Mock
    private TurSNSiteFieldExtRepository turSNSiteFieldExtRepository;
    @Mock
    private TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    @Mock
    private TurSEInstanceRepository turSEInstanceRepository;
    @Mock
    private TurSearchEnginePluginFactory pluginFactory;
    @Mock
    private TurSearchEnginePlugin plugin;

    private TurSNSiteSearchRuleAPI api;
    private TurSNSite site;
    private TurSEInstance seInstance;

    @BeforeEach
    void setUp() {
        api = new TurSNSiteSearchRuleAPI(turSNSiteRepository, turSNSiteSearchRuleRepository,
                turSNSiteFieldExtRepository, new TurSNSiteQueryValidationService(turSNSiteLocaleRepository,
                        turSEInstanceRepository, pluginFactory));
        seInstance = new TurSEInstance();
        seInstance.setId("se1");
        site = new TurSNSite();
        site.setId(SITE_ID);
        site.setTurSEInstance(seInstance);
        when(turSNSiteRepository.findById(SITE_ID)).thenReturn(Optional.of(site));
    }

    private void withSolrCore() {
        TurSNSiteLocale locale = new TurSNSiteLocale();
        locale.setCore("site1_pt");
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(locale));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));
        when(pluginFactory.getPluginForSite(site)).thenReturn(plugin);
    }

    @Test
    void nullBodyIsInvalid() {
        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID, null);

        assertThat(result).isEqualTo(TurSEQueryValidation.invalid("Boost query is empty."));
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void bodyWithoutBoostQueryIsInvalid() {
        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID, new TurSNSiteBoostQueryRequest(null));

        assertThat(result).isEqualTo(TurSEQueryValidation.invalid("Boost query is empty."));
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void blankBoostQueryIsInvalid() {
        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID, new TurSNSiteBoostQueryRequest("   "));

        assertThat(result).isEqualTo(TurSEQueryValidation.invalid("Boost query is empty."));
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void siteWithoutSearchEngineInstanceIsUnavailable() {
        site.setTurSEInstance(null);
        TurSNSiteLocale locale = new TurSNSiteLocale();
        locale.setCore("site1_pt");
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(locale));

        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID, new TurSNSiteBoostQueryRequest(BOOST));

        assertThat(result)
                .isEqualTo(TurSEQueryValidation.unavailable("The site has no search engine index."));
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void siteWithoutCoreIsUnavailable() {
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of());
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));

        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID, new TurSNSiteBoostQueryRequest(BOOST));

        assertThat(result)
                .isEqualTo(TurSEQueryValidation.unavailable("The site has no search engine index."));
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void siteWhoseLocalesHaveBlankCoresIsUnavailable() {
        TurSNSiteLocale blank = new TurSNSiteLocale();
        blank.setCore("  ");
        TurSNSiteLocale unset = new TurSNSiteLocale();
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(blank, unset));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));

        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID, new TurSNSiteBoostQueryRequest(BOOST));

        assertThat(result.status()).isEqualTo(TurSEQueryValidation.Status.UNAVAILABLE);
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void delegatesTrimmedBoostQueryToTheSitePluginUsingTheFirstCore() {
        TurSNSiteLocale blank = new TurSNSiteLocale();
        TurSNSiteLocale pt = new TurSNSiteLocale();
        pt.setCore("site1_pt");
        TurSNSiteLocale en = new TurSNSiteLocale();
        en.setCore("site1_en");
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(blank, pt, en));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));
        when(pluginFactory.getPluginForSite(site)).thenReturn(plugin);
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST)).thenReturn(TurSEQueryValidation.valid());

        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID,
                new TurSNSiteBoostQueryRequest("  " + BOOST + "  "));

        assertThat(result).isEqualTo(TurSEQueryValidation.valid());
        verify(plugin).validateBoostQuery(seInstance, "site1_pt", BOOST);
    }

    @ParameterizedTest
    @EnumSource(TurSEQueryValidation.Status.class)
    void passesThroughEveryPluginStatus(TurSEQueryValidation.Status status) {
        withSolrCore();
        TurSEQueryValidation fromPlugin = new TurSEQueryValidation(status,
                status == TurSEQueryValidation.Status.VALID ? null : "plugin says " + status);
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST)).thenReturn(fromPlugin);

        TurSEQueryValidation result = api.validateBoostQuery(SITE_ID, new TurSNSiteBoostQueryRequest(BOOST));

        assertThat(result).isEqualTo(fromPlugin);
    }
}
