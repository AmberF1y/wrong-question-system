# 错题整理与滚动复习系统

面向个人学习场景的错题整理与固定规则滚动复习全栈应用，同时作为 Java / Vue 工程实践项目。

## RAG 评测结果与失败案例

### 第三轮 · 多子问拆分与答案事实校验

[中文对照报告](evaluation/rag/verified/2026-12-25-RAG多子问与事实校验报告.md) · [失败案例](evaluation/rag/verified/2026-12-25-RAG多子问与事实校验报告.md#失败案例) · [66 条逐题复核](evaluation/rag/verified/留出集逐题复核.md) · [旧题回归](evaluation/rag/verified/旧题逐题回归.md) · [原始结果与复现](evaluation/rag/verified/README.md)

用 107 道新编模拟题、18 条开发查询和 66 条独立留出查询做四组对照。另用前两轮 28 和 100 条旧留出查询做回归。向量、重排、生成和校验都运行本地模型。以下只统计新留出集。

| 指标 | 第二轮策略重跑 | 只加拆分 | 只加校验 | 拆分与校验 |
| --- | ---: | ---: | ---: | ---: |
| 可答题完整且有据 | 26/42 | **31/42** | 24/42 | 28/42 |
| 其中多问完整且有据 | 18/24 | **23/24** | 17/24 | 21/24 |
| 部分缺证仍发起生成 | 8/8 | 0/8 | 8/8 | 0/8 |
| 应拒答却展示答案 | 4/24 | 0/24 | 4/24 | 0/24 |
| 展示了不合格答案，含引用错误 | 12/66 | 5/66 | 10/66 | **3/66** |

四组均召回 70/70 个证据点。分项生成和缺证时提前停止带来了主要收益。拆分后再校验，挡住 2 条不合格回答，也误拦了 3 条正确回答。旧题出现拆分丢失上下文的退步。两个开关默认关闭，建议先[单独试用拆分](docs/rag-usage.md#多子问拆分与事实校验)。

### 第二轮 · 四科错题库与候选重排

[中文对照报告](evaluation/rag/expanded/2026-12-25-RAG二次评测报告.md) · [失败案例](evaluation/rag/expanded/2026-12-25-RAG二次评测报告.md#失败案例) · [100 条逐题复核](evaluation/rag/expanded/留出集逐题复核.md) · [原始结果与复现步骤](evaluation/rag/expanded/README.md)

在 267 道自编模拟错题上新增 160 条标注查询。用 60 条开发查询选定 BGE 重排阈值，在另外 100 条查询上用本地 Qwen 向量和回答模型做对照。各组复用同一份向量，未使用个人学习记录。

| 新留出集指标 | 第一轮过滤 | 加 BGE 重排及过滤 | 再加严格回答 |
| --- | ---: | ---: | ---: |
| 无资料仍返回片段 | 24/40 | 4/40 | 4/40 |
| 可答题返回集宏精确率 | 58.64% | 84.86% | 84.86% |
| 找到的标注证据点 | 78/78 | 76/78 | 76/78 |
| 无资料仍输出回答 | 18/40 | 3/40 | 2/40 |
| 可答题完整且有据 | 33/60 | 26/60 | 34/60 |

主要收益是减少无依据作答。可答题仅净增 1 条通过，另有 11 条从通过变为失败。复跑上一轮 28 条旧题时，证据保留从 19/19 降到 15/19。重排和严格回答默认关闭，试用前请看 [调用代价和配置](docs/rag-usage.md#可选重排与严格回答)。

在仓库根目录执行 `node scripts/rag/check-expanded.mjs` 可从归档重算指标，核对分组、引用和逐题判定，无需启动模型或数据库。

### 第一轮 · 混合检索与低证据候选过滤

[中文评测报告](evaluation/rag/real/2026-12-10-真实RAG评测报告.md) · [失败案例](evaluation/rag/real/2026-12-10-真实RAG评测报告.md#失败案例) · [留出集逐题复核](evaluation/rag/real/留出集逐题复核.md) · [复现步骤](evaluation/rag/real/README.md)

用本地 Qwen 向量与回答模型，在同一套 28 条留出查询上比较原混合检索和加入低证据候选过滤后的表现。两组复用同一向量缓存，过滤阈值在开发集确定。

| 留出集指标 | 优化前 | 优化后 |
| --- | ---: | ---: |
| 无资料问题仍返回片段 | 13/13 | 7/13 |
| 找到的标注证据点 | 19/19 | 19/19 |
| 可答问题中内容完整且有证据支持 | 9/15 | 11/15 |
| 无资料问题明确提示资料不足 | 0/13 | 6/13 |

优化后仍有 5 个无资料问题通过引用校验却未被拒答，一道 LEFT JOIN 题虽然找到了正确证据，结论仍被答反。评测使用仓库自编教学样例，候选过滤默认关闭，可用 `RAG_EVIDENCE_GATE_ENABLED` 启用。

启动项目后，在学习助手输入问题，点击「预览关键词检索」即可查看原文、命中词和排序依据，无需配置模型。

## 当前功能与 v1.0.0 第一版

F-001～F-008 与 R-001 均已完成。R-001 已完成版本号、产品边界、本地长期
使用、正式备份、真实使用、发布回归、Pull Request #9 合并、带注释标签
`v1.0.0` 和中文 GitHub Release。标签准确指向最终发布内容提交 `99f31ec`，
项目第一版已正式发布。

以下功能列表反映当前代码；既有 `v1.0.0` 标签只包含 F-001～F-008 和 R-001。

- 健康检查；
- 树形知识点创建、修改、移动和严格删除；
- 错题创建、详情、分页、科目筛选、修改和删除；
- 固定规则滚动复习队列；
- 四级掌握程度评价；
- 连续两次“熟练”后进入已掌握状态；
- 已掌握错题手动重新加入复习；
- 普通到期队列清空后的每日已掌握题随机抽查；
- 复习当前状态与不可变事件历史；
- 基于 JPA `@Version` 的乐观锁并发保护；
- Flyway 数据库版本迁移；
- 独立 MySQL 测试数据库；
- Vue 桌面端应用布局、导航和后端连接状态；
- 知识点树的查看、创建、修改、同树移动和严格删除；
- 错题录入、分页列表、科目与掌握状态筛选、详情、修改和删除；
- 加载、空数据、404、Validation、409 和连接失败反馈；
- 复习状态摘要展示；
- 每日复习页面、全部科目或单科目动态队列及按需查看答案；
- 四级评价、服务器结果展示、手动进入下一题和空队列反馈；
- 评价响应不确定时禁止自动重发，并通过服务器状态同步恢复；
- 已掌握错题详情中的重新加入确认和今日复习入口。
- 单题单张可选图片的上传、读取、替换、单独移除和随题删除清理；
- PNG、JPEG、WebP、GIF 内容签名校验与 20 MiB 上限；
- 创建页和编辑页的图片选择、本地预览、替换与移除；
- 详情页和每日复习页的响应式图片、大图查看和局部失败重试；
- 服务端生成相对存储键，图片保存在可配置的本地文件系统目录。
- AI 图片辅助录入与任务 / 调用管理；配置见 [AI 使用说明](docs/ai-usage.md)。
- 基于个人错题文本的 RAG 学习助手：关键词 / 可选真实向量混合检索、引用原文、会话恢复、来源变更提示；配置见 [学习助手说明](docs/rag-usage.md)。
- 只读关键词检索预览，以及可复现的关键词与真实模型评测。使用方法见 [RAG 评测说明](evaluation/rag/README.md)。

当前不包含 Dashboard、趋势统计、薄弱知识点、复习历史页面、自适应
复习算法、用户系统、对象存储、多图片和部署。

当前代码已包含 F-011～F-013；既有 `v1.0.0` 标签不包含这些功能。未配置真实
模型时，学习助手仍可检索真实错题原文，不会生成模拟回答。代码提供至 V7 的
数据库迁移，首次启动会顺序执行尚未应用的迁移；正式使用前按本地说明备份。
上述三项功能已于 2026-10-13 通过 [PR #12](https://github.com/AmberF1y/wrong-question-system/pull/12)
合并到 `main`，完整交付记录见 [项目状态](docs/project-status.md)。

F-009 数学公式渲染和 F-010 已掌握题随机抽查均已完成自动化验证与浏览器
人工验收。F-010 在普通到期队列清空后每日最多提供一道已掌握题抽查，并具备
30 天同题冷却、失败重新入队和并发保护；该能力不属于既有 `v1.0.0` 标签内容。

`v1.0.0` 的第一版完成标准是“录入 → 保存 → 调度 → 复习 → 评价 → 再调度”
核心闭环可以在 Windows 桌面浏览器中长期自用。Dashboard、学习反馈和部署
进入后续版本候选，不阻断第一版发布。

F-011 / F-012 提供 AI 图片辅助录入和任务与调用中心：持久化识别任务、原图
对照草稿、现有知识点推荐、人工确认保存、有限
重试/取消、每日额度、分页调用明细、用量与成本估算，以及重启和不确定响应恢复。
默认关闭外部调用；设置 `AI_MODE=demo` 可无密钥演示，真实模式通过环境变量
接入支持图片的兼容模型。配置、故障处理、备份和演示见 [AI 使用说明](docs/ai-usage.md)。

F-013 提供基于个人错题库的学习助手：默认使用中文关键词检索真实原文，
配置模型后可生成带来源引用的回答，并可启用真实向量混合检索。会话和问答
任务持久化，原题修改或删除后提示来源变化。向量、重排、回答和校验请求都纳入统一调用中心。
配置、演示步骤与效果验收见 [学习助手说明](docs/rag-usage.md)。

## 技术栈

### 后端

- Java 21
- Spring Boot 4.1.1
- Spring MVC
- Spring Data JPA / Hibernate
- MySQL
- Flyway
- Jakarta Bean Validation
- JUnit 5 / Mockito / MockMvc

### 前端

- Vue 3 + TypeScript
- Vite
- Element Plus
- Vue Router
- Pinia
- Axios
- KaTeX
- Vitest / Vue Test Utils / jsdom

## 数据库初始化

日常开发库与测试库只由辅助脚本创建空数据库：

```text
sql/create-database.sql
sql/create-test-database.sql
```

业务表统一由应用启动时的 Flyway 迁移创建：

```text
backend/src/main/resources/db/migration/V1__initial_schema.sql
backend/src/main/resources/db/migration/V2__add_rolling_review.sql
backend/src/main/resources/db/migration/V3__add_mastered_spot_check.sql
backend/src/main/resources/db/migration/V4__add_ai_image_tasks.sql
backend/src/main/resources/db/migration/V5__add_rag_learning_assistant.sql
backend/src/main/resources/db/migration/V6__add_rag_rerank_call.sql
backend/src/main/resources/db/migration/V7__add_rag_verification_call.sql
```

Hibernate 使用 `ddl-auto: validate` 校验 Entity 与迁移后的结构是否一致，不负责建表。

## 本地配置

数据库密码不写入仓库，通过环境变量提供：

```powershell
$env:DB_PASSWORD = "<你的本地 MySQL 密码>"
```

默认业务时区为北京时间，可通过环境变量覆盖：

```powershell
$env:APP_REVIEW_ZONE_ID = "Asia/Shanghai"
```

题目图片默认保存在后端工作目录下的 `./data/question-images`。部署或需要固定
外部目录时通过环境变量覆盖，例如：

```powershell
$env:APP_QUESTION_IMAGE_DIRECTORY = "D:\WrongQuestionData\question-images"
```

数据库只保存 `questions/{questionId}/{uuid}.{extension}` 形式的相对路径，
不得把图片目录或真实图片提交到 Git。
AI 识别输入保存在同一根目录的 `ai-tasks` 子目录，确认保存后复制为独立题图；
现有整目录备份同时包含两者。

## 本地运行

长期使用建议从仓库根目录执行启动脚本。先在当前 PowerShell 会话中提供数据库
密码，再运行：

```powershell
Set-Location "D:\Projects\wrong-question-system"
$env:DB_PASSWORD = "<你的本地 MySQL 密码>"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\scripts\start-local.ps1"
```

脚本默认把正式题目图片保存到 `D:\WrongQuestionData\question-images`，并分别
打开后端和前端窗口。完整的启动、停止、备份、恢复和故障处理流程见
`docs/local-usage.md`。

也可以按下面的命令分别手动启动。

先启动 MySQL 和后端：

```powershell
cd D:\Projects\wrong-question-system\backend
$env:DB_PASSWORD = "<你的本地 MySQL 密码>"
$env:APP_QUESTION_IMAGE_DIRECTORY = "D:\WrongQuestionData\question-images"
.\mvnw.cmd spring-boot:run
```

再打开另一个 PowerShell 窗口启动前端：

```powershell
cd D:\Projects\wrong-question-system\frontend
npm.cmd ci
npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

浏览器访问 `http://127.0.0.1:5173/`。Vite 将 `/api` 请求代理到
`http://localhost:8080`。
验收其他端口时可通过 `VITE_API_PROXY_TARGET` 覆盖开发代理目标，日常无需设置。

## 运行测试

### 后端

先执行 `sql/create-test-database.sql` 创建空的 `wrong_question_system_test`，再运行：

```powershell
cd D:\Projects\wrong-question-system\backend
$env:DB_PASSWORD = "<你的本地 MySQL 密码>"
.\mvnw.cmd clean test
```

测试配置只连接 `wrong_question_system_test`，不应连接日常使用的 `wrong_question_system`。

### 前端

```powershell
cd D:\Projects\wrong-question-system\frontend
npm.cmd run type-check
npm.cmd run test:unit -- --run
npm.cmd run build
```

后端 270 个常规回归测试通过，两个真实模型评测入口按开关单独运行。前端 24 个测试文件共
165 个测试通过，类型检查和生产构建通过。历次验证记录见
[项目状态](docs/project-status.md)。

Windows PowerShell 因执行策略阻止 `npm.ps1` 时，使用 `npm.cmd` 即可，
不需要修改机器级执行策略。

## 性能测试

仓库提供 Windows 本地可重复执行的 k6 性能测试套件。性能测试必须使用名称
符合安全规则的专用数据库、仓库外专用图片目录和 127.0.0.1:18080，脚本会在
发出请求前交叉核对数据库、图片目录、环境标识和 Git 提交。默认入口只运行
1 VU 的低负载读取基线；有限并发和写入场景均需要独立显式开关。

不要对 wrong_question_system、wrong_question_system_test、正式图片目录或
正式备份目录运行这些脚本。完整准备、运行、结果和复跑说明见
performance/README.md。

## 数学公式输入

题目、我的错误答案、正确答案、解析和错误原因都继续保存为普通文本，同时
支持在文字中嵌入 LaTeX：

- 行内公式使用 `$...$`，例如 `当 $x\to0$ 时，$\frac{\sin x}{x}\to1$。`；
- 独立公式使用 `$$...$$`，例如 `$$\int_a^b f(x)\,dx$$`；
- 需要显示普通美元符号时输入 `\$`；
- 没有公式分隔符的内容按原有纯文本方式显示，换行继续保留。

创建和修改错题时可展开“公式输入说明与预览”即时核对效果。系统只保存原始
LaTeX 文本，不保存生成的 HTML；未配对或无法解析的公式会回显原文。普通文本
始终由 Vue 安全转义，只有 KaTeX 在 `trust: false` 下生成的结果用于公式展示。

## 本地备份

先使用 `Ctrl+C` 停止后端，再从仓库根目录执行：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\scripts\backup-local.ps1"
```

脚本默认同时备份 `wrong_question_system` 数据库和
`D:\WrongQuestionData\question-images`，结果写入 `D:\WrongQuestionBackups`。
数据库密码由 `mysqldump` 交互式读取，不写入脚本参数、仓库或日志。

## 已有开发库首次接入 Flyway

不要直接在已有非空开发库上启动新版本。首次接管必须先备份并核对旧结构，然后仅本次启动显式设置：

```powershell
$env:FLYWAY_BASELINE_ON_MIGRATE = "true"
```

Flyway 会把现有 F-004 结构登记为 V1，再执行 V2。迁移成功并核对数据后应立即移除该环境变量。默认配置保持 `baseline-on-migrate=false`。

详细步骤和本次实际迁移记录见
`docs/plans/completed/F-005-rolling-review.md`。当前开发库已完成一次性 baseline
和 V2 迁移；其他已有数据库仍必须各自执行上述接管流程。

## 复习 API

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/api/reviews/due/next` | 获取当前下一道到期题和到期总数 |
| GET | `/api/reviews/mastered/spot-check` | 获取今日已掌握题抽查状态与候选题 |
| POST | `/api/reviews/{questionId}/evaluations` | 提交四级复习评价 |
| POST | `/api/reviews/{questionId}/spot-check-evaluations` | 提交已掌握题抽查评价 |
| POST | `/api/reviews/{questionId}/reactivate` | 重新加入已掌握错题 |

答案和解析继续通过 `GET /api/questions/{id}` 获取。

## 题目图片 API

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| PUT | `/api/questions/{questionId}/image` | 上传或替换单张题目图片，multipart 字段名为 `file` |
| GET | `/api/questions/{questionId}/image` | 以内联方式读取题目图片 |
| DELETE | `/api/questions/{questionId}/image` | 单独移除图片而保留错题 |

支持 PNG、JPEG、WebP 和 GIF，单文件最大 20 MiB。服务端根据内容签名识别
实际格式，不信任客户端文件名、扩展名或 MIME；SVG 和无法识别的内容会被
拒绝。错题列表不请求图片，详情和每日复习仅在 `imagePath` 非空时读取。

## 文档

- `docs/PRODUCT.md`：产品范围；
- `docs/api-design.md`：HTTP 契约；
- `docs/database-design.md`：表结构和数据约束；
- `docs/project-status.md`：真实项目状态；
- `docs/local-usage.md`：Windows 本地长期使用、备份和恢复；
- `docs/releases/`：版本发布说明；
- `docs/decisions/`：架构决策记录；
- `docs/plans/`：功能计划与实施记录；
- [AI 使用说明](docs/ai-usage.md)：图片辅助录入、任务与调用管理；
- [学习助手说明](docs/rag-usage.md)：错题库检索、模型配置与来源引用。
