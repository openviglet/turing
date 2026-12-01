package com.viglet.turing.api.sn.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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

import com.viglet.turing.api.exception.TurValidationException;
import com.viglet.turing.api.sn.console.TurSNSiteSearchRuleAPI.TurSNSiteBoostQueryRequest;
import com.viglet.turing.api.sn.console.TurSNSiteSearchRuleAPI.TurSNSiteSearchRuleActionDto;
import com.viglet.turing.api.sn.console.TurSNSiteSearchRuleAPI.TurSNSiteSearchRuleDto;
import com.viglet.turing.persistence.model.sn.searchrule.TurSNSiteSearchRule;
import com.viglet.turing.persistence.model.sn.searchrule.TurSNSiteSearchRuleActionTypeEnum;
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

    private static TurSNSiteSearchRuleActionDto action(TurSNSiteSearchRuleActionTypeEnum type, String value) {
        TurSNSiteSearchRuleActionDto action = new TurSNSiteSearchRuleActionDto();
        action.setActionType(type);
        action.setValue(value);
        return action;
    }

    private static TurSNSiteSearchRuleDto rulePayload(TurSNSiteSearchRuleActionDto... actions) {
        TurSNSiteSearchRuleDto dto = new TurSNSiteSearchRuleDto();
        dto.setName("abertos-primeiro");
        dto.setEnabled(true);
        dto.setActions(List.of(actions));
        return dto;
    }

    @Test
    void createRejectedBoostQueryFailsWithSolrMessageAndSavesNothing() {
        withSolrCore();
        when(plugin.validateBoostQuery(seInstance, "site1_pt", "periodo:periodo:NOW/HOUR"))
                .thenReturn(TurSEQueryValidation.invalid("undefined field: periodo:NOW"));
        TurSNSiteSearchRuleDto dto = rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_ROWS, "10"),
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, "periodo:periodo:NOW/HOUR"));

        assertThatThrownBy(() -> api.create(SITE_ID, dto))
                .isInstanceOf(TurValidationException.class)
                .hasMessageContaining("action 2")
                .hasMessageContaining("undefined field: periodo:NOW");
        verify(turSNSiteSearchRuleRepository, never()).save(any());
    }

    private void savesAsIs() {
        when(turSNSiteSearchRuleRepository.save(any(TurSNSiteSearchRule.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private TurSNSiteSearchRule existingRule() {
        TurSNSiteSearchRule rule = TurSNSiteSearchRule.builder().build();
        rule.setId("rule1");
        rule.setTurSNSite(site);
        when(turSNSiteSearchRuleRepository.findByTurSNSiteAndId(site, "rule1")).thenReturn(Optional.of(rule));
        return rule;
    }

    @Test
    void createWithValidBoostQueryIsSavedWithoutWarnings() {
        withSolrCore();
        savesAsIs();
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST)).thenReturn(TurSEQueryValidation.valid());

        TurSNSiteSearchRuleDto result = api.create(SITE_ID, rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, "  " + BOOST + "  ")));

        assertThat(result.getWarnings()).isNull();
        verify(turSNSiteSearchRuleRepository).save(any(TurSNSiteSearchRule.class));
    }

    @ParameterizedTest
    @EnumSource(value = TurSEQueryValidation.Status.class, names = { "UNAVAILABLE", "UNSUPPORTED" })
    void createWithUnverifiableBoostQueryIsSavedWithWarning(TurSEQueryValidation.Status status) {
        withSolrCore();
        savesAsIs();
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST))
                .thenReturn(new TurSEQueryValidation(status, "Solr is not reachable."));

        TurSNSiteSearchRuleDto result = api.create(SITE_ID, rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, BOOST)));

        assertThat(result.getWarnings()).singleElement().asString()
                .contains("action 1").contains("Solr is not reachable.");
        verify(turSNSiteSearchRuleRepository).save(any(TurSNSiteSearchRule.class));
    }

    @Test
    void createForSiteWithoutIndexIsSavedWithWarning() {
        savesAsIs();
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of());
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));

        TurSNSiteSearchRuleDto result = api.create(SITE_ID, rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, BOOST)));

        assertThat(result.getWarnings()).singleElement().asString().contains("no search engine index");
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void blankBoostQueryActionIsSavedWithoutValidation() {
        savesAsIs();

        TurSNSiteSearchRuleDto result = api.create(SITE_ID, rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, "  "),
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, null)));

        assertThat(result.getWarnings()).isNull();
        verifyNoInteractions(pluginFactory, turSEInstanceRepository, turSNSiteLocaleRepository);
    }

    @Test
    void otherActionTypesAreNotValidated() {
        savesAsIs();

        TurSNSiteSearchRuleDto result = api.create(SITE_ID, rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_SORT, "score desc")));

        assertThat(result.getWarnings()).isNull();
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void everyBoostQueryActionIsValidatedAndWarningsAreCollected() {
        withSolrCore();
        savesAsIs();
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST)).thenReturn(TurSEQueryValidation.valid());
        when(plugin.validateBoostQuery(seInstance, "site1_pt", "other:1"))
                .thenReturn(TurSEQueryValidation.unavailable("timed out"));

        TurSNSiteSearchRuleDto result = api.create(SITE_ID, rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, BOOST),
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, "other:1")));

        assertThat(result.getWarnings()).singleElement().asString().contains("action 2").contains("timed out");
    }

    @Test
    void updateRejectedBoostQueryFailsAndChangesNothing() {
        TurSNSiteSearchRule rule = existingRule();
        rule.setName("original");
        withSolrCore();
        when(plugin.validateBoostQuery(seInstance, "site1_pt", "bad:"))
                .thenReturn(TurSEQueryValidation.invalid("Cannot parse 'bad:'"));

        TurSNSiteSearchRuleDto dto = rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, "bad:"));

        assertThatThrownBy(() -> api.update(SITE_ID, "rule1", dto))
                .isInstanceOf(TurValidationException.class)
                .hasMessageContaining("action 1")
                .hasMessageContaining("Cannot parse 'bad:'");
        verify(turSNSiteSearchRuleRepository, never()).save(any());
        assertThat(rule.getName()).isEqualTo("original");
    }

    @Test
    void updateWithValidBoostQueryIsSavedWithoutWarnings() {
        existingRule();
        withSolrCore();
        savesAsIs();
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST)).thenReturn(TurSEQueryValidation.valid());

        TurSNSiteSearchRuleDto result = api.update(SITE_ID, "rule1", rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, BOOST)));

        assertThat(result.getWarnings()).isNull();
        verify(turSNSiteSearchRuleRepository).save(any(TurSNSiteSearchRule.class));
    }

    @ParameterizedTest
    @EnumSource(value = TurSEQueryValidation.Status.class, names = { "UNAVAILABLE", "UNSUPPORTED" })
    void updateWithUnverifiableBoostQueryIsSavedWithWarning(TurSEQueryValidation.Status status) {
        existingRule();
        withSolrCore();
        savesAsIs();
        when(plugin.validateBoostQuery(seInstance, "site1_pt", BOOST))
                .thenReturn(new TurSEQueryValidation(status, "Solr is not reachable."));

        TurSNSiteSearchRuleDto result = api.update(SITE_ID, "rule1", rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, BOOST)));

        assertThat(result.getWarnings()).singleElement().asString()
                .contains("action 1").contains("Solr is not reachable.");
        verify(turSNSiteSearchRuleRepository).save(any(TurSNSiteSearchRule.class));
    }

    @Test
    void updateForSiteWithoutIndexIsSavedWithWarning() {
        existingRule();
        savesAsIs();
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of());
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));

        TurSNSiteSearchRuleDto result = api.update(SITE_ID, "rule1", rulePayload(
                action(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY, BOOST)));

        assertThat(result.getWarnings()).singleElement().asString().contains("no search engine index");
        verifyNoInteractions(pluginFactory);
        verify(turSNSiteSearchRuleRepository).save(any(TurSNSiteSearchRule.class));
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
