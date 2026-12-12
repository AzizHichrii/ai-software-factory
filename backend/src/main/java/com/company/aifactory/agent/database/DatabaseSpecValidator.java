package com.company.aifactory.agent.database;

import com.company.aifactory.agent.database.DatabaseSpecification.*;

import java.util.*;

/** Deterministic checks of the data model (module E.3). */
public final class DatabaseSpecValidator {

    private DatabaseSpecValidator() {}

    public static List<String> validate(DatabaseSpecification spec) {
        List<String> errors = new ArrayList<>();
        if (spec.safeEntities().isEmpty()) {
            errors.add("at least one entity is required");
            return errors;
        }
        if (spec.safeEntities().size() > 12) errors.add("too many entities for the MVP generator (max 12)");
        Set<String> names = new HashSet<>();
        for (Entity e : spec.safeEntities()) {
            if (!e.name().matches("[A-Z][A-Za-z0-9]{1,40}")) errors.add("invalid entity name '" + e.name() + "'");
            if (Naming.isReservedType(e.name())) errors.add("entity name '" + e.name() + "' is reserved");
            if (!names.add(e.name())) errors.add("duplicate entity " + e.name());
        }
        for (Entity e : spec.safeEntities()) {
            Set<String> fieldNames = new HashSet<>();
            if (e.safeFields().isEmpty()) errors.add(e.name() + " has no fields");
            for (Field f : e.safeFields()) {
                String where = e.name() + "." + f.name();
                if (!f.name().matches("[a-z][A-Za-z0-9]{0,40}")) errors.add("invalid field name " + where);
                if (Naming.isReserved(f.name())) errors.add("field name " + where + " is reserved");
                if (!fieldNames.add(f.name())) errors.add("duplicate field " + where);
                if (f.type() == null) errors.add("missing type for " + where);
                if (f.type() == FieldType.ENUM && (f.enumValues() == null || f.enumValues().isEmpty()))
                    errors.add("enum " + where + " needs enumValues");
                if (f.type() != FieldType.ENUM && f.enumValues() != null && !f.enumValues().isEmpty())
                    errors.add("enumValues set on non-enum field " + where);
                if (f.maxLength() != null && (f.maxLength() < 1 || f.maxLength() > 4000))
                    errors.add("maxLength of " + where + " must be 1-4000");
                if (f.unique() && f.type() == FieldType.TEXT) errors.add("TEXT field " + where + " cannot be unique");
            }
            for (Relation r : e.safeRelations()) {
                String where = e.name() + "." + r.fieldName();
                if (!names.contains(r.target())) errors.add("relation " + where + " references unknown entity " + r.target());
                if (!r.fieldName().matches("[a-z][A-Za-z0-9]{0,40}")) errors.add("invalid relation name " + where);
                if (Naming.isReserved(r.fieldName()) && !Naming.SQL_ONLY.contains(r.fieldName()))
                    errors.add("relation name " + where + " is reserved");
                if (!fieldNames.add(r.fieldName())) errors.add("relation " + where + " clashes with a field");
                if (r.required() && r.target().equals(e.name())) errors.add("self relation " + where + " cannot be required");
            }
        }
        if (errors.isEmpty() && hasRequiredCycle(spec)) {
            errors.add("required relations form a cycle: make at least one of them optional");
        }
        return errors;
    }

    private static boolean hasRequiredCycle(DatabaseSpecification spec) {
        Set<String> done = new HashSet<>();
        boolean progress = true;
        while (progress) {
            progress = false;
            for (Entity e : spec.safeEntities()) {
                if (done.contains(e.name())) continue;
                boolean ready = e.safeRelations().stream().filter(Relation::required)
                        .allMatch(r -> done.contains(r.target()));
                if (ready) {
                    done.add(e.name());
                    progress = true;
                }
            }
        }
        return done.size() < spec.safeEntities().size();
    }
}
