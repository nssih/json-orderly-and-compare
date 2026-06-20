package com.json.tool.json;

public class JsonNull extends JsonElement {
    public static final JsonNull INSTANCE = new JsonNull();

    @Override
    public boolean isJsonNull() { return true; }

    @Override
    public String toString() { return "null"; }
}
