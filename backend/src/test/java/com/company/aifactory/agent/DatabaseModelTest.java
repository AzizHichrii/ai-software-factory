package com.company.aifactory.agent;

import com.company.aifactory.agent.database.*;
import com.company.aifactory.agent.database.DatabaseSpecification.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseModelTest {

    private static Field f(String name, FieldType type, boolean required) {
        return new Field(name, type, required, false, null, null, null);
    }

    private static DatabaseSpecification hr() {
        return new DatabaseSpecification(List.of(
                new Entity("department", "Département", List.of(f("name", FieldType.STRING, true)), List.of()),
                new Entity("Employé", "Employé", List.of(f("first name", FieldType.STRING, true)),
                        List.of(new Relation("department", "Department", false, null),
                                new Relation("manager", "Employe", false, null)))),
                List.of()).normalized();
    }

    @Test
    void normalisesNamesToJavaConventions() {
        DatabaseSpecification spec = hr();
        assertThat(spec.entities()).extracting(Entity::name).containsExactly("Department", "Employe");
        assertThat(spec.entities().get(1).fields().get(0).name()).isEqualTo("firstName");
        assertThat(DatabaseSpecValidator.validate(spec)).isEmpty();
    }

    @Test
    void detectsUnknownTargetsReservedNamesAndCycles() {
        DatabaseSpecification bad = new DatabaseSpecification(List.of(
                new Entity("A", "a", List.of(f("id", FieldType.STRING, true)), List.of(new Relation("b", "Missing", true, null)))),
                List.of());
        List<String> errors = DatabaseSpecValidator.validate(bad);
        assertThat(errors).anyMatch(e -> e.contains("reserved"));
        assertThat(errors).anyMatch(e -> e.contains("unknown entity"));

        DatabaseSpecification cycle = new DatabaseSpecification(List.of(
                new Entity("Alpha", null, List.of(f("name", FieldType.STRING, true)), List.of(new Relation("beta", "Beta", true, null))),
                new Entity("Beta", null, List.of(f("name", FieldType.STRING, true)), List.of(new Relation("alpha", "Alpha", true, null)))),
                List.of());
        assertThat(DatabaseSpecValidator.validate(cycle)).anyMatch(e -> e.contains("cycle"));
    }

    @Test
    void enumWithoutValuesIsRejected() {
        DatabaseSpecification spec = new DatabaseSpecification(List.of(
                new Entity("Task", null, List.of(new Field("status", FieldType.ENUM, true, false, null, List.of(), null)), List.of())),
                List.of());
        assertThat(DatabaseSpecValidator.validate(spec)).anyMatch(e -> e.contains("enumValues"));
    }

    @Test
    void generatesSqlWithForeignKeysAfterTables() {
        String sql = DatabaseArtifacts.postgresSql(hr());
        assertThat(sql).contains("CREATE TABLE departments").contains("CREATE TABLE employes")
                .contains("department_id BIGINT").contains("REFERENCES departments(id)");
        assertThat(sql.indexOf("ALTER TABLE")).isGreaterThan(sql.lastIndexOf("CREATE TABLE"));
        assertThat(DatabaseArtifacts.mermaidErd(hr())).startsWith("erDiagram").contains("Department |o--o{ Employe");
    }

    @Test
    void namingHelpers() {
        assertThat(Naming.pascal("demande de congé")).isEqualTo("DemandeDeConge");
        assertThat(Naming.table("LeaveRequest")).isEqualTo("leave_requests");
        assertThat(Naming.plural("Category")).isEqualTo("Categories");
        assertThat(Naming.kebab(Naming.plural("LeaveRequest"))).isEqualTo("leave-requests");
    }
}
