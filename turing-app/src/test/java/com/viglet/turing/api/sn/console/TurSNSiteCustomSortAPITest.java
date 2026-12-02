package com.viglet.turing.api.sn.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import com.sun.net.httpserver.HttpServer;
import com.viglet.turing.api.exception.TurValidationException;
import com.viglet.turing.api.sn.console.TurSNSiteCustomSortAPI.TurSNSiteCustomSortDto;
import com.viglet.turing.api.sn.console.TurSNSiteCustomSortAPI.TurSNSiteCustomSortItemDto;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.persistence.model.se.TurSEInstance;
import com.viglet.turing.persistence.model.sn.TurSNSite;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteFieldExt;
import com.viglet.turing.persistence.model.sn.locale.TurSNSiteLocale;
import com.viglet.turing.persistence.model.sn.sort.TurSNSiteCustomSort;
import com.viglet.turing.persistence.model.sn.sort.TurSNSiteCustomSortItem;
import com.viglet.turing.persistence.model.sn.sort.TurSNSiteCustomSortItemTypeEnum;
import com.viglet.turing.persistence.model.sn.sort.TurSNSiteCustomSortOrderEnum;
import com.viglet.turing.persistence.repository.se.TurSEInstanceRepository;
import com.viglet.turing.persistence.repository.sn.TurSNSiteRepository;
import com.viglet.turing.persistence.repository.sn.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.persistence.repository.sn.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.persistence.repository.sn.sort.TurSNSiteCustomSortRepository;
import com.viglet.turing.plugins.se.TurSEQueryValidation;
import com.viglet.turing.plugins.se.TurSearchEnginePlugin;
import com.viglet.turing.plugins.se.TurSearchEnginePluginFactory;
import com.viglet.turing.sn.TurSNSiteQueryValidationService;
import com.viglet.turing.solr.TurSolrUtils;

/**
 * Unit tests for {@link TurSNSiteCustomSortAPI} — sort expression levels.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
@ExtendWith(MockitoExtension.class)
class TurSNSiteCustomSortAPITest {

    private static final String SITE_ID = "site1";
    private static final String EXPRESSION = "query({!field f=periodo op=Contains v='NOW/HOUR'},0)";

    @Mock
    private TurSNSiteRepository turSNSiteRepository;
    @Mock
    private TurSNSiteCustomSortRepository turSNSiteCustomSortRepository;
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

    private TurSNSiteCustomSortAPI api;
    private TurSNSite site;
    private TurSEInstance seInstance;

    @BeforeEach
    void setUp() {
        api = new TurSNSiteCustomSortAPI(turSNSiteRepository, turSNSiteCustomSortRepository,
                turSNSiteFieldExtRepository, new TurSNSiteQueryValidationService(turSNSiteLocaleRepository,
                        turSEInstanceRepository, pluginFactory));
        seInstance = new TurSEInstance();
        seInstance.setId("se1");
        site = new TurSNSite();
        site.setId(SITE_ID);
        site.setTurSEInstance(seInstance);
        when(turSNSiteRepository.findById(SITE_ID)).thenReturn(Optional.of(site));
        lenient().when(turSNSiteFieldExtRepository.findByTurSNSite(any(Sort.class), any(TurSNSite.class)))
                .thenReturn(List.of());
    }

    private void withSolrCore() {
        TurSNSiteLocale locale = new TurSNSiteLocale();
        locale.setCore("site1_pt");
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of(locale));
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));
        when(pluginFactory.getPluginForSite(site)).thenReturn(plugin);
    }

    private void savesAsIs() {
        when(turSNSiteCustomSortRepository.save(any(TurSNSiteCustomSort.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static TurSNSiteCustomSortItemDto item(TurSNSiteCustomSortItemTypeEnum type, String value,
            TurSNSiteCustomSortOrderEnum order, int position) {
        TurSNSiteCustomSortItemDto item = new TurSNSiteCustomSortItemDto();
        item.setItemType(type);
        item.setFieldName(value);
        item.setSortOrder(order);
        item.setPosition(position);
        return item;
    }

    private static TurSNSiteCustomSortDto payload(TurSNSiteCustomSortItemDto... items) {
        TurSNSiteCustomSortDto dto = new TurSNSiteCustomSortDto();
        dto.setName("abertos-primeiro");
        dto.setItems(List.of(items));
        return dto;
    }

    @Test
    void validExpressionIsSavedWithItsType() {
        withSolrCore();
        savesAsIs();
        when(plugin.validateSort(seInstance, "site1_pt", EXPRESSION + " asc"))
                .thenReturn(TurSEQueryValidation.valid());

        TurSNSiteCustomSortDto result = api.create(SITE_ID, payload(
                item(TurSNSiteCustomSortItemTypeEnum.EXPRESSION, "  " + EXPRESSION + "  ",
                        TurSNSiteCustomSortOrderEnum.DESC, 0),
                item(null, "score", TurSNSiteCustomSortOrderEnum.DESC, 1)));

        assertThat(result.getWarnings()).isNull();
        assertThat(result.getItems()).extracting(TurSNSiteCustomSortItemDto::getItemType)
                .containsExactly(TurSNSiteCustomSortItemTypeEnum.EXPRESSION, TurSNSiteCustomSortItemTypeEnum.FIELD);
        assertThat(result.getItems().getFirst().getFieldName()).isEqualTo(EXPRESSION);

        ArgumentCaptor<TurSNSiteCustomSort> saved = ArgumentCaptor.forClass(TurSNSiteCustomSort.class);
        verify(turSNSiteCustomSortRepository).save(saved.capture());
        assertThat(saved.getValue().getItems()).extracting(TurSNSiteCustomSortItem::getItemType)
                .containsExactlyInAnyOrder(TurSNSiteCustomSortItemTypeEnum.EXPRESSION,
                        TurSNSiteCustomSortItemTypeEnum.FIELD);
    }

    @Test
    void expressionRejectedBySolrFailsWithItsMessage() {
        withSolrCore();
        when(plugin.validateSort(seInstance, "site1_pt", "query(bad asc"))
                .thenReturn(TurSEQueryValidation.invalid("Can't determine a Sort Order"));

        TurSNSiteCustomSortDto dto = payload(
                item(TurSNSiteCustomSortItemTypeEnum.EXPRESSION, "query(bad", TurSNSiteCustomSortOrderEnum.ASC, 0));

        assertThatThrownBy(() -> api.create(SITE_ID, dto))
                .isInstanceOf(TurValidationException.class)
                .hasMessageContaining("level 1")
                .hasMessageContaining("Can't determine a Sort Order");
        verify(turSNSiteCustomSortRepository, never()).save(any());
    }

    @Test
    void expressionIsSavedWithWarningWhenSolrIsUnavailable() {
        withSolrCore();
        savesAsIs();
        when(plugin.validateSort(seInstance, "site1_pt", EXPRESSION + " asc"))
                .thenReturn(TurSEQueryValidation.unavailable("Solr is not reachable."));

        TurSNSiteCustomSortDto result = api.create(SITE_ID, payload(
                item(TurSNSiteCustomSortItemTypeEnum.EXPRESSION, EXPRESSION, TurSNSiteCustomSortOrderEnum.DESC, 0)));

        assertThat(result.getWarnings()).singleElement().asString()
                .contains("level 1").contains("Solr is not reachable.");
        verify(turSNSiteCustomSortRepository).save(any(TurSNSiteCustomSort.class));
    }

    /**
     * End to end with the real Solr validation: a Solr that accepts the connection
     * but never answers must not hold the save past the validation timeout.
     */
    @Test
    void expressionIsSavedWithWarningWhenSolrDoesNotAnswerInTime() throws IOException {
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newCachedThreadPool();
        HttpServer hangingSolr = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        hangingSolr.setExecutor(executor);
        hangingSolr.createContext("/solr/site1_pt/select", exchange -> {
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        hangingSolr.start();
        try {
            seInstance.setEndpointUrl("http://127.0.0.1:" + hangingSolr.getAddress().getPort());
            withSolrCore();
            savesAsIs();
            when(plugin.validateSort(any(TurSEInstance.class), any(String.class), any(String.class)))
                    .thenAnswer(invocation -> TurSolrUtils.validateSort(invocation.getArgument(0),
                            invocation.getArgument(1), invocation.getArgument(2)));

            long start = System.nanoTime();
            TurSNSiteCustomSortDto result = api.create(SITE_ID, payload(
                    item(TurSNSiteCustomSortItemTypeEnum.EXPRESSION, EXPRESSION,
                            TurSNSiteCustomSortOrderEnum.DESC, 0)));
            Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

            assertThat(elapsed).isLessThan(TurSolrUtils.VALIDATION_TIMEOUT.plusSeconds(3));
            assertThat(result.getWarnings()).singleElement().asString()
                    .contains("level 1").contains("did not respond");
            verify(turSNSiteCustomSortRepository).save(any(TurSNSiteCustomSort.class));
        } finally {
            release.countDown();
            hangingSolr.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void expressionIsSavedWithWarningWhenSiteHasNoIndex() {
        savesAsIs();
        when(turSNSiteLocaleRepository.findByTurSNSite(site)).thenReturn(List.of());
        when(turSEInstanceRepository.findById("se1")).thenReturn(Optional.of(seInstance));

        TurSNSiteCustomSortDto result = api.create(SITE_ID, payload(
                item(TurSNSiteCustomSortItemTypeEnum.EXPRESSION, EXPRESSION, TurSNSiteCustomSortOrderEnum.DESC, 0)));

        assertThat(result.getWarnings()).singleElement().asString().contains("no search engine index");
        verifyNoInteractions(pluginFactory);
    }

    @Test
    void blankExpressionIsRejected() {
        TurSNSiteCustomSortDto dto = payload(
                item(TurSNSiteCustomSortItemTypeEnum.EXPRESSION, "  ", TurSNSiteCustomSortOrderEnum.ASC, 0));

        assertThatThrownBy(() -> api.create(SITE_ID, dto))
                .isInstanceOf(TurValidationException.class)
                .hasMessageContaining("no expression");
    }

    @Test
    void fieldLevelOnDateRangeFieldIsRejected() {
        TurSNSiteFieldExt periodo = new TurSNSiteFieldExt();
        periodo.setName("periodo");
        periodo.setType(TurSEFieldType.DATE_RANGE);
        when(turSNSiteFieldExtRepository.findByTurSNSite(any(Sort.class), any(TurSNSite.class)))
                .thenReturn(List.of(periodo));

        TurSNSiteCustomSortDto dto = payload(
                item(TurSNSiteCustomSortItemTypeEnum.FIELD, "periodo", TurSNSiteCustomSortOrderEnum.ASC, 0));

        assertThatThrownBy(() -> api.create(SITE_ID, dto)).isInstanceOf(TurValidationException.class);
    }

    @Test
    void fieldOptionsExcludeDateRangeFields() {
        TurSNSiteFieldExt periodo = new TurSNSiteFieldExt();
        periodo.setId("1");
        periodo.setName("periodo");
        periodo.setType(TurSEFieldType.DATE_RANGE);
        TurSNSiteFieldExt title = new TurSNSiteFieldExt();
        title.setId("2");
        title.setName("title");
        title.setType(TurSEFieldType.TEXT);
        when(turSNSiteFieldExtRepository.findByTurSNSite(any(Sort.class), any(TurSNSite.class)))
                .thenReturn(List.of(periodo, title));

        assertThat(api.getFieldOptions(SITE_ID))
                .extracting(TurSNSiteCustomSortAPI.TurSNSiteCustomSortFieldOptionDto::getName)
                .containsExactly("title");
    }
}
