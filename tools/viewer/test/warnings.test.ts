import { expect, it, vi } from "vitest";
import { PathFeed } from "../src/state/viewer.svelte";

const warning =
  "Using the default Weaver fallback from (125.56, 94.57) to (94.57, 16.04). Check the route for collisions.";
const exported = {
  ok: true as const,
  file: "Example.pp",
  text: JSON.stringify({
    startPoint: { x: 20, y: 70, headingDeg: 0 },
    lines: [],
    warnings: [warning, warning],
  }),
  mtimeMs: 1,
  exportError: null,
  simText: null,
};

it("shows a fallback once without a simulation and clears it on a clean export", () => {
  const feed = new PathFeed();
  feed.apply(exported);
  expect(feed.status).toBe("ok");
  expect(feed.warnings).toEqual([warning]);
  feed.apply({
    ...exported,
    text: JSON.stringify({ startPoint: {}, lines: [] }),
  });
  expect(feed.warnings).toEqual([]);
  feed.apply(exported);
  feed.hideAuto();
  expect(feed.warnings).toEqual([]);
});

it("shows warnings from the failed attempt instead of the previous export", () => {
  vi.spyOn(console, "error").mockImplementation(() => {});
  const feed = new PathFeed();
  feed.apply({
    ...exported,
    exportError: "Viewer warning: New route fallback\nJava failed",
  });
  expect(feed.warnings).toEqual(["New route fallback"]);
  feed.apply({
    ok: false,
    file: "Missing.pp",
    error: "Missing",
    simText: null,
    exportError: "Viewer warning: " + warning,
  });
  expect(feed.warnings).toEqual([warning]);
});
