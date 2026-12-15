<script lang="ts">
  import {
    ChevronLeft,
    ChevronRight,
    List,
    Pin,
    Search,
    X,
  } from "@lucide/svelte";
  import { gamepadAt, gamepadsIn } from "../sim/gamepad";
  import { telemetryAt, type SimData } from "../sim/simData";
  import {
    changedRecently,
    graphWindow,
    indexTelemetry,
    mechanismGraph,
    type CommandState,
    type TelemetryIndex,
  } from "../sim/telemetry";
  import { useFeed, usePlayback } from "../state/viewer.svelte";
  import IconButton from "../lib/components/ui/IconButton.svelte";
  import PanelSection from "../lib/components/ui/PanelSection.svelte";
  import { checkboxClass, fieldClass } from "../lib/components/ui/styles";
  import GamepadView from "./GamepadView.svelte";

  const feed = useFeed();
  const playback = usePlayback();

  const MIN_WIDTH = 160;
  const MAX_WIDTH = 720;
  const KEY_STEP = 16;
  const STORAGE_KEY = "viewer.telemetryWidth";
  const EPSILON = 1e-5;
  const STATE_COLORS: Record<CommandState, string> = {
    running: "var(--color-primary)",
    queued: "var(--body)",
    suspended: "var(--color-warning)",
  };

  const clampWidth = (value: number) =>
    Math.min(MAX_WIDTH, Math.max(MIN_WIDTH, Math.round(value)));

  function loadWidth() {
    try {
      const stored = Number(localStorage.getItem(STORAGE_KEY));
      return stored ? clampWidth(stored) : 256;
    } catch {
      return 256;
    }
  }

  let width = $state(loadWidth());
  let dragging = $state(false);
  let dragOrigin = { x: 0, width: 0 };
  let searching = $state(false);
  let showAll = $state(false);
  let query = $state("");
  let recentOnly = $state(false);
  let pinned = $state<string[]>([]);
  let selectedDevice = $state<Record<number, string>>({});
  const windowOptions = [0, 2, 5, 10];
  let windowSeconds = $state<Record<string, number>>({});
  let scrub = $state<{ key: string; time: number } | null>(null);
  let selectedLane = $state<Record<number, string>>({});
  let body = $state<HTMLElement>();

  let logs = $derived(
    feed.runs
      .filter((run) => run.visible && run.sim.telemetry)
      .map((run) => {
        const index = indexTelemetry(run.sim.telemetry!, run.sim.duration);
        console.info(
          `[viewer] telemetry ${run.label}: ${index.keys.length} channels, ` +
            `${index.devices.length} mechanisms, ${index.lanes.length} commands`,
        );
        return { run, index };
      }),
  );

  let moments = $derived(
    [...new Set(logs.flatMap(({ index }) => index.moments))].sort(
      (a, b) => a - b,
    ),
  );

  function saveWidth() {
    try {
      localStorage.setItem(STORAGE_KEY, String(width));
    } catch {
      console.warn("[viewer] could not remember the telemetry width");
    }
  }

  function startDrag(event: PointerEvent & { currentTarget: HTMLElement }) {
    event.currentTarget.setPointerCapture(event.pointerId);
    dragOrigin = { x: event.clientX, width };
    dragging = true;
  }

  function drag(event: PointerEvent) {
    if (!dragging) return;
    width = clampWidth(dragOrigin.width + dragOrigin.x - event.clientX);
  }

  function endDrag() {
    if (!dragging) return;
    dragging = false;
    saveWidth();
    console.info(`[viewer] telemetry panel width ${width}px`);
  }

  function nudge(event: KeyboardEvent) {
    const direction = { ArrowLeft: 1, ArrowRight: -1 }[event.key];
    if (!direction) return;
    event.preventDefault();
    width = clampWidth(width + direction * KEY_STEP);
    saveWidth();
  }

  function resetScroll() {
    if (body) body.scrollTop = 0;
  }

  function togglePin(key: string) {
    pinned = pinned.includes(key)
      ? pinned.filter((k) => k !== key)
      : [...pinned, key];
  }

  const numeric = (value: string | undefined) =>
    value !== undefined && value.trim() !== "" && Number.isFinite(+value);
  const format = (value: string | undefined) =>
    numeric(value) ? String(+Number(value).toFixed(2)) : (value ?? "—");
  const percent = (seconds: number, duration: number) =>
    `${Math.max(0, Math.min(100, (100 * seconds) / Math.max(duration, EPSILON)))}%`;
  const fieldLabel = (key: string) =>
    key.includes(" ")
      ? key
      : key
          .split(".")
          .pop()!
          .replace(/([A-Z])/g, " $1")
          .replace(/^./, (letter) => letter.toUpperCase());

  function laneName(index: TelemetryIndex, id: string | undefined) {
    return index.lanes.find((lane) => lane.id === id)?.label ?? "Command";
  }

  function chooseLane(
    runId: number,
    index: TelemetryIndex,
    lane: TelemetryIndex["lanes"][number],
    start: number,
  ) {
    selectedLane[runId] = lane.id;
    const owned = index.devices.find((device) =>
      lane.definition.includes(device.name),
    );
    if (owned) selectedDevice[runId] = owned.name;
    playback.seek(start);
  }

  function inspectGraph(event: Event & { currentTarget: HTMLInputElement }) {
    playback.seek(parseFloat(event.currentTarget.value));
  }
</script>

<svelte:window
  onpointerup={() => (scrub = null)}
  onpointercancel={() => (scrub = null)}
  onblur={() => (scrub = null)}
/>

{#snippet rows(
  values: Record<string, string>,
  keys: string[],
  fullName = false,
)}
  {#each keys as key (key)}
    <button
      type="button"
      class="data"
      title={`${key} · ${values[key] ?? "No reading yet"}`}
      onclick={() => togglePin(key)}
    >
      <Pin
        size={12}
        class={pinned.includes(key) ? "text-primary" : "opacity-40"}
      />
      <span>{fullName ? key : fieldLabel(key)}</span>
      <b>{format(values[key])}</b>
    </button>
  {:else}
    <p class="px-2 py-1 text-xs text-body">No matching channels</p>
  {/each}
{/snippet}

{#snippet runView(
  runId: number,
  sim: SimData,
  index: TelemetryIndex,
  values: Record<string, string>,
)}
  {@const tracks = sim.telemetry!}
  {@const device =
    index.devices.find((d) => d.name === selectedDevice[runId]) ??
    index.devices[0]}
  {#if device}
    {@const graph = mechanismGraph(
      tracks[device.actual],
      tracks[device.target],
      sim.duration,
    )}
    {@const owner = values["ivy.owner.mechanism." + device.name]}
    <PanelSection title="Mechanisms" count={index.devices.length}>
      {#each index.devices as d (d.name)}
        <button
          type="button"
          class="device hover:bg-body/10"
          aria-pressed={device === d}
          onclick={() => (selectedDevice[runId] = d.name)}
        >
          <span class="flex items-center gap-1.5">
            <em class={device === d ? "bg-primary" : "bg-body/30"}></em>
            {d.name}
          </span>
          <b>{format(values[d.actual])} / {format(values[d.target])}</b>
        </button>
      {/each}
      {#if graph}
        {@const key = `${runId}:${device.name}`}
        {@const seconds = windowSeconds[key] ?? 0}
        {@const range = graphWindow(
          sim.duration,
          scrub?.key === key ? scrub.time : playback.time,
          seconds,
        )}
        <div class="mx-2 my-1 flex items-center gap-1.5 text-[11px] text-body">
          <span class="w-3 border-t-2 border-primary"></span>
          {device.velocity ? "Velocity" : "Position"}
          <span class="ml-auto w-3 border-t-2 border-dashed border-body"></span>
          Target
        </div>
        <div
          class="relative mx-2 mb-1 h-24 rounded-lg bg-body/8 focus-within:ring-1 focus-within:ring-primary"
        >
          <svg
            viewBox={range.viewBox}
            preserveAspectRatio="none"
            class="absolute inset-0 size-full overflow-hidden"
            aria-label={`${device.name} measured response and target`}
          >
            <path
              d={graph.target}
              fill="none"
              class="stroke-body"
              stroke-width="1.5"
              stroke-dasharray="6 4"
              vector-effect="non-scaling-stroke"
            />
            <path
              d={graph.actual}
              fill="none"
              class="stroke-primary"
              stroke-width="2"
              vector-effect="non-scaling-stroke"
            />
            <line
              x1={(1000 * playback.time) / sim.duration}
              x2={(1000 * playback.time) / sim.duration}
              y1="0"
              y2="100"
              class="stroke-heading"
              stroke-width="1.5"
              vector-effect="non-scaling-stroke"
            />
          </svg>
          <input
            type="range"
            class="absolute inset-0 size-full cursor-ew-resize opacity-0"
            aria-label="Inspect graph"
            min={range.start}
            max={range.end}
            onpointerdown={() => (scrub = { key, time: playback.time })}
            step="0.001"
            value={playback.time}
            oninput={inspectGraph}
          />
        </div>
        <div class="mx-2 flex justify-between font-mono text-[10px] text-body">
          <span>{range.start.toFixed(1)} s</span>
          {#if playback.time <= sim.duration}
            <span class="text-heading">{playback.time.toFixed(2)} s</span>
          {/if}
          <span>{range.end.toFixed(1)} s</span>
        </div>
        <div
          role="group"
          aria-label={`${device.name} graph time window`}
          class="mx-2 my-1 grid grid-cols-4 gap-0.5 text-[11px]"
        >
          {#each windowOptions as option (option)}
            <button
              type="button"
              aria-pressed={seconds === option}
              title={option
                ? `Follow playback in a ${option}-second window`
                : "Full recording"}
              class={[
                "h-[22px] rounded-md",
                seconds === option
                  ? "bg-primary text-white"
                  : "text-body hover:bg-body/10",
              ]}
              onclick={() => {
                windowSeconds[key] = option;
                console.info(
                  `[viewer] graph ${key}: ${option ? option + " s" : "full recording"}`,
                );
              }}>{option ? option + " s" : "Full"}</button
            >
          {/each}
        </div>
      {/if}
      {@render rows(values, [device.error, device.prefix + "power"])}
      <div class="device">
        <span>Owner</span>
        <b
          >{owner && owner !== "absent"
            ? `#${owner} ${laneName(index, owner)}`
            : "Unassigned"}</b
        >
      </div>
      {#key device.name}
        <PanelSection title={`${device.name} details`} open={false}>
          {@render rows(values, device.details)}
          <PanelSection title="Setup & gains" open={false}>
            {@render rows(values, device.setup)}
          </PanelSection>
        </PanelSection>
      {/key}
    </PanelSection>
  {/if}

  {#if index.lanes.length}
    {@const laneId = selectedLane[runId] ?? index.lanes[0].id}
    {@const owners = new Set(
      index.devices.map((d) => values["ivy.owner.mechanism." + d.name]),
    )}
    <PanelSection title="Ivy commands" count={index.lanes.length}>
      <div class="mx-2 mb-1 flex flex-wrap gap-x-2 text-[10px] text-body">
        {#each Object.entries(STATE_COLORS) as [state, color] (state)}
          <span class="flex items-center gap-1"
            ><em style:background={color}></em>{state}</span
          >
        {/each}
      </div>
      {#each index.lanes as lane (lane.id)}
        <div class="lane" class:owned={owners.has(lane.id)}>
          <button
            type="button"
            class="truncate text-left hover:text-heading"
            style:padding-left={`${lane.depth * 6}px`}
            title={lane.definition}
            onclick={() =>
              chooseLane(runId, index, lane, lane.spans[0]?.start ?? 0)}
            >{lane.depth ? "↳ " : ""}{lane.label}</button
          >
          <div class="bar">
            {#each lane.spans as span, i (i)}
              <button
                type="button"
                aria-label={`#${lane.id} ${span.state} ${span.start.toFixed(3)} s`}
                title={`#${lane.id} · ${span.raw} · ${span.start.toFixed(3)} – ${span.end.toFixed(3)} s`}
                style:background={STATE_COLORS[span.state]}
                style:left={percent(span.start, sim.duration)}
                style:width={percent(span.end - span.start, sim.duration)}
                onclick={() => chooseLane(runId, index, lane, span.start)}
              ></button>
            {/each}
            <i style:left={percent(playback.time, sim.duration)}></i>
          </div>
        </div>
      {/each}
      <div class="mx-2 mt-1 font-mono text-[11px] text-body">
        #{laneId}
        {laneName(index, laneId)} ·
        <span class="text-heading"
          >{values["ivy.state." + laneId] ?? "unseen"}</span
        >
      </div>
    </PanelSection>
  {/if}

  {#if index.robot.length}
    <PanelSection title="Robot" count={index.robot.length}>
      {@render rows(values, index.robot)}
    </PanelSection>
  {/if}
  {#if index.pedro.length}
    <PanelSection
      title="Pedro"
      count={index.pedro.reduce((n, [, keys]) => n + keys.length, 0)}
      open={false}
    >
      {#each index.pedro as [group, keys] (group)}
        <PanelSection title={group} count={keys.length}>
          {@render rows(values, keys)}
        </PanelSection>
      {/each}
    </PanelSection>
  {/if}
  {#each gamepadsIn(values) as name (name)}
    <PanelSection
      title={name.replace("gamepad", "Gamepad ")}
      open={name === "gamepad1"}
    >
      <GamepadView pad={gamepadAt(values, name)} />
    </PanelSection>
  {/each}
  {#if index.other.length}
    <PanelSection title="Other" count={index.other.length} open={false}>
      {@render rows(values, index.other, true)}
    </PanelSection>
  {/if}
{/snippet}

<div class="relative flex min-h-0 shrink-0" style={`width: ${width}px`}>
  <!-- svelte-ignore a11y_no_noninteractive_tabindex, a11y_no_noninteractive_element_interactions -->
  <div
    role="separator"
    aria-orientation="vertical"
    aria-label="Resize telemetry panel"
    aria-valuemin={MIN_WIDTH}
    aria-valuemax={MAX_WIDTH}
    aria-valuenow={width}
    tabindex="0"
    class={[
      "group absolute inset-y-0 -left-2 z-10 flex w-2 cursor-col-resize touch-none justify-center outline-none",
    ]}
    onpointerdown={startDrag}
    onpointermove={drag}
    onpointerup={endDrag}
    onpointercancel={endDrag}
    onkeydown={nudge}
  >
    <span
      class={[
        "h-full w-0.5 rounded-full transition group-hover:bg-body/40 group-focus-visible:bg-body/40",
        dragging ? "bg-body/60" : "bg-transparent",
      ]}
    ></span>
  </div>
  <aside
    class="telemetry flex min-h-0 w-full flex-col gap-1 overflow-hidden rounded-xl bg-body/10 p-2"
    aria-label="Robot telemetry"
  >
    <div class="flex items-center justify-between px-1">
      <h2 class="text-sm font-semibold text-heading">Telemetry</h2>
      {#if logs.length}
        <div class="flex">
          <IconButton
            size="sm"
            label="Previous command change"
            disabled={!moments.length}
            onclick={() =>
              playback.seek(
                moments.filter((s) => s < playback.time - EPSILON).at(-1) ?? 0,
              )}><ChevronLeft /></IconButton
          >
          <IconButton
            size="sm"
            label="Next command change"
            disabled={!moments.length}
            onclick={() =>
              playback.seek(
                moments.find((s) => s > playback.time + EPSILON) ??
                  playback.duration,
              )}><ChevronRight /></IconButton
          >
          <IconButton
            size="sm"
            label="Search channels"
            active={searching}
            onclick={() => {
              searching = !searching;
              query = "";
              recentOnly = false;
              resetScroll();
            }}
          >
            {#if searching}<X />{:else}<Search />{/if}
          </IconButton>
          <IconButton
            size="sm"
            label="All channels"
            active={showAll}
            onclick={() => {
              showAll = !showAll;
              resetScroll();
            }}><List /></IconButton
          >
        </div>
      {/if}
    </div>
    {#if searching}
      <input
        class={fieldClass}
        placeholder="Find a channel…"
        aria-label="Find a channel"
        bind:value={query}
        oninput={resetScroll}
      />
      <label class="flex items-center gap-2 px-1 py-1 text-xs text-body">
        <input
          type="checkbox"
          class={checkboxClass}
          bind:checked={recentOnly}
        />
        Changed in last 250 ms
      </label>
    {/if}

    {#if pinned.length && logs.length}
      <div class="max-h-32 overflow-y-auto">
        <PanelSection title="Pinned" count={pinned.length}>
          {#each logs as { run } (run.id)}
            {@render rows(telemetryAt(run.sim, playback.time), pinned, true)}
          {/each}
        </PanelSection>
      </div>
    {/if}

    <div
      class="flex min-h-0 flex-1 flex-col gap-1 overflow-y-auto"
      bind:this={body}
    >
      {#each logs as { run, index } (run.id)}
        {@const values = telemetryAt(run.sim, playback.time)}
        {#if showAll || searching}
          {@const needle = query.trim().toLowerCase()}
          {@const matches = index.keys.filter(
            (key) =>
              key.toLowerCase().includes(needle) &&
              (!recentOnly ||
                changedRecently(run.sim.telemetry![key], playback.time)),
          )}
          <PanelSection title={run.label} count={matches.length}>
            {@render rows(values, matches, true)}
          </PanelSection>
        {:else}
          <PanelSection title={run.label} count={index.keys.length}>
            <div class="pl-1">
              {@render runView(run.id, run.sim, index, values)}
            </div>
          </PanelSection>
        {/if}
      {/each}
      {#if logs.length === 0}
        <p class="px-2 py-1 text-xs text-body">
          Add a robot log (.run.jsonl) to see its telemetry at the playhead.
        </p>
      {/if}
    </div>
  </aside>
</div>

<style>
  .telemetry {
    container-type: inline-size;
  }
  .device,
  .data,
  .lane {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 5px;
    width: 100%;
    padding: 1px 8px;
    border-radius: 4px;
    color: var(--body);
    font: 11px/1.5 var(--font-mono);
    font-variant-numeric: tabular-nums;
  }
  b,
  .owned,
  .device[aria-pressed="true"] {
    color: var(--heading);
    font-weight: 400;
  }
  .data {
    flex-wrap: wrap;
    gap: 0 4px;
    text-align: left;
  }
  .data:hover {
    background: color-mix(in srgb, var(--body) 10%, transparent);
  }
  .data span {
    max-width: calc(100% - 18px);
    overflow-wrap: anywhere;
  }
  .data b {
    margin-left: auto;
    overflow-wrap: anywhere;
  }
  .lane {
    display: grid;
    grid-template-columns: minmax(0, 72px) minmax(0, 1fr);
    padding-block: 0;
  }
  .bar {
    position: relative;
    height: 18px;
    background: linear-gradient(to right, var(--border) 1px, transparent 1px) 0
      0 / 25% 100%;
  }
  .bar button {
    position: absolute;
    top: 4px;
    height: 10px;
    min-width: 3px;
    border-radius: 2px;
  }
  .bar button:hover {
    outline: 1px solid var(--heading);
  }
  i {
    position: absolute;
    top: 0;
    bottom: 0;
    width: 1px;
    background: var(--heading);
    pointer-events: none;
  }
  em {
    display: inline-block;
    width: 6px;
    height: 6px;
    border-radius: 2px;
  }
  @container (max-width: 212px) {
    .device {
      flex-wrap: wrap;
    }
    .device b {
      margin-left: auto;
    }
    .lane {
      grid-template-columns: 52px 1fr;
    }
  }
</style>
