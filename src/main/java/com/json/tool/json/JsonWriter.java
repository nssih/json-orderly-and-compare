package com.json.tool.json;

import java.util.Map;

public class JsonWriter {

    public static String toJson(JsonElement element) {
        return write(element, false, 0);
    }

    public static String toPrettyJson(JsonElement element) {
        return write(element, true, 0);
    }

    private static String write(JsonElement element, boolean pretty, int indent) {
        if (element == null || element.isJsonNull()) return "null";
        if (element.isJsonPrimitive()) {
            JsonPrimitive p = element.getAsJsonPrimitive();
            if (p.isString()) {
                return "\"" + escapeString(p.getValue()) + "\"";
            }
            return p.getValue();
        }
        if (element.isJsonObject()) return writeObject(element.getAsJsonObject(), pretty, indent);
        if (element.isJsonArray()) return writeArray(element.getAsJsonArray(), pretty, indent);
        return "null";
    }

    private static String writeObject(JsonObject obj, boolean pretty, int indent) {
        if (obj.isEmpty()) return "{}";
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        boolean first = true;
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            if (!first) sb.append(',');
            if (pretty) {
                sb.append('\n');
                appendIndent(sb, indent + 1);
            }
            sb.append('"').append(escapeString(entry.getKey())).append('"');
            sb.append(':');
            if (pretty) sb.append(' ');
            sb.append(write(entry.getValue(), pretty, indent + 1));
            first = false;
        }
        if (pretty) {
            sb.append('\n');
            appendIndent(sb, indent);
        }
        sb.append('}');
        return sb.toString();
    }

    private static String writeArray(JsonArray arr, boolean pretty, int indent) {
        if (arr.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder();
        sb.append('[');
        boolean first = true;
        for (int i = 0; i < arr.size(); i++) {
            if (!first) sb.append(',');
            if (pretty) {
                sb.append('\n');
                appendIndent(sb, indent + 1);
            }
            sb.append(write(arr.get(i), pretty, indent + 1));
            first = false;
        }
        if (pretty) {
            sb.append('\n');
            appendIndent(sb, indent);
        }
        sb.append(']');
        return sb.toString();
    }

    private static void appendIndent(StringBuilder sb, int level) {
        for (int i = 0; i < level; i++) sb.append("  ");
    }

    private static String escapeString(String s) {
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
}
