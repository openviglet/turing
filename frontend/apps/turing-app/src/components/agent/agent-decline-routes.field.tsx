import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Textarea } from "@/components/ui/textarea"
import { IconPlus, IconTrash } from "@tabler/icons-react"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"

/**
 * T1393 — an agent's decline routes, as `declineRoutesJson` stores them: its own
 * refusal text and the out-of-scope topics a decline sends to an official link.
 * The editor writes the `default` message; a message per language set through the
 * API is kept as it is.
 */
interface DeclineRoute {
  keywords?: string[];
  url?: string;
  message?: Record<string, string>;
}

interface DeclineRoutes {
  message?: Record<string, string>;
  routes?: DeclineRoute[];
}

interface RouteRow {
  keywords: string;
  url: string;
  message: string;
  others: Record<string, string>;
}

function parse(json?: string | null): DeclineRoutes {
  if (!json) return {};
  try {
    const parsed = JSON.parse(json) as DeclineRoutes;
    return parsed && typeof parsed === "object" ? parsed : {};
  } catch {
    return {};
  }
}

function defaultText(message?: Record<string, string>): string {
  if (!message) return "";
  return message.default ?? Object.values(message).find((text) => text?.trim()) ?? "";
}

function withDefault(others: Record<string, string>, text: string): Record<string, string> | undefined {
  const map: Record<string, string> = { ...others };
  if (text.trim()) map.default = text.trim();
  else delete map.default;
  return Object.keys(map).length ? map : undefined;
}

function rowsOf(routes: DeclineRoutes): RouteRow[] {
  return (routes.routes ?? []).map((route) => ({
    keywords: (route.keywords ?? []).join(", "),
    url: route.url ?? "",
    message: defaultText(route.message),
    others: route.message ?? {},
  }));
}

function serialize(refusal: string, refusalOthers: Record<string, string>, rows: RouteRow[]): string | null {
  const routes = rows
    .filter((row) => row.keywords.trim() || row.url.trim())
    .map((row) => {
      const route: DeclineRoute = {
        keywords: row.keywords.split(",").map((k) => k.trim()).filter(Boolean),
        url: row.url.trim(),
      };
      const message = withDefault(row.others, row.message);
      if (message) route.message = message;
      return route;
    });
  const message = withDefault(refusalOthers, refusal);
  if (!routes.length && !message) return null;
  const out: DeclineRoutes = {};
  if (message) out.message = message;
  if (routes.length) out.routes = routes;
  return JSON.stringify(out);
}

interface Props {
  value?: string | null;
  onChange: (json: string | null) => void;
}

export function AgentDeclineRoutesField({ value, onChange }: Readonly<Props>) {
  const { t } = useTranslation();
  const [refusal, setRefusal] = useState("");
  const [refusalOthers, setRefusalOthers] = useState<Record<string, string>>({});
  const [rows, setRows] = useState<RouteRow[]>([]);
  // The JSON this editor last wrote, so a value it produced is not parsed back over the rows.
  const written = useRef<string | null | undefined>(undefined);

  useEffect(() => {
    if (value === written.current) return;
    const parsed = parse(value);
    setRefusal(defaultText(parsed.message));
    setRefusalOthers(parsed.message ?? {});
    setRows(rowsOf(parsed));
  }, [value]);

  const emit = (nextRefusal: string, nextRows: RouteRow[]) => {
    const json = serialize(nextRefusal, refusalOthers, nextRows);
    written.current = json;
    onChange(json);
  };

  const updateRow = (index: number, patch: Partial<RouteRow>) => {
    const next = rows.map((row, i) => (i === index ? { ...row, ...patch } : row));
    setRows(next);
    emit(refusal, next);
  };

  return (
    <div className="space-y-4">
      <div className="space-y-1.5">
        <label className="text-sm font-medium" htmlFor="decline-refusal">
          {t("forms.agentSettings.declineRefusal")}
        </label>
        <Textarea
          id="decline-refusal"
          rows={2}
          value={refusal}
          placeholder={t("forms.agentSettings.declineRefusalPlaceholder")}
          onChange={(e) => {
            setRefusal(e.target.value);
            emit(e.target.value, rows);
          }}
        />
      </div>
      {rows.map((row, index) => (
        <div key={index} className="space-y-2 rounded-lg border p-3" data-testid="decline-route">
          <div className="flex gap-2">
            <Input
              aria-label={t("forms.agentSettings.declineRouteKeywords")}
              placeholder={t("forms.agentSettings.declineRouteKeywordsPlaceholder")}
              value={row.keywords}
              onChange={(e) => updateRow(index, { keywords: e.target.value })}
            />
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label={t("forms.agentSettings.declineRouteRemove")}
              onClick={() => {
                const next = rows.filter((_, i) => i !== index);
                setRows(next);
                emit(refusal, next);
              }}
            >
              <IconTrash className="size-4" />
            </Button>
          </div>
          <Input
            type="url"
            aria-label={t("forms.agentSettings.declineRouteUrl")}
            placeholder="https://"
            value={row.url}
            onChange={(e) => updateRow(index, { url: e.target.value })}
          />
          <Input
            aria-label={t("forms.agentSettings.declineRouteMessage")}
            placeholder={t("forms.agentSettings.declineRouteMessagePlaceholder")}
            value={row.message}
            onChange={(e) => updateRow(index, { message: e.target.value })}
          />
        </div>
      ))}
      <Button
        type="button"
        variant="outline"
        size="sm"
        onClick={() => setRows([...rows, { keywords: "", url: "", message: "", others: {} }])}
      >
        <IconPlus className="size-4" />
        {t("forms.agentSettings.declineRouteAdd")}
      </Button>
    </div>
  );
}
