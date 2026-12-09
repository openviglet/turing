package com.viglet.turing.sn.persistence.mapper.spotlight;

import com.viglet.turing.sn.persistence.dto.spotlight.TurSNSiteSpotlightDto;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlight;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;
import java.util.Set;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true))
public interface TurSNSiteSpotlightMapper {
    /** T1448 — {@code appliedToSearch} is the API's to set, from the site. */
    @Mapping(target = "appliedToSearch", ignore = true)
    TurSNSiteSpotlightDto toDto(TurSNSiteSpotlight entity);

    TurSNSiteSpotlight toEntity(TurSNSiteSpotlightDto dto);

    List<TurSNSiteSpotlightDto> toDtoList(List<TurSNSiteSpotlight> entities);

    Set<TurSNSiteSpotlightDto> toDtoSet(Set<TurSNSiteSpotlight> entities);
}