# What Preflight uses

| What | Where | Licence |
|---|---|---|
| [FlatLaf](https://www.formdev.com/flatlaf/) 3.5.4, FormDev Software | `lib/flatlaf-3.5.4.jar` | Apache 2.0 (`licenses/Apache-2.0.txt`) |
| [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) 1.27.1, IO 2.19.0, Lang 3.20.0 | `lib/commons-*.jar` | Apache 2.0 |
| [XZ for Java](https://tukaani.org/xz/java.html) 1.9, Lasse Collin and Igor Pavlov | `lib/xz-1.9.jar` | public domain |
| [B612 and B612 Mono](https://b612-font.com), the B612 Project Authors | `src/main/resources/preflight/fonts` | SIL Open Font License 1.1 (`OFL.txt` beside them) |
| A Java runtime (Eclipse Temurin 17) | inside the apps that the build makes | GPL 2 with the Classpath Exception |

The zlib code in the source that Preflight writes (`game/zlib_inflate.c`) follows zlib 1.1.3 by Jean-loup Gailly and Mark Adler, which Propeller Arena was built with.
