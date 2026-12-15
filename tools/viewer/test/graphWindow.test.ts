import { expect, it } from "vitest";
import { graphWindow } from "../src/sim/telemetry";

it.each([
  [0, 12, 0, 20],
  [5, 12, 9.5, 14.5],
  [2, 0.25, 0, 2],
  [10, 19, 10, 20],
  [2, 25, 18, 20],
  [30, 4, 0, 20],
])(
  "maps a %i s window at %f s to the graph and seek limits",
  (seconds, time, start, end) => {
    expect(graphWindow(20, time, seconds)).toEqual({
      start,
      end,
      viewBox: `${start * 50} 0 ${(end - start) * 50} 100`,
    });
  },
);
