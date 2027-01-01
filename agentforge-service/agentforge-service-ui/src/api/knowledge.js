import { buildQuery, request } from '../utils/request'

const KB_BASE = '/api/knowledge'
const CUSTOM_DOC_BASE = '/api/knowledge/custom/document'
const VECTOR_BASE = '/api/knowledge/vector-config'
const YUQUE_BASE = '/api/yuque'

// ---------- 知识库 ----------
export function listKnowledge() {
  return request(KB_BASE + '/list')
}

export function pageKnowledge(query = {}) {
  return request(KB_BASE + '/page', { method: 'POST', body: JSON.stringify(query) })
}

export function upsertKnowledge(payload) {
  return request(KB_BASE + '/upsert', { method: 'POST', body: JSON.stringify(payload) })
}

export function getKnowledgeInfo(id) {
  return request(KB_BASE + '/info/' + id)
}

export function getKnowledgeInfoBySlug(slug) {
  return request(KB_BASE + '/info/slug/' + encodeURIComponent(slug))
}

export function checkKnowledgeNameAvailable(name) {
  return request(KB_BASE + '/name/available' + buildQuery({ name }))
}

export function deleteKnowledge(id) {
  return request(KB_BASE + '/' + id, { method: 'DELETE' })
}

export function getKnowledgeOptions() {
  return request(KB_BASE + '/options')
}

export function getKnowledgeTree(id) {
  return request(KB_BASE + '/tree/' + id)
}

export function getYuqueKnowledgeTree(payload) {
  return request(KB_BASE + '/yuque/tree', { method: 'POST', body: JSON.stringify(payload) })
}

export function syncKnowledge(payload) {
  return request(KB_BASE + '/sync', { method: 'POST', body: JSON.stringify(payload) })
}

export function batchDeleteDocuments(knowledgeBaseId, documentIds) {
  return request(KB_BASE + '/documents/batchDelete', { method: 'POST', body: JSON.stringify({ knowledgeBaseId, documentIds }) })
}

export function combineMarkdown(payload) {
  return request(KB_BASE + '/documents/combineMarkdown', { method: 'POST', body: JSON.stringify(payload) })
}

export function getDocumentContentDetail(payload) {
  return request(KB_BASE + '/documents/contentDetail', { method: 'POST', body: JSON.stringify(payload) })
}

export function addMonitorSync(payload) {
  return request(KB_BASE + '/monitor/add', { method: 'POST', body: JSON.stringify(payload) })
}

export function removeMonitorSync(payload) {
  return request(KB_BASE + '/monitor/remove', { method: 'DELETE', body: JSON.stringify(payload) })
}

// ---------- 自定义知识库文档 ----------
export function getCustomDocumentTree(knowledgeBaseId) {
  return request(CUSTOM_DOC_BASE + '/tree/' + knowledgeBaseId)
}

export function addCustomDir(payload) {
  return request(CUSTOM_DOC_BASE + '/addDir', { method: 'POST', body: JSON.stringify(payload) })
}

export function addCustomDoc(payload) {
  return request(CUSTOM_DOC_BASE + '/addDoc', { method: 'POST', body: JSON.stringify(payload) })
}

export function updateCustomDoc(payload) {
  return request(CUSTOM_DOC_BASE + '/update', { method: 'POST', body: JSON.stringify(payload) })
}

export function moveCustomDocument(payload) {
  return request(CUSTOM_DOC_BASE + '/move', { method: 'POST', body: JSON.stringify(payload) })
}

export function getCustomDocDetail(knowledgeBaseId, documentId) {
  return request(CUSTOM_DOC_BASE + '/detail/' + documentId + buildQuery({ knowledgeBaseId }))
}

export function searchCustomDocuments(knowledgeBaseId, keyword, limit = 20) {
  return request(CUSTOM_DOC_BASE + '/search' + buildQuery({ knowledgeBaseId, keyword, limit }))
}

export function deleteCustomDoc(payload) {
  return request(CUSTOM_DOC_BASE + '/delete', { method: 'POST', body: JSON.stringify(payload) })
}

// ---------- 向量配置 ----------
export function getVectorConfig() {
  return request(VECTOR_BASE)
}

export function setVectorEnabled(enabled) {
  return request(VECTOR_BASE + '/enabled' + buildQuery({ enabled }), { method: 'POST' })
}

export function saveMilvusConfig(config) {
  return request(VECTOR_BASE + '/milvus', { method: 'POST', body: JSON.stringify(config) })
}

export function testMilvus() {
  return request(VECTOR_BASE + '/test-milvus', { method: 'POST' })
}

export function saveEmbeddingConfig(config, clearApiKey = false) {
  return request(VECTOR_BASE + '/embedding?clearApiKey=' + clearApiKey, {
    method: 'POST', body: JSON.stringify(config)
  })
}

export function testEmbedding(config, clearApiKey = false) {
  const path = VECTOR_BASE + '/test-embedding'
  if (!config) return request(path, { method: 'POST' })
  return request(path + buildQuery({ clearApiKey }), {
    method: 'POST', body: JSON.stringify(config)
  })
}

// ---------- 语雀 ----------
export function getYuqueKnowledgeBaseInfo(payload) {
  return request(YUQUE_BASE + '/getKnowledgeBaseInfo', { method: 'POST', body: JSON.stringify(payload) })
}

export function getYuqueSyncProgress(syncRecordId) {
  return request(YUQUE_BASE + '/syncProgress/' + syncRecordId)
}
