package com.company.aifactory.agent.requirements;

import java.util.ArrayList;
import java.util.List;

/** Structured output of the Requirements Agent (module C.3). */
public record RequirementsSpecification(
        String summary,
        List<String> objectives,
        List<Actor> actors,
        List<String> features,
        List<FunctionalRequirement> functionalRequirements,
        List<NonFunctionalRequirement> nonFunctionalRequirements,
        List<String> businessRules,
        List<UserStory> userStories,
        List<String> assumptions,
        List<String> openQuestions,
        List<String> risks,
        Integer clarityScore,
        Boolean needsClarification) {

    public record Actor(String name, String description) {}

    public record FunctionalRequirement(String id, String title, String description, String priority) {}

    public record NonFunctionalRequirement(String id, String category, String description) {}

    public record UserStory(String id, String asA, String iWant, String soThat, List<String> acceptanceCriteria) {}

    /** Schema validation: returns the list of problems, empty when valid. */
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        if (blank(summary)) errors.add("summary is required");
        if (actors == null || actors.isEmpty()) errors.add("at least one actor is required");
        else actors.forEach(a -> { if (a == null || blank(a.name())) errors.add("actor.name is required"); });
        if (functionalRequirements == null || functionalRequirements.isEmpty()) {
            errors.add("at least one functional requirement is required");
        } else {
            functionalRequirements.forEach(fr -> {
                if (fr == null || blank(fr.id()) || blank(fr.title())) errors.add("functionalRequirements need id and title");
                else if (fr.priority() != null && !fr.priority().matches("MUST|SHOULD|COULD"))
                    errors.add("priority of " + fr.id() + " must be MUST, SHOULD or COULD");
            });
        }
        if (userStories == null || userStories.isEmpty()) errors.add("at least one user story is required");
        else userStories.forEach(us -> {
            if (us == null || blank(us.iWant())) errors.add("userStories need iWant");
            else if (us.acceptanceCriteria() == null || us.acceptanceCriteria().isEmpty())
                errors.add("user story " + us.id() + " needs acceptance criteria");
        });
        if (clarityScore != null && (clarityScore < 0 || clarityScore > 100)) errors.add("clarityScore must be 0-100");
        if (openQuestions == null) errors.add("openQuestions must be present (can be empty)");
        if (assumptions == null) errors.add("assumptions must be present (can be empty)");
        return errors;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    public String toMarkdown(String projectName) {
        StringBuilder md = new StringBuilder("# Spécifications fonctionnelles — ").append(projectName).append("\n\n");
        md.append("## Résumé\n\n").append(summary).append("\n\n");
        list(md, "Objectifs", objectives);
        md.append("## Acteurs\n\n");
        safe(actors).forEach(a -> md.append("- **").append(a.name()).append("** : ").append(nz(a.description())).append('\n'));
        md.append('\n');
        list(md, "Fonctionnalités", features);
        md.append("## Exigences fonctionnelles\n\n| ID | Titre | Priorité | Description |\n|---|---|---|---|\n");
        safe(functionalRequirements).forEach(f -> md.append("| ").append(f.id()).append(" | ").append(cell(f.title()))
                .append(" | ").append(nz(f.priority())).append(" | ").append(cell(f.description())).append(" |\n"));
        md.append("\n## Exigences non fonctionnelles\n\n");
        safe(nonFunctionalRequirements).forEach(n -> md.append("- **").append(n.id()).append(" (").append(nz(n.category()))
                .append(")** : ").append(nz(n.description())).append('\n'));
        md.append('\n');
        list(md, "Règles métier", businessRules);
        md.append("## User stories\n\n");
        safe(userStories).forEach(u -> {
            md.append("### ").append(nz(u.id())).append("\n\nEn tant que **").append(nz(u.asA())).append("**, je veux ")
                    .append(nz(u.iWant())).append(" afin de ").append(nz(u.soThat())).append(".\n\nCritères d'acceptation :\n");
            safe(u.acceptanceCriteria()).forEach(c -> md.append("- ").append(c).append('\n'));
            md.append('\n');
        });
        list(md, "Hypothèses", assumptions);
        list(md, "Questions ouvertes", openQuestions);
        list(md, "Risques et ambiguïtés", risks);
        md.append("_Score de clarté : ").append(clarityScore == null ? "n/a" : clarityScore).append("/100_\n");
        return md.toString();
    }

    private static void list(StringBuilder md, String title, List<String> items) {
        md.append("## ").append(title).append("\n\n");
        if (items == null || items.isEmpty()) md.append("_Aucun._\n");
        else items.forEach(i -> md.append("- ").append(i).append('\n'));
        md.append('\n');
    }

    private static <T> List<T> safe(List<T> l) {
        return l == null ? List.of() : l;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String cell(String s) {
        return nz(s).replace("|", "\\|").replace("\n", " ");
    }
}
