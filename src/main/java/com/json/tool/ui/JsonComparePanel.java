package com.json.tool.ui;

import com.json.tool.json.*;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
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

public class JsonComparePanel extends JPanel {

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
                        String key = extractLastKey(path);
                        if ("Only in JSON 2".equals(type)) {
                            locateKey(jsonInput2.getTextArea(), key);
                        } else {
                            locateKey(jsonInput1.getTextArea(), key);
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

    private void locateKey(JTextArea textArea, String key) {
        if (key.isEmpty()) return;
        String content = textArea.getText();
        String searchFor = "\"" + key + "\"";
        int pos = content.indexOf(searchFor);
        if (pos >= 0) {
            textArea.requestFocusInWindow();
            textArea.setCaretPosition(pos);
            textArea.moveCaretPosition(pos + searchFor.length());
        }
    }

    private void locateValue(JTextArea textArea, String path, String value) {
        if (value == null || value.isEmpty()) return;
        String content = textArea.getText();
        if (content.isEmpty()) return;

        String key = extractLastKey(path);
        String searchFor;
        if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
            String innerValue = value.substring(1, value.length() - 1);
            searchFor = "\"" + escapeJsonString(innerValue) + "\"";
        } else {
            searchFor = value;
        }

        int valuePos = -1;
        int valueEnd = -1;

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
                        valuePos = found;
                        valueEnd = found + searchFor.length();
                        break;
                    }
                }
                keyPos = content.indexOf(keySearch, keyPos + 1);
            }
        }

        if (valuePos < 0) {
            valuePos = content.indexOf(searchFor);
            if (valuePos >= 0) {
                valueEnd = valuePos + searchFor.length();
            }
        }

        if (valuePos >= 0) {
            textArea.requestFocusInWindow();
            textArea.setCaretPosition(valuePos);
            textArea.moveCaretPosition(valueEnd);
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
                        jsonInput1.getTextArea().setText(formatted1);
                        jsonInput2.getTextArea().setText(formatted2);
                        jsonInput1.clearSearch();
                        jsonInput2.clearSearch();
                        updateResults(diffs);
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

        private static final Highlighter.HighlightPainter HIGHLIGHT_PAINTER =
                new DefaultHighlighter.DefaultHighlightPainter(
                        new JBColor(new Color(255, 235, 59), new Color(120, 120, 0)));
        private static final Highlighter.HighlightPainter CURRENT_PAINTER =
                new DefaultHighlighter.DefaultHighlightPainter(
                        new JBColor(new Color(255, 152, 0), new Color(200, 100, 0)));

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
            textArea.getHighlighter().removeAllHighlights();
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
                    textArea.getHighlighter().addHighlight(index, index + query.length(), HIGHLIGHT_PAINTER);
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

            textArea.getHighlighter().removeAllHighlights();
            String query = searchField.getText();
            String content = textArea.getText().toLowerCase();
            String lowerQuery = query.toLowerCase();
            int idx = 0;
            int count = 0;
            while ((idx = content.indexOf(lowerQuery, idx)) >= 0) {
                try {
                    Highlighter.HighlightPainter painter = (count == currentMatch) ? CURRENT_PAINTER : HIGHLIGHT_PAINTER;
                    textArea.getHighlighter().addHighlight(idx, idx + query.length(), painter);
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
            g2.dispose();
        }

        @Override
        protected void paintBorder(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(JBColor.border());
            g2.setStroke(new BasicStroke(2f));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
            g2.dispose();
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

            FontMetrics fm = textArea.getFontMetrics(textArea.getFont());
            int lineHeight = fm.getHeight();
            if (lineHeight == 0) return;

            Rectangle visible = textArea.getVisibleRect();
            int firstLine = Math.max(1, visible.y / lineHeight + 1);
            int contentHeight = Math.max(visible.height, textArea.getHeight());
            int lastLine = Math.min(totalLines, (visible.y + contentHeight) / lineHeight + 1);

            for (int line = firstLine; line <= lastLine; line++) {
                String num = String.valueOf(line);
                int y = (line - 1) * lineHeight + lineHeight - fm.getDescent();
                int x = getWidth() - PAD_RIGHT - g2.getFontMetrics().stringWidth(num);
                g2.drawString(num, x, y);
            }
        }

    }

}
