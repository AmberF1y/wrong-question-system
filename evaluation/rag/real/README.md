# 真实模型 RAG 评测复现

## 资料和模型

题库使用 [31 道公开教学资料](../dataset.json)。[50 条标注查询](queries-v1.json)固定为开发集 22 条与留出集 28 条。每个可答问题的标注记录来源题号、必须出现在片段中的原文锚点和预期回答要点。空标注表示当前检索范围没有充分证据。

评测直接使用项目的 RagChunker、RagRetriever 和 RagModelClient。为了控制变量，评测绕过数据库索引任务和每日额度账本，在进程内使用同一份真实向量缓存。每轮都比较关键词、向量和混合检索，仅为混合检索生成回答。

| 用途 | 真实模型 | 权重 SHA-256 |
| --- | --- | --- |
| 向量 | Qwen3-Embedding-0.6B Q8_0，1024 维 | 06507c7b42688469c4e7298b0a1e16deff06caf291cf0a5b278c308249c3e439 |
| 回答 | Qwen2.5-3B-Instruct Q4_K_M | 626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d |

权重来自官方模型仓库，分别固定到修订 370f27d7550e0def9b39c1f16d3fbaa13aa67728 和 7dabda4d13d513e3e842b20f0d435c732f172cbe。模型权重和运行包分别获取。 [向量模型](https://huggingface.co/Qwen/Qwen3-Embedding-0.6B-GGUF/tree/370f27d7550e0def9b39c1f16d3fbaa13aa67728) · [回答模型](https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/tree/7dabda4d13d513e3e842b20f0d435c732f172cbe) · [llama.cpp b7501](https://github.com/ggml-org/llama.cpp/releases/tag/b7501)

## 复跑同一套对照

用 llama.cpp b7501 在回环地址启动两个模型。向量端使用 Windows Vulkan 构建，回答端使用 Windows CUDA 12.4 构建和配套运行库。本轮实测使用 RTX 4060 Laptop GPU。命令中的可执行文件、权重和语法文件路径按实际目录填写。语法文件随评测目录保存。 [答复语法文件](answer-grammar.gbnf)

~~~powershell
# 终端一：向量
.\vulkan\llama-server.exe -m .\Qwen3-Embedding-0.6B-Q8_0.gguf --alias qwen3-embedding-0.6b --embeddings --pooling last --host 127.0.0.1 --port 18141 --no-webui -ngl 99 -c 4096 -np 1 -b 4096 -ub 4096
# 终端二：回答
.\cuda\llama-server.exe -m .\qwen2.5-3b-instruct-q4_k_m.gguf --alias qwen2.5-3b-instruct --host 127.0.0.1 --port 18143 --no-webui -ngl 99 -c 8192 -np 1 -b 1024 -ub 512 -n 768 -fa on -t 2 --temp 0 --seed 42 --grammar-file .\evaluation\rag\real\answer-grammar.gbnf
~~~

回答端收到生产客户端的 JSON 模式请求。脚本调用同一套提示和编号校验。两组固定模型、提示、温度、随机种子、分块、范围和候选预算。

在项目根目录执行以下命令。需要 Java 21 和 Maven 依赖，无需 MySQL。输出目录有同名结果时另选目录，便于保留原始记录。

~~~powershell
$evalRoot = '.\backend\target\rag-real-replay'
.\scripts\rag\evaluate-real.ps1 -Split holdout -Label baseline -VectorsPath "$evalRoot\holdout-vectors.json" -OutputDirectory "$evalRoot\before"
.\scripts\rag\evaluate-real.ps1 -Split holdout -Label evidence-gate -ReuseVectors -EvidenceGate -VectorsPath "$evalRoot\holdout-vectors.json" -OutputDirectory "$evalRoot\after"
~~~

把两行的 holdout 换为 development，并使用另一份向量缓存与输出目录，可以复跑开发集。-RetrievalOnly 跳过回答生成。缓存包含模型权重指纹、题库和查询指纹、分块参数及划分，字段不一致时脚本会退出。跨机器重新计算向量时，浮点数末位和推理延迟可能变化。

输出有四种状态。ANSWERED 表示回答 JSON 和编号校验通过。REFUSED 表示模型声明证据不足。NO_HITS 表示检索未返回片段，服务直接提示资料不足。ERROR 表示请求失败或输出被校验拦下。回答和引用是否有据按原文逐条复核。

## 应用中启用

设置 RAG_EVIDENCE_GATE_ENABLED=true 可以试用这次的过滤。评测阈值基于 Qwen3-Embedding-0.6B 的向量分数，换模型前应重新在开发集校准。应用先做混合排序，再筛掉低证据候选。显式指定的错题优先保留。无向量时按关键词覆盖判断。过滤后没有片段时，后端返回“资料不足”，跳过回答模型。只读关键词预览继续显示原始关键词匹配，便于排查。开关默认关闭，便于在小样本结果进一步复核前沿用原行为。

报告、留出集逐题评分和可核对的匿名运行记录见 [评测报告](2026-12-10-真实RAG评测报告.md)。
