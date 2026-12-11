# Conductor: Multi-Agent AI Task Orchestrator - Group 6 (Milestone 2)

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

There is no fixed pipeline: only the agent that is needed does any work. For coding requests you can
optionally let the Reviewer check the code; if it rejects, the code goes back to the Coder.
You pick the AI provider per run (mock, flaky mock, Claude or OpenAI); decorators add caching, retry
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
                                                           mock / flaky / ClaudeAdapter / OpenAIAdapter
         Run history, events and cost  <------------------------------------  MySQL

## Requirements
| Tool     | Version | Check with      |
|----------|---------|-----------------|
| Java JDK | 17+     | `java -version` |
| Maven    | 3.8+    | `mvn -v`        |
| Node.js  | 18+     | `node -v`       |
| MySQL    | 8+      | MySQL Workbench or `mysql --version` |

## Step 1 - MySQL
Make sure the MySQL server is running. Open `src/main/resources/application.properties` and set
YOUR MySQL username and password:

    conductor.db.user=root
    conductor.db.password=1608

The database `conductor` and its tables are created automatically. A database created by an earlier
version is upgraded automatically (new columns are added).
If MySQL is unreachable the backend still starts and keeps history in memory
(the UI shows a yellow "In-memory" badge instead of a green "MySQL" badge).

## Step 2 - Optional: real AI providers
The mock and flaky providers need nothing. To enable real AI, set an API key BEFORE starting the
backend (the provider is greyed out in the UI until a key is present).

PowerShell:

    $env:ANTHROPIC_API_KEY = "sk-ant-..."
    $env:OPENAI_API_KEY = "sk-..."

macOS / Linux:

    export ANTHROPIC_API_KEY=sk-ant-...
    export OPENAI_API_KEY=sk-...

Real calls cost money. Each call is capped at 1,000 output tokens, and a run is now usually ONE call
(only the chosen agent runs). Models and per-million-token prices are in `application.properties`
(`conductor.claude.*`, `conductor.openai.*`); check your vendor's current prices.
Develop with the mock provider and use a real one only for the demo.

### How the Conductor chooses the agent
`conductor.router` in `application.properties`:
- `keyword` (default): free, offline word matching ("write a Java function" -> Coder, "make a plan" -> Planner, anything else -> Researcher).
- `llm`: asks the selected provider to name the best agent (one extra short call, counted in the cost report). If the reply is unusable the keyword router decides.

You can always override it with the **Agent** dropdown in the UI.

## Step 3 - Run the tests (optional)

    mvn test

29 JUnit tests cover the routers, routing to each agent, decorators, adapters (against a local stub
server, no internet needed), factories, the review chain, the command queue and events.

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
6. **Review loop (Chain of Responsibility):** on a coding request tick *Reviewer checks the code* and *Strict reviewer*. The Reviewer rejects the first draft and the code goes back to the Coder (red "Reviewer sent code back 1x").
7. **Retry (Decorator):** choose provider *Flaky mock*. Every call fails twice and RetryClient recovers.
8. **Caching (Decorator):** click **Replay this goal**. It finishes instantly with every call "served from cache" and $0.
9. **Real AI:** after setting a key, pick *Claude* or *OpenAI* and watch real token counts and cost.
10. **History:** click an old run in the right-hand panel; it shows the chosen agent, events and cost (stored in MySQL).

## REST API
| Method | URL                    | Purpose |
|--------|------------------------|---------|
| GET    | /api/health            | status + storage type (mysql / memory) |
| GET    | /api/providers         | providers and whether each is available |
| GET    | /api/agents            | the agent types the Conductor can route to |
| POST   | /api/runs              | body `{"goal":"...","provider":"mock","agent":"auto","review":false}` -> `{"id":1}` |
| POST   | /api/runs/{id}/replay  | run the same goal, provider and agent again |
| GET    | /api/runs              | last 50 runs (with agent and cost) |
| GET    | /api/runs/{id}         | one run with events and usage (the UI polls this) |

`agent` is `"auto"` (default) or one of: planner, researcher, coder, reviewer, summarizer, translator.

## CLI only (no UI, no MySQL)

    mvn compile exec:java
    mvn compile exec:java -Dexec.args="Write a Java function to reverse a string"

## Project structure

    src/main/java/com/conductor/
      App.java            CLI entry point
      llm/                LLMClient (Strategy), MockProvider, FlakyMockProvider,
                          ClaudeAdapter + OpenAIAdapter (Adapter), LLMClientFactory (Factory),
                          decorator/ CachingClient, RetryClient, TokenCountingClient (Decorator)
      agent/              Agent, AbstractAgent (Template Method), 6 agents, AgentFactory (Factory)
      core/               Orchestrator (Mediator), Command / TaskCommand / TaskQueue (Command),
                          router/ TaskRouter, KeywordRouter, LLMRouter (Strategy),
                          chain/ Handler, AgentHandler, ReviewHandler (Chain of Responsibility)
      event/              EventBus, EventListener, ConsoleView (Observer)
      persistence/        RunRepository (Repository/DAO), MySqlRunRepository, InMemoryRunRepository, Models
      api/                ApiApplication, RunController (MVC Controller), RunService, DatabaseListener (Observer)
    src/test/java/        JUnit 5 tests
    frontend/src/         React + TypeScript UI (MVC View)
    docs/                 Document source (HTML) for the Milestone PDF
    Milestone2_Conductor.pdf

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
