package com.json.tool.json;

import java.util.*;

public class JsonArray extends JsonElement {
    private final List<JsonElement> elements = new ArrayList<>();

    @Override
    public boolean isJsonArray() { return true; }

    public void add(JsonElement element) {
        elements.add(element == null ? JsonNull.INSTANCE : element);
    }

    public JsonElement get(int index) {
        return elements.get(index);
    }

    public int size() {
        return elements.size();
    }

    public boolean isEmpty() {
        return elements.isEmpty();
    }

    public Iterator<JsonElement> iterator() {
        return elements.iterator();
    }
}
