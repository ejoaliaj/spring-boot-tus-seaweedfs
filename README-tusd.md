# Resumable uploads with tusd + SeaweedFS (Path B)

The uploader (browser **or** the Java backend) speaks the **tus resumable protocol
directly to tusd**. tusd streams bytes straight into **SeaweedFS** over its S3 gateway.
The Spring app is not in the byte path — but it owns all the **business logic and
persistence** via tusd's **HTTP hooks** and its own REST API.

```
Browser (tus-js-client) ─┐
                         ├─(tus)─► tusd :8080 ─(S3)─► SeaweedFS :8333
Java UploadService ──────┘            │
   (server-to-server)                 └─(HTTP hooks)─► Spring app :8082 ─► H2 / Postgres
   POST /documents (business data) ───────────────────►
```

### Why Java is still in control (without touching the bytes)

- **Business data is captured first.** The uploader calls `POST /documents` with its
  business fields; Spring creates a `Document` row (`status = PENDING`) and returns its
  `id`.
- **The upload references that record.** The `id` is sent to tus as `documentId`
  metadata.
- **Spring decides and persists at the boundaries** through tusd hooks:
  - `pre-create` → reject unless `documentId` names an existing **PENDING** document.
  - `post-finish` → the file is fully in SeaweedFS; mark the document **READY** with its
    `s3Key` and size.
  - `post-terminate` → mark **CANCELLED**.

This is the key point: Java not being in the byte path does **not** mean Java is out of
the loop — every upload passes through Spring for authorization and DB writes.

### Two upload origins, one lifecycle

- **Browser** → uploads directly to tusd (see `src/main/resources/static/index.html`).
- **Java backend** (batch jobs, migrations, service-to-service) → `UploadService.uploadFile(...)`
  pushes a server-side file into the *same* tusd using the Java tus client
  (`io.tus.java.client`). It creates the `Document`, then uploads; the same
  `post-finish` hook marks it READY. `POST /server-uploads` exposes this for testing.
  Its URL store is a shared singleton bean, so retries actually resume (the original
  proxy created a fresh in-memory store per request and could never resume).

## Run it

```bash
docker compose up --build
```

| Service        | Port | Purpose                                         |
|----------------|------|-------------------------------------------------|
| `seaweedfs`    | 8333 | S3-compatible object storage (filer on 8888)    |
| `createbucket` | –    | one-shot: creates the `tus-uploads` bucket      |
| `tusd`         | 8080 | tus server; uploads go here                     |
| `app`          | 8082 | Spring: `/documents`, `/server-uploads`, `/tus/hooks`, demo page |

Open **http://localhost:8082/**, enter a title, pick a large file, press **Start**,
then kill your network (or `docker compose stop tusd`) mid-upload, restore it, and press
**Start** again — it resumes and, on completion, the document flips to READY.

## Key configuration

**tusd** (flags in `docker-compose.yml`):
- `-s3-bucket=tus-uploads -s3-endpoint=http://seaweedfs:8333 -s3-object-prefix=uploads/`
  — store to SeaweedFS (AWS creds via env vars; path-style is automatic with a custom endpoint).
- `-hooks-http=http://app:8082/tus/hooks -hooks-enabled-events=pre-create,post-finish,post-terminate`.
- CORS is permissive by default, so the `:8082` page uploads to `:8080` unchanged.

**Spring** (`application.yaml`):
- `tus.s3-object-prefix` — must match tusd's `-s3-object-prefix` (used to build the stored key).
- `tus.server-url` — tusd endpoint the Java `UploadService` uploads to (`http://tusd:8080/files/` in Docker).
- `spring.datasource.*` — H2 in-memory for dev. For production, add
  `org.postgresql:postgresql` and set `SPRING_DATASOURCE_URL=jdbc:postgresql://…`.

## Data model

`Document` (`documents` table): `id` (UUID, = tus `documentId`), your business fields
(`title`, …), `status` (PENDING/READY/CANCELLED), `tusUploadId`, `s3Key`, `size`,
timestamps. Persistence lives in `DocumentService`; extend `Document` with whatever your
domain needs.

## Credentials

Demo S3 keys (`tusd-access-key` / `tusd-secret-key`) are in `docker-compose.yml` and
`docker/seaweedfs/s3.json`. Change all occurrences together and use real secrets before
deploying.
