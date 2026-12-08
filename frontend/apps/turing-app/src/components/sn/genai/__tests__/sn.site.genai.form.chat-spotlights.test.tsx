import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { TurSNSite } from "@/models/sn/sn-site.model";

/**
 * T1445: spotlights in the chat. A site that never turned it on submits false
 * (the chat's retrieval as before), and turning it on submits true.
 */

const mutateAsync = vi.fn();

vi.mock("@/api/queries/sn-site.queries", () => ({
  useUpdateSnSite: () => ({ mutateAsync, isPending: false }),
}));

vi.mock("@/api/queries/persona.queries", () => ({
  usePersonas: () => ({ data: [] }),
}));
vi.mock("@/api/queries/llm-instance.queries", () => ({
  useAgentLlmInstances: () => [],
}));

// The form eagerly loads reference data on mount; none of it is relevant to the
// planning card, so every service resolves empty.
vi.mock("@/services/agent/ai-agent.service", () => ({
  TurAIAgentService: class {
    query = () => Promise.resolve([]);
  },
}));
vi.mock("@/services/se/se.service", () => ({
  TurSEInstanceService: class {
    query = () => Promise.resolve([]);
  },
}));
// T1315 — the form reads the agent's store title from the store list.
vi.mock("@/services/store/store.service", () => ({
  TurStoreInstanceService: class {
    query = () => Promise.resolve([]);
  },
}));
vi.mock("@/services/embedding/embedding-model.service", () => ({
  TurEmbeddingModelService: class {
    query = () => Promise.resolve([]);
  },
}));
vi.mock("@/services/system/global-settings.service", () => ({
  TurGlobalSettingsService: class {
    query = () => Promise.resolve({ defaultLlmId: "", defaultAiAgentId: "" });
  },
}));
vi.mock("@/services/sn/sn.service", () => ({
  TurSNSiteService: class {
    getRagCores = () => Promise.resolve([]);
    getActiveReindex = () => Promise.resolve(null);
    subscribeToReindex = () => () => {};
  },
}));
vi.mock("@viglet/turing-react-sdk", () => ({
  postLlmChat: () => Promise.resolve(""),
}));

import { SNSiteGenAiForm } from "../sn.site.genai.form";

function renderForm(genAi: Record<string, unknown> = {}) {
  const site = {
    id: "site-1",
    name: "catalog",
    description: "A catalog",
    turSNSiteGenAi: { id: "genai-1", ...genAi },
  } as unknown as TurSNSite;

  return render(
    <QueryClientProvider client={new QueryClient({
      defaultOptions: { queries: { retry: false } },
    })}>
      <MemoryRouter>
        <SNSiteGenAiForm snSite={site} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

/** The submitted `turSNSiteGenAi` payload from the single save call. */
async function submitAndReadPayload() {
  fireEvent.click(screen.getAllByText("forms.formActions.saveChanges")[0]);
  await waitFor(() => expect(mutateAsync).toHaveBeenCalled());
  return mutateAsync.mock.calls[0][0].turSNSiteGenAi;
}

describe("SNSiteGenAiForm — spotlights in the chat (T1445)", () => {
  beforeEach(() => {
    mutateAsync.mockReset();
    mutateAsync.mockResolvedValue({ id: "site-1" });
  });

  function toggle() {
    const label = screen.getByText("forms.snGenai.chatSpotlights");
    const row = label.closest("[class]")?.parentElement?.parentElement as HTMLElement;
    return within(row).getByRole("button");
  }

  it("submits false for a site that never turned it on", async () => {
    renderForm();

    expect(toggle()).toHaveTextContent("forms.common.disabled");
    const payload = await submitAndReadPayload();

    expect(payload.chatSpotlights).toBe(false);
  });

  it("submits true once turned on", async () => {
    renderForm();

    fireEvent.click(toggle());
    expect(toggle()).toHaveTextContent("forms.common.enabled");
    const payload = await submitAndReadPayload();

    expect(payload.chatSpotlights).toBe(true);
  });

  it("shows a site that turned it on as enabled", () => {
    renderForm({ chatSpotlights: true });

    expect(toggle()).toHaveTextContent("forms.common.enabled");
  });
});
