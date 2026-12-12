package com.company.aifactory.llm;

import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.database.DatabaseSpecification.Entity;
import com.company.aifactory.llm.LlmModels.LlmRequest;
import com.company.aifactory.llm.LlmModels.LlmResponse;
import com.company.aifactory.shared.Json;

import java.util.*;

/** Deterministic offline provider (LLM_PROVIDER=mock). Produces schema-valid answers from keyword heuristics. */
public class MockLlmClient implements LlmClient {

    @Override
    public LlmResponse complete(LlmRequest request) {
        // JSON keys (e.g. "category") must not be mistaken for business vocabulary.
        String text = section(request.user(), "<business_need>", "</business_need>").replaceAll("\"[A-Za-z]+\"\\s*:", " ");
        Object answer = switch (request.promptName()) {
            case "requirements" -> requirements(text);
            case "architecture" -> architecture(MockDomainCatalog.detect(text));
            case "database" -> new DatabaseSpecification(MockDomainCatalog.detect(text),
                    List.of("Chaque table possède un identifiant technique et des dates d'audit.",
                            "Les relations non mentionnées explicitement ont été omises."));
            case "review" -> Map.of("summary", "Revue automatique hors ligne (fournisseur mock) : le projet suit les gabarits standards.",
                    "suggestions", List.of("Ajouter des tests d'intégration avec une base PostgreSQL réelle.",
                            "Configurer l'authentification avant une mise en production."));
            case "correction" -> Map.of("path", "", "content", "", "explanation",
                    "Le fournisseur mock ne propose pas de correction automatique.");
            default -> Map.of();
        };
        String json = Json.write(answer);
        return new LlmResponse(json, request.user().length() / 4, json.length() / 4, "mock-1");
    }

    private static String section(String text, String open, String close) {
        int s = text.indexOf(open);
        int e = text.indexOf(close);
        return s >= 0 && e > s ? text.substring(s + open.length(), e) : text;
    }

    private Map<String, Object> requirements(String need) {
        List<Entity> entities = MockDomainCatalog.detect(need);
        String norm = MockDomainCatalog.normalize(need);
        List<Map<String, String>> actors = new ArrayList<>();
        if (norm.contains("employe")) actors.add(Map.of("name", "Employé", "description", "Consulte son profil et ses demandes"));
        if (norm.contains("responsable") || norm.contains("manager"))
            actors.add(Map.of("name", "Responsable", "description", "Valide les demandes de son équipe"));
        if (norm.contains("client") || norm.contains("customer"))
            actors.add(Map.of("name", "Client", "description", "Utilise les services proposés"));
        if (actors.isEmpty()) actors.add(Map.of("name", "Utilisateur", "description", "Utilise l'application"));
        actors.add(Map.of("name", "Administrateur", "description", "Gère les données de référence et les comptes"));

        List<String> sentences = Arrays.stream(need.split("[.!?\\n]+")).map(String::trim)
                .filter(x -> x.length() > 15).toList();
        List<Map<String, Object>> frs = new ArrayList<>();
        List<Map<String, Object>> stories = new ArrayList<>();
        int i = 1;
        for (Entity e : entities) {
            frs.add(Map.of("id", String.format("FR-%02d", i), "title", "Gestion des " + e.name(),
                    "description", "Créer, consulter, modifier et supprimer des " + e.name() + " (" + e.description() + ").",
                    "priority", "MUST"));
            stories.add(Map.of("id", String.format("US-%02d", i), "asA", "Administrateur",
                    "iWant", "gérer les " + e.name(), "soThat", "les données restent à jour",
                    "acceptanceCriteria", List.of("La liste des " + e.name() + " est affichée",
                            "Un formulaire valide les champs obligatoires", "Une suppression demande confirmation")));
            i++;
        }
        for (String sentence : sentences) {
            if (frs.size() >= 12) break;
            String n = MockDomainCatalog.normalize(sentence);
            if (n.contains("peut") || n.contains("can") || n.contains("doit") || n.contains("must") || n.contains("permettant")) {
                frs.add(Map.of("id", String.format("FR-%02d", i), "title", truncate(sentence, 60),
                        "description", sentence, "priority", "SHOULD"));
                stories.add(Map.of("id", String.format("US-%02d", i), "asA", actors.get(0).get("name"),
                        "iWant", truncate(sentence, 120), "soThat", "le besoin exprimé soit couvert",
                        "acceptanceCriteria", List.of("Le comportement décrit est disponible", "Les erreurs sont affichées clairement")));
                i++;
            }
        }
        int clarity = Math.min(95, 20 + need.length() / 8 + sentences.size() * 5);
        List<String> questions = new ArrayList<>();
        if (!norm.contains("authentif") && !norm.contains("connexion") && !norm.contains("login"))
            questions.add("Quel mode d'authentification est attendu (comptes locaux, SSO) ?");
        if (!norm.contains("notification") && !norm.contains("email"))
            questions.add("Des notifications (e-mail) sont-elles nécessaires lors des changements de statut ?");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("summary", "Application web de gestion couvrant : " +
                String.join(", ", entities.stream().map(Entity::name).toList()) + ". " + truncate(need.trim(), 200));
        out.put("objectives", List.of("Centraliser les données métier", "Automatiser les processus décrits",
                "Offrir une interface web simple et sécurisée"));
        out.put("actors", actors);
        out.put("features", entities.stream().map(e -> "Gestion des " + e.name()).toList());
        out.put("functionalRequirements", frs);
        out.put("nonFunctionalRequirements", List.of(
                Map.of("id", "NFR-01", "category", "Sécurité", "description", "Accès authentifié et contrôle des rôles"),
                Map.of("id", "NFR-02", "category", "Performance", "description", "Temps de réponse inférieur à 1 s pour les listes"),
                Map.of("id", "NFR-03", "category", "Maintenabilité", "description", "Architecture en couches et tests automatisés")));
        out.put("businessRules", sentences.stream().filter(x -> MockDomainCatalog.normalize(x).matches(".*\\b(peut|doit|ne peut|can|must)\\b.*"))
                .limit(8).toList());
        out.put("userStories", stories);
        out.put("assumptions", List.of("Les utilisateurs disposent d'un compte créé par un administrateur.",
                "L'application est utilisée en français."));
        out.put("openQuestions", questions);
        out.put("risks", List.of("Règles de validation métier incomplètes dans la description initiale."));
        out.put("clarityScore", clarity);
        out.put("needsClarification", clarity < 40);
        return out;
    }

    private Map<String, Object> architecture(List<Entity> entities) {
        List<Map<String, Object>> modules = new ArrayList<>();
        modules.add(Map.of("name", "Security", "responsibility", "Authentification et autorisations",
                "entities", List.of(), "dependsOn", List.of()));
        StringBuilder diagram = new StringBuilder("flowchart LR\n    UI[Angular Frontend] -->|REST/JSON| API[Spring Boot API]\n"
                + "    API --> SEC[Security]\n");
        for (Entity e : entities) {
            modules.add(Map.of("name", e.name(), "responsibility", "Gestion des " + e.name(),
                    "entities", List.of(e.name()), "dependsOn", List.of("Security")));
            diagram.append("    API --> M").append(e.name()).append('[').append(e.name()).append(" module]\n");
            diagram.append("    M").append(e.name()).append(" --> DB[(PostgreSQL)]\n");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("overview", "Application monolithique modulaire : un frontend Angular consomme une API REST Spring Boot "
                + "organisée par modules métier, avec une base PostgreSQL gérée par des migrations Flyway.");
        out.put("style", "Monolithe modulaire en couches (controller / service / repository)");
        out.put("modules", modules);
        out.put("layers", List.of("Présentation : composants Angular", "API : controllers REST + DTO",
                "Métier : services transactionnels", "Persistance : repositories Spring Data JPA"));
        out.put("interactions", List.of("Angular -> API REST en JSON via HttpClient",
                "API -> PostgreSQL via JPA/Hibernate", "Erreurs normalisées par un gestionnaire global"));
        out.put("securityComponents", List.of("Validation des entrées (Bean Validation)", "CORS restreint",
                "Gestion centralisée des exceptions sans fuite d'informations"));
        out.put("technicalChoices", List.of(
                Map.of("choice", "Spring Boot 3 / Java 21", "justification", "Stack imposée, écosystème mature"),
                Map.of("choice", "Angular standalone components", "justification", "Structure standard et modulaire"),
                Map.of("choice", "PostgreSQL + Flyway", "justification", "Base relationnelle robuste et schéma versionné")));
        out.put("adrs", List.of(Map.of("id", "ADR-001", "title", "Monolithe modulaire",
                "context", "Périmètre MVP limité et équipe réduite",
                "decision", "Un seul déploiement backend découpé en modules métier",
                "consequences", "Déploiement simple ; découpage en microservices possible plus tard")));
        out.put("folderStructure", "backend/src/main/java/.../{module}/(entity|dto|repository|service|controller)\n"
                + "frontend/src/app/features/{module}/\ndatabase/migrations/");
        out.put("risks", List.of("Montée en charge limitée par le monolithe", "Règles métier avancées à compléter manuellement"));
        out.put("componentDiagram", diagram.toString());
        out.put("deploymentDiagram", "flowchart LR\n    Browser --> Nginx[Nginx + Angular]\n    Nginx --> App[Spring Boot]\n    App --> PG[(PostgreSQL)]\n");
        return out;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    @Override
    public String provider() {
        return "mock";
    }

    @Override
    public String model() {
        return "mock-1";
    }
}
