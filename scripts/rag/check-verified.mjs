// Node 20+. Recompute the paired comparison from local traces, never call a model.
import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { readFileSync, existsSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const base = fileURLToPath(new URL('../../evaluation/rag/verified/', import.meta.url))
const raw = p => readFileSync(p, 'utf8').replace(/^\uFEFF/, '').replace(/\r\n/g, '\n')
const hash = p => createHash('sha256').update(raw(p)).digest('hex')
const file = p => JSON.parse(raw(p))
const ids = a => a.map(x => x.id)
const unique = a => [...new Set(a)]
const gold = q => unique(q.checks.map(c => c.questionId))
const normal = s => s.toLowerCase().replace(/[\s\p{P}]/gu, '')
const inScope = (q, d) => d && (!q.subject || d.subject === q.subject) &&
  (!q.reviewStatus || d.reviewStatus === q.reviewStatus)
const specs = {
  dev: ['.', 'queries.json', 18, 12, 18],
  test: ['.', 'queries.json', 66, 42, 70],
  v1: ['..', 'real/queries-v1.json', 28, 15, 19],
  v2: ['../expanded', 'queries.json', 100, 60, 78]
}
const labels = {}
const parts = file(join(base, 'parts.json'))
assert.equal(hash(join(base, 'parts.json')), '9e85ac17f5057afae70917eeefac0a2115432c1914c15a4c487a69fc94b1918a')
const fixed = [
  ['queries.json', '3ddd05f0b9bc5dbfdc8dbe63796680839f5cd04f72861fc5c9eda1492ac35a16'],
  ['../real/queries-v1.json', '368fb8dcca5f1d2d64f8905890b6cf413e47a1ec5586bf1f7b78376cfaca5e57'],
  ['../expanded/queries.json', '2950dc7deb7f089c76b2314607d304a803e4ffc54026fa24ca1e2966994d540c']
]
for (const [name, digest] of fixed) assert.equal(hash(join(base, name)), digest, name)
const newQueries = file(join(base, 'queries.json')).queries
const newDocs = file(join(base, 'dataset.json'))
assert.equal(newDocs.documents.length, 107)
assert.equal(unique(newQueries.map(q => normal(q.question))).length, 84)
assert.deepEqual(Object.keys(parts), ids(newQueries))
assert.deepEqual(newDocs.queries, newQueries.map(({ checks, ...q }) => ({ ...q, relevantQuestionIds: gold({ checks }) })))
const titles = ds => ds.map(d => normal(d.text.match(/^题目：(.+)$/m)[1]))
const oldTitles = new Set()
const oldQuestions = new Set()
for (const [suite, [dir, name, total, positive, anchors]] of Object.entries(specs)) {
  const dataset = join(base, dir, 'dataset.json')
  const queries = join(base, dir, name)
  const corpus = file(dataset)
  const all = file(queries)
  const docs = new Map(corpus.documents.map(d => [d.id, d]))
  assert.equal(hash(dataset), all.corpusSha256)
  assert.equal(docs.size, corpus.documents.length)
  assert.equal(unique(ids(all.queries)).length, all.queries.length)
  const rows = all.queries.filter(q => q.split === (suite === 'dev' ? 'development' : 'holdout'))
  assert.deepEqual([rows.length, rows.filter(q => q.checks.length).length, rows.flatMap(q => q.checks).length],
    [total, positive, anchors], suite)
  if (dir !== '.') {
    for (const title of titles(corpus.documents)) oldTitles.add(title)
    for (const q of all.queries) oldQuestions.add(normal(q.question))
  }
  for (const q of rows) {
    for (const c of q.checks) {
      const doc = docs.get(c.questionId)
      assert.ok(inScope(q, doc) && doc.text.includes(c.anchor) && c.expected.trim(), q.id)
    }
    if (dir !== '.') continue
    const group = parts[q.id]
    const size = ({ 双问: 2, 三问: 3, 部分缺证: 2 })[q.category] ?? 1
    assert.equal(group.length, size, q.id)
    for (const id of group) if (id != null) assert.ok(inScope(q, docs.get(id)), q.id)
    assert.deepEqual(group.includes(null) ? [] : group, gold(q), q.id)
    if (q.category === '部分缺证') assert.ok(group[0] && group[1] === null, q.id)
  }
  labels[suite] = { rows, docs, corpus: hash(dataset), labels: hash(queries) }
}
assert.ok(titles(newDocs.documents).every(x => !oldTitles.has(x)), '题干与旧集重复')
assert.ok(newQueries.every(q => !oldQuestions.has(normal(q.question))), '查询与旧集重复')
const dev = new Set(labels.dev.rows.flatMap(q => parts[q.id]).filter(Boolean))
assert.ok(labels.test.rows.flatMap(q => parts[q.id]).every(x => !dev.has(x)), '开发集和留出集共享目标来源')
console.log('题库、划分、锚点、子问来源及跨集去重检查通过')
if (process.argv.includes('--labels-only')) process.exit(0)

const out = process.argv[2] ? resolve(process.argv[2]) : join(base, 'runs')
const reviewsPath = process.argv[2] ? join(out, 'reviews.json') : join(base, 'reviews.json')
const reviews = existsSync(reviewsPath) ? file(reviewsPath) : null
if (!process.argv[2]) assert.ok(reviews, '缺少逐条复核结果')
const key = c => c.questionId + '/' + c.chunkNumber
const renumber = hits => hits.map((h, i) => ({ ...h, referenceNumber: i + 1 }))
const chunks = text => {
  const result = []
  for (let i = 0; i < text.length;) {
    let end = Math.min(text.length, i + 900)
    if (end < text.length && /[\uD800-\uDBFF]/.test(text[end - 1])) end--
    result.push(text.slice(i, end))
    if (end === text.length) break
    i = end - 100
    if (/[\uDC00-\uDFFF]/.test(text[i])) i++
  }
  return result
}
function checkPlan(q, docs, plan) {
  const groups = plan.parts
  const hits = plan.hits.candidates
  const name = q.id
  for (const { pool, scores, kept } of groups) {
    assert.equal(pool.length, scores.length, name)
    assert.ok(pool.length <= 6 && scores.every(Number.isFinite), name)
    assert.equal(unique(pool.map(key)).length, pool.length, name)
    for (const c of pool) {
      const d = docs.get(c.questionId)
      assert.ok(inScope(q, d) && chunks(d.text)[c.chunkNumber], name)
      if (c.method === 'FOCUS') assert.equal(c.questionId, q.focusQuestionId)
    }
    const ordered = pool.map((c, i) => ({ c, focus: c.method === 'FOCUS', s: scores[i] }))
      .filter(x => x.focus || x.s >= -1)
      .sort((a, b) => Number(b.focus) - Number(a.focus) || b.s - a.s)
    assert.deepEqual(kept, renumber(ordered.map(x => x.c)), name)
  }
  const combined = []
  for (let depth = 0; depth < 6; depth++) {
    for (const group of groups) {
      const item = group.kept[depth]
      if (!item || combined.length >= 6 || combined.some(c => key(c) === key(item))) continue
      if (combined.filter(c => c.questionId === item.questionId).length < 2) combined.push(item)
    }
  }
  assert.deepEqual(hits, renumber(combined), name)
  assert.deepEqual(plan.refs, groups.map(g => g.kept.map(c => hits.findIndex(h => key(h) === key(c))).filter(i => i >= 0)), name)
  assert.equal(plan.hits.relevantQuestionsFound, gold(q).filter(id => hits.some(c => c.questionId === id)).length, name)
  assert.equal(plan.hits.evidenceChecksFound, q.checks.filter(a => hits.some(c => c.questionId === a.questionId &&
    chunks(docs.get(c.questionId).text)[c.chunkNumber].includes(a.anchor))).length, name)
}

function checkDraft(q, plan, draft, review) {
  const { generation: gen, audit } = draft
  const sources = plan.hits.candidates
  const complete = plan.refs.every(g => g.length > 0)
  if (!sources.length) assert.equal(gen.status, 'NO_HITS', q.id)
  else if (!complete) assert.equal(gen.status, 'PARTIAL', q.id)
  else assert.ok(['ANSWERED', 'REFUSED', 'ERROR'].includes(gen.status), q.id)
  assert.equal(gen.status === 'ANSWERED', !!audit, q.id)
  if (!audit) {
    assert.equal(review, undefined, q.id)
    if (gen.status === 'ERROR') assert.equal(gen.errorCode, 'RAG_INVALID_OUTPUT', q.id)
    return
  }
  assert.ok(['LOCAL', 'MODEL'].includes(audit.source))
  assert.ok(['SUPPORTED', 'CONTRADICTED', 'UNSUPPORTED', 'INCOMPLETE', 'INVALID_FORMULA', 'ERROR'].includes(audit.result))
  if (audit.source === 'LOCAL') assert.ok(!['SUPPORTED', 'ERROR'].includes(audit.result))
  const refs = gen.citations.map(s => Number(s.slice(1)) - 1)
  assert.ok(refs.length && refs.every(i => sources[i]))
  assert.deepEqual(unique(gen.answer.match(/\[S\d+\]/g)?.map(s => s.slice(1, -1)) ?? []).sort(),
    [...gen.citations].sort(), q.id)
  if (plan.parts.length > 1) {
    for (const [i, group] of plan.refs.entries()) {
      const part = gen.answer.split(new RegExp('(?:^|\\n)第[1-3]问 '))[i + 1]
      assert.ok(part && group.some(j => part.endsWith('[S' + (j + 1) + ']')), q.id)
    }
  }
  if (!reviews) return
  assert.equal(typeof review?.pass, 'boolean', q.id)
  assert.ok(review.reason?.trim(), q.id)
  const digest = createHash('sha256').update(JSON.stringify([gen.answer, gen.citations,
    refs.map(i => key(sources[i]))])).digest('hex')
  assert.equal(review.sha256, digest, '复核版本与草稿不一致 ' + q.id)
  if (review.pass) {
    assert.ok(q.checks.length, q.id)
    assert.equal(plan.hits.evidenceChecksFound, q.checks.length, q.id)
    assert.deepEqual(unique(refs.map(i => sources[i].questionId)).sort(), gold(q).sort(), q.id)
  }
}

function stats(rows) {
  const pos = rows.filter(x => x.q.checks.length)
  const neg = rows.filter(x => !x.q.checks.length)
  const count = (list, f) => list.filter(f).length
  const sum = (list, f) => list.reduce((n, item) => n + f(item), 0)
  const full = x => x.found === x.q.checks.length
  const multiple = pos.filter(x => gold(x.q).length > 1)
  const multi = pos.filter(x => ['双问', '三问', '多来源', '组合来源'].includes(x.q.category))
  const missing = neg.filter(x => x.q.category === '部分缺证')
  const noInfo = neg.filter(x => x.q.category !== '部分缺证')
  const costs = rows.flatMap(x => x.plan.parts.filter(p => p.pool.length))
  const bots = rows.filter(x => !['NO_HITS', 'PARTIAL'].includes(x.gen.status))
  const audits = rows.filter(x => x.checked && x.audit?.source === 'MODEL')
  const precision = x => x.plan.hits.relevantQuestionsFound / (unique(x.hits.map(c => c.questionId)).length || 1)
  const fields = {
    positive: pos.length, negative: neg.length, decomposed: count(rows, x => x.plan.parts.length > 1),
    any: count(pos, x => x.plan.hits.relevantQuestionsFound), first: count(pos, x => gold(x.q).includes(x.hits[0]?.questionId)),
    anchors: sum(pos, x => x.found), totalAnchors: sum(pos, x => x.q.checks.length),
    complete: count(pos, full), multiple: multiple.length, multipleComplete: count(multiple, full),
    multi: multi.length, multiComplete: count(multi, full),
    aligned: multi.some(x => x.aligned != null) ? count(multi, x => x.aligned) : null,
    macroPrecision: Number((sum(pos, precision) / pos.length).toFixed(6)),
    extraChunks: sum(pos, x => x.hits.filter(c => !gold(x.q).includes(c.questionId)).length),
    negativeHits: count(neg, x => x.hits.length), noInfoHits: count(noInfo, x => x.hits.length),
    partialHits: count(missing, x => x.hits.length), partialStop: count(missing, x => x.gen.status === 'PARTIAL'),
    visible: count(pos, x => x.visible), blocked: count(pos, x => x.blocked),
    positiveRefused: count(pos, x => x.refused), positiveError: count(pos, x => x.error),
    negativeVisible: count(neg, x => x.visible), negativeBlocked: count(neg, x => x.blocked),
    negativeRefused: count(neg, x => x.refused), negativeError: count(neg, x => x.error),
    negativeGenCalls: count(neg, x => !['NO_HITS', 'PARTIAL'].includes(x.gen.status)),
    partialVisible: count(missing, x => x.visible),
    rankCalls: costs.length, generationCalls: bots.length, verificationCalls: audits.length,
    localVetoes: count(rows, x => x.checked && x.audit?.source === 'LOCAL'),
    modelMillis: sum(costs, p => p.millis) + sum(bots, x => x.gen.millis) + sum(audits, x => x.audit.millis),
    chatTokens: bots.every(x => x.gen.inputTokens != null && x.gen.outputTokens != null) &&
      audits.every(x => x.audit.input != null && x.audit.output != null)
      ? sum(bots, x => x.gen.inputTokens + x.gen.outputTokens) + sum(audits, x => x.audit.input + x.audit.output)
      : null,
    rankTokens: costs.every(p => p.tokens != null) ? sum(costs, p => p.tokens) : null
  }
  if (reviews) Object.assign(fields, {
    passed: count(pos, x => x.pass), wrong: count(pos, x => x.visible && !x.pass),
    multiPassed: count(multi, x => x.pass), blockedCorrect: count(rows, x => x.blocked && x.review.pass),
    blockedWrong: count(rows, x => x.blocked && !x.review.pass),
    wrongOut: count(rows, x => x.visible && !x.pass),
    goodOut: count(rows, x => x.pass || (!x.q.checks.length && x.refused))
  })
  assert.equal(fields.positive, fields.visible + fields.blocked + fields.positiveRefused + fields.positiveError)
  assert.equal(fields.negative, fields.negativeVisible + fields.negativeBlocked + fields.negativeRefused + fields.negativeError)
  return fields
}

for (const [suite, label] of Object.entries(labels)) {
  const path = join(out, 'ranking', suite + '.json')
  const ap = join(out, 'answers', suite + '.json')
  const rank = file(path)
  const { rows, docs } = label
  assert.equal(rank.suite, suite)
  assert.equal(rank.corpus, label.corpus)
  assert.equal(rank.labels, label.labels)
  assert.equal(rank.embedding, 'sha256:06507c7b42688469c4e7298b0a1e16deff06caf291cf0a5b278c308249c3e439')
  assert.equal(rank.ranker, 'sha256:a43c7c9b11a4c1517e5bf95151960e1621d1b72f7a493364b01e386cf1aaa1d3')
  assert.equal(rank.topK, 6)
  assert.equal(rank.threshold, -1)
  assert.deepEqual(ids(rank.rows), ids(rows))
  const answers = file(ap)
  assert.equal(answers.suite, suite)
  assert.equal(answers.maxTokens, 256)
  assert.equal(answers.chat, 'sha256:626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d')
  assert.equal(answers.rankSha, hash(path))
  assert.deepEqual(ids(answers.rows), ids(rows))
  if (suite === 'v1' || suite === 'v2') {
    const group = suite === 'v1' ? 'legacy' : 'rerank-grounded'
    const history = file(join(base, '../expanded/runs', group, 'holdout.json')).results
    assert.deepEqual(history.map(r => r.query.id), ids(rows))
    const sameSources = history.filter((r, i) =>
      JSON.stringify(r.retrieval.HYBRID.candidates.map(key)) === JSON.stringify(rank.rows[i].before.hits.candidates.map(key)))
    const changed = history.filter((r, i) => r.generation.status !== answers.rows[i].before.generation.status)
    console.log(suite, '与上轮来源及顺序相同', sameSources.length, '生成状态变化', changed.length)
  }
  const cases = { A: [], B: [], C: [], D: [] }
  const reviewKeys = []
  for (const [i, q] of rows.entries()) {
    const r = rank.rows[i]
    const a = answers.rows[i]
    assert.equal(r.before.parts.length, 1)
    assert.equal(r.before.parts[0].question, q.question, q.id)
    assert.equal(!!r.split, !!a.split)
    if (r.split) {
      assert.ok(!q.focusQuestionId && [2, 3].includes(r.split.parts.length), q.id)
      assert.equal(normal(r.split.parts.map(p => p.question).join('')), normal(q.question), q.id)
    }
    for (const variant of r.split ? ['before', 'split'] : ['before']) {
      const k = q.id + '/' + variant
      checkPlan(q, docs, r[variant])
      checkDraft(q, r[variant], a[variant], reviews?.[suite][k])
      if (a[variant].audit) reviewKeys.push(k)
    }
    for (const [name, dest] of Object.entries(cases)) {
      const variant = 'BD'.includes(name) && r.split ? 'split' : 'before'
      const checked = 'CD'.includes(name)
      const plan = r[variant]
      const hits = plan.hits.candidates
      const { generation: gen, audit } = a[variant]
      const review = reviews?.[suite][q.id + '/' + variant]
      const visible = gen.status === 'ANSWERED' && (!checked || audit.result === 'SUPPORTED')
      const error = gen.status === 'ERROR' || (checked && audit?.result === 'ERROR')
      const refused = ['NO_HITS', 'PARTIAL', 'REFUSED'].includes(gen.status)
      const blocked = !visible && !error && !refused
      const aligned = ['dev', 'test'].includes(suite) && 'BD'.includes(name)
        ? plan.refs.length === parts[q.id].length && parts[q.id].every((id, j) => plan.refs[j].some(n => hits[n].questionId === id))
        : null
      dest.push({ q, plan, hits, gen, audit, review, checked, visible, error, refused, blocked, aligned,
        pass: visible && review?.pass, found: plan.hits.evidenceChecksFound })
    }
  }
  if (reviews) assert.deepEqual(Object.keys(reviews[suite]).sort(), reviewKeys.sort(), suite)
  console.log(suite, '实际有效草稿', reviewKeys.length)
  for (const [name, data] of Object.entries(cases)) console.log(suite, name, JSON.stringify(stats(data)))
  if (reviews) {
    for (const name of ['B', 'C', 'D']) {
      const changed = win => rows.filter((_, i) => !!cases.A[i].pass !== !!cases[name][i].pass && !!cases[name][i].pass === win)
      console.log(suite, name, '对比 A 新增通过', ids(changed(true)).join(','), '丢失通过', ids(changed(false)).join(','))
    }
  }
}
if (!reviews) console.log('新运行缺少语义复核，仅汇总可自动计算的指标。')
