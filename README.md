# JReview

JReview is a small Java console application that classifies e-commerce reviews with a **local Ollama model** and **stores every result in MySQL**. Each review gets one of three labels: `VERIFIED`, `SPAM`, or `TOXIC`.

It is plain Java: no Spring, no web server, no framework. Objects are created with `new` in `Main.java`, the database is reached with plain JDBC, and the whole project can be read in a few minutes.

---

## 1. What the project does

Type a review, or paste several reviews as JSON. JReview asks a local Ollama model to pick one label per review, prints it, and saves it to MySQL. You can list everything saved so far from the menu.

| Label | Meaning | Example |
|---|---|---|
| `VERIFIED` | A genuine first-hand opinion about the product. Positive **or negative**. | “Broke after two days. Very disappointed.” |
| `SPAM` | Promotion, affiliate links, giveaways, phishing, or fake content. | “Click my link to win a free iPhone!!” |
| `TOXIC` | Harassment, hate, threats, or personal abuse. | “Anyone who bought this is an idiot.” |

Two important clarifications:

1. **Negative reviews are not toxic or spam.** A real complaint is `VERIFIED`.
2. **`VERIFIED` does not mean verified purchase.** It only means the comment reads as a genuine first-hand opinion.

---

## 2. Architecture

```text
                 Main
   (reads config.properties, creates every object with `new`)
                  │
                  ▼
              ReviewCli  ── terminal menu: 1) custom  2) JSON  3) show saved
          ┌───────┼──────────────────┐
          ▼       ▼                  ▼
 ReviewInputParser  ModerationService   ReviewRepository
 (input → strings)  (the rules)         (plain JDBC SQL)
                       │                  │
                       ▼                  ▼
                  OllamaClient         MySQL  — table `reviews`
                  (HTTP + JSON)
                       │
                       ▼
          Ollama — http://localhost:11434/api/chat
```

**Each class has one job:**

- `ReviewCli` only reads input and prints output.
- `ReviewInputParser` knows the two input modes, nothing about Ollama or SQL.
- `ModerationService` owns the rules, but does no terminal I/O.
- `OllamaClient` knows HTTP and JSON, but not what the labels mean.
- `ReviewRepository` is the **only** class that writes SQL.

---

## 3. Project structure

| File | Job |
|---|---|
| `Main.java` | Entry point. Loads config, creates the objects, makes sure the table exists, starts the menu. |
| `ReviewCli.java` | Shows the menu, reads the input modes, prints verdicts, asks the repository to save/list. |
| `ReviewInputParser.java` | Validates input and turns it into one or more review strings. |
| `ModerationService.java` | Holds the moderation rules and converts the model’s label to `Verdict`. |
| `OllamaClient.java` | Sends one chat request to Ollama (Java’s built-in `HttpClient`) and returns the label. |
| `ReviewRepository.java` | JDBC code: `CREATE TABLE`, `INSERT`, `SELECT`, `GROUP BY`. |
| `SavedReview.java` | One row of the `reviews` table (a Java `record`). |
| `Verdict.java` | The three allowed labels. |
| `config.properties` | MySQL URL/user/password and Ollama URL/model. |
| `schema.sql` | The database schema, for reference (the app creates it automatically). |

---

## 4. The database

One database (`jreview`) with one table:

```sql
CREATE TABLE IF NOT EXISTS reviews (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    text       TEXT        NOT NULL,
    verdict    VARCHAR(10) NOT NULL,  -- VERIFIED, SPAM or TOXIC
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

The SQL the app runs, all in `ReviewRepository`:

| Method | SQL |
|---|---|
| `createTableIfMissing()` | `CREATE TABLE IF NOT EXISTS reviews (...)` |
| `save(text, verdict)` | `INSERT INTO reviews (text, verdict) VALUES (?, ?)` |
| `findAll()` | `SELECT id, text, verdict, created_at FROM reviews ORDER BY id` |
| `countByVerdict()` | `SELECT verdict, COUNT(*) AS total FROM reviews GROUP BY verdict` |

Every method follows the same JDBC pattern: open a `Connection` with `DriverManager`, run one `PreparedStatement`, and let try-with-resources close everything. The `?` placeholders mean review text is never pasted into SQL, which prevents SQL injection.

You never have to create the database by hand: the JDBC URL contains `createDatabaseIfNotExist=true`, and `Main` runs `CREATE TABLE IF NOT EXISTS` on startup.

---

## 5. Request flow, step by step

1. `Main` loads `config.properties`, creates the objects, and creates the table if it is missing.
2. The menu shows options `1`, `2`, `3`, and `0`.
3. **Custom input:** you type one review. **JSON multiple inputs:** you paste an array and finish with an empty line.
4. `ReviewInputParser` validates the input and returns plain review string(s).
5. `ModerationService` sends the rules as a system prompt; `OllamaClient` posts one request per review.
6. Ollama answers `{"verdict":"TOXIC"}`; `ModerationService` turns it into `Verdict.TOXIC`.
7. `ReviewCli` prints the verdict, then `ReviewRepository.save(...)` inserts a row into MySQL.
8. **Show saved reviews** runs `SELECT` and a `GROUP BY` count and prints them as a table.

---

## 6. Moderation rules

The rule order is written directly into the system prompt sent to Ollama:

1. **TOXIC first** — harassment, hate, threats, or personal abuse.
2. **SPAM second** — promotions, affiliate links, giveaways, phishing, or fake content.
3. **VERIFIED otherwise** — a genuine first-hand opinion.

The prompt says: *“A negative review is still VERIFIED if it is a real experience.”*

Unknown labels do **not** become `VERIFIED`; the app shows an error and saves nothing, so a bad model answer cannot silently approve content.

---

## 7. The Ollama request

`OllamaClient` sends `POST http://localhost:11434/api/chat` with:

```json
{
  "model": "gemma4:12b",
  "messages": [
    { "role": "system", "content": "Classify this e-commerce review. ... Rules: ..." },
    { "role": "user", "content": "This product broke after two days." }
  ],
  "stream": false,
  "think": false,
  "format": {
    "type": "object",
    "properties": { "verdict": { "type": "string", "enum": ["VERIFIED", "SPAM", "TOXIC"] } },
    "required": ["verdict"]
  },
  "options": { "temperature": 0, "num_ctx": 1024 }
}
```

The `format` schema forces the answer to one of the three labels, and `temperature: 0` makes it repeatable.

---

## 8. Tech stack

| Choice | Why |
|---|---|
| Java 17+ | Standard LTS version; uses `record`, text blocks, and switch expressions. |
| JDBC + MySQL Connector/J | The standard, framework-free way for Java to talk to MySQL. |
| MySQL 8 | Stores every classified review. |
| `java.net.http.HttpClient` | Built into Java, so no HTTP library is needed. |
| Jackson (`jackson-databind`) | Reads and writes JSON. |
| Ollama | Runs a small model locally, with no API key. |
| JUnit 5 | Unit tests, using small hand-written fakes instead of a real database or model. |
| Maven wrapper (`mvnw`) | Builds the project even if Maven isn’t installed. |

---

## 9. Setup and run

### 1. Install and start MySQL

Install MySQL Server 8 (on Windows, the MySQL Installer from dev.mysql.com works) and remember the `root` password you set.

### 2. Tell JReview your MySQL password

Either edit `src/main/resources/config.properties`:

```properties
db.password=your_mysql_password
```

or set an environment variable (this keeps the password out of Git):

```powershell
$env:DB_PASSWORD = "your_mysql_password"
```

Any setting can be overridden this way: `db.url` → `DB_URL`, `ollama.model` → `OLLAMA_MODEL`, and so on.

### 3. Pull the model

```bash
ollama pull gemma4:12b
```

(`gemma4:12b` is about 8 GB. If it feels slow, pull a smaller model and set `ollama.model` / `OLLAMA_MODEL` to its name. `ollama list` shows what is installed.)

### 4. Run

```bash
./mvnw compile exec:java
```

On Windows PowerShell, use `.\mvnw.cmd compile exec:java`.

The database and table are created automatically on the first run.

---

## 10. Console reference

```text
1) Custom input
2) JSON multiple inputs
3) Show saved reviews
0) Exit
Choose an option:
```

### 1) Custom input

```text
Choose an option: 1
Review text: Broke after two days. Very disappointed.

Review:  Broke after two days. Very disappointed.
Verdict: VERIFIED — genuine first-hand opinion (positive or negative)
Saved to MySQL.
```

### 2) JSON multiple inputs

Paste a JSON array of objects with a non-blank `text` field (100 at most), then an empty line:

```text
Choose an option: 2
[
  {"text": "Great product"},
  {"text": "Click my link!"},
  {"text": "Anyone who bought this is an idiot."}
]

#    VERDICT    REVIEW
1    VERIFIED   Great product
2    SPAM       Click my link!
3    TOXIC      Anyone who bought this is an idiot.

Summary: 3 review(s) — VERIFIED 1, SPAM 1, TOXIC 1
Saved 3 review(s) to MySQL.
```

### 3) Show saved reviews

```text
Choose an option: 3

ID    VERDICT    SAVED AT            REVIEW
1     VERIFIED   2026-12-07 10:15:02 Broke after two days. Very disappointed.
2     VERIFIED   2026-12-07 10:16:40 Great product
3     SPAM       2026-12-07 10:16:41 Click my link!
4     TOXIC      2026-12-07 10:16:42 Anyone who bought this is an idiot.

Totals in MySQL: VERIFIED 2, SPAM 1, TOXIC 1
```

You can also check the data directly in the MySQL shell:

```sql
USE jreview;
SELECT * FROM reviews;
SELECT verdict, COUNT(*) FROM reviews GROUP BY verdict;
```

### Errors

```text
Error: Review text must not be blank.
Error: That is not valid JSON.
Ollama is unavailable. Is 'ollama serve' running with the model pulled?
Database error: ...
Cannot connect to MySQL: ...   (on startup)
```

Bad input returns you to the menu; it never ends the app.

---

## 11. Testing

```bash
./mvnw clean verify
```

Tests use small **fake** classes: an `OllamaClient` that always returns a fixed label, and a `ReviewRepository` that keeps rows in a Java `List`. That means tests need **neither Ollama nor MySQL**.

| Test | What it proves |
|---|---|
| `OllamaClientTest` | The request JSON has the model, schema, and flags; answers are parsed; malformed answers are rejected. |
| `ModerationServiceTest` | All three labels map correctly; unknown labels are rejected. |
| `ReviewInputParserTest` | Typed text and JSON arrays are parsed; bad input is rejected. |
| `ReviewCliTest` | Each menu option works, results are saved, the saved list is shown, and Ollama/database errors stay friendly. |

---

## 12. Explain this project in 5 minutes

> “JReview is a plain Java console app with no framework. `Main` reads a properties file and wires the objects together with `new`. The menu has three options: classify one typed review, classify a JSON array of reviews, or show what’s saved. The parser turns input into plain strings. The moderation service holds the rules — toxic first, spam second, verified otherwise — and the Ollama client sends one local HTTP request per review, with a JSON schema that forces one of three labels. Every result is inserted into a MySQL table through JDBC with a `PreparedStatement`, and option 3 reads it back with `SELECT` and a `GROUP BY` count. Tests use fake classes, so they need neither the model nor the database.”

---

## 13. Troubleshooting

| Problem | Likely cause | Fix |
|---|---|---|
| “Cannot connect to MySQL: Communications link failure” | MySQL is not running | Start the MySQL service (Windows: Services → MySQL80). |
| “Access denied for user 'root'” | Wrong password | Set `db.password` or `DB_PASSWORD`. |
| “Ollama is unavailable” | Ollama daemon is not running | Run `ollama serve` in another terminal. |
| Model-not-found error | Model not pulled | `ollama pull gemma4:12b`. |
| Classification is slow | Model too big for the GPU, or first load | Pull a smaller model and set `ollama.model` to it. |
