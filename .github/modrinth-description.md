# AutoI18n

AutoI18n is a client-side runtime internationalization mod for Minecraft. It discovers missing translation keys across your loaded mods, translates them in batches through a provider you configure, applies the result live in game, and exports merged language files ready for upstream pull requests.

## Highlights

- **Missing-key discovery**: scans `assets/<namespace>/lang/*.json` of all loaded mods on Fabric, NeoForge and Forge, merges shared namespaces, records which mod owns each key, and reports key counts, existing translations and coverage for every namespace.
- **Any target locale**: follow the game language automatically or pin any locale such as `zh_cn`, `ja_jp`, `pt_br` or `en_us`. Existing official translations stay untouched by default.
- **Batch translation**: sends keys in configurable batches and expects a `key -> translation` JSON map. Retries missing keys and malformed responses, supports timeout, retry count, backoff, request delay and cancellation, and runs every network request on a background worker.
- **Placeholder and format protection**: verifies that `%s`, `%d`, `%1$s`, `%.2f`, `%%`, newline counts, Minecraft `§a` formatting codes, `{0}`/`{name}`, `${...}` and `%key%` tokens survive translation. Each rule is toggleable. A failed key stays on the original English text and appears in the report.
- **Local cache with change detection**: `config/autoi18n/cache/<provider>/<locale>/<namespace>.json` stores the source text hash, so changed English text is translated again while edited translations are preserved.
- **Manual translations that apply instantly**: edit translations in the in-game editor or in `config/autoi18n/overrides/<locale>/<namespace>.json`. Saving rebuilds the runtime resource pack and reloads client resources, so changes show up immediately; external file edits are detected and applied automatically.
- **Runtime injection**: a generated resource pack under `config/autoi18n/generated/` is merged into the client language table and reloaded after translation or configuration changes.
- **PR-ready export**: writes sorted, pretty UTF-8 JSON to `config/autoi18n/exports/<namespace>/<locale>.json`, merging official translations with new translations, plus `report.json` with coverage before and after, failed keys, low-coverage namespaces and mods whose text is written directly in Java code.
- **In-game configuration screen**: vanilla `Screen` with custom cross-version widgets and four tabs: General, Providers, Namespaces, and Report & Logs. The whole UI is translated in English and Simplified Chinese.
- **Commands and key binds**: `/autoi18n translate [namespace|all]`, `/autoi18n export`, `/autoi18n status`, `/autoi18n reload`, `/autoi18n config`, plus four unbound-by-default key binds for opening settings, translating pending keys, exporting and reloading the generated pack.
- **Mod menu integration**: Fabric builds ship a ModMenu entrypoint; NeoForge and Forge builds expose their config screen through the loader's mod list.
- **Chat translation**: incoming player chat, server system messages and action bar notices are auto-detected and translated into your game language while the original line stays visible; toggle it with "Translate chat messages" in General settings (enabled by default).
- **Startup behaviour**: scans in the background after launch and reports how many keys are ready to translate. Auto translation after startup or after a resource reload can be enabled in General settings.

## Supported builds

Every jar is a client-only mod containing the core logic, client runtime, four-tab configuration screen, version adapter and mixins.

| Minecraft | Fabric | NeoForge | Forge |
| --- | --- | --- | --- |
| 26.4 | yes | yes | yes |
| 1.21.11 | yes | yes |  |
| 1.21.1 | yes | yes |  |
| 1.20.1 | yes |  | yes |

Java version follows Minecraft: Java 17 for 1.20.1, Java 21 for 1.21.x, Java 25 for 26.4. Fabric builds require Fabric API; ModMenu is optional. Quilt runs the Fabric builds.

## Translation providers

18 built-in providers share one `TranslationProvider` SPI and registry, with no hard-coded keys or endpoints:

| Provider type | Notes | Main fields |
| --- | --- | --- |
| `openai_compatible` | OpenAI Chat Completions compatible endpoints such as OpenAI, DeepSeek, OpenRouter, SiliconFlow, vLLM or LM Studio | `baseUrl`, `model`, `apiKey`, `temperature`, `extraBodyJson` |
| `google_free` | Google Translate free web endpoint, no key required | `baseUrl`, `proxy` |
| `bing_free` | Bing free endpoint with automatic temporary token, no key required | `baseUrl`, `tokenUrl`, `proxy` |
| `mymemory` | MyMemory free API, no key required, optional email raises the daily quota | `baseUrl`, `email`, `proxy` |
| `anthropic` | Claude Messages API | `baseUrl`, `model`, `apiKey`, `apiVersion`, `maxTokens`, `temperature` |
| `gemini` | Google Gemini generateContent | `baseUrl`, `model`, `apiKey`, `temperature` |
| `deepl` | DeepL API Free and Pro | `baseUrl`, `apiKey` |
| `google_v2` | Google Cloud Translation v2 | `baseUrl`, `apiKey` |
| `azure_translator` | Microsoft Azure Translator v3 | `baseUrl`, `apiKey`, `region` |
| `aws_translate` | Amazon Translate `TranslateText` with AWS SigV4 | `baseUrl`, `region`, `accessKeyId`, `accessKeySecret`, `sessionToken` |
| `baidu` | Baidu Translate general text API with MD5 signature | `baseUrl`, `appId`, `appSecret` |
| `youdao` | Youdao Translate v3 with SHA-256 signature | `baseUrl`, `appId`, `appSecret` |
| `tencent_tmt` | Tencent Cloud TMT `TextTranslate` with TC3-HMAC-SHA256 | `baseUrl`, `secretId`, `secretKey`, `region` |
| `aliyun_mt` | Alibaba Cloud Machine Translation `TranslateGeneral` with RPC HMAC-SHA1 | `baseUrl`, `accessKeyId`, `accessKeySecret`, `region` |
| `volcengine_mt` | Volcengine Machine Translation `TranslateText` with HMAC-SHA256 Signature V4 | `baseUrl`, `region`, `accessKeyId`, `accessKeySecret` |
| `libretranslate` | LibreTranslate or self-hosted instances | `baseUrl`, `apiKey` |
| `ollama` | Local Ollama with `/api/chat` or `/api/generate` | `baseUrl`, `model`, `apiPath`, `apiKey` |
| `custom_http` | Custom HTTP JSON adapter for any JSON API with `{{text}}`, `{{from}}`, `{{to}}` and `{{apiKey}}` placeholders | `baseUrl`, `method`, `headersJson`, `bodyTemplate`, `responsePath`, `apiKey` |

Secrets can be typed directly or referenced as `env:VARIABLE_NAME`. Secret fields render as masked password boxes, and keys are redacted from logs and error messages.

## Getting started

1. Install the jar matching your Minecraft version and loader into `mods/`. Fabric players also install Fabric API.
2. Open the settings screen with `/autoi18n config`, from ModMenu or the mod list config button, or bind a key under **Options → Controls → Key Binds → AutoI18n**.
3. Open **Providers**, pick a provider type, fill in its fields or select one of the keyless free services, click **Set Active**, then **Test Connection**.
4. In **General**, choose the target locale and batch settings, then click **Save & Apply**.
5. In **Namespaces**, click **Translate** for one namespace or **Translate All**. Finished batches build the runtime pack and reload resources automatically.
6. Refine any wording in the translation editor, then click **Export** to produce `exports/<namespace>/<locale>.json` and `report.json` for your upstream pull request.

Machine translations work as a PR draft and are worth a quick human review before merging.

## Links

- Source code and issue tracker: https://github.com/sinecraft-dev/autoi18n
- License: MIT
