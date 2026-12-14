import { expect, it, vi } from "vitest";
import { PathFeed } from "../src/state/viewer.svelte";

const warning =
  "Optimized path target (70.00 in, 70.00 in, 0.00°): the robot touches an obstacle.";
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

it("shows a blocked target once without a simulation and clears it on a clean export", () => {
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
    exportError: "Viewer warning: New target blocked\nJava failed",
  });
  expect(feed.warnings).toEqual(["New target blocked"]);
  feed.apply({
    ok: false,
    file: "Missing.pp",
    error: "Missing",
    simText: null,
    exportError: "Viewer warning: " + warning,
  });
  expect(feed.warnings).toEqual([warning]);
});
