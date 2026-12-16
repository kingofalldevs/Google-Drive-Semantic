# Watch semantic search rank chunks

This is a small, hands-on demo of **how Retrieval-Augmented Generation (RAG) actually works** using **embedding models** and **vector similarity search**.

You ask a question. The app turns that question into an **embedding vector**, compares it against the vectors of every document stored in the database, and returns the **10 most similar document chunks** ranked by **similarity score**. You can literally see why the top result is the top result.

```text
"what is the capital of Ghana?"
        │
        ▼
   embedding model  ──►  [0.12, -0.44, 0.73, ...]   (query vector)
        │
        ▼
   compare with every document vector in pgvector
        │
        ▼
   rank by cosine similarity  ──►  top 10 chunks + scores
```

## 🚀 Try the Live Demo

A deployed instance is running on Render:

<a href="https://spring-rag-example.onrender.com/api/rag/search?query=prince%20is%20cosine" target="_blank" rel="noopener noreferrer">https://spring-rag-example.onrender.com/api/rag/search?query=prince%20is%20cosine</a>

Change the `query` parameter to anything you like, e.g. `?query=what%20is%20the%20capital%20of%20Ghana`, and watch the results come back ranked by similarity score. The top result is the chunk the embedding model considered most relevant to your question.

> ⚠️ The live instance runs on Render's free tier, so the first request may take a few seconds while the service wakes up.

## What you're looking at

- **Embedding** — a list of numbers that captures the *meaning* of a piece of text.
- **Chunk** — a small piece of a document (in this demo, one sentence) that gets embedded individually. Long documents are split into chunks so each piece can be matched on its own.
- **Vector store** — the database (PostgreSQL + `pgvector`) holding each chunk's vector.
- **Similarity score** — how close the query vector is to a chunk vector; higher = more relevant.

> **Even irrelevant questions return results.** The vector store always returns the *closest* chunks it can find — it has no built-in concept of "not relevant". If you ask something unrelated to any stored document (for example, "what is the weather on Mars?"), you will still get 10 chunks, but their similarity scores will be very low — close to zero. A high score means a strong match; a near-zero score means the question has little in common with anything in the database. This is an important thing to check when building RAG systems: always look at the scores, not just the returned text.

## The Demo in Action

On startup the app seeds ~20 sample documents (sentences about Spring, Docker, Git, countries, cooking, etc.) into the vector store. Then every search ranks them against your query.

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

## How the code maps to the idea

| Step | Where |
|------|-------|
| Seed documents | `DocumentService#saveSampleDocuments()` |
| Embed + store | `vectorStore.add(documents)` (Spring AI → Google GenAI embeddings → pgvector) |
| Embed query + rank | `DocumentService#searchDocuments()` with `topK(10)` |
| Return scores | `RagController` (`GET /api/rag/search`) |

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

## Tech Stack

- Java 17 / Spring Boot
- Spring AI (vector store abstraction + embedding model)
- PostgreSQL + pgvector
- Google GenAI `gemini-embedding-001` embeddings (384 dimensions)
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

Embeddings and the vector store both use **384 dimensions**; the pgvector schema (`vector_store_gemini`) is created on startup.

## Running Locally

```bash
export DB_URL="jdbc:postgresql://localhost:5432/demo"
export DB_USER="postgres"
export DB_PASSWORD="secret"
export GEMINI_API_KEY="..."

./mvnw spring-boot:run
```

Then open the search endpoint (see examples above), or just watch the seeded documents get ranked at startup.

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
