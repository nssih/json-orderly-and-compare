package com.json.tool.json;

public class JsonPrimitive extends JsonElement {
    private final String value;
    private final boolean isString;

    public JsonPrimitive(String value) {
        this.value = value;
        this.isString = false;
    }

    public JsonPrimitive(String value, boolean isString) {
        this.value = value;
        this.isString = isString;
    }

    @Override
    public boolean isJsonPrimitive() { return true; }

    public String getValue() { return value; }

    public String getAsString() { return value; }

    public boolean isString() { return isString; }

    @Override
    public String toString() { return value; }
}
