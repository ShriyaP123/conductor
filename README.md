# Conductor: Multi-Agent AI Task Orchestrator - Group 6 (Final Submission)

Conductor is a router for a team of specialized AI agents. You say what you need and the
Conductor sends the request to the ONE agent that fits it:

| If you ask for...                | the Conductor uses the... |
|----------------------------------|---------------------------|
| research / an explanation        | Researcher                |
| code                             | Coder                     |
| a plan or steps                  | Planner                   |
| a summary                        | Summarizer                |
| a translation                    | Translator                |
| a check of something you wrote   | Reviewer                  |

There is no fixed pipeline: only the agent that is needed does any work. If a request clearly has
several steps ("research X, then write the code"), the Conductor runs just those agents, in that order
(at most 3). To have your own code reviewed, paste it and ask
for a review: the Reviewer agent handles it on its own.
You pick the AI provider per run (Claude or OpenAI), or a different one for each agent; decorators add caching, retry,
a budget limit and a token/cost report. You can attach a PDF or paste screenshots to a request. A React + TypeScript UI
shows which agent and provider handled each step, and MySQL stores the run history.

Team: Diksha Sahare, Sampada Hareshwar Patil, Shriya Pratapwar, Sushmita Chandrashekhar Hubli

## Presentation Video Link
https://northeastern-my.sharepoint.com/:v:/g/personal/hubli_s_northeastern_edu/IQAp1tVO_zhLTbFDLS1XO3VpATTOb_5f4iwzqYv_sv6Gljc?nav=eyJyZWZlcnJhbEluZm8iOnsicmVmZXJyYWxBcHAiOiJTdHJlYW1XZWJBcHAiLCJyZWZlcnJhbFZpZXciOiJTaGFyZURpYWxvZy1MaW5rIiwicmVmZXJyYWxBcHBQbGF0Zm9ybSI6IldlYiIsInJlZmVycmFsTW9kZSI6InZpZXcifX0%3D&e=Xj8Go4

## Architecture

    Browser: React + TypeScript (View), localhost:5173
        |   POST /api/documents (PDF) -> PdfTextExtractor returns the text, nothing is stored yet
        |   POST /api/runs  (request, provider, per-agent providers, limits, PDF text, images)
        v                                                    ^ live updates (server-sent events) and GET /api/runs
    RunController (Controller), localhost:8080               |
        v                                                    |
    RunService: starts the run on a background thread        |
        v   LLMClientFactory builds one client stack per agent for this run
    Orchestrator (Mediator)
        |-- TaskRouter (Strategy): which agent(s)? usually 1, at most 3 steps
        |-- for each step: AgentHandler (Chain) -> TaskCommand (Command) -> the Agent (Template Method)
        |-- every step publishes events ---------> EventBus (Observer) --> DatabaseListener --> RunRepository (Repository)
        v                                                                                          |
    The agent's client stack (Decorator), outermost first:                                       MySQL (or memory)
        ImageAttaching > BudgetLimit > TokenCounting > Retry > Caching
        v
    ClaudeAdapter or OpenAIAdapter (Adapter)  ->  Anthropic or OpenAI API

The live stream and `GET /api/runs` read what the DatabaseListener saved in the repository. The browser never talks to the AI directly. API keys stay on the backend (`secrets.properties`).

## Requirements
| Tool     | Version | Check with      |
|----------|---------|-----------------|
| Java JDK | 17+     | `java -version` |
| Maven    | 3.8+    | `mvn -v`        |
| Node.js  | 18+     | `node -v`       |
| MySQL    | 8+      | MySQL Workbench or `mysql --version` |

## Step 0 - Your secrets file (passwords and API keys)
Passwords and API keys are NEVER stored in the committed files, so they stay private on GitHub. They live
in one local file, `secrets.properties`, which is listed in `.gitignore` and is never committed.

    cp secrets.properties.example secrets.properties        (Windows cmd: copy secrets.properties.example secrets.properties)

Open `secrets.properties` (next to `pom.xml`) and fill in what you have:

    conductor.db.password=your-mysql-password
    conductor.claude.api-key=sk-ant-...          (optional)
    conductor.openai.api-key=sk-...              (optional)

Run Maven from the project folder (where this file is) so it finds `secrets.properties`. Environment variables
`CONDUCTOR_DB_PASSWORD`, `ANTHROPIC_API_KEY` and `OPENAI_API_KEY` work too and are the alternative for servers.
Never paste a key into `application.properties`, the UI, a screenshot or a chat. A JUnit test
(`ConfigSafetyTest`) fails if a key or password is ever put into a committed config file.

## Step 1 - MySQL
Make sure the MySQL 8 server is running and that `conductor.db.password` in `secrets.properties` is YOUR MySQL
root password (the user defaults to `root`; change it with `conductor.db.user` in `secrets.properties`).

The database `conductor` and its tables are created automatically. A database created by an earlier
version is upgraded automatically (new columns are added).
If MySQL is unreachable the backend still starts and keeps history in memory
(the UI shows a yellow "In-memory only" badge at the top right; with MySQL connected no badge is shown, and `/api/health` reports `"storage":"mysql"`).

## Step 2 - AI provider (an API key is required)
Conductor uses a real AI. Put at least one key in `secrets.properties` (Step 0)
BEFORE starting the backend; a provider is greyed out in the UI until its key is present, and with no key the UI says no provider is configured. Keys: Claude at
https://console.anthropic.com, OpenAI at https://platform.openai.com/api-keys (both need billing credit).

Real calls cost money. Each call is capped at 1,000 output tokens, and a run is now usually ONE call
(only the chosen agent runs). Models and per-million-token prices are in `application.properties`
(`conductor.claude.*`, `conductor.openai.*`); check your vendor's current prices.
Set a cost limit under **Advanced options** (next to the Run button) while testing. The JUnit tests use a local fake AI server, so `mvn test` is free and needs no key.

### How the Conductor chooses the agent
`conductor.router` in `application.properties`:
- `keyword` (default): free, offline word matching ("write a Java function" -> Coder, "make a plan" -> Planner, anything else -> Researcher).
- `llm`: asks the selected provider to name the best agent (one extra short call, counted in the cost report). If the reply is unusable the keyword router decides.

You can always override it with the **Agent** button under the request box (Auto, or one specific agent).

## Several tasks in one request
A request such as "Summarize this pdf and write a java code to list the verbs" runs two agents (Summarizer, then Coder),
each on the provider you chose for it under **Advanced options**. "and" only splits a request when both sides clearly ask for
different kinds of work ("Compare SQL and NoSQL" stays one task); "then", "next", "finally" and ";" always split.
At most 3 steps. The run page shows a numbered card per step with its provider and model, and the token and cost
report, live feed and history show the provider next to each agent.

## Screenshots and images
Paste a screenshot into the request box (Ctrl + V), drop an image on it, or use the **Attach** button inside the box. Up to 4 images (PNG, JPEG,
GIF or WebP) appear as thumbnails inside the box and are sent to the AI with the request, so you can ask "What does
this error mean?". They are shrunk in the browser first to save tokens. Both Claude and gpt-4o-mini can read images.
Images are stored with the run, so Replay uses them again.

## Working with a PDF
Click **Attach** inside the request box (or drop the PDF on it). It appears as a chip in the box. Then say what you want, for example "Summarize this document" or
"What are the main risks in this document?"; with no text, a PDF is summarized and an image is described. The text is read on the backend (Apache PDFBox) and given to the
agent as material to work on, not as instructions. Limits: 10 MB per file, about 60,000 characters of text used
(longer PDFs are cut and you are told), no scanned or password-protected PDFs. The text is stored with the run,
so Replay uses the same PDF; deleting the run deletes it.

## Step 3 - Run the tests (optional)

    mvn test

73 JUnit tests cover the routers (including multi-step requests), routing to each agent, decorators (cache,
retry, token counting, budget limit), cancel, per-agent providers and usage, adapters (against a local stub
server, no internet needed), factories, the review chain, the command queue, events, PDF text extraction, images, a whole two-provider run against a fake AI server, and the repository.
The 6 MySQL repository tests run against a separate database `conductor_test` and are skipped when MySQL is
not running. To run them, start MySQL (Step 1) and, if your password is not `root`:

    set CONDUCTOR_TEST_DB_PASSWORD=your-mysql-password        (Windows cmd; in Git Bash: export CONDUCTOR_TEST_DB_PASSWORD=your-mysql-password)
    mvn test

## Step 4 - Backend (terminal 1, project root)

    mvn spring-boot:run

Wait for `Started ApiApplication`. Check http://localhost:8080/api/health - it should show
`"storage":"mysql"`.

## Step 5 - Frontend (terminal 2)

    cd frontend
    npm install
    npm run dev

Open http://localhost:5173.

## What to try in the UI
Leave **Agent** on *Auto (recommended)* and type each request into the box, then click **Run**:
1. **Research:** "Compare SQL and NoSQL databases" -> routed to the Researcher; only that agent works.
2. **Code:** "Write a Java function to reverse a string" -> routed to the Coder.
3. **Plan:** "Make a plan to learn Spring Boot in 4 weeks" -> Planner.
4. **Summarize:** "Summarize: ..." -> Summarizer. **Translate:** "Translate good morning into Spanish" -> Translator.
5. **Override:** click the **Agent** button under the box and force, for example, *Planner* on a research question.
6. **Review your own code:** paste your code and type "Review this code: ...". The Reviewer agent answers alone (no Coder). The Coder-then-Reviewer loop (Chain of Responsibility) is still in the backend and its tests, via the API option `review`, but the UI no longer offers it.
7. **Retry (Decorator):** proven by the JUnit tests (a provider that fails, then recovers). With a real provider, a temporary network or rate-limit error is retried automatically and shown as a yellow "retried" note.
8. **Caching (Decorator):** click **Run again** on a finished run. It finishes instantly with every call "served from cache" and $0.
9. **Real AI:** use the **Model** button to pick *Claude* or *OpenAI* and watch real token counts and cost.
10. **Run History:** click an old run in the left-hand panel; it shows the steps, the answer, events and cost (stored in MySQL). Each badge shows an agent and its provider.
11. **Several steps:** "Research how solar panels work, then write a Python function to model them", or "Summarize this pdf and write a java code to list the verbs" -> only those agents work, in order; the answer has one section per agent with its provider.
12. **Cancel:** start a run with a longer request and click **Cancel run**; it stops before the next AI call and ends as Cancelled.
13. **Delete:** click the **x** next to a finished run in the history; a message names the request before it is removed (a running one must be cancelled first).
14. **Budget:** click **Advanced options** (right of the Run button), set *Tokens* to 50 and run "Make a plan, then write code, then summarize it"; the run ends as Stopped with the reason in the feed. With Claude or OpenAI use *Cost* in dollars.
15. **Provider per agent:** in **Advanced options** choose, for example, *OpenAI* for the Summarizer and *Claude* for the Coder; the step cards, the answer sections and the cost report show which provider each agent used.
16. **Per-agent report:** the "Token and cost report" has a table with provider, tokens, cost, calls, cache hits and retries for each agent, plus a total row.
17. **Edit and run:** click an old run in Run History, then **Edit and run**. Its prompt goes back into the request box, with its PDF and images as chips (click x to drop one). Change the text and click **Run**. **Run again** repeats the same prompt unchanged.
18. **PDF and screenshots:** attach a PDF or paste a screenshot (see the sections above).

## REST API
| Method | URL                    | Purpose |
|--------|------------------------|---------|
| GET    | /api/health            | status + storage type (mysql / memory) |
| GET    | /api/providers         | providers and whether each is available |
| GET    | /api/agents            | the agent types the Conductor can route to |
| POST   | /api/documents         | upload a PDF (multipart field `file`) -> its name, pages, size and extracted `text` (not stored) |
| POST   | /api/runs              | body `{"goal":"...","provider":"claude","agent":"auto","review":false}` -> `{"id":1}` |
| POST   | /api/runs/{id}/replay  | run the same goal again (Conductor routes it again; agents you picked yourself, per-agent providers, the PDF and images are kept) |
| GET    | /api/runs              | last 50 runs (with agent and cost) |
| GET    | /api/runs/{id}         | one run with events, usage and usage per agent |
| GET    | /api/runs/{id}/stream  | server-sent events: pushes the run as it changes (event "update"), then "end" |
| POST   | /api/runs/{id}/cancel  | stop a running run before its next AI call (status CANCELLED) |
| DELETE | /api/runs/{id}         | delete a finished run and its events (409 if still running) |

`agent` is `"auto"` (default) or one of: planner, researcher, coder, reviewer, summarizer, translator.
Optional extra fields on `POST /api/runs`: `"agentProviders":{"planner":"openai","coder":"claude"}` (provider per agent),
`"maxCostUsd":0.05` and `"maxTokens":5000` (the run stops with status STOPPED when a limit is reached),
`"documentName"` and `"document"` (the text returned by `/api/documents`) and `"images":[{"mediaType":"image/jpeg","data":"<base64>"}]` (up to 4).
The goal may be empty when a document or image is attached. `"reuseFrom":12` with `"reuseDocument"` and `"reuseImages"` (true/false) keeps the PDF and images of run 12 ("Edit and run").

## CLI only (no UI, no MySQL)
Set `ANTHROPIC_API_KEY` or `OPENAI_API_KEY` as an environment variable first (the CLI does not read `secrets.properties`).

    mvn compile exec:java
    mvn compile exec:java -Dexec.args="Write a Java function to reverse a string"

## Project structure

    src/main/java/com/conductor/
      App.java            CLI entry point
      document/           PdfTextExtractor (reads PDFs with Apache PDFBox)
      llm/                LLMClient (Strategy), ClaudeAdapter + OpenAIAdapter (Adapter), LLMClientFactory (Factory),
                          RunClients (one client per agent), RunControl (cancel),
                          decorator/ CachingClient, RetryClient, TokenCountingClient, BudgetLimitClient,
                          ImageAttachingClient (Decorator); ImageData (pictures sent with a request)
      agent/              Agent, AbstractAgent (Template Method), 6 agents, AgentFactory (Factory)
      core/               Orchestrator (Mediator), Command / TaskCommand / TaskQueue (Command),
                          router/ TaskRouter, KeywordRouter, LLMRouter (Strategy),
                          chain/ Handler, AgentHandler, ReviewHandler (Chain of Responsibility)
      event/              EventBus, EventListener, ConsoleView (Observer)
      persistence/        RunRepository (Repository/DAO), MySqlRunRepository, InMemoryRunRepository, Models
      api/                ApiApplication, RunController (MVC Controller), RunService, DatabaseListener (Observer)
    src/test/java/        JUnit 5 tests
    frontend/src/         React + TypeScript UI (MVC View): GoalForm (request box, attachments, pickers, Advanced
                          options popup), AgentPanel (step cards), AnswerPanel, UsagePanel, LiveFeed, RunHistory (Run History)
    Milestone1_Conductor.pdf, Milestone2_Conductor.pdf

## Design patterns (11) and where they are
Paths are under `src/main/java/com/conductor/` unless noted. Milestone 1 patterns are marked M1, Milestone 2 patterns M2.

| # | Pattern | Where | What it does in Conductor |
|---|---------|-------|---------------------------|
| 1 | **Strategy** (M1) | `llm/LLMClient`; `core/router/TaskRouter` with `KeywordRouter` and `LLMRouter` | Two families of interchangeable algorithms: which AI provider answers, and how a request is routed to an agent. Used twice. |
| 2 | **Template Method** (M1) | `agent/AbstractAgent` and the 6 agents (`PlannerAgent`, `ResearcherAgent`, `CoderAgent`, `ReviewerAgent`, `SummarizerAgent`, `TranslatorAgent`) | `handle()` is the fixed recipe (build request, call AI, clean up); each agent only supplies its role prompt. |
| 3 | **Factory** (M1) | `agent/AgentFactory`; `llm/LLMClientFactory` | One builds an agent from its type name; the other builds each agent's provider client stack for a run. |
| 4 | **Observer** (M1) | `event/EventBus`, `EventListener`, `ConsoleView`; the `DatabaseListener` inside `api/RunService` | Agents publish events (chosen, started, done, retry...); the console, the database and the live stream to the UI subscribe. |
| 5 | **Mediator** (M1) | `core/Orchestrator` | The Conductor. Agents never talk to each other; the Orchestrator routes the request, runs the agents in order and collects the answer. |
| 6 | **Repository / DAO** (M1) | `persistence/RunRepository` with `MySqlRunRepository` and `InMemoryRunRepository` | The rest of the app does not know where run history is stored (MySQL, or memory when MySQL is down). |
| 7 | **MVC** (M1) | Model: `persistence/Models`; Controller: `api/RunController` (+ `RunService`); View: `frontend/src` | Data records, REST controller, and the React UI. |
| 8 | **Decorator** (M2) | `llm/decorator/`: `CachingClient`, `RetryClient`, `TokenCountingClient`, `BudgetLimitClient`, `ImageAttachingClient` (base: `LLMClientDecorator`) | Wrappers stacked around any provider: cache answers, retry failures, count tokens and cost, stop at a budget, attach pasted images. Stack per agent: `BudgetLimit(TokenCounting(Retry(Caching(provider))))`. |
| 9 | **Adapter** (M2) | `llm/ClaudeAdapter`, `llm/OpenAIAdapter` | Convert our `LLMRequest`/`LLMResponse` (text and images) to and from each vendor's JSON, so agents never see vendor formats. |
| 10 | **Command** (M2) | `core/Command`, `TaskCommand`, `TaskQueue`, `TaskResult` | Each agent run is a command put on a queue, which logs it and lets a run be repeated. |
| 11 | **Chain of Responsibility** (M2) | `core/chain/Handler`, `AgentHandler`, `ReviewHandler` (with `WorkContext`) | A coding step can pass to a review step that either approves or sends the code back to the Coder. The UI no longer offers it, but the backend option `review` and its tests remain. |

Where the patterns are tested: `RouterTest` (Strategy), `OrchestratorTest` (Mediator, Command, Chain), `DecoratorTest`,
`RunLimitsTest` and `ImageSupportTest` (Decorator), `AdapterTest` (Adapter), `FactoryTest` (Factory),
`RunRepositoryContract` with its in-memory and MySQL tests (Repository), `RunServiceTest` (several patterns together).

## Troubleshooting
- **Access denied for user 'root'** - wrong `conductor.db.password` in `secrets.properties`.
- **Everything goes to the Researcher** - the request had no coding/planning/etc. words; rephrase it ("Write a Java function ...") or choose the agent with the **Agent** button.
- **Claude / OpenAI greyed out in the Model menu** - its API key is missing from `secrets.properties` (or the environment variable); add it and restart the backend.
- **Run FAILED with "API error 401/429"** - bad key or rate limit; the run page shows the message.
- **Port 8080 or 5173 in use** - close the other program, or change `server.port` / `vite.config.ts`.
- **UI says "Backend offline"** - start Step 4 first and keep that terminal open.
- **`npm` not found** - install Node.js from nodejs.org and reopen the terminal.
