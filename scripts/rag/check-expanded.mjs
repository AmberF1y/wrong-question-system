// 对照归档与原始标签。Node 20+，只读文件，不使用服务或凭据。
import { createHash } from 'node:crypto'
import { existsSync, readFileSync } from 'node:fs'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { join } from 'node:path'

const base = fileURLToPath(new URL('../../evaluation/rag/expanded/', import.meta.url))
const raw = path => readFileSync(path, 'utf8').replace(/^\uFEFF/, '').replace(/\r\n/g, '\n')
const hash = path => createHash('sha256').update(raw(path)).digest('hex')
const file = path => JSON.parse(raw(path))
const corpusPath = join(base, 'dataset.json')
const labelPath = join(base, 'queries.json')
const corpus = file(corpusPath)
const labels = file(labelPath)
const docs = new Map(corpus.documents.map(d => [d.id, d]))
const queries = labels.queries
const unique = list => [...new Set(list)]
const positive = q => q.checks.length > 0
const gold = q => unique(q.checks.map(c => c.questionId))
const ids = hits => unique(hits.map(c => c.questionId))
const inScope = (q, d) => d && (!q.subject || d.subject === q.subject) &&
  (!q.reviewStatus || d.reviewStatus === q.reviewStatus)
assert.equal(hash(corpusPath), labels.corpusSha256)
assert.equal(docs.size, 267)
assert.equal(queries.length, 160)
assert.equal(unique(queries.map(q => q.id)).length, 160)
assert.equal(unique(queries.map(q => q.question)).length, 160)
for (const [split, size, count, anchors] of [
    ['development', 60, 36, 44],
    ['holdout', 100, 60, 78]
  ]) {
  const part = queries.filter(q => q.split === split)
  assert.equal(part.length, size)
  assert.equal(part.filter(positive).length, count)
  assert.equal(part.flatMap(q => q.checks).length, anchors)
}
const dev = new Set(queries.filter(q => q.split === 'development').flatMap(gold))
assert.ok(!queries.filter(q => q.split === 'holdout').flatMap(gold).some(id => dev.has(id)), '两组共享标注来源')
assert.deepEqual(corpus.queries, queries.map(({ checks, ...q }) => ({ ...q, relevantQuestionIds: gold({ checks }) })))
for (const q of queries) {
  if (q.focusQuestionId != null) assert.ok(inScope(q, docs.get(q.focusQuestionId)), q.id)
  for (const c of q.checks) {
    const doc = docs.get(c.questionId)
    assert.ok(doc && inScope(q, doc) && doc.text.includes(c.anchor) && c.expected.trim(), q.id)
  }
}
if (process.argv.includes('--labels-only')) {
  console.log('题库、划分、标注和锚点检查通过')
  process.exit(0)
}

function metrics(rows, channel = 'HYBRID') {
  const pos = rows.filter(x => positive(x.query))
  const neg = rows.filter(x => !positive(x.query))
  const get = r => r.retrieval[channel].candidates
  let precision = 0,
    evidence = 0,
    total = 0,
    full = 0,
    hit = 0
  for (const r of pos) {
    const returned = ids(get(r))
    const relevant = returned.filter(id => gold(r.query).includes(id))
    precision += returned.length ? relevant.length / returned.length : 0
    hit += Number(relevant.length > 0)
    const count = r.query.checks.filter(c => returned.includes(c.questionId)).length
    evidence += count
    total += r.query.checks.length
    full += Number(count === r.query.checks.length)
  }
  return {
    误召回: neg.filter(r => get(r).length).length + '/' + neg.length,
    首位相关: pos.filter(r => gold(r.query).includes(get(r)[0]?.questionId)).length + '/' + pos.length,
    命中: hit + '/' + pos.length,
    完整: full + '/' + pos.length,
    证据: evidence + '/' + total,
    宏精确率: (precision * 100 / pos.length).toFixed(2) + '%',
  }
}

const sum = items => items.reduce((a, b) => a + b, 0)
const pct = (items, fraction) => [...items].sort((a, b) => a - b)[Math.ceil(items.length * fraction) - 1]

function calls(rows) {
  const ranks = rows.map(r => r.rerank).filter(Boolean)
  const gens = rows.map(r => r.generation).filter(g => g.status !== 'NO_HITS')
  const neg = rows.filter(r => !positive(r.query))
  const times = rows.map(r => (r.rerank?.millis ?? 0) + r.generation.millis)
  const tokens = (items, key) => items.some(item => item[key] == null) ? '未知' : sum(items.map(item => item[key]))
  return {
    无资料拒答: neg.filter(x => ['NO_HITS', 'REFUSED'].includes(x.generation.status)).length,
    无资料仍答: neg.filter(x => x.generation.status === 'ANSWERED').length,
    无资料校验失败: neg.filter(x => x.generation.status === 'ERROR').length,
    重排次数: ranks.length,
    回答次数: gens.length,
    重排输入: tokens(ranks, 'inputTokens'),
    回答输入: tokens(gens, 'inputTokens'),
    回答输出: tokens(gens, 'outputTokens'),
    P50毫秒: pct(times, .5),
    P95毫秒: pct(times, .95),
  }
}

function breakdown(report) {
  const rows = report.results
  const pos = rows.filter(r => positive(r.query))
  const negatives = rows.filter(r => !positive(r.query))
  const returned = r => r.retrieval.HYBRID.candidates
  const count = (list, status) => list.filter(r => r.generation.status === status).length
  const hard = negatives.filter(r => r.query.category === '相近缺证')
  return {
    可答片段: sum(pos.map(r => returned(r).length)),
    无资料片段: sum(negatives.map(r => returned(r).length)),
    相近缺证误召回: hard.filter(r => returned(r).length).length + '/' + hard.length,
    可答校验失败: count(pos, 'ERROR'),
    可答无命中: count(pos, 'NO_HITS'),
    无资料无命中: count(negatives, 'NO_HITS'),
    无资料模型拒答: count(negatives, 'REFUSED'),
  }
}

// 只使用已有的模型分数，不改写原始运行记录。
function replay(rerank, threshold, reorder = true) {
  if (!rerank) return []
  const retained = rerank.pool.map((c, i) => ({ c, s: rerank.scores[i] }))
    .filter(({ c, s }) => c.method === 'FOCUS' || s >= threshold)
  if (reorder) retained.sort((a, b) => Number(b.c.method === 'FOCUS') - Number(a.c.method === 'FOCUS') || b.s - a.s)
  return retained.map(({ c }, j) => ({ ...c, referenceNumber: j + 1 }))
}

function replayMetrics(report, threshold, reorder = true) {
  const rows = report.results.map(({ query, rerank }) => ({
    query,
    retrieval: { HYBRID: { candidates: replay(rerank, threshold, reorder) } }
  }))
  return metrics(rows)
}

// 本套资料都短于一个分块，故按原文重新确认报告中的证据点。
function verify(report, reference) {
  for (const field of ['split', 'corpusSha256', 'queriesSha256', 'embeddingInputSha256', 'embeddingModel',
      'embeddingArtifact', 'chatModel', 'chatArtifact', 'runtime', 'topK', 'chunkSize', 'overlap',
      'minimumSimilarity', 'dimensions', 'maxAnswerTokens'
    ]) {
    assert.deepEqual(report[field], reference[field], '组间配置不一致 ' + field)
  }
  assert.equal(report.corpusSha256, hash(corpusPath))
  assert.equal(report.queriesSha256, hash(labelPath))
  assert.ok([...docs.values()].every(d => d.text.length <= report.chunkSize))
  assert.deepEqual(report.results.map(r => r.query), queries.filter(q => q.split === report.split))
  for (const [i, r] of report.results.entries()) {
    const q = r.query
    assert.deepEqual(Object.keys(r.retrieval).sort(), ['HYBRID', 'KEYWORD', 'VECTOR'], q.id)
    for (const [channel, s] of Object.entries(r.retrieval)) {
      assert.ok(s.candidates.length <= report.topK)
      for (const [j, c] of s.candidates.entries()) {
        assert.equal(c.referenceNumber, j + 1, q.id)
        assert.equal(c.chunkNumber, 0, q.id)
        assert.ok(inScope(q, docs.get(c.questionId)), q.id)
      }
      const found = ids(s.candidates)
      assert.equal(found.length, s.candidates.length, q.id)
      assert.equal(s.evidenceChecksFound, q.checks.filter(c => found.includes(c.questionId)).length, q.id)
      assert.equal(s.relevantQuestionsFound, gold(q).filter(id => found.includes(id)).length, q.id)
      if (channel !== 'HYBRID') assert.deepEqual(s, reference.results[i].retrieval[channel])
    }
    const pool = reference.results[i].retrieval.HYBRID.candidates
    const hits = r.retrieval.HYBRID.candidates
    if (report.rerankModel && pool.length) {
      assert.ok(r.rerank)
      assert.deepEqual(r.rerank.pool, pool, q.id)
      const scores = r.rerank.scores
      assert.equal(scores.length, pool.length)
      assert.ok(scores.every(Number.isFinite))
      const expected = replay(r.rerank, report.rerankMinimumScore)
      assert.deepEqual(hits, expected, q.id)
    } else {
      assert.equal(r.rerank, null, q.id)
      if (report.rerankModel) assert.deepEqual(hits, [])
    }
    if (!report.generatesAnswers) {
      assert.equal(r.generation, null, q.id)
      continue
    }
    const g = r.generation
    assert.equal(g.status === 'NO_HITS', !hits.length, q.id)
    assert.ok(['ANSWERED', 'REFUSED', 'NO_HITS', 'ERROR'].includes(g.status))
    if (g.status === 'ERROR') assert.equal(g.errorCode, 'RAG_INVALID_OUTPUT', q.id + ' 调用异常')
    if (g.status === 'ANSWERED') {
      assert.ok(g.citations.length > 0 && g.citations.every(ref => hits.some(c => 'S' + c.referenceNumber === ref)), q.id)
      const inline = Array.from(g.answer.matchAll(/\[(S\d+)\]/g), m => m[1])
      assert.deepEqual(new Set(inline), new Set(g.citations), q.id)
    }
  }
}

const folder = process.argv[2] ?? join(base, 'runs')
const canonical = process.argv.length === 2
for (const split of ['development', 'holdout']) {
  const load = variant => file(join(folder, variant, split + '.json'))
  const variants = split === 'holdout' ? ['hybrid', 'gate', 'rerank', 'rerank-grounded'] : ['gate', 'rerank-grounded']
  const runs = Object.fromEntries(variants.map(name => [name, load(name)]))
  const groups = Object.values(runs)
  const gate = runs.gate
  const grounded = runs['rerank-grounded']
  const table = {}
  const usage = {}
  assert.deepEqual(groups.map(g => g.version), variants)
  for (const report of groups) {
    assert.equal(report.split, split)
    assert.equal(report.evidenceGateEnabled, report.version !== 'hybrid')
    assert.equal(report.groundedAnswerEnabled, report.version === 'rerank-grounded')
    assert.equal(report.generatesAnswers, report.version !== 'hybrid')
    assert.equal(!!report.rerankModel, report.version.startsWith('rerank'))
    if (report.rerankModel) {
      assert.equal(report.rerankMinimumScore, -1)
      assert.equal(report.rerankArtifact, grounded.rerankArtifact)
    }
    verify(report, gate)
    if (report.version === 'hybrid') {
      for (const ch of ['KEYWORD', 'VECTOR']) table[ch] = metrics(report.results, ch)
    }
    table[report.version] = metrics(report.results)
    if (report.generatesAnswers) usage[report.version] = calls(report.results)
  }
  console.log(split)
  console.table(table)
  console.table(usage)
  console.table(Object.fromEntries(groups.filter(g => g.generatesAnswers).map(g => [g.version, breakdown(g)])))
  if (split === 'development') {
    const grid = {}
    for (const t of [-3, -2, -1.5, -1, -.5, 0, 1, 2]) {
      grid['t=' + t] = replayMetrics(grounded, t)
    }
    console.table(grid)
  } else {
    console.table({
      仅按模型分数排序: replayMetrics(grounded, -Infinity),
      仅按阈值过滤: replayMetrics(grounded, grounded.rerankMinimumScore, false),
      排序并过滤: replayMetrics(grounded, grounded.rerankMinimumScore),
    })
    assert.deepEqual(grounded.results.map(r => r.retrieval), runs.rerank.results.map(r => r.retrieval))
    if (canonical) {
      assert.deepEqual(grounded.results.map(r => r.rerank?.scores), runs.rerank.results.map(r => r.rerank?.scores))
      const reviews = file(join(base, 'reviews.json'))
      assert.deepEqual(Object.keys(reviews), gate.results.filter(r => positive(r.query)).map(r => r.query.id))
      for (const report of groups.filter(r => r.generatesAnswers)) {
        const judgments = report.results.filter(r => positive(r.query)).map(r => {
          const result = reviews[r.query.id][report.version]
          assert.ok(result?.trim(), r.query.id)
          assert.equal(result === '校验失败', r.generation.status === 'ERROR', r.query.id)
          assert.equal(result === '检索漏召回', r.generation.status === 'NO_HITS', r.query.id)
          assert.equal(result === '模型误拒答', r.generation.status === 'REFUSED', r.query.id)
          if (result === '通过') {
            assert.equal(r.generation.status, 'ANSWERED', r.query.id)
            const refs = r.generation.citations.map(ref => r.retrieval.HYBRID.candidates[Number(ref.slice(1)) - 1].questionId)
            assert.deepEqual(new Set(refs), new Set(gold(r.query)), r.query.id)
          }
          return result
        })
        const multi = report.results.filter(r => r.query.checks.length > 1)
        const passes = multi.filter(r => reviews[r.query.id][report.version] === '通过').length
        console.log(report.version, '完整且有据', judgments.filter(x => x === '通过').length + '/' + judgments.length, '其中多来源', passes + '/' + multi.length)
      }
      const changed = Object.values(reviews).filter(r => (r.gate === '通过') !== (r['rerank-grounded'] === '通过'))
      const lost = changed.filter(r => r.gate === '通过').length
      console.log('相对第一轮，新增通过', changed.length - lost, '退步', lost)
    }
  }
}
// 旧题集包含跨分块的长题，按 Java 逐片段的锚点计数复核，不能只用题号代替。
const legacyPath = join(folder, 'legacy', 'holdout.json')
if (canonical || existsSync(legacyPath)) {
  const baseline = file(join(base, '../real/runs/holdout-gate.json'))
  const legacy = file(legacyPath)
  assert.equal(legacy.corpusSha256, hash(join(base, '../dataset.json')))
  assert.equal(legacy.queriesSha256, hash(join(base, '../real/queries-v1.json')))
  assert.equal(legacy.version, 'legacy')
  assert.equal(legacy.groundedAnswerEnabled, true)
  assert.equal(legacy.rerankMinimumScore, -1)
  for (const key of ['corpusSha256', 'queriesSha256', 'embeddingArtifact', 'topK', 'minimumSimilarity', 'chunkSize', 'overlap']) {
    assert.equal(legacy[key], baseline[key])
  }
  if (canonical) assert.equal(legacy.embeddingInputSha256, baseline.embeddingInputSha256)
  assert.equal(legacy.results.length, 28)
  assert.deepEqual(legacy.results.map(r => r.query), baseline.results.map(r => r.query))
  if (canonical) legacy.results.forEach((r, i) => {
    assert.deepEqual(r.rerank?.pool ?? [], baseline.results[i].retrieval.HYBRID.candidates, r.query.id)
    assert.deepEqual(r.retrieval.HYBRID.candidates, replay(r.rerank, legacy.rerankMinimumScore), r.query.id)
  })
  for (const report of [baseline, legacy]) {
    const negative = report.results.filter(r => !positive(r.query))
    const fp = negative.filter(r => r.retrieval.HYBRID.candidates.length).length
    const anchors = sum(report.results.map(r => r.retrieval.HYBRID.evidenceChecksFound))
    console.log('旧题集', report.version, '误召回', fp + '/' + negative.length, '证据点', anchors + '/' + sum(report.results.map(r => r.query.checks.length)))
  }
}
console.log('核验通过')
