/**
 * 知识库前端纯逻辑工具（列表筛选、类型标签、时间格式化、语雀配置解析等）。
 *
 * 单独抽离便于在 Node 内置测试运行器中做单元测试，页面组件直接复用。
 */

/** 知识库类型中文名。 */
export function knowledgeTypeLabel(type) {
  return type === 'YUQUE' ? '语雀知识库' : '自定义知识库'
}

/** 知识库名称首字母头像。 */
export function knowledgeInitial(name) {
  return name ? String(name).trim().slice(0, 1).toUpperCase() : 'K'
}

/** 列表按关键词与类型筛选。 */
export function filterKnowledgeList(list, keyword, typeFilter) {
  const kw = String(keyword || '').trim().toLowerCase()
  return (list || []).filter((item) => {
    if (typeFilter && typeFilter !== 'all' && item.type !== typeFilter) return false
    if (kw && !(item.name || '').toLowerCase().includes(kw)) return false
    return true
  })
}

/** 时间格式化：yyyy-MM-dd HH:mm。 */
export function formatKnowledgeTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (isNaN(date.getTime())) return String(value)
  const pad = (n) => (n < 10 ? '0' + n : '' + n)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** 解析语雀 sourceConfig JSON，解析失败返回空对象。 */
export function parseYuqueConfig(sourceConfig) {
  if (!sourceConfig) return {}
  try {
    const parsed = typeof sourceConfig === 'string' ? JSON.parse(sourceConfig) : sourceConfig
    return parsed && typeof parsed === 'object' ? parsed : {}
  } catch (e) {
    return {}
  }
}

/** 构建知识库 upsert 请求；语雀类型需校验 URL 与 Token。 */
export function buildKnowledgeUpsertPayload(form) {
  const payload = {
    id: form.id || null,
    title: (form.title || '').trim(),
    description: form.description || '',
    type: form.type || 'CUSTOM',
    isPublic: form.isPublic == null ? 0 : form.isPublic
  }
  if (payload.type === 'YUQUE') {
    const url = (form.yuqueUrl || '').trim()
    const token = (form.yuqueToken || '').trim()
    if (!url || !token) {
      throw new Error('请填写语雀 URL 与 Token')
    }
    payload.config = { url, token }
  }
  return payload
}

/** 在文档树中按 uuid 查找节点。 */
export function findTreeNode(nodes, uuid) {
  if (!nodes || !uuid) return null
  for (const node of nodes) {
    if (node.uuid === uuid) return node
    const found = findTreeNode(node.children, uuid)
    if (found) return found
  }
  return null
}

/** 收集文档树中勾选的文档节点 uuid（type=DOC）。 */
export function collectCheckedDocUuids(treeData, checkedUuids) {
  const set = new Set(checkedUuids || [])
  return (checkedUuids || []).filter((uuid) => {
    const node = findTreeNode(treeData, uuid)
    return node && node.type === 'DOC'
  }).filter((uuid, index, array) => array.indexOf(uuid) === index && set.has(uuid))
}
