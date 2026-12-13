import { buildQuery, jsonBody, request } from '../utils/request'

export function fetchAgentScheduleTasks(payload) {
  return request('/api/schedule/agent-task/page', jsonBody(payload))
}

export function upsertAgentScheduleTask(payload) {
  return request('/api/schedule/agent-task/upsert', jsonBody(payload))
}

export function deleteAgentScheduleTask(id) {
  return request(`/api/schedule/agent-task/delete/${encodeURIComponent(id)}`, jsonBody())
}

export function fetchScheduleTasks(payload) {
  return request('/api/schedule/task/page', jsonBody(payload))
}

export function submitScheduleTask(taskId) {
  return request(`/api/schedule/task/submit/${encodeURIComponent(taskId)}`, jsonBody())
}

export function offlineScheduleTask(id) {
  return request(`/api/schedule/task/offline/${encodeURIComponent(id)}`, jsonBody())
}

export function updateScheduleType(taskId, scheduleType) {
  return request(`/api/schedule/task/schedule-type/${encodeURIComponent(taskId)}${buildQuery({ scheduleType })}`, jsonBody())
}

export function fetchScheduleJobs(payload) {
  return request('/api/schedule/job/page', jsonBody(payload))
}

export function fetchScheduleJobDetail(id) {
  return request(`/api/schedule/job/detail/${encodeURIComponent(id)}`)
}

export function fetchScheduleJobQueues(payload) {
  return request('/api/schedule/job-queue/page', jsonBody(payload))
}

export function fetchScheduleJobQueueSummary(payload) {
  return request('/api/schedule/job-queue/summary', jsonBody(payload))
}

export function rerunScheduleJob(id) {
  return request('/api/schedule/job/rerun', jsonBody({ id }))
}

export function fetchScheduleJobLog(jobId) {
  return request(`/api/schedule/job/log/${encodeURIComponent(jobId)}`)
}

export function buildImmediateScheduleJob(taskId) {
  return request(`/api/schedule/job/build-immediate/${encodeURIComponent(taskId)}`, jsonBody())
}
