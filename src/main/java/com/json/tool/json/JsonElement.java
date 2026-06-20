package com.json.tool.json;

public abstract class JsonElement {
    public boolean isJsonObject() { return false; }
    public boolean isJsonArray() { return false; }
    public boolean isJsonPrimitive() { return false; }
    public boolean isJsonNull() { return false; }

    public JsonObject getAsJsonObject() {
        if (!isJsonObject()) throw new IllegalStateException("Not a JSON Object");
        return (JsonObject) this;
    }

    public JsonArray getAsJsonArray() {
        if (!isJsonArray()) throw new IllegalStateException("Not a JSON Array");
        return (JsonArray) this;
    }

    public JsonPrimitive getAsJsonPrimitive() {
        if (!isJsonPrimitive()) throw new IllegalStateException("Not a JSON Primitive");
        return (JsonPrimitive) this;
    }
}
