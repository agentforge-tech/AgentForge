<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>

    <AppSidebar />

    <!-- ------------------------------ 主工作区 ------------------------------ -->
    <main class="af-workspace">
      <header class="af-topbar">
        <div class="af-crumb">
          <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="navOpen = true" />
          <span>Agent组件</span>
          <span class="af-crumb__sep">/</span>
          <span class="af-crumb__current">模型列表</span>
        </div>
        <div class="af-topbar__actions">
          <el-button icon="el-icon-refresh" :disabled="loading" @click="loadModels">刷新</el-button>
          <el-button type="primary" icon="el-icon-plus" @click="openCreate">新建模型</el-button>
        </div>
      </header>

      <section class="af-content">
        <div class="af-content__inner">
          <!-- 工具栏 -->
          <div class="af-list-toolbar">
            <el-input
              v-model="keyword"
              class="af-list-toolbar__search"
              clearable
              prefix-icon="el-icon-search"
              aria-label="搜索模型"
              placeholder="搜索模型名称、协议或模型名..."
            />
            <el-select v-model="filter" aria-label="模型类型筛选" @change="changeFilter">
              <el-option v-for="f in filters" :key="f.key" :label="f.label" :value="f.key" />
            </el-select>
          </div>

          <!-- 加载中 -->
          <div v-if="loading" class="af-loading">
            <span class="af-spinner"></span>
            正在加载模型列表...
          </div>

          <!-- 模型卡片网格 -->
          <div v-else-if="models.length" class="af-grid">
            <article v-for="m in models" :key="m.id" class="af-model-card">
              <div class="af-model-card__head" :title="m.name">
                <span
                  class="af-model-card__avatar"
                  :class="{ 'af-model-card__avatar--logo': modelLogo(m) }"
                  :style="{ '--provider': providerColor(m.provider) }"
                >
                  <img v-if="modelLogo(m)" :src="modelLogo(m)" :alt="modelBrand(m) + ' logo'" />
                  <template v-else>{{ initial(m.name) }}</template>
                </span>
                <div class="af-model-card__heading">
                  <div class="af-model-card__title">
                    <span class="af-model-card__name">{{ m.name }}</span>
                  </div>
                  <div class="af-model-card__provider">{{ m.providerName || '未知协议' }}</div>
                </div>
                <time class="model-date" :title="'更新时间：' + formatTime(m.modifyTime || m.createTime)">
                  {{ formatTime(m.modifyTime || m.createTime, true) }}
                </time>
              </div>

              <p class="af-model-card__desc" :title="[m.modelname, m.url].filter(Boolean).join(' · ')">
                {{ m.modelname }}<template v-if="m.url"> · {{ m.url }}</template>
              </p>

              <div class="af-model-card__tags">
                <span class="af-tag af-tag--brand">{{ m.modelTypeName || modelTypeLabel(m.modelType) }}</span>
                <span v-for="tag in cardTags(m)" :key="tag" class="af-tag">{{ tag }}</span>
              </div>

              <div class="af-model-card__footer">
                <div class="af-model-card__ops">
                  <button class="af-btn af-btn--ghost af-btn--sm" :disabled="testing === m.id" @click="onTestConn(m)">
                    {{ testing === m.id ? '测试中' : '测试连接' }}
                  </button>
                  <button class="af-btn af-btn--ghost af-btn--sm" :disabled="copyingId === m.id" @click="openCopy(m)">
                    {{ copyingId === m.id ? '加载中' : '复制' }}
                  </button>
                  <button class="af-btn af-btn--ghost af-btn--sm" :disabled="editingId === m.id" @click="openEdit(m)">
                    {{ editingId === m.id ? '加载中' : '编辑' }}
                  </button>
                  <button class="af-btn af-btn--ghost af-btn--sm af-btn--danger" @click="onDelete(m)">删除</button>
                </div>
              </div>
            </article>
          </div>

          <!-- 空状态 -->
          <div v-else class="af-empty">
            <span class="af-empty__icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                <path d="M12 2l8 4.5v9L12 20l-8-4.5v-9L12 2z" />
                <path d="M12 11L4 6.5M12 11l8-4.5M12 11v9" />
              </svg>
            </span>
            <div class="af-empty__title">{{ hasFilters ? '没有找到匹配的模型' : '还没有模型，先新建一个吧' }}</div>
            <div>{{ hasFilters ? '试试更换关键词，或切换上方的筛选条件。' : '接入 OpenAI / Anthropic 兼容模型后即可开始对话。' }}</div>
            <button v-if="hasFilters" class="af-btn af-btn--sm" type="button" @click="resetFilters">清除筛选条件</button>
            <button v-else class="af-btn af-btn--primary af-btn--sm" type="button" @click="openCreate">新建模型</button>
          </div>

          <!-- 分页 -->
          <div v-if="!loading && totalCount > 0" class="af-pagination">
            <div class="af-pagination__summary">共 {{ totalCount }} 个模型，第 {{ currentPage }} / {{ totalPage }} 页</div>
            <el-pagination
              background
              layout="sizes, prev, pager, next, jumper"
              :page-sizes="[12, 24, 48]"
              :page-size="pageSize"
              :current-page="currentPage"
              :total="totalCount"
              @size-change="changePageSize"
              @current-change="changePage"
            />
          </div>
        </div>
      </section>
    </main>

    <!-- ------------------------------ 新建 / 编辑弹窗 ------------------------------ -->
    <el-dialog
      :visible.sync="dialogVisible"
      :title="dialogTitle"
      width="640px"
      :close-on-click-modal="false"
      :close-on-press-escape="!saving"
      :show-close="!saving"
    >
      <el-form :model="form" label-width="96px" @submit.native.prevent>
        <div v-if="copyFromName" class="af-form-tip af-copy-tip">
          已复制「{{ copyFromName }}」的配置，修改后保存将创建为新模型。
        </div>

        <el-form-item label="名称" required>
          <el-input v-model="form.name" placeholder="例如：我的 GPT-4o" />
        </el-form-item>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="模型协议" required>
              <el-select v-model.number="form.provider" placeholder="请选择协议" style="width: 100%">
                <el-option v-for="p in options.providers" :key="p.value" :label="p.label" :value="p.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="模型类别" required>
              <el-input :value="form.modelType === 1 ? 'Embedding（请在知识库配置中维护）' : 'Chat'" disabled />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="连接地址" required>
          <el-input v-model="form.url" placeholder="例如：https://api.openai.com/v1" />
        </el-form-item>

        <el-form-item label="模型名称" required>
          <el-input v-model="form.modelname" placeholder="例如：gpt-4o / deepseek-chat" />
        </el-form-item>

        <el-form-item label="API Key">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            autocomplete="new-password"
            :placeholder="form.hasApiKey ? '••••••••••••••••' : 'sk-...'"
          />
          <div class="af-form-tip">
            {{ form.hasApiKey ? '密钥已加密保存且不会回显；留空保留原密钥，输入新值则替换。' : '选填，密钥仅用于后端调用模型。' }}
          </div>
        </el-form-item>

        <!-- 高级参数：容量与模态能力，默认折叠，留空全部按注册表自动推断 -->
        <div class="af-advanced">
          <div class="af-advanced__bar">
            <button type="button" class="af-advanced__toggle" @click="advancedOpen = !advancedOpen">
              <span>高级参数</span>
              <span class="af-advanced__summary">{{ advancedSummary }}</span>
              <svg
                class="af-advanced__arrow"
                :class="{ 'is-open': advancedOpen }"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <polyline points="6 9 12 15 18 9" />
              </svg>
            </button>
            <!-- 快速匹配系统默认：按当前表单的 url+模型名 查注册表映射值一键回填 -->
            <button
              type="button"
              class="af-advanced__match"
              :disabled="matching || !form.modelname"
              :title="form.modelname ? '按注册表映射值一键回填容量与图片能力' : '请先填写模型名称'"
              @click="matchSystemDefault"
            >
              {{ matching ? '匹配中...' : '匹配系统默认' }}
            </button>
          </div>
          <el-collapse-transition>
            <div v-show="advancedOpen" class="af-advanced__body">
              <el-row :gutter="16">
                <el-col :span="12">
                  <el-form-item label="最大上下文（K）" label-width="124px">
                    <el-input
                      v-model="form.modelParam.maxInputKTokens"
                      type="number"
                      min="1"
                      placeholder="留空自动，如 128"
                    />
                  </el-form-item>
                </el-col>
                <el-col :span="12">
                  <el-form-item label="最大输出（K）" label-width="124px">
                    <el-input
                      v-model="form.modelParam.maxOutputKTokens"
                      type="number"
                      min="1"
                      placeholder="留空自动，如 64"
                    />
                  </el-form-item>
                </el-col>
              </el-row>
              <div class="af-form-tip af-param-tip">
                留空自动使用模型内置规格；上下文用于预算与用量占比，输出作为单次响应的输出上限（单位 K tokens）。
              </div>
              <el-form-item label="图片输入能力">
                <el-radio-group v-model="form.supportsImageMode">
                  <el-radio-button label="auto">自动</el-radio-button>
                  <el-radio-button label="yes">支持图片</el-radio-button>
                  <el-radio-button label="no">仅文本</el-radio-button>
                </el-radio-group>
                <div class="af-form-tip">自动模式按框架模型注册表判断；自定义模型可在这里显式声明。</div>
              </el-form-item>
            </div>
          </el-collapse-transition>
        </div>
      </el-form>

      <span slot="footer" class="af-dialog-footer">
        <el-button
          :disabled="saving || Boolean(testingForm)"
          :loading="testingForm === 'connectivity'"
          @click="onTestFormConnectivity"
        >测试连通性</el-button>
        <el-button
          :disabled="saving || Boolean(testingForm)"
          :loading="testingForm === 'functionCall'"
          @click="onTestFormFunctionCall"
        >测试 Function Call</el-button>
        <span class="af-dialog-footer__spacer"></span>
        <el-button :disabled="saving" @click="closeDialog">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import {
  fetchOptions,
  fetchModels,
  getModel,
  lookupCapability,
  upsertModel,
  deleteModel,
  testConnectivity,
  testFunctionCall
} from '../../api/model'
import {
  emptyModelParam,
  formatImageSupport,
  formatKTokens,
  normalizeModelParam,
  parseModelParam,
  resolveModelParam
} from '../../utils/modelParam'

const PROVIDER_COLORS = {
  1: '#10a37f',
  2: '#d97757'
}

export default {
  name: 'ModelsPage',
  components: { AppSidebar },
  data() {
    return {
      navOpen: false,
      keyword: '',
      filter: 'all',
      searchTimer: null,
      loading: false,
      saving: false,
      testing: null,
      editingId: null,
      copyingId: null,
      copyFromName: '',
      testingForm: null,
      options: { providers: [], modelTypes: [] },
      models: [],
      currentPage: 1,
      pageSize: 12,
      totalCount: 0,
      totalPage: 0,
      dialogVisible: false,
      advancedOpen: false,
      matching: false,
      form: this.buildForm()
    }
  },
  computed: {
    filters() {
      const chips = [{ key: 'all', label: '全部类型' }]
      this.options.modelTypes.forEach((t) => {
        chips.push({ key: 'type-' + t.value, label: t.label })
      })
      return chips
    },
    hasFilters() {
      return Boolean(this.keyword.trim()) || this.filter !== 'all'
    },
    dialogTitle() {
      if (this.form.id) return '编辑模型'
      if (this.copyFromName) return '复制模型 · ' + this.form.name
      return '新建模型'
    },
    /** 折叠标题右侧摘要：全部留空显示「自动」，有配置显示概要（如 200K/8K·图片）。 */
    advancedSummary() {
      const parts = []
      if (this.form.modelParam.maxInputKTokens || this.form.modelParam.maxOutputKTokens) {
        const inK = this.form.modelParam.maxInputKTokens || ''
        const outK = this.form.modelParam.maxOutputKTokens || ''
        parts.push(`${inK}K/${outK}K`)
      }
      if (this.form.supportsImageMode !== 'auto') {
        parts.push(this.form.supportsImageMode === 'yes' ? '图片' : '仅文本')
      }
      return parts.length ? parts.join('·') : '自动'
    }
  },
  watch: {
    keyword() {
      if (this.searchTimer) clearTimeout(this.searchTimer)
      this.searchTimer = setTimeout(() => {
        this.currentPage = 1
        this.loadModels()
      }, 300)
    }
  },
  created() {
    this.loadOptions()
    this.loadModels()
  },
  beforeDestroy() {
    if (this.searchTimer) clearTimeout(this.searchTimer)
  },
  methods: {
    /** 表单统一构造：modelParam 结构化对象 + 图片能力三态开关。 */
    buildForm() {
      return {
        id: null,
        name: '',
        provider: 1,
        modelType: 0,
        modelname: '',
        url: '',
        apiKey: '',
        hasApiKey: false,
        modelParam: emptyModelParam(),
        supportsImageMode: 'auto'
      }
    },
    emptyForm() {
      return this.buildForm()
    },
    async loadOptions() {
      try {
        const data = await fetchOptions()
        if (data) this.options = data
      } catch (e) {
        this.toast('加载枚举选项失败：' + e.message, true)
      }
    },
    async loadModels() {
      this.loading = true
      try {
        const query = {
          page: this.currentPage,
          pageSize: this.pageSize,
          keyword: this.keyword.trim()
        }
        if (this.filter.startsWith('type-')) query.modelType = Number(this.filter.slice(5))
        const result = await fetchModels(query)
        this.models = result && Array.isArray(result.data) ? result.data : []
        this.totalCount = result ? Number(result.totalCount) || 0 : 0
        this.totalPage = result ? Number(result.totalPage) || 0 : 0
        if (this.totalPage > 0 && this.currentPage > this.totalPage) {
          this.currentPage = this.totalPage
          return this.loadModels()
        }
      } catch (e) {
        this.models = []
        this.toast('加载模型列表失败：' + e.message, true)
      } finally {
        this.loading = false
      }
    },
    openCreate() {
      this.copyFromName = ''
      this.form = this.emptyForm()
      this.advancedOpen = false
      if (this.options.providers.length) this.form.provider = this.options.providers[0].value
      this.dialogVisible = true
    },
    async openCopy(model) {
      if (Number(model.modelType) === 1) return this.$message.warning('Embedding 模型请在知识库配置第 3 步维护')
      if (this.copyingId !== null) return
      this.copyingId = model.id
      try {
        // 列表接口出于安全不返回密钥，复制时取详情以完整复制配置。
        const detail = await getModel(model.id)
        const resolved = resolveModelParam(detail.modelParam)
        this.form = {
          id: null,
          name: this.nextCopyName(detail.name || model.name),
          provider: detail.provider != null ? detail.provider : model.provider,
          modelType: detail.modelType != null ? detail.modelType : model.modelType,
          modelname: detail.modelname || model.modelname,
          url: detail.url || '',
          apiKey: detail.apiKey || '',
          hasApiKey: Boolean(detail.hasApiKey),
          modelParam: resolved.param,
          supportsImageMode: resolved.supportsImageMode
        }
        // 复制时一律默认收拢高级参数（摘要会提示是否已配置），由用户手动展开
        this.advancedOpen = false
        this.copyFromName = detail.name || model.name || '未命名模型'
        this.dialogVisible = true
      } catch (e) {
        this.toast('加载模型详情失败：' + e.message, true)
      } finally {
        this.copyingId = null
      }
    },
    nextCopyName(name) {
      const sourceName = String(name || '未命名模型')
        .replace(/\s*[（(]复制(?:\s*\d+)?[）)]$/, '')
        .trim() || '未命名模型'
      const usedNames = new Set(this.models.map((model) => model.name))
      let candidate = sourceName + '（复制）'
      let index = 2
      while (usedNames.has(candidate)) {
        candidate = sourceName + '（复制 ' + index + '）'
        index += 1
      }
      return candidate
    },
    async openEdit(model) {
      if (Number(model.modelType) === 1) return this.$message.warning('Embedding 模型请在知识库配置第 3 步维护')
      if (this.editingId !== null) return
      this.copyFromName = ''
      this.editingId = model.id
      try {
        const detail = await getModel(model.id)
        const resolved = resolveModelParam(detail.modelParam)
        this.form = {
          id: detail.id,
          name: detail.name,
          provider: detail.provider,
          modelType: detail.modelType,
          modelname: detail.modelname,
          url: detail.url || '',
          apiKey: detail.apiKey || '',
          hasApiKey: Boolean(detail.hasApiKey),
          modelParam: resolved.param,
          supportsImageMode: resolved.supportsImageMode
        }
        // 编辑时一律默认收拢高级参数（摘要会提示是否已配置），由用户手动展开
        this.advancedOpen = false
        this.dialogVisible = true
      } catch (e) {
        this.toast('加载模型详情失败：' + e.message, true)
      } finally {
        this.editingId = null
      }
    },
    closeDialog() {
      if (this.saving) return
      this.dialogVisible = false
    },
    /** 匹配系统默认：按当前表单的 url+模型名+协议查注册表，把映射值一键回填到高级参数。 */
    async matchSystemDefault() {
      if (!this.form.modelname) {
        this.toast('请先填写模型名称，再匹配系统默认', true)
        return
      }
      this.matching = true
      try {
        const capability = await lookupCapability({
          url: this.form.url || null,
          modelname: this.form.modelname,
          provider: this.form.provider
        })
        this.form.modelParam.maxInputKTokens = capability.maxInputKTokens || null
        this.form.modelParam.maxOutputKTokens = capability.maxOutputKTokens || null
        this.form.supportsImageMode = capability.supportsImage ? 'yes' : 'no'
        // 回填后展开折叠区，让用户立即看到填充结果
        this.advancedOpen = true
        const matched = Boolean(capability.matched)
        const source =
          capability.matchType === 'exact'
            ? '精确匹配注册表'
            : capability.matchType === 'name'
              ? '按模型名匹配注册表'
              : '未命中注册表，按默认规格'
        this.toast(
          matched
            ? `已回填：${source}（${capability.maxInputKTokens}K/${capability.maxOutputKTokens}K·${capability.supportsImage ? '图片' : '仅文本'}）`
            : `已回填：${source}（128K/64K），可自行调整`
        )
      } catch (e) {
        this.toast('匹配系统默认失败：' + e.message, true)
      } finally {
        this.matching = false
      }
    },
    async submitForm() {
      if (!this.form.name || !this.form.url || !this.form.modelname) {
        this.toast('名称、连接地址与模型名称为必填项', true)
        return
      }
      this.saving = true
      try {
        const payload = {
          id: this.form.id,
          name: this.form.name,
          provider: this.form.provider,
          modelType: this.form.modelType,
          modelname: this.form.modelname,
          url: this.form.url || null
        }
        if (this.form.apiKey) payload.apiKey = this.form.apiKey
        // 模型参数：归一后全空提交 null（后端按注册表推断），否则提交规范 JSON 字符串
        const supportsImage =
          this.form.supportsImageMode === 'yes'
            ? true
            : this.form.supportsImageMode === 'no'
              ? false
              : undefined
        const modelParam = normalizeModelParam(this.form.modelParam, supportsImage)
        payload.modelParam = modelParam ? JSON.stringify(modelParam) : null
        await upsertModel(payload)
        const wasCopy = Boolean(this.copyFromName)
        this.dialogVisible = false
        this.copyFromName = ''
        this.toast(this.form.id ? '模型已更新' : wasCopy ? '模型副本已创建' : '模型已创建')
        this.loadModels()
      } catch (e) {
        this.toast('保存失败：' + e.message, true)
      } finally {
        this.saving = false
      }
    },
    async onDelete(model) {
      try {
        await this.$confirm('删除后该模型配置将不可恢复，是否继续？', '删除模型「' + model.name + '」', {
          type: 'warning',
          confirmButtonText: '删除',
          cancelButtonText: '取消'
        })
      } catch (_e) {
        return
      }
      try {
        await deleteModel(model.id)
        this.toast('已删除「' + model.name + '」')
        this.loadModels()
      } catch (e) {
        this.toast('删除失败：' + e.message, true)
      }
    },
    testPayload(model) {
      return {
        modelId: model.id,
        provider: model.provider,
        modelType: model.modelType,
        testType: model.modelType
      }
    },
    async onTestConn(model) {
      this.testing = model.id
      try {
        const result = await testConnectivity(this.testPayload(model))
        this.toast((result && result.message) || '测试完成', !(result && result.success))
      } catch (e) {
        this.toast('连通性测试失败：' + e.message, true)
      } finally {
        this.testing = null
      }
    },
    formTestPayload() {
      const payload = {
        modelId: this.form.id,
        provider: this.form.provider,
        modelType: this.form.modelType,
        testType: this.form.modelType,
        modelname: this.form.modelname,
        url: this.form.url
      }
      if (this.form.apiKey) payload.apiKey = this.form.apiKey
      return payload
    },
    async onTestFormConnectivity() {
      if (!this.form.url || !this.form.modelname) {
        this.toast('请先填写连接地址和模型名称后再进行测试', true)
        return
      }
      this.testingForm = 'connectivity'
      try {
        const result = await testConnectivity(this.formTestPayload())
        const success = Boolean(result && result.success)
        const message = (result && result.message) || '测试已完成，但服务端未返回详细信息'
        this.toast((success ? '连通性测试通过：' : '连通性测试未通过：') + message, !success)
      } catch (e) {
        this.toast('连通性测试未通过：' + (e.message || '请求失败，请检查模型配置后重试'), true)
      } finally {
        this.testingForm = null
      }
    },
    async onTestFormFunctionCall() {
      if (!this.form.url || !this.form.modelname) {
        this.toast('请先填写连接地址和模型名称后再进行测试', true)
        return
      }
      this.testingForm = 'functionCall'
      try {
        const result = await testFunctionCall(this.formTestPayload())
        const success = Boolean(result && result.success)
        const message = (result && result.message) || '测试已完成，但服务端未返回详细信息'
        this.toast((success ? 'Function Call 测试通过：' : 'Function Call 测试未通过：') + message, !success)
      } catch (e) {
        this.toast('Function Call 测试未通过：' + (e.message || '请求失败，请检查模型配置后重试'), true)
      } finally {
        this.testingForm = null
      }
    },
    changeFilter(filter) {
      if (this.filter !== filter) this.filter = filter
      this.currentPage = 1
      this.loadModels()
    },
    changePage(page) {
      if (page < 1 || page > this.totalPage || page === this.currentPage) return
      this.currentPage = page
      this.loadModels()
    },
    changePageSize(size) {
      this.pageSize = size
      this.currentPage = 1
      this.loadModels()
    },
    resetFilters() {
      this.keyword = ''
      this.filter = 'all'
      this.currentPage = 1
      this.loadModels()
    },
    initial(name) {
      return (name || '?').trim().charAt(0).toUpperCase()
    },
    modelBrand(model) {
      const identity = [model && model.name, model && model.modelname]
        .filter(Boolean)
        .join(' ')
        .toLowerCase()
      if (identity.includes('claude')) return 'Claude'
      if (identity.includes('deepseek')) return 'DeepSeek'
      if (/\bgpt(?:[-_. ]|\d|$)/.test(identity)) return 'OpenAI'
      return ''
    },
    modelLogo(model) {
      const logos = {
        Claude: '/model-logos/claude.svg',
        DeepSeek: '/model-logos/deepseek.svg',
        OpenAI: '/model-logos/openai.svg'
      }
      return logos[this.modelBrand(model)] || ''
    },
    providerColor(provider) {
      return PROVIDER_COLORS[provider] || '#4b8ef7'
    },
    modelTypeLabel(modelType) {
      const found = this.options.modelTypes.find((t) => t.value === modelType)
      return found ? found.label : '未知'
    },
    cardTags(model) {
      const tags = []
      if (model.createType === 0) tags.push('系统内置')
      const { supportsImage, maxInputKTokens } = parseModelParam(model.modelParam)
      if (typeof supportsImage === 'boolean') tags.push(formatImageSupport(supportsImage))
      if (maxInputKTokens > 0) tags.push('上下文 ' + formatKTokens(maxInputKTokens))
      return tags
    },
    formatTime(value, dateOnly = false) {
      if (!value) return '—'
      const date = new Date(value)
      if (isNaN(date.getTime())) return '—'
      return dateOnly ? date.toLocaleDateString('zh-CN') : date.toLocaleString('zh-CN', { hour12: false })
    },
    toast(text, isError = false) {
      this.$message({ message: text, type: isError ? 'error' : 'success', duration: 2400 })
    }
  }
}
</script>

<style lang="scss" scoped>
.af-content { min-height: 0; padding: 14px 18px 12px; }
.af-content__inner { height: 100%; }
.af-list-toolbar { flex: none; margin-bottom: 10px; }
.af-grid {
  container: model-grid / size;
  flex: 1;
  min-height: 0;
  align-content: start;
  overflow-y: auto;
  padding: 4px;
  gap: 10px;
}
.af-pagination {
  flex: none;
  padding-top: 10px;
  .el-pagination { max-width: 100%; overflow-x: auto; }
}
.af-model-card {
  min-width: 0;
  padding: 10px 12px;
  &__head { gap: 8px; margin-bottom: 6px; }
  &__heading { flex: 1; }
  &__avatar {
    width: 34px;
    height: 34px;
    img { width: 25px; height: 25px; }
  }
  &__provider, &__desc {
    display: block;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__desc { min-height: 0; margin: 0 0 7px; font-size: 12px; line-height: 18px; }
  &__tags { gap: 4px; margin-bottom: 8px; }
  &__footer { padding-top: 7px; justify-content: flex-end; }
  &__ops .af-btn { padding-inline: 6px; }
}
.model-date { flex: none; font-size: 11px; color: #667085; }

@container model-grid (min-height: 550px) {
  .af-model-card {
    padding-block: 14px;
    &__head { margin-bottom: 10px; }
    &__footer { padding-top: 11px; }
  }
}

.af-copy-tip {
  margin: -4px 0 14px;
  padding: 8px 12px;
  border-radius: 8px;
  background: #f2f7ff;
  border: 1px solid #e2ecfd;
  color: #3b6fb6;
}

/* 高级参数折叠区：标题行左侧说明、右侧参数摘要，风格对齐 af-form-tip 的浅色系 */
.af-advanced {
  margin: 4px 0 8px;

  &__toggle {
    /* 紧凑胶囊：宽度只包住内容，不占满整行 */
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 5px 10px;
    border: 1px dashed #c9d8ec;
    border-radius: 16px;
    background: #fafcff;
    color: #3b6fb6;
    font-size: 12px;
    cursor: pointer;
    transition: background 0.2s;
    outline: none;

    &:hover {
      background: #f2f7ff;
    }
  }

  &__summary {
    color: #8ba3c2;
    font-size: 12px;
    max-width: 200px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__arrow {
    width: 12px;
    height: 12px;
    flex-shrink: 0;
    transition: transform 0.2s;

    &.is-open {
      transform: rotate(180deg);
    }
  }

  /* 展开后内容与标题行保持间距，贴齐其他表单项节奏 */
  &__body {
    margin-top: 12px;
  }

  /* 标题行容器：折叠胶囊在左、匹配按钮在右 */
  &__bar {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  /* 匹配系统默认：实底小按钮，与折叠胶囊形成主次 */
  &__match {
    margin-left: auto;
    padding: 5px 12px;
    border: none;
    border-radius: 16px;
    background: #3b6fb6;
    color: #fff;
    font-size: 12px;
    cursor: pointer;
    white-space: nowrap;
    transition: background 0.2s;
    outline: none;

    &:hover:not(:disabled) {
      background: #2f5a99;
    }

    &:disabled {
      background: #b9cbde;
      cursor: not-allowed;
    }
  }
}

/* 双列容量参数下方的合并提示：负 margin 收进表单行距，避免多占一行视觉空隙 */
.af-param-tip {
  margin: -8px 0 16px;
}

.af-dialog-footer {
  display: flex;
  align-items: center;
  gap: 8px;

  &__spacer {
    flex: 1;
  }
}
</style>
