# Guide de démonstration (≈ 10 min)

1. `docker compose up --build -d`, ouvrir http://localhost:4200, se connecter en admin.
2. **Base documentaire** → « Importer les conventions par défaut » (3 documents indexés). Tester la recherche : « comment nommer les DTO ? ».
3. **Projets → Nouveau projet** → « Utiliser l'exemple RH » → « Enregistrer et lancer l'analyse ».
4. Onglet **Exigences** : montrer acteurs, FR, user stories, questions ouvertes, score de clarté. Modifier un point (nouvelle version), puis **Valider**.
5. **Architecture** : modules, ADR, diagramme Mermaid → Valider.
6. **Base de données** : ERD, dictionnaire, SQL → Valider. La génération du code, les tests et la revue s'enchaînent automatiquement (frise).
7. **Code** : explorateur (versions v1 = code, v2 = code + tests), manifest avec hash.
8. **Tests** : compilation backend, tests JUnit passés/échoués, couverture, build Angular, journaux.
9. **Revue** : décision, points conformes, problèmes classés, couverture des exigences, suggestions.
10. **Export** : télécharger le ZIP, `docker compose up --build` dans le dossier extrait → application RH sur http://localhost:8081.
11. Vue d'ensemble : historique des agents (durée, modèle, version de prompt, tokens) ; Administration : statistiques LLM.
