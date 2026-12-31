<div align="center">

<img src="docs/images/logo.png" alt="Team Sloth" width="220">

# Ludo – Team Sloth

**An educational Ludo game: race your pieces home and answer software engineering questions on the way.**

[![Tests](https://github.com/roman11x/ludo-sloth/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/roman11x/ludo-sloth/actions/workflows/tests.yml)
[![Release](https://img.shields.io/github/v/release/roman11x/ludo-sloth?label=release&color=8B6B4E)](https://github.com/roman11x/ludo-sloth/releases/latest)
![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![JavaFX 21](https://img.shields.io/badge/JavaFX-21-1B6AC6)
![Maven Wrapper](https://img.shields.io/badge/Maven-Wrapper-C71A36?logo=apachemaven&logoColor=white)
![JUnit 6](https://img.shields.io/badge/JUnit-6-25A162?logo=junit5&logoColor=white)

![Windows](https://img.shields.io/badge/Windows-x64-0078D4)
![macOS](https://img.shields.io/badge/macOS-Apple%20Silicon-000000?logo=apple&logoColor=white)
![Fedora](https://img.shields.io/badge/Fedora-x64-51A2DA?logo=fedora&logoColor=white)
![Linux](https://img.shields.io/badge/Linux-x64-FCC624?logo=linux&logoColor=black)

[Download](#download-and-start) · [How to play](#how-to-play) · [Features](#features) · [Build from source](#build-from-source) · [Development](#development-and-quality-assurance)

<img src="docs/images/hard-game.png" alt="A Hard game, with Master Sloth sharing a fact from the course" width="760">

</div>

Two to four players share one computer. The project was made for the Software Engineering and Quality Assurance course
at the University of Haifa, 2026–27.

## Download and start

1. Install **Java 21 or newer**.
2. Download `ludo-1.0.0.jar` from the [latest release](https://github.com/roman11x/ludo-sloth/releases/latest).
3. Start it:

| System | How |
|---|---|
| Windows | Double-click the JAR. Avoid Hebrew and other non-English letters in its folder path, or the game may not start |
| macOS (Apple Silicon) | Double-click the JAR. The first time, macOS blocks it: open System Settings → Privacy & Security and click "Open Anyway" |
| Linux | Run `java -jar ludo-1.0.0.jar` in the JAR's folder |

`java -jar ludo-1.0.0.jar` works on every system. Intel Macs are not supported.

## How to play

Bring all four of your pieces from the Castle to the Finish before the others do.

| Difficulty | Board | Dice | Extras |
|---|---|---|---|
| Easy | 15 × 15 | Standard | – |
| Medium | 17 × 17, with an outer path | Standard and Boost | Questions and surprises |
| Hard | 19 × 19, with three paths | Standard and UltraBoost | Questions and surprises |

- **Leave the Castle** by rolling a 6 on the standard die. The other dice don't count for this.
- **Capture** an opponent's piece by landing on it. Pieces on squares with a star are safe.
- **Answer a question** correctly to move forward. A wrong answer moves you back.

| Action | Mouse | Keyboard |
|---|---|---|
| Roll the dice | **Roll** button | `Space` |
| Choose a piece | Click a highlighted piece | `Tab` to the piece, then `Enter` or `Space` |
| Answer a question | Click an answer | `1` – `4` |

## Features

- **Master Sloth** sleeps beside the board. He kicks captured pieces home, holds the gift at a surprise and bows to the
  winner. Click him for a fact from the course.
- **Themes:** three palettes, colours taken from your wallpaper, and a dark theme.
- **Enlarged pieces:** when the pieces on a shared square are too small to read, point at them, or reach one with `Tab`,
  to see them enlarged.
- **Sound effects** in four groups that you can turn off separately.
- **Music player** for your own MP3 files.
- **Question administration:** add, edit and delete questions behind a password.
- **Encrypted question bank** with 40 questions on software engineering.
- **Game history** with every finished game.

<div align="center">
<img src="docs/images/dark-theme.png" alt="A Hard game in the dark theme" width="49%">
<img src="docs/images/themes.png" alt="The Montclair, Mermaid and Future City palettes, and the dark theme" width="49%">
</div>

## Build from source

You need a JDK, version 21 or newer. The Maven Wrapper downloads Maven for you. On Windows, use `mvnw.cmd` instead of `./mvnw`.

```sh
./mvnw javafx:run    # runs the game without building a JAR
./mvnw test          # runs the default test suite
./mvnw package       # builds target/ludo-1.0.0.jar
```

The code follows MVC, and each package is divided by feature:

| Package | What it holds |
|---|---|
| `Model` | The rules: board, dice, players, questions, history and themes. No JavaFX |
| `View` | The screens, the stylesheet and the sounds |
| `Controller` | Connects the two |

## Development and quality assurance

- **Branches and reviews:** we work on separate branches. A change reaches `main` through a
  [pull request](https://github.com/roman11x/ludo-sloth/pulls?q=is%3Apr+is%3Amerged), and branch protection requires
  passing tests and a teammate's approval.
- **Automatic tests:** a [GitHub Actions workflow](.github/workflows/tests.yml) runs our [JUnit tests](src/test) on every
  pull request to `main` and again after merging. The
  [run history](https://github.com/roman11x/ludo-sloth/actions/workflows/tests.yml) is public.
- **Same build everywhere:** the Maven Wrapper gives every computer and GitHub the same version of Maven.
- **Window and audio tests** run separately, because they need a display. The command is at the end of
  [Good to know](#good-to-know).
- **Regression checks:** before splitting up the main game class, we recorded complete games with fixed seeds. Afterwards
  we replayed them and [every move matched](https://github.com/roman11x/ludo-sloth/pull/74).

## Good to know

<details>
<summary><b>Where the game keeps its files</b></summary>

Everything is in a `Ludo Sloth` folder in your home folder, for example `C:\Users\<name>\Ludo Sloth` on Windows or
`~/Ludo Sloth` on macOS and Linux. The game creates the folder and files itself.

| File | What it holds |
|---|---|
| `history.csv` | Finished games |
| `questions.enc` | The encrypted questions and the administrator password |
| `appearance.properties` | Colours and dark theme. Delete it to go back to the original look |
| `sounds.properties` | Sound choices. Delete it to hear everything again |
| `music/settings.properties` | Playlist and volume |
| `music/tracks` | Copies of the songs you added |

</details>

<details>
<summary><b>Question administration and the question bank</b></summary>

Choose **Question Administration** in the Main Menu. The initial password is `Sloth-Tree-Claws-2026!`. You can change it
with **Change Password**. The bank always keeps at least 30 questions, and at least one of each difficulty.

If `questions.enc` is missing, the game restores the original questions silently. If it is damaged, the game restores
them and tells you. In both cases the initial password is restored too.

**Upgrading from 0.2.0:** the game keeps your existing bank of 30 questions. To get the 40 questions of this version, move
`questions.enc` out of the `Ludo Sloth` folder before starting the game.

</details>

<details>
<summary><b>Appearance</b></summary>

**My desktop** takes the colours from your wallpaper. It works on Windows, macOS, GNOME and the Dux shell. It is on from
the first start except on macOS, which may ask for permission to control Finder. If the wallpaper can't be read, the game
keeps its colours and tells you.

</details>

<details>
<summary><b>Music</b></summary>

- New installations start with an empty playlist, and no songs are included. Music never starts by itself.
- **Add MP3** copies a song into the game's folder. The original is never changed.
- **Remove song** takes a song off the playlist, but its copy stays on the disk.
- The seek bar works with dragging, clicking and the keyboard. Point at the volume icon, or click it, for the volume slider.
- A song that can't be played is skipped, and the tooltip shows the details. The game goes on.
- A damaged settings file is kept as `settings-corrupt-*.properties` before a new one is written.
- Playing real MP3 files was checked on macOS (Apple Silicon), but not by hand on Windows or Linux.

</details>

<details>
<summary><b>Changing the sounds and Master Sloth's facts</b></summary>

The game makes its sounds in code. To replace one with a recording, add a WAV file named after it in
`View/sound/SoundEffect.java`, such as `src/main/resources/sounds/dice_roll.wav`, and build the game.

Master Sloth's facts are the lines of `src/main/resources/sloth/facts.txt`.

</details>

<details>
<summary><b>Tests that open windows or play audio</b></summary>

These tests need a graphical session, so they only run when you ask for them:

```sh
./mvnw -Dsloth.fx.tests=true -DreuseForks=false test
```

To include the tests with real songs, also give two MP3 files of your own:
`-Dsloth.music.test.first=/absolute/path/first.mp3` and `-Dsloth.music.test.second=/absolute/path/second.mp3`.
Put quotes around an argument that contains spaces. The first song must be longer than 20 seconds, so the seek test can
check positions forwards and backwards. The songs stay outside the repository and the JAR, and the tests don't change
your system volume.

</details>

## Team Sloth

Roman Nizkar · Maor Amsalem · Razi Mreeh · Shahar Amit

The game includes the Inter typeface and parts of Google's Material Design code. Sources and licences are in
[THIRD_PARTY.md](THIRD_PARTY.md).
