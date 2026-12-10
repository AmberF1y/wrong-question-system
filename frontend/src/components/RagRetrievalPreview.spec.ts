import ElementPlus from 'element-plus'
import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import RagRetrievalPreview from './RagRetrievalPreview.vue'
import { previewRagRetrieval } from '../api/rag'
import type { RagPreview } from '../types/rag'

const router = vi.hoisted(() => ({ push: vi.fn() }))
vi.mock('vue-router', () => ({ useRouter: () => router }))
vi.mock('../api/rag', () => ({ previewRagRetrieval: vi.fn() }))
const result: RagPreview = {
  query: '链表反转', topK: 5, questionCount: 2, chunkCount: 3, matchedChunkCount: 1,
  queryTerms: ['链表', '反转'], elapsedMillis: 3, warnings: ['仅预览关键词，不调用模型'],
  hits: [{ questionId: 42, chunkNumber: 0, subject: '408', knowledgePoints: ['链表'],
    excerpt: '先保存 next，复杂度 $O(n)$', keywordScore: 2, rankingScore: .01639,
    keywordRank: 1, matchedTerms: ['链表'], focused: false }],
}
function view(props = {}) {
  return mount(RagRetrievalPreview, { props: { question: '链表反转', ...props }, global: { plugins: [ElementPlus] } })
}
describe('keyword retrieval preview', () => {
  beforeEach(() => { vi.resetAllMocks(); vi.mocked(previewRagRetrieval).mockResolvedValue(result) })
  it('only runs on demand and passes scope without creating a learning request', async () => {
    const wrapper = view({ rootId: 3, reviewStatus: 'ACTIVE', focusQuestionId: 42 })
    await flushPromises(); expect(previewRagRetrieval).not.toHaveBeenCalled()
    await wrapper.get('[data-testid="rag-preview"]').trigger('click'); await flushPromises()
    expect(previewRagRetrieval).toHaveBeenCalledWith({ question: '链表反转', rootId: 3, reviewStatus: 'ACTIVE', focusQuestionId: 42, topK: 5 })
    expect(wrapper.text()).toContain('不消耗额度'); expect(wrapper.text()).toContain('命中词：链表')
    expect(wrapper.find('.katex').exists()).toBe(true)
    await wrapper.findAll('button').find(b => b.text().includes('查看完整错题'))!.trigger('click')
    expect(router.push).toHaveBeenCalledWith('/questions/42'); wrapper.unmount()
  })
  it('disables blank input and unavailable actions', async () => {
    const wrapper = view({ question: '  ' })
    expect(wrapper.get('[data-testid="rag-preview"]').attributes('disabled')).toBeDefined()
    await wrapper.setProps({ question: '链表', disabled: true })
    expect(wrapper.get('[data-testid="rag-preview"]').attributes('disabled')).toBeDefined()
    expect(previewRagRetrieval).not.toHaveBeenCalled(); wrapper.unmount()
  })
  it('clears results when the question or scope changes', async () => {
    const wrapper = view(); await wrapper.get('[data-testid="rag-preview"]').trigger('click'); await flushPromises()
    expect(wrapper.find('[data-testid="rag-preview-result"]').exists()).toBe(true)
    await wrapper.setProps({ rootId: 9 })
    expect(wrapper.find('[data-testid="rag-preview-result"]').exists()).toBe(false)
    expect(previewRagRetrieval).toHaveBeenCalledTimes(1); wrapper.unmount()
  })
  it('ignores a late response from a previous question', async () => {
    let resolve!: (value: RagPreview) => void
    vi.mocked(previewRagRetrieval).mockReturnValueOnce(new Promise(r => { resolve = r }))
    const wrapper = view(); await wrapper.get('[data-testid="rag-preview"]').trigger('click')
    await wrapper.setProps({ question: '新问题' }); resolve(result); await flushPromises()
    expect(wrapper.find('[data-testid="rag-preview-result"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="rag-preview"]').attributes('disabled')).toBeUndefined(); wrapper.unmount()
  })
  it('shows a recoverable error and does not retry automatically', async () => {
    vi.mocked(previewRagRetrieval).mockRejectedValueOnce({ isAxiosError: true, response: { status: 500 } })
    const wrapper = view(); await wrapper.get('[data-testid="rag-preview"]').trigger('click'); await flushPromises()
    expect(previewRagRetrieval).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('请求处理失败，请稍后重试'); wrapper.unmount()
  })
  it('distinguishes no keyword match from a semantic conclusion and safely renders raw text', async () => {
    vi.mocked(previewRagRetrieval).mockResolvedValueOnce({ ...result, hits: [], queryTerms: [] })
    const wrapper = view(); await wrapper.get('[data-testid="rag-preview"]').trigger('click'); await flushPromises()
    expect(wrapper.text()).toContain('不代表语义检索也没有资料')
    vi.mocked(previewRagRetrieval).mockResolvedValueOnce({ ...result, hits: [{ ...result.hits[0]!, excerpt: '<img src=x onerror=alert(1)>', focused: true, matchedTerms: [], keywordRank: null }] })
    await wrapper.get('[data-testid="rag-preview"]').trigger('click'); await flushPromises()
    expect(wrapper.find('img').exists()).toBe(false); expect(wrapper.text()).toContain('因指定错题入选')
    expect(wrapper.text()).toContain('不代表正确率'); wrapper.unmount()
  })
})
