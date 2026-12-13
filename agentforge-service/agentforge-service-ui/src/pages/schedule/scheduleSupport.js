export function unwrapResponse(result) {
  return result && Object.prototype.hasOwnProperty.call(result, 'data') ? result.data : result
}

export function readPage(result) {
  const page = unwrapResponse(result) || {}
  return {
    data: Array.isArray(page.data) ? page.data : [],
    total: Number(page.totalCount || 0),
    currentPage: Number(page.currentPage || 1),
    pageSize: Number(page.pageSize || 10)
  }
}

export function agentLabel(agent) {
  return agent && agent.name ? `${agent.name} (${agent.aid})` : (agent && agent.aid) || ''
}

export function periodLabel(conf) {
  return ({ minute: '分钟', hour: '小时', day: '天', week: '周', month: '月', custom: '自定义' })[conf && conf.displayType] || '自定义'
}

export function buildScheduleConf(form) {
  return JSON.stringify({ scheduleType: 1, cronType: 1, displayType: form.displayType, conf: form.cron })
}

export const unwrap = unwrapResponse
export const pageData = readPage

// 实例状态映射（与后端 JobStatusEnum 同步维护）：
// tag 为 el-tag 类型；failure 标记失败态（提交失败/运行失败/运行失败-服务重启）；rerunnable 与后端 canRerun 口径对齐。
export const JOB_STATUS_ITEMS = [
  { value: 0, label: '等待提交', tag: 'info' },
  { value: 2, label: '提交中', tag: 'info' },
  { value: 3, label: '提交成功', tag: 'info' },
  { value: 4, label: '运行中', tag: 'info' },
  { value: 5, label: '运行完成', tag: 'success', rerunnable: true },
  { value: 6, label: '提交失败', tag: 'danger', failure: true },
  { value: 7, label: '运行失败', tag: 'danger', failure: true, rerunnable: true },
  { value: 8, label: '已冻结', tag: 'warning', rerunnable: true },
  { value: 9, label: '运行失败-服务重启', tag: 'danger', failure: true, rerunnable: true }
]

export const JOB_FAILURE_STATUSES = JOB_STATUS_ITEMS.filter((item) => item.failure).map((item) => item.value)
export const JOB_RERUNNABLE_STATUSES = JOB_STATUS_ITEMS.filter((item) => item.rerunnable).map((item) => item.value)

const JOB_STATUS_MAP = JOB_STATUS_ITEMS.reduce((map, item) => { map[item.value] = item; return map }, {})

export function jobStatusTag(status) { return (JOB_STATUS_MAP[Number(status)] || {}).tag || 'info' }
export function isJobStatusFailure(status) { return JOB_FAILURE_STATUSES.includes(Number(status)) }
export function canRerunJobStatus(status) { return JOB_RERUNNABLE_STATUSES.includes(Number(status)) }

// 调度队列表阶段映射（与后端 JobQueueStageEnum 同步维护）。
export const JOB_QUEUE_STAGE_ITEMS = [
  { value: 0, label: '已落库待入队', tag: 'info' },
  { value: 1, label: '内存队列中', tag: 'warning' },
  { value: 2, label: '已提交执行', tag: 'success' },
  { value: 3, label: '资源不足待重试', tag: 'danger' }
]

const JOB_QUEUE_STAGE_MAP = JOB_QUEUE_STAGE_ITEMS.reduce((map, item) => { map[item.value] = item; return map }, {})

export function jobQueueStageTag(stage) { return (JOB_QUEUE_STAGE_MAP[Number(stage)] || {}).tag || 'info' }
export function jobQueueStageLabel(stage) { return (JOB_QUEUE_STAGE_MAP[Number(stage)] || {}).label || '未知' }
