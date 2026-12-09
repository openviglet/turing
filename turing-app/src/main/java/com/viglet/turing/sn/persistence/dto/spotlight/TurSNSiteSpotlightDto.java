package com.viglet.turing.sn.persistence.dto.spotlight;

import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlight;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class TurSNSiteSpotlightDto extends TurSNSiteSpotlight {

    /**
     * T1448 — whether search applies this spotlight: {@code false} when its site's
     * {@code spotlightWithResults} is off, so a spotlight saved there is shown nowhere.
     * Set by the API on every answer and never read from a request; {@code null} when
     * the site is unknown.
     */
    private Boolean appliedToSearch;
}
