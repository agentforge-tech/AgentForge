<template>
  <SchedulePageFrame title="调度看板">
    <template slot="actions"><el-button icon="el-icon-refresh" :loading="summaryLoading" @click="refresh">刷新</el-button></template>

    <div class="schedule-card">
      <div class="schedule-toolbar">
        <el-select v-model="query.queueResourceName" clearable filterable placeholder="筛选资源队列" @change="search"><el-option v-for="name in resourceOptions" :key="name" :label="name" :value="name" /></el-select>
        <el-select v-model="query.stage" clearable placeholder="筛选阶段" @change="search"><el-option v-for="stage in stageOptions" :key="stage.value" :label="stage.label" :value="stage.value" /></el-select>
        <el-input v-model.trim="query.jobId" clearable placeholder="Job ID" @keyup.enter.native="search" @clear="search" />
        <el-button type="primary" icon="el-icon-search" @click="search">查询</el-button>
        <el-button icon="el-icon-refresh" @click="reset">重置</el-button>
      </div>

      <div class="schedule-section-title">资源队列汇总<span class="schedule-section-title__tip">点击行筛选对应队列</span></div>
      <el-table v-loading="summaryLoading" :data="summary" border size="small" class="schedule-queue-summary__table" @row-click="selectResource">
        <el-table-column prop="queueResourceName" label="资源队列" min-width="200" show-overflow-tooltip />
        <el-table-column label="总计" width="90" align="center"><template slot-scope="scope">{{ scope.row.total || 0 }}</template></el-table-column>
        <el-table-column label="已落库待入队" width="130" align="center"><template slot-scope="scope">{{ scope.row.dbCount || 0 }}</template></el-table-column>
        <el-table-column label="内存队列中" width="120" align="center"><template slot-scope="scope">{{ scope.row.inQueueCount || 0 }}</template></el-table-column>
        <el-table-column label="已提交执行" width="120" align="center"><template slot-scope="scope">{{ scope.row.submittedCount || 0 }}</template></el-table-column>
        <el-table-column label="资源不足待重试" width="140" align="center"><template slot-scope="scope">{{ scope.row.noResourceCount || 0 }}</template></el-table-column>
      </el-table>
      <div v-if="!summaryLoading && !summary.length" class="schedule-empty">暂无队列记录。</div>
    </div>
  </SchedulePageFrame>
</template>

<script>
import { fetchScheduleJobQueueSummary } from '../../api/schedule'
import { JOB_QUEUE_STAGE_ITEMS } from './scheduleSupport'
import SchedulePageFrame from './SchedulePageFrame.vue'
import { unwrap } from './scheduleSupport'

export default {
  name: 'JobQueuePage',
  components: { SchedulePageFrame },
  data() {
    return {
      resourceOptions: [], summary: [], summaryLoading: false,
      query: { queueResourceName: '', stage: '', jobId: '' },
      stageOptions: JOB_QUEUE_STAGE_ITEMS
    }
  },
  created() { this.loadResourceOptions(); this.loadSummary() },
  methods: {
    async loadResourceOptions() {
      try {
        const result = await fetchScheduleJobQueueSummary({})
        const list = unwrap(result)
        this.resourceOptions = (Array.isArray(list) ? list : []).map((item) => item.queueResourceName).filter(Boolean)
      } catch (error) { this.resourceOptions = [] }
    },
    async loadSummary() {
      this.summaryLoading = true
      try {
        const result = await fetchScheduleJobQueueSummary({
          queueResourceName: this.query.queueResourceName || undefined,
          stage: this.query.stage === '' || this.query.stage === null ? undefined : this.query.stage,
          jobId: this.query.jobId || undefined
        })
        const list = unwrap(result)
        this.summary = Array.isArray(list) ? list : []
      } catch (error) { this.summary = []; this.$message.error(`加载队列汇总失败：${error.message}`) } finally { this.summaryLoading = false }
    },
    refresh() { this.loadResourceOptions(); this.loadSummary() },
    search() { this.loadSummary() },
    reset() { this.query = { queueResourceName: '', stage: '', jobId: '' }; this.loadSummary() },
    selectResource(row) {
      const name = row && row.queueResourceName
      if (!name) return
      this.query.queueResourceName = this.query.queueResourceName === name ? '' : name
      this.loadSummary()
    }
  }
}
</script>
