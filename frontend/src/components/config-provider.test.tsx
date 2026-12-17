import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { ConfigProvider, useCampusConfig } from "./config-provider";
import { mockFetch, problem } from "@/test/fetch-mock";
import { CONFIG } from "@/test/render";

function ShowZone() {
  return <p>Zone: {useCampusConfig().timeZone}</p>;
}

describe("ConfigProvider", () => {
  it("renders the app with the backend's campus settings", async () => {
    mockFetch().on("GET /api/config", { status: 200, body: { ...CONFIG, timeZone: "America/New_York" } });
    render(
      <ConfigProvider>
        <ShowZone />
      </ConfigProvider>,
    );
    expect(screen.getByRole("status")).toHaveTextContent("Loading");
    expect(await screen.findByText("Zone: America/New_York")).toBeInTheDocument();
  });

  it("explains a failure and can try again", async () => {
    mockFetch()
      .on("GET /api/config", problem(503, "SERVICE_UNAVAILABLE", "The service is starting, try again shortly"))
      .on("GET /api/config", { status: 200, body: CONFIG });
    render(
      <ConfigProvider>
        <ShowZone />
      </ConfigProvider>,
    );

    expect(await screen.findByRole("alert")).toHaveTextContent("The service is starting");
    await userEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("Zone: Europe/Berlin")).toBeInTheDocument();
  });
});
