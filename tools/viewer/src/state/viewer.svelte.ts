import { getContext, setContext } from "svelte";
import { SvelteSet } from "svelte/reactivity";
import type { StartPose } from "../types";
import { DEFAULT_SETTINGS } from "../config";
import { RUN_COLORS } from "../view/scene/colors";
import { parseProject, robotConfigOf, type ProjectDoc } from "../io";
import {
  parseSim,
  sampleAt,
  type SimData,
  type SimSample,
} from "../sim/simData";
import { parseRun } from "../sim/trace";
import type {
  TraceFetchMessage,
  TraceInfo,
  TraceListMessage,
} from "../../server/traceFetchPlugin";

export type AutoInfo = {
  name: string;
  exportedAt: number | null;
  stale: boolean;
  failed: boolean;
};

export type AutosMessage = {
  autos: AutoInfo[];
  selected: string | null;
  exporting: string | null;
  locked: boolean;
};

export type FeedStatus = "loading" | "ok" | "error";

type FeedMessage = (
  | { ok: true; file: string; text: string; mtimeMs: number }
  | { ok: false; file: string; error: string }
) & { exportError: string | null; simText: string | null };

const ROBOT_FALLBACK = robotConfigOf(DEFAULT_SETTINGS);

/** An extra trail, loaded from a file, drawn next to the exported simulation. */
export class LoadedRun {
  id: number;
  label: string;
  color: string;
  sim: SimData;
  /** The robot log this run was pulled from, or null when it came from a file. */
  source: string | null;
  visible = $state(true);

  constructor(
    id: number,
    label: string,
    sim: SimData,
    source: string | null = null,
  ) {
    this.id = id;
    this.label = label;
    this.sim = sim;
    this.source = source;
    this.color = RUN_COLORS[(id - 1) % RUN_COLORS.length];
  }
}

/** The exported path as last pushed by the dev server; keeps the last good drawing on errors. */
export class PathFeed {
  status = $state<FeedStatus>("loading");
  doc = $state.raw<ProjectDoc | null>(null);
  error = $state<string | null>(null);
  file = $state("");
  updatedAt = $state<number | null>(null);
  private projectWarnings = $state.raw<string[]>([]);
  warnings = $derived.by(() => {
    if (this.autoHidden) return [];
    if (!this.exportError) return [...new SvelteSet(this.projectWarnings)];
    // A failed export leaves the previous .pp on disk. Read the current attempt's warnings from its log.
    const warnings = Array.from(
      this.exportError.matchAll(/^Viewer warning: (.+)$/gm),
      (match) => match[1],
    );
    return [...new SvelteSet(warnings)];
  });
  /** Compiler or runtime output from the last failed Java export. */
  exportError = $state<string | null>(null);
  sim = $state.raw<SimData | null>(null);
  /** The viewer shows no exported auto, so loaded runs can be viewed alone. */
  autoHidden = $state(false);
  shownDoc = $derived(this.autoHidden ? null : this.doc);
  shownSim = $derived(this.autoHidden ? null : this.sim);
  /** Why there is no simulation, when the export wrote none or it failed. */
  simError = $state<string | null>(null);
  runs = $state.raw<LoadedRun[]>([]);
  /** Why the last loaded file was not added as a run. */
  runError = $state<string | null>(null);
  /** Why the robot logs could not be listed or pulled. */
  logsError = $state<string | null>(null);
  /** The robot logs on the hub, newest first. */
  robotLogs = $state.raw<TraceInfo[]>([]);
  listingLogs = $state(false);
  /** The name of the robot log being pulled. */
  fetchingRun = $state<string | null>(null);
  autos = $state.raw<AutosMessage>({
    autos: [],
    selected: null,
    exporting: null,
    locked: false,
  });
  /** Why the last auto choice failed. */
  autoError = $state<string | null>(null);
  private nextRunId = 1;

  async start() {
    import.meta.hot?.on("pp:update", (message: FeedMessage) =>
      this.apply(message),
    );
    import.meta.hot?.on("autos:update", (message: AutosMessage) =>
      this.applyAutos(message),
    );
    try {
      this.applyAutos(await (await fetch("/__autos")).json());
    } catch (error) {
      console.error(`[viewer] could not load the auto list: ${String(error)}`);
    }
    try {
      const response = await fetch("/__pp");
      this.apply(await response.json());
    } catch (error) {
      this.fail(
        `No live feed from the dev server (${String(error)}). Start with pnpm dev.`,
      );
    }
  }

  apply(message: FeedMessage) {
    this.file = message.file;
    this.exportError = message.exportError;
    if (message.exportError) {
      console.error(`[viewer] Java export failed:\n${message.exportError}`);
    }
    if (!message.ok) return this.fail(message.error);

    const result = parseProject(message.text, ROBOT_FALLBACK);
    if (!result.ok) return this.fail(`Invalid .pp file: ${result.error}`);

    this.applySim(message.simText);
    this.doc = result.doc;
    this.projectWarnings = result.warnings;
    this.error = null;
    this.status = "ok";
    this.updatedAt = message.mtimeMs;
    console.info(
      `[viewer] loaded ${message.file}: ${result.doc.lines.length} paths, ${message.text.length} bytes`,
    );
  }

  applyAutos(message: AutosMessage) {
    this.autos = message;
    console.info(
      `[viewer] autos: ${message.autos.map((a) => a.name).join(", ") || "none"}; ` +
        `selected ${message.selected ?? "none"}, exporting ${message.exporting ?? "nothing"}`,
    );
  }

  hideAuto() {
    this.autoHidden = true;
    console.info("[viewer] exported auto hidden");
  }

  async selectAuto(name: string) {
    this.autoError = null;
    this.autoHidden = false;
    try {
      const response = await fetch("/__autos/select", {
        method: "POST",
        body: JSON.stringify({ name }),
      });
      const result = await response.json();
      if (!result.ok) throw new Error(result.error);
      console.info(`[viewer] selected auto ${name}`);
    } catch (error) {
      this.autoError = `Could not select ${name}: ${String(error)}`;
      console.error(`[viewer] ${this.autoError}`);
    }
  }

  private applySim(text: string | null) {
    if (text === null) {
      this.sim = null;
      this.simError = "No simulation file was exported.";
      return;
    }
    const result = parseSim(text);
    if (!result.ok) {
      this.sim = null;
      this.simError = result.error;
      console.error(`[viewer] ${result.error}`);
      return;
    }
    this.sim = result.sim;
    this.simError = null;
    console.info(
      `[viewer] simulation: ${result.sim.samples.t.length} samples, ${result.sim.duration.toFixed(2)} s, ` +
        `end speed ${result.sim.summary.endSpeed.toFixed(2)} in/s, ${result.sim.warnings.length} warnings`,
    );
  }

  runForLog(name: string) {
    return this.runs.find((run) => run.source === name);
  }

  addRun(label: string, text: string, source: string | null = null) {
    const result = parseRun(text);
    if (!result.ok) {
      this.runError = `${label}: ${result.error}`;
      console.error(`[viewer] run ${label} rejected: ${result.error}`);
      return;
    }
    const run = new LoadedRun(this.nextRunId++, label, result.sim, source);
    this.runs = [...this.runs, run];
    this.runError = null;
    console.info(
      `[viewer] added run ${run.id} "${label}": ${result.sim.samples.t.length} samples, ` +
        `${result.sim.duration.toFixed(2)} s; ${this.runs.length} runs loaded`,
    );
  }

  async listRobotLogs() {
    this.listingLogs = true;
    try {
      const response = await fetch("/__trace/list");
      const message: TraceListMessage = await response.json();
      if (!message.ok) {
        this.logsError = message.error;
        console.error(`[viewer] listing robot logs failed: ${message.error}`);
        return;
      }
      this.robotLogs = message.traces;
      this.logsError = null;
      console.info(`[viewer] ${message.traces.length} robot logs on the hub`);
    } catch (error) {
      this.logsError = `Could not reach the viewer server: ${(error as Error).message}`;
      console.error(`[viewer] ${this.logsError}`);
    } finally {
      this.listingLogs = false;
    }
  }

  private async pullRobotLog(name: string) {
    this.fetchingRun = name;
    try {
      const response = await fetch(
        `/__trace/file?name=${encodeURIComponent(name)}`,
      );
      const message: TraceFetchMessage = await response.json();
      if (!message.ok) {
        this.logsError = message.error;
        console.error(`[viewer] pull ${name} failed: ${message.error}`);
        return null;
      }
      return message.text;
    } catch (error) {
      this.logsError = `Could not reach the viewer server: ${(error as Error).message}`;
      console.error(`[viewer] ${this.logsError}`);
      return null;
    } finally {
      this.fetchingRun = null;
    }
  }

  async fetchRun(name: string) {
    const text = await this.pullRobotLog(name);
    if (text !== null) this.addRun(name, text, name);
  }

  async downloadRobotLog(name: string) {
    const text = await this.pullRobotLog(name);
    if (text === null) return;
    const link = document.createElement("a");
    link.href = URL.createObjectURL(
      new Blob([text], { type: "application/x-ndjson" }),
    );
    link.download = name;
    link.click();
    URL.revokeObjectURL(link.href);
    console.info(`[viewer] downloaded ${name}, ${text.length} bytes`);
  }

  removeRun(id: number) {
    this.runs = this.runs.filter((run) => run.id !== id);
    console.info(`[viewer] removed run ${id}; ${this.runs.length} runs loaded`);
  }

  fail(error: string) {
    this.error = error;
    this.status = "error";
    console.error(`[viewer] ${error}`);
  }
}

/** What the layers panel toggles. Nothing is saved between reloads. */
export class ViewOptions {
  testPose = $state<StartPose | null>(null);
  fieldMap = $state(DEFAULT_SETTINGS.fieldMap);
  showControlPoints = $state(true);
  showHeadings = $state(true);
  showRobotAtStart = $state(true);
  showTrace = $state(true);
  showFootprints = $state(false);
  footprintSpacing = $state(6);
  showSwept = $state(false);
  hiddenPathIds = new SvelteSet<string>();

  togglePath(id: string) {
    if (!this.hiddenPathIds.delete(id)) this.hiddenPathIds.add(id);
  }
}

export const PLAYBACK_RATES = [0.25, 0.5, 1, 2];

/** Plays the simulation and every visible loaded run back in real time, scaled by `rate`. */
export class Playback {
  time = $state(0);
  playing = $state(false);
  loop = $state(true);
  rate = $state(1);

  private frame = 0;
  private lastFrameAt = 0;
  duration: number;
  sample: SimSample | null;

  constructor(feed: PathFeed) {
    this.duration = $derived(
      Math.max(
        feed.shownSim?.duration ?? 0,
        ...feed.runs
          .filter((run) => run.visible)
          .map((run) => run.sim.duration),
      ),
    );
    this.sample = $derived(
      feed.shownSim ? sampleAt(feed.shownSim, this.time) : null,
    );
  }

  seek(seconds: number) {
    this.time = Math.min(this.duration, Math.max(0, seconds));
  }

  toggle() {
    if (this.playing) return this.pause();
    if (this.time >= this.duration) this.time = 0;
    this.playing = true;
    this.lastFrameAt = performance.now();
    this.frame = requestAnimationFrame(this.tick);
  }

  pause() {
    this.playing = false;
    cancelAnimationFrame(this.frame);
  }

  private tick = (now: number) => {
    const elapsed = ((now - this.lastFrameAt) / 1000) * this.rate;
    this.lastFrameAt = now;
    const next = this.time + elapsed;
    if (next < this.duration) this.time = next;
    else if (this.loop) this.time = next % Math.max(this.duration, 1e-6);
    else {
      this.time = this.duration;
      return this.pause();
    }
    this.frame = requestAnimationFrame(this.tick);
  };
}

const FEED_KEY = Symbol("feed");
const OPTIONS_KEY = Symbol("options");
const PLAYBACK_KEY = Symbol("playback");

export function provideViewer(
  feed: PathFeed,
  options: ViewOptions,
  playback: Playback,
) {
  setContext(FEED_KEY, feed);
  setContext(OPTIONS_KEY, options);
  setContext(PLAYBACK_KEY, playback);
}

export const useFeed = () => getContext<PathFeed>(FEED_KEY);
export const useOptions = () => getContext<ViewOptions>(OPTIONS_KEY);
export const usePlayback = () => getContext<Playback>(PLAYBACK_KEY);
