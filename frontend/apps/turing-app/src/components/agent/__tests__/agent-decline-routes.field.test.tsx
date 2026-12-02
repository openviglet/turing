import { fireEvent, render, screen } from "@testing-library/react"
import { describe, expect, it, vi } from "vitest"
import { AgentDeclineRoutesField } from "../agent-decline-routes.field"

// T1393 — the editor of an agent's decline routes reads and writes declineRoutesJson.
describe("AgentDeclineRoutesField", () => {
  it("shows the stored refusal text and each topic", () => {
    render(
      <AgentDeclineRoutesField
        value={JSON.stringify({
          message: { default: "Not on this site." },
          routes: [{ keywords: ["tuition", "fees"], url: "https://admissions.example.org" }],
        })}
        onChange={vi.fn()}
      />,
    )
    expect(screen.getByDisplayValue("Not on this site.")).toBeTruthy()
    expect(screen.getByDisplayValue("tuition, fees")).toBeTruthy()
    expect(screen.getByDisplayValue("https://admissions.example.org")).toBeTruthy()
  })

  it("writes a new topic as a route with its keywords split", () => {
    const onChange = vi.fn()
    render(<AgentDeclineRoutesField value={null} onChange={onChange} />)
    fireEvent.click(screen.getByText("forms.agentSettings.declineRouteAdd"))
    fireEvent.change(screen.getByLabelText("forms.agentSettings.declineRouteKeywords"), {
      target: { value: "tuition, fees" },
    })
    fireEvent.change(screen.getByLabelText("forms.agentSettings.declineRouteUrl"), {
      target: { value: "https://admissions.example.org" },
    })
    expect(JSON.parse(onChange.mock.lastCall?.[0])).toEqual({
      routes: [{ keywords: ["tuition", "fees"], url: "https://admissions.example.org" }],
    })
  })

  it("keeps a message per language it does not edit", () => {
    const onChange = vi.fn()
    render(
      <AgentDeclineRoutesField
        value={JSON.stringify({ message: { pt: "Não está no site." } })}
        onChange={onChange}
      />,
    )
    fireEvent.change(screen.getByDisplayValue("Não está no site."), { target: { value: "Fora do site." } })
    expect(JSON.parse(onChange.mock.lastCall?.[0])).toEqual({
      message: { pt: "Não está no site.", default: "Fora do site." },
    })
  })

  it("clears to null when nothing is left", () => {
    const onChange = vi.fn()
    render(
      <AgentDeclineRoutesField value={JSON.stringify({ message: { default: "x" } })} onChange={onChange} />,
    )
    fireEvent.change(screen.getByDisplayValue("x"), { target: { value: "" } })
    expect(onChange).toHaveBeenLastCalledWith(null)
  })
})
