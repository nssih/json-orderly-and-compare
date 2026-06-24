package com.json.tool.ui;

import com.json.tool.json.*;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.ui.JBColor;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.json.tool.model.JsonDiffItem;
import com.json.tool.model.JsonDiffItem.DiffType;
import com.json.tool.service.JsonCompareService;
import com.json.tool.service.JsonSortService;
import com.json.tool.util.NotificationHelper;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public class JsonComparePanel extends JPanel implements Disposable {

    private final Project project;
    private final SearchableTextPanel jsonInput1 = new SearchableTextPanel();
    private final SearchableTextPanel jsonInput2 = new SearchableTextPanel();
    private final JButton compareButton = new JButton("Start Compare");
    private final JButton clearButton = new JButton("Clear");
    private final JTable diffTable;
    private final JBLabel summaryLabel = new JBLabel(" ");

    private final JsonSortService sortService = new JsonSortService();
    private final JsonCompareService compareService = new JsonCompareService();
    private volatile boolean taskCancelled = false;

    private final ExecutorService highlightExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "lcs-highlight-worker");
        t.setDaemon(true);
        return t;
    });

    // Incremented each time applyDiffHighlights() is called; async tasks check this to discard stale results
    private final AtomicLong highlightGeneration = new AtomicLong(0);

    // Max product of two value lengths for LCS; beyond this fall back to full-value highlight
    private static final long MAX_LCS_CELLS = 4_000_000L;

    public JsonComparePanel(@NotNull Project project) {
        this.project = project;
        setLayout(new BorderLayout());

        diffTable = createDiffTable();

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        mainSplit.setResizeWeight(0.5);
        mainSplit.setDividerSize(1);
        mainSplit.setContinuousLayout(true);
        mainSplit.setBorder(null);
        mainSplit.setLeftComponent(buildLeftPanel());
        mainSplit.setRightComponent(buildRightPanel());

        add(mainSplit, BorderLayout.CENTER);
        initButtonListeners();
        Disposer.register(project, this);
    }

    @Override
    public void dispose() {
        highlightExecutor.shutdownNow();
    }

    private JPanel buildLeftPanel() {
        JPanel panel = new JPanel(new BorderLayout());

        JSplitPane inputSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        inputSplit.setResizeWeight(0.5);
        inputSplit.setDividerSize(1);
        inputSplit.setContinuousLayout(true);
        inputSplit.setBorder(null);
        inputSplit.setTopComponent(wrapInputArea("JSON 1", jsonInput1));
        inputSplit.setBottomComponent(wrapInputArea("JSON 2", jsonInput2));

        panel.add(inputSplit, BorderLayout.CENTER);
        panel.add(buildButtonBar(), BorderLayout.SOUTH);
        return panel;
    }

    private JPanel wrapInputArea(String title, SearchableTextPanel searchable) {
        JPanel wrapper = new JPanel(new BorderLayout());
        JBLabel header = new JBLabel(title);
        header.setFont(header.getFont().deriveFont(Font.BOLD));
        header.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        wrapper.add(header, BorderLayout.NORTH);
        wrapper.add(searchable, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel buildButtonBar() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        compareButton.setFont(compareButton.getFont().deriveFont(Font.BOLD));
        panel.add(compareButton);
        panel.add(clearButton);
        return panel;
    }

    private JTable createDiffTable() {
        String[] columns = {"JSON-Key", "Difference", "JSON 1 (Value)", "JSON 2 (Value)"};
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setRowHeight(26);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().setColumnSelectionAllowed(false);
        table.setCellSelectionEnabled(true);
        table.setSurrendersFocusOnKeystroke(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(200);
        table.getColumnModel().getColumn(1).setPreferredWidth(110);
        table.getColumnModel().getColumn(1).setMaxWidth(130);
        table.getColumnModel().getColumn(2).setPreferredWidth(150);
        table.getColumnModel().getColumn(3).setPreferredWidth(150);
        table.setDefaultRenderer(Object.class, new DiffTableCellRenderer());

        JPopupMenu popup = new JPopupMenu();
        JMenuItem copyItem = new JMenuItem("Copy");
        copyItem.addActionListener(e -> {
            int row = table.getSelectedRow();
            int col = table.getSelectedColumn();
            if (row >= 0 && col >= 0) {
                Object value = table.getValueAt(row, col);
                if (value != null && !value.toString().isEmpty()) {
                    java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                            .setContents(new java.awt.datatransfer.StringSelection(value.toString()), null);
                }
            }
        });
        popup.add(copyItem);
        table.setComponentPopupMenu(popup);

        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = table.rowAtPoint(e.getPoint());
                    int col = table.columnAtPoint(e.getPoint());
                    if (row < 0) return;

                    if (col == 0) {
                        String path = (String) table.getValueAt(row, 0);
                        String type = (String) table.getValueAt(row, 1);
                        if ("Only in JSON 2".equals(type)) {
                            locateKey(jsonInput2.getTextArea(), path);
                        } else {
                            locateKey(jsonInput1.getTextArea(), path);
                        }
                    } else if (col == 2) {
                        String path = (String) table.getValueAt(row, 0);
                        String value = (String) table.getValueAt(row, 2);
                        locateValue(jsonInput1.getTextArea(), path, value);
                    } else if (col == 3) {
                        String path = (String) table.getValueAt(row, 0);
                        String value = (String) table.getValueAt(row, 3);
                        locateValue(jsonInput2.getTextArea(), path, value);
                    }
                }
            }
        });

        return table;
    }

    private static String extractLastKey(String path) {
        if (path == null || path.isEmpty()) return "";
        int dotIdx = path.lastIndexOf('.');
        String segment = (dotIdx >= 0) ? path.substring(dotIdx + 1) : path;
        int bracketIdx = segment.indexOf('[');
        return (bracketIdx >= 0) ? segment.substring(0, bracketIdx) : segment;
    }

    /**
     * Resolves a full dot-notation path (e.g. "a.b.items[2].name") in the formatted JSON text
     * and returns the character offset just after the colon+space of the final key,
     * i.e. the start of the value region on that line.
     * Returns -1 if the path cannot be resolved.
     */
    private static int resolvePathOffset(String content, String path) {
        if (path == null || path.isEmpty()) return -1;

        List<String> segments = splitPath(path);
        if (segments.isEmpty()) return -1;

        int searchFrom = 0;

        for (int si = 0; si < segments.size(); si++) {
            String seg = segments.get(si);
            boolean isLast = (si == segments.size() - 1);

            if (seg.startsWith("[")) {
                // Array index: advance searchFrom to the start of the idx-th element
                int idx = Integer.parseInt(seg.substring(1, seg.length() - 1));
                // Find the '[' of this array starting from searchFrom
                int arrayOpen = content.indexOf('[', searchFrom);
                if (arrayOpen < 0) return -1;
                int p = arrayOpen + 1;
                // Skip leading whitespace
                while (p < content.length() && isWhitespace(content.charAt(p))) p++;
                // Skip idx elements
                for (int count = 0; count < idx; count++) {
                    if (p >= content.length() || content.charAt(p) == ']') return -1;
                    p = skipElement(content, p);
                    // Skip comma and whitespace between elements
                    while (p < content.length() && (content.charAt(p) == ',' || isWhitespace(content.charAt(p)))) p++;
                }
                if (p >= content.length() || content.charAt(p) == ']') return -1;
                searchFrom = p;
            } else {
                // Object key segment — search within the block starting at searchFrom
                String keyToken = "\"" + seg + "\"";
                // Determine the end boundary of the current block so we don't escape it
                int blockEnd = findBlockEnd(content, searchFrom);
                int keyPos = content.indexOf(keyToken, searchFrom);
                if (keyPos < 0 || keyPos >= blockEnd) return -1;

                int colonPos = content.indexOf(':', keyPos + keyToken.length());
                if (colonPos < 0 || colonPos >= blockEnd) return -1;

                int valueStart = colonPos + 1;
                while (valueStart < content.length() && content.charAt(valueStart) == ' ') valueStart++;

                if (isLast) {
                    return valueStart;
                } else {
                    // Advance searchFrom into the value for the next segment
                    searchFrom = valueStart;
                }
            }
        }
        return -1;
    }

    private static boolean isWhitespace(char c) {
        return c == ' ' || c == '\n' || c == '\r' || c == '\t';
    }

    /**
     * Returns the position just past the closing brace/bracket of the block that
     * contains {@code pos}, or {@code content.length()} if pos is not inside a block.
     */
    private static int findBlockEnd(String content, int pos) {
        // Walk backwards to find the opening { or [ that contains pos
        int depth = 0;
        for (int i = pos - 1; i >= 0; i--) {
            char c = content.charAt(i);
            if (c == '}' || c == ']') depth++;
            else if (c == '{' || c == '[') {
                if (depth == 0) return skipBlock(content, i, c, c == '{' ? '}' : ']');
                depth--;
            }
        }
        return content.length();
    }

    /** Splits "a.b[0].c[1].d" into ["a", "b", "[0]", "c", "[1]", "d"]. */
    private static List<String> splitPath(String path) {
        List<String> result = new ArrayList<>();
        int i = 0;
        while (i < path.length()) {
            if (path.charAt(i) == '[') {
                int close = path.indexOf(']', i);
                if (close < 0) break;
                result.add(path.substring(i, close + 1));
                i = close + 1;
                if (i < path.length() && path.charAt(i) == '.') i++;
            } else {
                int dot = path.indexOf('.', i);
                int bracket = path.indexOf('[', i);
                int end;
                if (dot < 0 && bracket < 0) end = path.length();
                else if (dot < 0) end = bracket;
                else if (bracket < 0) end = dot;
                else end = Math.min(dot, bracket);
                result.add(path.substring(i, end));
                i = end;
                if (i < path.length() && path.charAt(i) == '.') i++;
            }
        }
        return result;
    }

    /** Returns the position just past the end of the JSON element starting at {@code pos}. */
    private static int skipElement(String content, int pos) {
        if (pos >= content.length()) return pos;
        char c = content.charAt(pos);
        if (c == '{') return skipBlock(content, pos, '{', '}');
        if (c == '[') return skipBlock(content, pos, '[', ']');
        if (c == '"') {
            int p = pos + 1;
            while (p < content.length()) {
                char ch = content.charAt(p);
                if (ch == '\\') { p += 2; continue; }
                if (ch == '"') return p + 1;
                p++;
            }
            return p;
        }
        // number / bool / null — scan until delimiter
        int p = pos;
        while (p < content.length()) {
            char ch = content.charAt(p);
            if (ch == ',' || ch == ']' || ch == '}' || ch == '\n') break;
            p++;
        }
        return p;
    }

    private static int skipBlock(String content, int pos, char open, char close) {
        int depth = 0;
        int p = pos;
        boolean inString = false;
        while (p < content.length()) {
            char c = content.charAt(p);
            if (inString) {
                if (c == '\\') { p += 2; continue; }
                if (c == '"') inString = false;
            } else {
                if (c == '"') inString = true;
                else if (c == open) depth++;
                else if (c == close) { depth--; if (depth == 0) return p + 1; }
            }
            p++;
        }
        return p;
    }

    private void locateKey(JTextArea textArea, String path) {
        if (path == null || path.isEmpty()) return;
        String content = textArea.getText();
        if (content.isEmpty()) return;

        int valueStart = resolvePathOffset(content, path);
        if (valueStart < 0) {
            // Fallback: search by last key only
            String key = extractLastKey(path);
            if (key.isEmpty()) return;
            String keyToken = "\"" + key + "\"";
            int pos = content.indexOf(keyToken);
            if (pos < 0) return;
            scrollAndSelect(textArea, pos, pos + keyToken.length());
            return;
        }

        // Highlight the key token before the colon
        String key = extractLastKey(path);
        String keyToken = "\"" + key + "\"";
        int keyEnd = content.lastIndexOf(keyToken, valueStart);
        if (keyEnd >= 0) {
            scrollAndSelect(textArea, keyEnd, keyEnd + keyToken.length());
        } else {
            scrollAndSelect(textArea, valueStart, valueStart);
        }
    }

    private void locateValue(JTextArea textArea, String path, String value) {
        if (value == null || value.isEmpty()) return;
        String content = textArea.getText();
        if (content.isEmpty()) return;

        String searchFor;
        if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
            String innerValue = value.substring(1, value.length() - 1);
            searchFor = "\"" + escapeJsonString(innerValue) + "\"";
        } else {
            searchFor = value;
        }

        int valueStart = resolvePathOffset(content, path);
        if (valueStart >= 0 && content.startsWith(searchFor, valueStart)) {
            scrollAndSelect(textArea, valueStart, valueStart + searchFor.length());
            return;
        }

        // Fallback: key-assisted search
        String key = extractLastKey(path);
        int foundPos = -1, foundEnd = -1;
        if (!key.isEmpty()) {
            String keySearch = "\"" + key + "\"";
            int keyPos = content.indexOf(keySearch);
            while (keyPos >= 0) {
                int colonPos = content.indexOf(':', keyPos + keySearch.length());
                if (colonPos >= 0) {
                    int lineEnd = content.indexOf('\n', colonPos);
                    if (lineEnd < 0) lineEnd = content.length();
                    int found = content.indexOf(searchFor, colonPos + 1);
                    if (found >= 0 && found < lineEnd) {
                        foundPos = found;
                        foundEnd = found + searchFor.length();
                        break;
                    }
                }
                keyPos = content.indexOf(keySearch, keyPos + 1);
            }
        }
        if (foundPos < 0) {
            foundPos = content.indexOf(searchFor);
            if (foundPos >= 0) foundEnd = foundPos + searchFor.length();
        }
        if (foundPos >= 0) {
            scrollAndSelect(textArea, foundPos, foundEnd);
        }
    }

    /**
     * Selects [start, end) in the text area and scrolls to make the selection visible,
     * without stealing keyboard focus from the currently focused component.
     */
    private static void scrollAndSelect(JTextArea textArea, int start, int end) {
        try {
            textArea.requestFocusInWindow();
            textArea.setCaretPosition(start);
            if (end > start) textArea.moveCaretPosition(end);
        } catch (IllegalArgumentException ignored) {
        }
    }

    private static String escapeJsonString(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private JPanel buildRightPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        summaryLabel.setFont(summaryLabel.getFont().deriveFont(Font.BOLD));
        summaryLabel.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        panel.add(summaryLabel, BorderLayout.NORTH);
        panel.add(new JBScrollPane(diffTable), BorderLayout.CENTER);
        return panel;
    }

    private void initButtonListeners() {
        compareButton.addActionListener(e -> startCompare());
        clearButton.addActionListener(e -> {
            taskCancelled = true;
            highlightGeneration.incrementAndGet();
            jsonInput1.clearDiffHighlights();
            jsonInput2.clearDiffHighlights();
            jsonInput1.getTextArea().setText("");
            jsonInput2.getTextArea().setText("");
            jsonInput1.clearSearch();
            jsonInput2.clearSearch();
            ((DefaultTableModel) diffTable.getModel()).setRowCount(0);
            summaryLabel.setText(" ");
        });
    }

    public void focusJsonInput1() {
        jsonInput1.getTextArea().requestFocusInWindow();
    }

    private void startCompare() {
        String text1 = jsonInput1.getTextArea().getText().trim();
        String text2 = jsonInput2.getTextArea().getText().trim();

        if (text1.isEmpty() || text2.isEmpty()) {
            NotificationHelper.warn(project, "Please input JSON content in both fields before comparing.");
            return;
        }

        long inputSize = (long) text1.length() + text2.length();
        if (!checkMemory(inputSize)) {
            return;
        }

        taskCancelled = false;
        setButtonsEnabled(false);

        ProgressManager.getInstance().run(new Task.Backgroundable(project, "Comparing JSON...", false) {
            private volatile List<JsonDiffItem> diffs;
            private volatile String errorMessage;
            private volatile String formatted1;
            private volatile String formatted2;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    indicator.setText("Parsing JSON...");
                    indicator.setFraction(0.2);

                    JsonElement element1;
                    try {
                        element1 = parseJson(text1);
                    } catch (JsonParseException e) {
                        errorMessage = String.format("JSON 1: line %d, column %d - %s",
                                e.getLine(), e.getCol(), e.getMessage());
                        return;
                    }

                    JsonElement element2;
                    try {
                        element2 = parseJson(text2);
                    } catch (JsonParseException e) {
                        errorMessage = String.format("JSON 2: line %d, column %d - %s",
                                e.getLine(), e.getCol(), e.getMessage());
                        return;
                    }

                    indicator.setText("Deep sorting by keys...");
                    indicator.setFraction(0.4);

                    JsonElement sorted1 = sortService.deepSort(element1);
                    JsonElement sorted2 = sortService.deepSort(element2);

                    formatted1 = JsonWriter.toPrettyJson(sorted1);
                    formatted2 = JsonWriter.toPrettyJson(sorted2);

                    indicator.setText("Comparing differences...");
                    indicator.setFraction(0.7);

                    diffs = compareService.compare(sorted1, sorted2);
                    indicator.setFraction(1.0);
                } catch (Throwable t) {
                    errorMessage = "Unexpected error: " + t.getClass().getSimpleName() + " - " + t.getMessage();
                }
            }

            @Override
            public void onSuccess() {
                try {
                    if (taskCancelled) {
                        return;
                    }
                    if (errorMessage != null) {
                        NotificationHelper.error(project, errorMessage);
                    } else if (diffs != null) {
                        jsonInput1.clearDiffHighlights();
                        jsonInput2.clearDiffHighlights();
                        jsonInput1.getTextArea().setText(formatted1);
                        jsonInput2.getTextArea().setText(formatted2);
                        jsonInput1.clearSearch();
                        jsonInput2.clearSearch();
                        updateResults(diffs);
                        applyDiffHighlights(diffs, formatted1, formatted2);
                        if (diffs.isEmpty()) {
                            NotificationHelper.info(project, "Both JSONs are identical after sorting!");
                        }
                    }
                } catch (Throwable t) {
                    NotificationHelper.error(project, "UI update error: " + t.getMessage());
                } finally {
                    setButtonsEnabled(true);
                }
            }

            @Override
            public void onCancel() {
                setButtonsEnabled(true);
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                NotificationHelper.error(project, "Error: " + error.getMessage());
                setButtonsEnabled(true);
            }
        });
    }

    private void setButtonsEnabled(boolean enabled) {
        compareButton.setEnabled(enabled);
        clearButton.setEnabled(enabled);
    }

    private void updateResults(List<JsonDiffItem> diffs) {
        long modified = diffs.stream().filter(d -> d.getType() == DiffType.MODIFIED).count();
        long added = diffs.stream().filter(d -> d.getType() == DiffType.ADDED).count();
        long removed = diffs.stream().filter(d -> d.getType() == DiffType.REMOVED).count();

        String html = String.format(
                "<html>Total: <b>%d</b> differences &nbsp;|&nbsp; " +
                "<font color='#CC0000'>Value Changed: %d</font> &nbsp; " +
                "<font color='#7E57C2'>Only in JSON1: %d</font> &nbsp; " +
                "<font color='#26A69A'>Only in JSON2: %d</font></html>",
                diffs.size(), modified, removed, added);
        summaryLabel.setText(html);

        DefaultTableModel model = (DefaultTableModel) diffTable.getModel();
        model.setRowCount(0);
        for (JsonDiffItem diff : diffs) {
            String typeLabel = switch (diff.getType()) {
                case MODIFIED -> "Value Changed";
                case REMOVED -> "Only in JSON 1";
                case ADDED -> "Only in JSON 2";
            };
            String v1 = diff.getValue1() != null ? diff.getValue1() : "";
            String v2 = diff.getValue2() != null ? diff.getValue2() : "";
            model.addRow(new Object[]{diff.getPath(), typeLabel, v1, v2});
        }
    }

    private void applyDiffHighlights(List<JsonDiffItem> diffs, String text1, String text2) {
        // Clear immediately on EDT and stamp this generation before handing off to background
        jsonInput1.clearDiffHighlights();
        jsonInput2.clearDiffHighlights();
        final long generation = highlightGeneration.incrementAndGet();

        highlightExecutor.submit(() -> {
            List<int[]> ranges1 = new ArrayList<>();
            List<int[]> ranges2 = new ArrayList<>();

            for (JsonDiffItem diff : diffs) {
                if (diff.getType() != DiffType.MODIFIED) continue;

                String path = diff.getPath();
                String v1 = diff.getValue1() != null ? diff.getValue1() : "";
                String v2 = diff.getValue2() != null ? diff.getValue2() : "";

                if (!v1.isEmpty()) {
                    int valueStart = resolvePathOffset(text1, path);
                    if (valueStart >= 0) collectDiffRanges(v1, v2, valueStart, ranges1);
                }
                if (!v2.isEmpty()) {
                    int valueStart = resolvePathOffset(text2, path);
                    if (valueStart >= 0) collectDiffRanges(v2, v1, valueStart, ranges2);
                }
            }

            SwingUtilities.invokeLater(() -> {
                // Discard result if a newer compare has already started
                if (highlightGeneration.get() != generation) return;
                jsonInput1.applyDiffHighlights(ranges1);
                jsonInput2.applyDiffHighlights(ranges2);
            });
        });
    }

    /**
     * Computes which characters in {@code text} differ from {@code other} using LCS,
     * then converts the changed character positions (offset by {@code baseOffset}) into
     * highlight ranges and appends them to {@code out}.
     * Falls back to a single range covering the whole value when strings are too large for LCS.
     */
    private static void collectDiffRanges(String text, String other, int baseOffset, List<int[]> out) {
        if ((long) text.length() * other.length() > MAX_LCS_CELLS) {
            out.add(new int[]{baseOffset, baseOffset + text.length()});
            return;
        }

        boolean[] matched = lcsMatch(text, other);

        int i = 0;
        while (i < matched.length) {
            if (!matched[i]) {
                int start = i;
                while (i < matched.length && !matched[i]) i++;
                // baseOffset + i is guaranteed <= baseOffset + text.length() since i <= matched.length == text.length()
                out.add(new int[]{baseOffset + start, baseOffset + i});
            } else {
                i++;
            }
        }
    }

    private static boolean[] lcsMatch(String a, String b) {
        int m = a.length(), n = b.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 1; i <= m; i++) {
            for (int j = 1; j <= n; j++) {
                if (a.charAt(i - 1) == b.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i - 1][j], dp[i][j - 1]);
                }
            }
        }
        boolean[] matched = new boolean[m];
        int i = m, j = n;
        while (i > 0 && j > 0) {
            if (a.charAt(i - 1) == b.charAt(j - 1)) {
                matched[i - 1] = true;
                i--; j--;
            } else if (dp[i - 1][j] >= dp[i][j - 1]) {
                i--;
            } else {
                j--;
            }
        }
        return matched;
    }

    /**
     * Finds the start/end offsets of {@code value} in {@code text} by first locating
     * the key, then confirming the value appears after the colon on the same line.
     * Returns {start, end} or null if not found.
     */
    private boolean checkMemory(long inputSize) {
        Runtime runtime = Runtime.getRuntime();
        long maxMemory = runtime.maxMemory();
        long usedMemory = runtime.totalMemory() - runtime.freeMemory();
        long availableMemory = maxMemory - usedMemory;
        long estimatedNeed = inputSize * 10L;

        if (estimatedNeed > availableMemory) {
            long availableMB = availableMemory / (1024 * 1024);
            NotificationHelper.error(project,
                    String.format("Insufficient memory! Available: %dMB. Please reduce JSON size.", availableMB));
            return false;
        }

        long availableMB = availableMemory / (1024 * 1024);
        if (availableMB < 200) {
            NotificationHelper.warn(project,
                    String.format("Low memory warning: Available %dMB. Comparison may be slow.", availableMB));
        }
        return true;
    }

    private static JsonElement parseJson(String json) {
        try {
            return JsonParser.parseString(json);
        } catch (JsonParseException strictError) {
            try {
                return JsonParser.parseLenient(json);
            } catch (JsonParseException lenientError) {
                throw lenientError;
            }
        }
    }

    static class SearchableTextPanel extends JPanel {

        private final JTextArea textArea;
        private final SearchTextField searchField;
        private final JBLabel matchLabel;
        private final List<Integer> matchPositions = new ArrayList<>();
        private int currentMatch = -1;

        // Search highlight tags — managed separately from diff highlights
        private final List<Object> searchHighlightTags = new ArrayList<>();
        // Diff highlight tags — survive clearSearch(), cleared only by clearDiffHighlights()
        private final List<Object> diffHighlightTags = new ArrayList<>();

        private static final Highlighter.HighlightPainter HIGHLIGHT_PAINTER =
                new DefaultHighlighter.DefaultHighlightPainter(
                        new JBColor(new Color(255, 235, 59), new Color(120, 120, 0)));
        private static final Highlighter.HighlightPainter CURRENT_PAINTER =
                new DefaultHighlighter.DefaultHighlightPainter(
                        new JBColor(new Color(255, 152, 0), new Color(200, 100, 0)));
        private static final Highlighter.HighlightPainter DIFF_PAINTER =
                new DefaultHighlighter.DefaultHighlightPainter(
                        new JBColor(new Color(0xFF, 0xC1, 0xC8), new Color(0x7A, 0x20, 0x20)));

        SearchableTextPanel() {
            setLayout(new BorderLayout());

            JPanel searchPanel = new JPanel(new BorderLayout(4, 0));
            searchPanel.setBorder(BorderFactory.createEmptyBorder(2, 3, 2, 3));

            searchField = new SearchTextField("Search (case-insensitive)");

            matchLabel = new JBLabel(" ");
            matchLabel.setFont(new Font("Monospaced", Font.PLAIN, 11));
            matchLabel.setHorizontalAlignment(SwingConstants.CENTER);
            matchLabel.setPreferredSize(new Dimension(68, 20));
            matchLabel.setMinimumSize(new Dimension(68, 20));

            JButton prevBtn = createNavButton("▲");
            JButton nextBtn = createNavButton("▼");

            JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
            rightPanel.setOpaque(false);
            rightPanel.add(matchLabel);
            rightPanel.add(prevBtn);
            rightPanel.add(nextBtn);

            searchPanel.add(searchField, BorderLayout.CENTER);
            searchPanel.add(rightPanel, BorderLayout.EAST);

            textArea = new JTextArea();
            textArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
            textArea.setLineWrap(true);
            textArea.setWrapStyleWord(true);
            textArea.setTabSize(2);
            textArea.setHighlighter(new DefaultHighlighter());

            JPopupMenu textPopup = new JPopupMenu();
            JMenuItem copyItem = new JMenuItem("Copy");
            copyItem.addActionListener(e -> textArea.copy());
            JMenuItem cutItem = new JMenuItem("Cut");
            cutItem.addActionListener(e -> textArea.cut());
            JMenuItem pasteItem = new JMenuItem("Paste");
            pasteItem.addActionListener(e -> textArea.paste());
            JMenuItem selectAllItem = new JMenuItem("Select All");
            selectAllItem.addActionListener(e -> textArea.selectAll());
            textPopup.add(copyItem);
            textPopup.add(cutItem);
            textPopup.add(pasteItem);
            textPopup.addSeparator();
            textPopup.add(selectAllItem);
            textArea.setComponentPopupMenu(textPopup);

            JBScrollPane scrollPane = new JBScrollPane(textArea);
            scrollPane.setRowHeaderView(new LineNumberPanel(textArea));

            add(searchPanel, BorderLayout.NORTH);
            add(scrollPane, BorderLayout.CENTER);

            searchField.addActionListener(e -> performSearch());
            searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { performSearch(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { performSearch(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { performSearch(); }
            });

            prevBtn.addActionListener(e -> navigatePrev());
            nextBtn.addActionListener(e -> navigateNext());

            searchField.getInputMap(JComponent.WHEN_FOCUSED)
                    .put(KeyStroke.getKeyStroke("ENTER"), "nextMatch");
            searchField.getActionMap().put("nextMatch", new AbstractAction() {
                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) { navigateNext(); }
            });
        }

        private JButton createNavButton(String text) {
            JButton btn = new JButton(text);
            btn.setFont(btn.getFont().deriveFont(Font.PLAIN, 9f));
            btn.setMargin(new Insets(1, 3, 1, 3));
            btn.setFocusable(false);
            btn.setBorderPainted(false);
            btn.setContentAreaFilled(false);
            btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            return btn;
        }

        private void performSearch() {
            removeSearchHighlights();
            matchPositions.clear();
            currentMatch = -1;

            String query = searchField.getText();
            if (query.isEmpty()) {
                matchLabel.setText(" ");
                return;
            }

            String content = textArea.getText().toLowerCase();
            String lowerQuery = query.toLowerCase();
            int index = 0;
            while ((index = content.indexOf(lowerQuery, index)) >= 0) {
                try {
                    Object tag = textArea.getHighlighter().addHighlight(index, index + query.length(), HIGHLIGHT_PAINTER);
                    searchHighlightTags.add(tag);
                } catch (BadLocationException ignored) {
                }
                matchPositions.add(index);
                index += query.length();
            }

            if (!matchPositions.isEmpty()) {
                currentMatch = 0;
                highlightCurrentMatch(false);
            }
            updateMatchLabel();
        }

        private void navigateNext() {
            if (matchPositions.isEmpty()) return;
            currentMatch = (currentMatch + 1) % matchPositions.size();
            highlightCurrentMatch(true);
            updateMatchLabel();
        }

        private void navigatePrev() {
            if (matchPositions.isEmpty()) return;
            currentMatch = (currentMatch - 1 + matchPositions.size()) % matchPositions.size();
            highlightCurrentMatch(true);
            updateMatchLabel();
        }

        private void highlightCurrentMatch(boolean scrollToMatch) {
            if (currentMatch < 0 || currentMatch >= matchPositions.size()) return;

            removeSearchHighlights();
            String query = searchField.getText();
            String content = textArea.getText().toLowerCase();
            String lowerQuery = query.toLowerCase();
            int idx = 0;
            int count = 0;
            while ((idx = content.indexOf(lowerQuery, idx)) >= 0) {
                try {
                    Highlighter.HighlightPainter painter = (count == currentMatch) ? CURRENT_PAINTER : HIGHLIGHT_PAINTER;
                    Object tag = textArea.getHighlighter().addHighlight(idx, idx + query.length(), painter);
                    searchHighlightTags.add(tag);
                } catch (BadLocationException ignored) {
                }
                idx += query.length();
                count++;
            }

            if (scrollToMatch) {
                int pos = matchPositions.get(currentMatch);
                textArea.setCaretPosition(pos);
            }
        }

        private void removeSearchHighlights() {
            Highlighter h = textArea.getHighlighter();
            for (Object tag : searchHighlightTags) {
                h.removeHighlight(tag);
            }
            searchHighlightTags.clear();
        }

        private void updateMatchLabel() {
            if (matchPositions.isEmpty()) {
                if (searchField.getText().isEmpty()) {
                    matchLabel.setText(" ");
                } else {
                    matchLabel.setText("0 matches");
                    matchLabel.setForeground(new JBColor(Color.RED, new Color(255, 100, 100)));
                }
            } else {
                matchLabel.setText((currentMatch + 1) + " / " + matchPositions.size());
                matchLabel.setForeground(new JBColor(Color.DARK_GRAY, Color.LIGHT_GRAY));
            }
        }

        void clearSearch() {
            searchField.setText("");
        }

        void clearDiffHighlights() {
            Highlighter h = textArea.getHighlighter();
            for (Object tag : diffHighlightTags) {
                h.removeHighlight(tag);
            }
            diffHighlightTags.clear();
        }

        void applyDiffHighlights(List<int[]> ranges) {
            clearDiffHighlights();
            Highlighter h = textArea.getHighlighter();
            for (int[] range : ranges) {
                try {
                    Object tag = h.addHighlight(range[0], range[1], DIFF_PAINTER);
                    diffHighlightTags.add(tag);
                } catch (BadLocationException ignored) {
                }
            }
        }

        JTextArea getTextArea() {
            return textArea;
        }
    }

    static class SearchTextField extends JTextField {
        private final String placeholder;
        private static final int ARC = 12;

        SearchTextField(String placeholder) {
            this.placeholder = placeholder;
            setOpaque(false);
            setFont(new Font("Monospaced", Font.PLAIN, 12));
            setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
                super.paintComponent(g2);
                if (getText().isEmpty()) {
                    g2.setColor(new JBColor(new Color(0xAA, 0xAA, 0xAA), new Color(0x88, 0x88, 0x88)));
                    g2.setFont(getFont().deriveFont(Font.PLAIN));
                    Insets insets = getInsets();
                    g2.drawString(placeholder, insets.left, getHeight() / 2 + g2.getFontMetrics().getAscent() / 2 - 1);
                }
            } finally {
                g2.dispose();
            }
        }

        @Override
        protected void paintBorder(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(JBColor.border());
                g2.setStroke(new BasicStroke(2f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
            } finally {
                g2.dispose();
            }
        }
    }

    static class LineNumberPanel extends JPanel {
        private final JTextArea textArea;
        private static final int PAD_LEFT = 8;
        private static final int PAD_RIGHT = 8;

        LineNumberPanel(JTextArea textArea) {
            this.textArea = textArea;
            setFont(new Font("Monospaced", Font.PLAIN, 12));
            setForeground(new JBColor(new Color(0x99, 0x99, 0x99), new Color(0x77, 0x77, 0x77)));
            setBackground(new JBColor(new Color(0xF5, 0xF5, 0xF5), new Color(0x2B, 0x2B, 0x2B)));
            textArea.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { repaint(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { repaint(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { repaint(); }
            });
        }

        @Override
        public Dimension getPreferredSize() {
            int lines = Math.max(textArea.getLineCount(), 1);
            int digits = Math.max(String.valueOf(lines).length(), 3);
            int width = PAD_LEFT + digits * getFontMetrics(getFont()).charWidth('0') + PAD_RIGHT;
            return new Dimension(width, textArea.getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(getFont());
            g2.setColor(getForeground());

            int totalLines = textArea.getLineCount();
            if (totalLines == 0) return;

            FontMetrics fm = g2.getFontMetrics();
            int ascent = fm.getAscent();

            for (int line = 0; line < totalLines; line++) {
                try {
                    int lineStart = textArea.getLineStartOffset(line);
                    java.awt.geom.Rectangle2D r = textArea.modelToView2D(lineStart);
                    if (r == null) continue;
                    int y = (int) r.getY() + ascent;
                    String num = String.valueOf(line + 1);
                    int x = getWidth() - PAD_RIGHT - fm.stringWidth(num);
                    g2.drawString(num, x, y);
                } catch (javax.swing.text.BadLocationException ignored) {
                }
            }
        }

    }

}
