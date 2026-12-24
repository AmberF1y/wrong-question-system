# 多子问与事实校验评测

[中文对照报告](2026-12-25-RAG多子问与事实校验报告.md) · [失败案例](2026-12-25-RAG多子问与事实校验报告.md#失败案例) · [新题逐条复核](留出集逐题复核.md) · [两套旧题回归](旧题逐题回归.md) · [应用开关](../../../docs/rag-usage.md#多子问拆分与事实校验)

## 不启动模型即可验证

在项目根目录用 Node.js 20 或更高版本执行。脚本只读本地文件，无需 MySQL、Python、权重或密钥。

~~~powershell
node.exe scripts/rag/check-verified.mjs --labels-only
node.exe scripts/rag/check-verified.mjs
~~~

第一行核对新旧题库、查询文件指纹、来源范围、原文锚点、开发与留出划分，以及新旧题干和查询去掉空格与标点后是否重合。无法排除语义相近。第二行还会重放分数过滤、分组合并、引用校验并汇总各组指标。默认读取归档，逐条检查复核记录和草稿指纹，无法自动证明语义判定正确。

| 数据集 | 题目及标注 | 检索明细 | 回答与校验 |
| --- | --- | --- | --- |
| dev，18 条开发题 | [107 题](dataset.json) · [查询](queries.json) · [子问](parts.json) | [排序](runs/ranking/dev.json) | [草稿](runs/answers/dev.json) |
| test，66 条新留出题 | [107 题](dataset.json) · [查询](queries.json) · [子问](parts.json) | [排序](runs/ranking/test.json) | [草稿](runs/answers/test.json) |
| v1，28 条旧留出题 | [第一套](../dataset.json) · [原标注](../real/queries-v1.json) | [排序](runs/ranking/v1.json) | [草稿](runs/answers/v1.json) |
| v2，100 条旧留出题 | [第二套](../expanded/dataset.json) · [原标注](../expanded/queries.json) | [排序](runs/ranking/v2.json) | [草稿](runs/answers/v2.json) |

新题按查询划分。parts.json 的数组依次是各子问目标题号，null 表示缺证。只要有子问缺证，整题 checks 为空。来源和要点不参与提示及策略选择。新旧题集的编号各自独立，查看 H002 等同名查询时先选套题。

## 四组结果怎样读

| 组别 | 取哪份草稿 | 何时展示 |
| --- | --- | --- |
| A 第二轮策略 | before | 生成通过结构检查 |
| B 加拆分 | split，为 null 时沿用 before | 生成通过结构检查 |
| C 加校验 | before | 通过结构检查且 audit.result 为 SUPPORTED |
| D 两项都加 | split，为 null 时沿用 before | 通过结构检查且 audit.result 为 SUPPORTED |

- ranking 中每个 part 保存问题、初筛 pool、同序 scores、保留片段 kept。hits 是最终来源，refs 保存各问能使用的来源下标，从零开始。referenceNumber 和对用户展示的 S 编号从一开始。rankScore 是初筛分，重排门槛作用于 scores。
- answers 中 NO_HITS 为检索为空，PARTIAL 为有片段但缺某个子问，REFUSED 为模型主动拒答，ERROR 为结构或引用错误，ANSWERED 为已生成且通过结构校验。audit 为空表示没有可核对的回答。LOCAL 和 MODEL 区分本地检查与模型复核。
- [reviews.json](reviews.json) 只为 ANSWERED 的独立草稿保存判定。键为查询编号和策略字段，sha256 绑定回答原文、引用列表和对应题号及片段号。复核按整题判断，正确、完整、无额外无据断言、引用题号集合准确才通过。未通过者列出原因。归档包含实验中拦下的自编题草稿，应用不会展示这些草稿。
- 脚本输出中的 complete 是检索找齐所有证据，passed 是最终完整有据。wrongOut 包含所有已展示却未通过复核的回答，blockedCorrect 和 blockedWrong 分别统计误拦和有效拦截。negativeRefused 只统计应拒答且确实拒答的题，goodOut 等于 passed 加 negativeRefused。模型错误、校验异常和拦截都不计正确拒答。调用与耗时按各策略单独运行应走的路径统计，共用记录不代表真实调用了四遍。

## 在本机复跑模型

需要 Java 21、项目 Maven Wrapper、Windows PowerShell、Node.js 20+ 与 llama.cpp b7501。使用[第二轮的三份 GGUF、下载入口和校验值](../expanded/README.md#本机复跑)。运行包和权重放在 backend/target/rag-real-runtime 下。先用 Get-FileHash 核对，评测器记录固定模型指纹，不能检查运行进程实际加载的权重。模型权重、向量缓存不入库。

以下命令均从项目根目录运行。终端一按顺序启动一个服务，等服务就绪后在终端二运行对应阶段。每个阶段成功后用 Ctrl+C 停止终端一的进程，再启动下一个服务。这样显存只需容纳一个模型。不要把实验服务接到正式数据上。

### 1. 向量

~~~powershell
# 终端一
$m = '.\backend\target\rag-real-runtime'
Get-ChildItem -Path "$m\*.gguf" | Get-FileHash -Algorithm SHA256 | Format-List
& "$m\llama-b7501-vulkan\llama-server.exe" -m "$m\Qwen3-Embedding-0.6B-Q8_0.gguf" --host 127.0.0.1 --port 18141 --no-webui -np 1 --alias qwen3-embedding-0.6b --embeddings --pooling last -ngl 99 -c 4096 -b 4096 -ub 4096
~~~

~~~powershell
# 终端二，使用新的输出目录
$out = '.\backend\target\rag-replay-03'
.\scripts\rag\evaluate-verified.ps1 -Stage vectors -OutputDirectory $out
~~~

### 2. 逐组检索与重排

~~~powershell
# 终端一
& "$m\llama-b7501-vulkan\llama-server.exe" -m "$m\bge-reranker-v2-m3-Q8_0.gguf" --host 127.0.0.1 --port 18142 --no-webui -np 1 --alias bge-reranker-v2-m3 --reranking --pooling rank -ngl 99 -c 4096 -b 4096 -ub 4096 -t 3
~~~

~~~powershell
# 终端二
.\scripts\rag\evaluate-verified.ps1 -Stage rank -OutputDirectory $out
~~~

### 3. 回答与校验

~~~powershell
# 终端一
& "$m\llama-b7501-cuda\llama-server.exe" -m "$m\qwen2.5-3b-instruct-q4_k_m.gguf" --host 127.0.0.1 --port 18143 --no-webui -np 1 --alias qwen2.5-3b-instruct -ngl 99 -c 8192 -b 1024 -ub 512 -n 768 --cache-ram 0 -fa on -t 2 --temp 0 --seed 42 --grammar-file .\evaluation\rag\real\answer-grammar.gbnf
~~~

~~~powershell
# 终端二
.\scripts\rag\evaluate-verified.ps1 -Stage answer -Sets 'dev' -OutputDirectory $out
.\scripts\rag\evaluate-verified.ps1 -Stage answer -Sets 'test,v1,v2' -OutputDirectory $out
node.exe scripts/rag/check-verified.mjs $out
~~~

每阶段可用 -Sets 指定套题。缓存匹配才会复用向量，排序与答案拒绝覆盖已有文件。服务失败会中止当前组，排障后只重跑未完成的组。应用与[离线评测入口](../../../backend/src/test/java/com/wrongquestion/backend/rag/evaluation/RagPairedBenchmarkTest.java)共用分块、检索、重排、拆分、生成和核验代码。离线评测不连接应用数据库，不测试排队、实际额度或费用。

新输出没有语义复核时只给自动指标。重新逐题核对每份有效草稿，按归档格式将 reviews.json 放在新输出目录根部，完成后再运行最后一行。指纹按 UTF-8 的 JSON.stringify([answer, citations, citedChunks]) 计算，每个 citedChunks 元素是同序的“题号/片段号”字符串。不要直接用旧判定给新草稿打分。
