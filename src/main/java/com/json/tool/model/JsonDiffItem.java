package com.json.tool.model;

public class JsonDiffItem {

    public enum DiffType {
        ADDED,
        REMOVED,
        MODIFIED
    }

    private final String path;
    private final DiffType type;
    private final String value1;
    private final String value2;

    public JsonDiffItem(String path, DiffType type, String value1, String value2) {
        this.path = path;
        this.type = type;
        this.value1 = value1;
        this.value2 = value2;
    }

    public String getPath() {
        return path;
    }

    public DiffType getType() {
        return type;
    }

    public String getValue1() {
        return value1;
    }

    public String getValue2() {
        return value2;
    }
}

