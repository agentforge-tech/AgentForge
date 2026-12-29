import test from 'node:test'
import assert from 'node:assert/strict'

import {
  buildKnowledgeUpsertPayload,
  collectCheckedDocUuids,
  filterKnowledgeList,
  findTreeNode,
  formatKnowledgeTime,
  knowledgeInitial,
  knowledgeTypeLabel,
  parseYuqueConfig
} from '../src/utils/knowledge.js'

const LIST = [
  { id: 1, name: '产品手册库', type: 'CUSTOM' },
  { id: 2, name: '研发规范', type: 'YUQUE' },
  { id: 3, name: 'API 文档', type: 'CUSTOM' }
]

test('knowledgeTypeLabel 区分自定义与语雀', () => {
  assert.equal(knowledgeTypeLabel('YUQUE'), '语雀知识库')
  assert.equal(knowledgeTypeLabel('CUSTOM'), '自定义知识库')
  // 未知类型按自定义兜底，避免列表出现空标签
  assert.equal(knowledgeTypeLabel('UNKNOWN'), '自定义知识库')
})

test('knowledgeInitial 生成头像首字母', () => {
  assert.equal(knowledgeInitial('产品手册'), '产')
  assert.equal(knowledgeInitial('  api docs '), 'A')
  assert.equal(knowledgeInitial(''), 'K')
  assert.equal(knowledgeInitial(null), 'K')
})

test('filterKnowledgeList 支持关键词与类型组合筛选', () => {
  assert.equal(filterKnowledgeList(LIST, '', 'all').length, 3)
  assert.deepEqual(filterKnowledgeList(LIST, '文档', 'all').map((i) => i.id), [3])
  assert.deepEqual(filterKnowledgeList(LIST, '', 'YUQUE').map((i) => i.id), [2])
  assert.deepEqual(filterKnowledgeList(LIST, 'api', 'CUSTOM').map((i) => i.id), [3])
  // 关键词大小写不敏感
  assert.deepEqual(filterKnowledgeList(LIST, 'API', 'all').map((i) => i.id), [3])
  assert.equal(filterKnowledgeList(LIST, '不存在', 'all').length, 0)
})

test('filterKnowledgeList 对空输入安全', () => {
  assert.deepEqual(filterKnowledgeList(null, 'x', 'all'), [])
  assert.deepEqual(filterKnowledgeList(undefined, '', ''), [])
})

test('formatKnowledgeTime 处理合法与非法时间', () => {
  assert.equal(formatKnowledgeTime(null), '—')
  assert.equal(formatKnowledgeTime(''), '—')
  const formatted = formatKnowledgeTime('2026-12-28T09:05:00')
  assert.match(formatted, /^2026-12-28 \d{2}:\d{2}$/)
  // 非法时间原样返回，避免页面出现 Invalid Date
  assert.equal(formatKnowledgeTime('not-a-date'), 'not-a-date')
})

test('parseYuqueConfig 容错解析', () => {
  assert.deepEqual(parseYuqueConfig('{"url":"https://a.yuque.com/x","token":"t"}'), {
    url: 'https://a.yuque.com/x',
    token: 't'
  })
  assert.deepEqual(parseYuqueConfig({ url: 'u' }), { url: 'u' })
  assert.deepEqual(parseYuqueConfig(''), {})
  assert.deepEqual(parseYuqueConfig(null), {})
  assert.deepEqual(parseYuqueConfig('坏数据'), {})
  assert.deepEqual(parseYuqueConfig('[1,2]'), {})
})

test('buildKnowledgeUpsertPayload 自定义知识库无需语雀配置', () => {
  const payload = buildKnowledgeUpsertPayload({
    title: '  我的知识库  ',
    description: 'desc',
    type: 'CUSTOM'
  })
  assert.equal(payload.title, '我的知识库')
  assert.equal(payload.type, 'CUSTOM')
  assert.equal(payload.isPublic, 0)
  assert.equal(payload.id, null)
  assert.equal(payload.config, undefined)
})

test('buildKnowledgeUpsertPayload 语雀类型必须带 URL 与 Token', () => {
  const payload = buildKnowledgeUpsertPayload({
    id: 9,
    title: '语雀库',
    type: 'YUQUE',
    isPublic: 1,
    yuqueUrl: ' https://demo.yuque.com/books ',
    yuqueToken: ' token '
  })
  assert.equal(payload.id, 9)
  assert.equal(payload.isPublic, 1)
  assert.deepEqual(payload.config, {
    url: 'https://demo.yuque.com/books',
    token: 'token'
  })

  assert.throws(() => buildKnowledgeUpsertPayload({ title: 'a', type: 'YUQUE' }), /语雀 URL 与 Token/)
  assert.throws(
    () => buildKnowledgeUpsertPayload({ title: 'a', type: 'YUQUE', yuqueUrl: 'u' }),
    /语雀 URL 与 Token/
  )
})

const TREE = [
  {
    uuid: 'dir-1',
    type: 'DIR',
    title: '目录一',
    children: [
      { uuid: 'doc-1', type: 'DOC', title: '文档一', children: [] },
      { uuid: 'doc-2', type: 'DOC', title: '文档二', children: [] }
    ]
  },
  { uuid: 'doc-3', type: 'DOC', title: '文档三', children: [] }
]

test('findTreeNode 支持多层级查找', () => {
  assert.equal(findTreeNode(TREE, 'doc-2').title, '文档二')
  assert.equal(findTreeNode(TREE, 'dir-1').title, '目录一')
  assert.equal(findTreeNode(TREE, 'missing'), null)
  assert.equal(findTreeNode(null, 'doc-1'), null)
  assert.equal(findTreeNode(TREE, null), null)
})

test('collectCheckedDocUuids 只保留存在且为 DOC 的节点并去重', () => {
  const result = collectCheckedDocUuids(TREE, ['doc-1', 'dir-1', 'missing', 'doc-3', 'doc-1'])
  assert.deepEqual(result.sort(), ['doc-1', 'doc-3'])
  assert.deepEqual(collectCheckedDocUuids(TREE, []), [])
  assert.deepEqual(collectCheckedDocUuids(TREE, null), [])
})
