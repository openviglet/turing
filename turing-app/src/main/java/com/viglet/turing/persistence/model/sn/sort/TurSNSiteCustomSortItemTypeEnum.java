package com.viglet.turing.persistence.model.sn.sort;

/**
 * What a custom sort level sorts by.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
public enum TurSNSiteCustomSortItemTypeEnum {
    /** {@code fieldName} is the name of a site field. */
    FIELD,
    /**
     * {@code fieldName} is a raw sort expression passed to the search engine as is
     * (Solr only), e.g. {@code query({!field f=periodo op=Contains v='NOW/HOUR'},0)}.
     */
    EXPRESSION
}
