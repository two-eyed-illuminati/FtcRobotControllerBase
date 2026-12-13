# Setup and tools cheatsheet

| Part | You get |
|---|---|
| [1. Android Studio](#1-android-studio) | Build and install the robot app |
| [2. Sloth](#2-sloth) | Fast code upload (about 1 s) |
| [3. GitHub Desktop](#3-github-desktop) | Get and share code |
| [4. ADB over Wi-Fi](#4-adb-over-wi-fi) | Connect to the robot with no cable |
| [5. Visualizer](#5-visualizer) | See auto paths and robot logs |

## 1. Android Studio

### Install

1. Download from <https://developer.android.com/studio>. You need **Narwhal 3 Feature Drop or later**.
2. Run the installer. Use the **Standard** setup. It installs the Android SDK and `adb`.
3. Get the code first (see [GitHub Desktop](#3-github-desktop)).
4. **File → Open** → select the repo root folder (the parent of `TeamCode`, not `TeamCode`).
5. Wait for **Gradle sync** to finish (bottom bar). The first sync can take 10+ min.

### Install the app on the robot (full install)

1. Connect the Control Hub: USB-C cable, or [Wi-Fi](#4-adb-over-wi-fi).
2. Top bar: configuration = **TeamCode**, device = **REV Robotics Control Hub**.
3. Click **Run ▶** (`Ctrl+R` on Mac, `Shift+F10` on Windows).

### Problems

| Problem | Fix |
|---|---|
| Sync fails | **File → Sync Project with Gradle Files** |
| Strange build errors | **Build → Clean Project**, then Run |
| Still broken | **File → Invalidate Caches → Invalidate and Restart** |
| No device in list | `adb devices`. See [ADB](#4-adb-over-wi-fi) |

## 2. Sloth

Sloth uploads only your changed `teamcode` classes. Upload time: about 1 s, not 30+ s.

The Gradle part is already in [TeamCode/build.gradle](../TeamCode/build.gradle). You only make 2 Android Studio run configurations.

### One time setup

1. Do one **full install** first: **TeamCode → Run ▶** (see above).
2. **Make the `deploySloth` configuration:**
   1. Top bar configuration menu → **Edit Configurations…**
   2. **+** → **Gradle**.
   3. Name: `deploySloth`. Tasks / Run: `deploySloth`. Gradle project: `:TeamCode`.
   4. **OK**. Android Studio does not autocomplete this task name. Type it.
3. **Change the `TeamCode` configuration:**
   1. **Edit Configurations…** → **TeamCode**.
   2. **Before launch** → **+** → **Run Gradle task**.
   3. Gradle project: `:TeamCode`. Task: `removeSlothRemote`.
   4. Move `removeSlothRemote` to the **top** of the list. **OK**.

### Daily use

```text
small code change      -> select deploySloth   -> Run ▶   (fast)
anything in the table  -> select TeamCode      -> Run ▶   (full install)
```

### Use a full install (TeamCode) after you change:

| Change | Why |
|---|---|
| `build.gradle` / libraries | Sloth cannot load new libraries |
| Code outside `org.firstinspires.ftc.teamcode` | Sloth reloads only `teamcode` |
| `@Pinned` on a class | Pinned classes do not reload |
| Files in `res/` | Not code |
| Code acts strangely after Sloth | Old classes are possibly still loaded |

## 3. GitHub Desktop

### Install

1. Download from <https://desktop.github.com>. Install.
2. Sign in with your GitHub account.
3. Ask a lead to add you to the repo for the season (for the rest of the document, we will use `two-eyed-illuminati/FtcRobotControllerBase` as an example)
4. **File → Clone Repository → URL** → `https://github.com/two-eyed-illuminati/FtcRobotControllerBase` → **Clone**.

### Basic workflow

```mermaid
flowchart LR
  A[Fetch origin / Pull] --> B[Change code]
  B --> C[Changes tab: check files]
  C --> D[Write summary]
  D --> E[Commit to branch]
  E --> F[Push origin]
  F --> A
```

| Step | Where | What to do |
|---|---|---|
| **Pull** | Top bar: **Fetch origin** → **Pull origin** | Do this **before** you start work |
| **See changes** | Left: **Changes** tab | Check only the files you want |
| **Commit** | Bottom left | Summary (short, e.g. `Tune intake speed`) → **Commit to `<branch>`** |
| **Push** | Top bar: **Push origin** | Sends your commits to GitHub |
| **New branch** | **Current Branch → New Branch** | For big or risky changes |
| **Merge to master** | **Branch → Create Pull Request** | A lead reviews it on GitHub |
| **Undo last commit** | **History** → right-click → **Undo Commit** | Only if it is not pushed |
| **Discard a change** | Right-click file → **Discard Changes** | Cannot undo |

### Rules

- Pull before you start. Commit and push often (small commits).
- Do not commit `build/` folders, `.idea/` files, or `local.properties`.
- **Conflict** (two people changed the same lines): GitHub Desktop shows the files → **Open in editor** → keep the correct lines → remove the `<<<<<<<`, `=======`, `>>>>>>>` lines → **Continue merge**.

## 4. ADB over Wi-Fi

### Put `adb` on your PATH (one time)

Mac:

```bash
echo 'export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"' >> ~/.zshrc && source ~/.zshrc
```

Windows (PowerShell, then open a new terminal):

```powershell
[Environment]::SetEnvironmentVariable("Path", $env:Path + ";$env:LOCALAPPDATA\Android\Sdk\platform-tools", "User")
```

Check: `adb version`.

### Connect

1. Turn on the robot.
2. Connect your computer to the **Control Hub Wi-Fi** network (name and password are on the Control Hub label, or in the Driver Station app → **Program & Manage**).
3. Run:

```bash
adb connect 192.168.43.1:5555
```

4. Check: `adb devices` shows `192.168.43.1:5555  device`.
5. Android Studio now shows **REV Robotics Control Hub**. Run ▶ and `deploySloth` work the same as with a cable.

Your computer has **no internet** while it is on the robot Wi-Fi.

> **Always run `adb disconnect` before you leave the robot Wi-Fi.** If you leave without it, adb on the robot stops answering. Then `adb connect` shows `offline` until you restart the robot.

### Commands

| Command | What it does |
|---|---|
| `adb connect 192.168.43.1:5555` | Connect over Wi-Fi |
| `adb devices` | List connected devices |
| `adb disconnect` | Disconnect all. **Do this before you leave the robot Wi-Fi** |
| `adb kill-server` | Reset adb (when it is stuck) |
| `adb pull /sdcard/FIRST/traces ./traces` | Copy robot run logs to your computer |
| `adb logcat -s RunLog` | Live log lines from `RunLog` |

### Problems

| Message | Fix |
|---|---|
| `failed to connect` / `timed out` | Check you are on the robot Wi-Fi. Restart the robot |
| `device offline` | `adb kill-server`, then connect again. Still `offline` after you left Wi-Fi without `adb disconnect`: restart the robot |
| `unauthorized` | Unplug and plug in the USB cable one time |
| `more than one device` | `adb disconnect`, or unplug the USB cable |

## 5. Visualizer

The visualizer is in [tools/viewer](../tools/viewer). It:

- Simulates the auto paths from your code. It updates each time you save a file.
- Shows real robot runs (logs) on top of the planned path.

### Install (one time)

1. Install **Node.js LTS** from <https://nodejs.org>.
2. Install a **JDK 17** (for example from <https://adoptium.net>). The exporter needs `java` and `javac` on your PATH.
3. Do one Gradle sync in Android Studio first.
4. Install the packages:

```bash
cd tools/viewer && corepack enable && pnpm install
```

### Start

```bash
cd tools/viewer && pnpm dev
```

Open <http://localhost:5173>. Keep the terminal open.

The first export is a full Gradle build (can take some minutes). After that, a save in `auto/` takes a few seconds.

### Look at auto paths

1. **Runs** tab → **Simulated path** → select an auto.
   The list shows each class in `auto/` with `static AutoBuilder createRoutine(...)`.
2. Change the auto in Android Studio and **save**. The path updates.
3. Use the playback bar at the bottom: play, pause, scrub, speed.
4. **Layers** tab: show or hide each path, and:

| Layer | Shows |
|---|---|
| Control points | Bézier control points |
| Heading arrows | Robot heading along the path |
| Robot at start | Robot outline at the start pose |
| Simulated trace | Where the simulated robot really goes |
| Robot footprints | Robot outlines along the path |
| Swept area | All area the robot touches |

| Badge in the auto list | Meaning |
|---|---|
| `exporting…` | Export runs now |
| `failed` | Code error. The viewer shows the last good path. See the terminal |
| `stale` | Code changed after the last export |
| `not exported` | Not exported yet. Select it to export |

### Look at robot logs

Each OpMode run writes a log on the robot: `/sdcard/FIRST/traces/<OpMode>-<time>.run.jsonl`. The robot keeps the newest 50.

**From the robot (fast):**

1. [Connect with ADB](#4-adb-over-wi-fi).
2. **Runs** tab → **On the robot** → click **↻** (Refresh robot logs).
3. Check a log. The viewer pulls it and draws it on the field.
4. The **Telemetry** panel shows the telemetry and gamepad state at the playback time.

**From a file (no robot):**

1. Copy the logs: `adb pull /sdcard/FIRST/traces ./traces`
2. **Runs** tab → **From files** → **+** → select one or more `.run.jsonl` files.

### Check a run

| You see | Possible cause |
|---|---|
| Log path is offset from the simulated path for the full run | Wrong start pose, or blue/red side |
| Log path goes past the end, then comes back | Too much speed, or low braking (tune follower) |
| Log path cuts the corners | Path too fast for the robot, or low centripetal correction |
| Robot stops before the end | Path end constraints, or a command did not finish |
| Log heading is different from the arrows | Heading PID, or wrong heading mode (`linear`, `tangent`, …) |
| Long stop with no path | A wait or mechanism command takes too long. Check the telemetry |

### Problems

| Message | Fix |
|---|---|
| `adb was not found` | Put `adb` on PATH, or start with `ADB=/path/to/adb pnpm dev` |
| `No device connected` | `adb connect 192.168.43.1:5555` |
| `More than one device` | Start with `ADB_SERIAL=192.168.43.1:5555 pnpm dev` |
| `No trace found` | Run an auto or TeleOp first |
| `Showing the last valid export.` | Your auto code has an error. Read the `[export]` lines in the terminal |
| Export always runs full Gradle | You changed a file outside `auto/`. This is normal |
| `javac: command not found` | Install a JDK 17 and put it on PATH |
