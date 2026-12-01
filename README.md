# prime-transport-api

API REST de l'application « prime de transport » (front : `tuto_angular_dsfr`).
Elle persiste la configuration de chaque utilisateur : distances par lieu et semaine type.

Stack : Java 25, Spring Boot 4, Maven, PostgreSQL 17, Flyway.

## Prérequis

- Un JDK 25. Sans droits root, on peut le décompresser dans `~/.jdks` :

  ```bash
  mkdir -p ~/.jdks && curl -sSL "https://api.adoptium.net/v3/binary/latest/25/ga/linux/x64/jdk/hotspot/normal/eclipse" | tar xz -C ~/.jdks
  export JAVA_HOME=$(echo ~/.jdks/jdk-25*) PATH="$(echo ~/.jdks/jdk-25*)/bin:$PATH"
  ```

- Docker, pour la base de données et les tests (Testcontainers).

Maven n'a pas besoin d'être installé : le wrapper `./mvnw` le télécharge.

## Lancer

```bash
docker compose up -d   # Postgres sur le port 5432
./mvnw spring-boot:run # API sur http://localhost:8080
```

- Swagger UI : http://localhost:8080/swagger-ui/index.html
- Santé : http://localhost:8080/actuator/health

## Tester

```bash
./mvnw verify
```

Les tests d'intégration démarrent leur propre Postgres jetable via Testcontainers.

## Déployer en recette

La recette tourne sur un serveur avec Docker, derrière un nom de domaine public. Tout passe par
`https://DOMAINE` : Caddy (image du front) obtient le certificat Let's Encrypt et redirige
`/api` vers l'API et `/auth` vers Keycloak. Seuls les ports 80 et 443 sont ouverts.

| Fichier | Rôle |
| --- | --- |
| `compose.recette.yml` | Postgres, Keycloak (mode production), API et front |
| `.env.recette.example` | Modèle des variables : domaine et mots de passe |
| `keycloak/recette/realm-export.json` | Realm de recette ; `${DOMAINE}` et les mots de passe viennent du `.env` |
| `scripts/deploy-recette.sh` | `git pull` des deux dépôts, puis construction et redémarrage |

### Premier déploiement

Prérequis sur le serveur : Docker avec le plugin compose, un enregistrement DNS du domaine vers
le serveur, les ports 80 et 443 ouverts. Ni JDK ni Node : les builds se font dans les images.

```bash
git clone https://github.com/tadamiura-delia/prime-transport-api.git
git clone https://github.com/tadamiura-delia/calculateur_FMD.git tuto_angular_dsfr
cd prime-transport-api
cp .env.recette.example .env.recette   # puis remplacer chaque valeur (openssl rand -base64 24)
scripts/deploy-recette.sh
```

Le front est attendu dans `../tuto_angular_dsfr`, sur la branche `main`.

### Mettre à jour

Pousser sur `main` (API et/ou front), puis relancer `scripts/deploy-recette.sh` sur le serveur.
Les tests ne tournent pas dans le build Docker : lancer `./mvnw verify` et `npx ng test --watch=false`
avant de pousser.

### Exploiter

```bash
C="docker compose -f compose.recette.yml --env-file .env.recette"
$C ps                 # état des conteneurs
$C logs -f api        # logs (api, keycloak, front, postgres)
$C down               # arrêt, données conservées
$C down -v            # remise à zéro complète : bases, realm et certificats
```

- Console Keycloak : `https://DOMAINE/auth/admin`, avec `KC_ADMIN_USER` / `KC_ADMIN_PASSWORD`.
- Le realm et les bases ne sont créés qu'au **premier** démarrage (volume vide). Une modification
  de `keycloak/recette/realm-export.json` ou des mots de passe du `.env` ne s'applique donc pas à
  une recette existante : la faire dans la console Keycloak, ou repartir de zéro avec `down -v`.
- Une API qui répond 401 à un jeton valide : comparer le champ `iss` du jeton avec
  `https://DOMAINE/auth/realms/prime-transport`. Ils doivent être identiques.

### Répéter en local

Avec `DOMAINE=localhost` dans `.env.recette`, la même stack tourne sur `https://localhost`
(certificat de l'autorité locale de Caddy : accepter l'avertissement du navigateur).
Elle utilise son propre nom de projet Docker et n'interfère pas avec `docker compose up` de dev.

## Organisation du code

Schémas d'architecture et de la base de données : [docs/architecture.md](docs/architecture.md).

Découpage par fonctionnalité, sous `fr.delia.primetransport` :

| Package | Contenu |
| --- | --- |
| `config` | Configuration transverse (sécurité) |
| `referentiel` | Lieux de travail et moyens de transport |

Chaque fonctionnalité suit le même découpage en couches :
`Controller` (HTTP) → `Service` (règles métier, transactions) → `Repository` (accès base) → `Entity` (table).
Les `Dto` (records Java) sont ce qui transite en JSON ; les entités JPA ne sortent jamais du service.

Le schéma de base est versionné dans `src/main/resources/db/migration` (Flyway).
Une migration déjà appliquée ne se modifie jamais : on en ajoute une nouvelle.
