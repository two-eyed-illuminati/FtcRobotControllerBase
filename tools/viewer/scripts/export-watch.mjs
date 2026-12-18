import { spawn, spawnSync } from "node:child_process";
import {
  existsSync,
  mkdirSync,
  readFileSync,
  readdirSync,
  renameSync,
  rmSync,
  statSync,
  watch,
  writeFileSync,
} from "node:fs";
import { createInterface } from "node:readline";
import { homedir, tmpdir } from "node:os";
import {
  basename,
  delimiter,
  dirname,
  join,
  relative,
  resolve,
} from "node:path";

import {
  EXPORTING_FILE,
  EXPORTS_DIR,
  SELECTED_FILE,
  listAutos,
  ppFileFor,
  readSelected,
} from "../server/autos.ts";

const repoRoot = resolve(import.meta.dirname, "../../..");
const lockedFile = process.env.PP_FILE
  ? resolve(repoRoot, process.env.PP_FILE)
  : null;
const exportsDir = resolve(repoRoot, EXPORTS_DIR);
const selectedMarker = join(exportsDir, SELECTED_FILE);
const exportingMarker = join(exportsDir, EXPORTING_FILE);
const classpathCache = join(exportsDir, ".export-classpath");
const printCpScript = resolve(import.meta.dirname, "printcp.gradle");
const autoDir = resolve(
  repoRoot,
  "TeamCode/src/main/java/org/firstinspires/ftc/teamcode/auto",
);
const workerSource = resolve(import.meta.dirname, "ExportWorker.java");
const sourceRoots = ["TeamCode/src", "FtcRobotController/src"].map((p) =>
  resolve(repoRoot, p),
);
const gradleDirs = [repoRoot, resolve(repoRoot, "TeamCode")];
const gradleNames = new Set([
  "build.gradle",
  "build.common.gradle",
  "build.dependencies.gradle",
  "settings.gradle",
  "gradle.properties",
]);
const sourceExtensions = [".java", ".kt", ".xml"];
const debounceMs = 12;

const env = { ...process.env };
env.ANDROID_HOME ||= join(homedir(), "Library/Android/sdk");
const classesDir = join(tmpdir(), `pedro-viewer-classes-${process.pid}`);

const COMMAND_TIMEOUT_MS = 180_000;

const log = (message) => console.log(`[export] ${message}`);

function run(command, args, label) {
  const started = performance.now();
  const result = spawnSync(command, args, {
    cwd: repoRoot,
    env,
    encoding: "utf8",
    maxBuffer: 64 * 1024 * 1024,
    timeout: COMMAND_TIMEOUT_MS,
  });
  const seconds = ((performance.now() - started) / 1000).toFixed(1);
  const timedOut = result.error?.code === "ETIMEDOUT";
  const output = timedOut
    ? `${label} did not finish within ${COMMAND_TIMEOUT_MS / 1000}s and was stopped.`
    : `${result.stdout ?? ""}${result.stderr ?? ""}`.trim();
  log(
    `${label}: ${result.status === 0 ? "ok" : `FAILED (exit ${result.status})`} in ${seconds}s`,
  );
  return { ok: result.status === 0, output };
}

const ppFileOf = (name) => lockedFile ?? ppFileFor(repoRoot, name);

function publish(ppFile, tmpPp, output) {
  const tmpSim = `${tmpPp}.sim.json`;
  if (existsSync(tmpSim)) renameSync(tmpSim, `${ppFile}.sim.json`);
  else rmSync(`${ppFile}.sim.json`, { force: true });
  renameSync(tmpPp, ppFile);
  rmSync(`${ppFile}.error`, { force: true });
  log(`wrote ${ppFile} (${statSync(ppFile).size} bytes)`);
  for (const line of output.split("\n")) {
    if (/^(Simulated|Sim warning|Timings|Reused route)/.test(line)) log(line);
  }
}

function reportFailure(ppFile, output) {
  mkdirSync(dirname(ppFile), { recursive: true });
  writeFileSync(`${ppFile}.error`, output || "Export failed with no output.");
  console.error(
    `[export] export failed; the viewer keeps the last good path\n${output}`,
  );
}

function refreshClasspath() {
  const result = run(
    "./gradlew",
    [
      "-q",
      "-I",
      printCpScript,
      ":TeamCode:compileDebugJavaWithJavac",
      ":TeamCode:printExportCp",
    ],
    "gradle compile and classpath",
  );
  const line = result.output.split("\n").find((l) => l.startsWith("CP="));
  if (!result.ok || !line)
    throw new Error(
      `Could not prepare the export classpath.\n${result.output}`,
    );
  writeFileSync(classpathCache, line.slice(3));
  log(`cached classpath: ${line.slice(3).split(delimiter).length} entries`);
}

function classpathStaleReason() {
  if (!existsSync(classpathCache)) return "no cached classpath";
  const cachedAt = statSync(classpathCache).mtimeMs;
  for (const dir of gradleDirs) {
    for (const name of gradleNames) {
      const file = join(dir, name);
      if (existsSync(file) && statSync(file).mtimeMs > cachedAt)
        return `${relative(repoRoot, file)} is newer than the cached classpath`;
    }
  }
  const missing = readFileSync(classpathCache, "utf8")
    .split(delimiter)
    .find((entry) => !existsSync(entry));
  return missing ? `classpath entry is missing: ${missing}` : null;
}

let worker;
let needsGradle = true;

function stopWorker() {
  worker?.child.kill();
  worker = undefined;
}

function startWorker() {
  const classpath = readFileSync(classpathCache, "utf8");
  const child = spawn("java", [workerSource, classesDir, classpath], {
    cwd: repoRoot,
    env,
    stdio: ["pipe", "pipe", "inherit"],
  });
  const lines = createInterface({ input: child.stdout });
  child.on("error", (error) => log(`worker failed: ${error.message}`));
  child.stdin.on("error", (error) =>
    log(`worker input failed: ${error.message}`),
  );
  return { child, replies: lines[Symbol.asyncIterator]() };
}

async function exportFor(changed, name) {
  const ppFile = ppFileOf(name);
  const tmpPp = `${ppFile}.tmp`;
  const sharedChange = [...changed].some(
    (file) =>
      file !== selectedMarker &&
      (dirname(file) !== autoDir ||
        !file.endsWith(".java") ||
        !existsSync(file)),
  );
  const stale = classpathStaleReason();
  if (needsGradle || sharedChange || stale) {
    log(
      `refreshing project: ${stale ?? (needsGradle ? "startup or retry" : "shared source changed")}`,
    );
    stopWorker();
    needsGradle = true;
    refreshClasspath();
    needsGradle = false;
  }
  if (changed.has(join(autoDir, "AutoBuilder.java"))) stopWorker();
  rmSync(classesDir, { recursive: true, force: true });
  mkdirSync(classesDir, { recursive: true });
  worker ??= startWorker();
  const sources = readdirSync(autoDir)
    .filter((file) => file.endsWith(".java"))
    .map((file) => join(autoDir, file));
  const started = performance.now();
  const timeout = setTimeout(() => {
    log("export timed out; stopping worker");
    stopWorker();
  }, COMMAND_TIMEOUT_MS);
  try {
    worker.child.stdin.write([name, tmpPp, ...sources].join("\t") + "\n");
    const { value, done } = await worker.replies.next();
    if (done || !/^(OK|ERROR) /.test(value)) {
      stopWorker();
      throw new Error(
        "Java export worker stopped unexpectedly. See the viewer terminal.",
      );
    }
    const output = Buffer.from(value.split(" ")[1], "base64").toString();
    if (value.startsWith("ERROR ")) return reportFailure(ppFile, output);
    publish(ppFile, tmpPp, output);
    log(
      `${name}: ${Math.round(performance.now() - started)} ms from compiler request to publish`,
    );
  } finally {
    clearTimeout(timeout);
  }
}

for (const signal of ["SIGTERM", "SIGINT"]) {
  process.on(signal, () => process.exit(0));
}
process.on("exit", () => {
  stopWorker();
  rmSync(classesDir, { recursive: true, force: true });
});

let pending = new Set();
let timer;
let running = false;

function schedule(file) {
  pending.add(file);
  clearTimeout(timer);
  timer = setTimeout(drain, debounceMs);
}

async function exportSelected(changed) {
  const name = readSelected(repoRoot);
  if (!name) {
    needsGradle = true;
    return log("no class with createRoutine in auto/; nothing to export");
  }
  writeFileSync(exportingMarker, name);
  try {
    await exportFor(changed, name);
  } catch (error) {
    reportFailure(ppFileOf(name), String(error?.stack ?? error));
  } finally {
    rmSync(exportingMarker, { force: true });
  }
}

async function drain() {
  if (running) return;
  while (pending.size) {
    const batch = pending;
    pending = new Set();
    running = true;
    await exportSelected(batch);
    running = false;
  }
}

log(`repo root: ${repoRoot}`);
log(`autos in auto/: ${listAutos(repoRoot).join(", ") || "none"}`);
log(
  lockedFile
    ? `output: ${lockedFile} (PP_FILE set, the picker is off)`
    : `output: ${exportsDir}/<Auto>.pp for the auto chosen in the viewer`,
);
log(
  `watching: ${sourceRoots.map((p) => relative(repoRoot, p)).join(", ")} and gradle files`,
);
log(`ANDROID_HOME=${env.ANDROID_HOME}`);

for (const root of sourceRoots) {
  watch(root, { recursive: true }, (_event, name) => {
    if (name && sourceExtensions.some((ext) => name.endsWith(ext)))
      schedule(resolve(root, name));
  });
}
mkdirSync(exportsDir, { recursive: true });
watch(exportsDir, (_event, name) => {
  if (name === SELECTED_FILE) schedule(selectedMarker);
});
for (const dir of gradleDirs) {
  watch(dir, (_event, name) => {
    if (name && gradleNames.has(basename(name))) schedule(join(dir, name));
  });
}

schedule(selectedMarker);
