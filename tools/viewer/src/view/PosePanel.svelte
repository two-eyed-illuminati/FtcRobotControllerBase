<script lang="ts">
  import { ArrowRight, RotateCcw, Copy, Check } from "@lucide/svelte";
  import type { StartPose } from "../types";
  import { onDestroy } from "svelte";
  import IconButton from "../lib/components/ui/IconButton.svelte";
  import { fieldClass } from "../lib/components/ui/styles";
  import { FIELD_SIZE } from "../config/defaults";
  let { pose = $bindable(), reset }: { pose: StartPose; reset: () => void } =
    $props();
  const axes = ["x", "y"] as const;
  let heading = $derived(((pose.headingDeg % 360) + 360) % 360);
  let copied = $state(false);
  let manual = $state(false);
  let timer: ReturnType<typeof setTimeout>;
  onDestroy(() => clearTimeout(timer));
  let code = $derived(
    `new Pose(${pose.x}, ${pose.y}, Math.toRadians(${pose.headingDeg}))`,
  );

  async function copy() {
    try {
      await navigator.clipboard.writeText(code);
      manual = false;
      copied = true;
      clearTimeout(timer);
      timer = setTimeout(() => (copied = false), 1500);
    } catch (error) {
      console.warn(
        "[viewer] clipboard unavailable, showing Java for manual copy",
        error,
      );
      manual = true;
    }
  }

  function updateNumber(
    key: "x" | "y" | "headingDeg",
    input: HTMLInputElement,
  ) {
    if (input.validity.valid && Number.isFinite(input.valueAsNumber)) {
      pose[key] = input.valueAsNumber;
    }
  }

  const button =
    "flex items-center justify-center gap-1.5 rounded-lg h-8 text-xs font-medium transition";
</script>

<div class="overflow-y-auto px-1 text-sm">
  <section aria-label="Pose" class="flex flex-col gap-3 px-1 py-2">
    <div class="flex gap-2">
      {#each axes as k (k)}
        <label class="flex-1 min-w-0 text-xs font-medium"
          >{k.toUpperCase()} <span class="text-body">(in)</span>
          <input
            class={[fieldClass, "mt-1"]}
            type="number"
            min="0"
            max={FIELD_SIZE}
            step="any"
            value={pose[k]}
            oninput={(e) => updateNumber(k, e.currentTarget)}
            onblur={(e) => (e.currentTarget.valueAsNumber = pose[k])}
          />
        </label>
      {/each}
    </div>
    <label class="flex items-center justify-between text-xs font-medium"
      >Heading (°)
      <input
        class={[fieldClass, "w-21!"]}
        type="number"
        step="any"
        value={pose.headingDeg}
        oninput={(e) => updateNumber("headingDeg", e.currentTarget)}
        onblur={(e) => (e.currentTarget.valueAsNumber = pose.headingDeg)}
      />
    </label>
    <input
      aria-label="Rotate robot"
      class="w-full cursor-pointer"
      type="range"
      min="0"
      max="360"
      value={pose.headingDeg === 360 ? 360 : heading}
      oninput={(e) => (pose.headingDeg = +e.currentTarget.value)}
    />
    <div class="grid grid-cols-4 gap-1">
      {#each [0, 90, 180, 270] as h (h)}
        <button
          class={[
            button,
            "gap-0.5! border",
            heading === h
              ? "border-heading bg-heading text-(color:--base)! font-semibold!"
              : "border-border text-heading hover:bg-body/10",
          ]}
          aria-label={h + "° " + ["right", "up", "left", "down"][h / 90]}
          aria-pressed={heading === h}
          onclick={() => (pose.headingDeg = h)}
        >
          {h}°<ArrowRight
            size={14}
            style={"transform:rotate(" + -h + "deg)"}
            aria-hidden="true"
          />
        </button>
      {/each}
    </div>
    <div class="flex items-center gap-2">
      <button
        class={[button, "w-full bg-primary text-white hover:brightness-110"]}
        title={code}
        onclick={copy}
        >{#if copied}<Check size={15} />Copied{:else}<Copy size={14} />Copy Java{/if}</button
      >
      <IconButton label="Reset to playback pose" onclick={reset}
        ><RotateCcw /></IconButton
      >
    </div>
    {#if manual}<input
        aria-label="Copy Java manually"
        class={fieldClass}
        value={code}
        readonly
        onclick={(e) => e.currentTarget.select()}
      />{/if}
    <p class="text-xs text-body">
      Click the field to place the robot. Drag the pink handle to turn it.
    </p>
  </section>
</div>
