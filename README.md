# cloud-chat

`net.blantz:cloud-chat` — small, framework-free clients for the two chat APIs the cluster calls
over HTTP: OpenAI-compatible `/chat/completions` and Anthropic's Messages API. Plain Java 27 on
`java.net.http`; dependencies are Jackson (`api`) and SLF4J. No streaming, no tool calls: one
request, one text reply.

Used by **Ai-router** (`ProxyService` for cloud backends and the vision passthrough, and the
Groq / Gemini / Anthropic "brainiac" and verifier services) and **mealie-helper** (recipe writing
and frame reading through the router).

| Type | What it is |
|---|---|
| `CloudChatProvider` | The interface: `name()` and `send(CloudChatRequest) → CloudChatResponse`. Every failure is a `CloudChatException` whose message starts with the provider's name |
| `OpenAiCompatibleChatProvider` | Any `/chat/completions` endpoint: Groq, Gemini's `/v1beta/openai` shim, an OpenAI-type backend, Ollama or the router's `/v1/chat/completions`. `Authorization: Bearer` when a key is given; reads `choices[0].message.content` / `finish_reason` |
| `AnthropicMessagesChatProvider` | `POST /v1/messages` (Anthropic, or the router's own). Sends `x-api-key` when given, `anthropic-version: 2023-06-01` and any extra headers (e.g. `anthropic-beta`). Joins the `text` blocks (a reply can open with `thinking` blocks); `stop_reason: refusal` is an error; a reply cut off at `max_tokens` is returned with a warning |
| `CloudChatRequest` | Record: model, optional system message, prior turns, the new user prompt, image URLs (`data:` URLs too), and optional `max_tokens`, `temperature` and provider-specific body fields. `CloudChatRequest.of(...)` plus `withMaxTokens` / `withTemperature` / `withImages` / `withExtra` |
| `CloudChatResponse` | Record `(text, stopReason, inputTokens, outputTokens)`; `text` is stripped and empty when the provider sent none; the token counts come from the reply's `usage` (`prompt_tokens`/`completion_tokens`; Anthropic's `input_tokens` plus cache reads and writes, `output_tokens`) and are `null` when it has none. A `(text, stopReason)` constructor remains |
| `ChatTurn` | Record `(role, text)` for a prior turn; `ChatTurn.user(...)` / `ChatTurn.assistant(...)` |
| `CloudHttp` | The shared JSON POST: one `HttpClient` (10 s connect timeout) and a per-request timeout |
| `CloudChatException` | The failure type, with the HTTP `status()` when there was one |

Error messages read `"<name> error (<reason>)"`: the HTTP status plus the provider's own short
error message, `timed out after <n>s`, `connection failed`, or `malformed response body`. The raw
response body is never put in a message (it can be an HTML page, echo the request, or carry a stack
trace); the underlying exception is kept as the cause.

```java
CloudHttp http = new CloudHttp(new ObjectMapper());
CloudChatProvider groq = new OpenAiCompatibleChatProvider(
    "groq", "https://api.groq.com/openai/v1/chat/completions", apiKey, Duration.ofSeconds(60), http);
CloudChatResponse reply = groq.send(
    CloudChatRequest.of("llama-3.3-70b-versatile", "Be brief.", List.of(), "Why is the sky blue?")
        .withMaxTokens(500));
```

## Build

```bash
./gradlew check                # Spotless, PMD 7.29.0, tests, JaCoCo LINE+BRANCH >= 95%
./gradlew pitest               # PIT mutation testing (not part of check); build/reports/pitest
```

PIT mutation score (2026-12-03): 100% — 88 mutants, 88 killed, 0 survivors. The tests read the
library's log lines through a test-only SLF4J provider (`CapturingLogProvider`, registered in
`src/test/resources/META-INF/services`).

Build it with its consumers through the composite build: `cd ~/git/ai/cluster-build &&
./check-all.sh cloud-chat` (cloud-chat, Ai-router, mealie-helper — they get this source directly).
Built on its own, a consumer resolves `net.blantz:cloud-chat:1.0.1-SNAPSHOT` from the `ai` org's Maven
registry on Forgejo, where CI publishes it after a passing push to master (`./gradlew
publishLibraries` in cluster-build publishes by hand).

It keeps a self-contained build (its own PMD ruleset, no `build-logic` plugin) so it can be reused
outside this cluster.

## Licence

This library is licensed under the GNU Lesser General Public License, version 3 or later (LGPL-3.0-or-later). See [COPYING.LESSER](COPYING.LESSER), which adds to the GNU General Public License in [COPYING](COPYING).
