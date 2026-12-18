# AutoI18n

[中文](#中文说明) | [English](#english)

面向 Minecraft 主流版本与多个模组加载器的客户端运行时国际化模组：支持 Fabric（1.20.1 / 1.21.1 / 1.21.11 / 26.4）、NeoForge（1.21.1 / 1.21.11 / 26.4）与 Forge（1.20.1 / 26.4）。发现已加载模组语言文件中缺失的翻译 key，通过你自己配置的翻译服务批量翻译，生成本地缓存与运行时注入并热重载生效，同时导出可直接用于上游 Pull Request 的完整语言 JSON 与统计报告。

Client-side runtime i18n mod for mainstream Minecraft versions and multiple mod loaders: Fabric (1.20.1 / 1.21.1 / 1.21.11 / 26.4), NeoForge (1.21.1 / 1.21.11 / 26.4) and Forge (1.20.1 / 26.4). It discovers missing lang keys in loaded mods, translates them in batches through providers you configure, keeps a local cache and injects translations that are hot-reloaded, and exports PR-ready merged language JSON files plus a statistics report.

- 源码 / Source: <https://github.com/sinecraft-dev/autoi18n>
- 许可 / License: MIT
- 版本 / Version: 0.1.0

---

## 中文说明

### 功能概览

- **发现缺失 key**：扫描已加载模组的 `assets/<namespace>/lang/*.json`（支持目录根路径与 jar 归档根路径，以 `en_us.json` 为源语言），对当前目标语言计算缺失 key、已有译文与覆盖率；多个模组共享同一 namespace 时合并条目并记录每个 key 所属模组。游戏内置容器（`minecraft`、`java`、`fabricloader`）不参与模组扫描。
- **目标语言**：始终跟随游戏当前语言（例如游戏为简体中文则目标为 `zh_cn`）。
- **只补缺失**：默认只翻译缺失 key，不覆盖官方已有译文；可在高级选项中开启“覆盖已有机器翻译”，通过记录被替换目标文本的 hash 识别此前由 AutoI18n 写入的机器译文。
- **批量翻译**：按可配置批大小合并请求，要求返回 `key -> 译文` 的 JSON 映射；对缺失 key 自动重试，解析失败重试；支持超时、重试次数、退避、请求间隔与取消；可配置并发命名空间数（`maxConcurrency`，1–50，默认 1），大于 1 时多个命名空间由独立工作线程并行翻译（每个线程使用独立 Provider 实例），可充分利用服务端 QPS/免费额度；网络请求全部在 `autoi18n-worker*` 后台线程执行，不阻塞渲染线程。
- **占位符与格式保护**：校验译文中 `%s`、`%d`、`%1$s`、`%.2f`、`%%`、`\n` 换行数量、`§a` 等 Minecraft 格式码、`{0}`/`{name}`、`${...}`、`%key%` 与源文一致；校验失败的 key 不写入缓存、不进入资源包，记录为失败并在 UI 报告，游戏继续回退显示英文原文。每类校验规则都可在配置页开关。
- **本地缓存**：`config/autoi18n/cache/<provider>/<locale>/<namespace>.json` 记录源文本与 SHA-256 hash；源英文变化时自动重新翻译。手动编辑缓存文件后，该条目会被识别为手工译文（`origin: manual`）并优先保留。
- **覆盖文件与译文编辑**：`config/autoi18n/overrides/<locale>/<namespace>.json` 中人工修订的译文优先于机器缓存，参与运行时资源包构建，并在“导出时加载覆盖文件”开启时合并进导出结果。在 **Namespaces** 页选中命名空间后点击 **编辑译文** 可逐条查看原文并修改或补全译文；点击 **保存并应用** 后立即写入覆盖文件、重建资源包并重载客户端资源，游戏内即时生效。`overrides` 或 `cache` 文件在游戏外被手工修改时，运行时每秒轮询文件指纹并自动应用变更，无需重启游戏。
- **窗口自适应**：配置页在较小窗口下自动启用鼠标滚轮滑动（General 设置、Providers 列表与字段、Namespaces 列表与译文编辑、Report 日志均支持滚轮滚动并显示滚动条），所有控件保持在可视区域内且可点击；Provider 说明与密钥提示在字段聚焦时显示于底部状态栏。
- **运行时注入**：把结果写入 `config/autoi18n/generated/`（`pack.mcmeta` + `assets/<namespace>/lang/<locale>.json`，只包含本模组补充/覆盖的 key）。所有平台通过 `ClientLanguageMixin` 在客户端语言表构建完成时把 `RuntimeTranslations` 解析出的译文合并进新的可变 `Map` 并写回 `ClientLanguage.storage`（原版传入的是不可变 `Map`），`LanguageManagerMixin` 在语言重载后触发外部重载钩子；三个 NeoForge 版本额外使用 `ClientLanguageComponentMixin` 在三参构造器中完成同样的注入并适配其 `componentStorage` 组件语言缓存。Fabric 26.4 还通过 `BuiltInPackSourceMixin` 在 `BuiltInPackSource.loadPacks` 返回后把生成的资源包以必选、`TOP` 位置注入，资源包格式 104（同时写入 `min_format` / `max_format`）。翻译完成或配置变化后调用客户端资源重载，译文立即生效；官方已有译文默认不被覆盖。
- **聊天翻译**：客户端玩家聊天、服务器系统消息与动作栏提示会通过 `ChatListenerMixin`（26.4 另有 `ChatOverlayMixin`）捕获，自动检测源语言并翻译为当前目标语言；原文保持不变，译文作为额外一行追加在下方（动作栏提示则显示译文覆盖层）。翻译在独立的 `autoi18n-chat` 后台线程执行，带内存缓存、重复消息去重与 500 字符长度限制，可在 **General** 页用“翻译聊天信息”开关启用或关闭（默认开启）。
- **导出**：`config/autoi18n/exports/<namespace>/<locale>.json` 为 UTF-8 pretty JSON、按 key 排序，合并原目标语言已有译文与 AutoI18n 新增译文；`report.json` 汇总每个 namespace 的 `en_us` key 数、原有译文数、新增机器翻译数、失败 key 数、覆盖率前后对比，并单独列出覆盖率偏低的命名空间与没有 `en_us` 语言文件的模组。可切换“仅导出缺失 key”和“导出时加载覆盖文件”。
- **配置界面**：原版 `Screen` 承载 + 跨版本自绘控件实现（`ConfigUi` 与各版本 `UiCanvas` 适配器），四个标签页：
  - **General**：启动/重载后自动翻译开关、翻译聊天信息开关、覆盖已有机器翻译、批大小、并发数(1–50)、重试、请求间隔、退避、低覆盖率阈值、导出目录、仅导出缺失 key、导出时加载覆盖文件、超时、占位符保护规则。
  - **Providers**：配置列表（新建/删除/设为当前）、类型切换、各类型字段编辑、密钥密码框掩码显示、测试连接按钮与结果提示。
  - **Namespaces**：命名空间列表（所属模组、key 总数、已有译文、覆盖率、待翻译数、无 `en_us` 提示）、单个翻译、全部翻译、导出、重新扫描、编辑译文（人工编辑保存后实时生效）、翻页。
  - **Report & Logs**：当前状态与最后错误、翻译进行中的实时进度（当前命名空间、已处理/总数、译文/失败/缓存/覆盖/批次/请求计数、当前请求 key）、配置警告、最近导出报告摘要、失败 key 明细、低覆盖率命名空间、无 `en_us` 语言文件模组提示、扫描警告。底部状态栏在翻译时也会实时显示进度摘要。
- **快捷键**：4 个动作（打开设置、翻译当前缺失、导出、重载生成资源包），默认均不占用按键，可在“控制 → 按键绑定 → AutoI18n”中设置；客户端 tick 事件中处理。
- **客户端命令**：`/autoi18n translate [namespace|all]`、`/autoi18n export`、`/autoi18n status`、`/autoi18n reload`、`/autoi18n config`。
- **ModMenu 集成**：四个 Fabric 版本均提供 `modmenu` entrypoint 与 `suggests` 元数据，可从模组菜单打开设置；NeoForge 与 Forge 通过 `IConfigScreenFactory` / `ConfigScreenHandler` / `MinecraftForge.registerConfigScreen` 提供模组列表配置入口；所有平台都可通过快捷键或 `/autoi18n config` 打开设置。
- **启动行为**：启动后后台扫描并以中性提示显示待翻译 key 数量，不发任何网络请求；在配置中开启“启动后自动翻译”或“资源重载后自动翻译”后自行启用自动翻译。
- **双语界面**：模组自身 UI 全部经 `LocalizedText` → `Component.translatable` 解析，`assets/autoi18n/lang/en_us.json` 与 `zh_cn.json` 各 233 个 key 完整对齐，占位符一致。

### 支持矩阵

| 加载器 | Minecraft | Java | 构建产物（`platforms/<模块>/build/libs/`） |
| --- | --- | --- | --- |
| Fabric（Loom 1.19.7） | 1.20.1 | 17 | `autoi18n-fabric-1.20.1-0.1.0.jar` |
| Fabric（Loom 1.19.7） | 1.21.1 | 21 | `autoi18n-fabric-1.21.1-0.1.0.jar` |
| Fabric（Loom 1.19.7） | 1.21.11 | 21 | `autoi18n-fabric-1.21.11-0.1.0.jar` |
| Fabric（Loom 1.19.7） | 26.4 | 25 | `autoi18n-fabric-26.4-0.1.0.jar` |
| NeoForge（ModDevGradle 2.0.150） | 1.21.1 | 21 | `autoi18n-neoforge-1.21.1-0.1.0.jar` |
| NeoForge（ModDevGradle 2.0.150） | 1.21.11 | 21 | `autoi18n-neoforge-1.21.11-0.1.0.jar` |
| NeoForge（ModDevGradle 2.0.150） | 26.4 | 25 | `autoi18n-neoforge-26.4-0.1.0.jar` |
| Forge（ModDevGradle legacyforge 2.0.150） | 1.20.1 | 17 | `autoi18n-forge-1.20.1-0.1.0.jar` |
| Forge（ForgeGradle 7） | 26.4 | 25 | `autoi18n-forge-26.4-0.1.0.jar` |

每个 jar 都是纯客户端模组（`environment = client` / `dist = CLIENT` / `clientSideOnly`），包含完整的核心逻辑、客户端运行时、四页配置界面、Minecraft 版本适配层与 Mixin。Quilt 可直接运行 Fabric 版本。

### 适用范围

AutoI18n 处理各模组已有 lang key 的翻译与分发。文本直接写在 Java 代码中的模组，由该模组在源码中抽取 key 并接入语言文件，即可由 AutoI18n 自动补齐译文；配置页与 `report.json` 会明确列出没有 `en_us` 语言文件或覆盖率偏低的模组作为提示。机器翻译作为上游 PR 的初稿，合并前建议由人复核。

### 环境要求

| 加载器 | Minecraft | 加载器版本 | 前置 | 可选 |
| --- | --- | --- | --- | --- |
| Fabric | 1.20.1 | Fabric Loader >= 0.15.11 | Fabric API >= 0.92.0 | ModMenu >= 7.2.2 |
| Fabric | 1.21.1 | Fabric Loader >= 0.16.14 | Fabric API >= 0.116.0 | ModMenu >= 11.0.0 |
| Fabric | 1.21.11 | Fabric Loader >= 0.18.4 | Fabric API >= 0.141.0 | ModMenu >= 17.0.0 |
| Fabric | 26.4 | Fabric Loader >= 0.20.1 | Fabric API >= 0.169.3 | ModMenu >= 22.0.0-rc.1 |
| NeoForge | 1.21.1 | >= 21.1.0, < 21.2.0 | — | — |
| NeoForge | 1.21.11 | >= 21.11.0, < 21.12.0 | — | — |
| NeoForge | 26.4 | >= 26.4.0.0, < 26.5.0.0 | — | — |
| Forge | 1.20.1 | >= 47 | — | — |
| Forge | 26.4 | >= 67 | — | — |

Java 版本随 Minecraft 版本：1.20.1 使用 Java 17，1.21.x 使用 Java 21，26.4 使用 Java 25。

### 安装与快速上手

1. 根据你的加载器与 Minecraft 版本选择对应的 `autoi18n-<loader>-<mc版本>-0.1.0.jar` 放入实例 `mods/` 目录；Fabric 版本需要安装 Fabric API，可选安装 ModMenu。
2. 启动游戏后打开设置：在聊天框输入 `/autoi18n config`；或打开 Mod Menu → 选择 AutoI18n → 点击配置按钮；或进入“选项 → 控制 → 按键绑定 → AutoI18n”为“AutoI18n：打开设置”绑定一个按键（默认不占用按键）。
3. 在 **Providers** 页配置翻译服务：**新配置默认已启用免费自动服务 `free_auto`（无需申请任何 Key，Bing 网页翻译优先、失败自动回退 MyMemory）**，直接点 **Test Connection** 验证后即可翻译。想用其他服务时：新建或选择配置，点「服务类型」切换，**「申请 Key / 说明」按钮会在浏览器打开对应服务的申请/文档页面**；密钥可直接填写或写成 `env:环境变量名`（例如 `env:OPENAI_API_KEY`）。不想申请 Key 也可选 **Bing 翻译（免费网页接口）**、**Google 翻译（免费网页接口）** 或 **MyMemory（免费）**，`baseUrl` 留空即可；访问公开接口需要代理时在 `proxy` 填本机 HTTP 代理（如 `http://127.0.0.1:7890`），然后点 **Set Active** 与 **Save & Apply**。
4. 在 **General** 页确认设置（目标语言始终跟随游戏当前语言），点击 **Save & Apply**。
5. 在 **Namespaces** 页确认扫描结果，点击单个 namespace 的 **Translate** 或 **Translate All**；后台完成后生成资源包并自动重载，游戏内立即生效。**Stop** 可在当前请求步骤结束后安全取消。
6. 需要人工润色时：在 **Namespaces** 页选中命名空间，点击 **编辑译文**，在可滚动列表中直接修改或补全译文（聚焦输入框时底部显示完整原文），点击 **保存并应用** 后立刻生效并保存到 `config/autoi18n/overrides/<locale>/<namespace>.json`；也可以直接编辑该覆盖文件或 `cache` 文件，游戏会在约 1 秒内自动应用修改。
7. 点击 **Export**：在 `config/autoi18n/exports/` 得到 `<namespace>/<locale>.json` 与 `report.json`，人工复核后用对应模组的语言 JSON 提交上游 PR。

### 翻译服务（19 种，含 4 种无需 Key 的免费接口，默认 `free_auto`）

接口配置不硬编码任何密钥或默认端点，所有 `baseUrl` 均由用户在配置页或 `config/autoi18n/config.json` 中填写；下表为各服务官方公开接口示例，可替换为代理或自建端点。

| 类型 ID | 说明 | 主要配置字段 | 请求形态 | baseUrl 示例 |
| --- | --- | --- | --- | --- |
| `openai_compatible` | OpenAI 兼容 Chat Completions（OpenAI / DeepSeek / OpenRouter / 硅基流动 / vLLM / LM Studio 等） | `baseUrl`、`model`、`apiKey`（可选）、`temperature`、`extraBodyJson` | 单次批量 JSON 映射 | `https://api.openai.com/v1`、`https://api.deepseek.com/v1`、`https://openrouter.ai/api/v1`、`http://localhost:8000/v1` |
| `google_free` | Google 翻译免费网页接口（无需 Key） | `baseUrl`（留空默认 `https://translate.googleapis.com`）、`proxy`（可选 HTTP 代理） | 短文本按行合并批量请求，失败时逐条回退 | `https://translate.googleapis.com` |
| `free_auto` | **默认**：免费自动（无需 Key，Bing 网页翻译优先，失败/限流自动回退 MyMemory） | `email`（可选，MyMemory 提升额度）、`proxy`（可选） | 逐条请求 + 自动回退 | — |
| `bing_free` | Bing 翻译免费网页接口（无需 Key，读取翻译页令牌后逐条翻译，国内可直连） | `baseUrl`（默认 `https://cn.bing.com`）、`proxy`（可选） | 逐条表单请求 | `https://cn.bing.com` |
| `mymemory` | MyMemory 免费接口（无需 Key，可填邮箱提升每日额度） | `baseUrl`（默认 `https://api.mymemory.translated.net`）、`email`（可选）、`proxy`（可选） | 逐条请求 | `https://api.mymemory.translated.net` |
| `anthropic` | Anthropic Claude Messages API | `baseUrl`、`model`、`apiKey`、`apiVersion`、`maxTokens`、`temperature` | 单次批量 JSON 映射 | `https://api.anthropic.com/v1/messages` |
| `gemini` | Google Gemini generateContent | `baseUrl`、`model`、`apiKey`、`temperature` | 单次批量 JSON 映射 | `https://generativelanguage.googleapis.com/v1beta`（自动拼接 `/models/<model>:generateContent`） |
| `deepl` | DeepL API Free / Pro | `baseUrl`、`apiKey` | 单次批量数组 | `https://api-free.deepl.com/v2/translate` 或 `https://api.deepl.com/v2/translate` |
| `google_v2` | Google Cloud Translation v2 | `baseUrl`、`apiKey` | 单次批量数组，key 通过 `X-Goog-Api-Key` 请求头发送 | `https://translation.googleapis.com/language/translate/v2` |
| `azure_translator` | Microsoft Azure Translator v3 | `baseUrl`、`apiKey`、`region`（可选） | 单次批量数组，`api-version=3.0` | `https://<resource>.cognitiveservices.azure.com` |
| `aws_translate` | Amazon Translate `TranslateText`，AWS SigV4 签名 | `baseUrl`、`region`、`accessKeyId`、`accessKeySecret`、`sessionToken`（可选） | 单条文本 + 请求间隔 | `https://translate.us-east-1.amazonaws.com` |
| `baidu` | 百度翻译通用文本翻译，MD5 签名 | `baseUrl`、`appId`、`appSecret` | 单条文本 + 请求间隔 | `https://fanyi-api.baidu.com/api/trans/vip/translate` |
| `youdao` | 有道翻译 v3，SHA-256 签名 | `baseUrl`、`appId`（AppKey）、`appSecret` | 单条文本 + 请求间隔 | `https://openapi.youdao.com/api` |
| `tencent_tmt` | 腾讯云机器翻译 `TextTranslate`，TC3-HMAC-SHA256 签名 | `baseUrl`、`secretId`、`secretKey`、`region`（可选） | 单条文本 + 请求间隔 | `https://tmt.tencentcloudapi.com` |
| `aliyun_mt` | 阿里云机器翻译 `TranslateGeneral`（2018-10-12），RPC HMAC-SHA1 签名 | `baseUrl`、`accessKeyId`、`accessKeySecret`、`region`（可选） | 单条文本 + 请求间隔 | `https://mt.cn-hangzhou.aliyuncs.com` |
| `volcengine_mt` | 火山引擎机器翻译 `TranslateText`，HMAC-SHA256 Signature V4 | `baseUrl`、`region`、`accessKeyId`、`accessKeySecret` | 单条文本 + 请求间隔 | `https://translate.volcengineapi.com` |
| `libretranslate` | LibreTranslate / 自建实例 | `baseUrl`、`apiKey`（可选） | 单次批量数组 | `http://localhost:5000` |
| `ollama` | 本地 Ollama | `baseUrl`、`model`、`apiPath`（默认 `/api/chat`，可设 `/api/generate`）、`apiKey`（可选） | 单次批量 JSON 映射 | `http://localhost:11434` |
| `custom_http` | 自定义 HTTP JSON，适配任意 JSON 接口 | `baseUrl`、`method`、`headersJson`、`bodyTemplate`、`responsePath`、`apiKey`（可选） | 单条文本，模板占位符 `{{text}}`/`{{textRaw}}`/`{{from}}`/`{{to}}`/`{{apiKey}}` | 任意 |

- 密钥字段（`apiKey`、`appSecret`、`secretKey`、`accessKeySecret`、`sessionToken` 等）支持直接填值或 `env:VARIABLE_NAME`；`headersJson`/`bodyTemplate` 中使用 `{{apiKey}}` 时由解析后的值替换。
- 日志与错误消息会脱敏：配置中的密钥值、`Authorization: Bearer ...`、`x-api-key`、`api_key=...` 等字段在错误详情中统一替换为 `***`，响应体错误详情截断显示。
- 各 Provider 通过 `TranslationProvider` SPI 与 `ProviderRegistry` 注册；调用 `ProviderRegistry.builtin().register(descriptor)` 可接入自定义实现。
- 批量类接口一次请求返回整批 `key -> 译文` 映射；单条类接口在同一后台任务内逐条请求并应用 `requestDelayMs` 间隔。所有 Provider 均有基于本地假 HTTP 传输的请求构造、响应解析与签名单元测试。

### 配置文件字段（`config/autoi18n/config.json`）

首次启动时自动生成默认配置；文件损坏时会备份为 `config.json.broken-<时间戳>` 并恢复默认值。

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `schemaVersion` | `1` | 配置结构版本 |
| `autoTranslateOnStartup` | `false` | 启动扫描后是否自动开始翻译（默认只扫描提示） |
| `autoTranslateAfterReload` | `false` | 外部资源重载后是否自动扫描并翻译 |
| `overwriteExistingMachineTranslations` | `false` | 是否覆盖已有机器翻译（依据被替换目标文本 hash 跟踪） |
| `translateChatMessages` | `true` | 是否自动翻译客户端聊天、系统消息与动作栏提示 |
| `batchSize` | `30` | 每次请求包含的最大 key 数（1–100） |
| `timeoutSeconds` | `45` | 单次请求超时秒数（5–300） |
| `maxRetries` | `2` | 可重试错误/缺失 key/解析失败的最大重试次数（0–10） |
| `retryBackoffMs` | `1000` | 重试基础退避毫秒数，指数增长封顶 5 分钟 |
| `requestDelayMs` | `250` | 全局默认请求间隔（Provider 未单独设置时使用） |
| `maxConcurrency` | `8` | 全局总并发上限（1–50，受玩家设备性能限制）；最终并发 = min(总并发上限, 当前 Provider 的 `concurrency`) |

每个 Provider 配置还可单独设置：
| 字段 | 说明 |
| --- | --- |
| `concurrency` | 该服务的并发数（1–50），留空使用按服务类型预设的默认值（如 `free_auto`/`bing_free` 默认 2、`mymemory`/`google_free` 默认 1、阿里云/腾讯/火山等默认 8、OpenAI 兼容等默认 4） |
| `requestDelayMs` | 该服务的请求间隔毫秒数，留空使用类型默认值（免费接口 300–500ms，付费接口 100–200ms） |
| `activeProvider` | 首个配置名（默认 `openai`） | 当前使用的翻译服务配置 |
| `providers[]` | 一个 `openai_compatible` 配置 | `name`、`type`、`enabled`、`settings`（各类型字段见配置页） |
| `exportDirectory` | `config/autoi18n/exports` | 导出目录，相对游戏目录或绝对路径 |
| `exportMissingOnly` | `false` | 仅导出 AutoI18n 补充/覆盖的 key |
| `useOverridesOnExport` | `true` | 导出时读取 `overrides/<locale>/<namespace>.json` |
| `lowCoverageThreshold` | `0.25` | 低覆盖率提示阈值（0–1，界面以 0–100 输入） |
| `protection.checkPrintf` | `true` | 校验 printf 占位符（`%s`、`%d`、`%1$s`、`%.2f`、`%%`） |
| `protection.checkNewlines` | `true` | 校验 `\n` 数量一致 |
| `protection.checkFormattingCodes` | `true` | 校验 `§a` 等格式码序列一致 |
| `protection.checkBracePlaceholders` | `true` | 校验 `{0}`、`{name}` |
| `protection.checkDollarPlaceholders` | `true` | 校验 `${name}` |
| `protection.checkPercentPlaceholders` | `true` | 校验 `%key%` |

### 目录结构（运行时）

```
config/autoi18n/
├── config.json                                  # 配置（含密钥时请勿提交）
├── cache/<provider>/<locale>/<namespace>.json   # 机器/手工译文缓存（记录 sourceHash）
├── cache/.index/...                             # 写入时的译文 hash 索引，用于识别手工编辑
├── cache/.failures/.../<namespace>.json         # 最近失败 key 的原因
├── overrides/<locale>/<namespace>.json          # 人工修订译文
├── generated/                                   # 运行时资源包（自动维护）
│   ├── pack.mcmeta
│   └── assets/<namespace>/lang/<locale>.json
└── exports/
    ├── report.json
    └── <namespace>/<locale>.json
```

### 从源码构建与测试

项目是单个 Gradle 9.8.2 多模块工程（包含 Gradle Wrapper），需要 JDK 17、21、25 工具链（1.20.1 模块用 17，1.21.x 模块用 21，26.4 模块用 25）；`JAVA_HOME` 指向 JDK 25 即可，Gradle 通过 Java Toolchain 自动使用已安装的 JDK。若工具链未被自动发现，可用 `-Dorg.gradle.java.installations.paths=<jdk17>,<jdk21>,<jdk25>` 指定。

```powershell
# Windows PowerShell
.\gradlew.bat build                    # 构建全部 9 个平台模块并运行全部单元测试
.\gradlew.bat :core:test :client-common:test   # 仅运行单元测试
.\gradlew.bat :fabric-26.4:build       # 只构建某个平台模块（例如 Fabric 26.4）
.\gradlew.bat :neoforge-26.4:runClient # 在开发环境中启动对应平台的客户端（fabric-1.20.1 / neoforge-1.21.11 / forge-1.20.1 等同理）
```

- 78 个 JUnit 5 测试覆盖：语言扫描（目录与 jar 归档根路径）/合并/覆盖率与差集、占位符与格式校验、缓存命中与源文变化失效、手工缓存编辑识别、覆盖文件优先级与非法覆盖、批量 JSON 解析（含代码块包裹与缺失 key）、重试/退避/回退/取消、非可重试错误快速失败、覆盖机器译文跟踪、19 个 Provider 的请求构造与响应解析/签名（Baidu MD5、Youdao v3、Tencent TC3、Aliyun RPC、Volcengine V4、AWS SigV4；Google 免费接口按行批量与前缀回退、Bing 翻译页令牌读取与 401 刷新、MyMemory 逐条请求与配额错误、每服务 HTTP 代理）、密钥 `env:` 引用与脱敏、真实 localhost HTTP 传输与超时、生成资源包与导出报告、模组语言文件完整性（233 key 对齐且占位符一致）、语言表注入时对不可变 `Map` 的合并处理、覆盖文件的写入/删除与排序、缓存/覆盖文件变更指纹检测、短窗口下 General 设置与 Provider 列表滚轮滚动、人工译文保存与实时应用，跨版本 `ConfigUi` 四标签渲染、标签切换与 Done 关闭流程，以及 `/autoi18n config` 打开设置页时延迟到下一客户端 tick 的处理。
- 游戏内验证：在 Minecraft 26.4 Fabric 开发客户端中验证了生成的资源包被识别、选中且为 required/TOP；重载后 `ja_jp` 覆盖文本即时生效；使用本地 mock OpenAI 服务完成端到端自动翻译（批量请求、缓存写入、语言文件生成、热重载、游戏内语言查询命中机器译文）；自动打开配置页并依次通过真实鼠标事件（SDL 左键）切换 General / Providers / Namespaces / Report & Logs 四个标签页完成构建与渲染。在 Minecraft 26.4 NeoForge 开发客户端中验证了模组扫描（目录内容根 + 语言命名空间识别）、扫描后自动重载、三参 `ClientLanguage` 注入（`ja_jp` 覆盖文本命中）、配置页自动打开与四标签切换。在 Minecraft 1.20.1 Forge 开发客户端中验证了模组扫描（安全 JAR 内容根 + 语言命名空间识别）、扫描后自动重载、`ClientLanguage` 注入（`ja_jp` 覆盖文本命中），以及在开发环境模组加载提示页上打开配置页并依次切换 General / Providers / Namespaces / Report & Logs 四个标签页。

### 项目结构

```
core/                                         纯 Java 17 核心逻辑（扫描、校验、缓存、引擎、资源包构建、导出、Provider SPI 与 19 个 Provider）
client-common/                                与 Minecraft 无关的客户端运行时、四页 ConfigUi、自绘控件、语言资源（en_us / zh_cn）
adapters/mc-common/                           1.20.1–26.4 通用的 ClientLanguage / LanguageManager Mixin 与客户端命令注册
adapters/mc-legacy-a/                         1.20.1 / 1.21.1 的 Screen、UiCanvas、ClientPlatform 适配
adapters/mc-legacy-b/                         1.21.11 的 Screen、UiCanvas、ClientPlatform 适配
adapters/mc-modern/                           26.4 的 Screen、UiCanvas、ClientPlatform 适配
adapters/neoforge-mixins/                     NeoForge 三参 ClientLanguage 构造与 componentStorage 适配 Mixin
platforms/fabric-1.20.1 … fabric-26.4         Fabric 入口、ModMenu 集成、快捷键、Fabric 元数据与 Mixin 配置
platforms/neoforge-1.21.1 … neoforge-26.4     NeoForge 入口、模组扫描（ModList / IModFile / JarContents）、快捷键、neoforge.mods.toml、pack.mcmeta 与 Mixin 配置
platforms/forge-1.20.1                        Forge 1.20.1 入口、模组扫描（ModList / IModFile / SecureJar）、mods.toml（legacyforge + refmap）
platforms/forge-26.4                          Forge 26.4 入口、模组扫描（ModList / IModFile / SecureJar）、mods.toml（ForgeGradle 7 + 新事件总线）
core/src/test/                                JUnit 5 核心逻辑测试
client-common/src/test/                       ConfigUi 与语言文件对齐测试
```

---

## English

### What AutoI18n does

- **Discovers missing keys**: scans `assets/<namespace>/lang/*.json` of loaded mods from directory roots and jar archives (`en_us.json` as the source locale), computes missing keys and coverage for the active target locale, merges entries when several mods share a namespace and tracks which mod owns each key. Built-in game containers (`minecraft`, `java`, `fabricloader`) stay outside the mod scan.
- **Target locale**: follows the current game language by default, or can be fixed to any locale such as `zh_cn`, `ja_jp`, `en_us` or `pt_br`.
- **Missing keys first**: existing official target translations are preserved. An advanced option enables refreshing translations that AutoI18n itself wrote earlier, tracked by the hash of the replaced target text.
- **Batched translation engine**: merges a namespace into batches (configurable size), asks for a JSON `key -> translation` mapping, retries missing keys and parse failures, supports timeout, retry count, exponential backoff, request delay and cancellation. All network work runs on the `autoi18n-worker` background thread.
- **Placeholder and format protection**: validates that `%s`, `%d`, `%1$s`, `%.2f`, `%%`, `\n` counts, Minecraft formatting codes (`§a`), `{0}`/`{name}`, `${...}` and `%key%` survive translation. Invalid results are never cached or injected, are recorded as failures and shown in the UI while the game falls back to English. Every rule group can be toggled in the settings screen.
- **Local cache**: `config/autoi18n/cache/<provider>/<locale>/<namespace>.json` stores source text and its SHA-256 hash; changed source text triggers a fresh translation. Entries edited by hand are detected and treated as manual translations (`origin: manual`) that take precedence.
- **Override files and translation editor**: human revisions in `config/autoi18n/overrides/<locale>/<namespace>.json` win over cached machine output, feed the runtime resource pack and are merged into exports when "Use overrides on export" is enabled. Selecting a namespace in **Namespaces** and pressing **Edit** opens a scrollable editor showing each key with its source text and current translation; **Save & Apply** writes the override file, rebuilds the runtime pack and reloads client resources so the change applies in game immediately. External edits to `overrides` or `cache` files are detected by a one-second fingerprint watcher and applied automatically while the game is running.
- **Responsive layout**: on small windows the settings screen scrolls with the mouse wheel (General settings, Providers list and fields, Namespaces list and editor, Report log, each with a scrollbar) so every control stays inside the visible area and remains clickable; provider descriptions and field hints appear in the bottom status bar while a field is focused.
- **Runtime injection**: writes `config/autoi18n/generated/pack.mcmeta` and `assets/<namespace>/lang/<locale>.json` containing only entries supplied by AutoI18n. On every platform `ClientLanguageMixin` merges the `RuntimeTranslations` result into a new mutable map and assigns it back to `ClientLanguage.storage` once the client language table is built (vanilla passes an immutable map), and `LanguageManagerMixin` triggers the external-reload hook after language reloads; all three NeoForge builds additionally use `ClientLanguageComponentMixin` to perform the same injection in the three-argument constructor and integrate with the `componentStorage` component language cache. Fabric 26.4 also appends the generated pack as required at `TOP` after `BuiltInPackSource.loadPacks` through `BuiltInPackSourceMixin`, using resource pack format 104 with `min_format`/`max_format`. After translation or configuration changes the client reloads resources so translations apply immediately, while official translations stay untouched by default.
- **Chat translation**: incoming player chat, server system messages and action bar notices are captured by `ChatListenerMixin` (plus `ChatOverlayMixin` on 26.4), auto-detected and translated into the effective target locale. The original line stays visible and the translation is appended as an extra line below it (action bar translations are shown in the overlay). Translation runs on a dedicated `autoi18n-chat` background thread with an in-memory cache, duplicate suppression and a 500-character limit, and can be toggled with "Translate chat messages" in **General** (enabled by default).
- **Export**: writes UTF-8 pretty, key-sorted `<namespace>/<locale>.json` files under `config/autoi18n/exports/` merging official target translations with AutoI18n additions, plus `report.json` with per-namespace `en_us` key counts, original translations, added machine translations, failed keys, coverage before/after, low-coverage namespaces and mods without an `en_us` lang file. "Missing keys only" and "Use overrides on export" are selectable.
- **Vanilla Screen host with cross-version custom widgets** (`ConfigUi` plus per-version `UiCanvas` adapters) and four tabs: **General** (target mode, fixed locale, auto-translate timing, chat translation toggle, overwrite option, batching, timeout, retries, delays, threshold, export options, protection rules), **Providers** (profile list/new/delete/activate, provider type picker, fields with masked secret inputs, Test Connection), **Namespaces** (mod owners, key/translated/coverage/to-translate counts, per-namespace and global translate, export, rescan, translation editor with live apply), **Report & Logs** (status, last error, live progress while translating: current namespace, processed/total, translated/failed/cache/override/batch/request counts and current request key, config warning, last export summary, failed keys, low-coverage namespaces, mods without `en_us`, scan warnings).
- **Key bindings**: four actions (open settings, translate missing keys, export, reload generated pack), with no default key assigned, configurable under Controls → Key Binds → AutoI18n and handled on client ticks.
- **Client commands**: `/autoi18n translate [namespace|all]`, `/autoi18n export`, `/autoi18n status`, `/autoi18n reload`, `/autoi18n config`.
- **ModMenu integration**: all four Fabric builds ship a `modmenu` entrypoint plus `suggests` metadata; NeoForge and Forge expose their mod-list config entry through `IConfigScreenFactory`, `ConfigScreenHandler` and `MinecraftForge.registerConfigScreen`; every platform also opens settings from key bindings or `/autoi18n config`.
- **Startup behaviour**: a background scan reports how many keys are ready to translate in a neutral notice; network requests start only when you click translate or enable automatic translation after startup / resource reloads in settings.
- **Bilingual UI**: every mod UI string resolves through `LocalizedText` → `Component.translatable`; `assets/autoi18n/lang/en_us.json` and `zh_cn.json` contain the same 233 keys with matching placeholders.

### Support matrix

| Loader | Minecraft | Java | Artifact (`platforms/<module>/build/libs/`) |
| --- | --- | --- | --- |
| Fabric (Loom 1.19.7) | 1.20.1 | 17 | `autoi18n-fabric-1.20.1-0.1.0.jar` |
| Fabric (Loom 1.19.7) | 1.21.1 | 21 | `autoi18n-fabric-1.21.1-0.1.0.jar` |
| Fabric (Loom 1.19.7) | 1.21.11 | 21 | `autoi18n-fabric-1.21.11-0.1.0.jar` |
| Fabric (Loom 1.19.7) | 26.4 | 25 | `autoi18n-fabric-26.4-0.1.0.jar` |
| NeoForge (ModDevGradle 2.0.150) | 1.21.1 | 21 | `autoi18n-neoforge-1.21.1-0.1.0.jar` |
| NeoForge (ModDevGradle 2.0.150) | 1.21.11 | 21 | `autoi18n-neoforge-1.21.11-0.1.0.jar` |
| NeoForge (ModDevGradle 2.0.150) | 26.4 | 25 | `autoi18n-neoforge-26.4-0.1.0.jar` |
| Forge (ModDevGradle legacyforge 2.0.150) | 1.20.1 | 17 | `autoi18n-forge-1.20.1-0.1.0.jar` |
| Forge (ForgeGradle 7) | 26.4 | 25 | `autoi18n-forge-26.4-0.1.0.jar` |

Every jar is a client-only mod (`environment = client` / `dist = CLIENT` / `clientSideOnly`) bundling the full core, client runtime, four-tab settings UI, the Minecraft-version adapter and Mixins. Quilt runs the Fabric builds directly.

### Scope

AutoI18n translates and distributes existing mod lang keys. When text lives directly in Java code, extracting it into the mod's lang file makes it available to AutoI18n; the settings screen and `report.json` explicitly flag mods without an `en_us` lang file or with low coverage. Machine output is a draft for upstream pull requests and is best reviewed by a person before merging.

### Requirements

| Loader | Minecraft | Loader version | Required | Optional |
| --- | --- | --- | --- | --- |
| Fabric | 1.20.1 | Fabric Loader >= 0.15.11 | Fabric API >= 0.92.0 | ModMenu >= 7.2.2 |
| Fabric | 1.21.1 | Fabric Loader >= 0.16.14 | Fabric API >= 0.116.0 | ModMenu >= 11.0.0 |
| Fabric | 1.21.11 | Fabric Loader >= 0.18.4 | Fabric API >= 0.141.0 | ModMenu >= 17.0.0 |
| Fabric | 26.4 | Fabric Loader >= 0.20.1 | Fabric API >= 0.169.3 | ModMenu >= 22.0.0-rc.1 |
| NeoForge | 1.21.1 | >= 21.1.0, < 21.2.0 | — | — |
| NeoForge | 1.21.11 | >= 21.11.0, < 21.12.0 | — | — |
| NeoForge | 26.4 | >= 26.4.0.0, < 26.5.0.0 | — | — |
| Forge | 1.20.1 | >= 47 | — | — |
| Forge | 26.4 | >= 67 | — | — |

Java follows the Minecraft version: Java 17 for 1.20.1, Java 21 for 1.21.x and Java 25 for 26.4.

### Quick start

1. Pick the `autoi18n-<loader>-<mc version>-0.1.0.jar` that matches your loader and Minecraft version and put it into the instance `mods/` folder; Fabric builds need Fabric API, and ModMenu is optional.
2. Open settings after launch: run `/autoi18n config` in chat, open Mod Menu → AutoI18n → Configure, or bind a key to “AutoI18n: Open Settings” under Options → Controls → Key Binds → AutoI18n (no default key assigned).
3. On **Providers**, configure your translation service: fill `baseUrl`, `model` and related fields. Secrets may be literal values or `env:VARIABLE_NAME` references (e.g. `env:OPENAI_API_KEY`). **Test Connection** sends one short sample. For a keyless setup, press **New**, switch **Provider type** to **Google Translate (free web endpoint, no key)**, **Bing Translator (free endpoint, no key)** or **MyMemory (free, no key)**, leave `baseUrl` empty and, when the public endpoint needs a proxy, set `proxy` to a local HTTP proxy such as `http://127.0.0.1:7890`; then press **Set Active** and **Save & Apply**.
4. On **General**, review the settings (the target locale always follows the game language), then press **Save & Apply**.
5. On **Namespaces**, review the scan and press **Translate** for one namespace or **Translate All**. When finished, the generated pack is rebuilt and resources reload automatically. **Stop** cancels safely after the current request step.
6. To polish translations by hand, select a namespace on **Namespaces**, press **Edit**, modify or fill in translations in the scrollable list (the full source text is shown in the bottom status bar while a field is focused) and press **Save & Apply**: the change is stored in `config/autoi18n/overrides/<locale>/<namespace>.json` and applied live. Editing that override file or a `cache` file directly also takes effect automatically within about one second.
7. Press **Export** to produce `config/autoi18n/exports/<namespace>/<locale>.json` and `report.json`, review the drafts and use the language JSON for an upstream pull request.

### Providers (18 implementations, including 3 keyless free endpoints)

No endpoint or secret is hardcoded; every `baseUrl` is supplied by you in the settings screen or `config/autoi18n/config.json`. The URLs below are public API examples that can be replaced with proxies or self-hosted endpoints.

| Type ID | Service | Key fields | Request shape | Example baseUrl |
| --- | --- | --- | --- | --- |
| `openai_compatible` | OpenAI-compatible Chat Completions (OpenAI, DeepSeek, OpenRouter, SiliconFlow, vLLM, LM Studio, ...) | `baseUrl`, `model`, `apiKey` (optional), `temperature`, `extraBodyJson` | One batched JSON mapping per request | `https://api.openai.com/v1`, `https://api.deepseek.com/v1`, `https://openrouter.ai/api/v1`, `http://localhost:8000/v1` |
| `google_free` | Google Translate free web endpoint (no key) | `baseUrl` (default `https://translate.googleapis.com`), `proxy` (optional HTTP proxy) | Short texts joined per line into one request, per-key fallback | `https://translate.googleapis.com` |
| `free_auto` | **Default**: Free Auto (no key, Bing web translator first, automatic MyMemory fallback) | `email` (optional, raises MyMemory quota), `proxy` (optional) | One text per request with automatic fallback | — |
| `bing_free` | Bing Translator free web endpoint (no key, reads the translator page token and translates one text per request; reachable from mainland China) | `baseUrl` (default `https://cn.bing.com`), `proxy` (optional) | One form request per item | `https://cn.bing.com` |
| `mymemory` | MyMemory free API (no key, optional email raises the daily quota) | `baseUrl` (default `https://api.mymemory.translated.net`), `email` (optional), `proxy` (optional) | One request per key | `https://api.mymemory.translated.net` |
| `anthropic` | Anthropic Claude Messages | `baseUrl`, `model`, `apiKey`, `apiVersion`, `maxTokens`, `temperature` | One batched JSON mapping per request | `https://api.anthropic.com/v1/messages` |
| `gemini` | Google Gemini generateContent | `baseUrl`, `model`, `apiKey`, `temperature` | One batched JSON mapping per request | `https://generativelanguage.googleapis.com/v1beta` (appends `/models/<model>:generateContent`) |
| `deepl` | DeepL API Free / Pro | `baseUrl`, `apiKey` | One batched array per request | `https://api-free.deepl.com/v2/translate` or `https://api.deepl.com/v2/translate` |
| `google_v2` | Google Cloud Translation v2 | `baseUrl`, `apiKey` | One batched array per request, key sent via `X-Goog-Api-Key` header | `https://translation.googleapis.com/language/translate/v2` |
| `azure_translator` | Microsoft Azure Translator v3 | `baseUrl`, `apiKey`, `region` (optional) | One batched array per request, `api-version=3.0` | `https://<resource>.cognitiveservices.azure.com` |
| `aws_translate` | Amazon Translate `TranslateText` with AWS SigV4 | `baseUrl`, `region`, `accessKeyId`, `accessKeySecret`, `sessionToken` (optional) | One text per request with request delay | `https://translate.us-east-1.amazonaws.com` |
| `baidu` | Baidu Translate general API with MD5 signature | `baseUrl`, `appId`, `appSecret` | One text per request with request delay | `https://fanyi-api.baidu.com/api/trans/vip/translate` |
| `youdao` | Youdao Translate v3 with SHA-256 signature | `baseUrl`, `appId` (AppKey), `appSecret` | One text per request with request delay | `https://openapi.youdao.com/api` |
| `tencent_tmt` | Tencent Cloud TMT `TextTranslate` with TC3-HMAC-SHA256 | `baseUrl`, `secretId`, `secretKey`, `region` (optional) | One text per request with request delay | `https://tmt.tencentcloudapi.com` |
| `aliyun_mt` | Alibaba Cloud MT `TranslateGeneral` (2018-10-12) with RPC HMAC-SHA1 | `baseUrl`, `accessKeyId`, `accessKeySecret`, `region` (optional) | One text per request with request delay | `https://mt.cn-hangzhou.aliyuncs.com` |
| `volcengine_mt` | Volcengine MT `TranslateText` with HMAC-SHA256 Signature V4 | `baseUrl`, `region`, `accessKeyId`, `accessKeySecret` | One text per request with request delay | `https://translate.volcengineapi.com` |
| `libretranslate` | LibreTranslate / self-hosted | `baseUrl`, `apiKey` (optional) | One batched array per request | `http://localhost:5000` |
| `ollama` | Local Ollama | `baseUrl`, `model`, `apiPath` (default `/api/chat`, or `/api/generate`), `apiKey` (optional) | One batched JSON mapping per request | `http://localhost:11434` |
| `custom_http` | Custom HTTP JSON for arbitrary JSON APIs | `baseUrl`, `method`, `headersJson`, `bodyTemplate`, `responsePath`, `apiKey` (optional) | One text per request with placeholders `{{text}}`, `{{textRaw}}`, `{{from}}`, `{{to}}`, `{{apiKey}}` | any |

Secrets accept literal values or `env:VARIABLE_NAME`. Logs and error messages redact resolved secret values, `Authorization: Bearer ...`, `x-api-key`, `api_key=...` and similar fields to `***`. Providers plug in through the `TranslationProvider` SPI and `ProviderRegistry`; register additional implementations with `ProviderRegistry.builtin().register(descriptor)`.

### Configuration fields (`config/autoi18n/config.json`)

| Field | Default | Description |
| --- | --- | --- |
| `schemaVersion` | `1` | Config schema version |
| `autoTranslateOnStartup` | `false` | Start translating automatically after the startup scan (default is scan plus notification only) |
| `autoTranslateAfterReload` | `false` | Scan and translate after external resource reloads |
| `overwriteExistingMachineTranslations` | `false` | Refresh translations previously written by AutoI18n, tracked by replaced-target hash |
| `translateChatMessages` | `true` | Automatically translate client chat, system messages and action bar notices |
| `batchSize` | `30` | Maximum keys per request (1–100) |
| `timeoutSeconds` | `45` | Per-request timeout (5–300) |
| `maxRetries` | `2` | Retries for retryable errors, missing keys and parse failures (0–10) |
| `retryBackoffMs` | `1000` | Base retry backoff in milliseconds, exponential up to 5 minutes |
| `requestDelayMs` | `250` | Global default request delay (used when a Provider has no value) |
| `maxConcurrency` | `8` | Global total concurrency cap (1–50, limited by the player's device); effective concurrency = min(global cap, current Provider `concurrency`) |

Each Provider profile also has:
| Field | Description |
| --- | --- |
| `concurrency` | Per-provider concurrency (1–50); blank uses the type default (`free_auto`/`bing_free` 2, `mymemory`/`google_free` 1, Aliyun/Tencent/Volcengine 8, OpenAI-compatible 4, ...) |
| `requestDelayMs` | Per-provider request delay; blank uses the type default (free 300–500ms, paid 100–200ms) |
| `activeProvider` | first profile (`openai`) | Selected provider profile |
| `providers[]` | one `openai_compatible` profile | `name`, `type`, `enabled`, `settings` |
| `exportDirectory` | `config/autoi18n/exports` | Export folder relative to the game directory or absolute |
| `exportMissingOnly` | `false` | Export only keys supplied or overridden by AutoI18n |
| `useOverridesOnExport` | `true` | Merge `overrides/<locale>/<namespace>.json` into exports |
| `lowCoverageThreshold` | `0.25` | Low-coverage mark (0–1; entered as 0–100 in the UI) |
| `protection.checkPrintf` | `true` | Validate printf placeholders (`%s`, `%d`, `%1$s`, `%.2f`, `%%`) |
| `protection.checkNewlines` | `true` | Validate `\n` counts |
| `protection.checkFormattingCodes` | `true` | Validate `§a` style formatting sequences |
| `protection.checkBracePlaceholders` | `true` | Validate `{0}` / `{name}` |
| `protection.checkDollarPlaceholders` | `true` | Validate `${name}` |
| `protection.checkPercentPlaceholders` | `true` | Validate `%key%` |

### Runtime directory layout

```
config/autoi18n/
├── config.json
├── cache/<provider>/<locale>/<namespace>.json
├── cache/.index/...
├── cache/.failures/.../<namespace>.json
├── overrides/<locale>/<namespace>.json
├── generated/
│   ├── pack.mcmeta
│   └── assets/<namespace>/lang/<locale>.json
└── exports/
    ├── report.json
    └── <namespace>/<locale>.json
```

### Building and testing

The project is a single Gradle 9.8.2 multi-module build with the Gradle Wrapper included. It uses Java 17, 21 and 25 toolchains (17 for 1.20.1 modules, 21 for 1.21.x modules, 25 for 26.4 modules); pointing `JAVA_HOME` at JDK 25 is enough because Gradle selects the installed JDKs through Java Toolchain. When toolchains are not auto-detected, pass `-Dorg.gradle.java.installations.paths=<jdk17>,<jdk21>,<jdk25>`.

```powershell
.\gradlew.bat build                    # build all nine platform modules and run every unit test
.\gradlew.bat :core:test :client-common:test   # unit tests only
.\gradlew.bat :fabric-26.4:build       # build one platform module (Fabric 26.4 shown)
.\gradlew.bat :neoforge-26.4:runClient # launch that platform's development client (same for fabric-1.20.1, neoforge-1.21.11, forge-1.20.1, ...)
```

- 78 JUnit 5 tests cover language scanning (directory and jar archive roots)/merging/coverage/diff, placeholder validation, cache hits and source-change invalidation, manual cache-edit detection, override precedence and invalid overrides, batched JSON parsing (fenced output, partial mappings), retry/backoff/fallback/cancel, fail-fast non-retryable errors, overwritten machine translation tracking, request construction/response parsing/signing for all 19 providers (Baidu MD5, Youdao v3, Tencent TC3, Aliyun RPC, Volcengine V4, AWS SigV4; Google free line batching and fallback, Bing translator page token fetch and 401 refresh, MyMemory per-key requests and quota errors, per-provider HTTP proxy), `env:` secret resolution and redaction, real localhost HTTP transport with timeout, generated resource pack and export report, mod language file parity (233 aligned keys with matching placeholders), merging into the immutable language map during injection, sorted override file writing/removal, cache/override change fingerprinting, mouse-wheel scrolling of General settings and the Provider list in a short window, manual translation saving with live application, the cross-version `ConfigUi` four-tab rendering, tab switching and Done close flow, and deferring the settings screen opened by `/autoi18n config` to the next client tick.
- Verified in a Minecraft 26.4 Fabric development client: the generated pack is discovered, selected and reported as required/TOP; a reload makes an override visible immediately in `ja_jp`; an end-to-end run against a local mock OpenAI-compatible server performed batched translation, wrote caches and language files, hot-reloaded resources and resolved the machine translation in-game; the settings screen opened and cycled through General / Providers / Namespaces / Report & Logs using real mouse events (SDL left button). In a Minecraft 26.4 NeoForge development client the run verified mod scanning across content roots and language namespaces, the reload after scanning, the three-argument `ClientLanguage` injection (resolving an override in `ja_jp`), and the settings screen opening and cycling all four tabs. In a Minecraft 1.20.1 Forge development client the run verified mod scanning across secure jar content roots and language namespaces, the reload after scanning, `ClientLanguage` injection (resolving an override in `ja_jp`), and the settings screen opening over the development-environment mod loading notice and cycling through General / Providers / Namespaces / Report & Logs.

### Project layout

```
core/                                         pure Java 17 core (scanner, validation, cache, engine, pack builder, exporter, provider SPI and 19 providers)
client-common/                                Minecraft-independent client runtime, four-tab ConfigUi, custom widgets, language resources (en_us / zh_cn)
adapters/mc-common/                           shared 1.20.1–26.4 ClientLanguage / LanguageManager mixins and client command registration
adapters/mc-legacy-a/                         1.20.1 / 1.21.1 Screen, UiCanvas and ClientPlatform adapter
adapters/mc-legacy-b/                         1.21.11 Screen, UiCanvas and ClientPlatform adapter
adapters/mc-modern/                           26.4 Screen, UiCanvas and ClientPlatform adapter
adapters/neoforge-mixins/                     NeoForge three-argument ClientLanguage constructor and componentStorage mixin
platforms/fabric-1.20.1 … fabric-26.4        Fabric entry points, ModMenu integration, key bindings, metadata and mixin configs
platforms/neoforge-1.21.1 … neoforge-26.4    NeoForge entry points, mod scanning (ModList / IModFile / JarContents), key bindings, neoforge.mods.toml, pack.mcmeta and mixin configs
platforms/forge-1.20.1                        Forge 1.20.1 entry point, mod scanner (ModList / IModFile / SecureJar) and mods.toml (legacyforge + mixin refmap)
platforms/forge-26.4                          Forge 26.4 entry point, mod scanner (ModList / IModFile / SecureJar) and mods.toml (ForgeGradle 7 + new event bus)
core/src/test/                                JUnit 5 core logic tests
client-common/src/test/                       ConfigUi and language file parity tests
```

## License

MIT. See [LICENSE](LICENSE).
