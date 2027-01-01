import { request, buildQuery } from '../utils/request'

export const getApiUrl = () => ''
export const STREAM_TIMEOUT_MS = 600000

// 对接 AgentForge 直接返回的 DTO，保留知识库组件的 response.data 约定。
export default async function knowledgeRequest({url, method, params, data, onUploadProgress, responseType, timeout}) {
  const path = url + buildQuery(params)
  if (data instanceof FormData) {
    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest()
      xhr.open(method, path)
      xhr.timeout = timeout || STREAM_TIMEOUT_MS
      if (onUploadProgress) xhr.upload.onprogress = onUploadProgress
      xhr.responseType = 'json'
      xhr.onload = () => {
        if (xhr.status >= 200 && xhr.status < 300) resolve({data: xhr.response})
        else {
          const error = new Error(xhr.response?.message || '上传失败')
          error.response = {status: xhr.status, data: xhr.response}
          reject(error)
        }
      }
      xhr.onerror = xhr.ontimeout = () => reject(new Error('上传失败或超时'))
      xhr.send(data)
    })
  }
  if (url.endsWith('/combineMarkdown') || url.endsWith('/batchTransfer') || url.includes('/download-ticket')) {
    const response = await fetch(path, {method, headers: {'Content-Type': 'application/json'}, body: JSON.stringify(data)})
    if (!response.ok) throw new Error('请求失败 ' + response.status)
    return {data: await response.text()}
  }
  if (responseType === 'blob') {
    const response = await fetch(path, {method})
    if (!response.ok) throw new Error('下载失败')
    return { data: await response.blob() }
  }
  const result = await request(path, {method, body: JSON.stringify(data)})
  return { data: result }
}
