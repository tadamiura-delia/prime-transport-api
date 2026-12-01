# Plan général : persister la configuration dans un backend Java

Ce plan a guidé tout le projet. Il est reconstitué ici, dans le dépôt, parce que la copie
d'origine (`~/.claude/plans/je-souhaite-mettre-en-snappy-ripple.md`) a été supprimée
par le nettoyage automatique de Claude Code.

| Étape | État |
| --- | --- |
| 1. Socle | faite |
| 2. Persistance | faite |
| 3. Keycloak | faite |
| 4. Admin | faite |
| 5. Front Angular | faite |
| 6. Recette | faite |

L'état réel du backend est décrit dans `docs/architecture.md`, qui fait foi en cas d'écart
avec ce plan (par exemple, le corps du `PUT` des distances est `{ distanceKm }`).

## Contexte

Aujourd'hui, la configuration vit uniquement en mémoire dans un service Angular à base de
signals (`configuration-store.ts`) : distances par lieu et semaine type. Elle est donc
perdue à chaque rechargement de la page. Les référentiels (lieux et transports) sont codés
en dur dans `travail-options.ts`.

Objectif, avec un but d'apprentissage du backend en Java :

- une API REST qui persiste la configuration **par utilisateur** ;
- une authentification Keycloak avec deux rôles :
  - `user` : gère sa propre configuration ;
  - `admin` : gère en plus les référentiels (lieux de travail, moyens de transport).

## Choix techniques

| Sujet | Choix |
| --- | --- |
| Langage / framework | Java 25 (LTS) + Spring Boot 4 |
| Build | Maven, via le wrapper `./mvnw` |
| Base de données | PostgreSQL 17 dans Docker ; migrations Flyway |
| Persistance | Spring Data JPA (Hibernate) |
| Sécurité | Spring Security OAuth2 Resource Server (JWT émis par Keycloak) |
| Identité | Keycloak 26 dans Docker, realm `prime-transport`, rôles de realm `admin` et `user` |
| Doc API | springdoc-openapi (Swagger UI) |
| Tests | JUnit 5, MockMvc, `spring-security-test`, Testcontainers (Postgres) |
| Front | `keycloak-angular` (ou `angular-auth-oidc-client`) en Authorization Code + PKCE |

## Organisation

- Dépôt séparé : `prime-transport-api`, à côté du front `tuto_angular_dsfr`.
- `docker-compose.yml` lance :
  - `postgres`, avec deux bases : `app` et `keycloak` (script d'init) ;
  - `keycloak`, qui importe le realm versionné `keycloak/realm-export.json` :
    - un client public `angular-front` (PKCE, redirect `http://localhost:4200/*`) ;
    - les rôles `admin` et `user` ;
    - deux utilisateurs de test, `alice` (user) et `bob` (admin).

Packages `fr.delia.primetransport`, découpage par fonctionnalité :

```
config/        SecurityConfig (JWT -> rôles)
referentiel/   LieuTravail, MoyenTransport : entity, repository, service, controller, dto
configuration/ DistanceLieu, JourType : entity, repository, service, controller, dto
common/        GlobalExceptionHandler (@RestControllerAdvice, ProblemDetail)
```

## Modèle de données

- `lieu_travail(code PK, libelle, ordre, systeme bool)`
  - Seed : les 6 lieux actuels.
  - `conges-ferie` a `systeme = true` : le front l'utilise pour samedi et dimanche,
    donc il ne peut pas être supprimé.
- `moyen_transport(code PK, libelle, ordre)`
  - Seed : `velo`, `covoiturage`. Le « aucun » reste représenté par `null`.
- `distance_lieu(id, utilisateur_id, lieu_code FK, distance numeric >= 0)`
  - Contrainte `UNIQUE(utilisateur_id, lieu_code)` : « un lieu = une seule distance ».
- `jour_type(id, utilisateur_id, jour smallint 0..6, lieu_code FK, transport_code FK null)`
  - Contrainte `UNIQUE(utilisateur_id, jour)`.
  - `jour` est indexé comme `Date.getDay()`, comme côté front.

`utilisateur_id` vaut le `sub` du JWT Keycloak. Il n'y a pas de table utilisateur.

## API REST

Toutes les routes exigent un JWT valide.

| Méthode | Route | Rôle | Effet |
| --- | --- | --- | --- |
| GET | `/api/referentiels/lieux` | user, admin | Liste ordonnée des lieux |
| GET | `/api/referentiels/transports` | user, admin | Liste des transports |
| POST / PUT / DELETE | `/api/admin/lieux[/{code}]` | admin | CRUD des lieux (refus de supprimer un lieu `systeme` ou utilisé → 409) |
| POST / PUT / DELETE | `/api/admin/transports[/{code}]` | admin | CRUD des transports |
| GET | `/api/me/distances` | user | Tous les lieux avec leur distance, 0 si jamais configuré |
| PUT | `/api/me/distances/{lieuCode}` | user | Upsert de la distance (validation `@NotNull @PositiveOrZero`) |
| GET | `/api/me/semaine-type` | user | 7 jours, ou 404 si jamais enregistrée |
| PUT | `/api/me/semaine-type` | user | Remplace la semaine. Samedi et dimanche sont forcés à `conges-ferie` sans transport, côté serveur aussi. |

- L'aller-retour reste calculé côté front, il n'est pas stocké.
- Le rôle `admin` hérite de `user` : rôle composite dans Keycloak.
- Un `JwtAuthenticationConverter` lit `realm_access.roles` et produit `ROLE_admin` et `ROLE_user`.

## Étapes

1. **Socle** : JDK 25, génération du projet, docker-compose avec Postgres seul.
   Endpoint `GET /api/referentiels/lieux` sans sécurité.
2. **Persistance** : entités, repositories, migrations Flyway, endpoints `/api/me/...`
   avec un utilisateur provisoire en dur. Tests MockMvc et Testcontainers.
3. **Keycloak** : ajout au compose, realm exporté, sécurisation JWT, routes admin
   protégées par rôle, utilisateur tiré du JWT. Tests avec `jwt()` de `spring-security-test`.
4. **Admin** : CRUD des référentiels, gestion des erreurs en `ProblemDetail` (404, 409, 400).
5. **Front Angular** (dépôt `tuto_angular_dsfr`) :
   - `provideHttpClient(withInterceptors(...))` et l'init Keycloak dans `app.config.ts` ;
   - `ConfigurationStore` garde ses signals publics (`lieux`, `semaineType`, `distance()`,
     `jourType()`), mais se charge via l'API et appelle l'API dans `save()` et
     `saveSemaineType()`. Les composants consommateurs ne changent pas ou très peu ;
   - un nouveau `ReferentielStore` remplace les constantes de `travail-options.ts`.
     `LIEU_CONGES_FERIE` reste une constante ;
   - un guard de route par rôle, et un écran `/admin/referentiels` chargé en lazy loading,
     visible seulement pour `admin` ;
   - un proxy `proxy.conf.json` qui redirige `/api` vers `localhost:8080` ;
   - mise à jour des specs, et de `docs/documentation-fonctionnelle.md` : connexion, rôles,
     liste des lieux désormais modifiable par l'admin.

### Étape 5 : ce qui a été fait en plus du plan

Dans le dépôt `tuto_angular_dsfr`, l'étape 5 a été menée en sous-étapes : authentification,
proxy, référentiels, configuration, rôles et administration, documentation.
Quelques ajouts ou précisions par rapport au plan :

- **Keycloak** : `keycloak-angular` en `login-required` (toute l'application exige une
  connexion), PKCE S256, renouvellement automatique du jeton, intercepteur limité aux
  URL `/api/...`.
- **Toaster** : messages éphémères construits sur les alertes DSFR (le DSFR n'a pas de
  toaster). Les erreurs restent jusqu'à fermeture, les succès disparaissent après 5 s.
  Il affiche les erreurs de chargement et les retours d'enregistrement (`detail` des
  `ProblemDetail`).
- **Validations du front alignées sur l'API** : distance de 0 à 999,9 km, lieu obligatoire
  du lundi au vendredi dans la semaine type, format des codes de référentiel.
- **Moyen de transport « Autre »** : nouvelle règle métier. L'option vide devient « Autre »
  (`null` côté API) et un trajet en « Autre » compte 0 km dans le calcul de la prime.
- **Écran d'administration** : un composant réutilisé pour les lieux et les transports,
  avec confirmation de suppression en modale DSFR. Après chaque modification, les
  référentiels sont rechargés dans toute l'application.
- **Limite assumée** : les référentiels sont chargés une fois par session. Une modification
  par l'administrateur n'est vue des autres utilisateurs qu'au rechargement de la page,
  ce qui suffit pour des données qui changent rarement.

### Étape 6 : déploiement en recette

Ajoutée après coup : déployer l'API et le front sur un serveur avec Docker, derrière un nom de
domaine public. Le mode opératoire est dans le README (« Déployer en recette »).

- **Une seule origine** `https://DOMAINE` : Caddy, dans l'image du front, sert les fichiers
  Angular et redirige `/api` vers l'API et `/auth` vers Keycloak. Pas de CORS, et le HTTPS
  qu'exige PKCE (`crypto.subtle`) est obtenu automatiquement.
- **Aucun changement Java** : la configuration passe par des variables d'environnement. L'API
  vérifie l'`iss` public des jetons, mais lit les clés de Keycloak par le réseau Docker interne
  (`jwk-set-uri`).
- **Front** : l'URL de Keycloak vient d'un fichier d'environnement. En recette, c'est `/auth`,
  une URL relative : l'image ne dépend pas du domaine.
- **Secrets** : uniquement dans `.env.recette` sur le serveur. Le realm de recette lit le domaine
  et les mots de passe par des placeholders `${...}`.

## Vérification

- Backend : `./mvnw verify` (Docker requis pour Testcontainers).
- Infra : `docker compose up -d`, puis Keycloak sur `http://localhost:8180` et Swagger sur
  `http://localhost:8080/swagger-ui.html`.
- Manuel : obtenir un jeton pour `alice`, puis appeler les routes `/api/me/*` avec curl :
  - `/api/admin/*` répond 403 pour `alice` ;
  - `/api/admin/*` répond 200 pour `bob` ;
  - un appel sans jeton répond 401.
- Front : `npx ng test --watch=false` (toute la suite), puis `ng serve` :
  - se connecter, saisir une distance, recharger la page : la valeur est conservée ;
  - un second utilisateur ne voit pas les données du premier.
