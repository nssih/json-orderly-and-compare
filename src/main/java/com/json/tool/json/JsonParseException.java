package com.json.tool.json;

public class JsonParseException extends RuntimeException {
    private final int line;
    private final int col;

    public JsonParseException(String message, int line, int col) {
        super(message);
        this.line = line;
        this.col = col;
    }

    public JsonParseException(String message) {
        super(message);
        this.line = -1;
        this.col = -1;
    }

    public int getLine() { return line; }
    public int getCol() { return col; }
}
