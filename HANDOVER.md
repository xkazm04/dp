# Handover: set up a fresh x86_64 Windows machine

This repo was started on a Windows 11 ARM64 PC. That PC can build the app, but it cannot run the PICO Emulator,
because the emulator ships only for x86_64 and needs hardware virtualization. This file gets an Intel or AMD Windows
machine from nothing to the app running in the emulator. Then it lists what to check first.

State at handover (2026-11-23): the code builds, 7 unit tests pass and CI is green. **Nothing has run on PICO yet.**

## 1. Prerequisites

| Tool | Version used | Install (PowerShell) |
| --- | --- | --- |
| Git | any recent | `winget install Git.Git` |
| JDK | 21 (17+ works) | `winget install Microsoft.OpenJDK.21` |
| Node.js | 20+ (24 used) | `winget install OpenJS.NodeJS.LTS` |
| Android SDK | platform 35, build-tools 35.0.0, platform-tools, sources 35 | see below |
| Claude Code | latest | only needed for the PICO agent tools in step 4 |

**Android SDK.** Use whichever of these is easier:

- **Android Studio** (`winget install Google.AndroidStudio`). In SDK Manager, install Android 15 (API 35) with sources,
  Build-Tools 35.0.0 and Platform-Tools.
- **Command-line tools only.** Download "Command line tools only" from developer.android.com/studio and unzip it to
  `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest`. Then run:

  ```powershell
  $sdk = "$env:LOCALAPPDATA\Android\Sdk"
  & "$sdk\cmdline-tools\latest\bin\android.exe" sdk install platforms/android-35 build-tools/35.0.0 platform-tools sources/android-35
  ```

  Recent tools ship `android.exe sdk install`, which replaced `sdkmanager`. With older tools, run
  `sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools" "sources;android-35"` instead. Accept the
  licences when asked.

Set `JAVA_HOME` to the JDK folder if Gradle cannot find Java.

## 2. Clone and build

```powershell
git clone https://github.com/xkazm04/dp.git
cd dp
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','\\')\\Android\\Sdk" | Out-File -Encoding ascii local.properties
```

`local.properties` is git-ignored. It only tells Gradle where the SDK is, and `ANDROID_HOME` works too.

Run the three checks. All of them must pass before any push (see `CLAUDE.md`):

```powershell
node tools/gen-kotlin.mjs --check
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleRelease
```

The APK lands in `app\build\outputs\apk\release\app-release.apk`, about 8 MB. It is signed with the debug key.

- The first build downloads Gradle 8.10.2 and the PICO Spatial SDK 6.2.8 from the Volcengine Maven repo
  (`artifact.bytedance.com`). The repo is set in `settings.gradle.kts`, and no login is needed.
- A warning that "SDK XML version 4" is newer than AGP understands is harmless.

## 3. PICO Emulator

You download the emulator yourself; this file does not cover that step. The build that was tried is
`pico_oversea_emulator_..._v6.2.1_win` (PICO OS 6). It unzips to a folder containing `start-emulator.bat`,
`picoemulator\`, `platform-tools\` and `system-images\android\google_apis\x86_64`.

1. **Turn virtualization on** in the BIOS/UEFI (Intel VT-x or AMD-V/SVM).
2. **Turn on the Windows hypervisor.** The emulator's own `hwAccelSetup.exe` asks for Hyper-V on first start, so let it
   do that. Or run this in an admin shell and reboot:
   ```powershell
   Enable-WindowsOptionalFeature -Online -FeatureName HypervisorPlatform, Microsoft-Hyper-V-All -All
   ```
   Check with `picoemulator\emulator-check.exe accel`. It should say acceleration is usable.
3. **Check the GPU.** The emulator renders through ANGLE on Vulkan, so use a GPU with current Vulkan drivers.
4. **Start it** with `start-emulator.bat`. It boots the bundled AVD `Pico` and clears the `ANDROID_*` variables for
   its own process. The first boot is a cold boot and is slow.
5. **Install and launch the app:**
   ```powershell
   adb devices                     # the emulator should be listed
   adb install -r app\build\outputs\apk\release\app-release.apk
   adb shell am start -n io.github.xkazm04.dp/.app.LaunchActivity
   adb logcat --pid=$(adb shell pidof io.github.xkazm04.dp)
   ```
   Use the SDK's `platform-tools\adb.exe` or the one in the emulator folder. Mixing two adb versions makes them keep
   restarting each other's server.

**With PICO CLI (step 4).** The CLI has its own commands for the same steps, and it can also download the emulator.
They were not tried on the ARM64 PC. Run `pico-cli emulator --help` for the details.

```powershell
pico-cli emulator doctor                       # checks the emulator prerequisites
pico-cli emulator install                      # optional: downloads the emulator bundle for you
pico-cli emulator start                        # waits until adb sees it
pico-cli app install app\build\outputs\apk\release\app-release.apk --replace
pico-cli app launch io.github.xkazm04.dp
pico-cli app watch-crash io.github.xkazm04.dp  # surfaces exceptions
pico-cli capture --help                        # screenshots and recordings for the agent log
```

## 4. PICO CLI and agent tools (optional, for agent sessions)

These give a coding agent PICO knowledge, the Spatial SDK skills and health checks. They are not needed to build or
run the app.

```powershell
npm install -g @picoxr/pico-cli          # 0.7.0 was used
pico-cli setup --agent-tool claude-code --region row --yes
pico-cli project configure --platform spatial --agent-tool claude-code --project "$PWD" --yes
pico-cli doctor --agent-tool claude-code --platform spatial
```

- `setup` adds user-level PICO plugins to Claude Code (PICO knowledge, Spatial Editor and Unity MCP). It also installs
  `uv`, Graphify, a Unity CLI and, on x64, the managed PICO CLIs: auth, release, SGS and APS. It takes a few minutes.
- `project configure` writes 18 skills to `.claude/skills/` and `PICO-SPATIAL-AGENTIC-TOOLS.AGENTS.md`. All of these
  are git-ignored by the managed block in `.gitignore`. `CLAUDE.md` already imports the AGENTS file, so re-run this
  command after every fresh clone.
- `doctor` should exit with 0, or with 4 if it only has warnings. On the ARM64 PC, Graphify needed an x64 Python and
  the managed CLIs were missing. Neither problem should happen on x64.

## 5. First job: the go/no-go spike (gate: 2026-11-29)

Open the app in the emulator and check each of these. Write the results in a new `agent-log/` entry.

- [ ] The site sheet (a planar window) and the light table (a volumetric window, opened with **Light table**) show at
      the same time.
- [ ] The table's boxes (one per room, 13 rooms) respond to hover, and tapping one focuses that room on the sheet.
- [ ] 12 px text on the sheet is readable.
- [ ] **Shared process.** Changing the lens or tapping a room in one window updates the other windows.
      `BlueprintStore` is a process singleton, so this assumes all containers run in one process. If they don't, the
      store needs to move to a shared service. This is the biggest open risk.
- [ ] **Decisions** opens the card. **Approve** lowers the focused room and its pin drops.
- [ ] **Stand-up** opens the Full Space stage, **Next** and **Back** walk the deck, and **Exit to desk** returns to
      the same windows.
- [ ] Note anything that looks wrong: unlit colours, drag/pinch on the table, the scan line, label placement.

Then walk the six beats in `README.md` ("What to try"), which make up the demo.

## 6. Where things are

- `README.md`: the pitch, the build commands, the six demo beats and the code map.
- `CLAUDE.md`: the rules. The app is a thin renderer. The contract is the single source and its Kotlin is generated,
  never edited by hand. Every session writes an agent log.
- `agent-log/`: what each session did and what the checks said. Start with the newest entry.
- Plan and dates: the feature freeze is 2027-01-10, the target submit date is 2027-01-29, and the deadline is
  2027-02-01 21:00 Prague time.
- Still open after the spike: Glim's voice clips, coachmarks and polish, a release keystore, and the hackathon
  submission notes.
