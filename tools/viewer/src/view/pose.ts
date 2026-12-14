import { FIELD_SIZE } from "../config/defaults";
import type { SimSample } from "../sim/simData";
import type { BasePoint, StartPose } from "../types";
import { clamp, radiansToDegrees } from "../utils/math";
import { createViewport } from "./viewport";

export function playbackPose(
  sample: Pick<SimSample, "x" | "y" | "heading"> | null,
  start?: StartPose,
): StartPose {
  if (sample) {
    return {
      x: sample.x,
      y: sample.y,
      headingDeg: radiansToDegrees(sample.heading),
    };
  }
  return start
    ? { ...start }
    : { x: FIELD_SIZE / 2, y: FIELD_SIZE / 2, headingDeg: 0 };
}

export function fieldPoint(
  rect: Pick<DOMRect, "width" | "left" | "top">,
  pointer: Pick<PointerEvent, "clientX" | "clientY">,
) {
  const { x, y } = createViewport(rect.width);
  return {
    x: x.invert(pointer.clientX - rect.left),
    y: y.invert(pointer.clientY - rect.top),
  };
}

export function editPose(
  pose: StartPose,
  point: BasePoint,
  mode: "place" | "rotate",
) {
  if (mode === "rotate") {
    const dx = point.x - pose.x;
    const dy = point.y - pose.y;
    if (dx || dy)
      pose.headingDeg =
        (Math.round(radiansToDegrees(Math.atan2(dy, dx))) + 360) % 360;
    return;
  }
  pose.x = clamp(Number(point.x.toFixed(2)), 0, FIELD_SIZE);
  pose.y = clamp(Number(point.y.toFixed(2)), 0, FIELD_SIZE);
}
