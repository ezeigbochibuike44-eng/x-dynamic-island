# X Dynamic Island

An iPhone-style Dynamic Island with a Liquid Glass look for Android, tuned for the Infinix S4 (Android 9, waterdrop notch).

Status: version 1.0 with the JARVIS voice assistant.
Privacy: no ads or analytics. Internet is used only for AI chat if you add a key.

## Using it

1. Grant the permissions in the app, then tap "Turn island on".
2. Long-press the island to talk. Tap it for music and battery.
3. Try: "open WhatsApp", "set a timer for 5 minutes", "set an alarm for 7 AM", "torch on", "call Mum".
4. If touches do not register, move the island lower with "From top".

Before installing a newer debug APK, uninstall the old one.
Say "Hey Jarvis" while the screen is on, wait for the island, then ask. The wake word runs offline with Vosk (Apache 2.0).

## Put it on GitHub from Termux

Run these one line at a time.

```bash
pkg update && pkg install -y git unzip
```
Installs git (version control) and unzip.

```bash
termux-setup-storage
```
Lets Termux read your Downloads folder. Tap Allow.

```bash
cd ~ && unzip ~/storage/downloads/XDynamicIsland.zip
```
Unpacks the project into `~/XDynamicIsland`.

```bash
cd ~/XDynamicIsland
git init -b main
git config user.name "Chibuike"
git config user.email "ezeigbochibuike44@gmail.com"
git add .
git commit -m "Stage 1: project foundation"
```
Creates a repository and saves the first snapshot.

Create an empty repository named `x-dynamic-island` on github.com (no README), then:

```bash
git remote add origin https://github.com/ezeigbochibuike44-eng/x-dynamic-island.git
git push -u origin main
```
When asked for a password, paste a GitHub personal access token (github.com, Settings, Developer settings, Personal access tokens, with "repo" permission). Your normal password will not work.

## Get the APK

1. Open the repository on GitHub, tap the Actions tab.
2. Open the latest "Build debug APK" run. It takes a few minutes.
3. When it shows a green tick, scroll to Artifacts and download `x-dynamic-island-debug-apk`.
4. Unzip it, tap `app-debug.apk`, allow installing from this source, and install.

## If the build fails

Open the failed run, tap the red step, and copy the last 30 lines of the log to Claude.

## Project layout

See `ARCHITECTURE.md`.
