"use client"
import { ROUTES } from "@/app/routes.const"
import { Form } from "@/components/ui/form"
import { StickyPageHeader } from "@/components/sticky-page-header"
import type {
    TurSNSiteSearchRule,
    TurSNSiteSearchRuleFieldOption,
} from "@/models/sn/sn-site-search-rule.model"
import type { TurSNSiteCustomSort } from "@/models/sn/sn-site-custom-sort.model"
import type { TurSNSiteLocale } from "@/models/sn/sn-site-locale.model"
import type { TurSNSiteFacetOrdering } from "@/models/sn/sn-site-facet-ordering.model"
import type { TurProfile } from "@/models/profile/profile.model"
import { TurSNSiteSearchRuleService } from "@/services/sn/sn.site.search.rule.service"
import { TurSNSiteCustomSortService } from "@/services/sn/sn.site.custom.sort.service"
import { TurSNSiteLocaleService } from "@/services/sn/sn.site.locale.service"
import { TurSNFacetedFieldService } from "@/services/sn/sn.faceted.field.service"
import { TurSNProfileFacetOrderingService } from "@/services/sn/sn.profile.facet.ordering.service"
import axios from "axios"
import React, { useEffect, useState } from "react"
import { IconDeviceFloppy, IconGavel, IconX } from "@tabler/icons-react"
import { GradientButton } from "@/components/ui/gradient-button"
import { DialogDelete } from "@/components/dialog.delete"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router-dom"
import { toast } from "@viglet/viglet-design-system"
import { SNSiteSearchRuleDetails } from "./sn.site.search.rule.details"
import { SNSiteSearchRuleConditions } from "./sn.site.search.rule.conditions"
import { SNSiteSearchRuleActions } from "./sn.site.search.rule.actions"

const turSNSiteSearchRuleService = new TurSNSiteSearchRuleService();
const turSNSiteCustomSortService = new TurSNSiteCustomSortService();
const turSNSiteLocaleService = new TurSNSiteLocaleService();
const turSNFacetedFieldService = new TurSNFacetedFieldService();
const turSNProfileFacetOrderingService = new TurSNProfileFacetOrderingService();

interface Props {
    snSiteId: string;
    value: TurSNSiteSearchRule;
    isNew: boolean;
    onDelete?: () => void;
    open?: boolean;
    setOpen?: React.Dispatch<React.SetStateAction<boolean>>;
}

export const SNSiteSearchRuleForm: React.FC<Props> = ({ snSiteId, value, isNew, onDelete, open, setOpen }) => {
    const { t } = useTranslation();
    const form = useForm<TurSNSiteSearchRule>({ defaultValues: value });
    const navigate = useNavigate();
    const urlBase = `${ROUTES.SN_INSTANCE}/${snSiteId}/search-rule`;
    const [fieldOptions, setFieldOptions] = useState<TurSNSiteSearchRuleFieldOption[]>([]);
    const [customSorts, setCustomSorts] = useState<TurSNSiteCustomSort[]>([]);
    const [siteLocales, setSiteLocales] = useState<TurSNSiteLocale[]>([]);
    const [facets, setFacets] = useState<TurSNSiteFacetOrdering[]>([]);
    const [profiles, setProfiles] = useState<TurProfile[]>([]);

    useEffect(() => {
        form.reset(value);
    }, [value]);

    useEffect(() => {
        turSNSiteSearchRuleService.getFieldOptions(snSiteId).then(setFieldOptions).catch(console.error);
        turSNSiteCustomSortService.query(snSiteId).then(setCustomSorts).catch(console.error);
        turSNSiteLocaleService.query(snSiteId).then(setSiteLocales).catch(console.error);
        turSNFacetedFieldService.query(snSiteId).then(setFacets).catch(console.error);
        turSNProfileFacetOrderingService.query(snSiteId).then(setProfiles).catch(console.error);
    }, [snSiteId]);

    async function onSubmit(data: TurSNSiteSearchRule) {
        const payload = { ...data, warnings: undefined };
        try {
            if (isNew) {
                const result = await turSNSiteSearchRuleService.create(snSiteId, payload);
                if (result) {
                    notifySaved(result, "sn.searchRule.saved");
                    navigate(urlBase);
                } else {
                    toast.error(t("sn.searchRule.notSaved"));
                }
            } else {
                const result = await turSNSiteSearchRuleService.update(snSiteId, payload);
                if (result) {
                    notifySaved(result, "sn.searchRule.updated");
                } else {
                    toast.error(t("sn.searchRule.notUpdated"));
                }
            }
        } catch (error) {
            console.error("Form submission error", error);
            // Validation errors (e.g. a boost query Solr rejected) come as ProblemDetail.
            const detail = axios.isAxiosError(error) && error.response?.status === 400
                ? (error.response.data as { detail?: string } | undefined)?.detail
                : undefined;
            toast.error(detail ?? t("forms.common.formSubmitFailed"));
        }
    }

    function notifySaved(result: TurSNSiteSearchRule, successKey: string) {
        if (result.warnings && result.warnings.length > 0) {
            toast.warning(t("sn.searchRule.savedWithWarnings"), {
                description: result.warnings.join("\n"),
            });
        } else {
            toast.success(t(successKey));
        }
    }

    return (
        <Form {...form}>
            <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-4 px-4 lg:px-6 pb-8">
                <StickyPageHeader>
                    <StickyPageHeader.Title
                        icon={IconGavel}
                        feature={t("sn.searchRule.title")}
                        description={t("sn.searchRule.description")}
                    />
                    <StickyPageHeader.Actions>
                        {onDelete && open !== undefined && setOpen && <DialogDelete feature={t("sn.searchRule.title")} name={value?.name || t("sn.searchRule.newSearchRule")} onDelete={onDelete} open={open} setOpen={setOpen} />}
                        <GradientButton type="submit" size="sm">
                            <IconDeviceFloppy className="size-4" />
                            {t("forms.formActions.saveChanges")}
                        </GradientButton>
                        <GradientButton type="button" variant="outline" size="sm" onClick={() => navigate(urlBase)}>
                            <IconX className="size-4" />
                            {t("forms.formActions.cancel")}
                        </GradientButton>
                    </StickyPageHeader.Actions>
                </StickyPageHeader>
                <SNSiteSearchRuleDetails form={form} />
                <SNSiteSearchRuleConditions
                    form={form}
                    fieldOptions={fieldOptions}
                    customSorts={customSorts}
                    siteLocales={siteLocales}
                />
                <SNSiteSearchRuleActions
                    snSiteId={snSiteId}
                    form={form}
                    fieldOptions={fieldOptions}
                    customSorts={customSorts}
                    facets={facets}
                    profiles={profiles}
                />
            </form>
        </Form>
    );
};
