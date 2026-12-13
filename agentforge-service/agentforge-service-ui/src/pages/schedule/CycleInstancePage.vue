<template>
  <SchedulePageFrame title="Agent周期实例">
    <template slot="actions"><el-button icon="el-icon-refresh" :loading="loading" @click="refresh">刷新</el-button></template>

    <div class="schedule-card">
      <div class="schedule-toolbar">
        <el-select v-model="selectedAid" clearable filterable placeholder="筛选 Agent" @change="handleAgentChange"><el-option v-for="agent in agents" :key="agent.aid" :label="agent.name || '未命名 Agent'" :value="agent.aid" /></el-select>
        <el-select v-model="query.taskId" clearable filterable placeholder="筛选周期任务" @change="search"><el-option v-for="task in taskOptions" :key="task.id" :label="task.taskName || `任务 ${task.id}`" :value="task.id" /></el-select>
        <el-select v-model="query.statuses" multiple collapse-tags clearable placeholder="筛选状态" @change="search"><el-option v-for="status in statusOptions" :key="status.value" :label="status.label" :value="status.value" /></el-select>
        <el-input v-model.trim="query.jobname" clearable placeholder="实例名称" @keyup.enter.native="search" @clear="search" />
        <div class="schedule-toolbar__break" aria-hidden="true"></div>
        <el-select v-model="query.timeField" placeholder="时间类型">
          <el-option label="开始时间" value="execStartTime" />
          <el-option label="结束时间" value="execEndTime" />
          <el-option label="计划时间" value="cycTime" />
        </el-select>
        <el-date-picker
          v-model="query.timeRange"
          type="datetimerange"
          range-separator="至"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          value-format="yyyy-MM-dd HH:mm:ss"
          :default-time="['00:00:00', '23:59:59']"
          @change="search"
        />
        <el-button type="primary" icon="el-icon-search" @click="search">查询</el-button>
        <el-button icon="el-icon-refresh" @click="reset">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe class="schedule-table">
        <el-table-column type="index" label="序号" width="70" :index="indexMethod" />
        <el-table-column label="所属 Agent" min-width="180" show-overflow-tooltip><template slot-scope="scope">{{ getAgentName(scope.row.aid) }}</template></el-table-column>
        <el-table-column label="任务名称" min-width="190" show-overflow-tooltip><template slot-scope="scope">{{ getTaskName(scope.row.taskId) }}</template></el-table-column>
        <el-table-column label="实例名称" min-width="300" show-overflow-tooltip>
          <template slot-scope="scope">
            <el-link type="primary" :underline="false" @click="openDetail(scope.row)">{{ scope.row.jobName || '--' }}</el-link>
          </template>
        </el-table-column>
        <el-table-column prop="cycTime" label="计划时间" width="180" />
        <el-table-column label="状态" width="110"><template slot-scope="scope"><el-tag :type="statusType(scope.row.status)" size="mini">{{ scope.row.statusDesc || '未知' }}</el-tag></template></el-table-column>
        <el-table-column prop="execStartTime" label="开始时间" width="165" />
        <el-table-column prop="execEndTime" label="结束时间" width="165" />
        <el-table-column label="操作" width="250" fixed="right">
          <template slot-scope="scope">
            <el-button v-if="scope.row.applicationId" type="text" @click="openTrace(scope.row)">查看 Trace</el-button>
            <el-button v-if="scope.row.execStartTime && scope.row.execEndTime" type="text" @click="showLog(scope.row)">运行结果</el-button>
            <el-button v-if="canRerun(scope.row.status)" type="text" @click="rerun(scope.row)">重跑</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !rows.length" class="schedule-empty">暂无周期实例。</div>
      <div v-if="total > 0" class="schedule-pagination"><el-pagination background layout="total, sizes, prev, pager, next, jumper" :page-sizes="[10, 20, 50]" :page-size="page.pageSize" :current-page="page.currentPage" :total="total" @size-change="changePageSize" @current-change="changePage" /></div>
    </div>

    <el-dialog :visible.sync="logDialog.visible" title="周期实例运行结果" width="880px">
      <div v-loading="logDialog.loading" class="schedule-log">
        <MarkdownView v-if="logDialog.markdown" :content="logDialog.markdown" class="schedule-log__markdown" />
        <pre v-else-if="logDialog.content">{{ logDialog.content }}</pre>
        <div v-else class="schedule-empty">暂无运行结果</div>
      </div>
      <span slot="footer"><el-button @click="logDialog.visible = false">关闭</el-button></span>
    </el-dialog>

    <el-drawer title="周期实例详情" :visible.sync="detailDrawer.visible" direction="rtl" size="440px">
      <div v-loading="detailDrawer.loading" class="schedule-detail">
        <el-descriptions v-if="detailDrawer.data" :column="1" border size="small">
          <el-descriptions-item label="Job ID">{{ detailDrawer.data.jobId || '--' }}</el-descriptions-item>
          <el-descriptions-item label="实例名称">{{ detailDrawer.data.jobName || '--' }}</el-descriptions-item>
          <el-descriptions-item label="所属任务名称">{{ detailDrawer.data.taskName || '--' }}</el-descriptions-item>
          <el-descriptions-item label="计划时间">{{ detailDrawer.data.cycTime || '--' }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusType(detailDrawer.data.status)" size="mini">{{ detailDrawer.data.statusDesc || '未知' }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="开始时间">{{ detailDrawer.data.execStartTime || '--' }}</el-descriptions-item>
          <el-descriptions-item label="结束时间">{{ detailDrawer.data.execEndTime || '--' }}</el-descriptions-item>
        </el-descriptions>
        <div v-else-if="!detailDrawer.loading" class="schedule-empty">暂无实例详情</div>
      </div>
    </el-drawer>
  </SchedulePageFrame>
</template>

<script>
import { fetchAgents } from '../../api/agent'
import { fetchScheduleJobDetail, fetchScheduleJobLog, fetchScheduleJobs, fetchScheduleTasks, rerunScheduleJob } from '../../api/schedule'
import MarkdownView from '../../components/MarkdownView.vue'
import { JOB_STATUS_ITEMS, canRerunJobStatus, jobStatusTag } from './scheduleSupport'
import SchedulePageFrame from './SchedulePageFrame.vue'
import { pageData, unwrap } from './scheduleSupport'

export default {
  name: 'CycleInstancePage',
  components: { SchedulePageFrame, MarkdownView },
  data() {
    return {
      agents: [], selectedAid: '', taskOptions: [], rows: [], total: 0, loading: false,
      page: { currentPage: 1, pageSize: 10 },
      query: { taskId: '', statuses: [], jobname: '', timeField: 'execStartTime', timeRange: [] },
      statusOptions: JOB_STATUS_ITEMS,
      logDialog: { visible: false, loading: false, content: '' },
      detailDrawer: { visible: false, loading: false, data: null }
    }
  },
  created() { this.loadAgents() },
  methods: {
    indexMethod(index) { return (this.page.currentPage - 1) * this.page.pageSize + index + 1 },
    async loadAgents() {
      try {
        const result = await fetchAgents({ page: 1, pageSize: 200 })
        this.agents = result && Array.isArray(result.data) ? result.data : []
        const routeAid = this.$route.query && this.$route.query.aid
        this.selectedAid = routeAid && this.agents.some((item) => item.aid === routeAid) ? routeAid : (this.agents[0] ? this.agents[0].aid : '')
        this.query.taskId = this.$route.query && this.$route.query.taskId ? Number(this.$route.query.taskId) : ''
        await this.loadTaskOptions(); await this.loadPage()
      } catch (error) { this.$message.error(`加载 Agent 列表失败：${error.message}`) }
    },
    async loadTaskOptions() {
      try { const result = await fetchScheduleTasks({ currentPage: 1, pageSize: 200, aid: this.selectedAid || undefined }); this.taskOptions = pageData(result).data } catch (error) { this.taskOptions = [] }
    },
    async loadPage() {
      this.loading = true
      try {
        const range = Array.isArray(this.query.timeRange) ? this.query.timeRange : []
        const timeParams = range.length === 2
          ? { timeField: this.query.timeField, startTime: range[0], endTime: range[1] }
          : {}
        const result = await fetchScheduleJobs({ currentPage: this.page.currentPage, pageSize: this.page.pageSize, aid: this.selectedAid || undefined, taskId: this.query.taskId || undefined, statuses: this.query.statuses.length ? this.query.statuses : undefined, jobname: this.query.jobname || undefined, ...timeParams })
        const resultPage = pageData(result)
        this.rows = resultPage.data; this.total = resultPage.total; this.page.currentPage = resultPage.currentPage; this.page.pageSize = resultPage.pageSize
      } catch (error) { this.rows = []; this.total = 0; this.$message.error(`加载周期实例失败：${error.message}`) } finally { this.loading = false }
    },
    async refresh() { await this.loadTaskOptions(); await this.loadPage() },
    async handleAgentChange() { this.query.taskId = ''; this.page.currentPage = 1; await this.loadTaskOptions(); await this.loadPage() },
    search() { this.page.currentPage = 1; this.loadPage() },
    reset() { this.query = { taskId: '', statuses: [], jobname: '', timeField: 'execStartTime', timeRange: [] }; this.page.currentPage = 1; this.loadPage() },
    changePageSize(size) { this.page.pageSize = size; this.page.currentPage = 1; this.loadPage() },
    changePage(value) { this.page.currentPage = value; this.loadPage() },
    getAgentName(aid) { const agent = this.agents.find((item) => item.aid === aid); return agent ? agent.name : (aid || '--') },
    getTaskName(taskId) { const task = this.taskOptions.find((item) => Number(item.id) === Number(taskId)); return task ? task.taskName : `任务 #${taskId || '--'}` },
    statusType(status) { return jobStatusTag(status) },
    canRerun(status) { return canRerunJobStatus(status) },
    openTrace(row) {
      // trace 按 memoryId（schedule_{jobId}）落库，优先传拆分后的 sessionId；
      // 同时携带 executionId，供 trace 页回退整串 applicationId 命中修复前按整串落库的旧数据。
      const applicationId = String(row.applicationId || '')
      const separatorIndex = applicationId.lastIndexOf('_')
      const sessionId = separatorIndex > 0 ? applicationId.slice(0, separatorIndex) : applicationId
      const executionId = separatorIndex > 0 ? applicationId.slice(separatorIndex + 1) : ''
      const query = { aid: row.aid, sessionId }
      if (executionId) query.executionId = executionId
      const { href } = this.$router.resolve({ path: '/agent-trace', query })
      window.open(href, '_blank')
    },
    async rerun(row) {
      try { await this.$confirm('确认重跑该周期实例吗？', '重跑确认', { type: 'warning' }); await rerunScheduleJob(row.id); this.$message.success('已提交重跑'); await this.loadPage() } catch (error) { if (error !== 'cancel' && error !== 'close') this.$message.error(`重跑失败：${error.message}`) }
    },
    async openDetail(row) {
      this.detailDrawer = { visible: true, loading: true, data: null }
      try {
        const result = await fetchScheduleJobDetail(row.id)
        this.detailDrawer.data = unwrap(result) || null
      } catch (error) {
        this.$message.error(`加载实例详情失败：${error.message}`)
      } finally {
        this.detailDrawer.loading = false
      }
    },
    async showLog(row) {
      this.logDialog = { visible: true, loading: true, content: '', markdown: '' }
      try {
        const result = await fetchScheduleJobLog(row.jobId)
        const content = String(unwrap(result) || '')
        this.logDialog.content = content
        this.logDialog.markdown = this.extractMarkdownRes(content)
      } catch (error) { this.logDialog.content = `读取运行结果失败：${error.message}` } finally { this.logDialog.loading = false }
    },
    // log_info 为 ScheduleJobRunResultVo 的 JSON（res 为 markdown 正文）；提取 res 走 markdown 渲染，
    // 非 JSON（如失败原因文本）或无 res 时回退原始文本展示。
    extractMarkdownRes(content) {
      if (!content || !content.trim().startsWith('{')) return ''
      try {
        const parsed = JSON.parse(content)
        const res = parsed && typeof parsed === 'object' ? parsed.res : null
        return typeof res === 'string' && res.trim() ? res : ''
      } catch (_error) { return '' }
    }
  }
}
</script>
