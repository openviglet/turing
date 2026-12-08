import { useState } from "react"
import { useTranslation } from "react-i18next"
import { IconLoader2, IconSearch, IconStack2 } from "@tabler/icons-react"
import { toast } from "@viglet/viglet-design-system"
import { type RagMissingResult, TurSNSiteService } from "@/services/sn/sn.service"
import { GradientButton } from "../../ui/gradient-button"

const turSNSiteService = new TurSNSiteService();

interface Props {
    siteId: string;
    /** Same gate as the reindex button: a running reindex or unsaved changes. */
    disabled: boolean;
}

/** One locale's answer: why it was not counted, or how many are missing. */
function MissingLine({ result }: Readonly<{ result: RagMissingResult }>) {
    const { t } = useTranslation();
    if (result.refused) {
        return (
            <li className="text-muted-foreground">
                {t("forms.snGenai.missingRefused", { locale: result.locale, reason: result.refused })}
            </li>
        );
    }
    if (result.missing === 0 && result.empty === 0) return null;
    return (
        <li>
            {t("forms.snGenai.missingLine", {
                locale: result.locale,
                missing: (result.missing + result.empty).toLocaleString(),
                indexed: result.indexed.toLocaleString(),
            })}
            {result.empty > 0 && (
                <span className="text-muted-foreground">
                    {" · "}
                    {t("forms.snGenai.missingEmpty", { count: result.empty })}
                </span>
            )}
        </li>
    );
}

/**
 * T1434 — finds the indexed documents that have no chunk in the RAG store and
 * re-embeds only those. The count reads the whole store, so it runs on demand.
 */
export function SNSiteGenAiMissing({ siteId, disabled }: Readonly<Props>) {
    const { t } = useTranslation();
    const [results, setResults] = useState<RagMissingResult[] | null>(null);
    const [busy, setBusy] = useState(false);

    const embeddable = (results ?? [])
        .filter((r) => !r.refused)
        .reduce((sum, r) => sum + r.missing, 0);

    async function check() {
        setBusy(true);
        const answer = await turSNSiteService.getMissingEmbeddings(siteId);
        setBusy(false);
        if (!answer) {
            toast.error(t("forms.snGenai.missingFailed"));
            return;
        }
        setResults(answer);
    }

    async function reembed() {
        setBusy(true);
        const answer = await turSNSiteService.reembedMissing(siteId);
        setBusy(false);
        if (!answer) {
            toast.error(t("forms.snGenai.missingFailed"));
            return;
        }
        const queued = answer.reduce((sum, r) => sum + r.queued, 0);
        toast.success(t("forms.snGenai.missingQueued", { count: queued }));
        setResults(null);
    }

    const counted = (results ?? []).filter((r) => !r.refused);
    const nothingMissing = results !== null && counted.length > 0
        && counted.every((r) => r.missing === 0 && r.empty === 0);

    return (
        <div className="space-y-2 pt-3" data-testid="sn-genai-missing">
            <div className="flex items-center gap-3">
                <GradientButton
                    type="button"
                    variant="outline"
                    disabled={disabled || busy}
                    onClick={check}
                >
                    {busy ? <IconLoader2 className="size-4 animate-spin shrink-0" /> : <IconSearch className="size-4 shrink-0" />}
                    {busy ? t("forms.snGenai.missingChecking") : t("forms.snGenai.missingCheck")}
                </GradientButton>
                {embeddable > 0 && (
                    <GradientButton type="button" disabled={disabled || busy} onClick={reembed}>
                        <IconStack2 className="size-4 shrink-0" />
                        {t("forms.snGenai.missingReembed", { count: embeddable })}
                    </GradientButton>
                )}
                {results === null && (
                    <span className="text-xs text-muted-foreground">{t("forms.snGenai.missingHint")}</span>
                )}
            </div>
            {results !== null && (
                <ul className="text-sm space-y-1" aria-live="polite">
                    {nothingMissing && <li>{t("forms.snGenai.missingNone")}</li>}
                    {results.map((r) => <MissingLine key={r.locale} result={r} />)}
                </ul>
            )}
        </div>
    );
}
