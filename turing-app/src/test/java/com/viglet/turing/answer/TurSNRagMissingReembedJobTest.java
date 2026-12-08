package com.viglet.turing.answer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.tenant.TurTenantScheduledFanOut;

/**
 * T1434 — the scheduled re-embed does nothing until it is turned on, and then
 * re-embeds each GenAI site's locales, a failing site not stopping the pass.
 */
class TurSNRagMissingReembedJobTest {

    private TurSNRagMissingService missingService;
    private TurSNSiteRepository siteRepository;
    private TurSNSiteLocaleRepository siteLocaleRepository;
    private TurTenantScheduledFanOut tenantFanOut;

    @BeforeEach
    void setUp() {
        missingService = mock(TurSNRagMissingService.class);
        siteRepository = mock(TurSNSiteRepository.class);
        siteLocaleRepository = mock(TurSNSiteLocaleRepository.class);
        tenantFanOut = mock(TurTenantScheduledFanOut.class);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return null;
        }).when(tenantFanOut).forEachActiveTenant(any());
    }

    private TurSNRagMissingReembedJob job(boolean enabled) {
        return new TurSNRagMissingReembedJob(missingService, siteRepository, siteLocaleRepository, tenantFanOut,
                mock(PlatformTransactionManager.class), enabled);
    }

    private TurSNSite site(String id, boolean genAi) {
        TurSNSite site = new TurSNSite();
        site.setId(id);
        site.setName(id);
        if (genAi) {
            site.setTurSNSiteGenAi(new TurSNSiteGenAi());
        }
        when(siteRepository.findById(id)).thenReturn(Optional.of(site));
        return site;
    }

    @Test
    void doesNothingWhenOff() {
        job(false).run();

        verifyNoInteractions(tenantFanOut, siteRepository, missingService);
    }

    @Test
    void reembedsEveryLocaleOfEachGenAiSiteWhenOn() {
        TurSNSite chat = site("chat", true);
        TurSNSite plain = site("plain", false);
        TurSNSite broken = site("broken", true);
        when(siteRepository.findAll()).thenReturn(List.of(broken, chat, plain));
        TurSNSiteLocale en = new TurSNSiteLocale();
        TurSNSiteLocale pt = new TurSNSiteLocale();
        when(siteLocaleRepository.findByTurSNSite(chat)).thenReturn(List.of(en, pt));
        when(siteLocaleRepository.findByTurSNSite(broken)).thenThrow(new IllegalStateException("engine down"));
        when(missingService.reembed(any(), any()))
                .thenReturn(new TurSNRagMissingService.Result("en-US", 10, 2, 0, 2, null));

        job(true).run();

        verify(missingService).reembed(chat, en);
        verify(missingService).reembed(chat, pt);
        verify(missingService, times(2)).reembed(any(), any());
        verify(siteLocaleRepository, never()).findByTurSNSite(plain);
    }
}
