# Architecture

Ce document décrit l'état **actuel** du backend. Il est mis à jour à chaque étape :
un élément en pointillés est prévu mais pas encore réalisé.

> Les schémas sont écrits en [Mermaid](https://mermaid.js.org/). Ils s'affichent
> directement sur GitLab/GitHub et dans l'aperçu Markdown de VS Code
> (`Ctrl+Shift+V`, avec l'extension « Markdown Preview Mermaid Support »).

## Vue d'ensemble

```mermaid
flowchart LR
    navigateur["Navigateur<br/>Front Angular<br/>:4200"]
    keycloak["Keycloak<br/>:8180"]

    subgraph api["API Spring Boot :8080"]
        direction TB
        controller["Controllers<br/>(HTTP / JSON)"]
        service["Services<br/>(règles métier, transactions)"]
        repository["Repositories<br/>(Spring Data JPA)"]
        controller --> service --> repository
    end

    subgraph docker["Docker Compose"]
        postgres[("PostgreSQL 17<br/>:5432<br/>base app")]
        keycloakdb[("base keycloak")]
    end

    navigateur -- "REST /api/**" --> controller
    repository -- "JDBC / SQL" --> postgres
    navigateur -. "connexion (OIDC + PKCE)" .-> keycloak
    controller -. "vérifie le JWT" .-> keycloak
    keycloak -.-> keycloakdb
```

Les flèches en pointillés ne transportent pas de données métier : connexion de
l'utilisateur, et récupération par l'API de la clé publique de Keycloak (une fois,
puis mise en cache).

| Élément | Rôle | État |
| --- | --- | --- |
| Front Angular | Interface utilisateur (dépôt `tuto_angular_dsfr`) | Existant, pas encore branché sur l'API |
| API Spring Boot | Expose la configuration en REST et applique les règles métier | Étapes 1 à 4 faites |
| PostgreSQL | Stocke référentiels et configuration ; schéma géré par Flyway | Étapes 1 à 4 faites |
| Keycloak | Authentification, rôles `user` et `admin` ; realm importé depuis `keycloak/realm-export.json` | Étape 3 faite |

## Découpage du code

Un package par fonctionnalité, et dans chacun le même empilement de couches.
Une requête traverse les couches de haut en bas, la réponse remonte sous forme de DTO.

```mermaid
flowchart TB
    subgraph referentiel["package referentiel"]
        direction TB
        rc["ReferentielController<br/>GET /api/referentiels/*"]
        rs["ReferentielService<br/>(lecture seule)"]
        ra["LieuTravailAdminController<br/>/api/admin/lieux<br/>MoyenTransportAdminController<br/>/api/admin/transports"]
        ras["ReferentielAdminService<br/>(création, modification, suppression)"]
        rin["LieuTravail…Request, MoyenTransport…Request<br/>(records validés)"]
        rr["LieuTravailRepository<br/>MoyenTransportRepository"]
        re["LieuTravail, MoyenTransport<br/>(entités JPA)"]
        rd["LieuTravailDto, MoyenTransportDto<br/>(records JSON)"]
        rc --> rs --> rr --> re
        ra --> ras --> rr
        rin -- "reçu par" --> ra
        rs -- "convertit en" --> rd
        ras -- "convertit en" --> rd
    end

    subgraph configuration["package configuration"]
        direction TB
        cc["DistanceLieuController<br/>/api/me/distances<br/>SemaineTypeController<br/>/api/me/semaine-type"]
        cs["DistanceLieuService<br/>SemaineTypeService"]
        cr["DistanceLieuRepository<br/>JourTypeRepository"]
        ce["DistanceLieu, JourType<br/>(entités JPA)"]
        cin["DistanceLieuRequest, SemaineTypeRequest,<br/>JourTypeRequest (records validés)"]
        cd["DistanceLieuDto, JourTypeDto<br/>(records JSON)"]
        cc --> cs --> cr --> ce
        cin -- "reçu par" --> cc
        cs -- "convertit en" --> cd
    end

    cs -- "retrouve lieux et transports" --> rr

    subgraph config["package config"]
        sec["SecurityConfig<br/>(JWT Keycloak, rôles du realm)"]
    end

    subgraph common["package common"]
        geh["GlobalExceptionHandler<br/>(exceptions → ProblemDetail)"]
        exc["RessourceIntrouvableException (404)<br/>RequeteInvalideException (400)<br/>ConflitException (409)"]
        exc -- "traduites par" --> geh
    end
```

`configuration` dépend de `referentiel` (ses services retrouvent lieux et transports),
jamais l'inverse. C'est pourquoi la suppression d'un lieu ou d'un transport encore
utilisé n'est pas vérifiée par `referentiel` : c'est la base qui la refuse (clé étrangère),
et `GlobalExceptionHandler` traduit ce refus en 409.

## API

Toutes les routes exigent un JWT valide (en-tête `Authorization: Bearer ...`),
sinon **401**. Les routes `/api/me/...` concernent l'utilisateur connecté, identifié
par le `sub` du jeton, et exigent le rôle `user`. Les routes `/api/admin/...` exigent
le rôle `admin`. Un rôle manquant donne **403**.

| Méthode | Route | Rôle | Effet | Réponses |
| --- | --- | --- | --- | --- |
| GET | `/api/referentiels/lieux` | authentifié | Les lieux, triés | 200 |
| GET | `/api/referentiels/transports` | authentifié | Les transports, triés | 200 |
| GET | `/api/me/distances` | `user` | Tous les lieux avec leur distance, 0 si jamais saisie | 200 |
| PUT | `/api/me/distances/{lieuCode}` | `user` | Crée ou modifie la distance d'un lieu | 200, 400 si invalide, 404 si lieu inconnu |
| GET | `/api/me/semaine-type` | `user` | Les 7 jours, du dimanche (0) au samedi (6) | 200, 404 si jamais enregistrée |
| PUT | `/api/me/semaine-type` | `user` | Remplace la semaine ; samedi et dimanche forcés à `conges-ferie` sans transport | 200, 400 si invalide ou jour en double, 404 si lieu ou transport inconnu |
| POST | `/api/admin/lieux` | `admin` | Crée un lieu | 201, 400 si invalide, 409 si le code existe |
| PUT | `/api/admin/lieux/{code}` | `admin` | Modifie le libellé et l'ordre (le code ne change pas) | 200, 400, 404 |
| DELETE | `/api/admin/lieux/{code}` | `admin` | Supprime un lieu | 204, 404, 409 si lieu système ou encore utilisé |
| POST | `/api/admin/transports` | `admin` | Crée un transport | 201, 400 si invalide, 409 si le code existe |
| PUT | `/api/admin/transports/{code}` | `admin` | Modifie le libellé et l'ordre (le code ne change pas) | 200, 400, 404 |
| DELETE | `/api/admin/transports/{code}` | `admin` | Supprime un transport | 204, 404, 409 si encore utilisé |

Restent ouvertes sans jeton : `/actuator/health` et la documentation Swagger
(`/swagger-ui.html`, `/v3/api-docs`).

Un code de lieu ou de transport est fait de minuscules, de chiffres et de tirets
(`agence-rennes`) : il sert dans les URL. Le libellé est libre.

### Erreurs

Toutes les erreurs suivent le format standard `ProblemDetail` (RFC 9457) : celles de
validation (`spring.mvc.problemdetails.enabled`) comme les erreurs métier
(`GlobalExceptionHandler`). Le front affiche `detail`.

```json
{
  "title": "Not Found",
  "status": 404,
  "detail": "Lieu de travail inconnu : agence-renne",
  "instance": "/api/me/distances/agence-renne"
}
```

| Statut | Origine |
| --- | --- |
| 400 | validation (`@Valid` sur un DTO d'entrée), ou `RequeteInvalideException` (ex. jour en double) |
| 404 | `RessourceIntrouvableException` (lieu, transport inconnu) |
| 409 | `ConflitException` (code déjà pris, lieu système), ou contrainte de la base violée (`DataIntegrityViolationException`, ex. suppression d'une donnée encore utilisée). Pour ce dernier cas, le message est générique : le détail SQL n'est jamais renvoyé au client. |

Les exceptions héritent de `RuntimeException` : une exception levée dans une méthode
`@Transactional` annule toutes ses écritures (une semaine type n'est jamais enregistrée
à moitié).

## Sécurité

```mermaid
sequenceDiagram
    participant N as Navigateur / curl
    participant K as Keycloak :8180
    participant A as API :8080

    N->>K: identifiants (realm prime-transport)
    K-->>N: JWT signé (sub, realm_access.roles, exp)
    N->>A: requête + Authorization: Bearer JWT
    A->>A: vérifie signature, iss et exp
    A->>A: realm_access.roles → ROLE_user, ROLE_admin
    A-->>N: 200, ou 401 (jeton absent ou invalide), ou 403 (rôle manquant)
```

- **Vérification** : l'API ne connaît que l'`issuer-uri` du realm (`application.yml`).
  Elle en déduit la clé publique de Keycloak, et vérifie chaque jeton localement.
- **Rôles** : `SecurityConfig` convertit `realm_access.roles` en rôles Spring
  (`user` → `ROLE_user`). Le rôle `admin` est composite : il inclut `user`.
- **Règles d'accès** (`SecurityConfig`, lues dans l'ordre) : santé et Swagger ouverts,
  `/api/admin/**` → `admin`, `/api/me/**` → `user`, tout le reste → authentifié.
  La protection dépend de l'URL : une route d'administration hors de `/api/admin/`
  ne serait pas protégée, d'où un test « alice → 403 » par controller d'administration.
- **Utilisateur** : les controllers lisent le `sub` du jeton (`@AuthenticationPrincipal Jwt`)
  et le passent aux services comme `utilisateurId`. C'est un UUID stable, pas le nom de connexion.
- **Sans état** : aucune session ni cookie côté API, d'où la protection CSRF désactivée.
- **Jetons** : valables 5 minutes (`accessTokenLifespan`).

Comptes de développement (définis dans le realm) :

| Utilisateur | Mot de passe | Rôles |
| --- | --- | --- |
| `alice` | `alice` | `user` |
| `bob` | `bob` | `admin` (donc aussi `user`) |

Obtenir un jeton en ligne de commande, grâce à `directAccessGrantsEnabled` sur le client
`angular-front` (réservé au développement) :

```bash
curl -s -d client_id=angular-front -d username=alice -d password=alice -d grant_type=password \
  http://localhost:8180/realms/prime-transport/protocol/openid-connect/token
```

Le realm n'est importé qu'au premier démarrage de Keycloak : une modification de
`realm-export.json` n'est prise en compte qu'après suppression du realm.

Dans les tests, `jwt()` de `spring-security-test` simule un utilisateur sans appeler
Keycloak. Il n'utilise pas la conversion des rôles : les rôles se donnent explicitement
(`.authorities(new SimpleGrantedAuthority("ROLE_user"))`).

Les tests d'administration ne touchent que leurs propres données (`agence-test`,
`trottinette`) et les suppriment avant et après chaque test : les lieux et transports
de la migration V1 servent aux autres classes de test.

## Base de données

Schéma de la base `app`, tel que créé par les migrations Flyway
(`src/main/resources/db/migration`).

```mermaid
erDiagram
    lieu_travail {
        varchar code PK "ex. teletravail"
        varchar libelle
        int ordre "position dans les listes"
        boolean systeme "true = non supprimable"
    }

    moyen_transport {
        varchar code PK "ex. velo"
        varchar libelle
        int ordre
    }

    distance_lieu {
        bigint id PK "généré (identity)"
        varchar utilisateur_id UK "sub Keycloak ; unique avec lieu_code"
        varchar lieu_code FK,UK "unique avec utilisateur_id"
        numeric distance_km "5,2 ; >= 0"
    }

    jour_type {
        bigint id PK "généré (identity)"
        varchar utilisateur_id UK "sub Keycloak ; unique avec jour"
        smallint jour UK "0 = dimanche ... 6 = samedi"
        varchar lieu_code FK "obligatoire"
        varchar transport_code FK "facultatif : null = aucun"
    }

    lieu_travail ||--o{ distance_lieu : "a pour distances"
    lieu_travail ||--o{ jour_type : "lieu du jour"
    moyen_transport |o--o{ jour_type : "transport du jour"
```

| Migration | Contenu |
| --- | --- |
| `V1__referentiels.sql` | Tables `lieu_travail` et `moyen_transport`, avec les 6 lieux et les 2 transports initiaux |
| `V2__distance_lieu.sql` | Table `distance_lieu` : une distance par utilisateur et par lieu |
| `V3__jour_type.sql` | Table `jour_type` : un lieu et un transport facultatif par utilisateur et par jour |

Points à noter :

- `utilisateur_id` n'est pas une clé étrangère : les utilisateurs vivent dans Keycloak, dans une autre base.
- Les clés étrangères vers `lieu_travail` n'ont pas de `ON DELETE CASCADE`. Postgres refuse donc de supprimer un lieu qui a encore des distances ou des jours type.
- Dans `jour_type`, `transport_code` accepte `NULL` : « aucun transport » n'est pas une ligne de `moyen_transport`.
- `jour` suit la convention de `Date.getDay()` côté front : 0 = dimanche, 6 = samedi.

## Tenir ce document à jour

À chaque étape :

1. **Nouvelle migration Flyway** : ajouter les tables dans le schéma `erDiagram`, avec leurs relations, et une ligne dans le tableau des migrations.
2. **Nouveau package ou composant** : l'ajouter au découpage du code.
3. **Élément réalisé** : retirer la classe `prevu` pour qu'il passe en trait plein, et mettre à jour la colonne « État ».
