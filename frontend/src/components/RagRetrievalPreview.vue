<template>
  <div class="retrieval-preview">
    <el-button :loading="busy" :disabled="disabled || !question.trim()" data-testid="rag-preview" @click="run">预览关键词检索</el-button>
    <span class="preview-note">不调用模型，不消耗额度，不保存对话。预览当前输入；追问时请先取消“联系上一问题”。</span>
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="preview-gap" />
    <section v-if="result" data-testid="rag-preview-result" aria-live="polite">
      <p class="preview-note">当前范围 {{ result.questionCount }} 道题、{{ result.chunkCount }} 个片段，{{ result.matchedChunkCount }} 个片段命中关键词，展示前 {{ result.topK }} 个片段。耗时 {{ result.elapsedMillis }} 毫秒。</p>
      <p class="preview-note">检索词：{{ result.queryTerms.join('、') || '未提取到有效关键词' }}</p>
      <p v-if="!result.hits.length" class="preview-note">没有找到匹配片段。可调整关键词或科目范围；这不代表语义检索也没有资料。</p>
      <details v-for="(hit, position) in result.hits" :key="hit.questionId + '-' + hit.chunkNumber" class="preview-hit">
        <summary>{{ position + 1 }}. #{{ hit.questionId }} · {{ hit.subject }} · {{ hit.knowledgePoints.join(' / ') }}<span v-if="hit.focused">（指定错题）</span></summary>
        <p class="preview-note">命中词：{{ hit.matchedTerms.join('、') || '无；因指定错题入选' }}</p>
        <div class="preview-excerpt"><MathText :text="hit.excerpt" /></div>
        <p class="preview-note">关键词排名 {{ hit.keywordRank ?? '无' }} · BM25 {{ hit.keywordScore.toFixed(4) }} · 排序分数 {{ hit.rankingScore.toFixed(6) }}。分数用于排序，不代表正确率。</p>
        <el-button link type="primary" @click="router.push('/questions/' + hit.questionId)">查看完整错题 #{{ hit.questionId }}</el-button>
      </details>
      <p v-for="warning in result.warnings" :key="warning" class="preview-note">{{ warning }}</p>
    </section>
  </div>
</template>
<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { previewRagRetrieval } from '../api/rag'
import type { RagPreview } from '../types/rag'
import { normalizeApiError } from '../utils/api-error'
import MathText from './MathText.vue'

const props = defineProps<{ question: string; rootId?: number; reviewStatus?: string; focusQuestionId?: number; disabled?: boolean }>()
const router = useRouter()
const busy = ref(false)
const error = ref('')
const result = ref<RagPreview>()
let sequence = 0
function invalidate() { sequence += 1; result.value = undefined; error.value = ''; busy.value = false }
watch(() => [props.question, props.rootId, props.reviewStatus, props.focusQuestionId, props.disabled], invalidate)
async function run() {
  if (busy.value || props.disabled || !props.question.trim()) return
  const ticket = ++sequence
  busy.value = true; error.value = ''; result.value = undefined
  try {
    const response = await previewRagRetrieval({ question: props.question.trim(), rootId: props.rootId, reviewStatus: props.reviewStatus, focusQuestionId: props.focusQuestionId, topK: 5 })
    if (ticket === sequence) result.value = response
  } catch (cause) {
    if (ticket === sequence) error.value = normalizeApiError(cause).message
  } finally {
    if (ticket === sequence) busy.value = false
  }
}
onBeforeUnmount(invalidate)
</script>
<style scoped>
.retrieval-preview { border-top: 1px solid #e5eaf2; margin-top: 16px; padding-top: 16px; }
.preview-note { font-size: 13px; line-height: 1.8; color: var(--app-muted); overflow-wrap: anywhere; }
span.preview-note { display: block; margin-top: 8px; }
.preview-gap { margin-top: 12px; }
.preview-hit { border: 1px solid #dde5ef; border-radius: 8px; padding: 12px; margin: 12px 0; overflow-wrap: anywhere; }
.preview-hit summary { cursor: pointer; line-height: 1.8; }
.preview-excerpt { background: #f5f8fc; padding: 12px; line-height: 1.8; }
</style>
