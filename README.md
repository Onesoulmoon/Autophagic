# AUTOPHAGIC

### Android Storage Intelligence & Filesystem Visualization

**Observe. Map. Investigate. Manage.**

AUTOPHAGIC is an Android storage analysis and filesystem visualization application inspired by tools such as WizTree, WinDirStat and SpaceSniffer.

Its purpose is simple: make it easier to understand what actually occupies your device's storage.

Instead of presenting storage consumption as a handful of generic categories and percentage bars, AUTOPHAGIC aims to provide a detailed, interactive view of files and directories, allowing users to investigate storage usage down to individual files.

Through hierarchical treemaps, directory exploration, file analysis, storage statistics and intelligent discovery tools, AUTOPHAGIC aims to bring desktop-style storage investigation to Android.

It is not intended to be another generic Android cleaner.

It is a storage investigation tool.

---

## Table of Contents

- [Overview](#overview)
- [Design Philosophy](#design-philosophy)
- [Core Features](#core-features)
  - [Storage Scanning](#1-storage-scanning)
  - [Interactive Treemap](#2-interactive-treemap)
  - [Filesystem Explorer](#3-filesystem-explorer)
  - [Storage Observatory](#4-storage-observatory)
  - [File Management](#5-file-management)
  - [Duplicate Detection](#6-duplicate-file-detection)
  - [Storage History](#7-storage-history)
  - [Intelligent Storage Investigation](#8-intelligent-storage-investigation)
  - [Advanced Tools](#9-advanced-tools)
- [Interface & Experience](#interface--experience)
- [Android Compatibility & Storage Access](#android-compatibility--storage-access)
- [Privacy & Security](#privacy--security)
- [Technical Architecture](#technical-architecture)
- [Project Structure](#project-structure)
- [Development Roadmap](#development-roadmap)
- [Installation](#installation)
- [Building from Source](#building-from-source)
- [Permissions](#permissions)
- [Limitations](#limitations)
- [Contributing](#contributing)
- [License](#license)

---

# Overview

Android devices increasingly store large amounts of data: photographs, videos, downloaded files, application media, archives, documents, games and miscellaneous content.

However, understanding where that storage actually goes is not always straightforward.

Most built-in storage managers provide broad categories without offering the level of detail needed to investigate individual files and directories.

AUTOPHAGIC approaches the problem differently.

It aims to provide:

- A visual representation of storage consumption.
- Hierarchical filesystem exploration.
- Recursive directory size analysis.
- Large-file discovery.
- File-type classification.
- Duplicate-file investigation.
- Storage usage comparisons.
- Manual file management.
- Historical storage analysis.

The central feature is an interactive treemap where the size of each rectangle corresponds to the amount of storage occupied by a file or directory.

Large files become immediately visible. Large directories can be explored recursively. Individual items can be inspected without navigating through dozens of folders manually.

## Design Philosophy

AUTOPHAGIC follows four fundamental principles.

### 1. Visibility

Users should be able to understand their storage rather than simply being told that it is full.

### 2. Transparency

Every reported size, classification and recommendation should have an understandable basis.

The application should distinguish between measured information, calculated information, estimated information and unavailable information.

### 3. Control

AUTOPHAGIC should never silently remove user files.

Storage analysis and cleanup are separate operations. Users remain responsible for approving destructive actions.

### 4. Local-first operation

Storage analysis should happen locally on the device.

No account, mandatory cloud service or remote file upload should be required.

---

# Core Features

The following describes the intended feature set. Individual capabilities will become available progressively as development advances.

## 1. Storage Scanning

The scanning engine is the foundation of AUTOPHAGIC.

It recursively examines accessible storage locations and collects metadata about files and directories.

### Scan modes

| Mode | Description |
|---|---|
| Quick Scan | Analyze common user-accessible storage locations. |
| Full Accessible Scan | Recursively analyze all accessible directories within the selected scope. |
| Custom Scan | Scan directories selected by the user. |
| Media Scan | Focus on images, videos and audio. |
| Large Files Scan | Prioritize files exceeding a configurable size. |
| Rescan | Refresh previously analyzed locations. |
| Comparison Scan | Compare a new scan against an earlier snapshot. |

### Collected metadata

Depending on file accessibility, AUTOPHAGIC aims to collect:

- File name.
- File size.
- Parent directory.
- Modification timestamp.
- MIME type.
- File extension.
- File category.
- Directory hierarchy.
- File and directory counts.
- Optional file hashes.
- Access and scanning errors.

### Scanning engine requirements

- Recursive directory traversal.
- Efficient metadata collection.
- Directory size aggregation.
- Background execution.
- Cancellation support.
- Progress reporting.
- Error handling.
- Scan result persistence.
- Incremental rescanning where practical.
- Memory-efficient handling of large directories.

Scanning should remain responsive without blocking the interface.

Progress reporting should include the current directory, processed files, scanned bytes and encountered errors.

---

## 2. Interactive Treemap

The treemap is the defining feature of AUTOPHAGIC.

Inspired by WizTree and similar desktop storage analyzers, it provides a visual representation of the filesystem.

Every rectangle represents a file or directory.

Its area corresponds to its storage size relative to the currently displayed hierarchy.

### Treemap interactions

- Tap to select an item.
- Double-tap directories to explore their contents.
- Long-press for contextual actions.
- Pinch-to-zoom.
- Breadcrumb navigation.
- Search and highlight.
- Switch between directory and file visualization.
- Inspect file metadata.
- Return to parent directories.
- Smooth transitions between hierarchy levels.

### Layout algorithms

Planned visualization modes:

**Squarified Treemap**

The default layout. Attempts to produce compact rectangles with reasonably balanced aspect ratios.

**Slice-and-Dice**

Divides the available space into directional sections.

**Ordered Treemap**

Maintains a more stable ordering between visualizations where practical.

### Color modes

| Mode | Purpose |
|---|---|
| File Type | Distinguish images, videos, archives, APKs and other formats. |
| Directory | Assign colors based on directory hierarchy. |
| Age | Visualize file modification age. |
| Size | Emphasize large files. |
| Category | Group content by storage category. |
| Custom | User-defined color configuration. |

The treemap should remain usable on devices with limited memory, including directories containing very large numbers of files.

---

## 3. Filesystem Explorer

Not every user wants to navigate storage visually.

AUTOPHAGIC will also provide a conventional directory explorer.

### Features

- Hierarchical directory navigation.
- Expandable folder tree.
- Recursive folder sizes.
- File and directory counts.
- Sorting by size.
- Sorting by name.
- Sorting by modification date.
- Sorting by extension.
- Hidden-file visibility.
- Breadcrumb navigation.
- Search within directories.
- Multi-selection.
- List and grid layouts.
- Directory-level storage indicators.

### Advanced filters

Users should be able to filter content by:

- Minimum and maximum file size.
- Extension.
- MIME type.
- Modification date.
- Directory location.
- File category.
- Hidden status.

Example searches:

- Files larger than 500 MB.
- Videos older than one year.
- APK files exceeding 100 MB.
- Archives not modified in six months.
- Files belonging to a specific directory.

---

## 4. Storage Observatory

The Storage Observatory provides a statistical overview of analyzed storage.

### Storage overview

- Total device storage.
- Used storage.
- Available storage.
- Scanned storage.
- File count.
- Directory count.
- Largest directories.
- Largest files.
- Storage distribution.
- File-type distribution.

### Largest Files

A dedicated view for identifying storage-heavy files.

Features:

- Top 100 files.
- Top 500 files.
- Complete results where available.
- Descending size sorting.
- Category filtering.
- Directory information.
- File properties.
- Direct file inspection.

### Largest Directories

Identify directories consuming the most space through recursive size calculations.

### File Type Analysis

Group files by extension and category.

Supported classification targets include:

- Images.
- Videos.
- Audio.
- Documents.
- Archives.
- APK packages.
- Installers.
- Unknown formats.
- Other files.

Users should be able to select a category and inspect its individual files.

### Visual reports

Planned visualizations include:

- Treemaps.
- Horizontal bar charts.
- Donut charts.
- Ranked directory lists.
- File-type breakdowns.

---

## 5. File Management

AUTOPHAGIC is intended to provide useful file operations directly from its analysis interface.

### Supported operations

| Operation | Purpose |
|---|---|
| Open | Open files using compatible Android applications. |
| Copy | Copy files and directories. |
| Move | Move accessible content. |
| Rename | Rename files and directories. |
| Delete | Delete selected content with confirmation. |
| Share | Use the Android sharing interface. |
| Archive | Create supported archives. |
| Extract | Extract supported archives. |
| Properties | Inspect detailed file information. |
| Copy Path | Copy an accessible path or URI. |

### File properties

Where available:

- File name.
- Size.
- MIME type.
- Extension.
- Parent directory.
- Modification date.
- File hash.
- Storage volume.
- Read/write accessibility.
- File classification.

### Safe deletion

Destructive operations must require explicit confirmation.

The confirmation interface should display:

- Selected file names.
- Number of selected items.
- Total selected size.
- Parent directories.
- Operation details.

The application should report failed operations rather than silently ignoring them.

A recycle-bin workflow may be supported where the underlying Android API or document provider allows it.

---

## 6. Duplicate File Detection

Duplicate detection aims to identify identical files occupying unnecessary additional storage.

The intended approach is staged to avoid hashing every file unnecessarily.

### Detection process

1. Group candidate files by size.
2. Compare partial content hashes.
3. Calculate full hashes for remaining candidates.
4. Group confirmed identical files.
5. Present results for manual review.

### Planned functionality

- Exact duplicate identification.
- Duplicate groups.
- Total space potentially recoverable.
- Original file location.
- File comparison.
- Manual selection.
- Batch operations with confirmation.

MD5, SHA-1 and SHA-256 may be supported for different verification use cases.

Duplicate detection should not automatically delete any files.

Similar-looking photographs and visually similar media are not the same as exact duplicates. Similarity analysis would require a separate implementation.

---

## 7. Storage History

AUTOPHAGIC aims to provide historical insight into how storage changes over time.

### Scan snapshots

Users can save snapshots containing:

- Directory hierarchy.
- File metadata.
- File sizes.
- Modification timestamps.
- Optional hashes.
- Scan scope.
- Scan completion information.
- Access errors.

Snapshots are optional and their metadata storage requirements should be visible.

### Snapshot comparison

Compare two scans to identify:

- Newly discovered files.
- Removed files.
- Modified files.
- Files that increased in size.
- Directories that grew.
- Directories that decreased.
- New large files.
- Changes in file-type distribution.

### Storage growth investigation

The application should answer practical questions through actual scan comparisons:

- What changed since my previous scan?
- Which directory grew the most?
- Which new files exceed 1 GB?
- What was removed?
- How has my Downloads directory changed?

Historical comparisons must account for scan scope and inaccessible locations. A file missing from a later scan should not automatically be classified as deleted if the directory was not accessible.

---

## 8. Intelligent Storage Investigation

AUTOPHAGIC should be capable of identifying potentially interesting storage patterns.

This is not intended to be a generic AI assistant.

Initially, findings should be generated through transparent rules and measurable metadata.

### Possible findings

- Very large files.
- Old files consuming significant space.
- Large archives.
- Exact duplicate files.
- Large downloaded installers.
- Unusually large media directories.
- Unknown file extensions.
- Empty directories.
- Large files in selected locations.

### Recommendation system

Examples:

| Finding | Suggested action |
|---|---|
| Large old video | Review or move. |
| Duplicate files | Compare copies. |
| Large archive | Inspect contents. |
| Old APK | Review installer. |
| Empty directory | Remove if desired. |
| Unknown large file | Inspect properties. |

A file's age, size or extension alone should never be treated as proof that it is safe to delete.

### Cleanup review queue

Potential cleanup candidates can be added to a review queue.

The user can then inspect all selected files, calculate the total size and explicitly authorize the operation.

---

## 9. Advanced Tools

Additional capabilities planned for future development.

### Archive Inspector

- Inspect supported archive contents.
- Display internal file names and sizes.
- Inspect archive hierarchy.
- View compressed and uncompressed sizes.
- Selective extraction.
- Archive metadata.

Potential formats include ZIP, TAR and 7z, depending on library support.

### Media Investigation

- Image dimensions.
- Video resolution.
- Video duration.
- Audio metadata.
- Image thumbnails.
- Video thumbnails.
- EXIF information where accessible.
- Media grouping by date.

### Advanced Search

- File name search.
- Extension search.
- Size-based queries.
- Date ranges.
- Directory-scoped search.
- Optional regular expressions.
- Saved search filters.

### Exportable Reports

Planned export formats:

- CSV.
- JSON.
- TXT.
- HTML.

Reports may include directory breakdowns, largest files, file-type statistics, scan errors and snapshot comparisons.

### Diagnostic Mode

A secondary technical interface for users who prefer compact system-style information.

Example:

```text
AUTOPHAGIC :: STORAGE DIAGNOSTICS

VOLUME          INTERNAL
SCAN STATUS     COMPLETE
FILES           148,203
DIRECTORIES     18,412
SCANNED SIZE    86.42 GB
ACCESS ERRORS   14

TOP DIRECTORIES
------------------------------------------------
Android/media       21.84 GB
DCIM                14.22 GB
Movies               8.91 GB
Download             6.32 GB
Documents            2.14 GB
------------------------------------------------
```

The figures above are illustrative.

---

# Interface & Experience

AUTOPHAGIC uses a dark, technical visual identity inspired by industrial software, filesystem utilities and forensic analysis tools.

### Visual direction

- Deep charcoal backgrounds.
- Muted violet accents.
- Desaturated neutral typography.
- Monospaced technical information.
- Compact but readable layouts.
- Thin separators.
- Restrained animations.
- Minimal decorative elements.

### Navigation

The proposed primary navigation consists of:

| Section | Purpose |
|---|---|
| Scan | Scan configuration, progress and results. |
| Map | Interactive treemap and filesystem navigation. |
| Analysis | Storage statistics and findings. |
| History | Saved snapshots and comparisons. |

Settings, permissions and file operations remain accessible through secondary navigation and contextual actions.

The interface should support both portrait and landscape orientations, with particular attention to treemap usability on larger displays.

---

# Android Compatibility & Storage Access

Android applies scoped-storage restrictions that prevent ordinary applications from freely inspecting every directory on the device.

AUTOPHAGIC is designed around the access mechanisms Android provides.

### MediaStore

Used to discover and access indexed media content, subject to applicable permissions.

### Storage Access Framework

Allows users to explicitly authorize access to selected directories and documents.

### App-specific storage

Allows access to AUTOPHAGIC's own application directories.

### Broad shared-storage access

`MANAGE_EXTERNAL_STORAGE` may provide broader access to shared storage on supported Android versions, subject to Android restrictions and distribution policies.

### Important distinction

AUTOPHAGIC does not assume that all internal storage is accessible.

The application must distinguish:

- Successfully scanned locations.
- Partially scanned locations.
- Inaccessible locations.
- Locations excluded from the scan.
- Storage reported by Android but not individually indexed.

System-level storage usage and the sum of scanned files are different measurements and should not be presented as interchangeable.

---

# Privacy & Security

AUTOPHAGIC follows a local-first approach.

Core principles:

- No mandatory account.
- No mandatory cloud connection.
- No remote file uploads.
- Local storage analysis.
- Explicit permission requests.
- User-controlled scan history.
- No automatic deletion.
- Transparent destructive operations.

File metadata and scan history should remain on the device unless the user explicitly exports them.

---

# Technical Architecture

The intended implementation is native Android.

| Component | Technology |
|---|---|
| Programming Language | Kotlin |
| UI Framework | Jetpack Compose |
| Architecture | MVVM + Repository |
| Database | Room |
| Asynchronous Operations | Kotlin Coroutines + Flow |
| Background Processing | WorkManager |
| File Access | MediaStore + Storage Access Framework |
| System Storage Information | Android storage APIs |
| Preferences | DataStore |
| Dependency Injection | Hilt or Koin |
| Visualization | Custom Compose Canvas / custom renderer |
| Testing | JUnit + Android Instrumentation Tests |

### Architecture goals

- Separate filesystem scanning from UI presentation.
- Keep expensive operations off the main thread.
- Use database-backed scan results.
- Avoid unnecessary memory allocations.
- Support large directories.
- Provide cancellation and error handling.
- Make the treemap renderer independent of scan implementation.
- Keep file operations permission-aware.

### Database model

The proposed Room database contains the following principal entities:

**ScanSession**

Stores scan metadata, configuration, scope and completion status.

**FileEntry**

Stores individual file information, including size, extension, MIME type and modification timestamp.

**DirectoryEntry**

Stores directory hierarchy, recursive sizes and file counts.

**ScanSnapshot**

Stores references to saved scan states.

**StorageFinding**

Stores rule-generated storage findings and recommendations.

This structure is intended to support the treemap, filesystem explorer, analysis dashboard and historical comparisons.

---

# Project Structure

The following is a proposed logical organization. Actual package names and modules may change during implementation.

```text
AUTOPHAGIC/
│
├── app/
│   ├── ui/
│   │   ├── dashboard/
│   │   ├── scanner/
│   │   ├── treemap/
│   │   ├── explorer/
│   │   ├── analysis/
│   │   ├── history/
│   │   └── settings/
│   │
│   ├── data/
│   │   ├── database/
│   │   ├── repository/
│   │   ├── models/
│   │   └── preferences/
│   │
│   ├── scanner/
│   │   ├── engine/
│   │   ├── traversal/
│   │   ├── metadata/
│   │   └── classification/
│   │
│   ├── visualization/
│   │   ├── treemap/
│   │   ├── algorithms/
│   │   └── rendering/
│   │
│   ├── filesystem/
│   │   ├── access/
│   │   ├── operations/
│   │   └── permissions/
│   │
│   ├── analysis/
│   │   ├── duplicates/
│   │   ├── findings/
│   │   └── comparison/
│   │
│   └── core/
│       ├── common/
│       ├── utilities/
│       └── design/
│
├── docs/
│   ├── architecture/
│   ├── screenshots/
│   └── development/
│
└── README.md
```

---

# Development Roadmap

AUTOPHAGIC is intended to evolve progressively, with scan accuracy and visualization taking priority over secondary features.

## Phase I — Storage Analysis Foundation

- [ ] Project architecture.
- [ ] Permission management.
- [ ] Storage target selection.
- [ ] Recursive scanning engine.
- [ ] File metadata collection.
- [ ] Directory size aggregation.
- [ ] Scan progress interface.
- [ ] Scan cancellation.
- [ ] Room database.
- [ ] Basic filesystem explorer.
- [ ] Largest files.
- [ ] Storage overview.

## Phase II — Treemap Engine

- [ ] Squarified treemap algorithm.
- [ ] Directory hierarchy visualization.
- [ ] Interactive selection.
- [ ] Directory zoom.
- [ ] Breadcrumb navigation.
- [ ] File information panel.
- [ ] File-type coloring.
- [ ] Smooth transitions.
- [ ] Large-directory rendering optimization.

## Phase III — Advanced Analysis

- [ ] File-type breakdown.
- [ ] Largest directories.
- [ ] Advanced filtering.
- [ ] Duplicate detection.
- [ ] File hashing.
- [ ] Storage findings.
- [ ] Cleanup review queue.

## Phase IV — File Management

- [ ] Copy.
- [ ] Move.
- [ ] Rename.
- [ ] Delete.
- [ ] Multi-selection.
- [ ] File properties.
- [ ] Share integration.
- [ ] Archive creation.
- [ ] Archive extraction.

## Phase V — Storage History

- [ ] Scan snapshots.
- [ ] Snapshot comparison.
- [ ] New/deleted/modified file detection.
- [ ] Directory growth analysis.
- [ ] Historical charts.
- [ ] Exportable reports.

## Phase VI — Advanced Features

- [ ] Archive inspector.
- [ ] Media metadata.
- [ ] Saved searches.
- [ ] Advanced treemap modes.
- [ ] Diagnostic interface.
- [ ] Incremental scan improvements.
- [ ] Additional performance optimizations.

---

# Installation

Installation instructions will be added when a distributable build is available.

For development builds, the project can be cloned and built using Android Studio.

# Building from Source

Requirements:

- Android Studio.
- Compatible JDK.
- Android SDK matching the project's configured compile SDK.
- Gradle version specified by the project wrapper.

Clone the repository:

```bash
git clone https://github.com/Onesoulmoon/AUTOPHAGIC.git
```

Enter the project directory:

```bash
cd AUTOPHAGIC
```

Build the debug APK:

```bash
./gradlew assembleDebug
```

On Windows:

```powershell
gradlew.bat assembleDebug
```

The generated APK is normally located at:

```text
app/build/outputs/apk/debug/
```

Actual build requirements will be documented alongside the project configuration.

# Permissions

AUTOPHAGIC requests storage access according to the features being used.

The exact permissions depend on Android version, scan scope and implementation.

The application should explain why each permission is needed and provide alternatives where broader access is unavailable.

# Limitations

AUTOPHAGIC is subject to Android's storage security model.

Important limitations include:

- Other applications' private internal directories are generally inaccessible.
- Scoped storage restricts access to certain locations.
- Some document providers expose incomplete metadata.
- Recursive size calculations depend on accessible files.
- System storage usage can differ from the sum of scanned files.
- File operations may require additional user authorization.
- Broad storage access is subject to Android and Google Play policies.

These are platform constraints, not scanning errors that can simply be bypassed by the application.

---

# Contributing

Contributions, suggestions and technical discussions are welcome.

Areas where contributions may be particularly useful:

- Filesystem traversal optimization.
- Treemap algorithms.
- Android storage compatibility.
- Large-directory rendering.
- File classification.
- Database optimization.
- Accessibility.
- UI and interaction improvements.
- Testing across Android versions and devices.

Please open an issue before submitting substantial architectural changes.

---

# Project Philosophy

AUTOPHAGIC is built around a straightforward idea:

**Your storage should not be a black box.**

Users should be able to inspect it, understand it and decide what to do with it.

No fake optimization. No blind cleanup. No unnecessary cloud dependency.

Just a clear, detailed and visual understanding of the files occupying your device.

---

**AUTOPHAGIC — Observe. Map. Investigate. Manage.**
:::3. GitHub Release section
For the Releases page, I recommend using a versioned release structure rather than putting the entire roadmap into the release notes.

Since we haven't established which features are already implemented and tested, this is an initial release template for the first functional build. It should only be published after the corresponding features are verified.
:::writing{variant="document" id="73184"}
# AUTOPHAGIC — v0.1.0

### Initial Development Release

**AUTOPHAGIC — Android Storage Intelligence**

This is the initial development release of AUTOPHAGIC, an Android storage analysis and filesystem visualization project inspired by WizTree.

The objective is to bring detailed storage investigation to Android through interactive visualizations, directory analysis and file-level inspection.

### What's Included

*Replace or confirm these entries against the actual build before publishing.*

- Initial Android application structure.
- Storage access and permission handling.
- Storage scanning foundation.
- File and directory metadata collection.
- Basic storage overview.
- Initial filesystem navigation.
- Early treemap visualization, if implemented.
- Initial user interface and design system.

### Project Direction

AUTOPHAGIC is being developed around several major components:

- Interactive filesystem treemap.
- Recursive directory size analysis.
- Largest-file and largest-directory discovery.
- File-type classification.
- Advanced filesystem exploration.
- Duplicate-file detection.
- Manual file management.
- Storage snapshots and comparisons.
- Local storage investigation.

### Important Notes

AUTOPHAGIC is under active development.

Not all planned features are necessarily available in this release. Android's scoped-storage restrictions also affect which directories and files can be analyzed.

This release should be considered an early development build rather than a feature-complete storage analyzer.

### Feedback & Bug Reports

Feedback is welcome, particularly regarding:

- Scan accuracy.
- Storage permission issues.
- Treemap rendering.
- Performance with large directories.
- Android compatibility.
- Interface and usability.

Please report reproducible issues through the GitHub Issues section.

---

**AUTOPHAGIC**
*Observe. Map. Investigate. Manage.*
:::
