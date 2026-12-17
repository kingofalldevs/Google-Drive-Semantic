# Google Drive Semantic Search

A small, hands-on demo of **how Retrieval-Augmented Generation (RAG) actually works** using **embedding models** and **vector similarity search** — now with a **Google Drive ingestion pipeline** on top of the original semantic search demo.

> This project is an enhancement of the original [Spring RAG Example](https://github.com/kingofalldevs/Spring-RAG-Example): the semantic search core (embedding → vector store → similarity ranking) is the same, but documents can now be pulled straight out of a Google Drive folder, chunked, embedded and indexed automatically.

You ask a question. The app turns that question into an **embedding vector**, compares it against the vectors of every document chunk stored in the database, and returns the **10 most similar chunks** ranked by **similarity score**. You can literally see why the top result is the top result.

```text
Google Drive folder ──► list files ──► extract text ──► chunk ──► embed ──► pgvector
                                                                                 │
"what is the capital of Ghana?"                                                  │
        │                                                                        │
        ▼                                                                        ▼
   embedding model  ──►  [0.12, -0.44, 0.73, ...]  ──►  compare every stored vector
        │                                                                        │
        └──────────────────────────────────────►  rank by cosine similarity  ◄──┘
                                                          │
                                                          ▼
                                              top 10 chunks + scores
```

## Try the Live Demo

A deployed instance is running on Render:

<a href="https://spring-rag-example.onrender.com/" target="_blank" rel="noopener noreferrer">https://spring-rag-example.onrender.com/</a>

Type any question into the search box and watch the results come back ranked by similarity score. The top result is the chunk the embedding model considered most relevant to your question.

> ⚠️ The live instance runs on Render's free tier, so the first request may take a few seconds while the service wakes up.

## What you're looking at

- **Embedding** — a list of numbers that captures the *meaning* of a piece of text.
- **Chunk** — a small piece of a document that gets embedded individually. Long documents are split into chunks so each piece can be matched on its own.
- **Vector store** — the database (PostgreSQL + `pgvector`) holding each chunk's vector.
- **Similarity score** — how close the query vector is to a chunk vector; higher = more relevant.

> **Even irrelevant questions return results.** The vector store always returns the *closest* chunks it can find — it has no built-in concept of "not relevant". If you ask something unrelated to any stored document (for example, "what is the weather on Mars?"), you will still get 10 chunks, but their similarity scores will be very low — close to zero. A high score means a strong match; a near-zero score means the question has little in common with anything in the database. This is an important thing to check when building RAG systems: always look at the scores, not just the returned text.

## The Demo in Action

On startup the app seeds ~20 sample documents (sentences about Spring, Docker, Git, countries, cooking, etc.) into the vector store. Then every search ranks them against your query — alongside anything you have ingested from Google Drive.

### Example: ask about a country

```bash
curl "https://spring-rag-example.onrender.com/api/rag/search?query=what+is+the+capital+of+Ghana"
```

```json
[
  { "text": "Accra is the capital city of Ghana and lies on the Atlantic coast.", "score": 0.91, "metadata": {} },
  { "text": "Jollof rice is cooked in a seasoned tomato sauce and is popular in West Africa.", "score": 0.68, "metadata": {} },
  { "text": "PostgreSQL is a powerful relational database that supports extensions like pgvector...", "score": 0.61, "metadata": {} },
  ... 7 more, ranked by descending similarity
]
```

Notice the ranking: the *Ghana/Accra* chunk wins by a wide margin, the *West Africa* dish comes next, and unrelated topics fall to the bottom. **No keyword matching** — the embedding model understands that "capital of Ghana" is about Accra.

### Example: ask about a concept

```bash
curl "https://spring-rag-example.onrender.com/api/rag/search?query=how+do+you+measure+how+similar+two+vectors+are"
```

The top result is the chunk about **cosine similarity**, even though the query never uses the word "cosine". That's semantic search at work.

## Google Drive Ingestion

This is the enhancement on top of the original demo: instead of only the built-in sample sentences, the app can pull a real Google Drive folder into the vector store and make its contents searchable.

### How it works

```text
POST /api/rag/drive/ingest
        │
        ▼
  DriveClient.listChildren(folder)          list files, paginate, skip trashed
        │
        ▼
  recursive folder walk                      cycle-safe (visited set)
        │
        ▼
  TextExtractor.extract(file)                MIME-type dispatch → plain text
        │
        ▼
  Chunker.chunk(text)                        overlapping chunks on word/sentence boundaries
        │
        ▼
  vectorStore.add(documents)                 deterministic IDs, batched inserts
        │
        ▼
  { indexedFiles, chunks, skipped[] }        per-file report
```

1. **List** — `DriveClient` authenticates with a service account and calls `files.list` with `'<folderId>' in parents and trashed = false`, following pagination. With `recursive: true` (the default), sub-folders are traversed too (a visited set guards against cycles/shortcut loops).
2. **Extract** — `TextExtractor` dispatches on MIME type:
   - Google Docs → exported as `text/plain`
   - Google Sheets → exported as `text/csv`
   - Google Slides → exported as `text/plain`
   - PDF → downloaded and extracted with PDFBox
   - `text/plain`, `text/markdown`, `text/csv`, `application/json` → downloaded as UTF-8
   - anything else (images, video, archives, …) → skipped with reason `UNSUPPORTED_MIME`
3. **Chunk** — `Chunker` splits text into overlapping chunks (default 800 characters with 120 overlap, configurable), preferring paragraph breaks, then sentence ends, then whitespace. The next chunk starts on a word boundary so chunks never begin mid-word.
4. **Store** — each chunk becomes a `Document` with a deterministic id (`UUID(fileId + ":" + chunkIndex)`), so re-ingesting the same folder overwrites rather than duplicates. Metadata is preserved per chunk:

   | Metadata field | Meaning |
   |---|---|
   | `source` | `google-drive` |
   | `fileId` | Drive file id |
   | `fileName` | original file name |
   | `mimeType` | file MIME type |
   | `webViewLink` | link back to the file in Drive |
   | `modifiedTime` | last modified (RFC 3339) |
   | `chunkIndex` | 0-based index of this chunk |
   | `chunkCount` | total chunks for this file |

5. **Report** — the ingest call returns `indexedFiles`, `chunks` and a `skipped` array with a reason per skipped file (`UNSUPPORTED_MIME`, `EMPTY_TEXT`, or `ERROR: <message>`). A file-level failure is recorded, not fatal.

### Ingest API

```http
POST /api/rag/drive/ingest
Content-Type: application/json

{ "folderId": "<id-or-url>", "recursive": true }
```

- `folderId` accepts a bare Drive folder ID **or** a full folder URL such as `https://drive.google.com/drive/folders/<id>`. If omitted, `drive.root-folder-id` (`DRIVE_ROOT_FOLDER_ID`) is used.
- `recursive` defaults to `true`.

Response:

```json
{
  "indexedFiles": 1,
  "chunks": 20,
  "skipped": [
    { "fileId": "abc", "name": "photo.jpg", "reason": "UNSUPPORTED_MIME" }
  ]
}
```

Indexed chunks are then searchable through the normal search endpoint and the UI; each Drive result card shows the source file name (linking to Drive) and its chunk index.

### Google Drive setup (service account)

1. Enable the **Google Drive API** in a Google Cloud project.
2. Create a **service account** and download a JSON key (Keys → Add key → Create new key → JSON).
3. **Share the target Drive folder** with the service account email (`...@<project>.iam.gserviceaccount.com`) as **Viewer**.
4. Point the app at the key — either a path to the JSON file or the raw JSON contents:
   ```bash
   export DRIVE_ENABLED=true
   export DRIVE_SERVICE_ACCOUNT_KEY="/path/to/key.json"
   export DRIVE_ROOT_FOLDER_ID="163D0MUrt_ceLOGWFLL_U5V-BITw8BNIR"   # optional
   ```
5. Call the ingest endpoint, then search as usual.

Drive support is off unless `DRIVE_ENABLED=true`, so the app runs as before without any credentials.

### Cleanup / re-ingest

Re-ingesting the same folder is idempotent: deterministic chunk ids overwrite the previous vectors. Note that chunks of files removed from Drive are **not** deleted automatically yet.

## How the code maps to the idea

| Step | Where |
|------|-------|
| Seed documents | `DocumentService#saveSampleDocuments()` |
| List a Drive folder | `DriveClient#listChildren()` |
| Extract text (MIME → text) | `TextExtractor#extract()` |
| Split into chunks | `Chunker#chunk()` |
| Drive ingest pipeline | `DriveIngestionService#ingestFolder()` |
| Embed + store | `vectorStore.add(documents)` (Spring AI → Google GenAI embeddings → pgvector) |
| Embed query + rank | `DocumentService#searchDocuments()` with `topK(10)` |
| Return scores | `RagController` (`GET /api/rag/search`) |
| Drive ingest endpoint | `DriveController` (`POST /api/rag/drive/ingest`) |

The similarity score in the response comes straight from the vector store — it is the model's measure of how close each chunk is to your question.

## API

### Search

```http
GET /api/rag/search?query={question}
```

Returns up to **10** documents, ranked by similarity score (highest first):

```json
[
  { "text": "...", "score": 0.91, "metadata": {} }
]
```

Drive chunks carry the metadata fields listed above (`source`, `fileName`, `webViewLink`, `chunkIndex`, `chunkCount`, …).

## Tech Stack

- Java 17 / Spring Boot
- Spring AI (vector store abstraction + embedding model)
- PostgreSQL + pgvector
- Google GenAI `gemini-embedding-001` embeddings (384 dimensions)
- Google Drive API v3 + service-account auth (`google-api-services-drive`)
- PDFBox (PDF text extraction)
- Docker (Render-ready)

## Configuration

Set in `src/main/resources/application.properties`, driven by environment variables:

| Variable | Description | Default |
|----------|-------------|---------|
| `DB_URL` | JDBC URL for PostgreSQL | `jdbc:postgresql://localhost:5432/demo` |
| `DB_USER` | Database username | `apple` |
| `DB_PASSWORD` | Database password | *(required)* |
| `GEMINI_API_KEY` | Google GenAI API key (embeddings) | *(required)* |
| `PORT` | HTTP server port | `8080` |
| `DRIVE_ENABLED` | Enable Google Drive ingestion | `false` |
| `DRIVE_SERVICE_ACCOUNT_KEY` | Path to the service-account JSON key, or its raw JSON contents | *(required when enabled)* |
| `DRIVE_ROOT_FOLDER_ID` | Default folder to ingest when the request omits `folderId` | *(empty)* |
| `DRIVE_CHUNK_SIZE` | Max chunk length in characters | `800` |
| `DRIVE_CHUNK_OVERLAP` | Overlap between consecutive chunks in characters | `120` |

Embeddings and the vector store both use **384 dimensions**; the pgvector schema (`vector_store_gemini`) is created on startup.

## Running Locally

```bash
export DB_URL="jdbc:postgresql://localhost:5432/demo"
export DB_USER="postgres"
export DB_PASSWORD="secret"
export GEMINI_API_KEY="..."

# optional: Google Drive ingestion
export DRIVE_ENABLED=true
export DRIVE_SERVICE_ACCOUNT_KEY="/path/to/key.json"

./mvnw spring-boot:run
```

Then open the search UI at `http://localhost:8080/`, or ingest a Drive folder:

```bash
curl -X POST http://localhost:8080/api/rag/drive/ingest \
  -H 'Content-Type: application/json' \
  -d '{"folderId":"163D0MUrt_ceLOGWFLL_U5V-BITw8BNIR"}'
```

## Running with Docker

```bash
docker build -t spring-rag-example .
docker run -p 8080:8080 \
  -e DB_URL="jdbc:postgresql://host:5432/demo" \
  -e DB_USER="postgres" \
  -e DB_PASSWORD="secret" \
  -e GEMINI_API_KEY="..." \
  spring-rag-example
```

## Deploying to Render

1. Push this repo to GitHub.
2. Create a **Web Service** from the repo — Render detects the `Dockerfile` automatically.
3. Add the environment variables above (at minimum `DB_URL`, `DB_USER`, `DB_PASSWORD`, `GEMINI_API_KEY`).
4. Deploy. `PORT` is provided by Render and read automatically.

> The PostgreSQL instance must have the `pgvector` extension available.
