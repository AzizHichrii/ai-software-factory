package com.company.aifactory.agent.code_generation;

import com.company.aifactory.agent.database.DatabaseSpecification.Field;
import com.company.aifactory.agent.database.DatabaseSpecification.FieldType;
import com.company.aifactory.agent.database.DatabaseSpecification.Relation;
import com.company.aifactory.agent.database.Naming;
import com.company.aifactory.artifact.Artifact;
import com.company.aifactory.artifact.GeneratedFile;

import java.util.*;

/** Deterministic Spring Boot CRUD generator (entity, DTOs, mapper, repository, service, controller). */
final class BackendGenerator {

    static final String PRODUCER = "CODE_GENERATION";
    static final String SPRING_BOOT_VERSION = "3.4.5";

    private final String basePackage;
    private final String root;

    BackendGenerator(String basePackage) {
        this.basePackage = basePackage;
        this.root = "backend/src/main/java/" + basePackage.replace('.', '/') + "/";
    }

    List<GeneratedFile> generate(String artifactId, String projectName, List<EntityModel> entities, String sql) {
        List<GeneratedFile> files = new ArrayList<>();
        files.add(config("backend/pom.xml", pom(artifactId, projectName)));
        files.add(source(root + "Application.java", application()));
        files.add(source(root + "common/ResourceNotFoundException.java", notFound()));
        files.add(source(root + "common/GlobalExceptionHandler.java", exceptionHandler()));
        files.add(source(root + "common/CorsConfig.java", cors()));
        files.add(config("backend/src/main/resources/application.yml", applicationYml(artifactId)));
        files.add(new GeneratedFile("backend/src/main/resources/db/migration/V1__init.sql", sql, Artifact.Type.SQL, PRODUCER));
        files.add(config("backend/src/test/resources/application.yml", testYml()));
        files.add(config("backend/Dockerfile", dockerfile()));
        for (EntityModel e : entities) {
            String dir = root + e.pkg() + "/";
            files.add(source(dir + e.name() + ".java", entity(e)));
            for (Field f : e.fields()) {
                if (f.type() == FieldType.ENUM) {
                    files.add(source(dir + EntityModel.enumName(e, f) + ".java", enumType(e, f)));
                }
            }
            files.add(source(dir + "dto/" + e.name() + "CreateRequest.java", request(e, "CreateRequest")));
            files.add(source(dir + "dto/" + e.name() + "UpdateRequest.java", request(e, "UpdateRequest")));
            files.add(source(dir + "dto/" + e.name() + "Response.java", response(e)));
            files.add(source(dir + e.name() + "Mapper.java", mapper(e)));
            files.add(source(dir + e.name() + "Repository.java", repository(e)));
            files.add(source(dir + e.name() + "Service.java", service(e)));
            files.add(source(dir + e.name() + "Controller.java", controller(e)));
        }
        return files;
    }

    private GeneratedFile source(String path, String content) {
        return new GeneratedFile(path, content, Artifact.Type.SOURCE, PRODUCER);
    }

    private GeneratedFile config(String path, String content) {
        return new GeneratedFile(path, content, Artifact.Type.CONFIG, PRODUCER);
    }

    // ---------------------------------------------------------------- project files

    static String pom(String artifactId, String projectName) {
        return Tpl.render("""
                <?xml version="1.0" encoding="UTF-8"?>
                <project xmlns="http://maven.apache.org/POM/4.0.0"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
                    <modelVersion>4.0.0</modelVersion>
                    <parent>
                        <groupId>org.springframework.boot</groupId>
                        <artifactId>spring-boot-starter-parent</artifactId>
                        <version>@@boot@@</version>
                        <relativePath/>
                    </parent>
                    <groupId>com.generated</groupId>
                    <artifactId>@@artifactId@@</artifactId>
                    <version>1.0.0</version>
                    <name>@@name@@</name>
                    <properties>
                        <java.version>21</java.version>
                    </properties>
                    <dependencies>
                        <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId></dependency>
                        <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>
                        <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
                        <dependency><groupId>org.flywaydb</groupId><artifactId>flyway-core</artifactId></dependency>
                        <dependency><groupId>org.flywaydb</groupId><artifactId>flyway-database-postgresql</artifactId></dependency>
                        <dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId><scope>runtime</scope></dependency>
                        <dependency><groupId>org.springdoc</groupId><artifactId>springdoc-openapi-starter-webmvc-ui</artifactId><version>2.8.6</version></dependency>
                        <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
                        <dependency><groupId>com.h2database</groupId><artifactId>h2</artifactId><scope>test</scope></dependency>
                    </dependencies>
                    <build>
                        <plugins>
                            <plugin>
                                <groupId>org.springframework.boot</groupId>
                                <artifactId>spring-boot-maven-plugin</artifactId>
                            </plugin>
                            <plugin>
                                <groupId>org.jacoco</groupId>
                                <artifactId>jacoco-maven-plugin</artifactId>
                                <version>0.8.12</version>
                                <executions>
                                    <execution><goals><goal>prepare-agent</goal></goals></execution>
                                    <execution><id>report</id><phase>test</phase><goals><goal>report</goal></goals></execution>
                                </executions>
                            </plugin>
                        </plugins>
                    </build>
                </project>
                """, Map.of("boot", SPRING_BOOT_VERSION, "artifactId", artifactId, "name", xml(projectName)));
    }

    private String application() {
        return Tpl.render("""
                package @@pkg@@;

                import org.springframework.boot.SpringApplication;
                import org.springframework.boot.autoconfigure.SpringBootApplication;

                @SpringBootApplication
                public class Application {
                    public static void main(String[] args) {
                        SpringApplication.run(Application.class, args);
                    }
                }
                """, Map.of("pkg", basePackage));
    }

    private String notFound() {
        return Tpl.render("""
                package @@pkg@@.common;

                public class ResourceNotFoundException extends RuntimeException {
                    public ResourceNotFoundException(String resource, Object id) {
                        super(resource + " " + id + " not found");
                    }
                }
                """, Map.of("pkg", basePackage));
    }

    private String exceptionHandler() {
        return Tpl.render("""
                package @@pkg@@.common;

                import org.springframework.dao.DataIntegrityViolationException;
                import org.springframework.http.HttpStatus;
                import org.springframework.http.ResponseEntity;
                import org.springframework.http.converter.HttpMessageNotReadableException;
                import org.springframework.web.bind.MethodArgumentNotValidException;
                import org.springframework.web.bind.annotation.ExceptionHandler;
                import org.springframework.web.bind.annotation.RestControllerAdvice;

                import java.time.Instant;
                import java.util.LinkedHashMap;
                import java.util.Map;

                /** Consistent JSON error format for every endpoint. */
                @RestControllerAdvice
                public class GlobalExceptionHandler {

                    public record ApiError(Instant timestamp, int status, String message, Map<String, String> fieldErrors) {}

                    @ExceptionHandler(ResourceNotFoundException.class)
                    public ResponseEntity<ApiError> notFound(ResourceNotFoundException ex) {
                        return build(HttpStatus.NOT_FOUND, ex.getMessage(), null);
                    }

                    @ExceptionHandler(MethodArgumentNotValidException.class)
                    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException ex) {
                        Map<String, String> errors = new LinkedHashMap<>();
                        ex.getBindingResult().getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
                        return build(HttpStatus.BAD_REQUEST, "Validation failed", errors);
                    }

                    @ExceptionHandler(HttpMessageNotReadableException.class)
                    public ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException ex) {
                        return build(HttpStatus.BAD_REQUEST, "Malformed request body", null);
                    }

                    @ExceptionHandler(DataIntegrityViolationException.class)
                    public ResponseEntity<ApiError> conflict(DataIntegrityViolationException ex) {
                        return build(HttpStatus.CONFLICT, "The operation violates a data constraint", null);
                    }

                    @ExceptionHandler(Exception.class)
                    public ResponseEntity<ApiError> other(Exception ex) {
                        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", null);
                    }

                    private ResponseEntity<ApiError> build(HttpStatus status, String message, Map<String, String> fields) {
                        return ResponseEntity.status(status).body(new ApiError(Instant.now(), status.value(), message, fields));
                    }
                }
                """, Map.of("pkg", basePackage));
    }

    private String cors() {
        return Tpl.render("""
                package @@pkg@@.common;

                import org.springframework.beans.factory.annotation.Value;
                import org.springframework.context.annotation.Configuration;
                import org.springframework.web.servlet.config.annotation.CorsRegistry;
                import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

                @Configuration
                public class CorsConfig implements WebMvcConfigurer {

                    @Value("${app.cors.allowed-origins:http://localhost:4200}")
                    private String[] allowedOrigins;

                    @Override
                    public void addCorsMappings(CorsRegistry registry) {
                        registry.addMapping("/api/**").allowedOrigins(allowedOrigins)
                                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS");
                    }
                }
                """, Map.of("pkg", basePackage));
    }

    private static String applicationYml(String artifactId) {
        return Tpl.render("""
                spring:
                  application:
                    name: @@artifactId@@
                  datasource:
                    url: ${DB_URL:jdbc:postgresql://localhost:5432/app}
                    username: ${DB_USER:app}
                    password: ${DB_PASSWORD:app}
                  jpa:
                    open-in-view: false
                    hibernate:
                      ddl-auto: none
                  flyway:
                    enabled: true

                app:
                  cors:
                    allowed-origins: ${CORS_ORIGINS:http://localhost:4200}

                server:
                  error:
                    include-stacktrace: never
                """, Map.of("artifactId", artifactId));
    }

    private static String testYml() {
        return """
                spring:
                  datasource:
                    url: jdbc:h2:mem:testdb;MODE=PostgreSQL;DB_CLOSE_DELAY=-1
                    driver-class-name: org.h2.Driver
                    username: sa
                    password: ""
                  jpa:
                    open-in-view: false
                    hibernate:
                      ddl-auto: create-drop
                  flyway:
                    enabled: false
                """;
    }

    private static String dockerfile() {
        return """
                FROM maven:3.9-eclipse-temurin-21 AS build
                WORKDIR /app
                COPY pom.xml .
                RUN mvn -B -q dependency:go-offline
                COPY src ./src
                RUN mvn -B -q package -DskipTests

                FROM eclipse-temurin:21-jre
                RUN useradd --system --uid 1001 app
                USER app
                COPY --from=build /app/target/*.jar /app/app.jar
                EXPOSE 8080
                ENTRYPOINT ["java", "-jar", "/app/app.jar"]
                """;
    }

    // ---------------------------------------------------------------- per entity

    private String entity(EntityModel e) {
        StringBuilder imports = new StringBuilder();
        Set<String> targets = new TreeSet<>();
        e.relations().forEach(r -> { if (!r.target().equals(e.name())) targets.add(r.target()); });
        targets.forEach(t -> imports.append("import ").append(basePackage).append('.').append(t.toLowerCase(Locale.ROOT))
                .append('.').append(t).append(";\n"));

        StringBuilder body = new StringBuilder();
        StringBuilder accessors = new StringBuilder();
        for (Field f : e.fields()) {
            String type = EntityModel.javaType(e, f);
            StringBuilder col = new StringBuilder("@Column(name = \"").append(Naming.snake(f.name())).append('"');
            if (f.required()) col.append(", nullable = false");
            if (f.unique()) col.append(", unique = true");
            if (f.type() == FieldType.STRING) col.append(", length = ").append(f.maxLength() == null ? 255 : f.maxLength());
            if (f.type() == FieldType.TEXT) col.append(", length = 10000");
            if (f.type() == FieldType.ENUM) col.append(", length = 50");
            if (f.type() == FieldType.DECIMAL) col.append(", precision = 19, scale = 2");
            col.append(')');
            if (f.type() == FieldType.ENUM) body.append("    @Enumerated(EnumType.STRING)\n");
            body.append("    ").append(col).append("\n    private ").append(type).append(' ').append(f.name()).append(";\n\n");
            accessors.append(getterSetter(type, f.name()));
        }
        for (Relation r : e.relations()) {
            body.append("    @ManyToOne(fetch = FetchType.LAZY, optional = ").append(!r.required()).append(")\n")
                    .append("    @JoinColumn(name = \"").append(Naming.snake(r.fieldName())).append("_id\"")
                    .append(r.required() ? ", nullable = false" : "").append(")\n")
                    .append("    private ").append(r.target()).append(' ').append(r.fieldName()).append(";\n\n");
            accessors.append(getterSetter(r.target(), r.fieldName()));
        }
        return Tpl.render("""
                package @@pkg@@.@@epkg@@;

                import jakarta.persistence.*;

                import java.math.BigDecimal;
                import java.time.LocalDate;
                import java.time.LocalDateTime;
                @@imports@@
                /** @@label@@ */
                @Entity
                @Table(name = "@@table@@")
                public class @@Name@@ {

                    @Id
                    @GeneratedValue(strategy = GenerationType.IDENTITY)
                    private Long id;

                @@body@@    @Column(name = "created_at", nullable = false, updatable = false)
                    private LocalDateTime createdAt;

                    @Column(name = "updated_at", nullable = false)
                    private LocalDateTime updatedAt;

                    @PrePersist
                    void onCreate() {
                        createdAt = LocalDateTime.now();
                        updatedAt = createdAt;
                    }

                    @PreUpdate
                    void onUpdate() {
                        updatedAt = LocalDateTime.now();
                    }

                    public Long getId() {
                        return id;
                    }

                    public void setId(Long id) {
                        this.id = id;
                    }

                    public LocalDateTime getCreatedAt() {
                        return createdAt;
                    }

                    public LocalDateTime getUpdatedAt() {
                        return updatedAt;
                    }
                @@accessors@@}
                """, Map.of("pkg", basePackage, "epkg", e.pkg(), "imports", imports.toString(), "label", javadoc(e.label()),
                "table", e.table(), "Name", e.name(), "body", body.toString(), "accessors", accessors.toString()));
    }

    private static String getterSetter(String type, String name) {
        String cap = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        return "\n    public " + type + " get" + cap + "() {\n        return " + name + ";\n    }\n\n"
                + "    public void set" + cap + "(" + type + " " + name + ") {\n        this." + name + " = " + name + ";\n    }\n";
    }

    private String enumType(EntityModel e, Field f) {
        return "package " + basePackage + "." + e.pkg() + ";\n\npublic enum " + EntityModel.enumName(e, f) + " {\n    "
                + String.join(",\n    ", f.enumValues()) + "\n}\n";
    }

    private String request(EntityModel e, String suffix) {
        List<String> components = new ArrayList<>();
        for (Field f : e.fields()) {
            StringBuilder c = new StringBuilder();
            boolean text = f.type() == FieldType.STRING || f.type() == FieldType.TEXT;
            if (f.required()) c.append(text ? "@NotBlank " : "@NotNull ");
            if (f.type() == FieldType.STRING) c.append("@Size(max = ").append(f.maxLength() == null ? 255 : f.maxLength()).append(") ");
            if (f.type() == FieldType.TEXT) c.append("@Size(max = 10000) ");
            if (f.type() == FieldType.STRING && f.name().toLowerCase(Locale.ROOT).contains("email")) c.append("@Email ");
            c.append(EntityModel.javaType(e, f)).append(' ').append(f.name());
            components.add(c.toString());
        }
        for (Relation r : e.relations()) {
            components.add((r.required() ? "@NotNull " : "") + "Long " + r.fieldName() + "Id");
        }
        return Tpl.render("""
                package @@pkg@@.@@epkg@@.dto;

                import @@pkg@@.@@epkg@@.*;
                import jakarta.validation.constraints.*;

                import java.math.BigDecimal;
                import java.time.LocalDate;
                import java.time.LocalDateTime;

                public record @@Name@@@@suffix@@(
                        @@components@@) {
                }
                """, Map.of("pkg", basePackage, "epkg", e.pkg(), "Name", e.name(), "suffix", suffix,
                "components", String.join(",\n        ", components)));
    }

    private String response(EntityModel e) {
        List<String> components = new ArrayList<>();
        components.add("Long id");
        e.fields().forEach(f -> components.add(EntityModel.javaType(e, f) + " " + f.name()));
        e.relations().forEach(r -> components.add("Long " + r.fieldName() + "Id"));
        components.add("LocalDateTime createdAt");
        components.add("LocalDateTime updatedAt");
        return Tpl.render("""
                package @@pkg@@.@@epkg@@.dto;

                import @@pkg@@.@@epkg@@.*;

                import java.math.BigDecimal;
                import java.time.LocalDate;
                import java.time.LocalDateTime;

                public record @@Name@@Response(
                        @@components@@) {
                }
                """, Map.of("pkg", basePackage, "epkg", e.pkg(), "Name", e.name(),
                "components", String.join(",\n        ", components)));
    }

    private String mapper(EntityModel e) {
        List<String> args = new ArrayList<>();
        args.add("entity.getId()");
        StringBuilder apply = new StringBuilder();
        for (Field f : e.fields()) {
            String cap = Character.toUpperCase(f.name().charAt(0)) + f.name().substring(1);
            args.add("entity.get" + cap + "()");
            apply.append("        entity.set").append(cap).append("(request.").append(f.name()).append("());\n");
        }
        for (Relation r : e.relations()) {
            String cap = Character.toUpperCase(r.fieldName().charAt(0)) + r.fieldName().substring(1);
            args.add("entity.get" + cap + "() == null ? null : entity.get" + cap + "().getId()");
        }
        args.add("entity.getCreatedAt()");
        args.add("entity.getUpdatedAt()");
        return Tpl.render("""
                package @@pkg@@.@@epkg@@;

                import @@pkg@@.@@epkg@@.dto.@@Name@@CreateRequest;
                import @@pkg@@.@@epkg@@.dto.@@Name@@Response;
                import @@pkg@@.@@epkg@@.dto.@@Name@@UpdateRequest;

                /** Conversions between the entity and its DTOs (relations are resolved by the service). */
                public final class @@Name@@Mapper {

                    private @@Name@@Mapper() {
                    }

                    public static @@Name@@Response toResponse(@@Name@@ entity) {
                        return new @@Name@@Response(
                                @@args@@);
                    }

                    public static void apply(@@Name@@CreateRequest request, @@Name@@ entity) {
                @@apply@@    }

                    public static void apply(@@Name@@UpdateRequest request, @@Name@@ entity) {
                @@apply@@    }
                }
                """, Map.of("pkg", basePackage, "epkg", e.pkg(), "Name", e.name(),
                "args", String.join(",\n                ", args), "apply", apply.toString()));
    }

    private String repository(EntityModel e) {
        return Tpl.render("""
                package @@pkg@@.@@epkg@@;

                import org.springframework.data.jpa.repository.JpaRepository;

                public interface @@Name@@Repository extends JpaRepository<@@Name@@, Long> {
                }
                """, Map.of("pkg", basePackage, "epkg", e.pkg(), "Name", e.name()));
    }

    /** Distinct targets of relations other than the entity itself (they need their own repository). */
    static List<String> foreignTargets(EntityModel e) {
        return e.relations().stream().map(Relation::target).filter(t -> !t.equals(e.name())).distinct().sorted().toList();
    }

    private String service(EntityModel e) {
        StringBuilder imports = new StringBuilder();
        StringBuilder fields = new StringBuilder();
        StringBuilder params = new StringBuilder();
        StringBuilder assigns = new StringBuilder();
        for (String t : foreignTargets(e)) {
            String var = Naming.camel(t) + "Repository";
            imports.append("import ").append(basePackage).append('.').append(t.toLowerCase(Locale.ROOT)).append('.')
                    .append(t).append("Repository;\n");
            fields.append("    private final ").append(t).append("Repository ").append(var).append(";\n");
            params.append(", ").append(t).append("Repository ").append(var);
            assigns.append("        this.").append(var).append(" = ").append(var).append(";\n");
        }
        StringBuilder relations = new StringBuilder();
        for (Relation r : e.relations()) {
            String cap = Character.toUpperCase(r.fieldName().charAt(0)) + r.fieldName().substring(1);
            String repo = r.target().equals(e.name()) ? "repository" : Naming.camel(r.target()) + "Repository";
            relations.append("        entity.set").append(cap).append("(").append(r.fieldName()).append("Id == null ? null : ")
                    .append(repo).append(".findById(").append(r.fieldName()).append("Id)\n                .orElseThrow(() -> new ResourceNotFoundException(\"")
                    .append(r.target()).append("\", ").append(r.fieldName()).append("Id)));\n");
        }
        String relationParams = String.join(", ", e.relations().stream().map(r -> "Long " + r.fieldName() + "Id").toList());
        String relationArgs = String.join(", ", e.relations().stream().map(r -> "request." + r.fieldName() + "Id()").toList());
        boolean hasRelations = !e.relations().isEmpty();
        return Tpl.render("""
                package @@pkg@@.@@epkg@@;

                import @@pkg@@.common.ResourceNotFoundException;
                import @@pkg@@.@@epkg@@.dto.@@Name@@CreateRequest;
                import @@pkg@@.@@epkg@@.dto.@@Name@@Response;
                import @@pkg@@.@@epkg@@.dto.@@Name@@UpdateRequest;
                @@imports@@import org.springframework.stereotype.Service;
                import org.springframework.transaction.annotation.Transactional;

                import java.util.List;

                @Service
                @Transactional
                public class @@Name@@Service {

                    private final @@Name@@Repository repository;
                @@fields@@
                    public @@Name@@Service(@@Name@@Repository repository@@params@@) {
                        this.repository = repository;
                @@assigns@@    }

                    @Transactional(readOnly = true)
                    public List<@@Name@@Response> findAll() {
                        return repository.findAll().stream().map(@@Name@@Mapper::toResponse).toList();
                    }

                    @Transactional(readOnly = true)
                    public @@Name@@Response findById(Long id) {
                        return @@Name@@Mapper.toResponse(get(id));
                    }

                    public @@Name@@Response create(@@Name@@CreateRequest request) {
                        @@Name@@ entity = new @@Name@@();
                        @@Name@@Mapper.apply(request, entity);
                        @@createRel@@
                        return @@Name@@Mapper.toResponse(repository.save(entity));
                    }

                    public @@Name@@Response update(Long id, @@Name@@UpdateRequest request) {
                        @@Name@@ entity = get(id);
                        @@Name@@Mapper.apply(request, entity);
                        @@updateRel@@
                        return @@Name@@Mapper.toResponse(repository.save(entity));
                    }

                    public void delete(Long id) {
                        repository.delete(get(id));
                    }

                    private @@Name@@ get(Long id) {
                        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("@@Name@@", id));
                    }
                @@relMethod@@}
                """, Map.of("pkg", basePackage, "epkg", e.pkg(), "Name", e.name(), "imports", imports.toString(),
                "fields", fields.toString(), "params", params.toString(), "assigns", assigns.toString(),
                "createRel", hasRelations ? "applyRelations(entity, " + relationArgs + ");" : "// no relations",
                "updateRel", hasRelations ? "applyRelations(entity, " + relationArgs + ");" : "// no relations",
                "relMethod", hasRelations ? "\n    private void applyRelations(" + e.name() + " entity, " + relationParams + ") {\n"
                        + relations + "    }\n" : ""));
    }

    private String controller(EntityModel e) {
        return Tpl.render("""
                package @@pkg@@.@@epkg@@;

                import @@pkg@@.@@epkg@@.dto.@@Name@@CreateRequest;
                import @@pkg@@.@@epkg@@.dto.@@Name@@Response;
                import @@pkg@@.@@epkg@@.dto.@@Name@@UpdateRequest;
                import jakarta.validation.Valid;
                import org.springframework.http.HttpStatus;
                import org.springframework.web.bind.annotation.*;

                import java.util.List;

                /** REST API for @@label@@. */
                @RestController
                @RequestMapping("/api/@@path@@")
                public class @@Name@@Controller {

                    private final @@Name@@Service service;

                    public @@Name@@Controller(@@Name@@Service service) {
                        this.service = service;
                    }

                    @GetMapping
                    public List<@@Name@@Response> findAll() {
                        return service.findAll();
                    }

                    @GetMapping("/{id}")
                    public @@Name@@Response findById(@PathVariable Long id) {
                        return service.findById(id);
                    }

                    @PostMapping
                    @ResponseStatus(HttpStatus.CREATED)
                    public @@Name@@Response create(@Valid @RequestBody @@Name@@CreateRequest request) {
                        return service.create(request);
                    }

                    @PutMapping("/{id}")
                    public @@Name@@Response update(@PathVariable Long id, @Valid @RequestBody @@Name@@UpdateRequest request) {
                        return service.update(id, request);
                    }

                    @DeleteMapping("/{id}")
                    @ResponseStatus(HttpStatus.NO_CONTENT)
                    public void delete(@PathVariable Long id) {
                        service.delete(id);
                    }
                }
                """, Map.of("pkg", basePackage, "epkg", e.pkg(), "Name", e.name(), "path", e.path(),
                "label", javadoc(e.label())));
    }

    static String javadoc(String text) {
        return text == null ? "" : text.replace("*/", "* /").replace("@@", "@ @").replace("\n", " ");
    }

    static String xml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("@@", "@ @");
    }
}
