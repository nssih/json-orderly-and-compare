package com.json.tool.service;

import com.json.tool.json.*;
import com.json.tool.model.JsonDiffItem;
import com.json.tool.model.JsonDiffItem.DiffType;

import java.util.*;

public class JsonCompareService {

    public List<JsonDiffItem> compare(JsonElement sorted1, JsonElement sorted2) {
        Map<String, String> flat1 = new LinkedHashMap<>();
        Map<String, String> flat2 = new LinkedHashMap<>();
        flatten("", sorted1, flat1);
        flatten("", sorted2, flat2);

        List<JsonDiffItem> diffs = new ArrayList<>();

        for (Map.Entry<String, String> entry : flat1.entrySet()) {
            String path = entry.getKey();
            if (!flat2.containsKey(path)) {
                diffs.add(new JsonDiffItem(path, DiffType.REMOVED, entry.getValue(), null));
            }
        }

        for (Map.Entry<String, String> entry : flat2.entrySet()) {
            String path = entry.getKey();
            if (!flat1.containsKey(path)) {
                diffs.add(new JsonDiffItem(path, DiffType.ADDED, null, entry.getValue()));
            }
        }

        for (Map.Entry<String, String> entry : flat1.entrySet()) {
            String path = entry.getKey();
            if (flat2.containsKey(path)) {
                String val1 = entry.getValue();
                String val2 = flat2.get(path);
                if (!Objects.equals(val1, val2)) {
                    diffs.add(new JsonDiffItem(path, DiffType.MODIFIED, val1, val2));
                }
            }
        }

        diffs.sort(Comparator.comparingInt((JsonDiffItem d) -> {
            return switch (d.getType()) {
                case MODIFIED -> 0;
                case REMOVED -> 1;
                case ADDED -> 2;
            };
        }).thenComparing(JsonDiffItem::getPath));
        return diffs;
    }

    private void flatten(String prefix, JsonElement element, Map<String, String> result) {
        if (element == null || element.isJsonNull()) {
            result.put(prefix, "null");
        } else if (element.isJsonPrimitive()) {
            JsonPrimitive p = element.getAsJsonPrimitive();
            if (p.isString()) {
                result.put(prefix, "\"" + escapeJsonString(p.getValue()) + "\"");
            } else {
                result.put(prefix, p.getValue());
            }
        } else if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.isEmpty()) {
                result.put(prefix, "{}");
            } else {
                for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                    String key = entry.getKey();
                    String newPrefix = prefix.isEmpty() ? key : prefix + "." + key;
                    flatten(newPrefix, entry.getValue(), result);
                }
            }
        } else if (element.isJsonArray()) {
            JsonArray arr = element.getAsJsonArray();
            if (arr.isEmpty()) {
                result.put(prefix, "[]");
            } else {
                for (int i = 0; i < arr.size(); i++) {
                    String newPrefix = prefix + "[" + i + "]";
                    flatten(newPrefix, arr.get(i), result);
                }
            }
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
}
