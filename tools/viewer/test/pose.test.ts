import { describe, expect, it } from "vitest";
import { FIELD_SIZE } from "../src/config/defaults";
import { editPose, fieldPoint, playbackPose } from "../src/view/pose";

describe("pose testing", () => {
  it("copies the paused sample and converts radians to degrees", () => {
    const sample = { x: 28.25, y: 93, heading: Math.PI / 2 };
    const pose = playbackPose(sample, { x: 1, y: 2, headingDeg: 45 });
    expect(pose).toEqual({ x: 28.25, y: 93, headingDeg: 90 });
    editPose(pose, { x: 0, y: 0 }, "place");
    expect(sample.x).toBe(28.25);
  });

  it("keeps path coordinates intact and falls back to field center without a path", () => {
    const start = { x: 110, y: 132, headingDeg: 270 };
    const pose = playbackPose(null, start);
    editPose(pose, { x: -2, y: FIELD_SIZE + 1 }, "place");
    expect(pose).toEqual({ x: 0, y: FIELD_SIZE, headingDeg: 270 });
    expect(playbackPose(null, start)).toEqual({
      x: 110,
      y: 132,
      headingDeg: 270,
    });
    expect(playbackPose(null)).toEqual({
      x: FIELD_SIZE / 2,
      y: FIELD_SIZE / 2,
      headingDeg: 0,
    });
  });

  it("maps a zoomed and panned field with positive Y up", () => {
    const rect = { width: FIELD_SIZE * 10, left: -105, top: 30 };
    const point = fieldPoint(rect, { clientX: 120, clientY: 405 });
    expect(point).toEqual({ x: 22.5, y: 104 });
  });

  it.each([
    [1, 0, 0],
    [0, 1, 90],
    [-1, 0, 180],
    [0, -1, 270],
    [1, -1, 315],
    [0, 0, 37],
  ])("turns toward offset (%i, %i) without moving", (dx, dy, headingDeg) => {
    const pose = { x: 30, y: 40, headingDeg: 37 };
    editPose(pose, { x: 30 + dx, y: 40 + dy }, "rotate");
    expect(pose).toEqual({ x: 30, y: 40, headingDeg });
  });
});
