"use client"
import { ROUTES } from "@/app/routes.const"
import { BadgeFieldType } from "@/components/badge-field-type"
import {
  Form,
  FormControl,
  FormDescription,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/components/ui/form"
import { BentoFormHero } from "@/components/bento"
import { SNFormSection } from "@/components/sn/sn-form-section"
import { FormItemTwoColumns } from "@/components/ui/form-item-two-columns"
import { GradientSwitch } from "@/components/ui/gradient-switch"
import {
  Input
} from "@/components/ui/input"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue
} from "@/components/ui/select"
import { Skeleton } from "@/components/ui/skeleton"
import { SmartDescription } from "@/components/ui/smart-description"
import { useGlobalDecimalSeparator } from "@/hooks/use-global-decimal-separator"
import type { TurSNFieldType } from "@/models/sn/sn-field-type.model"
import type { TurSNSiteField } from "@/models/sn/sn-site-field.model"
import { TurSNFieldService } from "@/services/sn/sn.field.service"
import { TurSNFieldTypeService } from "@/services/sn/sn.field.type.service"
import { IconAlignBoxCenterStretch, IconSettings } from "@tabler/icons-react"
import { DialogDelete } from "@/components/dialog.delete"
import axios from "axios"
import { useEffect, useMemo, useState } from "react"
import {
  useForm
} from "react-hook-form"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router-dom"
import { toast } from "@viglet/viglet-design-system"
const turSNFieldService = new TurSNFieldService();
const turSNFieldTypeService = new TurSNFieldTypeService();
interface Props {
  snSiteId: string;
  snField: TurSNSiteField;
  isNew: boolean;
  onDelete?: () => void;
  open?: boolean;
  setOpen?: React.Dispatch<React.SetStateAction<boolean>>;
  /**
   * Base SN instance route the field list lives under. Defaults to
   * `ROUTES.BENTO_SN_INSTANCE`, so save/cancel navigate back inside the shell.
   */
  baseRoute?: string;
}

export const SNSiteFieldForm: React.FC<Props> = ({ snSiteId, snField, isNew, onDelete, open, setOpen, baseRoute = ROUTES.BENTO_SN_INSTANCE }) => {
  const { t } = useTranslation();
  const normalizedField = useMemo(() => ({
    ...snField,
    name: snField.name ?? "",
    description: snField.description ?? "",
    defaultValue: snField.defaultValue ?? "",
    facetName: snField.facetName ?? "",
    multiValued: snField.multiValued ?? 0,
    hl: snField.hl ?? 0,
    mlt: snField.mlt ?? 0,
    enabled: snField.enabled ?? 0,
    required: snField.required ?? 0,
    facet: snField.facet ?? 0,
    secondaryFacet: snField.secondaryFacet ?? 0,
    showAllFacetItems: snField.showAllFacetItems ?? 0,
    facetSort: snField.facetSort ?? "DEFAULT",
    facetType: snField.facetType ?? "DEFAULT",
    facetItemType: snField.facetItemType ?? "DEFAULT",
    facetRange: snField.facetRange ?? "DISABLED"
  } as TurSNSiteField), [snField]);

  const form = useForm<TurSNSiteField>({
    defaultValues: normalizedField
  });
  const [snFieldTypes, setSnFieldTypes] = useState<TurSNFieldType[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const {
    decimalSymbol,
    normalizeCurrencyString,
    normalizeDecimalString,
  } = useGlobalDecimalSeparator();
  const urlBase = `${baseRoute}/${snSiteId}/field`;
  const navigate = useNavigate()
  const selectedFieldType = form.watch("type");
  const isDecimalType = selectedFieldType === "FLOAT" || selectedFieldType === "DOUBLE";
  const isCurrencyType = selectedFieldType === "CURRENCY";

  const defaultValuePlaceholder = (() => {
    if (isCurrencyType) {
      return `e.g. 150${decimalSymbol}75,BRL`;
    }
    if (isDecimalType) {
      return `e.g. 150${decimalSymbol}75`;
    }
    return "Default value";
  })();
  useEffect(() => {
    turSNFieldTypeService.query().then((types) => {
      setSnFieldTypes(types);
      setIsLoading(false);
    });
  }, []);

  useEffect(() => {
    form.reset(normalizedField);
  }, [normalizedField, form]);

  async function onSubmit(snField: TurSNSiteField) {
    setIsSubmitting(true);
    try {
      // Normalize all fields: ensure strings are empty strings instead of null/undefined
      const normalizedData: TurSNSiteField = {
        ...snField,
        name: snField.name ?? "",
        description: snField.description ?? "",
        defaultValue: snField.defaultValue ?? "",
        facetName: snField.facetName ?? "",
        multiValued: snField.multiValued ?? 0,
        hl: snField.hl ?? 0,
        mlt: snField.mlt ?? 0,
        enabled: snField.enabled ?? 0,
        required: snField.required ?? 0,
        facet: snField.facet ?? 0,
      };

      if (isNew) {

        const result = await turSNFieldService.create(snSiteId, normalizedData);
        if (result) {
          toast.success(t("forms.common.saved", { name: normalizedData.name, feature: "SN Field" }));
          navigate(urlBase);
        }
        else {
          toast.error(t("forms.common.notSaved", { name: normalizedData.name, feature: "SN Field" }));
        }
      }
      else {
        const result = await turSNFieldService.update(snSiteId, normalizedData);
        if (result) {
          toast.success(t("forms.common.updated", { name: normalizedData.name, feature: "SN Field" }));
        } else {
          toast.error(t("forms.common.notUpdated", { name: normalizedData.name, feature: "SN Field" }));
        }
      }
    } catch (error) {
      console.error("Form submission error", error);
      if (axios.isAxiosError(error) && error.response?.status === 409) {
        toast.error(t("forms.snField.fieldExists"));
        return;
      }
      toast.error(t("forms.common.formSubmitFailed"));
    } finally {
      setIsSubmitting(false);
    }
  }

  // Destructive action — in bento it lives in the hero `trailing` (never in
  // the save bar, which would mount the controlled dialog twice).
  const deleteDialog = onDelete && open !== undefined && setOpen && <DialogDelete feature={t("sn.fields.feature")} name={snField.name} onDelete={onDelete} open={open} setOpen={setOpen} />;

  return (
    <>
      {isLoading ? (
        <div className="space-y-8 py-8 px-6">
          <div className="space-y-3">
            <Skeleton className="h-6 w-20" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-4 w-1/3" />
          </div>
          <div className="space-y-3">
            <Skeleton className="h-6 w-24" />
            <Skeleton className="h-20 w-full" />
            <Skeleton className="h-4 w-1/2" />
          </div>
          <div className="space-y-3">
            <Skeleton className="h-6 w-16" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-4 w-1/3" />
          </div>
          <div className="flex gap-4">
            <Skeleton className="h-6 w-24" />
            <Skeleton className="h-6 w-10" />
          </div>
          <Skeleton className="h-10 w-20" />
        </div>
      ) : (
        <Form {...form}>
          <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-5 pb-8">
            {/* T738: one BentoFormHero owns both halves of the morph.
                `saveDisabled` mirrors the console Save (disabled only while
                submitting) — this form doesn't track dirty state. */}
            <BentoFormHero
              backTo={urlBase}
              backLabel={t("sn.fields.title")}
              leading={
                <span className="grid h-12 w-12 place-items-center rounded-2xl bg-linear-to-br from-emerald-500 to-teal-600 text-white shadow-md">
                  <IconAlignBoxCenterStretch size={24} />
                </span>
              }
              title={snField.name || t("common.new")}
              subtitle={t("sn.fields.description")}
              trailing={deleteDialog}
              onCancel={() => navigate(urlBase)}
              loading={isSubmitting}
              saveDisabled={isSubmitting}
            />
            {/* General Configuration */}
            <SNFormSection icon={IconSettings} tone="blue" title={t("forms.snField.generalConfig")} description={t("forms.snField.generalConfigDesc")}>
                {/* Name */}
                <FormField
                  control={form.control}
                  name="name"
                  rules={{ required: t("forms.snField.nameRequired") }}
                  render={({ field }) => (
                    <FormItem className="w-full">
                      <FormLabel>{t("forms.common.name")}</FormLabel>
                      <FormDescription>
                        {t("forms.snField.nameDesc")}
                      </FormDescription>
                      <FormControl>
                        <Input {...field} placeholder="Name" type="text" className="w-full" />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />
                {/* Type */}
                <FormField
                  control={form.control}
                  name="type"
                  rules={{ required: t("forms.snField.typeRequired") }}
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.type")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.typeDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <FormControl>
                          <Select onValueChange={field.onChange} value={field.value}>
                            <SelectTrigger className="w-full min-w-45">
                              <SelectValue placeholder="Choose..." />
                            </SelectTrigger>
                            <SelectContent>
                              {snFieldTypes.map((snFieldType) => (
                                <SelectItem key={snFieldType.id} value={snFieldType.id}>
                                  <div className="flex w-full items-center justify-between gap-3">
                                    <BadgeFieldType type={snFieldType.id} variation="short" />
                                    <span>{snFieldType.name}</span>
                                  </div>
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                        </FormControl>
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* Description */}
                <FormField
                  control={form.control}
                  name="description"
                  render={({ field }) => (
                    <FormItem className="w-full">
                      <FormControl>
                        <SmartDescription
                          value={field.value}
                          onChange={field.onChange}
                          placeholder="Description"
                          className="w-full"
                          maxLength={500}
                          title={form.watch("name")}
                          entityType="Search Field"
                          enableMetaPrompt
                        >
                          <SmartDescription.Label>Description</SmartDescription.Label>
                          <SmartDescription.Description>
                            Brief explanation of the field's purpose or usage.
                          </SmartDescription.Description>
                        </SmartDescription>
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />
                {/* Default Value */}
                <FormField
                  control={form.control}
                  name="defaultValue"
                  render={({ field }) => (
                    <FormItem className="w-full">
                      <FormLabel>{t("forms.snField.defaultValue")}</FormLabel>
                      <FormDescription>
                        {t("forms.snField.defaultValueDesc")}
                        {isDecimalType
                          ? ` Use ${decimalSymbol} as decimal separator (example: 150${decimalSymbol}75).`
                          : null}
                        {isCurrencyType
                          ? ` Currency format: amount,ISO-4217 (example: 150${decimalSymbol}75,BRL).`
                          : null}
                      </FormDescription>
                      <FormControl>
                        <Input
                          {...field}
                          placeholder={defaultValuePlaceholder}
                          type="text"
                          className="w-full"
                          onBlur={(event) => {
                            const rawValue = event.target.value ?? "";

                            if (isDecimalType) {
                              field.onChange(normalizeDecimalString(rawValue));
                              return;
                            }

                            if (isCurrencyType) {
                              field.onChange(normalizeCurrencyString(rawValue));
                            }
                          }}
                        />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />
                {/* Search Weight (T1065) */}
                <FormField
                  control={form.control}
                  name="searchWeight"
                  rules={{
                    validate: (value) =>
                      value === null || value === undefined || (value >= 1 && value <= 100)
                      || t("forms.snField.searchWeightRange"),
                  }}
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.searchWeight")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.searchWeightDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <FormControl>
                          <Input
                            type="number"
                            min={1}
                            max={100}
                            step={0.5}
                            placeholder="1"
                            className="w-full min-w-45"
                            value={field.value ?? ""}
                            onChange={(event) =>
                              field.onChange(event.target.value === "" ? null : Number(event.target.value))}
                          />
                        </FormControl>
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* Multi Value Switch */}
                <FormField
                  control={form.control}
                  name="multiValued"
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.multiValue")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.multiValueDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <GradientSwitch
                          checked={field.value === 1}
                          onCheckedChange={(checked) => field.onChange(checked ? 1 : 0)}
                        />
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* Fold by Thesaurus (T1461) */}
                <FormField
                  control={form.control}
                  name="foldByThesaurus"
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.foldByThesaurus")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.foldByThesaurusDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <GradientSwitch
                          checked={field.value === true}
                          onCheckedChange={(checked) => field.onChange(checked)}
                        />
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* Highlighting Switch */}
                <FormField
                  control={form.control}
                  name="hl"
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.highlightingLabel")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.highlightingDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <GradientSwitch
                          checked={field.value === 1}
                          onCheckedChange={(checked) => field.onChange(checked ? 1 : 0)}
                        />
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* MLT Switch */}
                <FormField
                  control={form.control}
                  name="mlt"
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.mlt")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.mltDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <GradientSwitch
                          checked={field.value === 1}
                          onCheckedChange={(checked) => field.onChange(checked ? 1 : 0)}
                        />
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* Enabled Switch */}
                <FormField
                  control={form.control}
                  name="enabled"
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.common.enabled")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.enabledDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <GradientSwitch
                          checked={field.value === 1}
                          onCheckedChange={(checked) => field.onChange(checked ? 1 : 0)}
                        />
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* Required Switch */}
                <FormField
                  control={form.control}
                  name="required"
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.required")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.requiredDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <GradientSwitch
                          checked={field.value === 1}
                          onCheckedChange={(checked) => field.onChange(checked ? 1 : 0)}
                        />
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
                {/* Facet Switch */}
                <FormField
                  control={form.control}
                  name="facet"
                  render={({ field }) => (
                    <FormItemTwoColumns className="w-full">
                      <FormItemTwoColumns.Left>
                        <FormItemTwoColumns.Label>{t("forms.snField.facet")}</FormItemTwoColumns.Label>
                        <FormItemTwoColumns.Description>
                          {t("forms.snField.facetDesc")}
                        </FormItemTwoColumns.Description>
                      </FormItemTwoColumns.Left>
                      <FormItemTwoColumns.Right>
                        <GradientSwitch
                          checked={field.value === 1}
                          onCheckedChange={(checked) => field.onChange(checked ? 1 : 0)}
                        />
                      </FormItemTwoColumns.Right>
                      <FormMessage />
                    </FormItemTwoColumns>
                  )}
                />
            </SNFormSection>
            {/* Action Footer */}
          </form>
        </Form>
      )}
    </>
  )
}
