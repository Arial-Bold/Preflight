Give Preflight your own copy of Propeller Arena (Dreamcast prototype V1.006, the last GDI dump) and it writes the game's program as C source code.

| Computer | Download |
|---|---|
| Windows 10 or 11 | `Preflight-windows.zip` |
| Mac with Apple silicon | `Preflight-mac-apple-silicon.zip` |
| Mac with Intel, macOS 10.14 or newer | `Preflight-mac-intel.zip` |

Unpack it and open it. The first start needs one extra step because the apps are not signed with a paid certificate:

- **Windows:** More info > Run anyway
- **Mac:** open it once, then System Settings > Privacy & Security > Open Anyway

The app does not contain the game's files and does not download them.

**Which copy it needs:** V1.006 of 11 September 2001, the last GDI dump. Other builds are turned away.

**New in 1.0.1:** one mistake in the decompiled source is corrected. It could crash a championship that Shadow or Sol & Ray take part in (`F_0C054A80` in `game/game_core.c`). If you saved the source with 1.0.0, run Preflight again, or change that one line.
