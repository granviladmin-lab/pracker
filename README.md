# Pracker

*Pracker* is short for **pr**oject tr**acker**.

A multi-project board with **Start / Doing / Done** columns. Each task is a tile with a checklist; ticking items updates its progress percentage and moves the tile automatically (first tick → Doing, 100% → Done). Tiles can also be dragged or moved with the arrow buttons.

- **Projects sidebar** to switch between boards
- **Voice and AI updates**: say or type “mark mobile nav done on homepage wireframes” or “create a project called Kitchen remodel with tasks…”. Connect Claude (Anthropic), OpenAI or any OpenAI-compatible provider with your own API key; simple commands work without AI.
- **Notes, pasted screenshots and attachments** on every task
- **Project details** panel: description, start and target dates, overdue and upcoming tasks, open tasks per person
- **Board, Gantt and Wireframe views** for every project (Gantt can show all projects at once)
- **Undo** for every change

**Web app:** https://granviladmin-lab.github.io/pracker/

**Android app:** download `Pracker.apk` from [Releases](../../releases), or build it with `android/build.sh` (needs the Android SDK and JDK 21).

## Sync between the web app and the Android app

The board syncs through a **private** GitHub repository that you own (it holds `board.json` plus attachments under `files/`). Nothing is sent anywhere else.

1. Create a private repository for the data (for example `project-tracker-data`), with a README so it has a `main` branch.
2. Create a [fine-grained token](https://github.com/settings/personal-access-tokens/new): *Repository access* → only that data repository; *Permissions* → **Contents: Read and write**.
3. In the app, tap the **Set up sync** button (next to Update and Undo), enter `owner/repository` and the token. Do this once on each device.

Devices sync every 20 seconds while open, and when you return to the app. If two devices change the board at the same time, both changes are kept; for the same task the newer edit wins. Deletions sync too.

The token is stored only on the device where you enter it. Keep the data repository private.

## Files

- `index.html` — the whole web app (single file, no build step)
- `android/` — Android wrapper (WebView + native speech recognition, file picker, AI requests without browser CORS limits)
