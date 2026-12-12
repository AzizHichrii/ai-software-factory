package com.company.aifactory.agent.database;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/** Deterministic naming rules shared by the database and code generators. */
public final class Naming {

    private Naming() {}

    public static final Set<String> RESERVED = Set.copyOf(java.util.List.of(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
            "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
            "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while", "record", "var", "yield", "sealed",
            "id", "createdat", "updatedat", "user", "order", "group", "table", "select", "from", "where", "class",
            "object", "string", "integer", "date", "type", "function", "delete", "constructor",
            "end", "limit", "offset", "check", "primary", "references", "column", "constraint", "when", "then",
            "all", "any", "both", "cast", "collate", "distinct", "fetch", "foreign", "grant", "having", "in", "into",
            "leading", "not", "null", "only", "or", "and", "returning", "some", "to", "union", "unique", "using",
            "window", "with", "array", "as", "asc", "desc", "create", "except", "true", "false", "on", "value", "key",
            "row", "rows", "to", "authorization", "binary", "both", "current", "session", "system", "uuid"));

    private static String[] words(String raw) {
        if (raw == null) return new String[0];
        String ascii = Normalizer.normalize(raw, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String spaced = ascii.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replaceAll("[^A-Za-z0-9]+", " ").trim();
        return spaced.isEmpty() ? new String[0] : spaced.split(" ");
    }

    public static String pascal(String raw) {
        StringBuilder sb = new StringBuilder();
        for (String w : words(raw)) {
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        String s = sb.toString();
        return !s.isEmpty() && Character.isDigit(s.charAt(0)) ? "E" + s : s;
    }

    public static String camel(String raw) {
        String p = pascal(raw);
        return p.isEmpty() ? p : Character.toLowerCase(p.charAt(0)) + p.substring(1);
    }

    public static String snake(String camelOrPascal) {
        return camelOrPascal.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    public static String kebab(String camelOrPascal) {
        return snake(camelOrPascal).replace('_', '-');
    }

    public static String constant(String raw) {
        return String.join("_", words(raw)).toUpperCase(Locale.ROOT);
    }

    public static String plural(String word) {
        if (word.endsWith("y") && word.length() > 1 && "aeiou".indexOf(word.charAt(word.length() - 2)) < 0) {
            return word.substring(0, word.length() - 1) + "ies";
        }
        if (word.endsWith("s") || word.endsWith("x") || word.endsWith("ch") || word.endsWith("sh")) return word + "es";
        return word + "s";
    }

    public static String table(String entity) {
        return plural(snake(entity));
    }

    /** Words reserved in SQL but harmless as relation names (the column gets an _id suffix). */
    public static final Set<String> SQL_ONLY = Set.of("user", "order", "group", "type");

    private static final Set<String> RESERVED_TYPES = Set.of("Object", "String", "Integer", "Long", "Boolean",
            "Date", "Class", "Record", "Enum", "List", "Map", "Set", "Optional", "Override", "Entity", "Table", "Page");

    public static boolean isReservedType(String name) {
        return RESERVED_TYPES.contains(name);
    }

    public static boolean isReserved(String name) {
        return RESERVED.contains(name.toLowerCase(Locale.ROOT));
    }
}
