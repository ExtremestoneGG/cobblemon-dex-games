# How Dex Games works

[Home](../README.md) · [Build](BUILD.md) · [Licenses](../THIRD_PARTY.md)

```mermaid
flowchart LR
    Library[Local library] --> Client[Fabric client]
    Client --> GBA[mGBA]
    Client --> Dual[DS or 3DS worker]
    Dual --> DS[DeSmuME]
    Dual --> CTR[Azahar]
    GBA --> View[Handheld or projection]
    Dual --> View
    Client <--> Link[Campaign link]
    Link <--> Storage[Cobblemon party and PC]
    Link <--> Helper[Local save adapter]
```

## Boundaries

- [RomLibrary](../src/main/java/io/github/extremestonegg/cobbleverse/RomLibrary.java) checks profile selection and import. The Rust [JNI helper](../native/src/lib.rs) validates headers and lengths. File validation continues in the Java profile classes.
- [EngineBundle](../src/main/java/io/github/extremestonegg/cobbleverse/EngineBundle.java) extracts components into the instance's data directory. An embedded length and SHA-256 identify each locally built core. This detects changes after packaging. It does not establish who built a JAR.
- [DsSession](../src/main/java/io/github/extremestonegg/cobbleverse/DsSession.java) starts a child JVM for the DS or 3DS. A local mapped buffer carries controls, frames, measurements and requests. The 3DS worker owns its graphics context.
- [EmeraldLink](../src/main/java/io/github/extremestonegg/cobbleverse/EmeraldLink.java) coordinates the active campaign and [CampaignStorage](../src/main/java/io/github/extremestonegg/cobbleverse/CampaignStorage.java). [BlackLink](../tools/BlackLink) is the separately built .NET helper for supported data formats.
- [BagHandler](../src/main/java/io/github/extremestonegg/cobbleverse/BagHandler.java) coordinates inventory changes and receipts. A late response must not cause a second withdrawal.
- [FrameMonitor](../src/main/java/io/github/extremestonegg/cobbleverse/FrameMonitor.java) records game steps separately from Minecraft frames. Keep diagnostic files local and redact personal paths before sharing a small excerpt.

## Compatibility and data

The existing identifiers `cobblegames` and `cobbleverse` preserve compatibility with old profiles. Do not rename data folders to match the project title. Do not use a live profile to develop a new memory layout. Work on a copy and confirm a change in the native menu after closing and reopening it.

A projected game can be visible to others. Treat game screens, names and party summaries as potentially visible. Never include personal saves, ROMs, updates, keys, game data or private network details in a report.
