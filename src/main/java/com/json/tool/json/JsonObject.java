package com.json.tool.json;

import java.util.*;

public class JsonObject extends JsonElement {
    private final LinkedHashMap<String, JsonElement> members = new LinkedHashMap<>();

    @Override
    public boolean isJsonObject() { return true; }

    public void add(String key, JsonElement value) {
        members.put(key, value == null ? JsonNull.INSTANCE : value);
    }

    public Set<Map.Entry<String, JsonElement>> entrySet() {
        return members.entrySet();
    }

    public JsonElement get(String key) {
        return members.get(key);
    }

    public boolean has(String key) {
        return members.containsKey(key);
    }

    public int size() {
        return members.size();
    }

    public boolean isEmpty() {
        return members.isEmpty();
    }
}
