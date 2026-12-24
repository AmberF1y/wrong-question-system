# RAG 检索评测与问题诊断

2026-12-25 新增多子问与事实一致性校验对照。围绕 107 道新题编写 18 条开发查询和 66 条独立留出查询，前两轮 128 条旧留出查询只做回归。[第三轮对照](verified/2026-12-25-RAG多子问与事实校验报告.md) · [失败案例](verified/2026-12-25-RAG多子问与事实校验报告.md#失败案例) · [新题逐题复核](verified/留出集逐题复核.md) · [旧题逐题回归](verified/旧题逐题回归.md) · [原始结果和复现](verified/README.md)

2026-12-25 新增四科 267 道题、160 条查询的第二轮评测。按相同留出集对比初筛、BGE 重排、严格回答，另做旧题回归。 [对照报告](expanded/2026-12-25-RAG二次评测报告.md) · [失败案例](expanded/2026-12-25-RAG二次评测报告.md#失败案例) · [逐题复核](expanded/留出集逐题复核.md) · [离线核验与复现](expanded/README.md)

更新日期：2026-10-15。F-014 的关键词检索基线，不需要数据库、模型密钥、Python 或新增依赖。运行需要现有 Java 21 和 Maven Wrapper 首次使用所需的网络 / 本地依赖缓存。

2026-12-10 新增真实模型的 50 条对照评测，包含 28 条固定留出查询、候选过滤前后与逐题复核。 [真实模型评测报告](real/2026-12-10-真实RAG评测报告.md) · [复现步骤](real/README.md)

## 先看什么

- [教学数据集](dataset.json)：31 道自编资料、60 条查询；40 条开发查询、20 条留出查询。
- [K=5 基线](baselines/2026-10-15-keyword-k5.md)：包含汇总指标、分类指标、失败案例和全部逐例结果。
- [K=1 与 K=5 对比](baselines/2026-10-15-k1-vs-k5.md)：展示返回片段预算变化的取舍。
- [学习助手使用说明](../../docs/rag-usage.md)：页面中的关键词预览使用自己的最新错题。

数据集由 AI 辅助编写，来源标注为项目预置标注，没有使用或导出用户真实错题。开发集与留出集同批编写，属于固定回归划分，不是独立人工盲测集。样例偏简单，部分查询直接带有标题词；不能把样例命中率写成“真实问答准确率”。

## 运行与比较

从项目根目录执行，输出默认位于被 Git 忽略的 backend/target/rag-evaluation：

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\rag\evaluate.ps1
~~~

报告包括 report.md 和 report.json，JSON 保留实际分块编号、命中词、BM25 与排序分数。数据集指纹在统一 UTF-8 BOM 与 CRLF / LF 后计算 SHA-256，跨 Windows 换行转换保持稳定。对比要求数据集指纹、查询编号顺序和检索模式一致；跨语料对比会失败。

比较 K=1 与前一次 K=5，必须写到另一目录：

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\rag\evaluate.ps1 -TopK 1 -OutputDirectory .\backend\target\rag-evaluation-k1 -CompareWith .\backend\target\rag-evaluation\report.json
~~~

目录中的 comparison.md 展示指标变化与返回题目变化。不要让当前输出覆盖用来对比的 JSON。

其他参数：

| 参数 | 默认 | 限制 / 用途 |
| --- | --- | --- |
| DatasetPath | evaluation/rag/dataset.json | 指定同格式的本地数据集；最大 10 MiB |
| OutputDirectory | backend/target/rag-evaluation | 只写报告，不修改数据库或业务数据 |
| TopK | 5 | 1～8，表示返回片段预算 |
| ChunkSize | 900 | 300～1200 个 UTF-16 字符；沿用线上分块 |
| ChunkOverlap | 100 | 0～200，实际不超过片段大小的三分之一 |
| CompareWith | 未配置 | 另一轮生成的完整 report.json |
| Verify | 关闭 | 仅 K=5：每组 Hit≥0.70、Recall≥0.65 的基本召回回归门槛 |

Verify 门槛只用于发现明显召回退化，没有限制无资料误召回或生成错误，不代表通过业务效果验收。首次执行会编译测试代码，但只运行无 Spring 上下文的 RagEvaluationBenchmarkTest；不需要 DB_PASSWORD。

## 指标口径

评测复用线上 RagChunker 与 RagRetriever，保留中文双字词、BM25、RRF、同题最多两个片段、指定错题与范围过滤。没有复制一套检索算法，也没有构造语义向量。无模型的此次基线只评价关键词检索。

先选 K 个片段，再按第一次出现顺序去重为题目序列。所有相关性标注都是题目编号，同题多个片段不会重复增加命中或召回。去重后返回题目数量可能小于 K。

| 指标 | 本项目定义 |
| --- | --- |
| Hit@K | 有资料查询中，至少返回一个标准来源的查询比例 |
| Precision@K | 相关返回题数 / 实际返回去重题数；无返回记 0，再对有资料查询求宏平均 |
| Recall@K | 返回的标准来源数 / 该查询全部标准来源数，再对有资料查询求宏平均 |
| MRR@K | 第一个标准来源在去重题目序列中名次的倒数；未找到记 0，再求宏平均 |
| 无资料误召回率 | 标注来源为空的查询中，仍返回至少一个片段的比例 |

这里的 Precision@K 是“返回集精确率”口径，分母不是固定 K，不应直接与采用固定 K 分母的外部基准比较。没有对应类型查询的分组，指标输出 null，Markdown 显示“—”。无资料查询不混入正例指标分母；误召回不等于模型已经生成错误回答，回答模型还可能拒答。标注必须明确所有被认为相关的题目；未标注的资料会计为不相关。

检索指标的背景可参考 [Stanford 信息检索教材](https://nlp.stanford.edu/IR-book/html/htmledition/evaluation-of-ranked-retrieval-results-1.html)。当前排序采用 RRF 的 1/(60+通道名次)，每通道最多 50 个候选；BM25 和融合分数均不是正确率。公式参考 [Elastic RRF 说明](https://www.elastic.co/docs/reference/elasticsearch/rest-apis/reciprocal-rank-fusion)。

## 已实际观察到的问题

K=5 的开发集 / 留出集 Hit、Recall 和 MRR 都是 1.0，但返回集精确率只有 0.4109 / 0.5375，无资料误召回率为 0.6250 / 0.7500。这说明样例中的正确题目容易排到前面，后续上下文仍混入不少不相关材料。

例如“TCP 四次挥手 TIME_WAIT”会返回握手 / 窗口 / 重传资料，“量子纠缠贝尔不等式”会因少量字词重合返回无关题目。报告保留失败，不通过删难例、伪造向量或把额外结果当正确来源提高分数。

K=1 保留了这些样例的首条命中，并使多来源问题丢失第二个必要来源：开发集 Recall 降至 0.9688，留出集降至 0.9375；无资料误召回没有改善。它不能作为统一降低 K 的依据。

## 如何补充真实效果证据

复制数据集结构到本地文件，填写资料的稳定编号、科目、ACTIVE / MASTERED、实际入库文本，以及问题、范围、标准来源。没有资料必须显式使用空数组；错误编号、重复来源、来源不在范围内、遗漏开发 / 留出组会被拒绝。系统不会导出正式题库，避免意外提交个人学习资料。

建议另建经过人工核对的真实问题集，把开发集用于检查误召回与选择参数，留出集只在方案确定后使用。优先解决少量双字词重合、概念相近但问法不在资料中的问题；尝试查询处理、重排或真实向量后，在同一套标注上比较，保留退化案例。

本页记录 10 月关键词基线。真实向量、生成、引用与拒答的 12 月实测见 [独立报告](real/2026-12-10-真实RAG评测报告.md)。
