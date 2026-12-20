# Mistral 5 Nano + SQLite Chat Memory

Python 3.10+, SQLite with FTS5; no pip packages. This is the prior code updated
to Mistral's native chat-completions API. It is a text-chat component, not a tool
executor or multimodal app. It keeps the SQLite schema and the same default DB
filename. To keep an existing history, back up the DB using SQLite when no writer
is active and use the same file via --db and the same --chat name.

## Try without an API key
    python -m unittest -v
    python rag_memory.py --chat demo ask "Try local memory" --mock
    python rag_memory.py --chat demo inspect "What did I ask?"

Use a separate demo chat. Mock saves a labeled fake reply and sends no data.
Inspect shows the exact selected text on your terminal.

## Send a real request
Set MISTRAL_API_KEY in your local environment or secret manager. Do not enter it
in chat, store it in this ZIP, or ship it inside an APK. Then:
    python rag_memory.py --chat personal ask "What is our plan?"
    python rag_memory.py --chat personal usage --month 2026-12

Defaults: https://api.mistral.ai/v1 and mistral-5-0-nano. Optional MISTRAL_BASE_URL
and MISTRAL_MODEL overrides. The API's reasoning defaults are left unchanged.
The app accepts plain-text and typed-text responses, while omitting reasoning
chunks from displayed and stored messages. It records provider-reported token counts.
Real calls send the current prompt and selected history to Mistral. The local
SQLite file is not encrypted by the app. Use only data approved for the provider.

## Costs and migration
Usage totals are filtered by model to avoid pricing legacy Qwen rows as Mistral.
Flat defaults are $0.105 per million input tokens and $0.30 per million output
tokens; override via --input-rate and --output-rate. Estimates do not deduct
caching discounts and are not invoices. At 1,200 requests with 2,000 input and
500 output tokens each, the flat estimate is $0.432. An old Qwen usage query:
    python rag_memory.py --chat personal usage --model qwen3.7-flash-2026-07-15 --input-rate .03 --output-rate .13

Older history may influence new responses only when the recent/FTS5 selection
includes it. Embeddings and file ingestion are not included. A live request with
a valid Mistral key was not run during this build; request/response validation
was run against local fixtures.

## Comparison checked December 20, 2026
- No reliable test found running these two exact models head-to-head on the same
  agent/coding workload. Do not compare unrelated benchmark scores.
- Artificial Analysis measured Nano at about 31 on Coding Agent Index inside
  Mistral Vibe, max reasoning: https://artificialanalysis.ai/articles/mistral-5-flash-and-nano
- Roboflow tested Qwen3.7 Flash on visual tasks; that is not a model-to-model
  coding comparison: https://playground.roboflow.com/models/compare/gemini-3-6-flash-vs-qwen3-7-flash
- Mistral model and pricing: https://docs.mistral.ai/models/mistral-5-nano
  and https://docs.mistral.ai/inference/pricing?currency=usd
- Qwen specs: https://www.alibabacloud.com/help/en/model-studio/qwen3-7-flash

To compare in your app, replay identical English prompts, identical retrieved
history, and the same allowed tools. Record end-to-end task success, invalid
tool arguments, unsupported claims, latency, and cost per successful task.
