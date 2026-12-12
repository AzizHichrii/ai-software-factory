# Contrat API (résumé)

Documentation interactive complète : `http://localhost:8080/swagger-ui.html`. Toutes les routes `/api/**` (sauf auth) exigent `Authorization: Bearer <accessToken>`. Erreurs : `{timestamp, status, code, message, fieldErrors, correlationId}`.

| Méthode | Route | Rôle |
|---|---|---|
| POST | `/api/auth/register` · `/login` · `/refresh` | Comptes et jetons |
| GET | `/api/auth/me` | Profil courant |
| PUT / POST | `/api/users/me` · `/api/users/me/password` | Profil, mot de passe |
| GET | `/api/dashboard` | Indicateurs et activité |
| POST/GET/PUT/DELETE | `/api/projects[/{id}]` (`?q&status&page&size`) | Projets |
| POST | `/api/projects/{id}/archive` | Archiver |
| POST | `/api/projects/{id}/workflows` | Démarrer le workflow complet (202) |
| GET | `/api/workflows/{id}` · `/executions` | État et historique des agents |
| POST | `/api/workflows/{id}/cancel` · `/api/executions/{id}/retry` | Annuler, relancer |
| POST | `/api/projects/{id}/{requirements\|architecture\|database-design}/generate` | (Re)générer avec `{instructions}` |
| GET | `/api/projects/{id}/{requirements\|architecture\|database-design}` | Versions |
| GET/PUT | `/api/{requirements\|architectures\|database-designs}/{id}` | Lire, éditer (nouvelle version) |
| POST | `.../{id}/approve` · `.../{id}/reject` | Validation humaine `{comment}` |
| GET | `.../{id}/raw` · `.../{id}/approvals` | Sortie brute LLM, décisions |
| POST | `/api/projects/{id}/code/generate` · `/tests/run` · `/review` | Étapes techniques |
| GET | `/api/projects/{id}/artifacts?version=` · `/api/artifacts/{id}[/content]` | Fichiers générés |
| GET | `/api/projects/{id}/test-results` · `/api/test-results/{id}` | Résultats de tests |
| GET | `/api/projects/{id}/review-reports` · `/api/review-reports/{id}` | Rapports de revue |
| GET | `/api/projects/{id}/export?version=` | Archive ZIP |
| POST/GET/DELETE | `/api/knowledge/documents[/{id}]` · `/{id}/reindex` | Base documentaire |
| POST | `/api/knowledge/search` · `/evaluate` · `/seed` | Recherche, évaluation RAG, import des conventions |
| GET/PATCH | `/api/admin/users[/{id}]` · `/api/admin/stats` · `/api/admin/llm` | Administration |

Services internes (non exposés, en-tête `X-Internal-Token`) : `ai-service` `POST /internal/document-extraction`, `/internal/code-analysis`, `/internal/evaluation`, `GET /health` ; `runner` `POST /run`, `GET /health`.
