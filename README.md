# recepto

Recipe publishing and discovery service for [autentigo](https://github.com/ASHGOLDOFFICIAL/autentigo) users.

## Run locally

Copy `.env.example` to `.env`. Set `JWT_PUBLIC_KEY_PEM` to the public P-256 key from autentigo, preserving the PEM delimiters. A single line with literal `\n` separators works. Keep the signing key in autentigo. Match `JWT_ISSUER` and set `JWT_AUDIENCE` to one value in its `JWT_ACCESS_AUDIENCES` list (default `api`). Replace local database passwords before deployment.

```sh
docker compose up --build -d
```

With Nix and Podman use `nix develop` and `just up`. PostgreSQL listens on host port 5434. Liquibase applies migrations on startup. Open [Swagger UI](http://localhost:8082/v1/docs/) or [OpenAPI YAML](http://localhost:8082/v1/docs/docs.yaml).

## Try it with two accounts

Start with an empty database. In Swagger, authorize with the first user's access token and send this body to `POST /v1/recipes`.

```json
{
  "title": "Banana oatmeal",
  "ingredients": ["50 g rolled oats", "200 ml milk", "1 banana"],
  "steps": ["Simmer the oats in milk for five minutes.", "Slice the banana and stir it in."],
  "cooking_minutes": 7
}
```

Copy the returned `id`. Switch to the second user's access token. Call `GET /v1/feed`, then `PUT /v1/recipes/{id}/swipe` with `{"direction":"right"}`. The recipe moves from the feed to `GET /v1/favorites`. Send `DELETE /v1/recipes/{id}/swipe` to restore it.

## API

All operations below use the `/v1` prefix and `Authorization: Bearer <access_token>`. The service verifies the ES256 signature, token type (`at+jwt`), issuer, audience, timestamps and UUID subject. Each authenticated user can publish and read recipes. Only the author can edit or delete a recipe. Ownership is checked in SQL. There are no moderator grants or calls to rajtigo.

| Method | Path | Result |
| --- | --- | --- |
| POST | /recipes | Publish and return the recipe |
| GET | /recipes/{id} | Read a recipe |
| PUT | /recipes/{id} | Replace a recipe using the same body as POST |
| DELETE | /recipes/{id} | Delete the recipe and associated swipes |
| GET | /me/recipes | List your recipes, newest first |
| GET | /feed | List unseen recipes from other authors, newest first |
| PUT | /recipes/{id}/swipe | Set direction to `right` (like) or `left` (skip) |
| DELETE | /recipes/{id}/swipe | Undo either decision |
| GET | /favorites | List your likes, most recent first |

Lists return `recipes` and `has_more`. Pass `limit` (1–50, default 20). Favorites and own recipes also accept `offset` (default 0). Fetch the next feed batch after swiping. Unswiped cards stay in the feed. A repeated swipe in the same direction preserves the original ordering.

Titles allow 1–150 characters. Supply 1–100 ingredients (up to 250 characters each), 1–100 steps (up to 2000 characters each), and 1–1440 cooking minutes. Optional `image_url` accepts an HTTPS URL up to 2048 characters.

Writes with no response body return 204. Invalid input returns 400, invalid tokens return 401, missing recipes and disallowed ownership actions return 404.

## Development

JDK 21, sbt 1.11.3, Scala 3.3.6. Use `sbt scalafmtCheckAll test app/assembly` with Docker or a compatible Testcontainers runtime. For unit tests only, run `sbt domain/test 'adapters/testOnly *JwtAccessTokenVerifierTest'`. For `sbt app/run`, export the environment variables from your local configuration first.

The module layout, shared error model, test container, migration runner and build setup follow [rajtigo](https://github.com/ASHGOLDOFFICIAL/rajtigo/tree/c4fbbb9). Token handling follows [autentigo](https://github.com/ASHGOLDOFFICIAL/autentigo/tree/f5db580).

## Integration checks

For tests without Docker, set `RECEPTO_TEST_PG_PORT` and `RECEPTO_TEST_PG_PASSWORD` for a disposable PostgreSQL cluster on 127.0.0.1. Tests apply migrations to the postgres database as the postgres user. Use a fresh cluster. Run `sbt test`. Leave these variables unset for Testcontainers.

With both services running locally, run `python scripts/integration.py` against disposable development databases. This creates three accounts and removes its test recipe. The script expects autentigo on port 8080 and recepto on 8082. Set `AUTENTIGO_PORT` or `APP_PORT` to override. For autentigo f5db580, remove the unsupported trailing `?? ""` from the two audience settings in reference.conf. Set both audience environment variables explicitly. On Windows, use argon2-jvm 2.12 with native libraries or supply argon2.dll.
