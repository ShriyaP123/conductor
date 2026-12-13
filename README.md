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
You pick the AI provider per run (Claude or OpenAI); decorators add caching, retry
and a token/cost report. A React + TypeScript UI shows which agent was chosen and why, and MySQL
stores the history.

Team: Diksha Sahare, Sampada Hareshwar Patil, Shriya Pratapwar, Sushmita Chandrashekhar Hubli

## Architecture

    React + TypeScript (View)  --/api-->  Spring Boot REST (Controller)  -->  Orchestrator (Mediator)
         localhost:5173                       localhost:8080                       |
                                                                 TaskRouter (Strategy): which agent?
                                                                                   |
                                                                 the chosen agent, run as a Command
                                                                                   |
                                                                 TokenCounting(Retry(Caching(provider)))
                                                                                   |
                                                           ClaudeAdapter / OpenAIAdapter
         Run history, events and cost  <------------------------------------  MySQL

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
(the UI shows a yellow "In-memory" badge instead of a green "MySQL" badge).

## Step 2 - AI provider (an API key is required)
Conductor uses a real AI. Put at least one key in `secrets.properties` (Step 0)
BEFORE starting the backend; a provider is greyed out in the UI until its key is present, and with no key the UI says no provider is configured. Keys: Claude at
https://console.anthropic.com, OpenAI at https://platform.openai.com/api-keys (both need billing credit).

Real calls cost money. Each call is capped at 1,000 output tokens, and a run is now usually ONE call
(only the chosen agent runs). Models and per-million-token prices are in `application.properties`
(`conductor.claude.*`, `conductor.openai.*`); check your vendor's current prices.
Set "Stop if cost reaches (USD)" in the form's Advanced section while testing. The JUnit tests use a local fake AI server, so `mvn test` is free and needs no key.

### How the Conductor chooses the agent
`conductor.router` in `application.properties`:
- `keyword` (default): free, offline word matching ("write a Java function" -> Coder, "make a plan" -> Planner, anything else -> Researcher).
- `llm`: asks the selected provider to name the best agent (one extra short call, counted in the cost report). If the reply is unusable the keyword router decides.

You can always override it with the **Agent** dropdown in the UI.

## Several tasks in one request
A request such as "Summarize this pdf and write a java code to list the verbs" runs two agents (Summarizer, then Coder),
each on the provider you chose for it under Advanced. "and" only splits a request when both sides clearly ask for
different kinds of work ("Compare SQL and NoSQL" stays one task); "then", "next", "finally" and ";" always split.
At most 3 steps. The run page shows a numbered card per step with its provider and model, and the token and cost
report, live feed and history show the provider next to each agent.

## Working with a PDF
Click **Attach a PDF** under the request box, then leave the box empty to get a summary, or type a question
("What are the main risks in this document?"). The text is read on the backend (Apache PDFBox) and given to the
agent as material to work on, not as instructions. Limits: 10 MB per file, about 60,000 characters of text used
(longer PDFs are cut and you are told), no scanned or password-protected PDFs. The text is stored with the run,
so Replay uses the same PDF; deleting the run deletes it.

## Step 3 - Run the tests (optional)

    mvn test

63 JUnit tests cover the routers (including multi-step requests), routing to each agent, decorators (cache,
retry, token counting, budget limit), cancel, per-agent providers and usage, adapters (against a local stub
server, no internet needed), factories, the review chain, the command queue, events, PDF text extraction, and the repository.
The 4 MySQL repository tests run against a separate database `conductor_test` and are skipped when MySQL is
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
Leave **Agent** on *Auto-detect* and click the example links one by one:
1. **Research:** "Compare SQL and NoSQL databases" -> routed to the Researcher; the other five agent cards stay greyed out.
2. **Code:** "Write a Java function to reverse a string" -> routed to the Coder.
3. **Plan:** "Make a plan to learn Spring Boot in 4 weeks" -> Planner.
4. **Summarize:** "Summarize: ..." -> Summarizer. **Translate:** "Translate good morning into Spanish" -> Translator.
5. **Override:** change the Agent dropdown (for example force *Planner* on a research question).
6. **Review your own code:** paste your code and type "Review this code: ...". The Reviewer agent answers alone (no Coder). The Coder-then-Reviewer loop (Chain of Responsibility) is still in the backend and its tests, via the API option `review`, but the UI no longer offers it.
7. **Retry (Decorator):** proven by the JUnit tests (a provider that fails, then recovers). With a real provider, a temporary network or rate-limit error is retried automatically and shown as a yellow "retried" note.
8. **Caching (Decorator):** click **Replay this goal**. It finishes instantly with every call "served from cache" and $0.
9. **Real AI:** after setting a key, pick *Claude* or *OpenAI* and watch real token counts and cost.
10. **History:** click an old run in the right-hand panel; it shows the chosen agent, events and cost (stored in MySQL).
11. **Several steps:** "Research how solar panels work, then write a Python function to model them" -> only the Researcher and then the Coder work; the answer has one section per agent.
12. **Cancel:** start a run with a longer request and click **Cancel run**; it stops before the next AI call and ends as CANCELLED.
13. **Delete:** click **Delete** next to a finished run in the history (a running one must be cancelled first).
14. **Budget:** open *Advanced*, set *Stop at (tokens)* to 50 and run "Make a plan, then write code, then summarize it"; the run ends as STOPPED with the reason in the feed. With Claude or OpenAI use *Stop at (USD)*.
15. **Provider per agent:** in *Advanced* choose, for example, *OpenAI* for the Planner and *Claude* for the Coder; the cost report shows each agent separately.
16. **Per-agent report:** the "Token and cost report" has a table with tokens, cost, calls, cache hits and retries for each agent.

## REST API
| Method | URL                    | Purpose |
|--------|------------------------|---------|
| GET    | /api/health            | status + storage type (mysql / memory) |
| GET    | /api/providers         | providers and whether each is available |
| GET    | /api/agents            | the agent types the Conductor can route to |
| POST   | /api/runs              | body `{"goal":"...","provider":"claude","agent":"auto","review":false}` -> `{"id":1}` |
| POST   | /api/runs/{id}/replay  | run the same goal, provider and agent again |
| GET    | /api/runs              | last 50 runs (with agent and cost) |
| GET    | /api/runs/{id}         | one run with events, usage and usage per agent |
| GET    | /api/runs/{id}/stream  | server-sent events: pushes the run as it changes (event "update"), then "end" |
| POST   | /api/runs/{id}/cancel  | stop a running run before its next AI call (status CANCELLED) |
| DELETE | /api/runs/{id}         | delete a finished run and its events (409 if still running) |

`agent` is `"auto"` (default) or one of: planner, researcher, coder, reviewer, summarizer, translator.
Optional extra fields on `POST /api/runs`: `"agentProviders":{"planner":"openai","coder":"claude"}` (provider per agent),
`"maxCostUsd":0.05` and `"maxTokens":5000` (the run stops with status STOPPED when a limit is reached).

## CLI only (no UI, no MySQL)
Set `ANTHROPIC_API_KEY` or `OPENAI_API_KEY` as an environment variable first (the CLI does not read `secrets.properties`).

    mvn compile exec:java
    mvn compile exec:java -Dexec.args="Write a Java function to reverse a string"

## Project structure

    src/main/java/com/conductor/
      App.java            CLI entry point
      llm/                LLMClient (Strategy), ClaudeAdapter + OpenAIAdapter (Adapter), LLMClientFactory (Factory),
                          RunClients (one client per agent), RunControl (cancel),
                          decorator/ CachingClient, RetryClient, TokenCountingClient, BudgetLimitClient (Decorator)
      agent/              Agent, AbstractAgent (Template Method), 6 agents, AgentFactory (Factory)
      core/               Orchestrator (Mediator), Command / TaskCommand / TaskQueue (Command),
                          router/ TaskRouter, KeywordRouter, LLMRouter (Strategy),
                          chain/ Handler, AgentHandler, ReviewHandler (Chain of Responsibility)
      event/              EventBus, EventListener, ConsoleView (Observer)
      persistence/        RunRepository (Repository/DAO), MySqlRunRepository, InMemoryRunRepository, Models
      api/                ApiApplication, RunController (MVC Controller), RunService, DatabaseListener (Observer)
    src/test/java/        JUnit 5 tests
    frontend/src/         React + TypeScript UI (MVC View)
    Milestone1_Conductor.pdf, Milestone2_Conductor.pdf

## Design patterns (11)
Strategy, Template Method, Factory, Observer, Mediator, Repository (DAO), MVC (Milestone 1);
Decorator, Adapter, Command, Chain of Responsibility (Milestone 2). Strategy is used twice:
for the AI provider and for the task router.

## Troubleshooting
- **Access denied for user 'root'** - wrong password in `application.properties`.
- **Everything goes to the Researcher** - the request had no coding/planning/etc. words; rephrase it ("Write a Java function ...") or choose the agent in the dropdown.
- **Claude / OpenAI greyed out in the dropdown** - the API key variable was not set in the terminal that started the backend; set it and restart.
- **Run FAILED with "API error 401/429"** - bad key or rate limit; the run page shows the message.
- **Port 8080 or 5173 in use** - close the other program, or change `server.port` / `vite.config.ts`.
- **UI says "Backend offline"** - start Step 4 first and keep that terminal open.
- **`npm` not found** - install Node.js from nodejs.org and reopen the terminal.
