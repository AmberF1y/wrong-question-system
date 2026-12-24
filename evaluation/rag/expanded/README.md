# 四科错题库 RAG 二次评测

[中文报告](2026-12-25-RAG二次评测报告.md) · [失败案例](2026-12-25-RAG二次评测报告.md#失败案例) · [逐题复核](留出集逐题复核.md) · [应用配置](../../../docs/rag-usage.md)

## 先核对已有结果

在项目根目录运行下列命令。只需要 Node.js 20 或更高版本，不读数据库，不调用模型。

~~~powershell
node.exe scripts/rag/check-expanded.mjs --labels-only
node.exe scripts/rag/check-expanded.mjs
~~~

第一条核对 [267 道题](dataset.json) 与 [160 条查询](queries.json) 的内容指纹、科目、状态、原文锚点和划分。第二条从逐题 JSON 重算命中、完整召回、无资料误召回、返回集宏精确率、调用用量和耗时，并用开发集的真实分数重放阈值选择。它还会检查两组重排前后候选、分数和来源编号，并汇总 [复核判定](reviews.json)。脚本能检查引用题号，语义质量需要对照原文复核。

| 策略 | 开发集 | 留出集 |
| --- | --- | --- |
| 原始混合检索，只检索 | — | [hybrid](runs/hybrid/holdout.json) |
| 第一轮过滤，原提示 | [gate](runs/gate/development.json) | [gate](runs/gate/holdout.json) |
| 第一轮过滤加 BGE 重排，原提示 | — | [rerank](runs/rerank/holdout.json) |
| 第一轮过滤加 BGE 重排，严格回答 | [rerank-grounded](runs/rerank-grounded/development.json) | [rerank-grounded](runs/rerank-grounded/holdout.json) |
| 上一轮 28 条回归，重排与严格回答 | — | [legacy](runs/legacy/holdout.json) |

每组均记录三路检索。KEYWORD 和 VECTOR 不加重排，只有 HYBRID 进入后续处理。rerank.pool 是初筛片段，scores 按初筛位置对应，分数越大排名越高。重排后看 retrieval.HYBRID.candidates。generation.status 用 NO_HITS 表示检索为空，REFUSED 表示模型拒答，ANSWERED 表示通过结构校验，ERROR 保留失败原因。预期要点只用于评价，不会发给重排或回答模型。

## 本机复跑

需要 Windows PowerShell、Java 21、仓库 Maven Wrapper、Node.js 和 [llama.cpp b7501](https://github.com/ggml-org/llama.cpp/releases/tag/b7501)。命令以仓库根目录为当前目录。将运行包、配套 CUDA 12.4 运行库与权重放入示例目录，或修改路径。权重和向量缓存不随仓库分发。评测器复用应用的分块、检索、重排、提示和引用校验，跳过数据库、任务队列和额度预占。

| 用途 | 权重来源 | SHA-256 |
| --- | --- | --- |
| 向量 | [Qwen3-Embedding-0.6B Q8_0](https://huggingface.co/Qwen/Qwen3-Embedding-0.6B-GGUF/tree/370f27d7550e0def9b39c1f16d3fbaa13aa67728) | 06507c7b42688469c4e7298b0a1e16deff06caf291cf0a5b278c308249c3e439 |
| 重排 | [BGE-reranker-v2-m3 Q8_0](https://huggingface.co/gpustack/bge-reranker-v2-m3-GGUF/tree/3093af03b1a635e67b084b1d8c03c5f5e020fd05) | a43c7c9b11a4c1517e5bf95151960e1621d1b72f7a493364b01e386cf1aaa1d3 |
| 回答 | [Qwen2.5-3B-Instruct Q4_K_M](https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/tree/7dabda4d13d513e3e842b20f0d435c732f172cbe) | 626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d |

先用 Get-FileHash 核对权重。脚本记录的是上述固定标识，无法读取服务进程加载的文件。以下示例的模型端口只监听本机。

~~~powershell
# 终端一
$m = '.\backend\target\rag-real-runtime'
Get-ChildItem -Path "$m\*.gguf" | Get-FileHash -Algorithm SHA256 | Format-List
& "$m\llama-b7501-vulkan\llama-server.exe" -m "$m\Qwen3-Embedding-0.6B-Q8_0.gguf" --alias qwen3-embedding-0.6b --embeddings --pooling last --host 127.0.0.1 --port 18141 --no-webui -ngl 99 -np 1 -c 4096 -b 4096 -ub 4096
~~~

在终端二建立两份向量缓存。若需要一并检查旧题集，在两个阶段的命令中都加 -IncludeLegacy。输出目录不能已有同名报告。

~~~powershell
$out = '.\backend\target\rag-replay-02'
.\scripts\rag\evaluate-expanded.ps1 -Stage Vectors -OutputDirectory $out
~~~

向量缓存生成后，可以在终端一用 Ctrl+C 停止向量进程。再分别启动重排和回答服务，等两个服务就绪。回答语法文件沿用 [上一轮的 JSON 语法](../real/answer-grammar.gbnf)。

~~~powershell
# 终端一
$m = '.\backend\target\rag-real-runtime'
& "$m\llama-b7501-vulkan\llama-server.exe" -m "$m\bge-reranker-v2-m3-Q8_0.gguf" --alias bge-reranker-v2-m3 --reranking --pooling rank --host 127.0.0.1 --port 18142 --no-webui -ngl 99 -np 1 -c 4096 -b 4096 -ub 4096 -t 3

# 终端三
$m = '.\backend\target\rag-real-runtime'
& "$m\llama-b7501-cuda\llama-server.exe" -m "$m\qwen2.5-3b-instruct-q4_k_m.gguf" --alias qwen2.5-3b-instruct --host 127.0.0.1 --port 18143 --no-webui -ngl 99 -np 1 -c 8192 -b 1024 -ub 512 -n 768 --cache-ram 0 -fa on -t 2 --temp 0 --seed 42 --grammar-file .\evaluation\rag\real\answer-grammar.gbnf
~~~

回到终端二运行同组对照。第一条命令结束时会自动执行第二条核验，之后可以单独重复核验。

~~~powershell
.\scripts\rag\evaluate-expanded.ps1 -Stage Compare -OutputDirectory $out
node.exe scripts/rag/check-expanded.mjs $out
~~~

应用客户端对每次回答指定 256 token 上限。预设复跑顺序为先开发集、再留出集。重跑时显卡负载、浮点运算、模型服务缓存和序列化字段顺序都可能改变回答或耗时。复跑目录只计算客观指标，不能把已归档的逐题判定套到新回答上。

若只需复跑一组，使用 [单组评测器](../../../scripts/rag/evaluate-real.ps1) 的 -Dataset expanded、-Split、-Label、-VectorsPath、-OutputDirectory 选项。-EvidenceGate、-Rerank、-GroundedAnswer 分别启用第一轮过滤、重排和严格回答。-RerankMinimumScore 默认 -1，-RetrievalOnly 跳过生成，-ReuseVectors 强制复用缓存。实际对照参数见 [两阶段脚本](../../../scripts/rag/evaluate-expanded.ps1)。更换权重、推理程序或输出上限时同步修改实验标识并另存目录。

本轮留出结果已经公开。新的优化先在开发集选择策略，再准备未看过的查询做独立验证。旧题集和这次的留出集可持续用于回归。
