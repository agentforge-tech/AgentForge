<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>
    <AppSidebar />

    <main class="af-workspace">
      <header class="af-topbar">
        <div class="af-crumb">
          <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="navOpen = true" />
          <span>Agent组件</span>
          <span class="af-crumb__sep">/</span>
          <span class="af-crumb__current">知识库</span>
        </div>
        <div class="af-topbar__actions">
          <el-button icon="el-icon-refresh" :disabled="loading" @click="loadList">刷新</el-button>
          <el-button icon="el-icon-setting" @click="openVectorDialog">向量配置</el-button>
          <el-dropdown @command="openCreate">
            <el-button type="primary" icon="el-icon-plus">新建知识库<i class="el-icon-arrow-down el-icon--right"></i></el-button>
            <el-dropdown-menu slot="dropdown">
              <el-dropdown-item command="CUSTOM">自定义知识库</el-dropdown-item>
              <el-dropdown-item command="YUQUE">语雀知识库</el-dropdown-item>
            </el-dropdown-menu>
          </el-dropdown>
        </div>
      </header>

      <section class="af-content">
        <div class="af-content__inner">
          <div class="af-list-toolbar">
            <el-input v-model="keyword" class="af-list-toolbar__search" clearable prefix-icon="el-icon-search" placeholder="搜索知识库名称..." />
            <el-select v-model="typeFilter" aria-label="知识库类型筛选">
              <el-option label="全部类型" value="all" />
              <el-option label="自定义知识库" value="CUSTOM" />
              <el-option label="语雀知识库" value="YUQUE" />
            </el-select>
          </div>

          <div v-if="loading" class="af-loading"><span class="af-spinner"></span>正在加载知识库列表...</div>

          <div v-else-if="filteredList.length" class="af-grid">
            <article v-for="item in filteredList" :key="item.id" class="af-model-card kb-card">
              <div class="af-model-card__head">
                <span class="af-model-card__avatar" :class="{ 'kb-avatar--yuque': item.type === 'YUQUE' }">{{ initial(item.name) }}</span>
                <div class="af-model-card__heading">
                  <div class="af-model-card__title"><span class="af-model-card__name">{{ item.name }}</span></div>
                  <div class="af-model-card__provider">{{ item.documentCount || 0 }} 篇文档</div>
                </div>
              </div>
              <p class="af-model-card__desc">{{ item.description || '暂无描述' }}</p>
              <div class="af-model-card__tags">
                <span class="af-tag af-tag--brand">{{ typeLabel(item.type) }}</span>
                <span class="af-tag">{{ item.isPublic === 1 ? '已公开' : '未公开' }}</span>
              </div>
              <div class="af-model-card__footer">
                <div class="af-model-card__meta">{{ formatTime(item.modifyTime || item.createTime) }}</div>
                <div class="af-model-card__ops">
                  <button class="af-btn af-btn--ghost af-btn--sm" @click="openDetail(item)">进入</button>
                  <button class="af-btn af-btn--ghost af-btn--sm" @click="openEdit(item)">编辑</button>
                  <button class="af-btn af-btn--ghost af-btn--sm af-btn--danger" @click="onDelete(item)">删除</button>
                </div>
              </div>
            </article>
          </div>

          <div v-else class="af-empty">
            <div class="af-empty__title">{{ hasFilter ? '没有找到匹配的知识库' : '还没有知识库，先新建一个吧' }}</div>
            <div>{{ hasFilter ? '试试更换关键词或筛选条件。' : '支持自定义知识库与语雀知识库同步。' }}</div>
            <button class="af-btn af-btn--primary af-btn--sm" type="button" @click="openCreate('CUSTOM')">新建自定义知识库</button>
          </div>
        </div>
      </section>
    </main>

    <!-- 新建/编辑知识库 -->
    <el-dialog :visible.sync="dialogVisible" :title="dialogTitle" width="620px" :close-on-click-modal="false">
      <el-form :model="form" label-width="96px" @submit.native.prevent>
        <el-form-item label="类型" required>
          <el-radio-group v-model="form.type" :disabled="!!form.id">
            <el-radio label="CUSTOM">自定义知识库</el-radio>
            <el-radio label="YUQUE">语雀知识库</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model.trim="form.title" placeholder="请输入知识库名称" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入知识库描述" />
        </el-form-item>
        <template v-if="form.type === 'YUQUE'">
          <el-form-item label="语雀 URL" required>
            <el-input v-model.trim="form.yuqueUrl" placeholder="https://www.yuque.com/团队/知识库" />
          </el-form-item>
          <el-form-item label="语雀 Token" required>
            <el-input v-model.trim="form.yuqueToken" type="password" show-password placeholder="请输入语雀访问 Token" />
          </el-form-item>
        </template>
        <el-form-item label="开放状态">
          <el-switch v-model="form.isPublic" :active-value="1" :inactive-value="0" active-text="公开" inactive-text="不公开" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </span>
    </el-dialog>

    <!-- 向量配置 -->
    <el-dialog :visible.sync="vectorVisible" title="向量化配置（Milvus）" width="640px" :close-on-click-modal="false">
      <el-alert type="info" :closable="false" show-icon title="向量化开关与 Milvus 配置持久化保存；修改后即时生效。" />
      <el-form label-width="120px" style="margin-top: 16px" @submit.native.prevent>
        <el-form-item label="向量化能力">
          <el-switch v-model="vectorEnabled" active-text="开启" inactive-text="关闭" />
        </el-form-item>
        <el-form-item label="Milvus 地址" required>
          <el-input v-model.trim="milvus.uri" placeholder="例：http://127.0.0.1:19530" />
        </el-form-item>
        <el-form-item label="数据库" required>
          <el-input v-model.trim="milvus.databaseName" placeholder="default" />
        </el-form-item>
        <el-form-item label="默认集合" required>
          <el-input v-model.trim="milvus.collectionName" placeholder="agentforge_knowledge" />
        </el-form-item>
        <el-form-item label="向量维度" required>
          <el-input-number v-model="milvus.dimension" :min="1" :max="65536" controls-position="right" />
        </el-form-item>
        <el-form-item label="Embedding批次">
          <el-input-number v-model="milvus.embeddingBatchSize" :min="1" :max="1000" controls-position="right" />
        </el-form-item>
        <el-form-item label="用户名">
          <el-input v-model.trim="milvus.username" placeholder="选填" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="milvus.password" type="password" show-password placeholder="选填" />
        </el-form-item>
      </el-form>
      <div v-if="vectorTestMessage" class="af-form-tip" :class="{ 'kb-test--fail': !vectorTestSuccess }">{{ vectorTestMessage }}</div>
      <span slot="footer">
        <el-button :loading="testingMilvus" @click="onTest('milvus')">测试 Milvus</el-button>
        <el-button :loading="testingEmbedding" @click="onTest('embedding')">测试 Embedding</el-button>
        <el-button type="primary" :loading="savingVector" @click="submitVector">保存配置</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import {
  deleteKnowledge,
  getVectorConfig,
  listKnowledge,
  saveMilvusConfig,
  setVectorEnabled,
  testEmbedding,
  testMilvus,
  upsertKnowledge
} from '../../api/knowledge'
import {
  buildKnowledgeUpsertPayload,
  filterKnowledgeList,
  formatKnowledgeTime,
  knowledgeInitial,
  parseYuqueConfig
} from '../../utils/knowledge'

export default {
  name: 'KnowledgeListPage',
  components: { AppSidebar },
  data() {
    return {
      navOpen: false,
      loading: false,
      saving: false,
      keyword: '',
      typeFilter: 'all',
      list: [],
      dialogVisible: false,
      form: this.emptyForm(),
      vectorVisible: false,
      vectorEnabled: false,
      savingVector: false,
      testingMilvus: false,
      testingEmbedding: false,
      vectorTestMessage: '',
      vectorTestSuccess: false,
      milvus: this.emptyMilvus()
    }
  },
  computed: {
    hasFilter() {
      return Boolean(this.keyword.trim()) || this.typeFilter !== 'all'
    },
    filteredList() {
      return filterKnowledgeList(this.list, this.keyword, this.typeFilter)
    },
    dialogTitle() {
      return this.form.id ? '编辑知识库' : '新建知识库'
    }
  },
  created() {
    this.loadList()
  },
  methods: {
    emptyForm() {
      return { id: null, title: '', description: '', type: 'CUSTOM', isPublic: 0, yuqueUrl: '', yuqueToken: '' }
    },
    emptyMilvus() {
      return { uri: '', databaseName: 'default', collectionName: '', dimension: 1024, embeddingBatchSize: 10, username: '', password: '' }
    },
    async loadList() {
      this.loading = true
      try {
        const data = await listKnowledge()
        this.list = Array.isArray(data) ? data : []
      } catch (e) {
        this.$message.error('加载知识库列表失败：' + e.message)
      } finally {
        this.loading = false
      }
    },
    openCreate(type) {
      this.form = this.emptyForm()
      this.form.type = type || 'CUSTOM'
      this.dialogVisible = true
    },
    openEdit(item) {
      const config = parseYuqueConfig(item.sourceConfig)
      this.form = {
        id: item.id,
        title: item.name,
        description: item.description || '',
        type: item.type,
        isPublic: item.isPublic || 0,
        yuqueUrl: config.url || '',
        yuqueToken: config.token || ''
      }
      this.dialogVisible = true
    },
    async submitForm() {
      if (!this.form.title) {
        this.$message.warning('请输入知识库名称')
        return
      }
      let payload
      try {
        payload = buildKnowledgeUpsertPayload(this.form)
      } catch (e) {
        this.$message.warning(e.message)
        return
      }
      this.saving = true
      try {
        await upsertKnowledge(payload)
        this.$message.success('保存成功')
        this.dialogVisible = false
        this.loadList()
      } catch (e) {
        this.$message.error('保存失败：' + e.message)
      } finally {
        this.saving = false
      }
    },
    async onDelete(item) {
      try {
        await this.$confirm('确定删除知识库「' + item.name + '」吗？关联文档与向量数据将一并清理。', '删除确认', { type: 'warning' })
      } catch (e) {
        return
      }
      try {
        await deleteKnowledge(item.id)
        this.$message.success('删除成功')
        this.loadList()
      } catch (e) {
        this.$message.error('删除失败：' + e.message)
      }
    },
    openDetail(item) {
      this.$router.push('/knowledge/' + item.id)
    },
    async openVectorDialog() {
      this.vectorVisible = true
      this.vectorTestMessage = ''
      try {
        const data = await getVectorConfig()
        this.vectorEnabled = !!(data && data.enabled)
        const config = (data && data.milvusConfig) || {}
        this.milvus = { ...this.emptyMilvus(), ...config }
      } catch (e) {
        this.$message.error('加载向量配置失败：' + e.message)
      }
    },
    async submitVector() {
      this.savingVector = true
      try {
        await setVectorEnabled(this.vectorEnabled)
        await saveMilvusConfig(this.milvus)
        this.$message.success('向量配置已保存')
        this.vectorVisible = false
      } catch (e) {
        this.$message.error('保存失败：' + e.message)
      } finally {
        this.savingVector = false
      }
    },
    async onTest(type) {
      if (type === 'milvus') {
        this.testingMilvus = true
      } else {
        this.testingEmbedding = true
      }
      try {
        const result = type === 'milvus' ? await testMilvus() : await testEmbedding()
        this.vectorTestSuccess = !!(result && result.success)
        this.vectorTestMessage = (result && result.message) || (this.vectorTestSuccess ? '连接成功' : '连接失败')
      } catch (e) {
        this.vectorTestSuccess = false
        this.vectorTestMessage = '测试失败：' + e.message
      } finally {
        this.testingMilvus = false
        this.testingEmbedding = false
      }
    },
    typeLabel(type) {
      return type === 'YUQUE' ? '语雀知识库' : '自定义知识库'
    },
    initial(name) {
      return knowledgeInitial(name)
    },
    formatTime(value) {
      return formatKnowledgeTime(value)
    }
  }
}
</script>

<style lang="scss">
.kb-card .af-model-card__avatar { background: #e8f0ff; color: #3b6ecc; }
.kb-card .af-model-card__avatar.kb-avatar--yuque { background: #e6f7ee; color: #1f9d55; }
.kb-test--fail { color: #e06a6a; }
</style>
