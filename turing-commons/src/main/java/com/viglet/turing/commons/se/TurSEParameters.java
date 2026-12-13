package com.viglet.turing.commons.se;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.viglet.turing.commons.sn.bean.TurSNFilterParams;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.bean.TurSNSitePostParamsBean;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
public class TurSEParameters implements Serializable {
    private String query;
    private TurSNFilterParams turSNFilterParams;
    private List<String> boostQueries;
    private List<String> fieldList;
    private Integer currentPage;
    private String sort;
    private Integer rows;
    private String group;
    private Integer autoCorrectionDisabled;
    private TurSNSitePostParamsBean turSNSitePostParamsBean;
    private Set<String> allowedFacets;
    private Set<String> addedFacets;
    private Set<String> removedFacets;
    /**
     * T1250 — facet fields the request leaves out ({@code exf} / {@code excludeFacets}):
     * no engine computes them and the response does not carry them.
     */
    private Set<String> excludedFacets;
    /**
     * T1103 — when not empty, the engine returns only the documents with these
     * ids, on top of every other filter. Set by Turing for semantic recall, never
     * read from a request, and kept apart from {@link #turSNFilterParams} so the
     * facet renderer never shows it as a selection.
     */
    private List<String> restrictIds;
    /**
     * T1133 — the partition of a shared site the request's API key is bound to,
     * or {@code null}. Like {@link #restrictIds}, set by Turing and never read
     * from a request; every engine adds it as a filter on top of the others.
     */
    private TurSEPartition partition;
    /**
     * T1176 — when {@code true} the query's words are ORed under a
     * minimum-should-match of half of them instead of all being required. Set by
     * Turing for the relaxed retry of a search that found nothing, never read
     * from a request.
     */
    private boolean relaxedMatch;
    /**
     * T1479 — the single-valued keyword field an engine that can collapses the
     * whole result set on, one result per value, the others returned with it;
     * {@code null} collapses nothing. Set by Turing for a site that folds by key,
     * never read from a request.
     */
    private String collapseField;

    public TurSEParameters(TurSNSearchParams turSNSearchParams) {
        this(turSNSearchParams, null);
    }

    public TurSEParameters(TurSNSearchParams turSNSearchParams,
                           TurSNSitePostParamsBean gTurSNSitePostParamsBean) {
        super();
        this.query = turSNSearchParams.getQ();
        this.turSNFilterParams = TurSNFilterParams.builder()
                .defaultValues(turSNSearchParams.getFq())
                .and(turSNSearchParams.getFqAnd()).or(turSNSearchParams.getFqOr())
                .operator(turSNSearchParams.getFqOp())
                .itemOperator(turSNSearchParams.getFqiOp()).build();
        this.currentPage = turSNSearchParams.getP();
        this.sort = turSNSearchParams.getSort();
        this.rows = turSNSearchParams.getRows();
        this.group = turSNSearchParams.getGroup();
        this.autoCorrectionDisabled = turSNSearchParams.getNfpr();
        this.fieldList = turSNSearchParams.getFl();
        this.excludedFacets = turSNSearchParams.getExf() == null ? null
                : turSNSearchParams.getExf().stream()
                        .filter(name -> name != null && !name.isBlank())
                        .map(String::trim)
                        .collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new));
        // T1410 — the request's preferences; a SET_BOOST_QUERY rule adds its own.
        this.boostQueries = turSNSearchParams.getPrefer() == null ? null
                : new java.util.ArrayList<>(turSNSearchParams.getPrefer());
        this.turSNSitePostParamsBean = gTurSNSitePostParamsBean;
        overrideFromPost(gTurSNSitePostParamsBean);
    }

    /** T1250 — whether the request leaves facet {@code field} out. */
    public boolean isFacetExcluded(String field) {
        return excludedFacets != null && field != null && excludedFacets.contains(field);
    }

    private void overrideFromPost(TurSNSitePostParamsBean postParamsBean) {
        if (postParamsBean == null) {
            return;
        }
        setSort(Optional.ofNullable(postParamsBean.getSort()).orElse(sort));
        setRows(Optional.ofNullable(postParamsBean.getRows()).orElse(rows));
        setGroup(Optional.ofNullable(postParamsBean.getGroup()).orElse(group));
        setCurrentPage(Optional.ofNullable(postParamsBean.getPage()).orElse(currentPage));
        setQuery(Optional.ofNullable(postParamsBean.getQuery()).orElse(query));
        setFieldList(Optional.ofNullable(postParamsBean.getFieldList()).orElse(fieldList));

        if (turSNFilterParams == null) {
            return;
        }
        turSNFilterParams.setDefaultValues(
                Optional.ofNullable(postParamsBean.getFq()).orElse(
                        turSNFilterParams.getDefaultValues()));
        turSNFilterParams.setAnd(Optional.ofNullable(postParamsBean.getFqAnd())
                .orElse(turSNFilterParams.getAnd()));
        turSNFilterParams.setOr(Optional.ofNullable(postParamsBean.getFqOr())
                .orElse(turSNFilterParams.getOr()));
        turSNFilterParams.setOperator(
                Optional.ofNullable(postParamsBean.getFqOperator())
                        .orElse(turSNFilterParams.getOperator()));
    }
}
