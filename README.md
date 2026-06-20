# JSON Orderly: Sort, Diff, Compare and Formatter

[![JetBrains Plugin](https://img.shields.io/badge/JetBrains-Marketplace-orange)](https://plugins.jetbrains.com)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)

An all-in-one IntelliJ IDEA plugin for **sorting**, **comparing**, **formatting**, and **viewing** JSON data. Deep sort JSON by keys, diff two JSON structures side by side, and pretty-print with clean indentation.

> **Keywords:** json formatter, json beautifier, json diff, json compare, json sort, json viewer, json pretty print, json parser

---

## Features

### JSON Formatter and Beautifier
- **Pretty Print** — Paste messy or minified JSON and get clean, indented output
- **Deep Key Sorting** — Recursively sorts all object keys at every nesting level, including objects inside arrays
- **Value Integrity** — All original values (numbers, strings, booleans) are strictly preserved without any transformation
- **Lenient JSON Parser** — Handles trailing commas, single-quoted strings, unquoted keys, and comments (`//` and `/* */`)

### JSON Diff and Compare
- **Side-by-Side Comparison** — Compare two JSON structures and identify all structural differences
- **Color-Coded Diff Table** — Red for value changed, purple for only in JSON 1, teal for only in JSON 2
- **Three Diff Types** — Value changed, removed (only in JSON 1), and added (only in JSON 2)

### Navigation and Productivity
- **Click-to-Locate** — Double-click any key or value in the diff table to jump directly to its position in the JSON text
- **Search and Highlight** — Built-in case-insensitive search with match highlighting and keyboard navigation (▲/▼)
- **Line Numbers** — Line numbers displayed alongside JSON input areas for easy reference
- **Copy Support** — Right-click to copy cell values from the diff table or text selections from JSON areas
- **Memory Safety** — Pre-checks available memory before processing large JSON inputs

## Installation

### From JetBrains Marketplace
1. Open **Settings/Preferences** → **Plugins** → **Marketplace**
2. Search for **JSON Orderly**
3. Click **Install** and restart your IDE

### Manual Installation
1. Download the `.zip` or `.jar` from [Releases](../../releases)
2. Open **Settings/Preferences** → **Plugins** → **⚙️** → **Install Plugin from Disk...**
3. Select the downloaded file and restart

## Usage

1. Open the **JSON Compare** tool window from the right sidebar
2. Paste or type JSON into both input areas (JSON 1 and JSON 2)
3. Click **Start Compare**
4. Both JSONs are deep-sorted by keys, pretty-printed, and compared
5. Review differences in the color-coded diff table:
   - 🔴 **Value Changed** — The same key has different values in JSON 1 and JSON 2
   - 🟣 **Only in JSON 1** — The key exists only in JSON 1 (removed)
   - 🩵 **Only in JSON 2** — The key exists only in JSON 2 (added)
6. **Double-click** a key in the table → jumps to that key in the JSON text
7. **Double-click** a value → jumps to that value in the JSON text
8. Use the **search bar** above each JSON area to find text with keyboard navigation

## Requirements

- **IDE:** IntelliJ IDEA 2025.1+ (or any IntelliJ Platform-based IDE)
- **Java:** Bundled JBR 21+

## License

Apache License 2.0

---
---

# JSON Orderly: Sort, Diff, Compare and Formatter（中文说明）

一款集 **排序**、**对比**、**格式化**、**查看** 于一体的 IntelliJ IDEA JSON 插件。支持按 key 深度排序、并排 diff 对比、美化输出。

> **关键词：** json 格式化, json 美化, json 对比, json 比较, json diff, json 排序, json 查看器, json 解析, json 美化输出

---

## 功能特性

### JSON 格式化与美化
- **美化输出** — 粘贴混乱或压缩的 JSON，自动获得整洁的缩进格式
- **深度 Key 排序** — 递归排序所有层级的对象 key，包括数组内的对象
- **值完整性** — 所有原始值（数字、字符串、布尔值）严格保留，不做任何格式变换
- **宽松解析器** — 支持尾部逗号、单引号字符串、无引号 key 和注释（`//` 和 `/* */`）

### JSON 对比与 Diff
- **并排对比** — 对比两个 JSON 结构，发现所有结构差异
- **色彩编码差异表** — 红色表示值变更，紫色表示仅在 JSON 1 中，青色表示仅在 JSON 2 中
- **三种差异类型** — 值变更、已删除（仅在 JSON 1 中）、已新增（仅在 JSON 2 中）

### 导航与效率
- **双击定位** — 双击差异表中的任意 key 或 value，直接跳转到 JSON 文本中的对应位置
- **搜索高亮** — 内置不区分大小写的搜索，支持匹配高亮和键盘导航（▲/▼）
- **行号显示** — JSON 输入区域旁显示行号，方便定位
- **复制支持** — 右键复制差异表中的单元格值或 JSON 区域的文本选区
- **内存安全** — 处理大型 JSON 前自动预检可用内存

## 安装方式

### 从 JetBrains Marketplace 安装
1. 打开 **Settings/Preferences** → **Plugins** → **Marketplace**
2. 搜索 **JSON Orderly**
3. 点击 **Install** 并重启 IDE

### 手动安装
1. 从 [Releases](../../releases) 下载 `.zip` 或 `.jar` 文件
2. 打开 **Settings/Preferences** → **Plugins** → **⚙️** → **Install Plugin from Disk...**
3. 选择下载的文件并重启

## 使用方法

1. 从右侧边栏打开 **JSON Compare** 工具窗口
2. 将 JSON 粘贴到两个输入框中（JSON 1 和 JSON 2）
3. 点击 **Start Compare**
4. 两个 JSON 会被深度排序、美化输出并进行对比
5. 在色彩编码的差异表中查看差异：
    - 🔴 **值变更（Value Changed）** — 相同的 key 在 JSON 1 和 JSON 2 中有不同的值
    - 🟣 **仅在 JSON 1 中** — 该 key 只存在于 JSON 1 中（已删除）
    - 🩵 **仅在 JSON 2 中** — 该 key 只存在于 JSON 2 中（已新增）
6. **双击**表中的 key → 跳转到 JSON 文本中对应的 key 位置
7. **双击**表中的 value → 跳转到 JSON 文本中对应的 value 位置
8. 使用每个 JSON 区域上方的**搜索栏**查找文本，支持键盘导航

## 环境要求

- **IDE：** IntelliJ IDEA 2025.1+（或任何基于 IntelliJ 平台的 IDE，如 PyCharm、WebStorm、GoLand 等）
- **Java：** 内置 JBR 21+

## 开源协议

Apache License 2.0