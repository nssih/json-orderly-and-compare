<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# JSON Orderly and Compare Changelog

## [Unreleased]

## [1.0.1] - 2026-06-24

### Added
- Character-level diff highlighting in JSON input areas: after comparing, changed characters within modified values are highlighted in red directly in the formatted JSON text, making it easy to spot small differences at a glance
- Line numbers in input areas now correctly align with wrapped lines using precise character-position lookup instead of fixed line-height estimation

### Fixed
- Fixed line number misalignment when text wraps due to narrow input area width
- Fixed stale diff highlights appearing when a new comparison is started before the previous one finishes rendering
- Fixed Graphics2D resource leak in search field painting under rare repaint error conditions
- Fixed potential StackOverflowError when parsing extremely deeply nested JSON (now reports a clear error at 500 levels)
- Fixed executor thread leak: background highlight threads are now properly shut down when the tool window is closed

## [1.0.0] - 2025-06-20

### Added
- Deep key sorting for JSON objects at all nesting levels
- Side-by-side JSON comparison with structural diff detection
- Color-coded diff table (red for modified, purple for removed, teal for added)
- Double-click navigation to locate keys and values in JSON text
- Built-in JSON parser with lenient mode (trailing commas, single quotes, comments)
- Case-insensitive text search with match highlighting and keyboard navigation
- Line number display alongside JSON input areas
- Right-click copy support for diff table cells and text selections
- Memory pre-check for large JSON inputs
- Value integrity preservation — all original values kept unchanged
- Zero external dependencies — fully self-contained JSON module
