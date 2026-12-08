# Export Feature — High-Level Design

## Purpose

This document describes the proposed architecture for the chronicle export feature in HitchLogMP.
It covers layer responsibilities, package placement, component boundaries, and the rationale
behind each design decision.

---

## Guiding Principle

The dependency rule from Clean Architecture applies throughout: dependencies only point inward.
The domain layer has no knowledge of export. Formatters know the domain but nothing about files.
File saving knows about bytes but nothing about content. The ViewModel is the sole orchestrator.

---

## Layers and Responsibilities

### Domain — unchanged

`HitchLog`, `HitchLogRecord`, and `HitchLogRecordType` are the data being exported.
No export interfaces, formatter calls, or file I/O references belong here.

---

### Export contracts — `commonMain/export/`

This package defines the shared vocabulary for the entire feature.
It contains no implementations — only interfaces and enumerations.

**`ExportFormat`** — a sealed class enumerating the supported output formats: Text, CSV, HTML,
and XLSX. Each variant carries its MIME type and file extension so that downstream components
(formatters and file savers) do not need to hard-code format metadata.

**`ChronicleFormatter`** — an interface that takes a `HitchLog` and its list of
`HitchLogRecord`s and returns raw bytes. Implementations live in the data layer.
The return type is bytes (not string) so that binary formats such as XLSX are handled
uniformly alongside text-based ones.

**`FileSaver`** — an `expect` interface declaring a single save operation that accepts
a file name, raw bytes, and an `ExportFormat`. Platform-specific `actual` implementations
live in `androidMain` and `iosMain`. Using an interface (rather than an `expect class`) allows
test fakes to be injected without touching platform code.

---

### Formatter implementations — `commonMain/data/export/`

One class per format, each implementing `ChronicleFormatter`. Placed in `data/` to mirror
the existing convention where implementations of `domain/` interfaces live in `data/`
(e.g. `FirestoreRepository` implements `Repository`).

| Class | Format |
|---|---|
| `TextChronicleFormatter` | Plain text, human-readable chronicle |
| `CsvChronicleFormatter` | Tabular, one record per row |
| `HtmlChronicleFormatter` | Styled table, suitable for browser or email |
| `XlsxChronicleFormatter` | Spreadsheet binary format |

All four classes are pure `commonMain` — no platform APIs, no file I/O.

---

### Platform implementations — `androidMain/export/`, `iosMain/export/`

Each platform provides an `actual` implementation of `FileSaver`.

**Android** — writes bytes to a temporary location and invokes the system share sheet via
an `Intent.ACTION_SEND` intent. The share sheet gives the user a choice of destination app
(email, Drive, Telegram, etc.).

**iOS** — writes bytes to a temporary file and presents a `UIActivityViewController`,
which is the native iOS share sheet with the same destination flexibility.

Content bytes are identical on both platforms; only the OS-level file-handling API differs.
This is precisely the boundary where `expect`/`actual` belongs.

---

### UI layer — `commonMain/ui/`

**`ExportViewModel`** — fetches the log and its records from `Repository`, selects the
appropriate `ChronicleFormatter` for the chosen format, and calls `FileSaver`. Contains no
formatting logic and no file I/O. Exposes a simple state (Idle / Loading / Done / Error)
that the screen observes.

**Export UI** — a format picker (Text / CSV / HTML / XLSX) and an export button, either as
a dedicated screen or as a bottom sheet attached to `HitchLogScreen`. The exact screen shape
is a UI decision deferred to implementation.

---

### Dependency injection — `di/AppModule.kt`

The DI module registers:

- One singleton per formatter, collected into a `Map<ExportFormat, ChronicleFormatter>`.
- The platform-specific `FileSaver` actual (Android: needs `Context`; iOS: no dependencies).
- `ExportViewModel` as a scoped ViewModel receiving `logId` as a parameter.

---

## Package Structure Summary

```
commonMain/
  export/
    ExportFormat          ← sealed class (Text, Csv, Html, Xlsx)
    ChronicleFormatter    ← interface
    FileSaver             ← expect interface
  data/
    export/
      TextChronicleFormatter
      CsvChronicleFormatter
      HtmlChronicleFormatter
      XlsxChronicleFormatter
  ui/
    viewmodel/
      ExportViewModel
  di/
    AppModule             ← updated with export registrations

androidMain/
  export/
    AndroidFileSaver      ← actual FileSaver

iosMain/
  export/
    IosFileSaver          ← actual FileSaver
```

---

## Dependency Graph

```
ExportViewModel
  ├── Repository                (domain)
  ├── Map<ExportFormat, ChronicleFormatter>
  │     └── *ChronicleFormatter impls
  │           └── HitchLog / HitchLogRecord   (domain)
  └── FileSaver
        ├── AndroidFileSaver    (androidMain)
        └── IosFileSaver        (iosMain)
```

Nothing in `domain/` has an outgoing arrow toward `export/` or `data/export/`.

---

## Key Design Decisions

**Export code does not belong in `domain/`.**
Formatting and file I/O are infrastructure concerns. MIME types, byte arrays, and OS share
sheets are not part of the hitchhiking race problem.

**`ChronicleFormatter` returns bytes, not a string.**
XLSX is a binary format. A string return type would immediately require a special case.
Bytes work uniformly for all four formats.

**`FileSaver` is an `expect` interface, not an `expect class`.**
An interface supports test fakes (e.g. an in-memory saver) without touching platform code.

**Formatter implementations live in `data/export/`, not `export/`.**
The `export/` package holds contracts only. Implementations belong in `data/`, consistent
with the existing `domain/` → `data/` convention already established in the project.

**The share sheet is the delivery mechanism on both platforms.**
Rather than silently writing to the file system, the share sheet gives the user explicit
control over where the exported file goes. This also avoids storage permission complexity
on both Android and iOS.
