# Bottoms Up — content format

All game content (challenges, questions, words) lives in this folder.

- `parts/<mode>_NN.json` — the hand-written source cards, one JSON array per file.
- `build_content.mjs` — merges the parts, validates them, gives every card a stable id, and writes:
  - `app/src/main/assets/content/<mode>.json` — the content bundled inside the app (works offline).
  - `remote-config/<mode>.json` — the same files, ready to paste into a Remote Config parameter.
  - `remote-config/remoteconfig.template.json` — a full Remote Config template you can publish from a file.

Run it with `node content/build_content.mjs --version 2` (bump `--version` whenever you publish new content; the bundled app copy is version 1).

## Modes (file prefix → Remote Config key)

| mode id              | Remote Config key               |
|----------------------|---------------------------------|
| `truth_or_dare`      | `content_truth_or_dare`         |
| `never_have_i_ever`  | `content_never_have_i_ever`     |
| `most_likely`        | `content_most_likely`           |
| `trivia`             | `content_trivia`                |
| `spin_the_bottle`    | `content_spin_the_bottle`       |
| `forbidden_words`    | `content_forbidden_words`       |

Each Remote Config value is a JSON object: `{"mode": "...", "version": 3, "cards": [ ... ]}`.
The app only replaces its local copy of a mode when the remote `version` is **higher** than the one it has.

## Card fields

Common to every card:

| field  | type            | meaning |
|--------|-----------------|---------|
| `id`   | string          | Stable id (added by the build script; keep it if you edit text by hand). |
| `text` | string          | The card text (see per-mode notes). |
| `cat`  | string[]        | Any of `friends`, `couples`, `coworkers`, `strangers`, `nsfw`. A card is shown if one of its categories is selected. Cards tagged `nsfw` are **only** shown when NSFW is selected. |
| `lvl`  | 1, 2 or 3       | Intensity: 1 = Mild, 2 = Spicy, 3 = Chaotic. For trivia and forbidden words it is the difficulty. |
| `sips` | int (optional)  | Sips for this card. Defaults to `lvl` (1/2/3). |

Placeholders that the app fills in at play time:

- `{player}` — the player whose turn it is.
- `{random}` — another random player.
- `{target}` — (spin the bottle only, required) the player the bottle lands on.

### Per mode

- **truth_or_dare** — `type`: `"truth"` or `"dare"`. Truths are questions; dares are things to do right now, in the room.
- **never_have_i_ever** — `text` is what comes after "Never have I ever…", lowercase start, no trailing period. E.g. `"cried at a commercial"`.
- **most_likely** — `text` is what comes after "Who's most likely to…", lowercase start, no question mark. E.g. `"accidentally join a cult"`.
- **trivia** — `text` is the question, `options` is exactly 4 strings, `answer` is the 0-based index of the correct option, `topic` is a short label (e.g. `"Science"`). The app shuffles option order.
- **spin_the_bottle** — `text` must contain `{target}` and usually `{player}`. E.g. `"{player} and {target} swap one item of clothing."`
- **forbidden_words** — `text` is the word to describe, `forbidden` is 4–5 words the describer may not say.
