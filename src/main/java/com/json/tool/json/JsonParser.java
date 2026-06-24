package com.json.tool.json;

public class JsonParser {

    public static JsonElement parseString(String json) {
        return new Parser(json, false).parse();
    }

    public static JsonElement parseLenient(String json) {
        return new Parser(json, true).parse();
    }

    private static class Parser {
        private final String input;
        private final boolean lenient;
        private int pos;
        private int line;
        private int col;
        private int depth;

        private static final int MAX_DEPTH = 500;

        Parser(String input, boolean lenient) {
            this.input = input;
            this.lenient = lenient;
            this.pos = 0;
            this.line = 1;
            this.col = 1;
            this.depth = 0;
        }

        JsonElement parse() {
            skipWhitespaceAndComments();
            if (pos >= input.length()) {
                throw error("Unexpected end of input");
            }
            JsonElement element = parseValue();
            skipWhitespaceAndComments();
            if (pos < input.length()) {
                throw error("Unexpected content after JSON value");
            }
            return element;
        }

        private JsonElement parseValue() {
            skipWhitespaceAndComments();
            if (pos >= input.length()) {
                throw error("Unexpected end of input");
            }
            char c = input.charAt(pos);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't' -> parseTrue();
                case 'f' -> parseFalse();
                case 'n' -> parseNull();
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        yield parseNumber();
                    }
                    if (lenient && c == '\'') {
                        yield parseSingleQuotedString();
                    }
                    throw error("Unexpected character '" + c + "' (U+" + String.format("%04X", (int) c) + ")");
                }
            };
        }

        private JsonObject parseObject() {
            if (++depth > MAX_DEPTH) throw error("JSON nesting too deep (max " + MAX_DEPTH + " levels)");
            try {
            expect('{');
            JsonObject obj = new JsonObject();
            skipWhitespaceAndComments();
            if (pos < input.length() && input.charAt(pos) == '}') {
                pos++; col++;
                return obj;
            }
            while (true) {
                skipWhitespaceAndComments();
                String key;
                if (pos < input.length() && input.charAt(pos) == '"') {
                    key = readStringContent();
                } else if (lenient && pos < input.length() && input.charAt(pos) == '\'') {
                    key = readSingleQuotedStringContent();
                } else if (lenient && pos < input.length() && isIdentStart(input.charAt(pos))) {
                    key = readUnquotedKey();
                } else {
                    throw error("Expected string key");
                }
                skipWhitespaceAndComments();
                expect(':');
                JsonElement value = parseValue();
                obj.add(key, value);
                skipWhitespaceAndComments();
                if (pos < input.length() && input.charAt(pos) == ',') {
                    int afterCommaLine = line;
                    int afterCommaCol = col + 1;
                    pos++; col++;
                    skipWhitespaceAndComments();
                    if (lenient && pos < input.length() && input.charAt(pos) == '}') {
                        pos++; col++;
                        return obj;
                    }
                    if (pos >= input.length()) {
                        throw error("Unexpected end of input after ','", afterCommaLine, afterCommaCol);
                    }
                    char nextChar = input.charAt(pos);
                    if (nextChar != '{' && nextChar != '[' && nextChar != '"' && nextChar != '-' &&
                            !(nextChar >= '0' && nextChar <= '9') && nextChar != 't' && nextChar != 'f' && nextChar != 'n' &&
                            !(lenient && (nextChar == '\'' || isIdentStart(nextChar)))) {
                        throw error("Expected string key after ','", afterCommaLine, afterCommaCol);
                    }
                } else if (pos < input.length() && input.charAt(pos) == '}') {
                    pos++; col++;
                    return obj;
                } else {
                    throw error("Expected ',' or '}'");
                }
            }
            } finally { depth--; }
        }

        private JsonArray parseArray() {
            if (++depth > MAX_DEPTH) throw error("JSON nesting too deep (max " + MAX_DEPTH + " levels)");
            try {
            expect('[');
            JsonArray arr = new JsonArray();
            skipWhitespaceAndComments();
            if (pos < input.length() && input.charAt(pos) == ']') {
                pos++; col++;
                return arr;
            }
            while (true) {
                JsonElement value = parseValue();
                arr.add(value);
                skipWhitespaceAndComments();
                if (pos < input.length() && input.charAt(pos) == ',') {
                    int afterCommaLine = line;
                    int afterCommaCol = col + 1;
                    pos++; col++;
                    skipWhitespaceAndComments();
                    if (lenient && pos < input.length() && input.charAt(pos) == ']') {
                        pos++; col++;
                        return arr;
                    }
                    if (pos >= input.length()) {
                        throw error("Unexpected end of input after ','", afterCommaLine, afterCommaCol);
                    }
                    char nextChar = input.charAt(pos);
                    if (nextChar != '{' && nextChar != '[' && nextChar != '"' && nextChar != '-' &&
                            !(nextChar >= '0' && nextChar <= '9') && nextChar != 't' && nextChar != 'f' && nextChar != 'n' &&
                            !(lenient && (nextChar == '\'' || isIdentStart(nextChar)))) {
                        throw error("Expected value after ','", afterCommaLine, afterCommaCol);
                    }
                } else if (pos < input.length() && input.charAt(pos) == ']') {
                    pos++; col++;
                    return arr;
                } else {
                    throw error("Expected ',' or ']'");
                }
            }
            } finally { depth--; }
        }

        private JsonPrimitive parseString() {
            String value = readStringContent();
            return new JsonPrimitive(value, true);
        }

        private JsonPrimitive parseSingleQuotedString() {
            String value = readSingleQuotedStringContent();
            return new JsonPrimitive(value, true);
        }

        private String readStringContent() {
            if (input.charAt(pos) != '"') throw error("Expected '\"'");
            pos++; col++;
            StringBuilder sb = new StringBuilder();
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (c == '"') {
                    pos++; col++;
                    return sb.toString();
                }
                if (c == '\\') {
                    pos++; col++;
                    if (pos >= input.length()) throw error("Unterminated string escape");
                    char esc = input.charAt(pos);
                    switch (esc) {
                        case '"' -> { sb.append('"'); pos++; col++; }
                        case '\\' -> { sb.append('\\'); pos++; col++; }
                        case '/' -> { sb.append('/'); pos++; col++; }
                        case 'b' -> { sb.append('\b'); pos++; col++; }
                        case 'f' -> { sb.append('\f'); pos++; col++; }
                        case 'n' -> { sb.append('\n'); pos++; col++; }
                        case 'r' -> { sb.append('\r'); pos++; col++; }
                        case 't' -> { sb.append('\t'); pos++; col++; }
                        case 'u' -> {
                            pos++; col++;
                            if (pos + 4 > input.length()) throw error("Invalid unicode escape");
                            String hex = input.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4; col += 4;
                        }
                        default -> throw error("Invalid escape character: \\" + esc);
                    }
                } else {
                    sb.append(c);
                    if (c == '\n') { line++; col = 1; } else { col++; }
                    pos++;
                }
            }
            throw error("Unterminated string");
        }

        private String readSingleQuotedStringContent() {
            if (input.charAt(pos) != '\'') throw error("Expected '\\''");
            pos++; col++;
            StringBuilder sb = new StringBuilder();
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (c == '\'') {
                    pos++; col++;
                    return sb.toString();
                }
                if (c == '\\') {
                    pos++; col++;
                    if (pos >= input.length()) throw error("Unterminated string escape");
                    char esc = input.charAt(pos);
                    switch (esc) {
                        case '\'' -> { sb.append('\''); pos++; col++; }
                        case '\\' -> { sb.append('\\'); pos++; col++; }
                        case 'n' -> { sb.append('\n'); pos++; col++; }
                        case 'r' -> { sb.append('\r'); pos++; col++; }
                        case 't' -> { sb.append('\t'); pos++; col++; }
                        default -> { sb.append(esc); pos++; col++; }
                    }
                } else {
                    sb.append(c);
                    if (c == '\n') { line++; col = 1; } else { col++; }
                    pos++;
                }
            }
            throw error("Unterminated string");
        }

        private String readUnquotedKey() {
            int start = pos;
            while (pos < input.length() && isIdentPart(input.charAt(pos))) {
                pos++; col++;
            }
            return input.substring(start, pos);
        }

        private JsonPrimitive parseNumber() {
            int start = pos;
            if (pos < input.length() && input.charAt(pos) == '-') { pos++; col++; }
            if (pos >= input.length()) throw error("Unexpected end in number");
            if (input.charAt(pos) == '0') {
                pos++; col++;
            } else if (input.charAt(pos) >= '1' && input.charAt(pos) <= '9') {
                while (pos < input.length() && input.charAt(pos) >= '0' && input.charAt(pos) <= '9') { pos++; col++; }
            } else {
                throw error("Invalid number");
            }
            if (pos < input.length() && input.charAt(pos) == '.') {
                pos++; col++;
                if (pos >= input.length() || input.charAt(pos) < '0' || input.charAt(pos) > '9') {
                    throw error("Invalid number: expected digit after decimal point");
                }
                while (pos < input.length() && input.charAt(pos) >= '0' && input.charAt(pos) <= '9') { pos++; col++; }
            }
            if (pos < input.length() && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
                pos++; col++;
                if (pos < input.length() && (input.charAt(pos) == '+' || input.charAt(pos) == '-')) { pos++; col++; }
                if (pos >= input.length() || input.charAt(pos) < '0' || input.charAt(pos) > '9') {
                    throw error("Invalid number: expected digit in exponent");
                }
                while (pos < input.length() && input.charAt(pos) >= '0' && input.charAt(pos) <= '9') { pos++; col++; }
            }
            return new JsonPrimitive(input.substring(start, pos));
        }

        private JsonPrimitive parseTrue() {
            expectLiteral("true");
            return new JsonPrimitive("true");
        }

        private JsonPrimitive parseFalse() {
            expectLiteral("false");
            return new JsonPrimitive("false");
        }

        private JsonNull parseNull() {
            expectLiteral("null");
            return JsonNull.INSTANCE;
        }

        private void expectLiteral(String literal) {
            for (int i = 0; i < literal.length(); i++) {
                if (pos >= input.length() || input.charAt(pos) != literal.charAt(i)) {
                    throw error("Expected '" + literal + "'");
                }
                pos++; col++;
            }
        }

        private void expect(char c) {
            if (pos >= input.length() || input.charAt(pos) != c) {
                throw error("Expected '" + c + "'", line, col);
            }
            pos++; col++;
        }

        private void skipWhitespaceAndComments() {
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    if (c == '\n') { line++; col = 1; } else { col++; }
                    pos++;
                } else if (lenient && c == '/' && pos + 1 < input.length()) {
                    char next = input.charAt(pos + 1);
                    if (next == '/') {
                        pos += 2; col += 2;
                        while (pos < input.length() && input.charAt(pos) != '\n') { pos++; col++; }
                    } else if (next == '*') {
                        pos += 2; col += 2;
                        while (pos + 1 < input.length()) {
                            if (input.charAt(pos) == '*' && input.charAt(pos + 1) == '/') {
                                pos += 2; col += 2;
                                break;
                            }
                            if (input.charAt(pos) == '\n') { line++; col = 1; } else { col++; }
                            pos++;
                        }
                    } else {
                        break;
                    }
                } else {
                    break;
                }
            }
        }

        private static boolean isIdentStart(char c) {
            return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c == '$';
        }

        private static boolean isIdentPart(char c) {
            return isIdentStart(c) || (c >= '0' && c <= '9');
        }

        private JsonParseException error(String msg) {
            return new JsonParseException(msg, line, col);
        }

        private JsonParseException error(String msg, int errLine, int errCol) {
            return new JsonParseException(msg, errLine, errCol);
        }

    }
}
