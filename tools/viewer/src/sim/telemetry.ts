import { isGamepadKey } from "./gamepad";
import { trackValueAt, type TelemetryTrack } from "./simData";

type Tracks = Record<string, TelemetryTrack>;
const config = new Set([
  "type",
  "minPos",
  "maxPos",
  "maxVel",
  "customControl",
  "kS",
  "kV",
  "kP",
  "kD",
]);
const robotKeys = new Set([
  "Battery (V)",
  "Loop time (ms)",
  "Pose",
  "Current Alliance",
]);
const states = ["running", "queued", "suspended"] as const;
export type CommandState = (typeof states)[number];

export function changedRecently(track: TelemetryTrack, time: number) {
  // Mechanisms also log unchanged samples. Compare only inside the short window.
  for (
    let i = upperBound(track.t, time) - 1;
    i >= 0 && track.t[i] > time - 0.25;
    i--
  ) {
    if (track.v[i] !== track.v[i - 1]) return true;
  }
  return false;
}

export function upperBound(times: number[], time: number) {
  let low = 0,
    high = times.length;
  while (low < high) {
    const mid = (low + high) >> 1;
    if (times[mid] <= time) low = mid + 1;
    else high = mid;
  }
  return low;
}

function commandLane(key: string, tracks: Tracks, duration: number) {
  const id = key.slice("ivy.state.".length);
  const track = tracks[key];
  const definition = tracks["ivy.definition." + id]?.v[0] ?? "Command";
  const type = definition.split(" ")[0];
  const requirement = /requires=\[(?:mechanism\.)?([^,\]]+)/.exec(
    definition,
  )?.[1];
  const label = type === "CommandBuilder" ? requirement || "Command" : type;
  const parent = track.v.map((v) => /parent=(\d+)/.exec(v)?.[1]).find(Boolean);
  const spans = track.v.flatMap((raw, i) => {
    const state = states.find((s) => raw.split(" ")[0] === s);
    const start = Math.max(0, track.t[i]);
    const end = Math.min(duration, track.t[i + 1] ?? duration);
    return state && start <= end && (track.t[i + 1] ?? duration) >= 0
      ? [{ start, end, state, raw }]
      : [];
  });
  return { id, key, label, parent, definition, spans };
}

export function indexTelemetry(tracks: Tracks, duration: number) {
  const keys = Object.keys(tracks).sort((a, b) =>
    a.localeCompare(b, "en", { numeric: true }),
  );
  const groups = new Map<string, string[]>();
  const mechanisms = new Map<string, string[]>();
  const robot: string[] = [],
    other: string[] = [],
    moments = new Set<number>();
  const lanes: ReturnType<typeof commandLane>[] = [];
  for (const key of keys) {
    const [kind, name, field] = key.split(".");
    if (
      (kind === "mechanism" && name && field) ||
      (kind === "pedro" && name && field)
    ) {
      const map = kind === "mechanism" ? mechanisms : groups;
      if (!map.has(name)) map.set(name, []);
      map.get(name)!.push(key);
    } else if (/^ivy\.state\.\d+$/.test(key)) {
      lanes.push(commandLane(key, tracks, duration));
      for (const t of tracks[key].t)
        if (t >= 0 && t <= duration) moments.add(t);
    } else if (robotKeys.has(key)) robot.push(key);
    else if (
      !isGamepadKey(key) &&
      !/^ivy\.(definition\.|owner\.|loop$|phase$)/.test(key)
    )
      other.push(key);
  }
  const devices = Array.from(mechanisms, ([name, fields]) => {
    const prefix = "mechanism." + name + ".";
    const actual = tracks[prefix + "pos"]
      ? "pos"
      : tracks[prefix + "estimatedPos"]
        ? "estimatedPos"
        : "vel";
    const velocity = actual === "vel";
    const setup = fields.filter((k) => config.has(k.slice(prefix.length)));
    return {
      name,
      prefix,
      actual: prefix + actual,
      target: prefix + (velocity ? "targetVel" : "targetPos"),
      error: prefix + (velocity ? "velError" : "posError"),
      velocity,
      setup,
      details: fields.filter((k) => !setup.includes(k)),
    };
  });
  const children = new Map<string, typeof lanes>();
  for (const lane of lanes) {
    const id = lane.parent ?? "";
    if (!children.has(id)) children.set(id, []);
    children.get(id)!.push(lane);
  }
  const ordered: ((typeof lanes)[number] & { depth: number })[] = [];
  const seen = new Set<string>();
  function walk(lane: (typeof lanes)[number], depth: number) {
    if (seen.has(lane.id)) return;
    seen.add(lane.id);
    ordered.push({ ...lane, depth });
    for (const child of children.get(lane.id) ?? []) walk(child, depth + 1);
  }
  for (const lane of children.get("") ?? []) walk(lane, 0);
  for (const lane of lanes) walk(lane, 0);
  return {
    keys,
    devices,
    robot,
    other,
    pedro: Array.from(groups),
    lanes: ordered,
    moments: [...moments].sort((a, b) => a - b),
  };
}
export type TelemetryIndex = ReturnType<typeof indexTelemetry>;

export function graphWindow(duration: number, time: number, seconds: number) {
  const span = seconds > 0 ? Math.min(seconds, duration) : duration;
  const start = Math.max(0, Math.min(time - span / 2, duration - span));
  const end = Math.min(duration, start + span);
  return {
    start,
    end,
    viewBox: `${(1000 * start) / duration} 0 ${(1000 * span) / duration} 100`,
  };
}

export function mechanismGraph(
  actual: TelemetryTrack | undefined,
  target: TelemetryTrack | undefined,
  duration: number,
) {
  if (!actual || !target || duration <= 0) return null;
  let min = Infinity,
    max = -Infinity;
  for (const track of [actual, target])
    for (const value of track.v) {
      const n = Number(value);
      if (!Number.isFinite(n) || value.trim() === "") continue;
      min = Math.min(n, min);
      max = Math.max(n, max);
    }
  if (!Number.isFinite(min)) return null;
  function path(track: TelemetryTrack, step: boolean) {
    let line = "",
      connected = false;
    function point(t: number, value: string | undefined) {
      if (!value?.trim() || !Number.isFinite(+value)) {
        connected = false;
        return;
      }
      const x = ((1000 * t) / duration).toFixed(2);
      const y = (
        max === min ? 50 : 90 - (80 * (+value - min)) / (max - min)
      ).toFixed(2);
      line +=
        connected && step
          ? "H" + x + "V" + y
          : (connected ? "L" : "M") + x + " " + y;
      connected = true;
    }
    point(0, trackValueAt(track, 0));
    for (let i = 0; i < track.t.length; i++) {
      if (track.t[i] > 0 && track.t[i] <= duration)
        point(track.t[i], track.v[i]);
    }
    point(duration, trackValueAt(track, duration));
    return line;
  }
  return { actual: path(actual, false), target: path(target, true) };
}
