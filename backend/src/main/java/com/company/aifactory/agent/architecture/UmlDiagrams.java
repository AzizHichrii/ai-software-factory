package com.company.aifactory.agent.architecture;

import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.database.DatabaseSpecification.Entity;
import com.company.aifactory.agent.database.DatabaseSpecification.Field;
import com.company.aifactory.agent.database.DatabaseSpecification.FieldType;
import com.company.aifactory.agent.database.DatabaseSpecification.Relation;
import com.company.aifactory.agent.database.Naming;
import com.company.aifactory.agent.requirements.RequirementsSpecification;

import java.text.Normalizer;
import java.util.*;

/**
 * Deterministic UML views (Mermaid) derived from validated deliverables: no extra LLM call, so they always
 * match the requirements and the data model they come from.
 */
public final class UmlDiagrams {

    private UmlDiagrams() {}

    /** Use case diagram: actors linked to what they can do (user stories, else functional requirements). */
    public static String useCases(RequirementsSpecification req, String systemName) {
        if (req == null) return null;
        StringBuilder m = new StringBuilder("flowchart LR\n");
        Map<String, String> actorIds = new LinkedHashMap<>();
        List<RequirementsSpecification.Actor> actors = req.actors() == null ? List.of() : req.actors();
        for (RequirementsSpecification.Actor a : actors) {
            if (a == null || a.name() == null || a.name().isBlank()) continue;
            actorIds.putIfAbsent(norm(a.name()), "A" + (actorIds.size() + 1));
        }
        List<String[]> links = new ArrayList<>();
        List<String> cases = new ArrayList<>();
        if (req.userStories() != null && !req.userStories().isEmpty()) {
            for (RequirementsSpecification.UserStory us : req.userStories()) {
                if (us == null || us.iWant() == null) continue;
                String actor = matchActor(us.asA(), actorIds);
                cases.add(us.iWant());
                links.add(new String[]{actor, "UC" + cases.size()});
            }
        } else if (req.functionalRequirements() != null) {
            String first = actorIds.isEmpty() ? null : actorIds.keySet().iterator().next();
            for (RequirementsSpecification.FunctionalRequirement fr : req.functionalRequirements()) {
                cases.add(fr.title());
                links.add(new String[]{first, "UC" + cases.size()});
            }
        }
        if (actorIds.isEmpty()) actorIds.put("utilisateur", "A1");
        for (Map.Entry<String, String> a : actorIds.entrySet()) {
            String label = actors.stream().filter(x -> x != null && x.name() != null && norm(x.name()).equals(a.getKey()))
                    .map(RequirementsSpecification.Actor::name).findFirst().orElse(capitalize(a.getKey()));
            m.append("    ").append(a.getValue()).append("[\"👤 ").append(label(label, 40)).append("\"]\n");
        }
        m.append("    subgraph SYS[\"").append(label(systemName, 50)).append("\"]\n");
        for (int i = 0; i < cases.size(); i++) {
            m.append("        UC").append(i + 1).append("([\"").append(label(cases.get(i), 60)).append("\"])\n");
        }
        m.append("    end\n");
        for (String[] l : links) {
            String actorId = l[0] == null ? actorIds.values().iterator().next() : actorIds.getOrDefault(l[0], "A1");
            m.append("    ").append(actorId).append(" --- ").append(l[1]).append('\n');
        }
        m.append("    classDef actor fill:#eef2ff,stroke:#4f46e5\n");
        m.append("    class ").append(String.join(",", actorIds.values())).append(" actor\n");
        return m.toString();
    }

    /** Class diagram of the domain: entities, attributes, enumerations and associations with cardinalities. */
    public static String classes(DatabaseSpecification db) {
        if (db == null || db.safeEntities().isEmpty()) return null;
        StringBuilder m = new StringBuilder("classDiagram\n");
        List<String> enums = new ArrayList<>();
        for (Entity e : db.safeEntities()) {
            m.append("    class ").append(e.name()).append(" {\n        +Long id\n");
            for (Field f : e.safeFields()) {
                String type = javaType(e, f);
                m.append("        +").append(type).append(' ').append(f.name()).append('\n');
                if (f.type() == FieldType.ENUM) {
                    StringBuilder en = new StringBuilder("    class ").append(type).append(" {\n        <<enumeration>>\n");
                    f.enumValues().forEach(v -> en.append("        ").append(v).append('\n'));
                    enums.add(en.append("    }\n").toString());
                    enums.add("    " + e.name() + " --> " + type + "\n");
                }
            }
            m.append("        +LocalDateTime createdAt\n        +LocalDateTime updatedAt\n    }\n");
        }
        enums.forEach(m::append);
        for (Entity e : db.safeEntities()) {
            for (Relation r : e.safeRelations()) {
                m.append("    ").append(e.name()).append(" \"*\" --> \"").append(r.required() ? "1" : "0..1").append("\" ")
                        .append(r.target()).append(" : ").append(r.fieldName()).append('\n');
            }
        }
        return m.toString();
    }

    /** Sequence diagram of the creation of a resource through every layer, with validation and errors. */
    public static String creationSequence(DatabaseSpecification db) {
        if (db == null || db.safeEntities().isEmpty()) return null;
        Entity e = db.safeEntities().stream().filter(x -> x.safeRelations().stream().anyMatch(Relation::required))
                .findFirst().orElse(db.safeEntities().get(0));
        String n = e.name();
        String path = "/api/" + Naming.kebab(Naming.plural(n));
        StringBuilder m = new StringBuilder("sequenceDiagram\n");
        m.append("    actor U as Utilisateur\n")
                .append("    participant UI as Angular ").append(n).append("Form\n")
                .append("    participant C as ").append(n).append("Controller\n")
                .append("    participant S as ").append(n).append("Service\n")
                .append("    participant R as Repositories\n")
                .append("    participant DB as PostgreSQL\n")
                .append("    U->>UI: Remplit le formulaire et clique Enregistrer\n")
                .append("    UI->>UI: Validation du formulaire\n")
                .append("    UI->>C: POST ").append(path).append(" ").append(n).append("CreateRequest\n")
                .append("    C->>C: Validation des champs\n")
                .append("    alt Données invalides\n")
                .append("        C-->>UI: 400 Bad Request avec fieldErrors\n")
                .append("        UI-->>U: Affiche les erreurs\n")
                .append("    else Données valides\n")
                .append("        C->>S: create request\n");
        for (Relation r : e.safeRelations()) {
            if (!r.required()) continue;
            m.append("        S->>R: findById ").append(r.fieldName()).append("Id\n")
                    .append("        R->>DB: SELECT FROM ").append(Naming.table(r.target())).append('\n')
                    .append("        alt ").append(r.target()).append(" introuvable\n")
                    .append("            S-->>C: ResourceNotFoundException\n")
                    .append("            C-->>UI: 404 Not Found\n")
                    .append("        end\n");
        }
        m.append("        S->>R: save ").append(n).append('\n')
                .append("        R->>DB: INSERT INTO ").append(Naming.table(n)).append('\n')
                .append("        DB-->>R: id généré\n")
                .append("        R-->>S: entité enregistrée\n")
                .append("        S-->>C: ").append(n).append("Response\n")
                .append("        C-->>UI: 201 Created\n")
                .append("        UI-->>U: Affiche le détail\n")
                .append("    end\n");
        return m.toString();
    }

    private static String javaType(Entity e, Field f) {
        return switch (f.type()) {
            case STRING, TEXT -> "String";
            case INTEGER -> "Integer";
            case LONG -> "Long";
            case DECIMAL -> "BigDecimal";
            case BOOLEAN -> "Boolean";
            case DATE -> "LocalDate";
            case DATETIME -> "LocalDateTime";
            case ENUM -> e.name() + Naming.pascal(f.name());
        };
    }

    private static String matchActor(String asA, Map<String, String> actorIds) {
        if (asA == null || asA.isBlank()) return null;
        String a = norm(asA);
        for (String key : actorIds.keySet()) {
            if (a.contains(key) || key.contains(a)) return key;
        }
        actorIds.put(a, "A" + (actorIds.size() + 1));
        return a;
    }

    private static String norm(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Mermaid-safe label: no quotes, brackets or statement separators. */
    static String label(String s, int max) {
        String clean = (s == null ? "" : s).replaceAll("[\"`\\[\\]{}()<>#;|]", " ").replaceAll("\\s+", " ").trim();
        return clean.length() > max ? clean.substring(0, max - 1) + "…" : clean;
    }
}
