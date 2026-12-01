package com.viglet.turing.sn.persistence.model.metric;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** T1388 — an origin is anonymous input, so only a short slug is stored. */
class TurSNSearchOriginTest {

    @Test
    void keepsAShortSlugLowerCased() {
        assertThat(TurSNSearchOrigin.clean(" 404 ")).isEqualTo("404");
        assertThat(TurSNSearchOrigin.clean("Not-Found_Page")).isEqualTo("not-found_page");
        assertThat(TurSNSearchOrigin.clean("a".repeat(64))).hasSize(64);
    }

    @Test
    void refusesWhatIsNotASlug() {
        assertThat(TurSNSearchOrigin.clean(null)).isNull();
        assertThat(TurSNSearchOrigin.clean("")).isNull();
        assertThat(TurSNSearchOrigin.clean("-404")).isNull();
        assertThat(TurSNSearchOrigin.clean("404 page")).isNull();
        assertThat(TurSNSearchOrigin.clean("<script>")).isNull();
        assertThat(TurSNSearchOrigin.clean("a".repeat(65))).isNull();
    }
}
