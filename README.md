# FinanceReportSearcher

A local financial report assistant built with Java 21, Spring Boot, Spring AI, H2, and Ollama.
Java calculates the ratios. Qwen explains the report using retrieved passages and conversation history. It uses the language explicitly requested in the latest question, or otherwise the language of that question.

## Run

Open Ollama. The application uses `qwen3.5:4b` for answers and `embeddinggemma` for embeddings.
If either model is missing, install it with `ollama pull MODEL_NAME`.

Start the application from this directory:

```powershell
.\run.ps1
```

Or run `FinanceReportSearcherApplication` in IntelliJ. The API listens on `http://localhost:8087`.
Java must be configured through `JAVA_HOME`; the script finds Maven on PATH or in IntelliJ.

Startup automatically loads 200 fictional reports from `src/main/resources/reports.json`.
Keep Ollama open and wait for the `Sample loading complete` log message. The application
saves each report in H2 and creates embeddings; it does not ask Qwen to generate answers
while loading. Progress is logged after every 25 reports. Loading can take time on the first run.

The dataset contains 40 companies with five annual periods (2022-2026), grouped into ten
business networks. Companies have named partners and related operating stories. Examples
include revenue growth, contraction, losses and recovery, liquidity pressure, high debt,
new businesses, suspended operations, and zero-denominator cases. All data is fictional.

List the loaded reports in another terminal:

```powershell
$reports = Invoke-RestMethod 'http://localhost:8087/api/reports'
$reports | Format-Table id, company, period
```

Select an ID and ask about that report without uploading another copy:

```powershell
.\demo.ps1 -Ask -ReportId 'REPORT-ID' -Question "What were the main operating risks?"
```

ID-based questions still search and remember only the selected report. Use `/api/questions`
for margin and growth questions across companies or reporting periods. Restarting recreates the
in-memory data with new IDs; global questions do not need those IDs.

To disable automatic loading, set `LOAD_SAMPLE_REPORTS=false` before starting the application.
Missing Ollama models or indexing failures stop startup; fix the connection/model and restart.

To upload the original single-report example manually:

```powershell
.\demo.ps1 -Ask -Question "Why did revenue increase?"
```

Continue with the printed report ID:

```powershell
.\demo.ps1 -Ask -ReportId 'REPORT-ID' -Question "Explain that more simply."
```

Omitting `-ReportId` uploads a new report and starts a separate conversation.

## Read the code in this order

| Step | Class | What to understand |
| --- | --- | --- |
| 1 | `ReportController` | Receives an HTTP request and calls a service. |
| 2 | `ReportService` | Coordinates report creation, reading, and question answering. |
| 3 | `ReportRepository` | Extends JpaRepository to save and read Report entities in H2. |
| 4 | `FinancialCalculator` | Calculates the ratios with BigDecimal. |
| 5 | `ReportAiService` | Indexes report text, retrieves sources, and calls Qwen. |
| 6 | `AiConfiguration` | Connects the models, vector store, and conversation memory. |

The Java files are under `src/main/java/dev/financereportsearcher`.
Request and response records define the JSON fields. Model records hold the application's data.
`ApiExceptionHandler` turns application exceptions into HTTP error responses.

## Saving a report

```text
ReportController.create
  -> ReportService.create
     -> ReportRepository.save
     -> ReportAiService.index
        -> ReportChunker.split
        -> vectorStore.add
```

`Report` is a JPA entity stored in the `reports` table. Its `Financials` record is
`@Embeddable`, and `@Embedded` stores the financial fields as columns in the same table.
`ReportRepository` extends `JpaRepository<Report, UUID>`; Spring Data provides `save`,
`findAll`, and `findById`, so there are no handwritten SQL queries or JSON conversions.
`findById` returns an Optional; the service raises a not-found error when it is empty.
Hibernate creates the table at startup and drops it on shutdown for this in-memory demo.
`TokenTextSplitter` divides the text with a target of 400 tokens per chunk. `ReportChunker`
adds the report ID and chunk number. Ollama's embedding model converts the chunks into
vectors, which `SimpleVectorStore` keeps for similarity search.

If indexing fails, `@Transactional` rolls back the SQL insert. Partial vector entries are
cleaned up separately; the two stores do not share a distributed transaction.

## Answering a question

```text
ReportController.ask
  -> ReportService.ask
     -> ReportRepository.findById
     -> FinancialCalculator.calculate
     -> ReportAiService.findSources
     -> ReportAiService.answer
```

`findSources` embeds the question and retrieves up to four passages, filtered by report ID.
`answer` calls Qwen. Its private `buildPrompt` method prepares the company, period,
passages, Java-calculated ratios, and question as one readable message.
`FinancialTools` lets the model request those same ratios through tool calling.
The response includes the answer, calculated metrics, and retrieved passages.

The report-aware `answer` call registers both `FinancialTools` and `ReportSearchTools`.
The model selects a tool from their descriptions and the question, and may call both for comparisons.
The selected report is context, not a restriction on cross-company searches.
Even with no retrieved passages, the question reaches the model so it can use the tools.
Missing narrative evidence must be reported rather than invented.
Tool execution is logged as `Tool called: getFinancialMetrics()` or
`Tool called: searchFinancialReports(company=..., sortBy=..., growingOnly=..., limit=...)`.
These logs show actual method execution, not a model's claim to have used a tool.

## General financial questions without a report ID

Send a POST request to `/api/questions`:

```json
{"question":"Hangi şirketlerin net kâr marjı en yüksek? İlk 5 şirketi göster."}
```

Other examples: `Hangi şirketlerin geliri büyüdü?` and `HarborPay şirketinin dönemlere göre marjlarını getir.`

The flow is deliberately simple:

```text
QuestionController -> ChatClient -> ReportSearchTools -> JpaRepository
```

`ReportSearchTools` is separate from the existing single-report `FinancialTools`.
It exposes one method, `searchFinancialReports`. The model chooses the company, sort order,
growth filter, and optional result limit through Spring AI tool calling.

Without a company, the tool compares each company's latest available period. With a full
or partial company name, it returns that company's periods. Java computes the ratios,
filters positive growth, and sorts margins or growth rates. Up to 40 compact rows are
returned to the model, with a match count before limiting. The model explains those results.
The ID-free endpoint returns `answer` and only offers the search tool because no current report is selected.
For both tools in one conversation, use `/api/reports/{id}/questions`; general questions there can search all companies.
The ID-free endpoint uses `MessageChatMemoryAdvisor` with the conversation ID `general`.
All ID-free questions in this local demo share that conversation; report-specific conversations remain separate.
Follow-up questions can refer to earlier messages without repeating the company name.
Company matching uses a case-insensitive name substring. Period ordering assumes consistent
period labels, as in the sample dataset's `YYYY annual` labels.

## Memory

`MessageWindowChatMemory` currently keeps up to 100 messages in RAM, as configured in
`AiConfiguration`. `MessageChatMemoryAdvisor` reads and updates that history automatically.
Report conversations use the report UUID, and ID-free questions use `general`. These histories stay separate.
The limit counts messages, not tokens; it does not increase Qwen's context window.

## API

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/health` | Checks the application, not the Ollama connection. |
| POST | `/api/analysis` | Calculates ratios without calling Ollama. |
| POST | `/api/reports` | Saves and indexes a report. |
| GET | `/api/reports` | Lists all reports with their IDs, companies, periods, and ratios. |
| GET | `/api/reports/{id}` | Returns report metadata and ratios. |
| POST | `/api/reports/{id}/questions` | Answers a question about that report. |
| POST | `/api/questions` | Uses the separate financial search tool without a report ID. |

Use `examples/report.json` to create a report. Send only its `financials` object to
`/api/analysis`. A question request is `{"question":"Why did revenue increase?"}`.

## Important details

- `application.yml` selects the models, Ollama address, and application port.
- `prompts/financial-report-system.txt` defines response instructions.
- `spring.jpa.hibernate.ddl-auto=create-drop` lets Hibernate create and drop the H2 tables.
- `reports.json` contains the 200 startup samples; `SampleReportLoader` reads it through `ReportService.create`.
- `app.load-sample-reports` controls automatic loading and defaults to true.
- H2, vectors, and conversation history are in memory and are lost on restart.
- The embedding splitter's token count need not match the models' own token counts.
- All amounts must use the same currency and scale. Zero denominators produce null and a note.
- The `metrics` field is the source for numerical results; generated explanations can be wrong.
- Source references such as `[1]` refer to retrieved passages; `[metrics]` refers to Java values.
- The demo accepts JSON text, not PDF files. Its sample data is fictional.
- This is a local demo without user authentication or user-level report authorization.
