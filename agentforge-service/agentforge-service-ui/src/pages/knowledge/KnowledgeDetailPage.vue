<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>
    <AppSidebar />

    <main class="af-workspace">
      <header class="af-topbar">
        <div class="af-crumb">
          <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="navOpen = true" />
          <span>Agent组件</span><span class="af-crumb__sep">/</span>
          <span>知识库</span><span class="af-crumb__sep">/</span>
          <span class="af-crumb__current">{{ info.name || '知识库详情' }}</span>
        </div>
        <div class="af-topbar__actions">
          <el-button icon="el-icon-back" @click="$router.push('/knowledge')">返回列表</el-button>
          <el-button icon="el-icon-refresh" :disabled="treeLoading" @click="refreshTree">刷新</el-button>
        </div>
      </header>

      <section class="af-content kb-detail">
        <div class="kb-detail__cols">
          <!-- 左侧文档树 -->
          <aside class="kb-tree-panel">
            <div class="kb-panel-head">
              <b>{{ info.type === 'YUQUE' ? '已导入文档' : '文档目录' }}</b>
              <div v-if="info.type === 'CUSTOM'" class="kb-panel-actions">
                <el-button size="mini" icon="el-icon-folder-add" @click="openAddDialog('DIR')">目录</el-button>
                <el-button size="mini" type="primary" icon="el-icon-document-add" @click="openAddDialog('DOC')">文档</el-button>
              </div>
              <div v-else class="kb-panel-actions">
                <el-button size="mini" type="danger" :disabled="!checkedIds.length" @click="onBatchDelete">删除选中</el-button>
              </div>
            </div>
            <div v-loading="treeLoading" class="kb-tree-body">
              <el-tree
                v-if="treeData.length"
                ref="tree"
                :data="treeData"
                :props="treeProps"
                node-key="uuid"
                show-checkbox
                :expand-on-click-node="false"
                :default-expanded-keys="expandedKeys"
                @check="onTreeCheck"
                @node-click="onNodeClick"
              >
                <template slot="default" slot-scope="{ data }">
                  <span class="kb-node" :class="data.type === 'DOC' ? 'kb-node--doc' : 'kb-node--dir'">
                    <i :class="data.type === 'DOC' ? 'el-icon-document' : 'el-icon-folder'"></i>
                    <span class="kb-node__title" :title="data.title">{{ data.title }}</span>
                    <span v-if="data.synced" class="kb-node__badge kb-node__badge--synced">已同步</span>
                    <i
                      v-if="data.monitor"
                      class="el-icon-view kb-node__monitor"
                      title="监控中，点击取消"
                      @click.stop="onRemoveMonitor(data)"
                    ></i>
                    <template v-if="info.type === 'YUQUE' && data.type !== 'DOC'">
                      <i class="el-icon-plus kb-node__op" title="监控该目录(增量同步)" @click.stop="onAddMonitor(data)"></i>
                    </template>
                    <template v-if="info.type === 'CUSTOM' && info.type === 'CUSTOM'">
                      <i class="el-icon-delete kb-node__op kb-node__op--danger" title="删除" @click.stop="onDeleteNode(data)"></i>
                    </template>
                  </span>
                </template>
              </el-tree>
              <el-empty v-else description="暂无文档" :image-size="80" />
            </div>
          </aside>

          <!-- 右侧内容区 -->
          <section class="kb-main-panel">
            <!-- 自定义知识库文档编辑 -->
            <template v-if="info.type === 'CUSTOM'">
              <div v-if="!activeDoc" class="kb-empty-main">
                <el-empty description="请选择或新建一篇文档" :image-size="100" />
              </div>
              <template v-else>
                <div class="kb-editor-head">
                  <el-input v-model="activeDoc.title" class="kb-title-input" placeholder="文档标题" size="small" />
                  <span class="kb-editor-head__tip">{{ activeDoc.type === 'DOC' ? 'Markdown 正文' : '目录节点' }}</span>
                  <el-button size="small" type="primary" :loading="saving" @click="saveActiveDoc">
                    {{ activeDoc.type === 'DOC' ? '保存并同步' : '保存' }}
                  </el-button>
                </div>
                <el-input
                  v-if="activeDoc.type === 'DOC'"
                  v-model="activeDoc.content"
                  type="textarea"
                  class="kb-markdown-input"
                  placeholder="请输入 Markdown 内容"
                />
              </template>
            </template>

            <!-- 语雀同步控制 -->
            <template v-else>
              <div class="kb-yuque-panel">
                <div class="kb-yuque-head">
                  <b>语雀知识库同步</b>
                  <div class="kb-yuque-actions">
                    <el-button size="small" icon="el-icon-refresh" :loading="syncing" @click="startSync('FULL')">全量同步</el-button>
                    <el-button size="small" icon="el-icon-folder" :loading="syncing" @click="startSync('DIRECTORY')" :disabled="!checkedUuids.length">目录同步</el-button>
                    <el-button size="small" icon="el-icon-document" :loading="syncing" @click="startSync('DOCUMENT')" :disabled="!checkedDocUuids.length">文档同步</el-button>
                    <el-button size="small" icon="el-icon-link" @click="openYuqueTree">拉取最新目录</el-button>
                  </div>
                </div>
                <el-alert v-if="syncMessage" :title="syncMessage" type="info" :closable="false" show-icon />
                <div v-if="info.monitors && info.monitors.length" class="kb-monitor-list">
                  <span class="kb-monitor-list__label">自动监控目录：</span>
                  <el-tag v-for="m in info.monitors" :key="m.id" size="mini" closable @close="onRemoveMonitorByMonitor(m)">
                    {{ m.monitorDirctionName }}（{{ m.monitorUuid }}）
                  </el-tag>
                </div>
                <div class="kb-yuque-tip">全量/目录/文档同步提交后在后台执行，可重复点击刷新查看已导入文档；已监控目录会定时增量同步（定时任务默认关闭，可通过配置开启）。</div>
              </div>

              <el-dialog title="关联语雀知识库最新目录" :visible.sync="yuqueTreeVisible" width="640px">
                <div v-loading="yuqueTreeLoading" class="kb-yuque-tree-dialog">
                  <el-tree v-if="yuqueTreeData.length" :data="yuqueTreeData" :props="treeProps" node-key="uuid" show-checkbox default-expand-all @check="onYuqueTreeCheck">
                    <template slot="default" slot-scope="{ data }">
                      <span class="kb-node">
                        <i :class="data.type === 'DOC' ? 'el-icon-document' : 'el-icon-folder'"></i>
                        {{ data.title }}
                        <span v-if="data.synced" class="kb-node__badge kb-node__badge--synced">已导入</span>
                      </span>
                    </template>
                  </el-tree>
                  <el-empty v-else description="暂无语雀目录数据" :image-size="80" />
                </div>
                <span slot="footer">
                  <el-button @click="yuqueTreeVisible = false">关闭</el-button>
                  <el-button type="primary" :disabled="!selectedYuqueDirectoryUuids.length" :loading="syncing" @click="startSync('DIRECTORY')">同步选中目录</el-button>
                  <el-button type="success" :disabled="!selectedYuqueDocumentUuids.length" :loading="syncing" @click="startSync('DOCUMENT')">同步选中文档</el-button>
                </span>
              </el-dialog>
            </template>
          </section>
        </div>
      </section>
    </main>

    <el-dialog :visible.sync="addVisible" :title="addForm.type === 'DIR' ? '新建目录' : '新建文档'" width="480px">
      <el-form label-width="80px" @submit.native.prevent>
        <el-form-item label="名称" required>
          <el-input v-model.trim="addForm.title" placeholder="请输入名称" />
        </el-form-item>
        <el-form-item label="父目录">
          <el-input :value="addForm.parentUuid || '根目录'" disabled />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitAdd">确定</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import {
  addCustomDir,
  addCustomDoc,
  batchDeleteDocuments,
  deleteCustomDoc,
  getCustomDocDetail,
  getCustomDocumentTree,
  getKnowledgeInfo,
  getKnowledgeTree,
  getYuqueKnowledgeTree,
  addMonitorSync,
  removeMonitorSync,
  syncKnowledge,
  updateCustomDoc,
  getYuqueSyncProgress
} from '../../api/knowledge'
import { collectCheckedDocUuids, findTreeNode } from '../../utils/knowledge'

export default {
  name: 'KnowledgeDetailPage',
  components: { AppSidebar },
  data() {
    return {
      navOpen: false,
      knowledgeId: null,
      info: {},
      treeData: [],
      treeLoading: false,
      treeProps: { children: 'children', label: 'title' },
      expandedKeys: [],
      checkedNodes: [],
      checkedIds: [],
      checkedUuids: [],
      activeDoc: null,
      saving: false,
      addVisible: false,
      addForm: { type: 'DOC', title: '', parentUuid: null },
      syncing: false,
      syncMessage: '',
      yuqueTreeVisible: false,
      yuqueTreeLoading: false,
      yuqueTreeData: [],
      yuqueCheckedUuids: []
    }
  },
  computed: {
    checkedDocUuids() {
      return collectCheckedDocUuids(this.treeData, this.checkedUuids)
    },
    checkedDirectoryUuids() {
      return this.checkedUuids.filter((uuid, index, array) => {
        const node = findTreeNode(this.treeData, uuid)
        return node && node.type !== 'DOC' && array.indexOf(uuid) === index
      })
    },
    selectedYuqueDocumentUuids() {
      return collectCheckedDocUuids(this.yuqueTreeData, this.yuqueCheckedUuids)
    },
    selectedYuqueDirectoryUuids() {
      return this.yuqueCheckedUuids.filter((uuid, index, array) => {
        const node = findTreeNode(this.yuqueTreeData, uuid)
        return node && node.type !== 'DOC' && array.indexOf(uuid) === index
      })
    }
  },
  async created() {
    this.knowledgeId = Number(this.$route.params.id)
    await this.loadInfo()
    await this.refreshTree()
  },
  methods: {
    async loadInfo() {
      try {
        this.info = (await getKnowledgeInfo(this.knowledgeId)) || {}
      } catch (e) {
        this.$message.error('加载知识库信息失败：' + e.message)
      }
    },
    async refreshTree() {
      this.treeLoading = true
      try {
        const data = this.info.type === 'CUSTOM'
          ? await getCustomDocumentTree(this.knowledgeId)
          : await getKnowledgeTree(this.knowledgeId)
        this.treeData = Array.isArray(data) ? data : []
      } catch (e) {
        this.$message.error('加载文档树失败：' + e.message)
        this.treeData = []
      } finally {
        this.treeLoading = false
      }
    },
    findNode(nodes, uuid) {
      return findTreeNode(nodes, uuid)
    },
    onTreeCheck() {
      if (!this.$refs.tree) return
      const nodes = this.$refs.tree.getCheckedNodes()
      this.checkedNodes = nodes
      this.checkedIds = nodes.filter((n) => n.documentId && n.documentId !== -1).map((n) => n.documentId).filter((id, index, array) => array.indexOf(id) === index)
      this.checkedUuids = nodes.map((n) => n.uuid).filter((uuid, index, array) => uuid && array.indexOf(uuid) === index)
    },
    async onNodeClick(data) {
      if (this.info.type !== 'CUSTOM' || data.type !== 'DOC' || !data.documentId) {
        return
      }
      try {
        const detail = await getCustomDocDetail(this.knowledgeId, data.documentId)
        this.activeDoc = {
          documentId: data.documentId,
          uuid: data.uuid,
          title: detail.title,
          content: detail.content || '',
          type: data.type,
          parentUuid: detail.parentUuid
        }
      } catch (e) {
        this.$message.error('加载文档详情失败：' + e.message)
      }
    },
    openAddDialog(type) {
      const parent = this.pickParentUuid()
      this.addForm = { type, title: '', parentUuid: parent }
      this.addVisible = true
    },
    pickParentUuid() {
      const checking = this.$refs.tree ? this.$refs.tree.getCheckedNodes() : []
      const folder = checking.find((n) => n.type !== 'DOC')
      return folder ? folder.uuid : null
    },
    async submitAdd() {
      if (!this.addForm.title) {
        this.$message.warning('请输入名称')
        return
      }
      this.saving = true
      try {
        if (this.addForm.type === 'DIR') {
          await addCustomDir({ knowledgeBaseId: this.knowledgeId, title: this.addForm.title, parentUuid: this.addForm.parentUuid })
        } else {
          await addCustomDoc({ knowledgeBaseId: this.knowledgeId, title: this.addForm.title, parentUuid: this.addForm.parentUuid, content: '', originContent: '' })
        }
        this.$message.success('创建成功')
        this.addVisible = false
        await this.refreshTree()
      } catch (e) {
        this.$message.error('创建失败：' + e.message)
      } finally {
        this.saving = false
      }
    },
    async saveActiveDoc() {
      if (!this.activeDoc) return
      if (!this.activeDoc.title) {
        this.$message.warning('请输入文档标题')
        return
      }
      this.saving = true
      try {
        const updated = await updateCustomDoc({
          knowledgeBaseId: this.knowledgeId,
          documentId: this.activeDoc.documentId,
          title: this.activeDoc.title,
          content: this.activeDoc.content,
          originContent: this.activeDoc.content
        })
        this.activeDoc.title = updated.title
        this.$message.success('保存成功')
        await this.refreshTree()
      } catch (e) {
        this.$message.error('保存失败：' + e.message)
      } finally {
        this.saving = false
      }
    },
    async onDeleteNode(data) {
      try {
        await this.$confirm('确定删除「' + data.title + '」及其子节点吗？', '删除确认', { type: 'warning' })
      } catch (e) {
        return
      }
      try {
        await deleteCustomDoc({ knowledgeBaseId: this.knowledgeId, documentId: data.documentId })
        this.$message.success('删除成功')
        if (this.activeDoc && this.activeDoc.uuid === data.uuid) this.activeDoc = null
        await this.refreshTree()
      } catch (e) {
        this.$message.error('删除失败：' + e.message)
      }
    },
    async onBatchDelete() {
      if (!this.checkedIds.length) return
      try {
        await this.$confirm('确定删除选中的 ' + this.checkedIds.length + ' 个文档吗？', '删除确认', { type: 'warning' })
      } catch (e) {
        return
      }
      try {
        await batchDeleteDocuments(this.knowledgeId, this.checkedIds)
        this.$message.success('删除成功')
        await this.refreshTree()
      } catch (e) {
        this.$message.error('删除失败：' + e.message)
      }
    },
    async onAddMonitor(data) {
      try {
        await addMonitorSync({ knowledgeBaseId: this.knowledgeId, uuids: [data.uuid] })
        this.$message.success('已加入自动监控')
        await this.refreshTree()
        await this.loadInfo()
      } catch (e) {
        this.$message.error('添加监控失败：' + e.message)
      }
    },
    async onRemoveMonitor(data) {
      await this.removeMonitorByUuid(data.uuid)
    },
    async onRemoveMonitorByMonitor(monitor) {
      await this.removeMonitorByUuid(monitor.monitorUuid)
    },
    async removeMonitorByUuid(uuid) {
      try {
        await removeMonitorSync({ knowledgeBaseId: this.knowledgeId, uuid })
        this.$message.success('已取消监控')
        await this.refreshTree()
        await this.loadInfo()
      } catch (e) {
        this.$message.error('取消监控失败：' + e.message)
      }
    },
    async startSync(syncType) {
      const payload = { targetKnowledgeId: this.knowledgeId, syncType, syncConfig: {} }
      if (syncType === 'DIRECTORY') {
        const dirs = this.checkedDirectoryUuids.length ? this.checkedDirectoryUuids : this.selectedYuqueDirectoryUuids
        if (!dirs.length) {
          this.$message.warning('请先勾选目录节点')
          return
        }
        payload.syncConfig = { uuids: [dirs[0]] }
      }
      if (syncType === 'DOCUMENT') {
        const docs = this.checkedDocUuids.length ? this.checkedDocUuids : this.selectedYuqueDocumentUuids
        if (!docs.length) {
          this.$message.warning('请先勾选文档节点')
          return
        }
        payload.syncConfig = { uuids: docs }
      }
      this.syncing = true
      try {
        const recordId = await syncKnowledge(payload)
        this.syncMessage = '同步任务已提交（记录 ID: ' + recordId + '），后台执行中...'
        this.pollSyncProgress(recordId)
      } catch (e) {
        this.$message.error('提交同步失败：' + e.message)
      } finally {
        this.syncing = false
      }
    },
    async pollSyncProgress(recordId) {
      if (!recordId) return
      try {
        const progress = await getYuqueSyncProgress(recordId)
        if (!progress) return
        this.syncMessage = `同步状态：${progress.status || 'RUNNING'}（${progress.syncedDocuments || 0}/${progress.totalDocuments || 0}）`
        if (progress.status === 'RUNNING') {
          setTimeout(() => this.pollSyncProgress(recordId), 2000)
        } else {
          await this.refreshTree()
          await this.loadInfo()
        }
      } catch (e) {
        // ignore polling errors
      }
    },
    async openYuqueTree() {
      this.yuqueTreeVisible = true
      this.yuqueTreeLoading = true
      try {
        const data = await getYuqueKnowledgeTree({ knowledgeBaseId: this.knowledgeId, force: true })
        this.yuqueTreeData = Array.isArray(data) ? data : []
      } catch (e) {
        this.$message.error('拉取语雀目录失败：' + e.message)
      } finally {
        this.yuqueTreeLoading = false
      }
    },
    onYuqueTreeCheck(_, checked) {
      const nodes = (checked && checked.checkedNodes) || []
      this.yuqueCheckedUuids = nodes.map((n) => n.uuid)
    }
  }
}
</script>

<style lang="scss">
.kb-detail__cols { display: flex; gap: 16px; min-height: calc(100vh - 160px); }
.kb-tree-panel { width: 320px; flex-shrink: 0; display: flex; flex-direction: column; border: 1px solid #e8ebf2; border-radius: 10px; background: #fff; overflow: hidden; }
.kb-panel-head { display: flex; align-items: center; justify-content: space-between; padding: 12px 14px; border-bottom: 1px solid #eef1f6; }
.kb-panel-actions { display: flex; gap: 6px; }
.kb-tree-body { flex: 1; overflow: auto; padding: 8px; }
.kb-node { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; }
.kb-node__title { max-width: 180px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.kb-node__badge { font-size: 11px; padding: 0 4px; border-radius: 3px; }
.kb-node__badge--synced { background: #e6f7ee; color: #1f9d55; }
.kb-node__monitor { color: #1f9d55; margin-left: 4px; }
.kb-node__op { color: #98a1b5; margin-left: 4px; }
.kb-node__op--danger { color: #e06a6a; }
.kb-main-panel { flex: 1; min-width: 0; border: 1px solid #e8ebf2; border-radius: 10px; background: #fff; padding: 16px; overflow: auto; }
.kb-editor-head { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
.kb-title-input { max-width: 360px; }
.kb-editor-head__tip { color: #98a1b5; font-size: 12px; flex: 1; }
.kb-markdown-input { width: 100%; }
.kb-markdown-input ::v-deep .el-textarea__inner { min-height: 480px !important; font-family: Menlo, Monaco, Consolas, monospace; font-size: 13px; line-height: 1.7; }
.kb-yuque-panel { display: flex; flex-direction: column; gap: 12px; }
.kb-yuque-head { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
.kb-yuque-actions { display: flex; gap: 8px; }
.kb-monitor-list { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.kb-monitor-list__label { color: #5c6781; font-size: 13px; }
.kb-yuque-tip { color: #98a1b5; font-size: 12px; line-height: 1.7; }
.kb-empty-main { display: flex; align-items: center; justify-content: center; height: 100%; }
@media (max-width: 900px) { .kb-detail__cols { flex-direction: column; } .kb-tree-panel { width: 100%; } }
</style>
