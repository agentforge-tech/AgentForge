<template>
  <SchedulePageFrame title="Agent任务">
    <div class="agent-task-config-page">
      <div class="workbench-shell">
        <div class="workbench-toolbar">
          <div class="workbench-toolbar__label">Agent任务开发台</div>
          <div class="workbench-toolbar__actions">
            <el-button class="save-btn" :loading="saveLoading" @click="handleSave">保存</el-button>
            <el-button class="submit-btn" type="primary" :loading="submitLoading" @click="handleSubmit">提交</el-button>
          </div>
        </div>

        <div class="main-workbench" :class="{ 'main-workbench--no-selection': !currentTask }">
          <section class="task-list-panel">
            <div class="task-list-panel__header">
              <div class="task-list-panel__caption">
                <span>选择指定目标Agent</span>
                <el-tooltip v-if="selectedAid" content="前往Agent配置" placement="top" :open-delay="200">
                  <button class="agent-config-link" type="button" @click="goToAgentConfig">
                    <i class="el-icon-setting"></i>
                    <span>配置</span>
                  </button>
                </el-tooltip>
              </div>
              <el-select
                v-model="selectedAid"
                filterable
                clearable
                placeholder="请选择 Agent"
                class="agent-select"
                @change="handleAgentChange"
              >
                <el-option
                  v-for="item in agents"
                  :key="item.aid"
                  :label="item.name || '未命名 Agent'"
                  :value="item.aid"
                />
              </el-select>
              <el-button type="primary" plain icon="el-icon-plus" class="new-task-btn" :disabled="!selectedAid" @click="createTask">新建任务</el-button>
            </div>

            <div class="task-list-panel__section">
              <div class="task-list-panel__section-title">
                <span class="task-list-panel__section-name">
                  <i class="el-icon-folder-opened"></i>
                  <span>所有任务</span>
                </span>
                <span class="task-list-panel__count">{{ taskList.length }}</span>
              </div>
              <div v-if="!selectedAid" class="task-list-panel__empty">先选择 Agent，再查看任务目录。</div>
              <div v-else-if="taskLoading" class="task-list-panel__empty">任务加载中...</div>
              <div v-else-if="taskList.length === 0" class="task-list-panel__empty">当前 Agent 暂无任务，可先新建一个。</div>
              <div v-else class="task-list-scroll">
                <div
                  v-for="item in taskList"
                  :key="item.id"
                  class="task-item"
                  :class="{ active: currentTask && currentTask.id === item.id }"
                  @click="selectTask(item)"
                  @contextmenu.prevent="openTaskContextMenu($event, item)"
                >
                  <div class="task-item__main">
                    <span v-if="Number(item.isCommit) !== 1" class="task-item__commit-dot"></span>
                    <span class="task-item__icon"><i class="el-icon-document"></i></span>
                    <div class="task-item__info">
                      <div class="task-item__title">
                        <el-input
                          v-if="renamingTaskId === item.id"
                          :ref="'renameInput-' + item.id"
                          v-model="renameDraft"
                          size="mini"
                          maxlength="100"
                          class="task-item__rename-input"
                          @click.native.stop
                          @keyup.enter.native="confirmRenameTask"
                          @keyup.esc.native="cancelRenameTask"
                          @blur="confirmRenameTask"
                        />
                        <span v-else>{{ item.taskName || '未命名任务' }}</span>
                      </div>
                      <div class="task-item__meta">{{ item.modifyTime || item.createTime || '--' }}</div>
                    </div>
                  </div>
                </div>
                <div
                  v-if="taskContextMenu.visible"
                  class="task-context-menu"
                  :style="{ left: taskContextMenu.x + 'px', top: taskContextMenu.y + 'px' }"
                >
                  <button type="button" class="task-context-menu__item" @click="handleContextRename">重命名</button>
                  <button type="button" class="task-context-menu__item task-context-menu__item--danger" @click="handleContextDelete">删除</button>
                </div>
              </div>
            </div>
          </section>

          <section class="editor-panel">
            <template v-if="currentTask">
              <div class="editor-header">
                <div class="editor-header__breadcrumb">
                  <span class="editor-header__crumb">Agent任务</span>
                  <i class="el-icon-arrow-right"></i>
                  <span class="editor-header__crumb editor-header__crumb--active">{{ form.taskName || '未命名任务' }}</span>
                </div>
                <div class="editor-header__meta">
                  <span>Agent：{{ currentAgentName || '--' }}</span>
                  <span>任务ID：{{ form.id || '--' }}</span>
                </div>
              </div>
              <div class="editor-body">
                <el-form label-position="top" :model="form" class="editor-form">
                  <el-form-item class="editor-form-item editor-form-item--prompt">
                    <template slot="label">
                      <div class="prompt-label-row">
                        <span>目标描述 / Prompt</span>
                        <el-tooltip content="运行调试" placement="top" :open-delay="200">
                          <button class="run-debug-btn" type="button" :disabled="!selectedAid" @click="openDebugPanel">
                            <i class="el-icon-video-play"></i>
                            <span>运行</span>
                          </button>
                        </el-tooltip>
                      </div>
                    </template>
                    <el-input
                      v-model="form.pointDesc"
                      type="textarea"
                      :rows="22"
                      resize="none"
                      placeholder="请输入任务完整目标描述"
                      class="prompt-textarea"
                    />
                  </el-form-item>
                </el-form>
              </div>
            </template>
            <div v-else class="editor-empty">
              <i class="el-icon-document"></i>
              <p>请从左侧选择任务或新建任务</p>
            </div>
          </section>

          <section v-if="currentTask" class="property-panel" :class="{ 'property-panel--expanded': !!activeDetailTab }">
            <div class="property-panel__content">
              <div v-show="activeDetailTab === 'basic'" class="property-content">
                <div class="property-content__title">基础属性</div>
                <div class="property-content__body">
                  <div class="detail-item">
                    <span class="detail-label">Agent</span>
                    <span class="detail-value">{{ currentAgentName || '--' }}</span>
                  </div>
                  <div class="detail-item">
                    <span class="detail-label">任务ID</span>
                    <span class="detail-value">{{ form.id || '--' }}</span>
                  </div>
                  <div class="detail-item">
                    <span class="detail-label">创建人</span>
                    <span class="detail-value">{{ taskOwner }}</span>
                  </div>
                  <div class="detail-item">
                    <span class="detail-label">创建时间</span>
                    <span class="detail-value">{{ taskCreateTime }}</span>
                  </div>
                  <div class="detail-item">
                    <span class="detail-label">更新时间</span>
                    <span class="detail-value">{{ taskModifyTime }}</span>
                  </div>
                </div>
              </div>
              <div v-show="activeDetailTab === 'schedule'" class="property-content">
                <div class="property-content__title">调度属性</div>
                <div class="property-content__body">
                  <div class="schedule-switch-row">
                    <span class="schedule-switch-row__label">任务冻结</span>
                    <el-checkbox :value="form.scheduleType === 1" @change="handleTaskFreezeChange">冻结当前任务调度</el-checkbox>
                  </div>
                  <QuartzCronBuilder
                    :key="cronBuilderKey"
                    v-model="scheduleForm.conf"
                    :show-preview="false"
                    :show-generate-type="true"
                    :default-period="cronBuilderDefaultPeriod"
                    :default-generate-type="scheduleForm.scheduleType === 1 ? 'now' : 'tPlusOne'"
                    @change="handleCronBuilderChange"
                  />
                </div>
              </div>
            </div>
            <div class="property-panel__tabs">
              <button
                type="button"
                class="property-side-tab"
                :class="{ active: activeDetailTab === 'basic' }"
                @click="toggleDetailTab('basic')"
              >
                <i class="el-icon-s-grid"></i>
                <span>基础属性</span>
              </button>
              <button
                type="button"
                class="property-side-tab"
                :class="{ active: activeDetailTab === 'schedule' }"
                @click="toggleDetailTab('schedule')"
              >
                <i class="el-icon-date"></i>
                <span>调度属性</span>
              </button>
            </div>
          </section>
        </div>
      </div>

      <div v-if="debugPanelVisible" class="debug-immersive-overlay">
        <div class="debug-immersive-backdrop" @click="closeDebugPanel"></div>
        <div class="debug-immersive-container">
          <AgentDebugPanel
            v-if="debugPanelVisible && selectedAid"
            ref="debugChatPanel"
            :aid="selectedAid"
            :agent-name="currentAgentName || 'AgentForge'"
            :agent-avatar="currentAgentAvatar"
            :initial-input="debugInitialInput"
            :closable="true"
            class="debug-chat-panel"
            @close="closeDebugPanel"
          />
        </div>
      </div>
    </div>
  </SchedulePageFrame>
</template>

<script>
import { fetchAgents } from '../../api/agent'
import { deleteAgentScheduleTask, fetchAgentScheduleTasks, submitScheduleTask, upsertAgentScheduleTask } from '../../api/schedule'
import SchedulePageFrame from './SchedulePageFrame.vue'
import QuartzCronBuilder from './QuartzCronBuilder.vue'
import AgentDebugPanel from '../agents/AgentDebugPanel.vue'
import { unwrap } from './scheduleSupport'

function createDefaultScheduleForm() {
  return { scheduleType: 1, cronType: 1, displayType: 'day', conf: '' }
}
function createEmptyForm(aid = '') {
  return { id: null, aid, taskName: '', pointDesc: '', scheduleType: 0, isCommit: 0 }
}

export default {
  name: 'AgentTaskPage',
  components: { SchedulePageFrame, QuartzCronBuilder, AgentDebugPanel },
  data() {
    return {
      agents: [],
      selectedAid: '',
      initialTaskId: null,
      taskList: [],
      currentTask: null,
      form: createEmptyForm(),
      scheduleForm: createDefaultScheduleForm(),
      cronBuilderDefaultPeriod: 'day',
      cronBuilderKey: 0,
      activeDetailTab: '',
      renamingTaskId: null,
      renameDraft: '',
      taskContextMenu: { visible: false, x: 0, y: 0, task: null },
      taskLoading: false,
      deleteLoading: false,
      saveLoading: false,
      submitLoading: false,
      debugPanelVisible: false,
      debugInitialInput: ''
    }
  },
  computed: {
    currentAgent() {
      return this.agents.find((item) => item.aid === this.selectedAid) || null
    },
    currentAgentName() {
      const target = this.currentAgent
      return target ? target.name : ''
    },
    currentAgentAvatar() {
      const target = this.currentAgent
      return (target && target.avatar) || '/logo.png'
    },
    taskOwner() {
      const task = this.currentTask
      return (task && (task.username || task.userId)) || '--'
    },
    taskCreateTime() {
      return (this.currentTask && this.currentTask.createTime) || '--'
    },
    taskModifyTime() {
      return (this.currentTask && this.currentTask.modifyTime) || '--'
    }
  },
  watch: {
    currentTask(value) {
      if (!value) this.activeDetailTab = ''
    }
  },
  async created() {
    await this.loadAgents()
    const routeAid = this.$route.query && this.$route.query.aid
    const routeTaskId = this.$route.query && this.$route.query.taskId
    this.initialTaskId = routeTaskId ? Number(routeTaskId) : null
    if (routeAid && this.agents.some((item) => item.aid === routeAid)) {
      this.selectedAid = routeAid
    } else if (this.agents.length) {
      this.selectedAid = this.agents[0].aid
    }
    if (this.selectedAid) await this.fetchTaskList()
  },
  mounted() {
    document.addEventListener('click', this.closeTaskContextMenu)
  },
  beforeDestroy() {
    document.removeEventListener('click', this.closeTaskContextMenu)
    document.body.style.overflow = ''
  },
  methods: {
    async loadAgents() {
      try {
        const result = await fetchAgents({ page: 1, pageSize: 200 })
        this.agents = Array.isArray(result && result.data) ? result.data : []
      } catch (error) {
        this.$message.error(`加载 Agent 失败：${error.message}`)
      }
    },
    async handleAgentChange() {
      this.cancelRenameTask()
      this.currentTask = null
      this.form = createEmptyForm(this.selectedAid || '')
      this.scheduleForm = createDefaultScheduleForm()
      this.cronBuilderDefaultPeriod = 'day'
      this.cronBuilderKey += 1
      await this.fetchTaskList()
    },
    async fetchTaskList() {
      this.closeTaskContextMenu()
      if (!this.selectedAid) {
        this.taskList = []
        return
      }
      this.taskLoading = true
      try {
        const result = await fetchAgentScheduleTasks({ currentPage: 1, pageSize: 1000, aid: this.selectedAid })
        const pageResult = unwrap(result) || {}
        this.taskList = Array.isArray(pageResult.data) ? pageResult.data : []
        if (this.initialTaskId) {
          const matched = this.taskList.find((item) => Number(item.id) === this.initialTaskId)
          if (matched) this.selectTask(matched)
          this.initialTaskId = null
        }
      } catch (error) {
        this.$message.error(`加载任务失败：${error.message}`)
      } finally {
        this.taskLoading = false
      }
    },
    createTask() {
      this.cancelRenameTask()
      this.closeTaskContextMenu()
      this.currentTask = null
      this.form = createEmptyForm(this.selectedAid || '')
      this.scheduleForm = createDefaultScheduleForm()
      this.cronBuilderDefaultPeriod = 'day'
      this.cronBuilderKey += 1
      this.activeDetailTab = ''

      const tempTask = {
        id: 'new_' + Date.now(),
        aid: this.selectedAid,
        taskName: '',
        pointDesc: '',
        scheduleType: 0,
        isCommit: 0,
        createTime: '',
        modifyTime: ''
      }
      this.taskList.unshift(tempTask)
      this.currentTask = tempTask
      this.renamingTaskId = tempTask.id
      this.renameDraft = ''
      this.$nextTick(() => this.focusRenameInput(tempTask.id))
    },
    selectTask(task) {
      this.cancelRenameTask()
      this.closeTaskContextMenu()
      this.currentTask = task
      this.form = {
        id: task.id,
        aid: task.aid,
        taskName: task.taskName || '',
        pointDesc: task.pointDesc || '',
        scheduleType: Number(task.scheduleType || 0),
        isCommit: Number(task.isCommit || 0)
      }
      const conf = task.scheduleConfObj || {}
      this.scheduleForm = {
        scheduleType: conf.scheduleType == null ? 1 : Number(conf.scheduleType),
        cronType: conf.cronType == null ? 1 : Number(conf.cronType),
        displayType: conf.displayType || (conf.conf ? 'custom' : 'day'),
        conf: conf.conf || ''
      }
      this.cronBuilderDefaultPeriod = this.scheduleForm.displayType
      this.cronBuilderKey += 1
    },
    handleCronBuilderChange(payload) {
      this.scheduleForm.conf = payload.cron || ''
      this.scheduleForm.scheduleType = payload.generateType === 'now' ? 1 : 0
      this.scheduleForm.displayType = payload.period || 'day'
    },
    handleTaskFreezeChange(checked) {
      this.form.scheduleType = checked ? 1 : 0
    },
    openTaskContextMenu(event, task) {
      this.taskContextMenu = { visible: true, x: event.clientX, y: event.clientY, task }
    },
    closeTaskContextMenu() {
      this.taskContextMenu.visible = false
      this.taskContextMenu.task = null
    },
    async handleContextDelete() {
      const targetTask = this.taskContextMenu.task
      this.closeTaskContextMenu()
      if (targetTask) await this.handleDelete(targetTask)
    },
    handleContextRename() {
      const targetTask = this.taskContextMenu.task
      this.closeTaskContextMenu()
      if (!targetTask) return
      if (!this.currentTask || this.currentTask.id !== targetTask.id) this.selectTask(targetTask)
      this.renamingTaskId = targetTask.id
      this.renameDraft = targetTask.taskName || ''
      this.$nextTick(() => this.focusRenameInput(targetTask.id))
    },
    focusRenameInput(id) {
      const ref = this.$refs['renameInput-' + id]
      const input = Array.isArray(ref) ? ref[0] : ref
      if (!input) return
      if (typeof input.focus === 'function') input.focus()
      else if (input.$el) {
        const el = input.$el.querySelector('input')
        if (el) el.focus()
      }
    },
    cancelRenameTask() {
      if (this.renamingTaskId && String(this.renamingTaskId).startsWith('new_')) {
        const index = this.taskList.findIndex((item) => item.id === this.renamingTaskId)
        if (index !== -1) this.taskList.splice(index, 1)
        if (this.currentTask && this.currentTask.id === this.renamingTaskId) {
          this.currentTask = null
          this.form = createEmptyForm(this.selectedAid || '')
        }
      }
      this.renamingTaskId = null
      this.renameDraft = ''
    },
    confirmRenameTask() {
      if (this.renamingTaskId == null) return
      const nextName = (this.renameDraft || '').trim()
      if (!nextName && String(this.renamingTaskId).startsWith('new_')) {
        const index = this.taskList.findIndex((item) => item.id === this.renamingTaskId)
        if (index !== -1) this.taskList.splice(index, 1)
        if (this.currentTask && this.currentTask.id === this.renamingTaskId) {
          this.currentTask = null
          this.form = createEmptyForm(this.selectedAid || '')
        }
        this.cancelRenameTask()
        return
      }
      if (!nextName) {
        this.$message.warning('请输入任务名称')
        return
      }
      this.form.taskName = nextName
      if (this.currentTask && this.currentTask.id === this.renamingTaskId) this.currentTask.taskName = nextName
      const targetTask = this.taskList.find((item) => item.id === this.renamingTaskId)
      if (targetTask) targetTask.taskName = nextName
      this.renamingTaskId = null
      this.renameDraft = ''
    },
    toggleDetailTab(tabName) {
      this.activeDetailTab = this.activeDetailTab === tabName ? '' : tabName
    },
    buildScheduleConf() {
      return JSON.stringify({
        scheduleType: this.scheduleForm.scheduleType,
        cronType: this.scheduleForm.cronType,
        displayType: this.scheduleForm.displayType,
        conf: this.scheduleForm.conf
      })
    },
    validateForm() {
      if (!this.selectedAid) {
        this.$message.warning('请先选择 Agent')
        return false
      }
      if (!this.form.taskName || !this.form.taskName.trim()) {
        this.$message.warning('请输入任务名称')
        return false
      }
      if (!this.form.pointDesc || !this.form.pointDesc.trim()) {
        this.$message.warning('请输入目标描述 / Prompt')
        return false
      }
      if (!this.scheduleForm.conf || !this.scheduleForm.conf.trim()) {
        this.$message.warning('请输入调度cron表达式')
        return false
      }
      return true
    },
    async handleSave(options = {}) {
      const { silentSuccess = false } = options
      if (!this.validateForm()) return false
      this.saveLoading = true
      try {
        const taskId = this.form.id && String(this.form.id).startsWith('new_') ? null : this.form.id
        const result = await upsertAgentScheduleTask({
          id: taskId || undefined,
          aid: this.selectedAid,
          taskName: this.form.taskName.trim(),
          pointDesc: this.form.pointDesc.trim(),
          scheduleConf: this.buildScheduleConf(),
          scheduleType: this.form.scheduleType
        })
        this.form.id = Number(unwrap(result))
        if (!silentSuccess) this.$message.success('保存成功')
        await this.fetchTaskList()
        if (this.form.id) {
          const matched = this.taskList.find((item) => Number(item.id) === Number(this.form.id))
          if (matched) this.selectTask(matched)
        }
        return true
      } catch (error) {
        this.$message.error(`保存失败：${error.message}`)
        return false
      } finally {
        this.saveLoading = false
      }
    },
    async handleDelete(task = this.currentTask) {
      if (!task || !task.id || String(task.id).startsWith('new_')) {
        this.$message.warning('请先选择已保存的任务')
        return
      }
      try {
        await this.$confirm(`确认删除任务“${task.taskName || '未命名任务'}”吗？删除后会同步逻辑删除对应调度任务，历史实例会保留。`, '删除确认', {
          confirmButtonText: '确认删除',
          cancelButtonText: '取消',
          type: 'warning'
        })
      } catch (_error) {
        return
      }
      this.deleteLoading = true
      try {
        await deleteAgentScheduleTask(task.id)
        this.$message.success('删除成功')
        if (this.currentTask && this.currentTask.id === task.id) {
          this.currentTask = null
          this.form = createEmptyForm(this.selectedAid || '')
        }
        await this.fetchTaskList()
      } catch (error) {
        this.$message.error(`删除失败：${error.message}`)
      } finally {
        this.deleteLoading = false
      }
    },
    async handleSubmit() {
      try {
        await this.$confirm('确认提交当前任务吗？提交后将同步生成周期任务配置。', '提交确认', {
          confirmButtonText: '确认提交',
          cancelButtonText: '取消',
          type: 'warning'
        })
      } catch (_error) {
        return
      }
      const saved = await this.handleSave({ silentSuccess: true })
      if (!saved || !this.form.id) return
      this.submitLoading = true
      try {
        await submitScheduleTask(this.form.id)
        this.$message.success('提交成功，已同步到周期任务')
        await this.fetchTaskList()
        const matched = this.taskList.find((item) => Number(item.id) === Number(this.form.id))
        if (matched) this.selectTask(matched)
      } catch (error) {
        this.$message.error(`提交失败：${error.message}`)
      } finally {
        this.submitLoading = false
      }
    },
    openDebugPanel() {
      if (!this.selectedAid) {
        this.$message.warning('请先选择 Agent')
        return
      }
      this.debugInitialInput = (this.form.pointDesc || '').trim()
      this.debugPanelVisible = true
      document.body.style.overflow = 'hidden'
    },
    closeDebugPanel() {
      this.debugPanelVisible = false
      this.debugInitialInput = ''
      document.body.style.overflow = ''
    },
    goToAgentConfig() {
      if (!this.selectedAid) {
        this.$message.warning('请先选择 Agent')
        return
      }
      const agent = this.agents.find((item) => item.aid === this.selectedAid)
      if (!agent || !agent.id) {
        this.$message.error('未找到Agent信息')
        return
      }
      this.$router.push({ path: '/agents/config', query: { id: agent.id } })
    }
  }
}
</script>

<style lang="scss" scoped>
.agent-task-config-page {
  height: calc(100vh - 60px);
  min-height: 640px;
  background: #f5f7fb;
}

.workbench-shell {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: #f5f7fb;
}

.workbench-toolbar {
  height: 56px;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 18px;
  background: #fff;
  border: 1px solid #e8edf5;
  border-bottom: none;
}

.workbench-toolbar__label {
  font-size: 13px;
  font-weight: 600;
  color: #2f6feb;
}

.workbench-toolbar__actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.save-btn {
  color: #2f6feb;
  background: #eef5ff;
  border-color: #bcd7ff;
}

.submit-btn {
  background: #2f7cff;
  border-color: #2f7cff;
}

.main-workbench {
  display: grid;
  grid-template-columns: 260px minmax(0, 1fr) 52px;
  flex: 1;
  min-height: 0;
  background: #f5f7fb;
  border: 1px solid #e8edf5;
  position: relative;
}

.main-workbench.main-workbench--no-selection {
  grid-template-columns: 260px minmax(0, 1fr);
}

.task-list-panel,
.editor-panel,
.property-panel {
  min-height: 0;
  background: #fff;
}

.task-list-panel {
  display: flex;
  flex-direction: column;
  border-right: 1px solid #e8edf5;
  background: #fbfcfe;
}

.task-list-panel__header {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px 10px 12px;
  border-bottom: 1px solid #e8edf5;
  background: #fff;
}

.task-list-panel__caption {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  font-weight: 600;
  color: #7b8aa3;
  letter-spacing: 0.2px;
}

.agent-config-link {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px 8px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: #2f7cff;
  font-size: 11px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
}

.agent-config-link:hover {
  background: rgba(47, 124, 255, 0.08);
}

.agent-config-link i {
  font-size: 12px;
}

.agent-select {
  width: 100%;
}

.new-task-btn {
  border-color: #bcd7ff;
  color: #2f6feb;
}

.task-list-panel__section {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 8px 6px 12px;
}

.task-list-panel__section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 6px;
  font-size: 12px;
  font-weight: 600;
  color: #526176;
}

.task-list-panel__section-name {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.task-list-panel__section-name i {
  color: #7b8aa3;
}

.task-list-panel__count {
  color: #9aa4b2;
  font-size: 11px;
}

.task-list-panel__empty {
  padding: 14px 6px;
  color: #909399;
  font-size: 12px;
}

.task-list-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  margin-top: 8px;
  padding-right: 2px;
  position: relative;
}

.task-list-scroll::before {
  content: '';
  position: absolute;
  left: 12px;
  top: 2px;
  bottom: 2px;
  width: 1px;
  background: #e7edf7;
}

.task-item {
  position: relative;
  min-height: 40px;
  padding: 5px 8px 5px 18px;
  border-radius: 4px;
  border: 1px solid transparent;
  background: transparent;
  cursor: pointer;
  transition: all 0.2s ease;
}

.task-item::before {
  content: '';
  position: absolute;
  left: 4px;
  top: 4px;
  bottom: 4px;
  width: 3px;
  border-radius: 999px;
  background: transparent;
}

.task-item::after {
  content: '';
  position: absolute;
  left: 12px;
  top: 20px;
  width: 6px;
  height: 1px;
  background: #dbe5f2;
}

.task-item:hover {
  background: #f8fbff;
}

.task-item.active {
  background: #eef5ff;
  border-color: #d7e6ff;
}

.task-item.active::before {
  background: #2f7cff;
}

.task-item__main {
  display: flex;
  align-items: center;
  gap: 6px;
}

.task-item__commit-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #2fb26b;
  box-shadow: 0 0 0 3px rgba(47, 178, 107, 0.12);
  flex: 0 0 auto;
}

.task-item__icon {
  width: 14px;
  height: 14px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #7b8aa3;
  font-size: 12px;
  margin-top: 1px;
  flex-shrink: 0;
}

.task-item.active .task-item__icon {
  color: #2f7cff;
}

.task-item__info {
  min-width: 0;
  flex: 1;
}

.task-item__title {
  font-size: 12px;
  font-weight: 500;
  color: #334155;
  line-height: 1.35;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.task-item__rename-input {
  width: 100%;
}

.task-item__rename-input ::v-deep .el-input__inner {
  height: 24px;
  line-height: 24px;
  padding: 0 8px;
  font-size: 12px;
  border-radius: 6px;
}

.task-item.active .task-item__title {
  color: #2f7cff;
  font-weight: 600;
}

.task-item__meta {
  margin-top: 1px;
  color: #9aa4b2;
  font-size: 10px;
  line-height: 1.2;
}

.task-context-menu {
  position: fixed;
  min-width: 116px;
  padding: 6px;
  border: 1px solid #dbe5f2;
  border-radius: 8px;
  background: #fff;
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.14);
  z-index: 2000;
}

.task-context-menu__item {
  width: 100%;
  height: 34px;
  border: none;
  border-radius: 6px;
  background: transparent;
  text-align: left;
  padding: 0 10px;
  font-size: 13px;
  color: #334155;
  cursor: pointer;
}

.task-context-menu__item:hover {
  background: #f8fbff;
}

.task-context-menu__item--danger {
  color: #d14343;
}

.task-context-menu__item--danger:hover {
  background: #fff3f3;
}

.editor-panel {
  display: flex;
  flex-direction: column;
  background: #fff;
}

.editor-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #909399;
}

.editor-empty i {
  font-size: 48px;
  margin-bottom: 16px;
  color: #c0c4cc;
}

.editor-empty p {
  font-size: 14px;
  margin: 0;
}

.editor-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 52px;
  padding: 0 24px;
  border-bottom: 1px solid #e8edf5;
  background: #fbfdff;
}

.editor-header__breadcrumb {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  color: #7b8aa3;
  font-size: 13px;
}

.editor-header__crumb {
  white-space: nowrap;
}

.editor-header__crumb--active {
  color: #2f6feb;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
}

.editor-header__meta {
  display: inline-flex;
  align-items: center;
  gap: 18px;
  color: #9aa4b2;
  font-size: 12px;
  white-space: nowrap;
}

.editor-body {
  flex: 1;
  min-height: 0;
  padding: 20px 24px 24px;
  overflow-y: auto;
}

.editor-form {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.editor-form-item {
  margin-bottom: 16px;
}

.editor-form-item--prompt {
  flex: 1;
  display: flex;
  flex-direction: column;
}

.editor-form-item--prompt ::v-deep .el-form-item__content {
  flex: 1;
  display: flex;
}

.prompt-textarea {
  width: 100%;
}

.prompt-textarea ::v-deep .el-textarea__inner {
  min-height: calc(100vh - 300px) !important;
  height: 100%;
  resize: none;
  line-height: 1.7;
  font-size: 14px;
  border-radius: 8px;
  border-color: #d9e2f2;
  box-shadow: none;
}

.prompt-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.run-debug-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 12px;
  border: 1px solid #d7e6ff;
  border-radius: 6px;
  background: rgba(47, 124, 255, 0.08);
  color: #2f7cff;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.run-debug-btn:hover:not(:disabled) {
  background: rgba(47, 124, 255, 0.16);
  border-color: #2f7cff;
}

.run-debug-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.run-debug-btn i {
  font-size: 14px;
}

.property-panel {
  position: relative;
  display: flex;
  width: 52px;
  min-width: 52px;
  justify-content: flex-end;
  background: transparent;
}

.property-panel__content {
  position: absolute;
  top: 0;
  right: 52px;
  bottom: 0;
  width: 420px;
  min-height: 0;
  border-left: 1px solid #e8edf5;
  border-right: 1px solid #e8edf5;
  background: #fff;
  overflow: hidden;
  box-shadow: -8px 0 24px rgba(15, 23, 42, 0.08);
  opacity: 0;
  transform: translateX(12px);
  pointer-events: none;
  transition: opacity 0.2s ease, transform 0.2s ease;
  z-index: 3;
}

.property-panel--expanded .property-panel__content {
  opacity: 1;
  transform: translateX(0);
  pointer-events: auto;
}

.property-panel__tabs {
  width: 52px;
  border-left: 1px solid #e8edf5;
  background: #f8fafc;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  position: relative;
  z-index: 4;
}

.property-content {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.property-content__title {
  height: 52px;
  display: flex;
  align-items: center;
  padding: 0 20px;
  border-bottom: 1px solid #e8edf5;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}

.property-content__body {
  flex: 1;
  padding: 20px;
  overflow-y: auto;
}

.property-side-tab {
  position: relative;
  padding: 12px 4px;
  border: none;
  border-bottom: 1px solid #e8edf5;
  background: transparent;
  color: #7b8aa3;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.property-side-tab span {
  writing-mode: vertical-rl;
  text-orientation: mixed;
  font-size: 11px;
  letter-spacing: 0.5px;
}

.property-side-tab i {
  font-size: 13px;
}

.property-side-tab.active {
  background: #eef5ff;
  color: #2f7cff;
}

.property-side-tab.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 10px;
  bottom: 10px;
  width: 3px;
  border-radius: 999px;
  background: #2f7cff;
}

.schedule-switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
  padding: 10px 12px;
  border: 1px solid #e8edf5;
  border-radius: 10px;
  background: #f8fbff;
}

.schedule-switch-row__label {
  font-size: 13px;
  font-weight: 600;
  color: #344054;
}

.detail-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 0 0 16px;
  margin-bottom: 16px;
  border-bottom: 1px solid #f3f4f6;
}

.detail-label {
  font-size: 12px;
  color: #909399;
}

.detail-value {
  font-size: 14px;
  color: #303133;
  word-break: break-all;
}

.debug-immersive-overlay {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  align-items: center;
  justify-content: center;
}

.debug-immersive-backdrop {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.35);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
}

.debug-immersive-container {
  position: relative;
  width: calc(100% - 112px);
  max-width: 1120px;
  height: calc(100vh - 80px);
  padding: 12px;
  background: #f5f7fb;
  border-radius: 20px;
  box-shadow: 0 24px 64px rgba(15, 23, 42, 0.2);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  z-index: 1;
}

.debug-chat-panel {
  flex: 1;
  min-height: 0;
  height: 100%;
}

@media (max-width: 1440px) {
  .main-workbench {
    grid-template-columns: 220px minmax(0, 1fr) 52px;
  }

  .main-workbench.main-workbench--no-selection {
    grid-template-columns: 220px minmax(0, 1fr);
  }

  .property-panel__content {
    width: 380px;
  }
}

@media (max-width: 900px) {
  .main-workbench {
    grid-template-columns: 210px minmax(0, 1fr) 52px;
  }

  .main-workbench.main-workbench--no-selection {
    grid-template-columns: 210px minmax(0, 1fr);
  }

  .property-panel__content {
    width: min(320px, 55vw);
  }
}
</style>
