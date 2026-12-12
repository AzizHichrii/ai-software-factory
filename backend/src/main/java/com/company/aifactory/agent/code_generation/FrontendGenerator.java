package com.company.aifactory.agent.code_generation;

import com.company.aifactory.agent.database.DatabaseSpecification.Field;
import com.company.aifactory.agent.database.DatabaseSpecification.FieldType;
import com.company.aifactory.agent.database.DatabaseSpecification.Relation;
import com.company.aifactory.agent.database.Naming;
import com.company.aifactory.artifact.Artifact;
import com.company.aifactory.artifact.GeneratedFile;

import java.util.*;

/** Deterministic Angular 19 (standalone components) generator aligned on the generated REST contracts. */
final class FrontendGenerator {

    static final String PRODUCER = "CODE_GENERATION";

    /** Must stay identical to infrastructure/runner-images/node/package.json (dependencies are pre-installed there). */
    static final String PACKAGE_JSON_DEPENDENCIES = """
              "dependencies": {
                "@angular/common": "^19.2.0",
                "@angular/compiler": "^19.2.0",
                "@angular/core": "^19.2.0",
                "@angular/forms": "^19.2.0",
                "@angular/platform-browser": "^19.2.0",
                "@angular/router": "^19.2.0",
                "rxjs": "~7.8.0",
                "tslib": "^2.8.0",
                "zone.js": "~0.15.0"
              },
              "devDependencies": {
                "@angular/build": "^19.2.0",
                "@angular/cli": "^19.2.0",
                "@angular/compiler-cli": "^19.2.0",
                "@types/jasmine": "~5.1.0",
                "jasmine-core": "~5.6.0",
                "karma": "~6.4.0",
                "karma-chrome-launcher": "~3.2.0",
                "karma-coverage": "~2.2.0",
                "karma-jasmine": "~5.1.0",
                "karma-jasmine-html-reporter": "~2.1.0",
                "typescript": "~5.7.2"
              }
            """;

    private final Map<String, EntityModel> byName = new LinkedHashMap<>();

    List<GeneratedFile> generate(String appName, String title, List<EntityModel> entities) {
        entities.forEach(e -> byName.put(e.name(), e));
        List<GeneratedFile> files = new ArrayList<>();
        files.add(config("frontend/package.json", packageJson(appName)));
        files.add(config("frontend/angular.json", angularJson(appName)));
        files.add(config("frontend/tsconfig.json", TSCONFIG));
        files.add(config("frontend/tsconfig.app.json", TSCONFIG_APP));
        files.add(config("frontend/tsconfig.spec.json", TSCONFIG_SPEC));
        files.add(config("frontend/Dockerfile", DOCKERFILE));
        files.add(config("frontend/nginx.conf", NGINX));
        files.add(source("frontend/src/main.ts", MAIN));
        files.add(source("frontend/src/index.html", index(title)));
        files.add(source("frontend/src/styles.css", STYLES));
        files.add(source("frontend/src/environments/environment.ts",
                "export const environment = {\n  production: true,\n  apiUrl: '/api'\n};\n"));
        files.add(source("frontend/src/environments/environment.development.ts",
                "export const environment = {\n  production: false,\n  apiUrl: 'http://localhost:8080/api'\n};\n"));
        files.add(source("frontend/src/app/app.config.ts", APP_CONFIG));
        files.add(source("frontend/src/app/app.routes.ts", routes(entities)));
        files.add(source("frontend/src/app/app.component.ts", appComponent(title, entities)));
        files.add(source("frontend/src/app/core/api-error.ts", API_ERROR));
        for (EntityModel e : entities) {
            String dir = "frontend/src/app/features/" + e.fileBase() + "/";
            files.add(source(dir + e.fileBase() + ".model.ts", model(e)));
            files.add(source(dir + e.fileBase() + ".service.ts", service(e)));
            files.add(source(dir + e.fileBase() + "-list.component.ts", list(e)));
            files.add(source(dir + e.fileBase() + "-detail.component.ts", detail(e)));
            files.add(source(dir + e.fileBase() + "-form.component.ts", form(e)));
            files.add(new GeneratedFile(dir + e.fileBase() + ".service.spec.ts", serviceSpec(e), Artifact.Type.TEST, "TESTING"));
        }
        return files;
    }

    private GeneratedFile source(String path, String content) {
        return new GeneratedFile(path, content, Artifact.Type.SOURCE, PRODUCER);
    }

    private GeneratedFile config(String path, String content) {
        return new GeneratedFile(path, content, Artifact.Type.CONFIG, PRODUCER);
    }

    // ---------------------------------------------------------------- static project files

    static String packageJson(String appName) {
        return "{\n  \"name\": \"" + appName + "\",\n  \"version\": \"1.0.0\",\n  \"private\": true,\n"
                + "  \"scripts\": {\n    \"start\": \"ng serve\",\n    \"build\": \"ng build\",\n    \"test\": \"ng test\"\n  },\n"
                + PACKAGE_JSON_DEPENDENCIES + "}\n";
    }

    static String angularJson(String appName) {
        return Tpl.render("""
                {
                  "$schema": "./node_modules/@angular/cli/lib/config/schema.json",
                  "version": 1,
                  "newProjectRoot": "projects",
                  "cli": { "analytics": false },
                  "projects": {
                    "@@app@@": {
                      "projectType": "application",
                      "root": "",
                      "sourceRoot": "src",
                      "prefix": "app",
                      "architect": {
                        "build": {
                          "builder": "@angular/build:application",
                          "options": {
                            "outputPath": "dist/@@app@@",
                            "index": "src/index.html",
                            "browser": "src/main.ts",
                            "polyfills": ["zone.js"],
                            "tsConfig": "tsconfig.app.json",
                            "styles": ["src/styles.css"]
                          },
                          "configurations": {
                            "production": {
                              "budgets": [
                                { "type": "initial", "maximumWarning": "1mb", "maximumError": "2mb" }
                              ],
                              "outputHashing": "all"
                            },
                            "development": {
                              "optimization": false,
                              "extractLicenses": false,
                              "sourceMap": true,
                              "fileReplacements": [
                                { "replace": "src/environments/environment.ts", "with": "src/environments/environment.development.ts" }
                              ]
                            }
                          },
                          "defaultConfiguration": "production"
                        },
                        "serve": {
                          "builder": "@angular/build:dev-server",
                          "configurations": {
                            "production": { "buildTarget": "@@app@@:build:production" },
                            "development": { "buildTarget": "@@app@@:build:development" }
                          },
                          "defaultConfiguration": "development"
                        },
                        "test": {
                          "builder": "@angular/build:karma",
                          "options": {
                            "polyfills": ["zone.js", "zone.js/testing"],
                            "tsConfig": "tsconfig.spec.json",
                            "styles": ["src/styles.css"]
                          }
                        }
                      }
                    }
                  }
                }
                """, Map.of("app", appName));
    }

    static final String TSCONFIG = """
            {
              "compileOnSave": false,
              "compilerOptions": {
                "outDir": "./dist/out-tsc",
                "strict": true,
                "noImplicitOverride": true,
                "noPropertyAccessFromIndexSignature": true,
                "noImplicitReturns": true,
                "noFallthroughCasesInSwitch": true,
                "skipLibCheck": true,
                "isolatedModules": true,
                "esModuleInterop": true,
                "experimentalDecorators": true,
                "moduleResolution": "bundler",
                "importHelpers": true,
                "target": "ES2022",
                "module": "ES2022"
              },
              "angularCompilerOptions": {
                "enableI18nLegacyMessageIdFormat": false,
                "strictInjectionParameters": true,
                "strictInputAccessModifiers": true,
                "strictTemplates": true
              }
            }
            """;

    static final String TSCONFIG_APP = """
            {
              "extends": "./tsconfig.json",
              "compilerOptions": { "outDir": "./out-tsc/app", "types": [] },
              "files": ["src/main.ts"],
              "include": ["src/**/*.d.ts"]
            }
            """;

    static final String TSCONFIG_SPEC = """
            {
              "extends": "./tsconfig.json",
              "compilerOptions": { "outDir": "./out-tsc/spec", "types": ["jasmine"] },
              "include": ["src/**/*.spec.ts", "src/**/*.d.ts"]
            }
            """;

    static final String DOCKERFILE = """
            FROM node:22-alpine AS build
            WORKDIR /app
            COPY package.json ./
            RUN npm install --no-audit --no-fund
            COPY . .
            RUN npx ng build

            FROM nginx:1.27-alpine
            COPY nginx.conf /etc/nginx/conf.d/default.conf
            COPY --from=build /app/dist/*/browser /usr/share/nginx/html
            EXPOSE 80
            """;

    static final String NGINX = """
            server {
              listen 80;
              root /usr/share/nginx/html;
              index index.html;
              location /api/ {
                proxy_pass http://backend:8080;
                proxy_set_header Host $host;
              }
              location / {
                try_files $uri $uri/ /index.html;
              }
            }
            """;

    static final String MAIN = """
            import { bootstrapApplication } from '@angular/platform-browser';
            import { AppComponent } from './app/app.component';
            import { appConfig } from './app/app.config';

            bootstrapApplication(AppComponent, appConfig).catch((err) => console.error(err));
            """;

    static String index(String title) {
        return "<!doctype html>\n<html lang=\"fr\">\n<head>\n  <meta charset=\"utf-8\">\n  <title>" + html(title)
                + "</title>\n  <base href=\"/\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                + "</head>\n<body>\n  <app-root></app-root>\n</body>\n</html>\n";
    }

    static final String STYLES = """
            * { box-sizing: border-box; }
            body { margin: 0; font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; color: #1f2933; background: #f5f7fa; }
            a { color: #2563eb; text-decoration: none; }
            .layout { display: flex; min-height: 100vh; }
            .sidebar { width: 220px; background: #1e293b; color: #fff; padding: 1rem; }
            .sidebar h1 { font-size: 1.1rem; margin: 0 0 1rem; }
            .sidebar a { display: block; color: #cbd5e1; padding: .45rem .6rem; border-radius: 6px; }
            .sidebar a.active, .sidebar a:hover { background: #334155; color: #fff; }
            main { flex: 1; padding: 1.5rem 2rem; overflow-x: auto; }
            .page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 1rem; }
            table { width: 100%; border-collapse: collapse; background: #fff; border-radius: 8px; overflow: hidden; }
            th, td { padding: .6rem .75rem; border-bottom: 1px solid #e5e7eb; text-align: left; font-size: .92rem; }
            th { background: #f1f5f9; }
            .btn { display: inline-block; background: #2563eb; color: #fff; border: 0; border-radius: 6px; padding: .5rem .9rem; cursor: pointer; }
            .btn.secondary { background: #64748b; }
            .btn.danger { background: #dc2626; }
            .btn:disabled { opacity: .6; cursor: not-allowed; }
            .card { background: #fff; border-radius: 8px; padding: 1.25rem; max-width: 720px; }
            .field { display: flex; flex-direction: column; margin-bottom: .9rem; }
            .field label { font-weight: 600; margin-bottom: .3rem; font-size: .9rem; }
            .field input, .field textarea, .field select { padding: .5rem; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; }
            .field.checkbox { flex-direction: row; align-items: center; gap: .5rem; }
            .error { color: #b91c1c; }
            .hint { color: #b91c1c; font-size: .8rem; margin-top: .2rem; }
            .actions { display: flex; gap: .5rem; }
            dl { display: grid; grid-template-columns: 200px 1fr; gap: .5rem 1rem; }
            dt { font-weight: 600; }
            @media (max-width: 768px) { .layout { flex-direction: column; } .sidebar { width: 100%; } main { padding: 1rem; } }
            """;

    static final String APP_CONFIG = """
            import { ApplicationConfig, provideZoneChangeDetection } from '@angular/core';
            import { provideHttpClient } from '@angular/common/http';
            import { provideRouter } from '@angular/router';
            import { routes } from './app.routes';

            export const appConfig: ApplicationConfig = {
              providers: [provideZoneChangeDetection({ eventCoalescing: true }), provideRouter(routes), provideHttpClient()]
            };
            """;

    static final String API_ERROR = """
            import { HttpErrorResponse } from '@angular/common/http';

            /** Turns an API error (see GlobalExceptionHandler on the backend) into a readable message. */
            export function apiErrorMessage(error: unknown): string {
              if (error instanceof HttpErrorResponse) {
                if (error.status === 0) {
                  return 'The server cannot be reached.';
                }
                const body = error.error as { message?: string; fieldErrors?: Record<string, string> } | null;
                if (body?.fieldErrors) {
                  return Object.entries(body.fieldErrors).map(([field, message]) => field + ': ' + message).join(', ');
                }
                return body?.message ?? 'Error ' + error.status;
              }
              return 'Unexpected error';
            }
            """;

    // ---------------------------------------------------------------- generated per project

    private String routes(List<EntityModel> entities) {
        StringBuilder imports = new StringBuilder("import { Routes } from '@angular/router';\n");
        StringBuilder routes = new StringBuilder();
        for (EntityModel e : entities) {
            String base = "./features/" + e.fileBase() + "/" + e.fileBase();
            imports.append("import { ").append(e.name()).append("ListComponent } from '").append(base).append("-list.component';\n")
                    .append("import { ").append(e.name()).append("DetailComponent } from '").append(base).append("-detail.component';\n")
                    .append("import { ").append(e.name()).append("FormComponent } from '").append(base).append("-form.component';\n");
            routes.append("  { path: '").append(e.path()).append("', component: ").append(e.name()).append("ListComponent },\n")
                    .append("  { path: '").append(e.path()).append("/new', component: ").append(e.name()).append("FormComponent },\n")
                    .append("  { path: '").append(e.path()).append("/:id', component: ").append(e.name()).append("DetailComponent },\n")
                    .append("  { path: '").append(e.path()).append("/:id/edit', component: ").append(e.name()).append("FormComponent },\n");
        }
        routes.append("  { path: '', pathMatch: 'full', redirectTo: '").append(entities.get(0).path()).append("' },\n")
                .append("  { path: '**', redirectTo: '' }\n");
        return imports + "\nexport const routes: Routes = [\n" + routes + "];\n";
    }

    private String appComponent(String title, List<EntityModel> entities) {
        StringBuilder links = new StringBuilder();
        for (EntityModel e : entities) {
            links.append("      <a routerLink=\"/").append(e.path()).append("\" routerLinkActive=\"active\">")
                    .append(html(Naming.plural(e.name()))).append("</a>\n");
        }
        return "import { Component } from '@angular/core';\nimport { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';\n\n"
                + "@Component({\n  selector: 'app-root',\n  standalone: true,\n  imports: [RouterOutlet, RouterLink, RouterLinkActive],\n"
                + "  template: `\n  <div class=\"layout\">\n    <nav class=\"sidebar\">\n      <h1>" + html(title) + "</h1>\n"
                + links + "    </nav>\n    <main><router-outlet /></main>\n  </div>\n  `\n})\nexport class AppComponent {}\n";
    }

    private String model(EntityModel e) {
        StringBuilder entity = new StringBuilder("export interface " + e.name() + " {\n  id: number;\n");
        StringBuilder payload = new StringBuilder("export interface " + e.name() + "Payload {\n");
        for (Field f : e.fields()) {
            String ts = EntityModel.tsType(e, f);
            entity.append("  ").append(f.name()).append(": ").append(ts).append(f.required() ? "" : " | null").append(";\n");
            payload.append("  ").append(f.name()).append(": ").append(ts).append(f.required() ? "" : " | null").append(";\n");
        }
        for (Relation r : e.relations()) {
            entity.append("  ").append(r.fieldName()).append("Id: number").append(r.required() ? "" : " | null").append(";\n");
            payload.append("  ").append(r.fieldName()).append("Id: number").append(r.required() ? "" : " | null").append(";\n");
        }
        entity.append("  createdAt: string;\n  updatedAt: string;\n}\n");
        payload.append("}\n");
        return "/** " + BackendGenerator.javadoc(e.label()) + " (mirrors " + e.name() + "Response on the backend). */\n"
                + entity + "\n/** Body of POST/PUT (mirrors " + e.name() + "CreateRequest / UpdateRequest). */\n" + payload;
    }

    private String service(EntityModel e) {
        return Tpl.render("""
                import { HttpClient } from '@angular/common/http';
                import { Injectable, inject } from '@angular/core';
                import { Observable } from 'rxjs';
                import { environment } from '../../../environments/environment';
                import { @@Name@@, @@Name@@Payload } from './@@file@@.model';

                @Injectable({ providedIn: 'root' })
                export class @@Name@@Service {
                  private readonly http = inject(HttpClient);
                  private readonly baseUrl = `${environment.apiUrl}/@@path@@`;

                  findAll(): Observable<@@Name@@[]> {
                    return this.http.get<@@Name@@[]>(this.baseUrl);
                  }

                  findById(id: number): Observable<@@Name@@> {
                    return this.http.get<@@Name@@>(`${this.baseUrl}/${id}`);
                  }

                  create(payload: @@Name@@Payload): Observable<@@Name@@> {
                    return this.http.post<@@Name@@>(this.baseUrl, payload);
                  }

                  update(id: number, payload: @@Name@@Payload): Observable<@@Name@@> {
                    return this.http.put<@@Name@@>(`${this.baseUrl}/${id}`, payload);
                  }

                  delete(id: number): Observable<void> {
                    return this.http.delete<void>(`${this.baseUrl}/${id}`);
                  }
                }
                """, Map.of("Name", e.name(), "file", e.fileBase(), "path", e.path()));
    }

    private List<Field> columns(EntityModel e) {
        return e.fields().stream().filter(f -> f.type() != FieldType.TEXT).limit(5).toList();
    }

    private String list(EntityModel e) {
        StringBuilder head = new StringBuilder();
        StringBuilder cells = new StringBuilder();
        for (Field f : columns(e)) {
            head.append("<th>").append(html(label(f.name()))).append("</th>");
            cells.append("<td>").append(display("item", f)).append("</td>");
        }
        return Tpl.render("""
                import { Component, OnInit, inject } from '@angular/core';
                import { RouterLink } from '@angular/router';
                import { apiErrorMessage } from '../../core/api-error';
                import { @@Name@@ } from './@@file@@.model';
                import { @@Name@@Service } from './@@file@@.service';

                @Component({
                  selector: 'app-@@file@@-list',
                  standalone: true,
                  imports: [RouterLink],
                  template: `
                    <div class="page-header">
                      <h2>@@title@@</h2>
                      <a class="btn" routerLink="/@@path@@/new">+ New</a>
                    </div>
                    @if (loading) {
                      <p>Loading…</p>
                    }
                    @if (error) {
                      <p class="error">{{ error }}</p>
                    }
                    @if (!loading && !error && items.length === 0) {
                      <p>No record yet.</p>
                    }
                    @if (items.length > 0) {
                      <table>
                        <thead><tr><th>ID</th>@@head@@<th></th></tr></thead>
                        <tbody>
                          @for (item of items; track item.id) {
                            <tr>
                              <td>{{ item.id }}</td>@@cells@@
                              <td class="actions">
                                <a [routerLink]="['/@@path@@', item.id]">View</a>
                                <a [routerLink]="['/@@path@@', item.id, 'edit']">Edit</a>
                                <button class="btn danger" type="button" (click)="remove(item)">Delete</button>
                              </td>
                            </tr>
                          }
                        </tbody>
                      </table>
                    }
                  `
                })
                export class @@Name@@ListComponent implements OnInit {
                  private readonly service = inject(@@Name@@Service);
                  items: @@Name@@[] = [];
                  loading = true;
                  error: string | null = null;

                  ngOnInit(): void {
                    this.load();
                  }

                  load(): void {
                    this.loading = true;
                    this.service.findAll().subscribe({
                      next: (data) => {
                        this.items = data;
                        this.loading = false;
                      },
                      error: (err: unknown) => {
                        this.error = apiErrorMessage(err);
                        this.loading = false;
                      }
                    });
                  }

                  remove(item: @@Name@@): void {
                    if (!confirm('Delete record #' + item.id + '?')) {
                      return;
                    }
                    this.service.delete(item.id).subscribe({
                      next: () => this.load(),
                      error: (err: unknown) => (this.error = apiErrorMessage(err))
                    });
                  }
                }
                """, Map.of("Name", e.name(), "file", e.fileBase(), "path", e.path(), "title", html(Naming.plural(e.name())),
                "head", head.toString(), "cells", cells.toString()));
    }

    private String detail(EntityModel e) {
        StringBuilder rows = new StringBuilder();
        for (Field f : e.fields()) {
            rows.append("          <dt>").append(html(label(f.name()))).append("</dt><dd>").append(display("item", f)).append("</dd>\n");
        }
        for (Relation r : e.relations()) {
            EntityModel target = byName.get(r.target());
            rows.append("          <dt>").append(html(label(r.fieldName()))).append("</dt><dd>@if (item.")
                    .append(r.fieldName()).append("Id) {<a [routerLink]=\"['/").append(target.path()).append("', item.")
                    .append(r.fieldName()).append("Id]\">#{{ item.").append(r.fieldName()).append("Id }}</a>} @else {—}</dd>\n");
        }
        rows.append("          <dt>Created</dt><dd>{{ item.createdAt }}</dd>\n          <dt>Updated</dt><dd>{{ item.updatedAt }}</dd>\n");
        return Tpl.render("""
                import { Component, OnInit, inject } from '@angular/core';
                import { ActivatedRoute, RouterLink } from '@angular/router';
                import { apiErrorMessage } from '../../core/api-error';
                import { @@Name@@ } from './@@file@@.model';
                import { @@Name@@Service } from './@@file@@.service';

                @Component({
                  selector: 'app-@@file@@-detail',
                  standalone: true,
                  imports: [RouterLink],
                  template: `
                    <div class="page-header">
                      <h2>@@Name@@ details</h2>
                      <a routerLink="/@@path@@">Back to list</a>
                    </div>
                    @if (error) {
                      <p class="error">{{ error }}</p>
                    }
                    @if (item; as item) {
                      <div class="card">
                        <dl>
                          <dt>ID</dt><dd>{{ item.id }}</dd>
                @@rows@@        </dl>
                        <a class="btn" [routerLink]="['/@@path@@', item.id, 'edit']">Edit</a>
                      </div>
                    } @else if (!error) {
                      <p>Loading…</p>
                    }
                  `
                })
                export class @@Name@@DetailComponent implements OnInit {
                  private readonly service = inject(@@Name@@Service);
                  private readonly route = inject(ActivatedRoute);
                  item: @@Name@@ | null = null;
                  error: string | null = null;

                  ngOnInit(): void {
                    const id = Number(this.route.snapshot.paramMap.get('id'));
                    this.service.findById(id).subscribe({
                      next: (data) => (this.item = data),
                      error: (err: unknown) => (this.error = apiErrorMessage(err))
                    });
                  }
                }
                """, Map.of("Name", e.name(), "file", e.fileBase(), "path", e.path(), "rows", rows.toString()));
    }

    private String form(EntityModel e) {
        StringBuilder controls = new StringBuilder();
        StringBuilder inputs = new StringBuilder();
        StringBuilder imports = new StringBuilder();
        StringBuilder optionFields = new StringBuilder();
        StringBuilder optionLoads = new StringBuilder();
        StringBuilder injections = new StringBuilder();
        Set<String> importedTargets = new HashSet<>();
        for (Field f : e.fields()) {
            List<String> validators = new ArrayList<>();
            if (f.required() && f.type() != FieldType.BOOLEAN) validators.add("Validators.required");
            if (f.type() == FieldType.STRING) validators.add("Validators.maxLength(" + (f.maxLength() == null ? 255 : f.maxLength()) + ")");
            if (f.type() == FieldType.TEXT) validators.add("Validators.maxLength(10000)");
            if (f.type() == FieldType.STRING && f.name().toLowerCase(Locale.ROOT).contains("email")) validators.add("Validators.email");
            String tsType = switch (f.type()) {
                case STRING, TEXT, DATE, DATETIME, ENUM -> "string";
                case INTEGER, LONG, DECIMAL -> "number";
                case BOOLEAN -> "boolean";
            };
            String initial = f.type() == FieldType.BOOLEAN ? "false" : "null";
            controls.append("    ").append(f.name()).append(": new FormControl<").append(tsType).append(" | null>(")
                    .append(initial).append(", [").append(String.join(", ", validators)).append("]),\n");
            inputs.append(input(e, f));
        }
        for (Relation r : e.relations()) {
            EntityModel target = byName.get(r.target());
            String optionsVar = r.fieldName() + "Options";
            controls.append("    ").append(r.fieldName()).append("Id: new FormControl<number | null>(null, [")
                    .append(r.required() ? "Validators.required" : "").append("]),\n");
            if (!target.name().equals(e.name()) && importedTargets.add(target.name())) {
                String rel = "../" + target.fileBase() + "/" + target.fileBase();
                imports.append("import { ").append(target.name()).append(" } from '").append(rel).append(".model';\n")
                        .append("import { ").append(target.name()).append("Service } from '").append(rel).append(".service';\n");
                injections.append("  private readonly ").append(Naming.camel(target.name())).append("Service = inject(")
                        .append(target.name()).append("Service);\n");
            }
            optionFields.append("  ").append(optionsVar).append(": ").append(target.name()).append("[] = [];\n");
            String serviceVar = target.name().equals(e.name()) ? "this.service" : "this." + Naming.camel(target.name()) + "Service";
            optionLoads.append("    ").append(serviceVar).append(".findAll().subscribe({ next: (data) => (this.")
                    .append(optionsVar).append(" = data) });\n");
            String optionLabel = target.fields().stream().filter(f -> f.type() == FieldType.STRING).findFirst()
                    .map(f -> "{{ option." + f.name() + " }} (#{{ option.id }})").orElse("#{{ option.id }}");
            inputs.append("          <div class=\"field\">\n            <label for=\"").append(r.fieldName()).append("Id\">")
                    .append(html(label(r.fieldName()))).append(r.required() ? " *" : "").append("</label>\n")
                    .append("            <select id=\"").append(r.fieldName()).append("Id\" formControlName=\"").append(r.fieldName())
                    .append("Id\">\n              <option [ngValue]=\"null\">—</option>\n              @for (option of ")
                    .append(optionsVar).append("; track option.id) {\n                <option [ngValue]=\"option.id\">")
                    .append(optionLabel).append("</option>\n              }\n            </select>\n          </div>\n");
        }
        return Tpl.render("""
                import { Component, OnInit, inject } from '@angular/core';
                import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
                import { ActivatedRoute, Router, RouterLink } from '@angular/router';
                import { apiErrorMessage } from '../../core/api-error';
                import { @@Name@@, @@Name@@Payload } from './@@file@@.model';
                import { @@Name@@Service } from './@@file@@.service';
                @@imports@@
                @Component({
                  selector: 'app-@@file@@-form',
                  standalone: true,
                  imports: [ReactiveFormsModule, RouterLink],
                  template: `
                    <div class="page-header">
                      <h2>{{ id ? 'Edit' : 'New' }} @@Name@@</h2>
                      <a routerLink="/@@path@@">Back to list</a>
                    </div>
                    <form class="card" [formGroup]="form" (ngSubmit)="save()">
                @@inputs@@      @if (error) {
                        <p class="error">{{ error }}</p>
                      }
                      <div class="actions">
                        <button class="btn" type="submit" [disabled]="form.invalid || saving">{{ saving ? 'Saving…' : 'Save' }}</button>
                        <a class="btn secondary" routerLink="/@@path@@">Cancel</a>
                      </div>
                    </form>
                  `
                })
                export class @@Name@@FormComponent implements OnInit {
                  private readonly service = inject(@@Name@@Service);
                  private readonly route = inject(ActivatedRoute);
                  private readonly router = inject(Router);
                @@injections@@
                  id: number | null = null;
                  saving = false;
                  error: string | null = null;
                @@optionFields@@
                  readonly form = new FormGroup({
                @@controls@@  });

                  ngOnInit(): void {
                    const param = this.route.snapshot.paramMap.get('id');
                @@optionLoads@@    if (param) {
                      this.id = Number(param);
                      this.service.findById(this.id).subscribe({
                        next: (item: @@Name@@) => this.form.patchValue(item),
                        error: (err: unknown) => (this.error = apiErrorMessage(err))
                      });
                    }
                  }

                  save(): void {
                    if (this.form.invalid) {
                      this.form.markAllAsTouched();
                      return;
                    }
                    this.saving = true;
                    this.error = null;
                    const payload = this.form.getRawValue() as unknown as @@Name@@Payload;
                    const request = this.id ? this.service.update(this.id, payload) : this.service.create(payload);
                    request.subscribe({
                      next: (saved) => this.router.navigate(['/@@path@@', saved.id]),
                      error: (err: unknown) => {
                        this.error = apiErrorMessage(err);
                        this.saving = false;
                      }
                    });
                  }
                }
                """, Map.of("Name", e.name(), "file", e.fileBase(), "path", e.path(), "imports", imports.toString(),
                "inputs", inputs.toString(), "injections", injections.toString(), "optionFields", optionFields.toString(),
                "controls", controls.toString(), "optionLoads", optionLoads.toString()));
    }

    private String input(EntityModel e, Field f) {
        String id = f.name();
        String lbl = html(label(f.name())) + (f.required() ? " *" : "");
        String control = switch (f.type()) {
            case TEXT -> "<textarea id=\"" + id + "\" formControlName=\"" + id + "\" rows=\"4\"></textarea>";
            case INTEGER, LONG -> "<input id=\"" + id + "\" type=\"number\" step=\"1\" formControlName=\"" + id + "\">";
            case DECIMAL -> "<input id=\"" + id + "\" type=\"number\" step=\"0.01\" formControlName=\"" + id + "\">";
            case DATE -> "<input id=\"" + id + "\" type=\"date\" formControlName=\"" + id + "\">";
            case DATETIME -> "<input id=\"" + id + "\" type=\"datetime-local\" formControlName=\"" + id + "\">";
            case BOOLEAN -> "<input id=\"" + id + "\" type=\"checkbox\" formControlName=\"" + id + "\">";
            case ENUM -> {
                StringBuilder s = new StringBuilder("<select id=\"" + id + "\" formControlName=\"" + id + "\">\n              <option [ngValue]=\"null\">—</option>\n");
                f.enumValues().forEach(v -> s.append("              <option value=\"").append(v).append("\">").append(v).append("</option>\n"));
                yield s.append("            </select>").toString();
            }
            case STRING -> "<input id=\"" + id + "\" type=\"" + (id.toLowerCase(Locale.ROOT).contains("email") ? "email" : "text")
                    + "\" formControlName=\"" + id + "\">";
        };
        String wrapperClass = f.type() == FieldType.BOOLEAN ? "field checkbox" : "field";
        String hint = f.required() && f.type() != FieldType.BOOLEAN
                ? "            @if (form.controls." + id + ".touched && form.controls." + id + ".invalid) {\n"
                + "              <span class=\"hint\">Invalid or missing value</span>\n            }\n"
                : "";
        return "          <div class=\"" + wrapperClass + "\">\n            <label for=\"" + id + "\">" + lbl + "</label>\n            "
                + control + "\n" + hint + "          </div>\n";
    }

    private String serviceSpec(EntityModel e) {
        return Tpl.render("""
                import { TestBed } from '@angular/core/testing';
                import { provideHttpClient } from '@angular/common/http';
                import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
                import { environment } from '../../../environments/environment';
                import { @@Name@@Service } from './@@file@@.service';

                describe('@@Name@@Service', () => {
                  let service: @@Name@@Service;
                  let http: HttpTestingController;
                  const baseUrl = `${environment.apiUrl}/@@path@@`;

                  beforeEach(() => {
                    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
                    service = TestBed.inject(@@Name@@Service);
                    http = TestBed.inject(HttpTestingController);
                  });

                  afterEach(() => http.verify());

                  it('loads the list with GET', () => {
                    service.findAll().subscribe((items) => expect(items.length).toBe(0));
                    const req = http.expectOne(baseUrl);
                    expect(req.request.method).toBe('GET');
                    req.flush([]);
                  });

                  it('deletes with DELETE /{id}', () => {
                    service.delete(7).subscribe();
                    const req = http.expectOne(baseUrl + '/7');
                    expect(req.request.method).toBe('DELETE');
                    req.flush(null);
                  });

                  it('propagates API errors', () => {
                    let status = 0;
                    service.findById(99).subscribe({ error: (err: { status: number }) => (status = err.status) });
                    http.expectOne(baseUrl + '/99').flush({ message: 'not found' }, { status: 404, statusText: 'Not Found' });
                    expect(status).toBe(404);
                  });
                });
                """, Map.of("Name", e.name(), "file", e.fileBase(), "path", e.path()));
    }

    private static String display(String var, Field f) {
        return switch (f.type()) {
            case BOOLEAN -> "{{ " + var + "." + f.name() + " ? 'Yes' : 'No' }}";
            default -> "{{ " + var + "." + f.name() + " }}";
        };
    }

    static String label(String camel) {
        String spaced = camel.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1).toLowerCase(Locale.ROOT);
    }

    static String html(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("`", "'")
                .replace("{", "(").replace("}", ")").replace("@", "(at)");
    }
}
