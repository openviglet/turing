import { useSnSitesWithStatus } from "@/api/queries/sn-site.queries";
import { IconCompass, IconRefresh } from "@tabler/icons-react";
import { useTranslation } from "react-i18next";
import { NavLink } from "react-router-dom";
import { ROUTES } from "@/app/routes.const";
import type { WidgetId } from "../use-dashboard";
import { WidgetWrapper } from "./widget-wrapper";
import type { TurSNSiteStatus } from "@/models/sn/sn-site-monitoring.model";

/**
 * T1436 — the site's own documents on the indexing queue; a server older than
 * T1436 sends only every site's batches.
 */
function queuedOf(status: TurSNSiteStatus): number {
  return status.queuedDocuments ?? status.queue;
}

/** The site's documents still being embedded, or every site's batches on an older server. */
function EmbeddingBadge({ status }: Readonly<{ status: TurSNSiteStatus }>) {
  const { t } = useTranslation();
  const ownDocuments = status.embeddingDocuments !== undefined;
  const count = ownDocuments ? (status.embeddingDocuments ?? 0) : (status.embeddingQueue ?? 0);
  if (count <= 0) return null;
  return (
    <span
      className="text-[10px] bg-indigo-100 text-indigo-700 dark:bg-indigo-900/30 dark:text-indigo-400 rounded px-1.5 py-0.5"
      title={t(ownDocuments ? "dashboard.widgets.snSites.embeddingDocsTitle" : "dashboard.widgets.snSites.embeddingTitle")}
    >
      {t(ownDocuments ? "dashboard.widgets.snSites.embeddingDocs" : "dashboard.widgets.snSites.embedding", { count })}
    </span>
  );
}

interface SNSitesWidgetProps {
  onHide: (id: WidgetId) => void;
  colSpan?: 1 | 2 | 3;
}

export function SNSitesWidget({ onHide, colSpan }: SNSitesWidgetProps) {
  const { t } = useTranslation();
  // T1018 — read through the shared hook, which owns the list-then-status
  // fan-out this widget used to run inline. A status call that fails still
  // leaves that one site statusless rather than emptying the widget.
  const { data: sites = [], isLoading, refetch } = useSnSitesWithStatus();

  return (
    <WidgetWrapper
      id="snSites"
      titleKey="dashboard.widgets.snSites.title"
      icon={IconCompass}
      gradient="from-emerald-600 to-teal-600"
      colSpan={colSpan}
      onHide={onHide}
    >
      {isLoading ? (
        <div className="text-xs text-muted-foreground">{t("dashboard.loading")}</div>
      ) : sites.length === 0 ? (
        <div className="flex flex-col items-center justify-center h-full gap-2 text-center py-4">
          <IconCompass className="size-8 text-muted-foreground/40" />
          <p className="text-xs text-muted-foreground">{t("dashboard.widgets.snSites.noSites")}</p>
          <NavLink
            to={ROUTES.BENTO_SN}
            className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline"
          >
            {t("dashboard.widgets.snSites.createFirst")}
          </NavLink>
        </div>
      ) : (
        <div className="space-y-2">
          {sites.map(({ site, status }) => (
            <div
              key={site.id}
              className="flex items-center justify-between rounded-lg border border-border/50 px-3 py-2 bg-secondary/20 hover:bg-secondary/40 transition-colors"
            >
              <NavLink
                to={`${ROUTES.BENTO_SN_INSTANCE}/${site.id}/detail`}
                className="flex items-center gap-2 min-w-0"
              >
                <span className="w-1.5 h-1.5 rounded-full bg-gradient-to-br from-emerald-500 to-teal-500 shrink-0" />
                <span className="text-xs font-medium truncate">{site.name}</span>
              </NavLink>
              <div className="flex items-center gap-3 ml-2 shrink-0">
                {status && (
                  <>
                    <span className="text-[10px] text-muted-foreground tabular-nums">
                      {status.documents.toLocaleString()} {t("dashboard.widgets.snSites.docs")}
                    </span>
                    {(status.droppedValues ?? 0) + (status.refusedDocuments ?? 0) > 0 && (
                      <span
                        className="text-[10px] bg-red-100 text-red-700 dark:bg-red-900/30 dark:text-red-400 rounded px-1.5 py-0.5"
                        title={t("dashboard.widgets.snSites.indexingIssuesTitle", {
                          dropped: status.droppedValues ?? 0,
                          refused: status.refusedDocuments ?? 0,
                        })}
                      >
                        {t("dashboard.widgets.snSites.indexingIssues", {
                          count: (status.droppedValues ?? 0) + (status.refusedDocuments ?? 0),
                        })}
                      </span>
                    )}
                    {queuedOf(status) > 0 && (
                      <span className="text-[10px] bg-amber-100 text-amber-700 dark:bg-amber-900/30 dark:text-amber-400 rounded px-1.5 py-0.5">
                        {queuedOf(status)} {t("dashboard.widgets.snSites.queued")}
                      </span>
                    )}
                    <EmbeddingBadge status={status} />
                    {(status.ragMissing ?? 0) > 0 && (
                      <span
                        className="text-[10px] bg-amber-100 text-amber-700 dark:bg-amber-900/30 dark:text-amber-400 rounded px-1.5 py-0.5"
                        title={t("dashboard.widgets.snSites.ragMissingTitle", {
                          when: status.ragMissingCountedAt
                            ? new Date(status.ragMissingCountedAt).toLocaleString()
                            : "",
                        })}
                      >
                        {t("dashboard.widgets.snSites.ragMissing", { count: status.ragMissing ?? 0 })}
                      </span>
                    )}
                  </>
                )}
              </div>
            </div>
          ))}
          <button
            onClick={() => void refetch()}
            className="flex items-center gap-1 text-[10px] text-muted-foreground hover:text-foreground transition-colors mt-1"
          >
            <IconRefresh className="size-3" />
            {t("dashboard.refresh")}
          </button>
        </div>
      )}
    </WidgetWrapper>
  );
}
