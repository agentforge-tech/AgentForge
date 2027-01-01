import request, { getApiUrl, STREAM_TIMEOUT_MS } from './knowledgeRequest'

export function getCustomKnowledgeDocumentTree(knowledgeBaseId) {
  return request({
    url: `/api/knowledge/custom/document/tree/${knowledgeBaseId}`,
    method: 'get'
  })
}

export function addCustomKnowledgeDir(data) {
  return request({
    url: '/api/knowledge/custom/document/addDir',
    method: 'post',
    data
  })
}

export function addCustomKnowledgeDoc(data) {
  return request({
    url: '/api/knowledge/custom/document/addDoc',
    method: 'post',
    data
  })
}

export function updateCustomKnowledgeDoc(data) {
  return request({
    url: '/api/knowledge/custom/document/update',
    method: 'post',
    data
  })
}

export function moveCustomKnowledgeDocument(data) {
  return request({
    url: '/api/knowledge/custom/document/move',
    method: 'post',
    data
  })
}

export function getCustomKnowledgeDocDetail(knowledgeBaseId, documentId) {
  return request({
    url: `/api/knowledge/custom/document/detail/${documentId}`,
    method: 'get',
    params: {
      knowledgeBaseId
    }
  })
}

export function searchCustomKnowledgeDocuments(knowledgeBaseId, keyword, limit = 20) {
  return request({
    url: '/api/knowledge/custom/document/search',
    method: 'get',
    params: {
      knowledgeBaseId,
      keyword,
      limit
    }
  })
}

export function deleteCustomKnowledgeDoc(data) {
  return request({
    url: '/api/knowledge/custom/document/delete',
    method: 'post',
    data
  })
}

export function uploadKnowledgeDocumentImage(file, knowledgeBaseId, documentUuid, onUploadProgress) {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('knowledgeBaseId', knowledgeBaseId)
  formData.append('documentUuid', documentUuid)

  return request({
    url: '/api/knowledge/custom/document/uploadImage',
    method: 'post',
    data: formData,
    headers: {
      'Content-Type': 'multipart/form-data'
    },
    onUploadProgress
  }).then(res => res?.data || res || {})
}

export function createKnowledgeDocumentAttachmentDownloadTicket(visitUrl) {
  return request({
    url: '/api/file/download-ticket',
    method: 'post',
    params: { visitUrl }
  })
}

export function getKnowledgeDocumentAttachmentDownloadUrl(ticket) {
  return `${getApiUrl()}/api/file/download-by-ticket?ticket=${encodeURIComponent(ticket)}`
}

export function uploadKnowledgeDocumentRemoteImage(sourceUrl, knowledgeBaseId, documentUuid) {
  return request({
    url: '/api/knowledge/custom/document/uploadRemoteImage',
    method: 'post',
    data: {
      sourceUrl,
      knowledgeBaseId,
      documentUuid
    }
  }).then(res => res?.data || res || {})
}

export function exportCustomKnowledgeZip(knowledgeBaseId, options = {}) {
  return request({
    url: `/api/knowledge/custom/document/export/${knowledgeBaseId}`,
    method: 'get',
    responseType: 'blob',
    params: {
      downloadRemoteResources: options.downloadRemoteResources !== false
    }
  })
}

export function startCustomKnowledgeExport(knowledgeBaseId, options = {}) {
  return request({
    url: `/api/knowledge/custom/document/export/${knowledgeBaseId}/task`,
    method: 'post',
    params: {
      downloadRemoteResources: options.downloadRemoteResources !== false
    }
  })
}

export function getCustomKnowledgeExportProgress(taskId) {
  return request({
    url: `/api/knowledge/custom/document/export/progress/${taskId}`,
    method: 'get'
  })
}

export function createCustomKnowledgeExportDownloadTicket(taskId) {
  return request({
    url: `/api/knowledge/custom/document/export/download-ticket/${taskId}`,
    method: 'post'
  })
}

export function getCustomKnowledgeExportDownloadUrl(taskId, ticket) {
  return `${getApiUrl()}/api/knowledge/custom/document/export/download/${taskId}` +
    `?ticket=${encodeURIComponent(ticket)}`
}

export function importCustomKnowledgeZip(file, options = {}) {
  const formData = new FormData()
  formData.append('file', file)
  if (options.knowledgeBaseId) {
    formData.append('knowledgeBaseId', options.knowledgeBaseId)
  }
  if (options.knowledgeBaseName) {
    formData.append('knowledgeBaseName', options.knowledgeBaseName)
  }
  if (options.description) {
    formData.append('description', options.description)
  }
  return request({
    url: '/api/knowledge/custom/document/import',
    method: 'post',
    data: formData,
    timeout: STREAM_TIMEOUT_MS,
    suppressErrorMessage: true,
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  })
}

export function getCustomKnowledgeImportProgress(syncRecordId) {
  return request({
    url: `/api/knowledge/custom/document/import/progress/${syncRecordId}`,
    method: 'get'
  })
}
