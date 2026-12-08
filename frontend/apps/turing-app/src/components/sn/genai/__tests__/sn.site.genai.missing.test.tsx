import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

/**
 * T1434 — the site's Generative AI page counts the indexed documents the RAG
 * store does not hold, and re-embeds only those.
 */

const { getMissingEmbeddings, reembedMissing, toastSuccess, toastError } = vi.hoisted(() => ({
  getMissingEmbeddings: vi.fn(),
  reembedMissing: vi.fn(),
  toastSuccess: vi.fn(),
  toastError: vi.fn(),
}));

vi.mock("@/services/sn/sn.service", () => ({
  TurSNSiteService: class {
    getMissingEmbeddings = getMissingEmbeddings;
    reembedMissing = reembedMissing;
  },
}));
vi.mock("@viglet/viglet-design-system", async (importOriginal) => ({
  ...(await importOriginal<object>()),
  toast: { success: toastSuccess, error: toastError },
}));

import { SNSiteGenAiMissing } from "../sn.site.genai.missing";

function row(locale: string, indexed: number, missing: number, empty = 0, queued = 0, refused: string | null = null) {
  return { locale, indexed, missing, empty, queued, refused };
}

describe("SNSiteGenAiMissing (T1434)", () => {
  beforeEach(() => {
    getMissingEmbeddings.mockReset();
    reembedMissing.mockReset();
    toastSuccess.mockReset();
    toastError.mockReset();
  });

  it("counts on demand and offers to re-embed what has text", async () => {
    getMissingEmbeddings.mockResolvedValue([row("en_US", 100, 5, 2), row("pt_BR", 50, 0)]);
    reembedMissing.mockResolvedValue([row("en_US", 100, 5, 2, 3), row("pt_BR", 50, 0)]);
    render(<SNSiteGenAiMissing siteId="site-1" disabled={false} />);

    expect(getMissingEmbeddings).not.toHaveBeenCalled();
    fireEvent.click(screen.getByText("forms.snGenai.missingCheck"));

    expect(await screen.findByText("forms.snGenai.missingLine")).toBeInTheDocument();
    expect(getMissingEmbeddings).toHaveBeenCalledWith("site-1");
    fireEvent.click(screen.getByText("forms.snGenai.missingReembed"));

    await waitFor(() => expect(reembedMissing).toHaveBeenCalledWith("site-1"));
    expect(toastSuccess).toHaveBeenCalled();
  });

  it("offers no re-embed when every absent document has no text", async () => {
    getMissingEmbeddings.mockResolvedValue([row("en_US", 100, 0, 4)]);
    render(<SNSiteGenAiMissing siteId="site-1" disabled={false} />);

    fireEvent.click(screen.getByText("forms.snGenai.missingCheck"));

    expect(await screen.findByText(/forms\.snGenai\.missingEmpty/)).toBeInTheDocument();
    expect(screen.queryByText("forms.snGenai.missingNone")).not.toBeInTheDocument();
    expect(screen.queryByText("forms.snGenai.missingReembed")).not.toBeInTheDocument();
  });

  it("says nothing is missing and offers no re-embed", async () => {
    getMissingEmbeddings.mockResolvedValue([row("en_US", 100, 0)]);
    render(<SNSiteGenAiMissing siteId="site-1" disabled={false} />);

    fireEvent.click(screen.getByText("forms.snGenai.missingCheck"));

    expect(await screen.findByText("forms.snGenai.missingNone")).toBeInTheDocument();
    expect(screen.queryByText("forms.snGenai.missingReembed")).not.toBeInTheDocument();
  });

  it("shows why a locale was not counted", async () => {
    getMissingEmbeddings.mockResolvedValue([row("en_US", 0, 0, 0, 0, "RAG is not enabled for the site")]);
    render(<SNSiteGenAiMissing siteId="site-1" disabled={false} />);

    fireEvent.click(screen.getByText("forms.snGenai.missingCheck"));

    expect(await screen.findByText("forms.snGenai.missingRefused")).toBeInTheDocument();
    expect(screen.queryByText("forms.snGenai.missingReembed")).not.toBeInTheDocument();
  });

  it("reports a failed count", async () => {
    getMissingEmbeddings.mockResolvedValue(null);
    render(<SNSiteGenAiMissing siteId="site-1" disabled={false} />);

    fireEvent.click(screen.getByText("forms.snGenai.missingCheck"));

    await waitFor(() => expect(toastError).toHaveBeenCalled());
  });

  it("is disabled while the form cannot reindex", () => {
    render(<SNSiteGenAiMissing siteId="site-1" disabled />);

    expect(screen.getByText("forms.snGenai.missingCheck").closest("button")).toBeDisabled();
  });
});
