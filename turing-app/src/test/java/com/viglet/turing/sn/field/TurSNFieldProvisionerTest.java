package com.viglet.turing.sn.field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.client.sn.job.TurSNJobAttributeSpec;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.persistence.model.TurSEInstance;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteField;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtFacetRepository;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldRepository;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;

@ExtendWith(MockitoExtension.class)
class TurSNFieldProvisionerTest {

    private final com.viglet.turing.searchengine.InMemorySNSiteSEInstances seInstances =
            new com.viglet.turing.searchengine.InMemorySNSiteSEInstances();

    @Mock
    private TurSNSiteFieldRepository turSNSiteFieldRepository;
    @Mock
    private TurSNSiteFieldExtRepository turSNSiteFieldExtRepository;
    @Mock
    private TurSNSiteFieldExtFacetRepository turSNSiteFieldExtFacetRepository;
    @Mock
    private com.viglet.turing.sn.persistence.repository.field.TurSNSiteCustomFacetRepository
            turSNSiteCustomFacetRepository;
    @Mock
    private TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    @Mock
    private TurSEInstanceRepository turSEInstanceRepository;
    @Mock
    private TurSearchEnginePluginFactory pluginFactory;
    @InjectMocks
    private TurSNFieldProvisioner provisioner;

    private TurSNSite site() {
        TurSEInstance seInstance = new TurSEInstance();
        seInstance.setId("se1");
        TurSNSite site = new TurSNSite();
        site.setName("site1");
        seInstances.attach(site, seInstance);
        return site;
    }

    @Test
    void ensureFieldCreatesSchemaAndSearchEngineFieldWhenAbsent() {
        TurSNSite site = site();
        TurSNSiteLocale locale = new TurSNSiteLocale();
        locale.setCore("core_en");
        locale.setTurSNSite(site);

        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder()
                .name("customField")
                .type(TurSEFieldType.STRING)
                .description("Custom")
                .multiValued(false)
                .mandatory(true)
                .facet(true)
                .facetName(Map.of("default", "Custom", "pt_BR", "Personalizado"))
                .build();

        TurSEInstance seInstance = new TurSEInstance();
        seInstance.setId("se1");
        TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);

        when(turSNSiteFieldExtRepository.existsByTurSNSiteAndName(site, "customField")).thenReturn(false);
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(locale));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));
        when(turSNSiteFieldRepository.save(any(TurSNSiteField.class))).thenAnswer(inv -> {
            TurSNSiteField f = inv.getArgument(0);
            f.setId("f1");
            return f;
        });
        when(turSNSiteFieldExtRepository.save(any(TurSNSiteFieldExt.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(pluginFactory.getPluginForSeInstance(com.viglet.turing.sn.api.TurSNSites.seInstanceIdOf(site))).thenReturn(plugin);
        when(plugin.fieldExists(seInstance, "core_en", "customField")).thenReturn(false);

        boolean created = provisioner.ensureField(site, spec);

        assertTrue(created);
        verify(turSNSiteFieldRepository).save(any(TurSNSiteField.class));
        ArgumentCaptor<TurSNSiteFieldExt> extCaptor = ArgumentCaptor.forClass(TurSNSiteFieldExt.class);
        verify(turSNSiteFieldExtRepository).save(extCaptor.capture());
        TurSNSiteFieldExt ext = extCaptor.getValue();
        // facet + mandatory→required carried from the spec; default facet label kept.
        assertEquals(1, ext.getFacet());
        assertEquals(1, ext.getRequired());
        assertEquals("Custom", ext.getFacetName());
        verify(turSNSiteFieldExtFacetRepository).saveAll(any());
        verify(plugin).addOrUpdateField(seInstance, "core_en",
                "customField", TurSEFieldType.STRING, true, false, true);
    }

    /**
     * T1241 — a migration deletes the ext's facet-locale and custom-facet rows
     * before the ext, so rows its collections never held cannot outlive it.
     */
    @Test
    void recreateFieldDeletesTheFacetRowsBeforeTheExt() {
        TurSNSite site = site();
        site.setTurSEInstanceId(null);
        TurSNSiteFieldExt ext = TurSNSiteFieldExt.builder().name("author").type(TurSEFieldType.STRING).build();
        var facet = new com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet();
        java.util.Set<com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet> facets =
                java.util.Set.of(facet);
        List<com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet> customFacets = List.of();
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder()
                .name("author").type(TurSEFieldType.STRING).multiValued(true).build();

        when(turSNSiteFieldExtRepository.findByTurSNSite(any(), org.mockito.ArgumentMatchers.eq(site)))
                .thenReturn(List.of(ext));
        when(turSNSiteFieldExtFacetRepository.findByTurSNSiteFieldExt(ext)).thenReturn(facets);
        when(turSNSiteCustomFacetRepository.findByFieldExtWithDetails(ext)).thenReturn(customFacets);
        when(turSNSiteFieldRepository.findByTurSNSite(site)).thenReturn(List.of());
        when(turSNSiteFieldExtRepository.existsByTurSNSiteAndName(site, "author")).thenReturn(false);
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of());

        assertTrue(provisioner.recreateField(site, spec));

        var order = org.mockito.Mockito.inOrder(turSNSiteFieldExtFacetRepository, turSNSiteCustomFacetRepository,
                turSNSiteFieldExtRepository);
        order.verify(turSNSiteFieldExtFacetRepository).deleteAll(facets);
        order.verify(turSNSiteCustomFacetRepository).deleteAll(customFacets);
        order.verify(turSNSiteFieldExtRepository).delete(ext);
    }

    @Test
    void ensureFieldIsNoOpWhenFieldAlreadyDeclared() {
        TurSNSite site = site();
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder()
                .name("existing").type(TurSEFieldType.STRING).build();

        when(turSNSiteFieldExtRepository.existsByTurSNSiteAndName(site, "existing")).thenReturn(true);

        boolean created = provisioner.ensureField(site, spec);

        assertFalse(created);
        verify(turSNSiteFieldRepository, never()).save(any());
        verify(turSNSiteFieldExtRepository, never()).save(any());
        verify(turSNSiteLocaleRepository, never()).findByTurSNSite(any());
    }

    /** T1296 — a field once faceted is turned off, then relabelled, in place. */
    @Test
    void convergeFieldTurnsTheFacetOffAndRelabelsIt() {
        TurSNSite site = site();
        TurSNSiteFieldExt ext = TurSNSiteFieldExt.builder().name("evento_inicio").facet(1).required(0)
                .description("Start").facetName("When").build();
        com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet ptBr =
                new com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet();
        ptBr.setLocale(java.util.Locale.of("pt", "BR"));
        ptBr.setLabel("Quando");
        ptBr.setTurSNSiteFieldExt(ext);
        ext.getFacetLocales().add(ptBr);
        when(turSNSiteFieldExtRepository.findByTurSNSiteAndName(site, "evento_inicio")).thenReturn(List.of(ext));
        when(turSNSiteFieldExtFacetRepository.findByTurSNSiteFieldExt(ext))
                .thenAnswer(inv -> new java.util.HashSet<>(ext.getFacetLocales()));

        TurSNJobAttributeSpec off = TurSNJobAttributeSpec.builder().name("evento_inicio")
                .type(TurSEFieldType.DATE).facet(false).facetName(Map.of("pt_BR", "Quando")).build();
        assertEquals(List.of("facet"), provisioner.fieldDifferences(site, off));
        assertTrue(provisioner.convergeField(site, off));
        assertEquals(0, ext.getFacet());
        assertEquals("Start", ext.getDescription(), "a description the spec leaves out is kept");
        assertEquals("When", ext.getFacetName(), "a default label the spec leaves out is kept");

        TurSNJobAttributeSpec relabelled = TurSNJobAttributeSpec.builder().name("evento_inicio")
                .type(TurSEFieldType.DATE).facet(false).description("Event start")
                .facetName(Map.of("pt_BR", "Data", "default", "Date")).build();
        assertEquals(List.of("description", "facetName", "facetLocales"),
                provisioner.fieldDifferences(site, relabelled));
        assertTrue(provisioner.convergeField(site, relabelled));
        assertEquals("Event start", ext.getDescription());
        assertEquals("Date", ext.getFacetName());
        verify(turSNSiteFieldExtFacetRepository).deleteAll(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet>> saved =
                ArgumentCaptor.forClass(java.util.Collection.class);
        verify(turSNSiteFieldExtFacetRepository, org.mockito.Mockito.atLeastOnce()).saveAll(saved.capture());
        assertEquals("Data", saved.getValue().iterator().next().getLabel());
        assertEquals(List.of("Data"), ext.getFacetLocales().stream().map(
                com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet::getLabel).toList());
    }

    private static com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet label(
            TurSNSiteFieldExt ext, java.util.Locale locale, String text) {
        var row = new com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet();
        row.setLocale(locale);
        row.setLabel(text);
        row.setTurSNSiteFieldExt(ext);
        ext.getFacetLocales().add(row);
        return row;
    }

    private java.util.Map<String, String> labelsOf(TurSNSiteFieldExt ext) {
        java.util.Map<String, String> labels = new java.util.TreeMap<>();
        ext.getFacetLocales().forEach(row -> labels.put(row.getLocale().toString(), row.getLabel()));
        return labels;
    }

    /** T1469 — a field provisioned before its connector carried labels gains them all. */
    @Test
    void fillFacetLabelsGivesAnUnlabelledFieldTheDeclaredLabels() {
        TurSNSite site = site();
        TurSNSiteFieldExt ext = TurSNSiteFieldExt.builder().name("advisors").facet(1).required(0).build();
        when(turSNSiteFieldExtRepository.findByTurSNSiteAndName(site, "advisors")).thenReturn(List.of(ext));
        when(turSNSiteFieldExtFacetRepository.findByTurSNSiteFieldExt(ext))
                .thenAnswer(inv -> new java.util.HashSet<>(ext.getFacetLocales()));
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder().name("advisors").type(TurSEFieldType.STRING)
                .facetName(Map.of("default", "Advisors", "pt_BR", "Orientadores", "en_US", "Advisors")).build();

        assertEquals(List.of("facetName", "facetLocale:en_US", "facetLocale:pt_BR"),
                provisioner.missingFacetLabels(site, spec));
        assertTrue(provisioner.fillFacetLabels(site, spec));

        assertEquals("Advisors", ext.getFacetName());
        assertEquals(Map.of("en_US", "Advisors", "pt_BR", "Orientadores"), labelsOf(ext));
        assertEquals(1, ext.getFacet(), "nothing but labels moves");
        assertEquals(List.of(), provisioner.missingFacetLabels(site, spec));
        assertFalse(provisioner.fillFacetLabels(site, spec), "a re-post is a no-op");
    }

    /** T1469 — an operator's label stays, and only the locale nobody labelled is added. */
    @Test
    void fillFacetLabelsKeepsAnOperatorsLabelAndAddsOnlyTheMissingLocale() {
        TurSNSite site = site();
        TurSNSiteFieldExt ext = TurSNSiteFieldExt.builder().name("community").facet(1).required(1)
                .description("Kept").facetName("Grupo").build();
        label(ext, java.util.Locale.of("pt", "BR"), "Comunidade escolar");
        label(ext, java.util.Locale.of("es"), "Comunidad");
        when(turSNSiteFieldExtRepository.findByTurSNSiteAndName(site, "community")).thenReturn(List.of(ext));
        when(turSNSiteFieldExtFacetRepository.findByTurSNSiteFieldExt(ext))
                .thenAnswer(inv -> new java.util.HashSet<>(ext.getFacetLocales()));
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder().name("community").type(TurSEFieldType.STRING)
                .facet(false).description("Changed")
                .facetName(Map.of("default", "Community", "pt-BR", "Comunidade", "en_US", "Community")).build();

        assertEquals(List.of("facetLocale:en_US"), provisioner.missingFacetLabels(site, spec));
        assertTrue(provisioner.fillFacetLabels(site, spec));

        assertEquals("Grupo", ext.getFacetName());
        assertEquals(Map.of("en_US", "Community", "es", "Comunidad", "pt_BR", "Comunidade escolar"),
                labelsOf(ext));
        assertEquals(1, ext.getFacet());
        assertEquals(1, ext.getRequired());
        assertEquals("Kept", ext.getDescription());
        verify(turSNSiteFieldExtFacetRepository, never()).deleteAll(any());
        verify(turSNSiteFieldExtRepository, never()).save(any());
    }

    /** T1469 — a blank label row counts as no label and is filled in place. */
    @Test
    void fillFacetLabelsFillsABlankLabelRowInPlace() {
        TurSNSite site = site();
        TurSNSiteFieldExt ext = TurSNSiteFieldExt.builder().name("area").facetName(" ").build();
        var blank = label(ext, java.util.Locale.of("pt", "BR"), "");
        when(turSNSiteFieldExtRepository.findByTurSNSiteAndName(site, "area")).thenReturn(List.of(ext));
        when(turSNSiteFieldExtFacetRepository.findByTurSNSiteFieldExt(ext))
                .thenAnswer(inv -> new java.util.HashSet<>(ext.getFacetLocales()));
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder().name("area").type(TurSEFieldType.STRING)
                .facetName(Map.of("default", "Area", "pt_BR", "Área", "en_US", " ")).build();

        assertTrue(provisioner.fillFacetLabels(site, spec));

        assertEquals("Area", ext.getFacetName());
        assertEquals("Área", blank.getLabel());
        assertEquals(Map.of("pt_BR", "Área"), labelsOf(ext), "a declared blank label fills nothing");
    }

    /** T1475 — on a site that opts in, an import fills the labels an existing field lacks. */
    @Test
    void ensureImportedFieldFillsTheMissingLabelsOfAnExistingFieldWhenTheSiteOptsIn() {
        TurSNSite site = site();
        site.setFillFacetLabelsOnImport(1);
        TurSNSiteFieldExt ext = TurSNSiteFieldExt.builder().name("advisors").facetName("Advisors").build();
        when(turSNSiteFieldExtRepository.existsByTurSNSiteAndName(site, "advisors")).thenReturn(true);
        when(turSNSiteFieldExtRepository.findByTurSNSiteAndName(site, "advisors")).thenReturn(List.of(ext));
        when(turSNSiteFieldExtFacetRepository.findByTurSNSiteFieldExt(ext))
                .thenAnswer(inv -> new java.util.HashSet<>(ext.getFacetLocales()));
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder().name("advisors").type(TurSEFieldType.STRING)
                .facetName(Map.of("default", "Advisors", "pt_BR", "Orientação")).build();

        assertFalse(provisioner.ensureImportedField(site, spec), "the field already existed");

        assertEquals(Map.of("pt_BR", "Orientação"), labelsOf(ext));
        assertEquals("Advisors", ext.getFacetName());
    }

    /** T1475 — off by default: an emptied label stays empty, and no label is even read. */
    @Test
    void ensureImportedFieldLeavesAnExistingFieldAloneByDefault() {
        TurSNSite site = site();
        when(turSNSiteFieldExtRepository.existsByTurSNSiteAndName(site, "advisors")).thenReturn(true);
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder().name("advisors").type(TurSEFieldType.STRING)
                .facetName(Map.of("pt_BR", "Orientação")).build();

        assertFalse(provisioner.ensureImportedField(site, spec));

        verify(turSNSiteFieldExtRepository, never()).findByTurSNSiteAndName(any(), any());
        verify(turSNSiteFieldExtFacetRepository, never()).saveAll(any());
    }

    /** T1475 — a spec without labels reads nothing more than ensureField, even opted in. */
    @Test
    void ensureImportedFieldSkipsASpecWithoutLabels() {
        TurSNSite site = site();
        site.setFillFacetLabelsOnImport(1);
        when(turSNSiteFieldExtRepository.existsByTurSNSiteAndName(site, "title")).thenReturn(true);
        TurSNJobAttributeSpec spec = TurSNJobAttributeSpec.builder().name("title").type(TurSEFieldType.TEXT).build();

        assertFalse(provisioner.ensureImportedField(site, spec));

        verify(turSNSiteFieldExtRepository, never()).findByTurSNSiteAndName(any(), any());
    }

    /** T1296 — a field that already matches changes nothing and is saved by nobody. */
    @Test
    void convergeFieldLeavesAMatchingFieldAlone() {
        TurSNSite site = site();
        TurSNSiteFieldExt ext = TurSNSiteFieldExt.builder().name("area").facet(1).required(1).build();
        when(turSNSiteFieldExtRepository.findByTurSNSiteAndName(site, "area")).thenReturn(List.of(ext));

        TurSNJobAttributeSpec same = TurSNJobAttributeSpec.builder().name("area").type(TurSEFieldType.STRING)
                .facet(true).mandatory(true).build();

        assertEquals(List.of(), provisioner.fieldDifferences(site, same));
        assertFalse(provisioner.convergeField(site, same));
        verify(turSNSiteFieldExtRepository, never()).save(any());
    }
}
