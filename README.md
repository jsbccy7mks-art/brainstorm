# Brainstorm

**Everyone has a chance to win.** A family trivia game show for Android TV and Google TV, played with one remote passed around the room.

Each player gets questions suited to their age and how they are doing, while scoring stays the same for everyone.

## Install on the TV

One-time setup, so that later versions install over the top without losing players or scores:

1. In this repository go to **Settings → Secrets and variables → Actions**.
2. Add `BRAINSTORM_KEYSTORE_B64` and `BRAINSTORM_KEYSTORE_PASSWORD` with the values you were given. Keep a copy of them somewhere safe.
3. Go to **Actions → Build APK → Run workflow**, tick **Publish this build as the new release** and run it.

Pushing changes only builds and tests them. The download on the TV changes only when a build is published this way.

From version 0.3.0 the app updates itself: when a newer build has been published, **Update available** appears on the home screen (or use **Settings → Check for updates**). The box asks once to let Brainstorm install apps, then confirms each install. Nothing is installed without a press, and players and scores are kept.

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
| Mystery Round | 150 | Spin the wheel (not in Quick games; can be switched off) |
| Your Choice | 200 | Pick your category |
| The Final Storm | 300 | Last place plays first |

Bonuses: 3 in a row +20, 4 in a row +30, 5 or more +50, quick answers earn extra (measured against your own time limit), and a perfect round +100. A tie at the top goes to sudden death.

## Game modes

- **Classic Brainstorm**: the rounds above, in Quick, Standard or Marathon length.
- **Quickfire** (Quick play): short clocks, and the next question arrives by itself.
- **Last Brain Standing**: three lives each. Players who go out on the same time round settle it in sudden death.
- **Total Chaos**: every round is a spin of the wheel.

The wheel can land on True or False, Odd One Out, Memory, When Was It?, Number Puzzle, Riddles, Complete the Pattern, Closest Wins, What Comes Next?, Hidden Picture and (in Total Chaos) Category Clash. In Closest Wins everyone guesses in secret and younger players get a wider margin.

## Hall of Fame

Past games, family records, head-to-head rivalries and 14 achievements. Achievements give titles players can wear and unlock four extra pictures. Reset or delete a player from their page; clear the game history from the Hall of Fame.

## Questions

Packs live in `app/src/main/assets/questions`, one question per line:

```
!pack My pack
!version 1
!source Who wrote it

@ animals 0
1|Which animal says "moo"?|Cow|Sheep;Dog;Pig|Cows moo to call to each other.|
```

There are over 5,700 questions. `@ animals 0` sets the category and age band (0 = 4–6, 1 = 7–9, 2 = 10–12, 3 = 13–15, 4 = 16–17, 5 = adult). A third word, as in `@ logic 2 riddle`, keeps the questions for that wheel challenge. Each line is difficulty (1–3), question, right answer, wrong answers, explanation and an optional picture. A pack with a `# no explanations` line may leave the explanation empty. Run `python3 tools/check_questions.py` after editing; the build refuses packs with problems.

Sums, sequences, patterns, memory sets, hidden pictures and jars to count are made up by rule inside the app (`engine/.../Challenges.kt`) and are not counted as written questions.

The pictures, music and most questions were made with Claude (AI), and the `chatgpt1.txt` pack was written with ChatGPT and supplied by the game's owner; some of those come from short fact lists (capitals, baby animals, opposites and so on). About 1,500 questions are from the [Open Trivia Database](https://opentdb.com) under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), in the `opentdb_*.txt` packs, which stay under that licence. They were chosen and edited for Brainstorm: unsuitable ones removed, spellings made British and typos fixed. **Not every answer has been checked against outside sources**, so correct any mistake you spot.

The game plays without the internet. The only thing it goes online for is to look for a newer Brainstorm on GitHub and to download it. There are no accounts or API keys, and nothing about your family is sent anywhere.

## Building

`gradle :engine:test testDebugUnitTest assembleRelease` with Java 17 and Gradle 9.9.3. GitHub does this on every push to `main`. Each build also saves its log and screen pictures to the `ci` branch.

- `engine/` game rules, scoring and difficulty, plain Kotlin with no Android in it
- `app/` the TV app (Kotlin and Jetpack Compose)
- `tools/` scripts that draw the artwork, make the sounds and check the questions

## Tested so far

Every build runs:

- **Rules** (26 tests): scoring, difficulty by age, equal question counts, ties and sudden death, every game mode and wheel challenge, achievements and history, saving and restoring, and checks on the real question packs.
- **Speech** (2 tests): the presenter reads choices in the order shown and never reads out a number being guessed.
- **Updates** (5 tests): finding a newer build, asking for install permission, refusing a download that stops short, behaving with no internet, and the changed screens with larger text. GitHub is stood in for.
- **Remote control** (15 tests) on a simulated 960×540 TV: whole games in all four modes and three lengths with 2 to 8 players (ages 4 to 99); every wheel challenge; the Hall of Fame, titles and locked pictures; adding players, settings and player pages; pause, save and continue; time running out.

**Not tested:** anything on a real TV. The presenter's voice, how the sound and music actually come across, speed on the Thomson box, the minified release APK and the box's own install screens still need trying on the television.

## Still to do

Tuning from real play on the TV, and more question packs.

## Licences

Fonts: Anton and Poppins, both under the SIL Open Font Licence. Questions in `opentdb_*.txt`: Open Trivia Database, CC BY-SA 4.0. See `licenses/`.
