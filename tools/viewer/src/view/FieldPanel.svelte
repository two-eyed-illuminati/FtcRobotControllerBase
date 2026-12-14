<script lang="ts">
  import { FIELD_SIZE, type ColorScheme } from "../config/defaults";
  import { robotConfigOf } from "../io";
  import { sampleAt } from "../sim/simData";
  import { DEFAULT_SETTINGS } from "../config";
  import { generateGhostPathPoints, generateOnionLayers } from "../model/sweep";
  import { flattenToAtomicSegments } from "../utils/pathTraversal";
  import { useFeed, useOptions, usePlayback } from "../state/viewer.svelte";
  import { surfaceClass } from "../lib/components/ui/styles";
  import FieldMapImage from "../lib/components/FieldMapImage.svelte";
  import FieldLoadingOverlay from "../lib/components/FieldLoadingOverlay.svelte";
  import RobotSprite from "../lib/components/RobotSprite.svelte";
  import PathStrokes from "./scene/PathStrokes.svelte";
  import PathMarkers from "./scene/PathMarkers.svelte";
  import HeadingArrows from "./scene/HeadingArrows.svelte";
  import TelemetryPanel from "./TelemetryPanel.svelte";
  import PlaybackBar from "./PlaybackBar.svelte";
  import { polylinePath } from "./scene/svgPath";
  import { FIELD_POINT_COLOR, GHOST_COLOR } from "./scene/colors";
  import { fieldMapSource } from "./fieldMap";
  import { editPose, fieldPoint, playbackPose } from "./pose";
  import { createViewport } from "./viewport";

  interface Props {
    scheme: ColorScheme;
  }

  let { scheme }: Props = $props();

  const feed = useFeed();
  const options = useOptions();
  const playback = usePlayback();

  const MIN_ZOOM = 1;
  const MAX_ZOOM = 12;
  let view = $state({ zoom: 1, panX: 0, panY: 0 });
  let panning: { x: number; y: number } | null = $state(null);

  let stageWidth = $state(FIELD_SIZE);
  let stageHeight = $state(FIELD_SIZE);
  let pixels = $derived(
    Math.max(1, Math.floor(Math.min(stageWidth, stageHeight) - 16)),
  );
  let viewport = $derived(createViewport(pixels));
  let { x, y } = $derived(viewport);

  let doc = $derived(feed.shownDoc);
  let robot = $derived(doc?.robot ?? robotConfigOf(DEFAULT_SETTINGS));
  let allSegments = $derived(
    doc ? flattenToAtomicSegments(doc.startPoint, doc.lines) : [],
  );
  let shownSegments = $derived(
    allSegments.filter(
      (segment) => !options.hiddenPathIds.has(segment.line.id),
    ),
  );
  let ghost = $derived(
    doc && options.showSwept
      ? generateGhostPathPoints(doc.startPoint, doc.lines, robot.rWidth, 50)
      : [],
  );
  let footprints = $derived(
    doc && options.showFootprints
      ? generateOnionLayers(
          doc.startPoint,
          doc.lines,
          robot.rLength,
          robot.rWidth,
          Math.max(1, options.footprintSpacing),
        ).filter((layer) => !options.hiddenPathIds.has(layer.lineId))
      : [],
  );

  let pose = $derived(options.testPose);
  let displayedPose = $derived(
    pose ??
      (playback.sample || (options.showRobotAtStart && doc)
        ? playbackPose(playback.sample, doc?.startPoint)
        : null),
  );
  let field: HTMLDivElement;
  let gesture: "place" | "rotate" | null = null;
  let handleDistance = $derived(robot.rLength / 2 + 6);
  let trace = $derived(
    feed.shownSim && options.showTrace
      ? feed.shownSim.samples.x.map((px, i) => ({
          x: px,
          y: feed.shownSim!.samples.y[i],
        }))
      : [],
  );

  let shownRuns = $derived(feed.runs.filter((run) => run.visible));
  let runTraces = $derived(
    shownRuns.map((run) => ({
      run,
      points: run.sim.samples.x.map((px, i) => ({
        x: px,
        y: run.sim.samples.y[i],
      })),
    })),
  );
  let runSamples = $derived(
    shownRuns.map((run) => ({ run, sample: sampleAt(run.sim, playback.time) })),
  );

  let fieldMapSrc = $derived(
    fieldMapSource({ ...DEFAULT_SETTINGS, fieldMap: options.fieldMap }, scheme),
  );
  let loadedFieldMap = $state("");
  let loadedRobotImage = $state("");
  const robotImageSrc = "/robot.png";
  let assetsReady = $derived(
    loadedFieldMap === fieldMapSrc &&
      (!displayedPose || loadedRobotImage === robotImageSrc),
  );

  function onWheel(event: WheelEvent) {
    event.preventDefault();
    const zoom = Math.min(
      MAX_ZOOM,
      Math.max(MIN_ZOOM, view.zoom * Math.exp(-event.deltaY * 0.002)),
    );
    const rect = field.getBoundingClientRect();
    const ratio = zoom / view.zoom;
    const centerX = rect.left + rect.width / 2;
    const centerY = rect.top + rect.height / 2;
    view = {
      zoom,
      panX: view.panX + (event.clientX - centerX) * (1 - ratio),
      panY: view.panY + (event.clientY - centerY) * (1 - ratio),
    };
    if (zoom === MIN_ZOOM) resetView();
  }

  function onPointerDown(event: PointerEvent) {
    if (event.button !== 0 || !event.isPrimary) return;
    const stage = event.currentTarget as HTMLElement;
    stage.setPointerCapture(event.pointerId);
    if (
      pose &&
      !event.shiftKey &&
      event.target instanceof Element &&
      field.contains(event.target)
    ) {
      gesture = event.target.closest("[data-turn]") ? "rotate" : "place";
      if (gesture === "place") onPointerMove(event);
      return;
    }
    panning = { x: event.clientX - view.panX, y: event.clientY - view.panY };
  }

  function onPointerMove(event: PointerEvent) {
    if (!event.isPrimary) return;
    if (gesture && pose) {
      editPose(pose, fieldPoint(field.getBoundingClientRect(), event), gesture);
      return;
    }
    if (!panning) return;
    view = {
      ...view,
      panX: event.clientX - panning.x,
      panY: event.clientY - panning.y,
    };
  }

  function endGesture() {
    if (gesture && pose)
      console.info("[viewer] pose edited", gesture, $state.snapshot(pose));
    gesture = null;
    panning = null;
  }

  function resetView() {
    view = { zoom: 1, panX: 0, panY: 0 };
  }
</script>

<main
  class={[
    surfaceClass,
    "grid min-h-0 gap-2 p-2",
    pose
      ? "grid-cols-1 grid-rows-1"
      : "grid-cols-[minmax(0,1fr)_auto] grid-rows-[minmax(0,1fr)_auto]",
  ]}
>
  <!-- svelte-ignore a11y_no_static_element_interactions -->
  <div
    class={[
      "relative flex min-h-0 flex-1 items-center justify-center overflow-hidden rounded-xl bg-body/10",
      panning
        ? "cursor-grabbing"
        : pose
          ? "cursor-crosshair touch-none"
          : "cursor-grab",
    ]}
    bind:clientWidth={stageWidth}
    bind:clientHeight={stageHeight}
    onwheel={onWheel}
    onpointerdown={onPointerDown}
    onpointermove={onPointerMove}
    onpointerup={endGesture}
    onlostpointercapture={endGesture}
    ondblclick={pose ? undefined : resetView}
  >
    <div
      bind:this={field}
      data-field
      class="relative overflow-clip rounded-lg bg-base select-none"
      role="img"
      aria-label="Field with exported path"
      style={`width: ${pixels}px; height: ${pixels}px; transform: translate(${view.panX}px, ${view.panY}px) scale(${view.zoom});`}
    >
      <FieldMapImage
        src={fieldMapSrc}
        fieldMapName={options.fieldMap}
        onSettled={() => (loadedFieldMap = fieldMapSrc)}
      />

      {#if displayedPose}
        <RobotSprite
          xy={{ x: x(displayedPose.x), y: y(displayedPose.y) }}
          heading={-displayedPose.headingDeg}
          widthPx={x(robot.rLength)}
          heightPx={x(robot.rWidth)}
          src={robotImageSrc}
          onImageSettled={() => (loadedRobotImage = robotImageSrc)}
        />
      {/if}
      {#if pose}
        <svg
          class="absolute inset-0 z-40"
          width={pixels}
          height={pixels}
          viewBox={`0 0 ${FIELD_SIZE} ${FIELD_SIZE}`}
          aria-hidden="true"
        >
          <g
            transform={`translate(${pose.x} ${FIELD_SIZE - pose.y})`}
            stroke="#ff69ac"
            fill="none"
            stroke-width=".6"
          >
            <path d={`M${-pose.x} 0 H0 V${pose.y}`} stroke-dasharray="1 1" />
            <g transform={`rotate(${-pose.headingDeg})`}>
              <rect
                x={-robot.rLength / 2}
                y={-robot.rWidth / 2}
                width={robot.rLength}
                height={robot.rWidth}
                rx=".7"
              />
              <path d={`M0 0 H${handleDistance}`} />
              <circle
                cx={handleDistance}
                r="1.9"
                fill="var(--color-primary)"
                stroke="white"
              />
              <circle
                data-turn
                cx={handleDistance}
                r="4.5"
                fill="transparent"
                stroke="none"
                class="cursor-grab"
              />
            </g>
            <circle r="1" fill="white" />
          </g>
        </svg>
      {/if}
      {#if feed.doc}
        {#if doc}
          <svg
            class="pointer-events-none absolute inset-0 z-15"
            viewBox={`0 0 ${FIELD_SIZE} ${FIELD_SIZE}`}
            width={pixels}
            height={pixels}
            aria-hidden="true"
          >
            <g transform={`matrix(1 0 0 -1 0 ${FIELD_SIZE})`}>
              {#each doc.fieldPoints as point, i (i)}
                <circle
                  cx={point.x}
                  cy={point.y}
                  r={(Math.max(0.6, point.radius ?? 2.2) * FIELD_SIZE) / pixels}
                  fill={point.color || FIELD_POINT_COLOR}
                  opacity={Math.max(0, Math.min(1, point.opacity ?? 1))}
                />
              {/each}
            </g>
          </svg>
        {/if}

        {#each runSamples as { run, sample: runSample } (run.id)}
          <RobotSprite
            xy={{ x: x(runSample.x), y: y(runSample.y) }}
            heading={-(runSample.heading * 180) / Math.PI}
            widthPx={x(robot.rLength)}
            heightPx={x(robot.rWidth)}
            src={robotImageSrc}
            opacity={0.55}
          />
        {/each}

        <svg
          class="pointer-events-none absolute inset-0 z-30"
          viewBox={`0 0 ${FIELD_SIZE} ${FIELD_SIZE}`}
          width={pixels}
          height={pixels}
          aria-hidden="true"
        >
          <g transform={`matrix(1 0 0 -1 0 ${FIELD_SIZE})`}>
            {#if ghost.length >= 3}
              <path
                d={polylinePath(ghost, true)}
                fill={GHOST_COLOR}
                stroke={GHOST_COLOR}
                stroke-width={0.5}
                opacity={0.15}
              />
            {/if}
            {#each footprints as layer, index (index)}
              <path
                d={polylinePath(layer.corners, true)}
                fill="none"
                stroke="#dc2626"
                stroke-width={0.28}
                opacity={0.9}
              />
            {/each}
            {#if trace.length > 1}
              <path
                d={polylinePath(trace, false)}
                fill="none"
                stroke="#f59e0b"
                stroke-width={0.5}
                stroke-dasharray="1.5 1"
                opacity={0.9}
              />
            {/if}
            {#each runTraces as { run, points } (run.id)}
              {#if points.length > 1}
                <path
                  d={polylinePath(points, false)}
                  fill="none"
                  stroke={run.color}
                  stroke-width={0.5}
                  opacity={0.9}
                />
              {/if}
            {/each}
            {#each runSamples as { run, sample: runSample } (run.id)}
              <circle
                cx={runSample.x}
                cy={runSample.y}
                r={1.2}
                fill={run.color}
              />
            {/each}
            <PathStrokes segments={shownSegments} />
            {#if options.showHeadings}
              <HeadingArrows all={allSegments} shown={shownSegments} />
            {/if}
            {#if doc}
              <PathMarkers
                startPoint={doc.startPoint}
                segments={shownSegments}
                showControlPoints={options.showControlPoints}
              />
            {/if}
          </g>
        </svg>
      {/if}

      {#if !assetsReady}
        <FieldLoadingOverlay />
      {/if}
    </div>
  </div>
  {#if !pose}
    <TelemetryPanel />
    <div class="col-span-2"><PlaybackBar /></div>
  {/if}
</main>
