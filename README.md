# Preflight

Preflight takes your own copy of **Propeller Arena** for the Dreamcast and gives you the game's program as C source code: AM2's unreleased aerial combat game, the prototype V1.006 of 11 September 2001, decompiled function by function.

It is meant as a record of the game and as a starting point. With the source and the files from your own disc, anyone can study how the game works or bring it to another machine.

The app does not contain the game's files and does not download them. You need your own copy.

## Get the app

Download the one for your computer from [Releases](../../releases) and unpack it. Nothing else has to be installed.

| Computer | File |
|---|---|
| Windows 10 or 11, 64-bit | `Preflight-windows.zip` |
| Mac with an Intel processor, macOS 10.14 or newer | `Preflight-mac-intel.zip` |
| Mac with Apple silicon, macOS 11 or newer | `Preflight-mac-apple-silicon.zip` |

The apps are not signed with a paid developer certificate, so the first start needs one extra step:

- **Windows:** if SmartScreen appears, click **More info**, then **Run anyway**.
- **Mac:** open the app once and close the message. Then go to **System Settings > Privacy & Security** and click **Open Anyway** (on macOS 10.14, right-click the app and choose **Open**).

## Use it

1. Drop your copy of the game on the window. Any of these works: the `.7z` or `.zip` it came in (also a `.zip` inside a `.7z`, no need to unpack anything), the `.gdi`, the folder with the tracks, or `track03.bin` itself.
2. Choose where to save.
3. Click **Get Source**.

Preflight checks that it is the right game and the right build, writes the source, takes the game's data from your copy, and checks what it saved. Unpacking a `.7z` takes the longest, a few minutes. You need about 1.8 GB of free space while it runs; the finished folder is about 430 MB, or 25 MB without the disc's files.

## Which copy it needs

Propeller Arena V1.006, the prototype of 11 September 2001, the last GDI dump of the game. Its archive is named `Propeller Arena Dreamcast V1.006(11.09.2001 prototype) first GDI.7z`; despite the "first" in that name, it is the last one. Preflight turns every other build away. To check a copy yourself: the program file on the disc, `1ST_READ.BIN`, is 2,571,400 bytes long and has the SHA-256 `b61d9a8e492ca37f02cab6b946941f28f6bc9227ed6fa816e34391795ca0fb09`.

There is also a command line: `java -jar preflight.jar GAME FOLDER [--no-disc-files]`.

## What you get

A folder named `Propeller Arena source`:

- `game/`: the game's program in C, 9,449 functions, with the Sega, CRI and zlib libraries that are part of it
- `sound/`: the program of the sound chip's own processor, in C
- `host/`: a small test build that runs the game on a computer without a window, to check it
- `data/`: the game's tables, texts and files, from your copy
- `README.md`, `DECOMPILATION.md`: how to read it and how it is laid out
- `FUNCTIONS.txt`, `CHECKED.txt`: what each function is, and how it was compared with the original

It is the Dreamcast game only. There are no fixes, no additions and nothing for other consoles in it.

## How it works

A program cannot turn machine code into this source on its own. The decompilation was done once, partly by hand, and compared with the original function by function. Preflight carries the finished source in `source.pf`, locked with a key that is worked out from the whole of the game's program file. Without your copy of the game, neither the app nor anyone else can read it. The game's data (its tables, texts, models, textures and sound) is not in the app at all; it is taken from your copy.

Every function was compared with the original's machine code in 1,750,808 trials. 9,285 of the 9,449 functions do what the original does as far as those trials show. The remaining 164 could not be compared fully, or have a difference that has not been traced.

## Build it yourself

On GitHub: put these files in a repository and push. The **Build** action makes the three apps, and you find them under **Actions** as artifacts. A tag such as `v1.0.0` also makes a release with the three downloads.

On your own computer, with a JDK 17 or newer:

```
packaging/build.sh        the app for this computer, in build/dist
packaging/build.sh jar    only the .jar, in build/app
packaging/build.sh both JDK    on an Intel Mac: also the app for Apple silicon, in build/dist-arm64
                               (JDK is the Contents/Home of a JDK for Apple silicon)
```

If you change the source and want to pack it again:

```
java -jar build/app/preflight.jar --seal GAME "Propeller Arena source" src/main/resources/preflight/source.pf
```

## Rights

Propeller Arena belongs to Sega. This project is not connected with Sega or AM2, and neither has approved it. The app's own code is under the MIT licence (`LICENSE`); the libraries it uses are listed in `docs/THIRD-PARTY.md`.

Decompilation and app by Arial-Bold on GitHub.
