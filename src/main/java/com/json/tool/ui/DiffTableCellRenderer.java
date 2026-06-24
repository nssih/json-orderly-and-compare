package com.json.tool.ui;

import com.intellij.ui.JBColor;
import com.intellij.util.ui.UIUtil;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;

public class DiffTableCellRenderer extends DefaultTableCellRenderer {

    private static final Font MONO_FONT = new Font("Monospaced", Font.PLAIN, 12);

    private static final Color BG_MODIFIED = new JBColor(new Color(0xFF, 0xEB, 0xEE), new Color(0x4A, 0x1A, 0x1A));
    private static final Color BG_REMOVED  = new JBColor(new Color(0xF3, 0xE5, 0xF5), new Color(0x2D, 0x20, 0x3E));
    private static final Color BG_ADDED    = new JBColor(new Color(0xE0, 0xF2, 0xF1), new Color(0x1A, 0x3A, 0x38));

    private static final Color FG_MODIFIED = new JBColor(new Color(0xCC, 0x00, 0x00), new Color(0xFF, 0x6B, 0x68));
    private static final Color FG_REMOVED  = new JBColor(new Color(0x7E, 0x57, 0xC2), new Color(0xB3, 0x9D, 0xDB));
    private static final Color FG_ADDED    = new JBColor(new Color(0x26, 0xA6, 0x9A), new Color(0x4D, 0xB6, 0xAC));

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value,
                                                    boolean isSelected, boolean hasFocus,
                                                    int row, int column) {
        super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);

        String type = (String) table.getValueAt(row, 1);
        if (type == null) type = "";

        if (!isSelected) {
            switch (type) {
                case "Value Changed" -> {
                    setBackground(BG_MODIFIED);
                    setForeground(column == 1 ? FG_MODIFIED : UIUtil.getLabelForeground());
                }
                case "Only in JSON 1" -> {
                    setBackground(BG_REMOVED);
                    setForeground(column == 1 ? FG_REMOVED : UIUtil.getLabelForeground());
                }
                case "Only in JSON 2" -> {
                    setBackground(BG_ADDED);
                    setForeground(column == 1 ? FG_ADDED : UIUtil.getLabelForeground());
                }
                default -> setBackground(table.getBackground());
            }
        }

        if (column == 1) {
            setHorizontalAlignment(CENTER);
            setFont(getFont().deriveFont(Font.BOLD));
        } else if (column == 2 || column == 3) {
            setHorizontalAlignment(LEFT);
            setFont(MONO_FONT);
            if (!isSelected && value != null && ((String) value).isEmpty()) {
                setForeground(new JBColor(Color.LIGHT_GRAY, Color.DARK_GRAY));
                setText("N/A");
            }
        } else {
            setHorizontalAlignment(LEFT);
            setFont(getFont().deriveFont(Font.PLAIN));
        }

        if (value != null && !value.toString().isEmpty()) {
            setToolTipText(value.toString());
        } else {
            setToolTipText(null);
        }

        return this;
    }
}
