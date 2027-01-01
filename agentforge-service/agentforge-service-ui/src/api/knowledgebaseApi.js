// knowledgebaseApi.js
import request from './knowledgeRequest'

// 获取知识库列表
export function listKnowledge(query) {
  return request({
    url: '/api/knowledge/list',
    method: 'get',
    params: query
  })
}

/**
 * 分页查询知识库列表
 * @param {Object} data 分页查询参数
 * @param {number} data.currentPage 当前页码
 * @param {number} data.pageSize 每页条数
 * @param {string} data.name 知识库名称（模糊查询）
 * @param {string} data.type 知识库类型
 * @param {number} data.isPublic 是否公开
 * @returns {Promise}
 */
export function queryKnowledgeBasePage(data) {
  return request({
    url: '/api/knowledge/page',
    method: 'post',
    data
  })
}

// 创建或更新知识库
export function upsertKnowledgeBase(data) {
  return request({
    url: '/api/knowledge/upsert',
    method: 'post',
    data
  })
}

// 获取知识库基本信息
export function getKnowledgeBaseInfo(knowledgeBaseId) {
  return request({
    url: `/api/knowledge/info/${knowledgeBaseId}`,
    method: 'get'
  })
}

// 根据稳定 slug 获取知识库基本信息
export function getKnowledgeBaseInfoBySlug(slug) {
  return request({
    url: `/api/knowledge/info/slug/${encodeURIComponent(slug)}`,
    method: 'get'
  })
}

// 检查知识库名称是否可用
export function checkKnowledgeBaseNameAvailable(name) {
  return request({
    url: '/api/knowledge/name/available',
    method: 'get',
    params: { name }
  })
}

// 获取知识库树形结构
export function getKnowledgeBaseTree(knowledgeBaseId) {
  return request({
    url: `/api/knowledge/tree/${knowledgeBaseId}`,
    method: 'get'
  })
}

// 获取语雀知识库树形结构
export function getYuQueKnowledgeTree(data) {
  return request({
    url: '/api/knowledge/yuque/tree',
    method: 'post',
    data
  })
}

// 同步文档接口
export function syncKnowledge(data) {
  return request({
    url: '/api/knowledge/sync',
    method: 'post',
    data
  })
}

// 获取知识库选项
export function getKnowledgeBaseOptions(params) {
  return request({
    url: '/api/knowledge/options',
    method: 'get',
    params
  })
}

// 删除知识库
export function deleteKnowledgeBase(knowledgeBaseId) {
  return request({
    url: `/api/knowledge/${knowledgeBaseId}`,
    method: 'delete'
  })
}

// 批量删除文档
export function batchDeleteDocuments(knowledgeBaseId, documentIds) {
    return request({
        url: '/api/knowledge/documents/batchDelete',
        method: 'post',
        data: {
            knowledgeBaseId,
            documentIds
        }
    })
}

// 新增监控同步
export function addMonitorSync(data) {
  return request({
    url: '/api/knowledge/monitor/add',
    method: 'post',
    data
  })
}

// 删除监控同步
export function removeMonitorSync(data) {
  return request({
    url: '/api/knowledge/monitor/remove',
    method: 'delete',
    data
  })
}

// 获取到合并之后的文档信息
export function getCombinedMarkdownContent(data) {
  return request({
    url: '/api/knowledge/documents/combineMarkdown',
    method: 'post',
    data
  })
}

// 获取当前选中文档中的第一篇同步内容详情
export function getKnowledgeDocumentContentDetail(data) {
  return request({
    url: '/api/knowledge/documents/contentDetail',
    method: 'post',
    data
  })
}
