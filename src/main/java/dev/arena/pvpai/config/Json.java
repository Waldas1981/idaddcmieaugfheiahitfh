package dev.arena.pvpai.config;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * A tiny dependency-free JSON writer/parser used for the mod configuration file.
 *
 * <p>It only supports what the configuration needs: objects, arrays, strings, numbers,
 * booleans and null. Keeping this in the mod avoids pulling in a JSON library while still
 * allowing the configuration to live in a readable, hand-editable file.
 */
public final class Json {
    private Json() {}

    // ---------------------------------------------------------------- writing

    public static String write(Object value) {
        StringBuilder sb = new StringBuilder();
        writeValue(sb, value, 0);
        return sb.toString();
    }

    private static void writeValue(StringBuilder sb, Object value, int indent) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String s) {
            writeString(sb, s);
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Enum<?> e) {
            writeString(sb, e.name());
        } else if (value instanceof List<?> list) {
            if (list.isEmpty()) { sb.append("[]"); return; }
            sb.append("[\n");
            for (int i = 0; i < list.size(); i++) {
                pad(sb, indent + 1);
                writeValue(sb, list.get(i), indent + 1);
                if (i < list.size() - 1) sb.append(',');
                sb.append('\n');
            }
            pad(sb, indent);
            sb.append(']');
        } else {
            writeObject(sb, value, indent);
        }
    }

    private static void writeObject(StringBuilder sb, Object bean, int indent) {
        List<Field> fields = readableFields(bean.getClass());
        sb.append("{\n");
        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i);
            pad(sb, indent + 1);
            writeString(sb, f.getName());
            sb.append(": ");
            try {
                writeValue(sb, f.get(bean), indent + 1);
            } catch (IllegalAccessException e) {
                sb.append("null");
            }
            if (i < fields.size() - 1) sb.append(',');
            sb.append('\n');
        }
        pad(sb, indent);
        sb.append('}');
    }

    private static List<Field> readableFields(Class<?> type) {
        List<Field> out = new ArrayList<>();
        for (Field f : type.getDeclaredFields()) {
            int m = f.getModifiers();
            if (Modifier.isStatic(m) || Modifier.isTransient(m) || f.isSynthetic()) continue;
            if (f.getType().isArray()) continue;
            f.setAccessible(true);
            out.add(f);
        }
        return out;
    }

    private static void pad(StringBuilder sb, int indent) {
        sb.append("  ".repeat(Math.max(0, indent)));
    }

    private static void writeString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }

    // ---------------------------------------------------------------- parsing

    /** Parses JSON text into the equivalent tree of Maps, Lists, Strings, Doubles and Booleans. */
    public static Object parse(String text) {
        Parser p = new Parser(text);
        p.skipWhitespace();
        Object v = p.readValue();
        p.skipWhitespace();
        if (!p.atEnd()) throw new JsonException("Trailing content at offset " + p.pos);
        return v;
    }

    public static final class JsonException extends RuntimeException {
        public JsonException(String message) { super(message); }
    }

    private static final class Parser {
        private final String src;
        private int pos;
        private int depth;
        private static final int MAX_DEPTH = 64;

        Parser(String src) { this.src = src; }

        boolean atEnd() { return pos >= src.length(); }

        void skipWhitespace() {
            while (!atEnd() && Character.isWhitespace(src.charAt(pos))) pos++;
        }

        char peek() {
            if (atEnd()) throw new JsonException("Unexpected end of input");
            return src.charAt(pos);
        }

        void expect(char c) {
            if (peek() != c) throw new JsonException("Expected '" + c + "' at " + pos + " but found '" + peek() + "'");
            pos++;
        }

        Object readValue() {
            skipWhitespace();
            char c = peek();
            return switch (c) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> readNumber();
            };
        }

        Object readLiteral(String literal, Object value) {
            if (!src.startsWith(literal, pos)) throw new JsonException("Invalid literal at " + pos);
            pos += literal.length();
            return value;
        }

        java.util.Map<String, Object> readObject() {
            expect('{');
            if (++depth > MAX_DEPTH) throw new JsonException("JSON nested too deeply");
            java.util.LinkedHashMap<String, Object> map = new java.util.LinkedHashMap<>();
            skipWhitespace();
            if (peek() == '}') { pos++; return map; }
            while (true) {
                skipWhitespace();
                String key = readString();
                skipWhitespace();
                expect(':');
                map.put(key, readValue());
                skipWhitespace();
                char c = peek();
                pos++;
                if (c == '}') { depth--; return map; }
                if (c != ',') throw new JsonException("Expected ',' or '}' at " + (pos - 1));
            }
        }

        List<Object> readArray() {
            expect('[');
            if (++depth > MAX_DEPTH) throw new JsonException("JSON nested too deeply");
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (peek() == ']') { pos++; return list; }
            while (true) {
                list.add(readValue());
                skipWhitespace();
                char c = peek();
                pos++;
                if (c == ']') { depth--; return list; }
                if (c != ',') throw new JsonException("Expected ',' or ']' at " + (pos - 1));
            }
        }

        String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = peek();
                pos++;
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    char e = peek();
                    pos++;
                    switch (e) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > src.length()) throw new JsonException("Bad unicode escape");
                            sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> throw new JsonException("Bad escape \\" + e);
                    }
                } else {
                    sb.append(c);
                }
            }
        }

        Double readNumber() {
            int start = pos;
            while (!atEnd() && "+-0123456789.eE".indexOf(src.charAt(pos)) >= 0) pos++;
            if (start == pos) throw new JsonException("Unexpected character '" + src.charAt(pos) + "' at " + pos);
            return Double.parseDouble(src.substring(start, pos));
        }
    }
}
