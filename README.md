# AI Task (`aitask`)

Default model: **`beam-contributor`** on **OpenCode Go** (`https://opencode.ai/inference/go/openai/v1`, free tier). Version 1.1.2 migrates older configs that still name `subq-savant-1.4-free`.

An AI agent inside Minecraft 1.12.2 Forge. Type `/aitask <what you want>` in chat and the agent explores your world, runs commands through its `/command` tool, and reports back in chat.

```
/aitask make me a shulker box full of 64-stacks of totems enchanted with curse of vanishing
```

The agent loop runs on the server, shows each `[AI]` message and `/command` line in chat when it finishes, and keeps going until it reports the goal as done (or hits an error). Long conversations are summarized automatically at half of the model's context window.

## Commands

| Command | Description |
| --- | --- |
| `/aitask <goal>` | Start an AI task. One task runs at a time. |
| `/aitask configure` | Open the in-game configuration GUI (provider, API key, base URL, model). |
| `/aitask model [id]` | Show or set the model id (saved to config). |
| `/aitask endpoint [provider\|url]` | Show or set the provider preset or a custom endpoint (saved to config). |
| `/command <...>` | The general-purpose tool the AI uses (also available to players). |

### `/command` primitives

```
run <minecraft command>                        normal command, full permissions, @s = you
nbt get|set|remove|merge self <path> [snbt]     player NBT (dot path, [index] for lists)
nbt get|set|remove|merge block <x> <y> <z> <path> [snbt]
nbt get|set|remove|merge entity <selector> <path> [snbt]
item get|set|list <self|hand|offhand|selector> [slot] [snbt]
file list|read|write|append|delete <path> [content]   sandboxed to <world>/aitask_files
```

A bare line is treated as a normal Minecraft command. The AI composes everything from these primitives - no task-specific commands.

## Chat length

Chat input is raised to 32,000 characters. Messages longer than the vanilla server limit are sent through the mod's own packet (both client and server need the mod); slash-prefixed text is executed as a command, anything else is broadcast as chat.

## In-game configuration (`/aitask configure`)

Opens a custom GUI on the client (the server sends the current values):

- **Provider list** - scrollable presets distilled from the public models.dev
  catalog (the same catalog the opencode CLI reads its provider list from):
  OpenCode Go, OpenCode, OpenCode Zen, OpenAI/ChatGPT, Anthropic/Claude,
  Google/Gemini, DeepSeek, Z.AI/GLM, Zhipu/GLM, Cline, Groq, Mistral, xAI/Grok,
  Moonshot/Kimi, OpenRouter, Ollama Cloud, Ollama (local), LM Studio (local)
  and **Custom provider** (any OpenAI-compatible URL).
- **Base URL** - prefilled from the preset, editable for any endpoint.
- **Model** - prefilled with a sensible default per provider, editable.
- **API key** - masked by default; the eye button shows/hides it so you can
  check it. **Test** sends one tiny request to verify the key before saving.
- **Save** writes the values to the server's `config/aitask.cfg`; reopening the
  GUI shows the saved values for editing.

The GUI needs the permission level from `commandPermissionLevel` and a client
that has the mod installed. On a dedicated server the config lives on the
server; the key is sent to the opening player's client so it can be edited, so
only trusted players should have the permission level.

### Wire formats

The HTTP client speaks three protocols behind one interface:

| Format | Request | Reply |
| --- | --- | --- |
| OpenAI-compatible | `POST {base}/chat/completions`, `Authorization: Bearer` | `choices[0].message.content` |
| Anthropic Messages | `POST {base}/v1/messages`, `x-api-key` + `anthropic-version` | `content[*].text` |
| Gemini | `POST {base}/v1beta/models/{model}:generateContent?key=` | `candidates[0].content.parts[*].text` |

## Configuration (`config/aitask.cfg`)

| Option | Default | Description |
| --- | --- | --- |
| `provider` | `opencode-go` | A provider id from the catalog (`opencode-go`, `opencode`, `zen`, `openai`, `anthropic`, `google`, `deepseek`, `zai`, `zhipuai`, `cline-pass`, `groq`, `mistral`, `xai`, `moonshotai`, `openrouter`, `ollama-cloud`, `ollama-local`, `lmstudio`) or `custom` (uses `baseUrl`). |
| `baseUrl` | empty | Overrides the provider preset's URL. Used for custom providers. |
| `model` | `beam-contributor` | Any model id the endpoint serves. `beam-contributor` is the free OpenCode Go default; old `subq-savant-1.4-free` configs migrate automatically. Zen free models (e.g. `big-pickle`) rotate periodically. |
| `apiKey` | empty | Your key. Empty falls back to the resolution order below. |
| `reasoningEffort` | `high` | `reasoning_effort` sent when supported (retried without it on HTTP 400). Empty disables. |
| `maxSteps` | `0` | Safety cap for the agent loop. `0` = unlimited. |
| `timeoutSeconds` | `120` | HTTP and tool timeout. |
| `contextLimit` | `128000` | Context window in tokens; history is summarized at half. `0` disables. |
| `compactKeepMessages` | `12` | Recent messages kept verbatim after a summary. |
| `commandPermissionLevel` | `2` | Permission level for `/aitask` and `/command` (0-4). |
| `showToolResults` | `false` | Print a one-line result after each AI command. |
| `maxPromptLength` | `32000` | Longest accepted chat message / prompt. |

### API key resolution order

1. `apiKey` in `config/aitask.cfg`
2. `OPENCODE_API_KEY` environment variable
3. `OPENCODE_ZEN_API_KEY` environment variable
4. The `opencode` account stored by the opencode CLI on this machine (`auth.json`)
5. The public free-tier key

With `provider=zen`, free models work without any key. For OpenCode Go (or paid models) put your key in the config file or an environment variable - never in a world or a datapack.

### Getting a key

- Use your **opencode Zen account/key** from https://opencode.ai (model ids such as `big-pickle` are free).
- Use an **OpenCode Go** key with `provider=opencode-go` and the model you subscribed to (the free default is `beam-contributor`).

Nothing about your key is stored by the mod: it is read from the places above at request time.

## Privacy

Prompts, command results and NBT snippets are sent to the endpoint you configure so the model can decide the next step. Files the AI writes live in `<world>/aitask_files/`. No telemetry, no bundled keys. The API key is stored only in `config/aitask.cfg` on the server (or in an environment variable) and is never written to logs; it is sent to a player's client only when that player opens the configuration GUI.

## Build

```
gradle build
```

Output: `build/libs/aitask-<version>.jar`. Requires Forge 14.23.5.2838 for Minecraft 1.12.2.

## License

MIT
