# FinanceReportSearcher

A local financial report assistant built with Java 21, Spring Boot, Spring AI, Ollama,
Spring Data JPA, H2, and an external MCP exchange rate service.

## Run

Install Java 21 and Maven, set `JAVA_HOME`, and keep Ollama open with these models:

```powershell
ollama pull qwen3.5:4b
ollama pull embeddinggemma
.\run.ps1
```

You can also run `FinanceReportSearcherApplication` in IntelliJ.
The app listens on http://localhost:8087. Internet access is needed for the MCP connection.
Startup loads 200 fictional reports from `reports.json` and creates their embeddings.
Wait for `Sample loading complete`. Set `LOAD_SAMPLE_REPORTS=false` to skip loading.

## API

There is one controller (`QuestionController`) and one application endpoint:

```text
POST /api/questions
```

Send only `{"question":"Your question"}`. A report UUID can be included in the question text; no separate ID field is used.
The same model call always registers `.tools(reportMetricsTools, companyComparisonTools, exchangeRateTools)`.
The model chooses the tool; no controller or URL chooses between report search and exchange rates.
Reports are supplied by the startup loader rather than upload/list endpoints.

```bash
curl --request POST "http://localhost:8087/api/questions" \
  --header "Content-Type: application/json" \
  --data-raw '{"question":"Which 5 companies have the highest net profit margins? Answer in Turkish."}'
```

Other questions: "Show HarborPay margins across all periods", "Which companies grew?",
"What is the latest USD/TRY reference rate?", and "What did I ask before?".
The answer language follows an explicit language request or the latest question's language.

## Code map

All Java files are under `src/main/java/dev/financereportsearcher`.

| Folder | Responsibility |
| --- | --- |
| `report` | The question endpoint, report storage, search, RAG retrieval, and sample loading. |
| `financial` | Financial data and Java ratio calculations. |
| `ai/config` | One ChatClient, vector store, and memory configuration. |
| `ai/service` | Text splitting, indexing, and model calls. |
| `ai/tool` | Small tools the model can choose from. |
| `exchangerate` | MCP rate lookup and returned data. |
| `shared` | HTTP error handling. |

Read `QuestionController`, `ReportAiService`, `AiConfiguration`, and the tool classes first.
Then read `ReportService`, `ReportRepository`, `ReportChunker`, and `FinancialCalculator`.

## How it works

Saving samples: `SampleReportLoader -> ReportService.create -> repository.save + ReportAiService.index`.
`ReportChunker` uses `TokenTextSplitter` with a target of 400 tokens. Each chunk keeps the
report ID and a chunk number. EmbeddingGemma embeds the chunks for `SimpleVectorStore`.
H2 stores the original text and financial fields; the vector store supports semantic retrieval.
Failed indexing rolls back the SQL insert and attempts to remove partially added vectors.

Every question: `QuestionController -> ReportAiService.ask -> callModel`.
All questions share the general conversation and offer all three tools. The model extracts a report ID from the question when one is given.
RAG runs inside the two report tools, not as a separate AI tool.
Both delegate to `ReportSearchService`, which gets SQL metrics and asks `ReportRetrievalService`
for relevant passages. ID lookup restricts retrieval to one report. Company search first selects,
filters, sorts and limits reports, then retrieves passages only from those returned report IDs.
An empty SQL result returns no passages, so unrelated reports cannot enter the result.
The response contains report metrics and a `sources` list; both go back to the model before it answers.

Retrieval embeds the user question and searches SimpleVectorStore for up to four passages
without a minimum similarity threshold inside the selected reports. Metadata includes report ID, company, period and chunk number.
The HTTP response remains `{"answer":"..."}`. `AiConfiguration` supplies one ChatClient,
memory advisor and system prompt. `ReportAiService.callModel` is the single model call.

## Tool selection

| Tool | Used for |
| --- | --- |
| `getReportMetricsById` | Get one report, calculated ratios and RAG passages by a UUID in the question or history. |
| `searchCompanyMetrics` | Company history, ratios, comparisons and RAG passages for risks, events and explanations without report IDs. |
| `getUsdTryRate` | The latest available USD/TRY reference rate. |

The model chooses tools using their descriptions and the question. No keyword router is used. Tool selection and answer accuracy depend on the model; inspect `Tool called:` logs to verify actual calls.
A report ID does not restrict general company searches; the model may call multiple tools.
`Tool called:` console entries show actual tool execution and search parameters.

`CompanyComparisonTools` only describes the AI tool, logs the call, and delegates to `ReportSearchService`.
The service loads Java-calculated margins and growth, filters by company or selects each company's
latest period, optionally keeps positive growth, sorts, and returns up to 40 compact rows.
`matchedCount` counts matches before limiting. Company matching ignores case and supports
partial names. Period ordering assumes consistent labels such as `2026 annual`.

## Conversation memory

`MessageWindowChatMemory` keeps up to 6 messages in RAM.
`MessageChatMemoryAdvisor` adds earlier messages before a model call and saves the exchange.
All questions share the `general` conversation in this local demo. A report ID in a
question filters the selected tool lookup; it does not switch the conversation. Restarting clears them.
The message limit does not increase the model's 8192-token context window.

## Exchange rates through MCP

```text
Qwen -> ExchangeRateTools -> ExchangeRateService
     -> MCP get_rates(base=USD, quotes=TRY) -> Frankfurter
```

The MCP starter connects to https://mcp.frankfurter.dev/ using the settings in `application.yml`.
`ExchangeRateService` uses the single configured client, calls the remote `get_rates` tool,
and reads the returned JSON. `ExchangeRate` contains the date, base, quote, rate, and source.
Our wrapper tool is registered explicitly; automatic exposure of every remote tool is disabled.
The WebFlux transport handles the server's unsupported SSE GET channel by continuing in
request-response mode. No API key, second local server, or Docker is needed.

Ask for the dollar rate through the same `/api/questions` endpoint.
The rate is a published reference rate, not a live bank buy/sell quote; always check its date.

## Data and calculations

The 200 sample reports cover 40 fictional companies and five annual periods (2022-2026).
H2, embeddings, and conversation history are in memory and are lost on restart; report IDs change.
Financial ratios use BigDecimal with two-decimal rounding. Zero denominators return null and a note.
All amounts within one report must use the same currency. Java calculates; the model explains.
Retrieved passages are cited as `[1]`, `[2]`, etc.; report ratios are cited as `[metrics]`.
Sample report content is loaded from JSON; the API accepts questions, not PDF uploads. Generated answers can still be incorrect.

`demo.ps1 -Question 'Your question'` sends a question to the single endpoint.
No separate report ID argument is used; a UUID can be part of the question text.

References: https://frankfurter.dev/mcp/ and
https://docs.spring.io/spring-ai/reference/1.1/api/mcp/mcp-client-boot-starter-docs.html

To find an ID, ask: "Show HarborPay Networks reports with their IDs".
Then ask: "What are the financial ratios for report REPORT-UUID?" using the returned UUID.
Search results include IDs. IDs change after restarting because reports are stored in memory.
`ReportMetricsTools` delegates the ID lookup to `ReportSearchService`; it does not query JPA itself.
All three tools are always offered together; there is no controller-level ID routing.

RAG example: `{"question":"Why did HarborPay Networks revenue change in 2026? Cite report sources."}`.
The logs show the selected report tool followed by `RAG search: reportCount=..., question=...`.
Flow: question -> report tool -> ReportSearchService -> SQL metrics + ReportRetrievalService
-> vector store passages -> one combined tool result -> model answer.
For one report, include its UUID in the question. For general report-text searches, no ID is needed.

The prompt is kept short and the memory window is six messages to limit context growth. Temperature is zero. RAG logs include the number of returned passages.

Company searches accept an optional period/year filter before selecting and limiting reports, restricting the results to the requested period when the model supplies that filter.

Thinking is enabled with a 2048-token output budget for tool reasoning and answers. Responses may take longer than with thinking disabled.

The original question is passed to report tools through Spring AI ToolContext, not generated again by the model.

Each question goes through one ChatClient call in application code. There is no manual retry
loop, tool-call flag, memory rollback, or keyword routing. Spring AI handles the normal
tool execution and continuation. ToolContext carries only the original question for RAG.
Questions are sent directly with `.user(question)`. MessageChatMemoryAdvisor supplies and updates conversation history automatically; the application does not parse or reinsert earlier questions.
