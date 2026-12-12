package com.company.aifactory.agent.architecture;

import java.util.ArrayList;
import java.util.List;

/** Structured output of the Architecture Agent (module D). */
public record ArchitectureSpecification(
        String overview,
        String style,
        List<Module> modules,
        List<String> layers,
        List<String> interactions,
        List<String> securityComponents,
        List<TechnicalChoice> technicalChoices,
        List<Adr> adrs,
        String folderStructure,
        List<String> risks,
        String componentDiagram,
        String deploymentDiagram) {

    public record Module(String name, String responsibility, List<String> entities, List<String> dependsOn) {}

    public record TechnicalChoice(String choice, String justification) {}

    public record Adr(String id, String title, String context, String decision, String consequences) {}

    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        if (overview == null || overview.isBlank()) errors.add("overview is required");
        if (modules == null || modules.isEmpty()) errors.add("at least one module is required");
        else {
            List<String> names = modules.stream().map(Module::name).toList();
            for (Module m : modules) {
                if (m.name() == null || m.name().isBlank()) errors.add("module.name is required");
                if (m.dependsOn() != null) m.dependsOn().stream().filter(d -> !names.contains(d))
                        .forEach(d -> errors.add("module " + m.name() + " depends on unknown module " + d));
            }
        }
        if (componentDiagram == null || !componentDiagram.trim().startsWith("flowchart") && !componentDiagram.trim().startsWith("graph"))
            errors.add("componentDiagram must be a Mermaid flowchart");
        if (technicalChoices == null || technicalChoices.isEmpty()) errors.add("technicalChoices are required");
        return errors;
    }

    public String toMarkdown(String projectName) {
        StringBuilder md = new StringBuilder("# Architecture — ").append(projectName).append("\n\n");
        md.append("## Vue d'ensemble\n\n").append(overview).append("\n\n**Style :** ").append(style).append("\n\n");
        md.append("## Modules\n\n| Module | Responsabilité | Entités | Dépend de |\n|---|---|---|---|\n");
        if (modules != null) modules.forEach(m -> md.append("| ").append(m.name()).append(" | ").append(m.responsibility())
                .append(" | ").append(join(m.entities())).append(" | ").append(join(m.dependsOn())).append(" |\n"));
        section(md, "Couches", layers);
        section(md, "Interactions", interactions);
        section(md, "Composants de sécurité", securityComponents);
        md.append("## Choix techniques\n\n");
        if (technicalChoices != null) technicalChoices.forEach(t -> md.append("- **").append(t.choice()).append("** — ")
                .append(t.justification()).append('\n'));
        md.append("\n## Diagramme de composants\n\n```mermaid\n").append(componentDiagram).append("\n```\n\n");
        if (deploymentDiagram != null && !deploymentDiagram.isBlank())
            md.append("## Déploiement\n\n```mermaid\n").append(deploymentDiagram).append("\n```\n\n");
        if (folderStructure != null) md.append("## Structure des dossiers\n\n```text\n").append(folderStructure).append("\n```\n\n");
        md.append("## Décisions d'architecture (ADR)\n\n");
        if (adrs != null) adrs.forEach(a -> md.append("### ").append(a.id()).append(" — ").append(a.title())
                .append("\n\n- **Contexte :** ").append(a.context()).append("\n- **Décision :** ").append(a.decision())
                .append("\n- **Conséquences :** ").append(a.consequences()).append("\n\n"));
        section(md, "Risques et compromis", risks);
        return md.toString();
    }

    private static void section(StringBuilder md, String title, List<String> items) {
        md.append("\n## ").append(title).append("\n\n");
        if (items != null) items.forEach(i -> md.append("- ").append(i).append('\n'));
    }

    private static String join(List<String> l) {
        return l == null || l.isEmpty() ? "—" : String.join(", ", l);
    }
}
