# 错题整理 + 滚动复习系统：项目状态

## 1. 文档用途

本文件只记录项目当前真实状态。已经完成的内容、正在进行的内容和尚未完成的内容必须明确区分。

更新时间：2026-12-25

---

## 2. 当前功能阶段

| 功能阶段 | 状态 | 内容 |
| --- | --- | --- |
| F-001 | 已完成 | Spring Boot 项目初始化与健康检查 |
| F-002 | 已完成 | 数据库设计、JPA Entity、Repository 与真实 MySQL 集成测试 |
| F-003 | 已完成 | 知识点管理业务层、REST API、异常响应与测试 |
| F-004 | 已完成 | 错题基础管理业务层、REST API、异常响应与测试 |
| F-005 | 已完成 | 固定规则滚动复习、Flyway 迁移、113 个测试、旧库迁移与手工 API 验收均已完成 |
| F-006 | 已完成 | Vue 前端、知识点与错题管理、24 个前端测试、生产构建、浏览器验收、后端回归、数据清理、PR 合并与合并后回归均已完成 |
| F-007 | 已完成 | 每日复习前端闭环、63 个前端测试、浏览器验收、异常恢复、数据清理、PR 合并与 main 回归均已完成 |
| F-008 | 已完成 | 单题单图上传与管理、自动化回归、浏览器验收、PR 合并、main 回归、计划归档和分支清理均已完成 |
| F-009 | 已完成 | KaTeX 数学公式输入、预览和安全展示已实现，113 个前端测试、类型检查、构建、146 个后端测试和浏览器人工验收均已通过 |
| F-010 | 已完成 | 普通到期复习优先、每日一道已掌握题随机抽查、30 天同题冷却、失败重新入队、并发保护、自动化回归与浏览器人工验收均已完成 |
| F-011 | 已完成并合并 | AI 图片辅助录入、可恢复草稿、人工核对与幂等保存；协议夹具和演示浏览器闭环通过，真实模型质量验收待配置密钥 |
| F-012 | 已完成并合并 | 持久化任务、有限重试/取消、重启恢复、每日额度、分页调用明细与已知用量成本统计 |
| F-013 | 已完成并合并 | 个人错题库 RAG 学习助手、增量片段索引、BM25 / 可选真实向量混合检索、引用核验、会话恢复与统一调用账本。真实模型样本见后续评测。 |
| F-014 | 已完成 | 只读关键词检索预览、同分排序稳定性、数值稳健余弦、60 查询离线评测、返回集精确率与无资料误召回、配置对比报告 |
| F-014 后续评测 | 已完成 | 本地 Qwen 真实向量与回答、50 条固定标注、候选过滤和留出集前后对照，过滤默认关闭 |
| RAG 二次优化与扩大评测 | 已完成 | 可选 BGE 重排与严格回答、调用账本、四科 160 条查询、100 条留出对照及 28 条旧题回归 |
| RAG 多子问与事实校验 | 已完成 | 独立开关、分组检索与引用、缺证停答、校验与调用账本，66 条新留出查询和两套旧题回归 |
| R-001 | 已完成 | v1.0.0 已发布；PR、回归、真实使用、正式备份、标签、GitHub Release、计划归档和分支清理均已完成 |

F-011 / F-012 在 `codex/ai-image-intake` 实现，提交 `429fb30`；F-013 在其上
创建 `codex/rag-learning-assistant`，实现提交 `2cf5517`。三项功能已通过
[PR #12](https://github.com/AmberF1y/wrong-question-system/pull/12) 一并合并并推送至
GitHub `main`，合并提交 `cba3f8f`。未修改既有发布标签。正式数据库未迁移；此前只读核对仍为
V2，若从 V2 启动当前版本，Flyway 将顺序执行 V3 / V4 / V5 / V6 / V7。使用与配置见
[AI 使用说明](ai-usage.md) 和 [学习助手说明](rag-usage.md)。

F-013 的后端 227 个测试、前端 23 个文件 / 154 个测试、类型检查和生产构建
通过。模型协议、向量与引用使用本地 HTTP 夹具验证，未使用真实模型密钥。
正式数据库未在本轮启动或写入；测试库已成功迁移到 V5。独立数据库上的
Headless Microsoft Edge 浏览器闭环验收通过，最终控制台错误为零。验收服务
已停止，截图、日志与隔离验收库保留用于追溯。验收记录见 F-013 实施文档。
普通复习、抽查与评价不确定响应处理保持既有行为。

2026-12-10 完成真实模型评测。对照留出集上混合检索的无资料误召回从 13/13 降至 7/13，证据点保持 19/19。有据且完整的回答从 9/15 增至 11/15，仍有误答和漏答。后端常规 243 个测试通过，真实模型评测单独运行。 [中文评测报告](../evaluation/rag/real/2026-12-10-真实RAG评测报告.md)

2026-12-25 完成 [RAG 二次评测](../evaluation/rag/expanded/2026-12-25-RAG二次评测报告.md)。新留出集无资料误召回从 24/40 降至 4/40，可答题证据从 78/78 降至 76/78，完整且有据的回答从 33/60 到 34/60。旧题回归证据从 19/19 降至 15/19。重排与严格回答均为可选功能，默认关闭。测试库执行 V6 成功，未迁移正式库。后端 255 项常规测试通过，1 项真实模型评测按开关单独执行。前端 24 个文件共 163 项测试、类型检查和生产构建通过。Vite 仍提示大分块。原始结果及离线复核方法见 [复现说明](../evaluation/rag/expanded/README.md)。

2026-12-25 完成[多子问与事实校验对照](../evaluation/rag/verified/2026-12-25-RAG多子问与事实校验报告.md)。66 条新留出查询中，整句基线、只加拆分、只加校验、两项都开的完整回答分别为 26、31、24、28 条，分母为 42 条可答题。8 条部分缺证均被拆分策略提前识别。拆分后加校验挡住 2 条不合格回答，误拦 3 条正确回答。两套旧题分别从 6/15 到 5/15、37/60 到 37/60。见[逐题回归](../evaluation/rag/verified/旧题逐题回归.md)及[离线复算](../evaluation/rag/verified/README.md)。两个开关默认关闭。

测试库成功迁移至 V7，未迁移正式库。后端 270 项常规测试通过，2 个真实模型评测入口默认跳过，本轮单独执行配对评测。前端 24 个文件共 165 项测试、类型检查与构建通过。Vite 仍有分块体积提醒。新增功能已做本机模型离线对照、MySQL 和模拟 HTTP 集成测试、前端组件测试，未做浏览器端真实模型联调。

F-010 开发分支（历史记录）：

```text
codex/mastered-random-spot-check
```

F-010 从 `d522f809` 创建独立功能分支。已实现普通到期队列清空后每日最多
一道已掌握题抽查、30 天同题冷却、稳定候选、四级抽查评价、失败按 1/3/7 天
重新入队、`SPOT_CHECK` 不可变历史和数据库唯一约束并发兜底。计划位于
`docs/plans/completed/F-010-mastered-random-spot-check.md`。后端 167 个测试、
前端 17 个测试文件共 119 个测试、TypeScript 类型检查和生产构建均已通过；
用户于 2026-09-23 确认完成浏览器人工验收，F-010 标记为已完成。
功能提交为 `4139e4b51fae6b1659797ac2b9135a43379a1c8e`，已使用 Merge Commit
合并到 `main`；合并提交为 `d3ab34a9f8cc578f75470904894b1bf5c258ee46`，
并已推送至 `origin/main`。

F-007 从 `main@6e466ee` 创建功能分支，计划、实现、异常恢复修复和验证文档
提交依次为 `e803f19`、`12a911b`、`de3858c`、`7494ce5`。Pull Request
#7 已使用 Merge Commit 合并，合并提交为 `dde0445`。合并后的 `main`
已再次通过后端 113 个测试、前端 11 个测试文件共 63 个测试、类型检查和
生产构建。计划已归档，本地和远端功能分支均已删除。

F-008 从 `main@5716825` 创建功能分支，计划、后端、前端和验证文档提交依次为
`b1f2849`、`43b4382`、`737fef8`、`ad9ae43`。Pull Request #8 已使用
Merge Commit 合并，合并提交为 `b398968`。功能分支和合并后的 `main` 均通过
后端 146 个测试、前端 16 个测试文件共 81 个测试、类型检查和生产构建；真实
浏览器验收与临时数据/文件清理通过。计划已归档，本地和远端功能分支均已删除。

R-001 从 `main@63a234f` 创建发布分支，只负责把当前已完成的核心闭环收口为
`v1.0.0`。本轮统一第一版产品范围，补齐 Windows 本地启动、数据备份和恢复
说明，执行发布回归与真实使用冒烟验证，最后创建带注释标签和 GitHub Release。
本轮不实现 Dashboard、薄弱知识点、趋势统计、OCR、部署或其他业务功能。
计划提交为 `fbfbb8a`。当前实现范围还包括把后端 Maven、前端 npm 与锁文件的
版本元数据统一为 `1.0.0`；这不改变依赖、API、数据库结构或业务行为。
发布实现提交为 `10c5c87`；该提交已在 Windows PowerShell 5.1、本地 MySQL
和固定仓库外图片目录上完成脚本专项、真实使用、正式备份和全量回归验证。
合并前验证记录提交为 `e7df593`。Pull Request #9 已使用 Merge Commit 合并，
合并提交为 `541b359`；合并后的 `main` 全量回归通过，发布分支已删除。标签前
发布记录提交为 `99f31ec`；带注释标签 `v1.0.0` 和中文 GitHub Release 已创建，
标签对象为 `de310fc`，标签目标为 `99f31ec`，计划已归档。

F-005 从 `main` 的 `bba3122` 开始，功能分支提交为：

```text
d5187f3 docs: add F-005 rolling review plan
9687337 feat: implement F-005 rolling review
a90a653 docs: record F-005 verification status
```

Pull Request #5 已通过 Merge Commit 合并到 `main`，合并提交为
`4378bda`。合并后的 `main` 已再次通过全部 113 个测试。

F-006 功能分支提交为：

```text
8362904 docs: add F-006 frontend question management plan
b76265e feat: add F-006 frontend question management
```

验证文档提交为：

```text
d4c12d1 docs: record F-006 verification status
```

Pull Request #6 已使用 Merge Commit 合并到 `main`，合并提交为
`7cd5d9b`。合并后的 `main` 已通过全部前后端回归检查。

---

## 3. 项目目标与原则

项目是面向个人学习场景的错题整理与滚动复习系统，同时作为 Java / Vue 求职展示项目。

开发原则：

- MVP 优先；
- 先打通真实核心链路；
- 不为展示技术栈引入无实际需求的组件；
- 代码、数据库和文档保持一致。

---

## 4. 当前技术栈

### 后端

- Java 21
- Spring Boot 4.1.1
- Spring MVC
- Spring Data JPA
- Hibernate
- Maven Wrapper
- Jakarta Bean Validation

### 数据库

- MySQL 9.6
- MySQL Connector/J
- Flyway
- Hibernate `ddl-auto: validate`
- 独立测试数据库 `wrong_question_system_test`

### 前端

- Node.js 24.18.0
- npm 11.16.0
- Vue 3.5
- TypeScript 6.0
- Vite 8.2
- Element Plus 2.14
- Vue Router 4.6
- Pinia 4.0
- Axios 1.20
- Vitest 5.0、Vue Test Utils 2.5、jsdom 30

### 当前明确不引入

- MyBatis / MyBatis-Plus
- H2
- Testcontainers
- MapStruct
- Lombok
- Redis、消息队列、微服务等当前无实际需求的组件

ADR-001 记录初始技术栈与分层；ADR-002 记录 F-005 引入 Flyway、
一次性 baseline 和独立 MySQL 测试库的决策；ADR-003 记录 F-008 使用本地
文件系统、相对存储键和事务回调管理图片生命周期的决策。

---

## 5. 当前数据库结构

F-005 迁移后的目标结构为五张表：

- `question`
- `knowledge_point`
- `question_knowledge_point`
- `question_review_state`
- `review_record`

主要关系：

- `knowledge_point.parent_id` 自关联形成知识树；
- Question 与 KnowledgePoint 通过中间表形成多对多关系；
- `question.subject` 当前以字符串保存；
- `created_time`、`updated_time` 由 MySQL 维护；
- Entity 通过 `insertable = false`、`updatable = false` 读取时间字段。

F-005 将原三表结构转为 Flyway V1，通过 V2 创建两张复习表、索引、约束并回填旧错题。该目标结构已在用户本地空测试库和备份后的旧开发库上完成验收。

---

## 6. 已完成功能阶段

### F-001

- Spring Boot 基础工程；
- Java 21 与 Maven 配置；
- MySQL 数据源配置；
- `GET /api/health`；
- 应用上下文与健康检查测试。

### F-002

- `sql/init.sql`；
- Question Entity；
- KnowledgePoint Entity；
- KnowledgePoint 父节点自关联；
- Question-KnowledgePoint 单向多对多映射；
- QuestionRepository；
- KnowledgePointRepository；
- Repository 真实 MySQL 集成测试；
- Hibernate Schema Validate。

---

## 7. F-003 已实现内容

F-003 提供四个知识点接口：

| 方法 | 路径 | 功能 |
| --- | --- | --- |
| GET | `/api/knowledge-points/tree` | 查询完整知识树 |
| POST | `/api/knowledge-points` | 创建根节点或子节点 |
| PUT | `/api/knowledge-points/{id}` | 改名或同树移动 |
| DELETE | `/api/knowledge-points/{id}` | 严格删除 |

已实现：

- 请求、普通响应、树节点响应和删除消息 DTO；
- Jakarta Bean Validation 参数校验；
- KnowledgePointService 业务规则与事务；
- KnowledgePointController REST API；
- 统一 ApiErrorResponse 和 GlobalExceptionHandler；
- KnowledgePointRepository 与 QuestionRepository 所需查询；
- O(n) 完整知识树组装；
- Service 单元测试；
- Controller 真实 MySQL 集成测试；
- API、数据库规则和 Feature Plan 文档同步。

---

## 8. F-003 业务规则

- 名称去除首尾空格；
- 根节点最多 50 个字符；
- 普通节点最多 100 个字符；
- 根节点之间、同一父节点下不能重名；
- 普通节点只能在同一根节点内部移动；
- 禁止自引用、循环引用和跨根节点移动；
- 根节点不能变成子节点；
- 普通节点不能升级为根节点；
- 根节点改名同步相关 `Question.subject`；
- 只有无子节点且无错题引用的节点才能删除；
- 删除成功返回 `200 OK` 和 JSON 消息；
- 完整树和同级节点按 ID 升序排列。

---

## 9. F-003 代码分层

```text
HTTP / JSON
↓
KnowledgePointController
↓
请求 DTO + Validation
↓
KnowledgePointService + Transaction
↓
KnowledgePointRepository / QuestionRepository
↓
KnowledgePoint / Question Entity
↓
MySQL
```

职责边界：

- Controller 处理 HTTP，不直接调用 Repository；
- DTO 定义 API 合同，不作为数据库 Entity；
- Validation 处理通用输入格式；
- Service 处理知识树业务规则；
- Transaction 保证写操作原子性；
- Repository 负责 JPA 数据访问；
- Exception Handler 统一转换错误响应。

---

## 10. 自动化测试结果

2026-09-02 先在 `feature/F-004-question-management` 上完成 F-004 全量测试，再在合并提交 `ce54aad` 对应的 `main` 上重新执行相同测试。两次结果一致：

- Java 21.0.12；
- MySQL 9.6；
- 数据库 `wrong_question_system`；
- Maven 命令：`.\mvnw.cmd test`；
- Tests run：65；
- Failures：0；
- Errors：0；
- Skipped：0；
- 结果：`BUILD SUCCESS`。

测试构成：

| 测试类 | 数量 |
| --- | ---: |
| BackendApplicationTests | 1 |
| KnowledgePointControllerTest | 11 |
| KnowledgePointRepositoryTest | 1 |
| KnowledgePointServiceTest | 21 |
| QuestionControllerTest | 8 |
| QuestionRepositoryTest | 1 |
| QuestionServiceTest | 21 |
| HealthControllerTest | 1 |
| 合计 | 65 |

Controller 测试连接真实 MySQL；Service 测试使用 Mockito 单元测试隔离业务分支。原有 36 个测试全部继续通过，新增 29 个测试全部通过。

---

## 11. 手工 API 验证结果

### 11.1 F-003

2026-09-01 已完成：

- 健康检查和完整知识树查询；
- 创建两个临时根节点、两个分支节点和一个叶子节点；
- 同一知识树内改名和移动，节点 ID 保持不变；
- 跨根节点移动返回 409，数据库状态不变；
- 根节点名称去除首尾空格后重名返回 409；
- 删除有子节点的知识点返回 409；
- 删除被错题引用的知识点返回 409；
- 根节点改名后相关错题 `subject` 同步更新；
- 无引用叶子及其上级节点按顺序删除，均返回 `200 OK` 和 `知识点删除成功`；
- 临时错题、关联记录和知识点已全部清理。

Windows PowerShell 5.1 对 JSON UTF-8 的显示出现乱码和单元素数组包装，但浏览器原始响应与 Navicat 数据均正常，因此不是后端或数据库编码问题。

### 11.2 F-004

2026-09-02 已完成：

- 健康检查返回 `status=ok`；
- 创建两棵临时知识树，并创建三道真实错题；
- 创建接口返回 201，五个文本字段去除首尾空白；
- `subject` 根据所选知识点共同根节点自动生成；
- 允许同时直接选择父节点和子节点；
- 详情接口返回完整文本、知识点和数据库时间；
- 列表固定按 ID 倒序，摘要不返回答案、解析和图片路径；
- `subject` 精确筛选正确；
- 超范围页返回 200、空列表和正确总数；
- PUT 完整替换文本、科目和知识点关联；
- 跨科目修改后 ID、创建时间和 `imagePath` 保持不变，更新时间变化；
- 重复知识点和跨科目知识点返回 400，失败请求不产生数据；
- 非法更新返回 400，原文本、科目和知识点关联全部保持不变；
- 负数页码、超大分页、空文本、损坏 JSON、不存在的错题和知识点均返回约定错误码；
- 删除仍被错题引用的知识点返回 409；
- 删除错题返回 200，之后查询返回 404，其他错题不受影响；
- 删除三道临时错题后，五个临时知识点仍可分别显式删除，证明错题删除不级联删除知识点；
- Navicat 最终核对 `question`、`question_knowledge_point`、`knowledge_point` 中本次临时 ID 数量均为 0。

手工测试曾因 Windows PowerShell 变量边界和 GET 空请求体辅助函数写法出现本地命令错误；修正命令后请求与后端行为均符合约定，不属于 F-004 缺陷。

---

## 12. F-003 完成状态

- 实现、自动化测试和手工验证全部完成；
- 实现提交 `f13a8fa` 已推送；
- Feature Plan 已移入 `docs/plans/completed/`；
- F-003 未遗留待实现业务范围；
- F-003 未新增 ADR，也未修改数据库表结构。
- Pull Request #3 已使用 Merge Commit 合并到 `main`；
- 合并后的 `main` 已通过全部 36 个测试；
- F-003 本地和远程功能分支已删除。

---

## 13. F-004 完成范围

F-004 提供五个错题接口：

| 方法 | 路径 | 功能 |
| --- | --- | --- |
| POST | `/api/questions` | 创建错题 |
| GET | `/api/questions/{id}` | 查询错题详情 |
| GET | `/api/questions` | 分页查询与科目筛选 |
| PUT | `/api/questions/{id}` | 完整修改错题 |
| DELETE | `/api/questions/{id}` | 删除错题 |

F-004 不包含图片上传、OCR、复习、复杂搜索或前端页面。

---

## 14. F-004 业务规则

- 请求不提交 `subject`，由所选知识点共同根节点名称生成；
- 每道错题至少关联一个知识点；
- 知识点必须存在、不能重复且必须属于同一根节点；
- 允许直接选择根节点、普通节点或同时选择父子节点；
- 只保存直接选择的知识点；
- 五个核心文本字段必填，去除首尾空白并限制长度；
- PUT 整体替换全部可编辑字段与知识点集合；
- 修改允许切换到另一科目，并保留 `id`、`createdTime` 和 `imagePath`；
- 列表从第 0 页开始，默认每页 20 条、最多 100 条，固定按 ID 倒序；
- 列表支持 `subject` 精确筛选，不提供知识点筛选；
- 删除采用真实删除，清理关联表但不删除知识点。

---

## 15. F-004 完成状态

合并到 `main` 的 F-004 代码包含：

- Question 请求、详情、摘要和分页 DTO；
- QuestionController；
- QuestionService 与读写事务；
- QuestionRepository 分页 ID、批量关联加载和更新时间查询；
- Question 业务更新与知识点整体替换方法；
- Question 业务异常及统一异常响应扩展；
- 公共 MessageResponse；
- `spring.jpa.open-in-view=false`；
- QuestionService Mockito 单元测试；
- QuestionController 真实 MySQL 集成测试。

上述代码由实现提交 `d220806` 引入，并通过 Pull Request #4 合并到 `main`。功能分支和合并后的 `main` 均已在用户本地 Java 21.0.12 + MySQL 9.6 环境完成编译与全量测试。

---

## 16. F-004 验证与 Git 状态

已完成：

- 实现文件已应用到 F-004 功能分支；
- `./mvnw.cmd test` 全量 65 个测试通过；
- 创建、详情、分页、修改、删除成功链路通过；
- 参数校验、资源不存在、重复知识点、跨科目知识点和事务回滚等失败链路通过；
- 错题删除、关联清理和知识点保留规则通过；
- Navicat 最终数据核对通过；
- 手工临时数据全部清理；
- API、数据库设计和项目状态文档已同步；
- Feature Plan 已归档到 `docs/plans/completed/`；
- 计划提交 `bb22c98` 和实现提交 `d220806` 已推送；
- Pull Request #4 已使用 Merge Commit 合并，合并提交为 `ce54aad`；
- 合并后的 `main` 已再次通过全部 65 个测试；
- `main` 工作区 clean 并与 `origin/main` 同步；
- 本地和远程 `feature/F-004-question-management` 分支均已删除。

---

## 17. 当前客观状态

F-001、F-002、F-003、F-004 均已进入 `main`。F-004 的实现、65 个自动化测试、手工 API 验证、数据库清理、Pull Request 合并和功能分支清理均已完成。

F-005 已完成。实现已在用户本地 Java 21.0.12 与 MySQL 9.6 环境完成
自动化测试、已有开发库迁移和手工 API 验收，并通过 Pull Request #5
以 Merge Commit `4378bda` 合并到 `main`。合并后的 `main` 已再次通过
全部 113 个测试。

F-006 已完成。Vue 前端实现、24 个前端测试、生产构建、真实浏览器验收、
临时数据清理和后端 113 个测试回归均已完成，并通过 Pull Request #6 以
Merge Commit `7cd5d9b` 合并到 `main`。合并后的 `main` 已再次通过前端
类型检查、24 个前端测试、生产构建和后端 113 个测试。

F-007 已完成。每日复习页面、前端 review API、四级评价、异常恢复和重新加入
入口均已落地；前端 63 个测试、生产构建、后端 113 个测试、真实浏览器验收
和临时数据清理均通过。Pull Request #7 已使用 Merge Commit `dde0445`
合并到 `main`，合并后回归通过，计划已归档，本地和远端功能分支均已删除。

F-008 已完成。单题单图上传、读取、替换、单独移除、随题删除清理、创建部分
成功恢复和每日复习按需图片显示均已落地；全量自动化回归、真实浏览器验收、
后端重启持久化和临时数据/文件清理均通过。Pull Request #8 已合并，合并后
`main` 回归通过，计划已归档，本地和远端功能分支均已删除。

---

## 18. F-005 完成状态

已写入并通过本地验收：

- Flyway V1/V2 与独立测试库配置；
- `question_review_state` 当前状态和 `review_record` 历史；
- 配置时区与注入式 `Clock`；
- 四级固定间隔调度规则；
- 连续两次熟练进入 `MASTERED`；
- 到期/逾期动态队列和科目筛选；
- 评价与重新加入 API；
- Question 响应复习摘要和状态分页筛选；
- `@Version` 乐观锁；
- 单元、Repository、Controller、生命周期和并发测试代码；
- README、产品、API、数据库和 ADR 文档更新。

本地自动化测试实际结果：

- 命令：`.\mvnw.cmd clean test`；
- Java：21.0.12；
- MySQL：9.6，测试库为 `wrong_question_system_test`；
- Tests run：113；
- Failures：0；
- Errors：0；
- Skipped：0；
- 结果：`BUILD SUCCESS`；
- 原有 65 个测试全部回归通过，F-005 新增 48 个测试全部通过；
- 两个真实 MySQL 独立事务并发测试全部通过。

数据库迁移实际结果：

- 空测试库已自动执行 Flyway V1、V2，并通过 Hibernate Validate；
- 已有开发库迁移前完成无 GTID 备份，SHA-256 为
  `AC325FD38E9FA10669D507C8DE0EE99C282D1B0FD31E20F3B4BE759B743951D0`；
- 已核对旧库三表结构，并创建一条带知识点关联的受控旧题夹具；
- 一次性显式 baseline 成功把旧结构登记为 V1，随后 V2 成功执行；
- 旧题状态已按 `DATE(created_time) + 1 day` 回填；
- Flyway 历史、两张新表、检查约束、外键和目标索引均已核对；
- `FLYWAY_BASELINE_ON_MIGRATE` 已恢复为未设置状态。

手工 API 验收实际结果：

- 16 个步骤全部通过，覆盖新题初始状态、未到期排除、队列顺序、
  `dueCount`、科目筛选、详情查看答案、四级评价间隔、重复提交冲突、
  连续两次熟练、状态筛选、重新加入、修改保留进度和删除级联；
- 清理后数量为 `question=0`、`knowledge_point=4`、`relation=0`、
  `state=0`、`history=0`，没有遗留临时业务数据。

Git 与合并状态：

- 提交前严格核对了 50 个变更路径，没有 F-005 范围外文件；
- `git diff --cached --check` 通过；
- 计划提交：`d5187f3 docs: add F-005 rolling review plan`；
- 实现提交：`9687337 feat: implement F-005 rolling review`；
- 验证记录提交：`a90a653 docs: record F-005 verification status`；
- Pull Request：#5；
- 合并方式：Merge Commit；
- 合并提交：`4378bda`；
- 合并后的 `main` 与 `origin/main` 均指向 `4378bda`，工作区 clean；
- 合并后再次执行 `.\mvnw.cmd clean test`，113 个测试全部通过，
  `BUILD SUCCESS`，总耗时 37.602 秒；
- Feature Plan 已归档到 `docs/plans/completed/`；
- 本地和远程 `feature/F-005-rolling-review` 分支均已清理；
- 最终 `main` 工作区 clean 并与 `origin/main` 同步。

F-005 的范围、规则、实现、测试、迁移、手工验收、文档、合并和仓库清理
均已完成。

---

## 19. F-006 完成状态

F-006 从 `main@8b8bfd8` 创建功能分支：

```text
feature/F-006-frontend-question-management
```

最终计划已归档为：

```text
docs/plans/completed/F-006-frontend-question-management.md
```

F-006 已首次建立 Vue 前端，并在浏览器中提供：

- 应用布局、路由、API 请求和统一错误处理；
- 后端健康状态；
- 知识树展示、创建、改名、同树移动和严格删除；
- 错题创建、分页列表、科目与掌握状态筛选；
- 错题详情、完整修改和删除；
- 复习状态摘要展示；
- 前端类型检查、测试、构建和真实后端联调。

F-006 没有实现每日复习交互、四级评价、重新加入复习、Dashboard、
图片上传、OCR、部署或数据库变更。每日复习前端留给 F-007。

实现与验证事实：

- 分支从 `main@8b8bfd8` 创建；
- 计划提交 `8362904`、实现提交 `b76265e` 和验证文档提交 `d4c12d1` 已推送；
- 实现提交新增 `frontend` 下 43 个文件，共 6291 行；
- `npm run type-check` 通过；
- `npm run test:unit -- --run`：6 个测试文件、24 个测试全部通过；
- `npm run build` 成功，Vite 共转换 1703 个模块；
- 真实浏览器验收覆盖健康状态、知识点维护、错题 CRUD、筛选、分页、
  Validation、409、404、断线与恢复；
- 分页验收创建 21 道临时题，验证第二页及末项删除自动回页后全部清理；
- 后端 `clean test`：113 个测试全部通过，0 failure、0 error、0 skipped；
- 开发库最终计数为 `question=0`、`knowledge_point=4`、
  `question_knowledge_point=0`、`question_review_state=0`、`review_record=0`；
- 未修改 Java、Flyway、数据库结构或既有 API 契约。

浏览器验收中曾发现跨科目知识点校验消息重复显示三次。前端已集中错误来源并补充组件测试，修复后只显示一条消息；最终测试数为 24。

合并与合并后回归事实：

- Pull Request：#6；
- 合并方式：Merge Commit；
- 合并提交：`7cd5d9b`；
- `main` 与 `origin/main` 均指向 `7cd5d9b`；
- 合并提交有两个父节点，并包含功能分支最终提交 `d4c12d1`；
- 合并后 `npm run type-check` 通过；
- 合并后 6 个前端测试文件、24 个测试全部通过；
- 合并后生产构建成功，Vite 转换 1703 个模块；
- 合并后后端 113 个测试全部通过，`BUILD SUCCESS`，总耗时 16.693 秒；
- 合并后工作区 clean，`main` 与 `origin/main` 同步。

F-006 的范围、实现、自动化测试、浏览器验收、数据清理、文档、PR 合并和
合并后回归均已完成。本地和远程功能分支均已删除。

---

## 20. F-007 完成状态

F-007 的实现、功能分支验证、真实浏览器验收、异常恢复复验、临时数据清理、
Pull Request 合并、`main` 合并后回归、计划归档和功能分支清理均已完成。

### 20.1 实现与提交

已实现：

- `/reviews` 每日复习页面和侧栏入口；
- 全部科目与单科目动态到期队列；
- 点击后按需加载答案，避免初始阶段提前获取详情；
- 不会、模糊、基本掌握、熟练四级评价；
- 服务器结果展示、手动下一题和空队列反馈；
- 404、409、断线、无响应和代理 5xx 恢复；
- 评价结果不确定时禁止自动重发，并通过 GET 同步服务器状态；
- 已掌握错题详情中的重新加入确认和今日复习入口。

F-007 提交：

```text
e803f19 docs: add F-007 daily review frontend plan
12a911b feat: add F-007 daily review frontend
de3858c fix: handle uncertain review evaluation responses
7494ce5 docs: record F-007 verification status
```

F-007 未修改 Java、Flyway、数据库结构或后端 API 契约。

### 20.2 功能分支自动化验证

功能分支最终验证结果：

- 后端：113 个测试通过，0 failure、0 error、0 skipped；
- 前端：11 个测试文件、63 个测试通过；
- TypeScript 类型检查通过；
- Vite 生产构建通过，共转换 1719 个模块；
- 主入口 chunk 大于 500 kB 的提示为非阻塞性能警告；
- 工作区 clean。

功能分支日志 SHA-256：

- 后端：`a8f94a99b031c05e0978e35e83b11329bb34f0c05fffcab6f81fe9b63f66a6f7`；
- 前端测试：`92329c2562d9eb66c776f383e700a8378a7ba3281d5b3fd7393b1ed018a34c5f`；
- 前端构建：`e912b469b4a4b12cbd47303ff25143df36cb6738bc3ba4f13a36dc3195c50472`。

### 20.3 真实浏览器验收与缺陷修复

浏览器验收覆盖：

- 路由、导航、全部科目与单科目筛选；
- 按需查看答案和四级评价；
- 动态数量、手动下一题和空队列；
- 连续两次熟练后进入 `MASTERED`；
- 未到期题排除；
- 题目删除后的 404 恢复；
- 多标签页并发评价产生 409 后恢复；
- 已掌握错题重新加入；
- 队列和答案加载期间的后端断线与恢复；
- 评价响应不确定时禁止自动重发并同步服务器状态；
- 重新加入确认框点击取消后不请求 API、状态不变。

真实验收发现 Vite 代理可能把后端断开转换为 HTTP 500。原实现只把 Axios
无响应识别为不确定结果，可能重新开放评价按钮并允许重复 POST。提交
`de3858c` 将无响应和 HTTP 5xx 都归入不确定状态；页面不自动重发评价，
只允许通过 GET 同步服务器状态。自动化测试和真实浏览器复验均通过。

### 20.4 临时数据清理与证据

主验收与补充验收清理后均恢复到基线：

```text
knowledge_point             4
question                    0
question_knowledge_point    0
question_review_state       0
review_record               0
```

所有临时错题、知识点、关联、复习状态、历史和运行标记均为 0。关键证据
SHA-256：

- 主验收清理：`318d90251ec555d0e0ac43aeb66fa146c237d35165d8bda5cfad904e5fff4b30`；
- 不确定同步与取消确认：`4f9b233c841ff238eab30d4ae89da4508814049ecea39af877f8a57aa3e92bd5`；
- 补充验收清理：`65e1ddbe89317dfbbae517826c8ceac08c19e2eca0469f4c6e4dd33253ae249f`。

验收期间曾生成上述仓库外证据目录，但用户在最终归档前清空了下载目录。
当前保留的是已经记录的验证结果和 SHA-256；原始证据文件不再存在，无法
在最终归档阶段重新计算其哈希。

### 20.5 Pull Request 与 main 回归

Pull Request #7：

- 地址：`https://github.com/AmberF1y/wrong-question-system/pull/7`；
- 标题：`feat: add F-007 daily review frontend`；
- 合并方式：Merge Commit；
- 合并提交：`dde0445c07e5f19b72ea74b6e3b81a533f9586c8`；
- 父提交：`6e466eee0039b66a72a03246203fc37ea1687233` 和
  `7494ce545e74701daad974053d76e02b3d459198`；
- 变更：4 个功能分支提交、21 个文件、增加 4047 行、删除 17 行。

仓库没有为本次合并配置可用的 GitHub Actions 工作流，因此合并后的回归在
用户本地 `main` 上执行。结果：

- 后端：113 个测试通过；
- 前端：11 个测试文件、63 个测试通过；
- TypeScript 类型检查通过；
- Vite 生产构建通过；
- 工作区 clean。

合并后日志 SHA-256：

- 后端：`1ec9db6aa5be8c6a11796e27f2d65e49e248c014c3bdefb13c10b0161019c955`；
- 前端测试：`d6d9a10a73c4ac22309b0b0de91657a137adbcc74b4f04243c5dc0b7dd771d41`；
- 前端构建：`3bed700e59188f0af7fbdb1a3de0962b891f4e4dea026be5c77fb7d622d24e7a`；
- 汇总：`2fc02803191692d501188a9eee4e6674946d47af579c9993f67d02d13b2de5ba`。

这些合并后日志也在最终归档前随下载目录一并删除。以上哈希来自测试完成时
的已记录输出，当前无法对原始日志文件重新校验。

### 20.6 计划归档与分支清理

- 计划归档到
  `docs/plans/completed/F-007-daily-review-frontend.md`；
- 合并前功能分支 HEAD `7494ce5` 已包含在 `main` 历史中；
- 本地和远端 `feature/F-007-daily-review-frontend` 均已删除；
- 分支清理时 `main` 与 `origin/main` 均指向 `dde0445`；
- 分支清理时工作区 clean；
- 最终归档只修改 README、项目状态和计划位置/内容，不修改生产代码、测试、
  API、数据库、Flyway 或 ADR。

F-007 最终状态为已完成。图片上传、OCR、Dashboard、趋势统计、薄弱知识点、
复习历史页面、自适应算法、用户系统和部署继续不属于 F-007。

---

## 21. F-008 完成状态

F-008 已完成实现、全量回归、真实浏览器验收、Pull Request 合并、合并后
`main` 回归、计划归档和功能分支清理，当前状态为 `已完成`。归档时分支为：

```text
main
```

### 21.1 实现与提交

分支基线：

```text
main@5716825fa6f6cd64821edbda0d55eb4c9322b839
```

已推送提交：

```text
b1f2849 docs: plan F-008 question image upload
43b4382 feat: add question image backend
737fef8 feat: add question image frontend
ad9ae43 docs: record F-008 verification status
```

后端实现了可配置本地存储、内容签名与大小校验、上传/读取/替换/移除 API、
安全路径解析以及提交/回滚后的文件清理。MySQL 复用已有可空
`question.image_path`，没有数据库迁移。前端实现了本地预览、文件校验、创建
部分成功恢复、编辑保持/替换/移除、详情大图与局部重试，以及每日复习题图。

F-008 不包含 OCR、Dashboard、多图片、对象存储、图片编辑、复习算法调整或
用户系统。

### 21.2 自动化回归

在 `737fef8f154cbc1341bfea9faef81415cc8e4602` 上实际通过：

- 后端：146 个测试，0 failure、0 error、0 skipped；
- 前端：16 个测试文件、81 个测试；
- TypeScript 类型检查通过；
- Vite 生产构建通过，转换 1725 个模块；
- 工作区 clean。

仓库外回归目录：

```text
C:\Users\hs040\Downloads\F-008-regression-20260905-224309
```

证据 SHA-256：

- 后端测试日志：`4d66abcf0b0ca37f916af0833ee9e24cd6046f9369ad1d67fd90fcd3d247611d`；
- 前端测试日志：`86aef976d838815fe2737fb56ac047536b7ab7a76a4d28502588e609ffccc488`；
- 前端类型检查日志：`d06577005d5f1e3e2a5b0b73f3fee15e63d2e834b7912359fc7d026e43323441`；
- 前端生产构建日志：`69c11aa430ebbbad814c52333053ad6abc65f5737f04634beb0c9eb26d3a4d98`；
- 回归汇总：`e56d16d5d673894e407d6c7beacdc19ea067bf48b04a1588d83dcd839df837d4`。

生产构建存在单个主 chunk 超过 500 kB 的 Vite 警告，但构建退出码为 0；这是
既有前端打包优化项，不阻断 F-008。

### 21.3 真实浏览器验收

仓库外验收目录：

```text
C:\Users\hs040\Downloads\F-008-browser-acceptance\F008-20260905-225050
```

已在真实前后端和 MySQL 上覆盖：

- 无图创建，以及 PNG、JPEG、WebP、GIF 的选择、预览、上传、显示与替换；
- SVG 客户端不可选择、超限图片客户端拒绝、伪装 PNG 被服务端内容签名拒绝；
- 详情页响应式显示、大图查看、刷新和后端重启后持久读取；
- 创建文字成功而图片失败时只产生一道错题，并在编辑页只重试图片；
- 图片 GET 返回正确 MIME、`inline`、`nosniff` 和 `no-store`；
- 每日复习在查看答案前显示题图，并保持 F-007 的答案按需请求；
- 图片文件缺失时文字仍正常，图片区域显示失败并可在恢复文件后重试；
- 单独移除图片不改变文字、知识点和复习状态，重复移除返回 409；
- 删除错题清理图片、复习状态和复习记录。

验收临时错题 ID 82、83、84 最终均返回 404。开发库中本轮临时错题、关联、
复习状态和复习记录均为 0，验收存储目录剩余文件为 0，工作区 clean。

浏览器证据 SHA-256：

- 夹具压缩包：`d846e4c60dc691a18a7b8ae46c2f3c208bf72252952aac60ab41ae06de0f8337`；
- 夹具清单：`173ea3b098cb620bf63065d4d44b04b6b2ea611987277e785218fd46310029ff`；
- 后端启动日志：`58cce6cd26d1ef820386ceefdd60a3c1cae66eb0c8c89c98de931c599d8dfad4`；
- 后端重启日志：`d49bd26662ae8504856417994a25429c7abf27f1ed6dc4d00e1d344c8148b52c`；
- 前端启动日志：`ddcfbf1b4b503579ef10c60620d541b7c7dd7f2af1035b0dde2e486f9574bd79`；
- 清理汇总：`f84bbfeda7aaa1029c3de88780e5bc93df1db0471c09ea054c98110fc116d74e`；
- 验收会话记录：`471ea4094dbf2c54ed908148f7673ea986825f1c7b329858e8d36a9f2c93af17`；
- 浏览器验收汇总：`bcd7b2b1c7e5c60bd7ebc49fd64e4b685b98e8767f15db1b1158fdf395ed2177`。

### 21.4 Pull Request 与合并

Pull Request #8：

```text
https://github.com/AmberF1y/wrong-question-system/pull/8
```

- 标题：`feat: add F-008 question image upload`；
- base：`main@5716825fa6f6cd64821edbda0d55eb4c9322b839`；
- head：`ad9ae4317478b603fbaa780fb39a486f0d716272`；
- 合并方式：Merge Commit；
- 合并提交：`b398968c64cb2e457d6625d3e568f2b30e0fdf51`；
- 合并时间：2026-09-05T17:04:19Z（北京时间 2026-09-06 01:04:19）。

### 21.5 合并后回归

在 `main@b398968c64cb2e457d6625d3e568f2b30e0fdf51` 上实际通过：

- 后端：146 个测试，0 failure、0 error、0 skipped；
- 前端：16 个测试文件、81 个测试；
- TypeScript 类型检查通过；
- Vite 生产构建通过；
- 回归结束工作区 clean。

仓库外证据目录：

```text
C:\Users\hs040\Downloads\F-008-post-merge-20260906-011430
```

证据 SHA-256：

- 后端测试日志：`09274f73b2c4a29dcb034c545dc046680c91c35e3a137eb46bdc8e15d9d9196f`；
- 前端测试日志：`5c697281c10ee9377ddacb014c34da0762e948e5a66ef4183127ed9e513f0c42`；
- 前端类型检查日志：`d06577005d5f1e3e2a5b0b73f3fee15e63d2e834b7912359fc7d026e43323441`；
- 前端生产构建日志：`a43ff19ea39908ec3047088de6985d19fdc85affbde6a7517c22e78c5ae9bd72`；
- 合并后回归汇总：`8e242a7d71df6ffe24855f3d45f09729bc588d3cd4c15f80a226c2b80570c346`。

### 21.6 归档与分支清理

- 计划归档到 `docs/plans/completed/F-008-question-image-upload.md`；
- 本地与远端 `feature/F-008-question-image-upload` 均已删除；
- 清理检查时 `main` 与 `origin/main` 均指向
  `b398968c64cb2e457d6625d3e568f2b30e0fdf51`；
- 清理检查时工作区 clean；
- 最终归档只修改文档和计划位置，不修改生产代码或测试代码。

F-008 的完成定义已全部满足，最终状态为 `已完成`。

---

## 22. R-001 v1.0.0 发布完成状态

R-001 最终状态为 `已完成`。发布分支已经删除：

```text
release/v1.0.0
```

已完成并纳入 `v1.0.0`：

- 第一版范围与实际代码能力对齐，Dashboard、薄弱知识点和趋势统计移入后续版本；
- 后端 Maven、前端 npm 与锁文件版本元数据统一为 `1.0.0`；
- 新增 Windows PowerShell 5.1 本地启动脚本；
- 新增 MySQL 与题目图片配套备份脚本；
- 新增本地长期使用、人工恢复和故障处理说明；
- 新增 `v1.0.0` 中文发布说明草案。

默认正式使用约定：

```text
仓库：D:\Projects\wrong-question-system
图片：D:\WrongQuestionData\question-images
备份：D:\WrongQuestionBackups
数据库：wrong_question_system
时区：Asia/Shanghai
```

已实际完成的发布候选验证：

- 两个脚本均通过 Windows PowerShell 5.1 解析；
- 缺少数据库密码、图片目录位于仓库内部和运行中备份保护均按约定拒绝操作；
- 使用固定图片目录启动成功，前后端均返回 200，停止和重启正常；
- 正式开发库已保留真实学习错题 ID 85，重启后核心字段与复习状态保持不变；
- “每日复习”页面正常，尚未到期时显示无待复习题符合业务规则；
- 首次正式备份目录为
  `D:\WrongQuestionBackups\wrong-question-system-20260906-093225`；
- 数据库转储为 11574 字节，清单 2 条记录逐条复核通过；
- 正式图片目录当时为空，因此源文件数与备份文件数均为 0；
- 发布分支后端 146 个测试、前端 16 个文件共 81 个测试、类型检查和生产构建通过；
- 验证前后 Git 工作区均 clean。

发布候选主要证据 SHA-256：

- 首次启动日志：`dcc76d5ed28cb64df0afcf13fa3e0b0a3308fdf814265dc36360b4ef03bee163`；
- 运行中备份保护日志：`8e22f321cbbfe777f2bc3ea6846524b203f4c4fd1b8b8fbadc969f8c0fc67857`；
- 正式备份日志：`71b4ef054b84a26a26e5608462f4ed5ac7c838f3976e81487a881a8b26bccc78`；
- 备份清单：`aa91cddfafd22560f5f7fad29f6be29d09ab6e85ae53faf5893ab4e08493d5b4`；
- 重启前摘要：`88ad328ca66f9189f86a37cb25721414f37c8b5788d8ed208769d0c2fd30a99b`；
- 重启日志：`b7769e1d300677e0461ce1ad9052c01b8a2337ad7f57b7198db852509a3da073`；
- 重启后摘要：`d74409265478a98a5661bd573ef2c648df41466e8a4d4191dc6a5cc4b901cc1d`；
- 发布分支回归汇总：`8b0f872839c44821982265c3f708faad723c39820f751f0ad7cec5c30d85e267`；
- 发布验证总汇：`5dad54f8df0764b60460bde7685e8a4086eb25b92ef14174ae6aef624e0c4b5e`。

Pull Request 与合并后状态：

- Pull Request #9：
  `https://github.com/AmberF1y/wrong-question-system/pull/9`；
- head：`e7df593a5a3becbeeff7b1222956104d3089f7d8`；
- 合并方式：Merge Commit；
- 合并提交：`541b35990dfd744d6b0d65e32d9dc8e765ba576b`；
- 合并时间：2026-09-06T01:56:35Z（北京时间 2026-09-06 09:56:35）；
- 本地和远端 `release/v1.0.0` 均已删除；
- 分支删除后 `main` 与 `origin/main` 均为 `541b359`，工作区 clean。

合并后的 `main@541b359` 已实际通过：

- 后端版本 `1.0.0`，146 个测试通过；
- 前端版本 `1.0.0`，16 个测试文件共 81 个测试通过；
- TypeScript 类型检查通过；
- Vite 生产构建通过；
- 回归结束工作区 clean。

合并后证据 SHA-256：

- 后端测试：`23938ceb87818f14b426f811553a9b71b9c10e2debea6f998ab04ff20cb83099`；
- 前端测试：`d3d443a13d1aeb31d2fc2b49e7ca00046df6b171b1437dbb63cb8583e6c51a1e`；
- 前端类型检查：`0dddd234bb3bb4ea0206ba567dac575f6160109274f3dc495876b4db14f2664f`；
- 前端生产构建：`9fcb2043aa15aa76222243a8a62c090391180f04b09ee44368d049ea5afcdda0`；
- 合并后回归汇总：`c8ca9518650575d7f764ea6dbe4a3a1a6cd74ddfcedabb45e99ec7f1cdbcb722`。

标签、GitHub Release 与最终归档：

- 标签前最终发布记录提交为
  `99f31ec39150312f42e4ea0d019c17d778a11bdf`；
- 带注释标签名称为 `v1.0.0`；
- 标签对象为 `de310fc8534005b4f10e0dc6f62b2ed22ea15509`；
- 本地和远端标签均解析到
  `99f31ec39150312f42e4ea0d019c17d778a11bdf`；
- GitHub Release 地址为
  `https://github.com/AmberF1y/wrong-question-system/releases/tag/v1.0.0`；
- Release 标题为 `v1.0.0：错题整理与滚动复习本地第一版`；
- Release 已发布并标记为 `Latest`；
- 计划已归档到 `docs/plans/completed/R-001-v1-release.md`；
- 最终归档提交位于 `v1.0.0` 标签之后，只记录发布完成事实，不改变标签内的
  应用代码、数据库迁移、测试或版本元数据。

R-001 的完成定义已全部满足，最终状态为 `已完成`。

---

## 23. F-009 完成状态

F-009 在不修改后端 API、数据库结构和既有纯文本存储方式的前提下，实现：

- `$...$` 行内公式、`$$...$$` 独立公式和 `\$` 美元符号转义；
- 普通文本、中文、公式与原有换行混排；
- 创建/修改错题共用的折叠式语法说明与五字段即时预览；
- 错题列表、详情、每日复习题目和答案面板的统一 KaTeX 渲染；
- 公式错误、分隔符未配对时回显原始文本；
- 普通文本安全转义、KaTeX `trust: false`、仅公式结果局部使用 `v-html`；
- 长独立公式在内容容器内横向滚动；
- 常见考研数学语法和八个泰勒展开式自动化测试。

当前已经通过前端 17 个测试文件共 113 个测试、TypeScript 类型检查、Vite
生产构建和后端 146 个测试，八个泰勒展开式均包含在通过的自动化用例中。
用户已于 2026-09-09 确认完成真实浏览器人工验收，F-009 标记为已完成，
计划移动至 completed 目录。

---

## 24. F-010 完成状态

F-010 在不引入自适应算法或用户配置的前提下，实现：

- 普通到期复习优先，当前科目范围没有到期题时才提供抽查；
- 全部科目每天合计最多完成一道已掌握题抽查；
- 同一道题完成抽查后进入 30 天冷却期；
- 同一天、同一科目范围和候选集合下稳定返回同一道题；
- 抽查题继续按需加载答案，并复用题图、KaTeX 和安全文本展示；
- 熟练保持 `MASTERED`，基本掌握、模糊和不会分别在 7、3、1 天后重新入队；
- 使用独立 `SPOT_CHECK` 历史事件、乐观锁和数据库唯一约束保护并发写入。

当前已经通过后端 167 个测试、前端 17 个测试文件共 119 个测试、TypeScript
类型检查和 Vite 生产构建。Flyway V3 已在独立测试数据库完成迁移和结构断言。
用户于 2026-09-23 确认完成真实浏览器人工验收，F-010 标记为已完成，
计划归档至 completed 目录。Vite 主入口 chunk 超过 500 kB 和 Flyway 对
MySQL 9.6 的版本提示为已知非阻塞警告。

功能提交 `4139e4b` 已通过中文 Merge Commit `d3ab34a` 合并到 `main`，并已
推送至 GitHub。合并提交与功能提交的文件树一致，未引入额外业务变更。


## 25. F-011 / F-012 完成状态（2026-10-11）

工程实现及无外部费用的验证完成。方案与恢复取舍见 ADR-004，实施计划已归档至 `docs/plans/completed/F-011-F-012-ai-image-intake.md`，完整记录见 `docs/verification/F-011-F-012-2026-10-11.md`。

后端从 167 个增至 195 个测试，前端从 17 文件 / 119 个增至 21 文件 / 140 个。原功能回归全部通过。初轮发现并修复了每日额度 INSERT IGNORE 共享锁升级死锁，新增最后一个额度的并发测试验证排他预占；模型响应体超时、错误输出仍记录用量、人工重试上限及迟到响应均有测试。

浏览器验收用新建临时库和图片目录，覆盖真实页面及后台的演示流程，包含实际已保存但响应丢失的同步恢复。没有真实模型密钥，没有声称 OCR 准确率或服务商费用已验证。2026-10-11 完成实现验证时尚未合并 main 或推送；2026-10-13 连同 F-013 一并交付。未更新发布标签，正式库未应用 V4，既有三个未跟踪文件保留。

## 26. F-013 完成状态（2026-10-13）

后续 F-014 包含 2026-10-15 的检索预览与关键词基线，以及 2026-12-10 的真实模型对照。功能和运行步骤见 [RAG 评测说明](../evaluation/rag/README.md)，实施记录见 [F-014](plans/completed/F-014-rag-retrieval-evaluation.md)。

已实现个人错题库学习助手、内容哈希增量分块索引、中文 BM25、可选真实向量与 RRF 混合检索、来源引用核验、资料不足提示、会话恢复、取消和有限人工重试。向量 / 回答调用复用每日额度并纳入统一调用明细。原题修改 / 删除及生成期间来源变更均有核验，普通复习、抽查和评价恢复行为保持不变。

F-013 全量验证覆盖后端 227 个测试、前端 23 个文件的 154 个测试、类型检查、生产构建和隔离浏览器闭环。测试库及独立验收库当时已迁移到 V5。兼容接口由本地协议夹具覆盖，真实模型效果另见 [后续对照评测](../evaluation/rag/real/2026-12-10-真实RAG评测报告.md)。

实施与验证详情见 [F-013 完成记录](plans/completed/F-013-rag-learning-assistant.md)，检索与恢复取舍见 [ADR-005](decisions/ADR-005-personal-rag.md)。

GitHub 交付已完成：

- [PR #12](https://github.com/AmberF1y/wrong-question-system/pull/12)：《实现 AI 图片辅助录入、任务调用中心与个人错题库学习助手》，中文标题与说明，已于 2026-10-13 合并。
- 功能提交 `429fb30`、`2cf5517`，中文说明提交 `3ac5b1b`；合并提交 `cba3f8fa0a0cdaf9e3381acf86c50087f7421ac6`，保留两个父提交。
- GitHub 确认 `merged=true`；本地 `main` 已快进同步。合并提交文件树与分支最终提交 `3ac5b1b` 完全一致，没有新增业务变更。
- 本轮核对了现有全量验证报告和文件树，未重复运行同一份代码的测试；合并后归档只更新中文文档。
- 仓库当前未配置远端自动检查；上述测试结果来自本地实际执行记录。
- `v1.0.0` 仍指向 `99f31ec`；正式数据库和三个原有未跟踪文件保持原状。
