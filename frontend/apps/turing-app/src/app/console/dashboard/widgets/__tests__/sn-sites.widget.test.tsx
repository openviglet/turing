import { render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { vi } from "vitest";
import { SNSitesWidget } from "../sn-sites.widget";

// T1343 — the widget flags a site whose last day of indexing dropped or refused values.

const sites = vi.hoisted(() => ({
  value: [] as Array<{
    site: { id: string; name: string };
    status: {
      queue: number;
      documents: number;
      searchEngineAvailable: boolean;
      droppedValues?: number;
      refusedDocuments?: number;
      embeddingQueue?: number;
      queuedDocuments?: number;
      embeddingDocuments?: number;
      ragMissing?: number;
      ragMissingCountedAt?: string;
    } | null;
  }>,
}));

vi.mock("@/api/queries/sn-site.queries", () => ({
  useSnSitesWithStatus: () => ({ data: sites.value, isLoading: false, refetch: vi.fn() }),
}));

vi.mock("../widget-wrapper", () => ({
  WidgetWrapper: ({ children }: { children: ReactNode }) => <div>{children}</div>,
}));

function renderWidget() {
  return render(
    <MemoryRouter>
      <SNSitesWidget onHide={vi.fn()} />
    </MemoryRouter>,
  );
}

describe("SNSitesWidget indexing issues", () => {
  it("flags a site whose engine dropped or refused values in the last day", () => {
    sites.value = [
      {
        site: { id: "s1", name: "jogos" },
        status: { queue: 0, documents: 3669, searchEngineAvailable: true, droppedValues: 42, refusedDocuments: 3 },
      },
    ];

    renderWidget();

    const badge = screen.getByText("dashboard.widgets.snSites.indexingIssues");
    expect(badge).toHaveAttribute("title", "dashboard.widgets.snSites.indexingIssuesTitle");
  });

  it("shows no flag when nothing was dropped or refused, or the server predates the counts", () => {
    sites.value = [
      {
        site: { id: "s1", name: "clean" },
        status: { queue: 0, documents: 10, searchEngineAvailable: true, droppedValues: 0, refusedDocuments: 0 },
      },
      { site: { id: "s2", name: "older" }, status: { queue: 0, documents: 5, searchEngineAvailable: true } },
    ];

    renderWidget();

    expect(screen.queryByText("dashboard.widgets.snSites.indexingIssues")).toBeNull();
    expect(screen.queryByText("dashboard.widgets.snSites.embedding")).toBeNull();
  });

  // T1416 — import batches still waiting for their RAG embedding are shown while they drain.
  it("shows the batches still waiting for embedding", () => {
    sites.value = [
      {
        site: { id: "s1", name: "jogos" },
        status: { queue: 0, documents: 3669, searchEngineAvailable: true, embeddingQueue: 4 },
      },
    ];

    renderWidget();

    const badge = screen.getByText("dashboard.widgets.snSites.embedding");
    expect(badge).toHaveAttribute("title", "dashboard.widgets.snSites.embeddingTitle");
  });

  // T1436 — a server that counts per site shows the site's own documents, not every site's batches.
  it("shows the site's own documents when the server counts them", () => {
    sites.value = [
      {
        site: { id: "s1", name: "jogos" },
        status: {
          queue: 9, documents: 3669, searchEngineAvailable: true, embeddingQueue: 4,
          queuedDocuments: 0, embeddingDocuments: 12,
        },
      },
    ];

    renderWidget();

    expect(screen.queryByText(/dashboard\.widgets\.snSites\.queued/)).toBeNull();
    expect(screen.queryByText("dashboard.widgets.snSites.embedding")).toBeNull();
    const badge = screen.getByText("dashboard.widgets.snSites.embeddingDocs");
    expect(badge).toHaveAttribute("title", "dashboard.widgets.snSites.embeddingDocsTitle");
  });

  // T1434 — the last count of documents the vector store lacks; nothing before a count.
  it("shows the documents the last count found missing from the vector store", () => {
    sites.value = [
      {
        site: { id: "s1", name: "jogos" },
        status: {
          queue: 0, documents: 3669, searchEngineAvailable: true,
          ragMissing: 70, ragMissingCountedAt: "2026-12-07T04:37:00Z",
        },
      },
      { site: { id: "s2", name: "uncounted" }, status: { queue: 0, documents: 5, searchEngineAvailable: true } },
    ];

    renderWidget();

    const badges = screen.getAllByText("dashboard.widgets.snSites.ragMissing");
    expect(badges).toHaveLength(1);
    expect(badges[0]).toHaveAttribute("title", "dashboard.widgets.snSites.ragMissingTitle");
  });
});
