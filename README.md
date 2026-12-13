# AI Software Factory

Plateforme web qui transforme une **description métier en langage naturel** en un **projet Spring Boot + Angular + PostgreSQL** généré, compilé, testé dans un environnement isolé, revu et exportable — via un processus guidé, traçable et validé par un humain à chaque étape importante.

> PFE Sofrecom Tunisie — Sujet 22 « Développement d'une AI Software Factory basée sur des agents IA ».

## Fonctionnalités

| Module | Contenu |
|---|---|
| A. Authentification | Inscription/connexion JWT (access + refresh), BCrypt, verrouillage après 5 échecs, profil, administration des comptes |
| B. Projets | CRUD, recherche/filtre/pagination, statuts, archivage, historique (audit) |
| C. Exigences | Requirements Agent : JSON validé par schéma, score de clarté, questions ouvertes, édition, versions, validation |
| D. Architecture | Architecture Agent : modules, couches, ADR, diagrammes Mermaid (composants + déploiement) |
| E. Données | Database Agent : entités/relations validées de façon déterministe, SQL Flyway, ERD Mermaid, dictionnaire |
| F/G. Code | Code Generation Agent : plan de génération validé puis gabarits déterministes Spring Boot (entité, DTO, mapper, repository, service, controller, OpenAPI) et Angular 19 |
| H. Tests | Testing Agent : tests JUnit 5/Mockito/MockMvc + intégration H2, specs Angular ; exécution dans des conteneurs éphémères sans réseau |
| I. Revue | Review Agent : décision calculée sur compilation, tests, contrats front/back, couverture des exigences, analyse statique (le LLM ne fait que résumer) |
| J. Correction | Boucle bornée (2 tentatives), un fichier à la fois, garde-fous (pas de suppression de tests, pas de pom/config), retour arrière si régression |
| K. Export | ZIP : backend, frontend, SQL, docs, diagrammes, rapports, docker-compose, README |
| RAG | Upload md/txt/pdf/docx, chunking (Python), embeddings Gemini → pgvector, recherche filtrée par droits, évaluation Precision@K / Recall@K / MRR |

## Architecture

```mermaid
flowchart LR
    U[Navigateur] --> FE[Angular 19 - nginx :4200]
    FE -->|REST /api| BE[Spring Boot 3.4 / Java 21 :8080]
    BE --> ORC[Agent Orchestrator]
    ORC --> A1[Requirements] & A2[Architecture] & A3[Database] & A4[Code Generation] & A5[Testing] & A6[Review] & A7[Correction]
    BE -->|Spring AI| LLM[(Google Gemini)]
    BE --> PG[(PostgreSQL 16 + pgvector)]
    BE -->|REST interne| PY[FastAPI ai-service :8000]
    BE -->|REST interne| RUN[Runner :8100]
    RUN -->|Docker API| SB[[Conteneurs éphémères<br/>sans réseau, non-root]]
```

| Dossier | Rôle |
|---|---|
| `backend/` | API Spring Boot : sécurité, projets, workflow, agents, LLM, RAG, artefacts, export |
| `frontend/` | Interface Angular (standalone components) |
| `ai-service/` | FastAPI : extraction/chunking de documents, analyse statique du code, métriques RAG |
| `runner/` | Service isolé qui exécute le code généré dans des sandboxes Docker |
| `infrastructure/runner-images/` | Images sandbox Java/Node avec dépendances pré-téléchargées (exécution hors ligne) |
| `documentation/` | Architecture, API, prompts, guide de démonstration, limites |

## Démarrage (Windows / Docker Desktop)

1. Copier `.env.example` en `.env` et renseigner `GEMINI_API_KEY` (clé gratuite : https://aistudio.google.com/apikey).
   Sans clé, mettre `LLM_PROVIDER=mock` : la plateforme fonctionne alors hors ligne avec un fournisseur déterministe.
2. Lancer :
   ```bat
   scripts\start.cmd
   ```
   ou `docker compose up --build -d` (le premier build télécharge les dépendances : 10-20 min).
3. Ouvrir http://localhost:4200 — compte administrateur : `admin@aifactory.local` / `Admin@12345` (modifiable dans `.env`).
4. Swagger : http://localhost:8080/swagger-ui.html

Services : `postgres` (port hôte 5433), `ai-service`, `runner`, `backend` (8080), `frontend` (4200). Les services `runner-java-image` et `runner-node-image` construisent les images sandbox puis s'arrêtent : c'est normal.

## Variables d'environnement

| Variable | Défaut | Rôle |
|---|---|---|
| `LLM_PROVIDER` | `mock` | `gemini` ou `mock` |
| `GEMINI_API_KEY` | — | Clé Google AI Studio |
| `LLM_CHAT_MODEL` | `gemini-3.5-flash-lite` | Modèle de génération |
| `LLM_EMBEDDING_MODEL` | `gemini-embedding-001` | Modèle d'embeddings (768 dimensions) |
| `JWT_SECRET` | valeur de dev | ≥ 32 caractères, à changer |
| `INTERNAL_TOKEN` | valeur de dev | Secret partagé backend ↔ services internes |
| `DB_PASSWORD` | `aifactory` | Mot de passe PostgreSQL |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | voir `.env.example` | Premier administrateur |

## Tests

```bash
cd backend && mvn test                 # unitaires + scénario de bout en bout (fournisseur mock, H2)
cd frontend && npm install && npx ng test --watch=false --browsers=ChromeHeadless
cd ai-service && pip install -r requirements.txt && python -m pytest -q tests
cd runner && pip install -r requirements.txt && python -m pytest -q tests
```

## Parcours de démonstration

Voir [`documentation/demo-guide.md`](documentation/demo-guide.md) : projet « Gestion RH » (employés, départements, congés) de la description jusqu'au ZIP.

## Documentation

- [Architecture et choix techniques](documentation/architecture.md)
- [Contrat API](documentation/api.md)
- [Agents et prompts versionnés](documentation/agents-and-prompts.md)
- [Sécurité](documentation/security.md)
- [Limites connues et décisions à confirmer](documentation/limits.md)

## Déploiement sur un serveur (lien public)

Sur un serveur Ubuntu neuf (2 vCPU / 4 Go RAM minimum, ports 80 et 443 ouverts) :

```bash
curl -fsSL https://raw.githubusercontent.com/AzizHichrii/ai-software-factory/main/deploy/install-vps.sh | sudo bash
```

Le script installe Docker, clone le dépôt, génère les secrets, demande la clé Gemini et le mot de passe admin, puis démarre la plateforme en HTTPS sur `https://<ip>.sslip.io`. Seuls les ports 80/443 sont exposés. Les testeurs créent leur compte via « Créer un compte ».

## Tester gratuitement avec GitHub Codespaces

1. (Optionnel) GitHub > Settings > Codespaces > Secrets : ajouter `GEMINI_API_KEY` (et `AIF_ADMIN_PASSWORD`) pour ce dépôt. Sans clé, la plateforme démarre en mode `mock`.
2. Sur le dépôt : **Code > Codespaces > Create codespace on main**.
3. Attendre la fin du démarrage (10-20 min la première fois) : le terminal affiche le lien public et le compte admin.
4. Partager le lien `https://<codespace>-4200.app.github.dev` ; les testeurs créent leur compte.

Le lien fonctionne tant que le Codespace est allumé (quota gratuit : 120 heures-cœur/mois).
