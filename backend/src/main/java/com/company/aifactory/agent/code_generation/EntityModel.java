package com.company.aifactory.agent.code_generation;

import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.database.DatabaseSpecification.Field;
import com.company.aifactory.agent.database.DatabaseSpecification.FieldType;
import com.company.aifactory.agent.database.DatabaseSpecification.Relation;
import com.company.aifactory.agent.database.Naming;

import java.util.*;

/** Naming and typing view of an entity, shared by the backend, frontend and test generators. */
record EntityModel(String name, String var, String pkg, String table, String path, String label,
                   List<Field> fields, List<Relation> relations) {

    static EntityModel of(DatabaseSpecification.Entity e) {
        String var = Naming.camel(e.name());
        return new EntityModel(e.name(), var, e.name().toLowerCase(Locale.ROOT), Naming.table(e.name()),
                Naming.kebab(Naming.plural(e.name())), e.description() == null ? e.name() : e.description(),
                e.safeFields(), e.safeRelations());
    }

    String plural() {
        return Naming.plural(name);
    }

    String fileBase() {
        return Naming.kebab(name);
    }

    static String javaType(EntityModel owner, Field f) {
        return switch (f.type()) {
            case STRING, TEXT -> "String";
            case INTEGER -> "Integer";
            case LONG -> "Long";
            case DECIMAL -> "BigDecimal";
            case BOOLEAN -> "Boolean";
            case DATE -> "LocalDate";
            case DATETIME -> "LocalDateTime";
            case ENUM -> enumName(owner, f);
        };
    }

    static String enumName(EntityModel owner, Field f) {
        return owner.name() + Naming.pascal(f.name());
    }

    static String tsType(EntityModel owner, Field f) {
        return switch (f.type()) {
            case STRING, TEXT, DATE, DATETIME -> "string";
            case INTEGER, LONG, DECIMAL -> "number";
            case BOOLEAN -> "boolean";
            case ENUM -> String.join(" | ", f.enumValues().stream().map(v -> "'" + v + "'").toList());
        };
    }

    /** JSON literal of a valid sample value, used by generated integration tests. */
    static String sampleJson(Field f, int seed) {
        return switch (f.type()) {
            case STRING -> {
                String base = f.name().toLowerCase(Locale.ROOT).contains("email") ? "user" + seed + "@example.com"
                        : (f.name() + seed);
                int max = f.maxLength() == null ? 255 : f.maxLength();
                yield "\"" + (base.length() > max ? base.substring(0, max) : base) + "\"";
            }
            case TEXT -> "\"Sample text " + seed + "\"";
            case INTEGER, LONG -> String.valueOf(seed);
            case DECIMAL -> seed + ".50";
            case BOOLEAN -> "true";
            case DATE -> "\"2026-01-1" + (seed % 10) + "\"";
            case DATETIME -> "\"2026-01-1" + (seed % 10) + "T10:00:00\"";
            case ENUM -> "\"" + f.enumValues().get(0) + "\"";
        };
    }

    boolean hasType(FieldType type) {
        return fields.stream().anyMatch(f -> f.type() == type);
    }

    /** Entities sorted so that targets of required relations come first. */
    static List<EntityModel> creationOrder(List<EntityModel> all) {
        Map<String, EntityModel> byName = new LinkedHashMap<>();
        all.forEach(m -> byName.put(m.name(), m));
        List<EntityModel> ordered = new ArrayList<>();
        Set<String> done = new HashSet<>();
        int guard = 0;
        while (ordered.size() < all.size() && guard++ < all.size() + 1) {
            for (EntityModel m : all) {
                if (done.contains(m.name())) continue;
                boolean ready = m.relations().stream().filter(Relation::required)
                        .allMatch(r -> done.contains(r.target()) || r.target().equals(m.name()));
                if (ready) {
                    ordered.add(m);
                    done.add(m.name());
                }
            }
        }
        if (ordered.size() < all.size()) throw new IllegalStateException("Cycle between required relations");
        return ordered;
    }
}
