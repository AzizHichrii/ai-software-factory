# Sécurité

- **Comptes** : BCrypt (coût 12), JWT HS256 (access 60 min, refresh 7 j, type vérifié), verrouillage 15 min après 5 échecs, messages d'erreur neutres.
- **Autorisation** : rôles `USER`/`ADMIN` ; chaque ressource privée passe par `ProjectAccess` (un projet d'autrui renvoie 404).
- **Secrets** : uniquement via variables d'environnement ; `.env` ignoré par Git ; jamais dans les prompts ni les journaux.
- **Code généré** (non fiable) : jamais exécuté dans le backend. Le service `runner` crée pour chaque exécution un conteneur éphémère : réseau désactivé, utilisateur non-root, `cap_drop=ALL`, `no-new-privileges`, 2 CPU, 1,5–2 Go RAM, 512 pids, délai max, journaux tronqués, aucun montage de secret, suppression systématique. Les archives sont contrôlées (zip slip, taille, nombre de fichiers).
- **Chemins** : tout chemin généré est validé (pas d'absolu, de `..`, de `\`, de lettre de lecteur) avant écriture.
- **Prompts et RAG** : séparation instructions système / données utilisateur ; documents RAG filtrés par droits, marqués non fiables, lignes d'injection évidentes neutralisées, provenance conservée.
- **Corrections** : un seul fichier Java existant, pas de `pom.xml`/configuration, interdiction de supprimer/désactiver des tests, retour arrière si régression.
- **Revue** : la décision ne dépend jamais d'une affirmation du LLM.
- **Limite assumée** : le runner a besoin du socket Docker. Il est interne au réseau Compose (aucun port publié) et protégé par un jeton ; en production, utiliser un hôte d'exécution dédié ou un runtime type gVisor.
