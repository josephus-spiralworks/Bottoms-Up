# Bottoms Up 🍻

An offline, single-phone party drinking game for Android (Jetpack Compose).

**Flow:** Players (count + names) → Pick & Play (who's playing, intensity, drink, mode) → play → final scoreboard.

## Features

- **Modes:** Truth or Dare, Never Have I Ever, Who's Most Likely To, Trivia Battle, Spin the Bottle, Forbidden Words, and Mix It Up.
- **Categories:** Friends, Couples, Coworkers, New Crowd, NSFW 18+ (NSFW cards only appear when NSFW is on).
- **Intensity:** Mild / Spicy / Chaotic.
- **Drink:** Beer, Wine, Shots, Cocktails, Mixed, Non-alcoholic. All amounts are shown in that unit. Shots are scaled down: about 3 sips make 1 shot, capped at 3 shots per penalty.
- **Fixed turn order:** shuffled once at the start, then played in that order every round.
- **Passing:** costs double, and that player's next card is a "payback" card (one intensity level hotter, +1 sip).
- **Undo:** after Done or Pass, a snackbar offers Undo for 10 seconds. The undo icon in the top bar steps back through the last 30 actions.
- **Stats:** a scoreboard for the current game and all-time totals per player name (sips and shots kept separately).
- **No repeats:** cards already played on this phone are skipped until every eligible card has been seen.
- **Spectators:** tap the QR icon in a game. Friends scan the code (or open the link) and follow along live in their browser, on any network, through Firebase (Realtime Database + Hosting, rooms owned by an anonymous sign-in). With no internet, the phone serves the page itself over Wi-Fi or its hotspot instead. Only the host's phone controls the game, and Forbidden Words hides the secret word from spectators.
  Deploy the spectator page, database rules and anonymous sign-in with `firebase deploy --only auth,database,hosting`. The rules also keep the 2048 app's `grid_*` leaderboard keys open.
- **Resume:** a game in progress survives the app being closed.

## Content and Remote Config

All cards live in `content/parts/`. See [content/README.md](content/README.md) for the format.

```
node content/build_content.mjs --version 2
```

That command regenerates the bundled `app/src/main/assets/content/*.json` and the upload files in `remote-config/`.

### Turning on Remote Config updates

1. Create a Firebase project, add an Android app with package `com.mainsystem.bottomsup`, and download `google-services.json` into `app/`. The Google Services plugin is applied automatically when that file is there. Without it, the app runs on its bundled content only.
2. In the Firebase console, open Remote Config and either:
   - use **Publish from a file** with `remote-config/remoteconfig.template.json`, or
   - create parameters named `content_truth_or_dare`, `content_never_have_i_ever`, `content_most_likely`, `content_trivia`, `content_spin_the_bottle` and `content_forbidden_words` (type JSON), pasting the matching `remote-config/<mode>.json` into each.
3. To push new cards later, edit `content/parts/`, run the build script with a **higher** `--version`, and publish. Phones replace a mode only when the remote version is higher than what they have. The new content is cached, so it keeps working offline.

## Build

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
