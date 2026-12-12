# Brainstorm

**Everyone has a chance to win.** A family trivia game show for Android TV and Google TV, played with one remote passed around the room.

Each player gets questions suited to their age and how they are doing, while scoring stays the same for everyone.

## Install on the TV

One-time setup, so that later versions install over the top without losing players or scores:

1. In this repository go to **Settings → Secrets and variables → Actions**.
2. Add `BRAINSTORM_KEYSTORE_B64` and `BRAINSTORM_KEYSTORE_PASSWORD` with the values you were given. Keep a copy of them somewhere safe.
3. Go to **Actions → Build APK → Run workflow**.

The finished APK is then under **Releases** as `brainstorm.apk`. While the repository is private you need to be signed in to GitHub to download it. If it is made public, the Downloader app on the TV can use
`https://github.com/jsbccy7mks-art/brainstorm/releases/latest/download/brainstorm.apk`.

Without the two secrets the build still works, but no release is published.

## Playing

- **Arrows** move, **OK** chooses, **Back** pauses (or goes back a screen).
- Add players once; they are saved on the TV with their scores.
- Before every turn a screen says whose go it is. Nothing starts until that player presses OK.
- Questions are read aloud for players aged 9 and under (change this in Settings).

| Round | Points | What happens |
| --- | --- | --- |
| Brain Power | 100 | Questions picked for you |
| Lightning Round | 100 | Several quick ones against one clock |
| Picture This | 150 | Picture puzzles |
| Your Choice | 200 | Pick your category |
| The Final Storm | 300 | Last place plays first |

Bonuses: 3 in a row +20, 4 in a row +30, 5 or more +50, quick answers earn extra (measured against your own time limit), and a perfect round +100. A tie at the top goes to sudden death.

## Questions

Packs live in `app/src/main/assets/questions`, one question per line:

```
!pack My pack
!version 1
!source Who wrote it

@ animals 0
1|Which animal says "moo"?|Cow|Sheep;Dog;Pig|Cows moo to call to each other.|
```

`@ animals 0` sets the category and age band (0 = 4–6, 1 = 7–9, 2 = 10–12, 3 = 13–15, 4 = 16–17, 5 = adult). Each line is difficulty (1–3), question, right answer, wrong answers, explanation and an optional picture. Run `python3 tools/check_questions.py` after editing; the build refuses packs with problems.

The questions, pictures and music were made with Claude (AI). The questions have been written and re-read, but **not checked against outside sources**, so correct any mistake you spot. The game uses no AI service while you play: no internet, no accounts, no API keys, and nothing about your family leaves the TV.

## Building

`gradle :engine:test testDebugUnitTest assembleRelease` with Java 17 and Gradle 9.9.3. GitHub does this on every push to `main`. Each build also saves its log and screen pictures to the `ci` branch.

- `engine/` game rules, scoring and difficulty, plain Kotlin with no Android in it
- `app/` the TV app (Kotlin and Jetpack Compose)
- `tools/` scripts that draw the artwork, make the sounds and check the questions

## Tested so far

Every build runs:

- **Rules** (14 tests): scoring, difficulty by age, equal question counts, ties and sudden death, saving and restoring, and checks on the real question packs.
- **Remote control** (9 tests) on a simulated 960×540 TV: whole games with 2, 3, 4 and 8 players (ages 4 to 99), all three lengths, with and without timers and with larger text; adding players, settings and player pages; pause, save and continue; time running out.

**Not tested:** anything on a real TV. The presenter's voice, how the sound and music actually come across, speed on the Thomson box and the minified release APK still need trying on the television.

## Not built yet

Quickfire, Last Brain Standing and Total Chaos modes, the mystery wheel, a statistics screen, achievements, rivalries and a Hall of Fame.

## Licences

Fonts: Anton and Poppins, both under the SIL Open Font Licence (see `licenses/`).
