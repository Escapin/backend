# api

This project was created using the [Ktor Project Generator](https://start.ktor.io).

Here are some useful links to get you started:
 * [Ktor Documentation](https://ktor.io/docs/home.html)
 * [Ktor GitHub page](https://github.com/ktorio/ktor)
 * [Ktor Slack chat](https://app.slack.com/client/T09229ZC6/C0A974TJ9). [Request an invite](https://surveys.jetbrains.com/s3/kotlin-slack-sign-up).


## Features
Here's a list of features included in this project:

| Name | Description |
|------|-------------|
| [Call Logging](https://start.ktor.io/p/io.ktor/server-call-logging) | Logs client requests |
| [Request Validation](https://start.ktor.io/p/io.ktor/server-request-validation) | Adds validation for incoming requests |
| [Rate Limiting](https://start.ktor.io/p/io.github.flaxoos/server-rate-limiting) | Manage request rate limiting as you see fit |
| [kotlinx.serialization](https://start.ktor.io/p/io.ktor/server-kotlinx-serialization) | Handles JSON serialization using kotlinx.serialization library |
| [Content Negotiation](https://start.ktor.io/p/io.ktor/server-content-negotiation) | Provides automatic content conversion according to Content-Type and Accept headers |
| [PostgreSQL](https://start.ktor.io/p/org.jetbrains/server-postgres) | Adds Postgres database support |
| [Swagger](https://start.ktor.io/p/io.ktor/server-swagger) | Serves Swagger UI for your project |
| [Authentication](https://start.ktor.io/p/io.ktor/server-auth) | Provides extension point for handling the Authorization header |
| [Authentication OAuth](https://start.ktor.io/p/io.ktor/server-auth-oauth) | Handles OAuth Bearer authentication scheme |
| [Authentication JWT](https://start.ktor.io/p/io.ktor/server-auth-jwt) | Handles JSON Web Token (JWT) bearer authentication scheme |
| [Status Pages](https://start.ktor.io/p/io.ktor/server-status-pages) | Provides exception handling for routes |
| [Exposed](https://start.ktor.io/p/org.jetbrains/server-exposed) | Adds Exposed database to your application |


## Building & Running
To build or run the project, use one of the following tasks:


| Task | Description |
|------|-------------|
| `./gradlew test`    | Run the tests     |
| `./gradlew build`   | Build the project |
| `./gradlew run`     | Run the server    |

If the server starts successfully, you'll see the following output:
```
2024-12-04 14:32:45.584 [main] INFO  Application - Application started in 0.303 seconds.
2024-12-04 14:32:45.682 [main] INFO  Application - Responding at http://0.0.0.0:8080
```

## Tester le géocodage avec Postman

**1. Lancer le serveur.** Démarrer PostgreSQL et Redis (`docker compose up -d`), définir les variables d'environnement
(modèle : `.env.example` ; le serveur ne lit pas de fichier `.env`, les passer via le shell ou la configuration d'exécution
de l'IDE), puis `./gradlew run`. À définir (les autres ont une valeur par défaut, voir `src/main/resources/application.yaml`) :

| Variable | Rôle |
|----------|------|
| `NOMINATIM_CONTACT_EMAIL` | Obligatoire : e-mail de contact envoyé dans le User-Agent (policy Nominatim) |
| `JWT_SECRET` | Secret de signature des access tokens |
| `ENDPOINT_URL_S3`, `ENDPOINT_URL_IAM`, `REGION`, `ACCESS_KEY_ID`, `SECRET_ACCESS_KEY` | Stockage des médias |
| `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET` | Connexion GitHub |
| `NOMINATIM_BASE_URL`, `NOMINATIM_TIMEOUT_MS`, `NOMINATIM_MAX_QUEUE`, `NOMINATIM_MAX_WAIT_MS` | Optionnels : instance Nominatim, timeout d'un appel, taille et attente max de la file |

**2. Importer** dans Postman (*Import*) les deux fichiers du dossier `postman/` :
`escapin-geocode.postman_collection.json` et `escapin-local.postman_environment.json`, puis sélectionner l'environnement *Escapin – local*
(`baseUrl` = `http://localhost:8080` ; adapter si `PORT` est changé).

**3. Exécuter dans l'ordre** (Collection Runner, ou une par une) : inscription du compte de test (201, puis 409 les fois suivantes),
login (enregistre `accessToken`, valable 15 min), puis les recherches. Chaque requête a des tests : code attendu, et pour les 200,
labels distincts et `lat`/`lon` numériques. Les recherches hors cache interrogent le vrai Nominatim, à 1 requête/s.

Pour repartir d'un cache vide : `TRUNCATE TABLE geocode_cache;`
