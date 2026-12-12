package com.company.aifactory.agent.database;

import java.util.ArrayList;
import java.util.List;

/**
 * Structured output of the Database Agent (module E). Only MANY_TO_ONE relations are modelled;
 * the inverse ONE_TO_MANY side is implied. Every entity gets a generated BIGINT id and audit dates.
 */
public record DatabaseSpecification(List<Entity> entities, List<String> assumptions) {

    public enum FieldType { STRING, TEXT, INTEGER, LONG, DECIMAL, BOOLEAN, DATE, DATETIME, ENUM }

    public record Entity(String name, String description, List<Field> fields, List<Relation> relations) {
        public List<Field> safeFields() {
            return fields == null ? List.of() : fields;
        }

        public List<Relation> safeRelations() {
            return relations == null ? List.of() : relations;
        }
    }

    public record Field(String name, FieldType type, boolean required, boolean unique, Integer maxLength,
                        List<String> enumValues, String description) {}

    public record Relation(String fieldName, String target, boolean required, String description) {}

    public List<Entity> safeEntities() {
        return entities == null ? List.of() : entities;
    }

    public List<String> safeAssumptions() {
        return assumptions == null ? List.of() : assumptions;
    }

    /** Returns a copy with names normalised to Java conventions (PascalCase entities, camelCase fields). */
    public DatabaseSpecification normalized() {
        List<Entity> out = new ArrayList<>();
        for (Entity e : safeEntities()) {
            List<Field> fields = new ArrayList<>();
            for (Field f : e.safeFields()) {
                List<String> values = f.enumValues() == null ? null
                        : f.enumValues().stream().map(Naming::constant).filter(v -> !v.isEmpty()).distinct().toList();
                fields.add(new Field(Naming.camel(f.name()), f.type(), f.required(), f.unique(),
                        f.maxLength(), values, f.description()));
            }
            List<Relation> relations = new ArrayList<>();
            for (Relation r : e.safeRelations()) {
                relations.add(new Relation(Naming.camel(r.fieldName()), Naming.pascal(r.target()), r.required(), r.description()));
            }
            out.add(new Entity(Naming.pascal(e.name()), e.description(), fields, relations));
        }
        return new DatabaseSpecification(out, safeAssumptions());
    }
}
