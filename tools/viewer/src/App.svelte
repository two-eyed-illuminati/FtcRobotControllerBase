<script lang="ts">
  import { onMount } from "svelte";
  import StatusBar from "./view/StatusBar.svelte";
  import LayersPanel from "./view/LayersPanel.svelte";
  import FieldPanel from "./view/FieldPanel.svelte";
  import {
    PathFeed,
    Playback,
    ViewOptions,
    provideViewer,
  } from "./state/viewer.svelte";
  import { Theme } from "./state/theme.svelte";

  const feed = new PathFeed();
  const options = new ViewOptions();
  const theme = new Theme();
  const playback = new Playback(feed);
  provideViewer(feed, options, playback);

  onMount(() => void feed.start());
</script>

<div class="flex h-screen w-screen flex-col pt-14">
  <StatusBar {theme} />
  <div class="viewer-grid min-h-0 flex-1 gap-3 p-3">
    <LayersPanel />
    <FieldPanel scheme={theme.resolved} />
  </div>
</div>
