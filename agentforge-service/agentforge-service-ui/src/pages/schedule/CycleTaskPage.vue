<template>
  <SchedulePageFrame title="Agent周期任务">
    <template slot="actions"><el-button icon="el-icon-refresh" :loading="loading" @click="loadPage">刷新</el-button></template>

    <div class="schedule-card">
      <div class="schedule-toolbar">
        <el-select v-model="selectedAid" clearable filterable placeholder="筛选 Agent" @change="search"><el-option v-for="agent in agents" :key="agent.aid" :label="agent.name || '未命名 Agent'" :value="agent.aid" /></el-select>
        <el-date-picker
          v-model="query.commitRange"
          type="datetimerange"
          range-separator="至"
          start-placeholder="提交开始时间"
          end-placeholder="提交结束时间"
          value-format="yyyy-MM-dd HH:mm:ss"
          :default-time="['00:00:00', '23:59:59']"
          @change="search"
        />
        <el-button type="primary" icon="el-icon-search" @click="search">查询</el-button>
        <el-button icon="el-icon-refresh" @click="reset">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe class="schedule-table">
        <el-table-column type="index" label="序号" width="70" :index="indexMethod" />
        <el-table-column label="所属 Agent" min-width="200" show-overflow-tooltip><template slot-scope="scope">{{ getAgentName(scope.row.aid) }}</template></el-table-column>
        <el-table-column prop="taskName" label="任务名称" min-width="190" show-overflow-tooltip />
        <el-table-column label="调度周期" min-width="110"><template slot-scope="scope">{{ periodLabel(scope.row.scheduleConfObj) }}</template></el-table-column>
        <el-table-column label="调度状态" width="120"><template slot-scope="scope"><el-tag :type="Number(scope.row.scheduleType) === 1 ? 'warning' : 'success'" size="mini">{{ Number(scope.row.scheduleType) === 1 ? '已冻结' : '正常' }}</el-tag></template></el-table-column>
        <el-table-column prop="commitTime" label="提交时间" width="165" />
        <el-table-column label="操作" width="280" fixed="right">
          <template slot-scope="scope">
            <el-button type="text" @click="toggleTask(scope.row)">{{ Number(scope.row.scheduleType) === 1 ? '恢复' : '冻结' }}</el-button>
            <el-button type="text" @click="openInstances(scope.row)">查看实例</el-button>
            <el-button type="text" class="danger-text" @click="offlineTask(scope.row)">下线</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !rows.length" class="schedule-empty">暂无已提交的周期任务。</div>
      <div v-if="total > 0" class="schedule-pagination"><el-pagination background layout="total, sizes, prev, pager, next, jumper" :page-sizes="[10, 20, 50]" :page-size="page.pageSize" :current-page="page.currentPage" :total="total" @size-change="changePageSize" @current-change="changePage" /></div>
    </div>
  </SchedulePageFrame>
</template>

<script>
import { fetchAgents } from '../../api/agent'
import { fetchScheduleTasks, offlineScheduleTask, updateScheduleType } from '../../api/schedule'
import SchedulePageFrame from './SchedulePageFrame.vue'
import { pageData, periodLabel } from './scheduleSupport'

export default {
  name: 'CycleTaskPage',
  components: { SchedulePageFrame },
  data() { return { agents: [], selectedAid: '', rows: [], total: 0, page: { currentPage: 1, pageSize: 10 }, loading: false, query: { commitRange: [] } } },
  created() { this.loadAgents() },
  methods: {
    periodLabel,
    indexMethod(index) { return (this.page.currentPage - 1) * this.page.pageSize + index + 1 },
    async loadAgents() {
      try {
        const result = await fetchAgents({ page: 1, pageSize: 200 })
        this.agents = result && Array.isArray(result.data) ? result.data : []
        const routeAid = this.$route.query && this.$route.query.aid
        this.selectedAid = routeAid && this.agents.some((item) => item.aid === routeAid) ? routeAid : (this.agents[0] ? this.agents[0].aid : '')
        await this.loadPage()
      } catch (error) { this.$message.error(`加载 Agent 列表失败：${error.message}`) }
    },
    async loadPage() {
      this.loading = true
      try {
        const range = Array.isArray(this.query.commitRange) ? this.query.commitRange : []
        const timeParams = range.length === 2
          ? { startCommitTime: range[0], endCommitTime: range[1] }
          : {}
        const result = await fetchScheduleTasks({ currentPage: this.page.currentPage, pageSize: this.page.pageSize, aid: this.selectedAid || undefined, ...timeParams })
        const resultPage = pageData(result)
        this.rows = resultPage.data; this.total = resultPage.total; this.page.currentPage = resultPage.currentPage; this.page.pageSize = resultPage.pageSize
      } catch (error) { this.rows = []; this.total = 0; this.$message.error(`加载周期任务失败：${error.message}`) } finally { this.loading = false }
    },
    search() { this.page.currentPage = 1; this.loadPage() },
    reset() { this.query = { commitRange: [] }; this.page.currentPage = 1; this.loadPage() },
    changePageSize(size) { this.page.pageSize = size; this.page.currentPage = 1; this.loadPage() },
    changePage(value) { this.page.currentPage = value; this.loadPage() },
    getAgentName(aid) { const agent = this.agents.find((item) => item.aid === aid); return agent ? agent.name : (aid || '--') },
    async toggleTask(row) {
      const next = Number(row.scheduleType) === 1 ? 0 : 1
      try { await updateScheduleType(row.taskId, next); this.$message.success(next === 1 ? '周期任务已冻结' : '周期任务已恢复'); await this.loadPage() } catch (error) { this.$message.error(`更新周期任务失败：${error.message}`) }
    },
    async offlineTask(row) {
      try { await this.$confirm(`确认下线「${row.taskName || row.id}」吗？历史实例会保留。`, '下线确认', { type: 'warning' }); await offlineScheduleTask(row.id); this.$message.success('周期任务已下线'); await this.loadPage() } catch (error) { if (error !== 'cancel' && error !== 'close') this.$message.error(`下线失败：${error.message}`) }
    },
    openInstances(row) { this.$router.push({ path: '/schedule/cycle-instance', query: { aid: row.aid, taskId: row.id } }) }
  }
}
</script>
