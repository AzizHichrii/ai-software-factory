# Limites connues

- La génération couvre le CRUD, les validations, les relations ManyToOne et les énumérations. Les workflows métier spécifiques (ex. validation d'un congé par le responsable) sont identifiés dans les exigences mais doivent être complétés manuellement — la revue le signale (« Business rules beyond CRUD »).
- L'application générée n'inclut pas d'authentification.
- La couverture des exigences par la revue repose sur une correspondance lexicale (indicateur, pas une preuve).
- Les tests Angular générés sont compilés (type-check) dans la sandbox ; leur exécution nécessite Chrome (`ng test`).
- La correction automatique ne modifie qu'un fichier Java par tentative (2 tentatives max).
- Embeddings : changer de modèle ou de dimension impose de réindexer (`aif.rag.dimensions` + migration).

# Décisions à confirmer avec l'encadrant (section 24 du cahier des charges)

| Point | Choix actuel |
|---|---|
| Fournisseur LLM / budget | Google Gemini (`gemini-3.5-flash-lite`), mode `mock` hors ligne |
| Modèle cloud ou local | Cloud ; l'interface `LlmClient` permet d'ajouter un client local (ex. Ollama) |
| Spring Boot / Spring AI | 3.4.5 / 1.0.0, Java 21 |
| Angular | 19.2 |
| Embeddings | `gemini-embedding-001`, 768 dimensions, pgvector HNSW cosine |
| Stockage des fichiers | Local (volume Docker `/data`) ; MinIO possible |
| Automatisation | Validation humaine obligatoire pour exigences, architecture, modèle de données |
| Commandes du runner | `mvn -o test` (Java), `ng build` + `tsc --noEmit` (Angular), sans réseau |
| Périmètre du code généré | CRUD + validations + tests ; voir limites |
