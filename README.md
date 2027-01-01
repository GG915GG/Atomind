# Atomind

一款注重隐私、性能与 KV-Cache 稳定性的原生 Android AI 对话客户端（Kotlin + Jetpack Compose / Material 3）。

## 核心特性

- **多协议 LLM 接入**：支持 OpenAI Chat Completions、Anthropic Messages、Gemini、DeepSeek 等，内置 39 个常用供应商预设、自动拉取模型列表与思考等级（Thinking Effort）调节。
- **KV-Cache 友好架构**：
  - `web_search` / `bash` / `skill` 等核心工具定义在会话开始时冻结快照，不随开关或中途变更破坏前缀缓存；
  - `SKILL.md` 目录与搜索引擎切换通过尾部 `<system-reminder>` 增量通知；
  - 当前时间与动态世界书采用临时尾部注入。
- **多协议联网搜索**：内置免费必应（RSS 主通道 + HTML/全球回退）、DeepSeek 官方 Search（支持 `text` / `text_to_image` / `image_to_image`）、博查、Tavily、Serper、Brave、Exa、智谱、Jina、SearXNG 及**自定义通用搜索 API**。
- **语音输入与合成（ASR / TTS）**：统一的主从二级供应商编辑页，支持 DeepSeek、阿里云 DashScope/Qwen、硅基流动、OpenAI、Groq 及自定义 OpenAI 兼容接口；支持边流式输出边语音输入。
- **内置 Linux 沙盒 & Shizuku**：
  - 支持 **禁止 / 自动（辅助模型审批风险命令）/ 完全** 三档 Shell 权限；
  - 支持会话工作区隔离、模块启用/卸载与远程下载恢复；
  - 可选实验性 Shizuku 宿主机 Shell（零依赖反射，安全降级）。
- **角色扮演（酒馆 SillyTavern V2/V3 兼容）**：独立微信式角色会话列表（不污染主抽屉），支持 PNG/JSON 角色卡导入、世界书关键词/正则触发、提示词变量替换与可选命中提示。
- **Agent Skills (`SKILL.md`)**：支持导入 `.md`、新建、编辑、启停与按需加载正文。
- **长对话压缩与辅助模型**：支持 `/compact` 指令或可显隐的顶栏压缩按钮；自动压缩支持「按上下文比例 %」或「固定 token 数」；支持单独配置压缩、标题、Shell 审批辅助模型。
- **翻译与外观**：内置全屏翻译页与单条消息翻译；支持 Warm / Aurora 双设计语言、纯黑 OLED、液态玻璃与多语言界面（中 / 英 / 日）。

## 下载安装

前往 [Releases](https://github.com/GG915GG/Atomind/releases) 下载最新 `Atomind-v0.1.0.apk`。

## 本地构建

```bash
# Release 签名配置（勿提交到仓库）：
# 方式一：环境变量 ATOMIND_STORE_FILE / ATOMIND_STORE_PASSWORD / ATOMIND_KEY_ALIAS / ATOMIND_KEY_PASSWORD
# 方式二：在项目根目录创建 keystore.properties（已在 .gitignore 中忽略）

gradle :app:assembleRelease --no-daemon
```

## 隐私与安全

- 所有 API Key、对话记录、记忆、角色卡与技能均仅保存在设备本地。
- 仓库不包含任何签名私钥、个人配置文件、调试日志或构建产物。

## License

MIT