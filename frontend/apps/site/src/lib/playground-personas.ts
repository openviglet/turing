import { useEffect, useState } from "react";
import { fetchSitePersonas, type TuringClient } from "@viglet/turing-sdk";
import type { TuringPersonaOption } from "@viglet/turing-react-ui";
import { usePages } from "@/content/use-pages";

/** The site's personas, or none when the call fails: a failure offers nothing rather than a guess. */
export async function loadSitePersonas(client: TuringClient, site: string): Promise<TuringPersonaOption[]> {
  try {
    return (await fetchSitePersonas(client, site)).map((p) => ({
      id: p.id,
      name: p.name,
      description: p.description ?? undefined,
    }));
  } catch {
    return [];
  }
}

/**
 * T1193: the personas the playground offers ("same question, different eyes" +
 * "validate content as persona X"). Live, they are exactly what the demo site's
 * `GET /api/sn/{site}/personas` returns (T1143), the ids its content-fit accepts,
 * so the picker never offers an id the backend refuses. Offline, the scripted mode
 * shows the samples of the page's language (PLAYGROUND_PERSONAS, T1391); they never
 * reach a backend.
 */
export function usePlaygroundPersonas(
  client: TuringClient | null,
  site: string | null,
): TuringPersonaOption[] | null {
  const { PLAYGROUND_PERSONAS: samples } = usePages();
  const live = Boolean(client && site);
  const [loaded, setLoaded] = useState<{ site: string; personas: TuringPersonaOption[] } | null>(null);

  useEffect(() => {
    if (!client || !site) return;
    let alive = true;
    void loadSitePersonas(client, site).then((personas) => {
      if (alive) setLoaded({ site, personas });
    });
    return () => {
      alive = false;
    };
  }, [client, site]);

  if (!live) return samples;
  return loaded?.site === site ? loaded.personas : null;
}
