package com.company.aifactory.llm;

import com.company.aifactory.agent.database.DatabaseSpecification.*;

import java.text.Normalizer;
import java.util.*;

/**
 * Offline knowledge used by the mock provider: maps business keywords to typical entities.
 * It makes the full workflow demonstrable without an API key and keeps tests deterministic.
 */
final class MockDomainCatalog {

    private MockDomainCatalog() {}

    record Template(List<String> keywords, Entity entity) {}

    private static Field s(String name, boolean required, boolean unique, int len) {
        return new Field(name, FieldType.STRING, required, unique, len, null, null);
    }

    private static Field t(String name, FieldType type, boolean required) {
        return new Field(name, type, required, false, null, null, null);
    }

    private static Field e(String name, String... values) {
        return new Field(name, FieldType.ENUM, true, false, null, List.of(values), null);
    }

    private static Relation r(String field, String target, boolean required) {
        return new Relation(field, target, required, null);
    }

    static final List<Template> TEMPLATES = List.of(
            new Template(List.of("departement", "department", "service rh"), new Entity("Department", "Département de l'entreprise",
                    List.of(s("name", true, true, 100), s("code", true, true, 20), t("description", FieldType.TEXT, false)), List.of())),
            new Template(List.of("employe", "employee", "salarie", "personnel"), new Entity("Employee", "Employé de l'entreprise",
                    List.of(s("firstName", true, false, 100), s("lastName", true, false, 100), s("email", true, true, 150),
                            s("jobTitle", false, false, 100), t("hireDate", FieldType.DATE, true), t("active", FieldType.BOOLEAN, true)),
                    List.of(r("department", "Department", false), r("manager", "Employee", false)))),
            new Template(List.of("conge", "leave", "absence", "vacances"), new Entity("LeaveRequest", "Demande de congé d'un employé",
                    List.of(e("leaveType", "ANNUAL", "SICK", "UNPAID", "OTHER"), t("startDate", FieldType.DATE, true),
                            t("endDate", FieldType.DATE, true), t("reason", FieldType.TEXT, false),
                            e("status", "PENDING", "APPROVED", "REJECTED"), t("managerComment", FieldType.TEXT, false)),
                    List.of(r("employee", "Employee", true)))),
            new Template(List.of("client", "customer"), new Entity("Customer", "Client",
                    List.of(s("fullName", true, false, 150), s("email", true, true, 150), s("phone", false, false, 30),
                            s("address", false, false, 255)), List.of())),
            new Template(List.of("categorie", "category"), new Entity("Category", "Catégorie de produits",
                    List.of(s("name", true, true, 100), t("description", FieldType.TEXT, false)), List.of())),
            new Template(List.of("produit", "product", "article"), new Entity("Product", "Produit du catalogue",
                    List.of(s("name", true, false, 150), s("sku", true, true, 50), t("price", FieldType.DECIMAL, true),
                            t("stockQuantity", FieldType.INTEGER, true), t("description", FieldType.TEXT, false)),
                    List.of(r("category", "Category", false)))),
            new Template(List.of("commande", "order"), new Entity("PurchaseOrder", "Commande d'un client",
                    List.of(s("reference", true, true, 50), t("orderDate", FieldType.DATETIME, true),
                            t("totalAmount", FieldType.DECIMAL, true), e("status", "NEW", "PAID", "SHIPPED", "DELIVERED", "CANCELLED")),
                    List.of(r("customer", "Customer", true)))),
            new Template(List.of("facture", "invoice"), new Entity("Invoice", "Facture",
                    List.of(s("number", true, true, 50), t("issueDate", FieldType.DATE, true), t("amount", FieldType.DECIMAL, true),
                            t("paid", FieldType.BOOLEAN, true)), List.of(r("customer", "Customer", true)))),
            new Template(List.of("tache", "task", "ticket"), new Entity("Task", "Tâche à réaliser",
                    List.of(s("title", true, false, 200), t("description", FieldType.TEXT, false), t("dueDate", FieldType.DATE, false),
                            e("priority", "LOW", "MEDIUM", "HIGH"), e("status", "TODO", "IN_PROGRESS", "DONE")), List.of())),
            new Template(List.of("livre", "book", "bibliotheque", "library"), new Entity("Book", "Livre",
                    List.of(s("title", true, false, 200), s("author", true, false, 150), s("isbn", true, true, 20),
                            t("publishedYear", FieldType.INTEGER, false), t("available", FieldType.BOOLEAN, true)), List.of())),
            new Template(List.of("etudiant", "student", "eleve"), new Entity("Student", "Étudiant",
                    List.of(s("firstName", true, false, 100), s("lastName", true, false, 100), s("email", true, true, 150),
                            s("registrationNumber", true, true, 30)), List.of())),
            new Template(List.of("course", "formation"), new Entity("Course", "Cours",
                    List.of(s("title", true, false, 150), s("code", true, true, 20), t("credits", FieldType.INTEGER, true),
                            t("description", FieldType.TEXT, false)), List.of())),
            new Template(List.of("patient"), new Entity("Patient", "Patient",
                    List.of(s("firstName", true, false, 100), s("lastName", true, false, 100), t("birthDate", FieldType.DATE, true),
                            s("phone", false, false, 30)), List.of())),
            new Template(List.of("rendez-vous", "rendez vous", "appointment"), new Entity("Appointment", "Rendez-vous",
                    List.of(t("scheduledAt", FieldType.DATETIME, true), t("notes", FieldType.TEXT, false),
                            e("status", "SCHEDULED", "DONE", "CANCELLED")), List.of())),
            new Template(List.of("chambre", "room"), new Entity("Room", "Chambre",
                    List.of(s("number", true, true, 20), t("capacity", FieldType.INTEGER, true), t("pricePerNight", FieldType.DECIMAL, true)),
                    List.of())),
            new Template(List.of("reservation", "booking"), new Entity("Booking", "Réservation",
                    List.of(t("checkIn", FieldType.DATE, true), t("checkOut", FieldType.DATE, true),
                            e("status", "PENDING", "CONFIRMED", "CANCELLED")), List.of())),
            new Template(List.of("fournisseur", "supplier"), new Entity("Supplier", "Fournisseur",
                    List.of(s("name", true, true, 150), s("email", false, false, 150), s("phone", false, false, 30)), List.of())),
            new Template(List.of("vehicule", "vehicle", "voiture"), new Entity("Vehicle", "Véhicule",
                    List.of(s("plateNumber", true, true, 20), s("brand", true, false, 60), s("model", true, false, 60),
                            t("year", FieldType.INTEGER, false)), List.of()))
    );

    static String normalize(String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    /** Entities whose keywords appear in the text; relations to entities not detected are dropped. */
    static List<Entity> detect(String text) {
        String norm = normalize(text);
        List<Entity> found = new ArrayList<>();
        for (Template t : TEMPLATES) {
            if (t.keywords().stream().anyMatch(k -> norm.matches("(?s).*\\b" + k + "s?\\b.*"))) found.add(t.entity());
        }
        if (found.isEmpty()) {
            found.add(new Entity("Item", "Élément géré par l'application",
                    List.of(s("name", true, false, 150), t("description", FieldType.TEXT, false), t("active", FieldType.BOOLEAN, true)),
                    List.of()));
        }
        Set<String> names = new HashSet<>();
        found.forEach(en -> names.add(en.name()));
        List<Entity> cleaned = new ArrayList<>();
        for (Entity en : found) {
            cleaned.add(new Entity(en.name(), en.description(), en.fields(),
                    en.safeRelations().stream().filter(rel -> names.contains(rel.target())).toList()));
        }
        return cleaned;
    }
}
