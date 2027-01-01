<template>
  <div class="knowledge-container">
    <div class="page-header">
      <!--      <h2></h2>-->
      <div class="header-actions">
        <!-- 搜索框 -->
        <el-input
            v-model="searchQuery"
            placeholder="搜索知识库名称"
            prefix-icon="el-icon-search"
            clearable
            style="width: 200px; margin-right: 12px;"
            @keyup.enter.native="handleSearch"
            @clear="handleSearch"
        ></el-input>

        <el-dropdown @command="handleCreateCommand">
          <el-button type="primary" icon="el-icon-plus">
            新建知识库<i class="el-icon-arrow-down el-icon--right"></i>
          </el-button>
          <el-dropdown-menu slot="dropdown">
            <el-dropdown-item command="custom">自定义知识库</el-dropdown-item>
            <el-dropdown-item command="yuque">语雀知识库</el-dropdown-item>
          </el-dropdown-menu>
        </el-dropdown>
        <el-button
            icon="el-icon-upload2"
            :loading="importLoading"
            @click="selectKnowledgeZip()">
          导入知识库
        </el-button>
      </div>
    </div>

    <!-- 分页卡片网格 - 带骨架屏 -->
    <div class="knowledge-grid" v-loading="loading" element-loading-background="rgba(255, 255, 255, 0.5)">
      <!-- 骨架屏 -->
      <template v-if="loading">
        <div v-for="n in pagination.pageSize" :key="n" class="knowledge-card skeleton">
          <div class="card-header">
            <el-skeleton-item variant="circle" style="width:36px;height:36px" />
            <el-skeleton-item variant="text" style="width:60%" />
          </div>
          <div class="card-desc">
            <div class="skeleton-line"></div>
            <div class="skeleton-line" style="width: 80%;"></div>
            <div class="skeleton-line" style="width: 60%;"></div>
          </div>
          <div class="card-footer">
            <div class="skeleton-doc-count"></div>
            <div class="card-actions">
              <div class="skeleton-tag-small"></div>
              <div class="skeleton-button"></div>
              <div class="skeleton-button"></div>
              <div class="skeleton-button"></div>
            </div>
          </div>
        </div>
      </template>

      <!-- 实际数据 -->
      <template v-else-if="knowledgeList.length > 0">
        <div
            v-for="item in knowledgeList"
            :key="item.id"
            class="knowledge-card"
            @click="viewKnowledge(item)">

          <div class="card-header">
            <el-avatar
                class="knowledge-logo"
                :size="36"
                :src="getAvatar(item.type)"
                shape="square">
            </el-avatar>
            <div class="card-title">
              <el-tooltip
                  effect="dark"
                  :content="item.name"
                  placement="top"
                  :disabled="!item.name">
                <div class="title">{{ item.name }}</div>
              </el-tooltip>
              <div class="title-meta">
                <span class="doc-count-badge">
                  <i class="el-icon-document"></i>
                  {{ item.documentCount || 0 }} 篇文档
                </span>
              </div>
            </div>
            <div class="card-header-extra">
              <el-tag v-if="item.type === 'YUQUE'" class="type-tag type-tag-yuque" size="mini" type="success">语雀</el-tag>
              <el-tag v-else class="type-tag" size="mini" type="info">自定义</el-tag>
            </div>
          </div>
          <div class="card-desc">
            <div class="desc-item" :title="item.description">
              {{ item.description || '暂无描述' }}
            </div>
          </div>
          <div class="card-footer">
            <div class="card-time-meta">
              <span class="time-item" :title="`创建时间：${formatFullDate(item.createTime)}`">
                <i class="el-icon-folder-add"></i>
                {{ formatCompactDate(item.createTime) }}
              </span>
              <span class="time-item" :title="`更新时间：${formatFullDate(item.modifyTime)}`">
                <i class="el-icon-edit"></i>
                {{ formatCompactDate(item.modifyTime) }}
              </span>
            </div>
            <div class="card-actions">
              <el-tag
                  class="status-tag"
                  :class="item.isPublic === 1 ? 'status-tag-public' : 'status-tag-private'"
                  :type="item.isPublic === 1 ? 'success' : 'danger'"
                  size="small">
                {{ item.isPublic === 1 ? '已开放' : '未开放' }}
              </el-tag>
              <el-button
                  v-if="item.type === 'CUSTOM'"
                  size="mini"
                  type="text"
                  icon="el-icon-upload2"
                  title="导入ZIP并同步"
                  @click.stop="selectKnowledgeZip(item)">
              </el-button>
              <el-button
                  size="mini"
                  type="text"
                  icon="el-icon-download"
                  title="导出ZIP"
                  @click.stop="exportKnowledgeZip(item)">
              </el-button>
              <el-button
                  size="mini"
                  type="text"
                  icon="el-icon-edit"
                  @click.stop="editKnowledge(item)">
              </el-button>
              <el-button
                  size="mini"
                  type="text"
                  icon="el-icon-delete"
                  style="color: #F56C6C"
                  @click.stop="deleteKnowledge(item)">
              </el-button>
            </div>
          </div>
        </div>
      </template>

      <!-- 空状态 -->
      <div v-else class="empty-state">
        <i class="el-icon-files"></i>
        <p>{{ searchQuery ? '暂无搜索结果' : '暂无知识库数据' }}</p>
        <el-button type="primary" @click="createKnowledge('CUSTOM')">创建第一个知识库</el-button>
      </div>
    </div>

    <!-- 分页组件 -->
    <div class="pagination-container" v-if="total > 0">
      <el-pagination
          @size-change="handleSizeChange"
          @current-change="handleCurrentChange"
          :current-page="pagination.currentPage"
          :page-sizes="[10, 20, 30, 50]"
          :page-size="pagination.pageSize"
          layout="total, sizes, prev, pager, next, jumper"
          :total="total">
      </el-pagination>
    </div>

    <!-- 自定义知识库对话框 -->
    <el-dialog :title="dialogTitle" :visible.sync="dialogVisible" width="650px" v-if="form.type === 'CUSTOM'">
      <el-form :model="form" label-width="140px">
        <el-form-item label="知识库类型" v-if="dialogType === 'create'">
          <el-radio-group v-model="form.type">
            <el-radio label="CUSTOM">自定义知识库</el-radio>
            <el-radio label="YUQUE">语雀知识库</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="知识库名称" required>
          <el-input v-model="form.name" style="width: 80%;" placeholder="请输入知识库名称"></el-input>
        </el-form-item>
        <el-form-item label="描述信息">
          <el-input
              type="textarea"
              v-model="form.description"
              placeholder="请输入知识库描述"
              style="width: 80%;"
              :rows="3"></el-input>
        </el-form-item>
        <el-form-item label="状态" v-if="dialogType === 'edit'">
          <el-switch v-model="form.isPublic" :active-value="1" :inactive-value="0" active-text="开放" inactive-text="停止开放"></el-switch>
        </el-form-item>
      </el-form>
      <span slot="footer" class="dialog-footer">
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" @click="saveKnowledge">确 定</el-button>
      </span>
    </el-dialog>

    <!-- 语雀知识库对话框 -->
    <el-dialog :title="dialogTitle" :visible.sync="dialogVisible" width="700px" v-else>
      <el-form :model="form" label-width="140px">
        <el-form-item label="知识库类型" v-if="dialogType === 'create'">
          <el-radio-group v-model="form.type">
            <el-radio label="CUSTOM">自定义知识库</el-radio>
            <el-radio label="YUQUE">语雀知识库</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="知识库名称" required>
          <el-input v-model="form.name" style="width: 80%;" placeholder="请输入知识库名称"></el-input>
        </el-form-item>
        <el-form-item label="描述信息">
          <el-input
              type="textarea"
              v-model="form.description"
              placeholder="请输入知识库描述"
              style="width: 80%;"
              :rows="3"></el-input>
        </el-form-item>
        <el-form-item label="关联知识库URL" required>
          <el-input v-model="form.yuqueUrl" style="width: 80%;" placeholder="请输入语雀知识库URL"></el-input>
        </el-form-item>
        <el-form-item label="Open Token" required>
          <el-input v-model="form.yuqueToken" type="password" style="width: 80%;" placeholder="请输入语雀Open Token"></el-input>
        </el-form-item>
        <el-form-item label="状态" v-if="dialogType === 'edit'">
          <el-switch v-model="form.isPublic" :active-value="1" :inactive-value="0" active-text="开放" inactive-text="停止开放"></el-switch>
        </el-form-item>
      </el-form>
      <span slot="footer" class="dialog-footer">
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" @click="saveKnowledge">确 定</el-button>
      </span>
    </el-dialog>

    <el-dialog
        :title="importTargetKnowledge ? '同步覆盖自定义知识库' : '导入自定义知识库'"
        :visible.sync="importDialogVisible"
        width="560px"
        :close-on-click-modal="false"
        :close-on-press-escape="!importProgress.running"
        :show-close="!importProgress.running"
        :before-close="beforeCloseImportDialog"
        @closed="resetImportDialog">
      <el-form v-if="!importProgress.started" :model="importForm" label-width="110px">
        <el-alert
            class="import-compatibility-notice"
            title="导入文件兼容性说明"
            description="当前仅支持导入由本平台“导出知识库”功能生成的 ZIP 压缩包，暂不保证兼容其他平台或自行制作的 ZIP 文件。"
            type="warning"
            :closable="false"
            show-icon>
        </el-alert>
        <div v-if="importTargetKnowledge" class="import-scope-notice">
          <div class="import-scope-title">
            <i class="el-icon-warning-outline"></i>
            即将同步覆盖“{{ importTargetKnowledge.name }}”
          </div>
          <ul>
            <li>按照 ZIP 中的目录层级和文件名称定位节点。</li>
            <li>同路径同名文档将覆盖正文，并重新同步。</li>
            <li>ZIP 中新增的分组和文档会创建，静态资源会重新上传。</li>
            <li>ZIP 中未出现的历史节点不会删除。</li>
            <li>任务按批次执行；失败前已经成功的文档会保留，可重新导入继续同步。</li>
          </ul>
        </div>
        <el-form-item v-if="!importTargetKnowledge" label="知识库名称" required>
          <el-input
              v-model.trim="importForm.name"
              maxlength="255"
              show-word-limit
              placeholder="请输入一个未被使用的知识库名称"
              @input="handleImportNameInput"
              @blur="checkImportKnowledgeName">
          </el-input>
          <div v-if="importNameChecking" class="import-form-tip">正在检查名称...</div>
          <div v-else-if="importNameAvailable === true" class="import-form-tip is-success">该名称可以使用</div>
          <div v-else-if="importNameAvailable === false" class="import-form-tip is-error">该知识库名称已存在，请修改</div>
          <div v-else class="import-form-tip">导入后固定创建为自定义知识库。</div>
        </el-form-item>
        <el-form-item label="知识库 ZIP" required>
          <el-upload
              action="#"
              accept=".zip,application/zip"
              :auto-upload="false"
              :limit="1"
              :file-list="importFileList"
              :on-change="handleImportDialogFileChange"
              :on-remove="handleImportDialogFileRemove"
              :on-exceed="handleImportDialogFileExceed">
            <el-button icon="el-icon-folder-opened">选择 ZIP 文件</el-button>
          </el-upload>
          <div class="import-form-tip">仅支持 ZIP 格式，文件大小不超过 {{ importMaxFileSizeText }}。</div>
        </el-form-item>
      </el-form>
      <div v-else class="import-progress-panel">
        <div class="import-progress-title">
          {{ importProgress.running ? '正在逐篇保存并同步向量' : importProgress.statusText }}
        </div>
        <el-progress
            :percentage="importProgress.percentage"
            :status="importProgress.progressStatus">
        </el-progress>
        <div class="import-progress-detail">
          已完成 {{ importProgress.completedDocuments }} / {{ importProgress.totalDocuments }} 篇
        </div>
        <el-alert
            v-if="importProgress.errorMessage"
            :title="importProgress.errorMessage"
            type="error"
            :closable="false"
            show-icon>
        </el-alert>
        <div class="import-form-tip">每篇文档完成元数据保存和 embedding 后，进度才会增加。</div>
      </div>
      <span v-if="!importProgress.started" slot="footer" class="dialog-footer">
        <el-button @click="importDialogVisible = false">取 消</el-button>
        <el-button type="primary" :loading="importLoading" @click="confirmCreateKnowledgeImport">
          {{ importTargetKnowledge ? '确认同步覆盖' : '导 入' }}
        </el-button>
      </span>
      <span v-else slot="footer" class="dialog-footer">
        <el-button :disabled="importProgress.running" @click="importDialogVisible = false">关 闭</el-button>
      </span>
    </el-dialog>

    <el-dialog
        title="导出知识库"
        :visible.sync="exportDialogVisible"
        width="560px"
        :close-on-click-modal="false"
        :close-on-press-escape="!exportProgress.running"
        :show-close="!exportProgress.running"
        :before-close="beforeCloseExportDialog"
        @closed="resetExportDialog">
      <div v-if="!exportProgress.started" class="export-confirm-panel">
        <div class="export-summary-card">
          <div class="export-summary-header">
            <span class="export-summary-icon">
              <i class="el-icon-document"></i>
            </span>
            <div>
              <div class="export-summary-title">
                {{ exportTargetKnowledge ? exportTargetKnowledge.name : '' }}
              </div>
              <div class="export-summary-subtitle">将生成一个保持原有目录结构的 ZIP 文件</div>
            </div>
          </div>
          <div class="export-capability-list">
            <div>
              <i class="el-icon-check"></i>
              导出全部分组和 Markdown 文档
            </div>
            <div>
              <i class="el-icon-check"></i>
              本地已上传资源统一保存到根目录 assets
            </div>
            <div>
              <i class="el-icon-check"></i>
              后台生成并实时展示处理进度
            </div>
          </div>
        </div>

        <div
            class="export-resource-option"
            :class="{ 'is-enabled': exportOptions.downloadRemoteResources }">
          <div class="export-option-header">
            <el-checkbox v-model="exportOptions.downloadRemoteResources">
              下载外网静态资源
            </el-checkbox>
            <el-tag
                v-if="exportOptions.downloadRemoteResources"
                size="mini"
                type="warning"
                effect="plain">
              可能增加导出耗时
            </el-tag>
          </div>
          <div class="export-option-description">
            识别 Markdown 中的 HTTP/HTTPS 图片等资源，并保存到根目录 assets。
          </div>
          <div class="export-option-result">
            <i :class="exportOptions.downloadRemoteResources
              ? 'el-icon-folder-opened'
              : 'el-icon-link'">
            </i>
            <span v-if="exportOptions.downloadRemoteResources">
              资源下载后，文档链接将改写为 ZIP 内的相对路径
            </span>
            <span v-else>
              外网资源不会下载，文档中将保留原始链接
            </span>
          </div>
        </div>
      </div>
      <div v-else class="import-progress-panel">
        <div class="import-progress-title">
          {{ exportProgress.running ? '正在生成知识库 ZIP' : exportProgress.statusText }}
        </div>
        <div v-if="exportTargetKnowledge" class="export-knowledge-name">
          {{ exportTargetKnowledge.name }}
        </div>
        <div class="export-progress-label">文档同步进度</div>
        <el-progress
            :percentage="exportProgress.percentage"
            :status="exportProgress.progressStatus">
        </el-progress>
        <div class="import-progress-detail">
          导出范围：{{ exportProgress.documentCount }} 篇文档
          <template v-if="exportProgress.directoryCount > 0">
            、{{ exportProgress.directoryCount }} 个分组
          </template>
        </div>
        <div v-if="exportProgress.running" class="export-progress-detail">
          <span>
            已同步文档
            {{ exportProgress.completedDocuments === null ? '--' : exportProgress.completedDocuments }} /
            {{ exportProgress.documentCount }} 篇
          </span>
          <span>{{ exportStageText }} · 已耗时 {{ exportElapsedText }}</span>
        </div>
        <el-alert
            v-if="exportProgress.errorMessage"
            :title="exportProgress.errorMessage"
            type="error"
            :closable="false"
            show-icon>
        </el-alert>
        <div class="import-form-tip">
          进度条表示文档同步情况；静态资源、ZIP打包和完整性校验进度请查看当前阶段。
        </div>
      </div>
      <span slot="footer" class="dialog-footer">
        <template v-if="!exportProgress.started">
          <el-button @click="exportDialogVisible = false">取 消</el-button>
          <el-button type="primary" :loading="exportLoading" @click="confirmKnowledgeExport">
            确认导出
          </el-button>
        </template>
        <el-button
            v-else-if="exportProgress.status === 'SUCCESS'"
            type="primary"
            @click="downloadExportResult">
          下载 ZIP
        </el-button>
        <el-button
            v-if="exportProgress.started"
            :disabled="exportProgress.running"
            @click="exportDialogVisible = false">
          关 闭
        </el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import {
  queryKnowledgeBasePage,
  upsertKnowledgeBase,
  deleteKnowledgeBase,
  checkKnowledgeBaseNameAvailable
} from '../../api/knowledgebaseApi'
import {
  startCustomKnowledgeExport,
  getCustomKnowledgeExportProgress,
  createCustomKnowledgeExportDownloadTicket,
  getCustomKnowledgeExportDownloadUrl,
  importCustomKnowledgeZip,
  getCustomKnowledgeImportProgress
} from '../../api/customKnowledgeDocumentApi'
import yuqueLogoImg from '../../assets/images/knowledge/yuque.png'
import customKnowledgeLogoImg from '../../assets/images/knowledge/custom-knowledge-logo.png'

const MAX_KNOWLEDGE_IMPORT_FILE_MB =
  Number(import.meta.env.VITE_KNOWLEDGE_IMPORT_MAX_FILE_MB) || 10
const MAX_KNOWLEDGE_IMPORT_FILE_BYTES =
  MAX_KNOWLEDGE_IMPORT_FILE_MB * 1024 * 1024
const KNOWLEDGE_IMPORT_MAX_FILE_SIZE_TEXT =
  MAX_KNOWLEDGE_IMPORT_FILE_MB >= 1024
    ? `${MAX_KNOWLEDGE_IMPORT_FILE_MB / 1024}GB`
    : `${MAX_KNOWLEDGE_IMPORT_FILE_MB}MB`

export default {
  name: 'KnowledgeList',
  data() {
    return {
      searchQuery: '',
      dialogVisible: false,
      dialogTitle: '新建知识库',
      dialogType: 'create', // 'create' or 'edit'
      form: {
        id: null,
        type: 'CUSTOM',
        name: '',
        description: '',
        isPublic: 0,
        yuqueUrl: '',
        yuqueToken: ''
      },
      knowledgeList: [],
      loading: true,
      lastYuqueUrl: '',
      lastYuqueToken: '',

      // 分页参数
      pagination: {
        currentPage: 1,
        pageSize: 10
      },
      total: 0,

      importLoading: false,
      importMaxFileSizeText: KNOWLEDGE_IMPORT_MAX_FILE_SIZE_TEXT,
      importTargetKnowledge: null,
      importDialogVisible: false,
      importForm: {
        name: '',
        file: null
      },
      importFileList: [],
      importNameChecking: false,
      importNameAvailable: null,
      importLastCheckedName: '',
      importProgress: {
        started: false,
        running: false,
        syncRecordId: null,
        knowledgeBaseId: null,
        totalDocuments: 0,
        completedDocuments: null,
        percentage: 0,
        statusText: '',
        progressStatus: null,
        errorMessage: '',
        timer: null
      },
      exportTargetKnowledge: null,
      exportDialogVisible: false,
      exportLoading: false,
      exportOptions: {
        downloadRemoteResources: true
      },
      exportProgress: {
        started: false,
        running: false,
        taskId: null,
        documentCount: 0,
        directoryCount: 0,
        totalItems: 0,
        completedItems: 0,
        completedDocuments: 0,
        elapsedMillis: 0,
        startedAt: 0,
        percentage: 0,
        status: '',
        statusText: '正在准备导出',
        progressStatus: null,
        errorMessage: '',
        timer: null
      },

      // 搜索防抖
      searchTimer: null
    }
  },
  computed: {
    filteredKnowledge() {
      // 由于已经是分页查询，不需要前端过滤
      return this.knowledgeList
    },
    exportStageText() {
      const progress = this.exportProgress
      const nodeCount = progress.documentCount + progress.directoryCount
      const resourceCount = Math.max(0, progress.totalItems - nodeCount * 2 - 2)
      if (progress.completedItems < nodeCount) {
        return '正在扫描文档中的静态资源'
      }
      if (progress.completedItems < nodeCount + resourceCount) {
        return '正在保存静态资源'
      }
      if (progress.completedItems < progress.totalItems - 2) {
        return '正在按目录结构写入文档'
      }
      if (progress.completedItems < progress.totalItems - 1) {
        return '正在打包 ZIP'
      }
      return '正在校验 ZIP'
    },
    exportElapsedText() {
      const totalSeconds = Math.max(0, Math.floor(this.exportProgress.elapsedMillis / 1000))
      const minutes = Math.floor(totalSeconds / 60)
      const seconds = totalSeconds % 60
      return minutes > 0 ? `${minutes}分${seconds}秒` : `${seconds}秒`
    }
  },
  created() {
    this.fetchKnowledgePage()
  },
  methods: {
    // =====分页相关方法=====
    async fetchKnowledgePage() {
      this.loading = true
      try {
        const params = {
          currentPage: this.pagination.currentPage,
          pageSize: this.pagination.pageSize,
          name: this.searchQuery || undefined
        }

        const response = await queryKnowledgeBasePage(params)
        const pageResult = response.data

        this.knowledgeList = pageResult.data || []
        this.total = pageResult.totalCount || 0

        // 更新分页信息
        this.pagination.currentPage = pageResult.currentPage || 1
        this.pagination.pageSize = pageResult.pageSize || 10
      } catch (error) {
        console.error('获取知识库列表失败:', error)
        this.$message.error('获取知识库列表失败')
        this.knowledgeList = []
        this.total = 0
      } finally {
        this.loading = false
      }
    },

    // 搜索处理
    handleSearch() {
      this.pagination.currentPage = 1
      this.fetchKnowledgePage()
    },

    // 每页条数变化
    handleSizeChange(val) {
      this.pagination.pageSize = val
      this.pagination.currentPage = 1
      this.fetchKnowledgePage()
    },

    // 页码变化
    handleCurrentChange(val) {
      this.pagination.currentPage = val
      this.fetchKnowledgePage()
    },

    getAvatar(type) {
      if (type === 'YUQUE') {
        return yuqueLogoImg
      }
      const avatars = {
        'CUSTOM': customKnowledgeLogoImg
      }
      return avatars[type] || 'https://cdn-icons-png.flaticon.com/512/3135/3135715.png'
    },
    formatFullDate(value) {
      if (!value) return '-'

      if (typeof value === 'string') {
        const normalized = value.trim()
        if (!normalized) return '-'

        const matched = normalized.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?/)
        if (matched) {
          return `${matched[1]}-${matched[2]}-${matched[3]} ${matched[4]}:${matched[5]}`
        }
      }

      const date = new Date(value)
      if (Number.isNaN(date.getTime())) return '-'

      const pad = num => String(num).padStart(2, '0')
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
    },
    formatCompactDate(value) {
      if (!value) return '-'

      if (typeof value === 'string') {
        const normalized = value.trim()
        if (!normalized) return '-'

        const matched = normalized.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?/)
        if (matched) {
          return `${matched[1]}-${matched[2]}-${matched[3]}`
        }
      }

      const date = new Date(value)
      if (Number.isNaN(date.getTime())) return '-'

      const pad = num => String(num).padStart(2, '0')
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
    },
    handleCreateCommand(command) {
      this.createKnowledge(command.toUpperCase())
    },
    selectKnowledgeZip(item = null) {
      if (this.importLoading) return
      this.resetImportDialog()
      this.importTargetKnowledge = item
      this.importDialogVisible = true
    },
    handleImportDialogFileChange(file, fileList) {
      const rawFile = file && file.raw
      if (!rawFile || !rawFile.name.toLowerCase().endsWith('.zip')) {
        this.$message.warning('请选择ZIP压缩包')
        this.importForm.file = null
        this.importFileList = []
        return
      }
      if (rawFile.size > MAX_KNOWLEDGE_IMPORT_FILE_BYTES) {
        this.$message.warning(`ZIP文件不能超过${KNOWLEDGE_IMPORT_MAX_FILE_SIZE_TEXT}`)
        this.importForm.file = null
        this.importFileList = []
        return
      }
      this.importForm.file = rawFile
      this.importFileList = fileList.slice(-1)
      if (!this.importTargetKnowledge && !this.importForm.name) {
        this.importForm.name = rawFile.name.replace(/\.zip$/i, '')
        this.handleImportNameInput()
      }
    },
    handleImportDialogFileRemove() {
      this.importForm.file = null
      this.importFileList = []
    },
    handleImportDialogFileExceed() {
      this.$message.warning('一次只能选择一个ZIP压缩包，请先移除当前文件')
    },
    resetImportDialog() {
      this.clearImportProgressTimer()
      this.importForm = {
        name: '',
        file: null
      }
      this.importFileList = []
      this.importNameChecking = false
      this.importNameAvailable = null
      this.importLastCheckedName = ''
      this.importTargetKnowledge = null
      this.importProgress = {
        started: false,
        running: false,
        syncRecordId: null,
        knowledgeBaseId: null,
        totalDocuments: 0,
        completedDocuments: 0,
        percentage: 0,
        statusText: '',
        progressStatus: null,
        errorMessage: '',
        timer: null
      }
    },
    handleImportNameInput() {
      this.importNameAvailable = null
      this.importLastCheckedName = ''
    },
    async checkImportKnowledgeName() {
      const name = (this.importForm.name || '').trim()
      if (!name) {
        this.importNameAvailable = null
        this.importLastCheckedName = ''
        return false
      }
      if (this.importLastCheckedName === name && this.importNameAvailable !== null) {
        return this.importNameAvailable
      }
      this.importNameChecking = true
      try {
        const response = await checkKnowledgeBaseNameAvailable(name)
        const available = response.data === true
        if ((this.importForm.name || '').trim() === name) {
          this.importNameAvailable = available
          this.importLastCheckedName = name
        }
        return available
      } catch (error) {
        console.error('检查知识库名称失败:', error)
        this.$message.error('检查知识库名称失败，请稍后重试')
        return false
      } finally {
        this.importNameChecking = false
      }
    },
    async confirmCreateKnowledgeImport() {
      if (!this.importForm.file) {
        this.$message.warning('请选择要导入的ZIP压缩包')
        return
      }
      if (this.importTargetKnowledge) {
        await this.executeKnowledgeImport(this.importForm.file, {
          knowledgeBaseId: this.importTargetKnowledge.id
        })
        return
      }
      const knowledgeBaseName = (this.importForm.name || '').trim()
      if (!knowledgeBaseName) {
        this.$message.warning('请输入知识库名称')
        return
      }
      const nameAvailable = await this.checkImportKnowledgeName()
      if (!nameAvailable) {
        if (this.importNameAvailable === false) {
          this.$message.warning('知识库名称已存在，请修改后再导入')
        }
        return
      }
      await this.executeKnowledgeImport(this.importForm.file, {
        knowledgeBaseName
      })
    },
    async executeKnowledgeImport(file, options) {
      if (!file || file.size > MAX_KNOWLEDGE_IMPORT_FILE_BYTES) {
        this.$message.warning(`ZIP文件不能超过${KNOWLEDGE_IMPORT_MAX_FILE_SIZE_TEXT}`)
        return false
      }
      this.importLoading = true
      try {
        const response = await importCustomKnowledgeZip(file, options)
        const result = response.data || {}
        this.importProgress.started = true
        this.importProgress.running = true
        this.importProgress.syncRecordId = result.syncRecordId
        this.importProgress.knowledgeBaseId = result.knowledgeBaseId
        this.importProgress.totalDocuments = result.totalDocuments || 0
        this.importProgress.completedDocuments = 0
        this.importProgress.percentage = 0
        this.importProgress.statusText = '正在导入'
        this.importProgress.progressStatus = null
        this.importProgress.errorMessage = ''
        this.pollImportProgress()
        return true
      } catch (error) {
        console.error('导入知识库失败:', error)
        const rawMessage = error && error.message ? error.message : ''
        const responseMessage = error && error.response && error.response.data
          ? error.response.data.msg
          : ''
        let message = responseMessage || (error && error.msg ? error.msg : rawMessage)
        if (error && error.response && error.response.status === 413) {
          message = responseMessage ||
            `ZIP文件超过服务端允许的大小（前端当前限制为${KNOWLEDGE_IMPORT_MAX_FILE_SIZE_TEXT}）`
        } else if (rawMessage === 'Network Error') {
          message = 'ZIP上传连接中断，请确认后端服务已启动并允许当前文件大小后重试'
        } else if (rawMessage.includes('timeout')) {
          message = 'ZIP上传或校验超时，请检查网络后重试'
        }
        this.$message.error(message || '导入知识库失败')
        return false
      } finally {
        this.importLoading = false
      }
    },
    async pollImportProgress() {
      if (!this.importProgress.running || !this.importProgress.syncRecordId) return
      try {
        const response = await getCustomKnowledgeImportProgress(this.importProgress.syncRecordId)
        const progress = response.data || {}
        const total = Number(progress.totalDocuments || 0)
        const completed = Number(progress.completedDocuments || 0)
        this.importProgress.totalDocuments = total
        this.importProgress.completedDocuments = completed
        this.importProgress.percentage = total === 0
          ? (progress.status === 'SUCCESS' ? 100 : 0)
          : Math.min(100, Math.floor(completed * 100 / total))

        if (progress.status === 'SUCCESS') {
          this.importProgress.running = false
          this.importProgress.percentage = 100
          this.importProgress.statusText = '导入完成'
          this.importProgress.progressStatus = 'success'
          this.$message.success(`导入完成，共保存并同步向量 ${completed} 篇`)
          await this.fetchKnowledgePage()
          return
        }
        if (progress.status === 'FAILED') {
          this.importProgress.running = false
          this.importProgress.statusText = '导入失败'
          this.importProgress.progressStatus = 'exception'
          this.importProgress.errorMessage = progress.errorMessage || '导入任务执行失败'
          this.$message.error(this.importProgress.errorMessage)
          await this.fetchKnowledgePage()
          return
        }
      } catch (error) {
        console.error('查询导入进度失败:', error)
      }
      this.importProgress.timer = setTimeout(this.pollImportProgress, 1500)
    },
    clearImportProgressTimer() {
      if (this.importProgress && this.importProgress.timer) {
        clearTimeout(this.importProgress.timer)
        this.importProgress.timer = null
      }
    },
    beforeCloseImportDialog(done) {
      if (this.importProgress.running) {
        this.$message.warning('文档正在逐篇导入，请等待任务完成')
        return
      }
      done()
    },
    async exportKnowledgeZip(item) {
      if (this.exportProgress.running) {
        this.$message.warning('已有知识库正在导出，请等待任务完成')
        return
      }
      this.resetExportDialog()
      this.exportTargetKnowledge = item
      this.exportDialogVisible = true
    },
    async confirmKnowledgeExport() {
      if (!this.exportTargetKnowledge || this.exportLoading) return
      this.exportLoading = true
      this.exportProgress.started = true
      this.exportProgress.running = true
      this.exportProgress.startedAt = Date.now()
      try {
        const response = await startCustomKnowledgeExport(
          this.exportTargetKnowledge.id,
          this.exportOptions
        )
        const task = response.data || {}
        this.exportProgress.taskId = task.taskId
        this.exportProgress.documentCount = Number(task.documentCount || 0)
        this.exportProgress.directoryCount = Number(task.directoryCount || 0)
        this.exportProgress.totalItems = Number(task.totalItems || 0)
        this.pollExportProgress()
      } catch (error) {
        console.error('启动知识库导出失败:', error)
        this.exportProgress.running = false
        this.exportProgress.status = 'FAILED'
        this.exportProgress.statusText = '导出失败'
        this.exportProgress.progressStatus = 'exception'
        this.exportProgress.errorMessage = error.msg || error.message || '启动知识库导出失败'
        this.$message.error(this.exportProgress.errorMessage)
      } finally {
        this.exportLoading = false
      }
    },
    async pollExportProgress() {
      if (!this.exportProgress.running || !this.exportProgress.taskId) return
      try {
        const response = await getCustomKnowledgeExportProgress(this.exportProgress.taskId)
        const progress = response.data || {}
        const total = Number(progress.totalItems || 0)
        const completed = Number(progress.completedItems || 0)
        const completedDocuments = progress.completedDocuments === undefined ||
          progress.completedDocuments === null
          ? null
          : Number(progress.completedDocuments)
        this.exportProgress.totalItems = total
        this.exportProgress.completedItems = completed
        this.exportProgress.completedDocuments = completedDocuments
        this.exportProgress.elapsedMillis = Math.max(
          Number(progress.elapsedMillis || 0),
          this.exportProgress.startedAt ? Date.now() - this.exportProgress.startedAt : 0
        )
        this.exportProgress.status = progress.status || ''
        this.exportProgress.percentage = completedDocuments === null
          ? 0
          : this.exportProgress.documentCount === 0
          ? (progress.status === 'SUCCESS' ? 100 : 0)
          : Math.min(
            100,
            Math.floor(completedDocuments * 100 / this.exportProgress.documentCount)
          )
        if (progress.status === 'SUCCESS') {
          this.exportProgress.running = false
          this.exportProgress.percentage = 100
          this.exportProgress.statusText = '导出完成'
          this.exportProgress.progressStatus = 'success'
          await this.downloadExportResult()
          return
        }
        if (progress.status === 'FAILED') {
          this.exportProgress.running = false
          this.exportProgress.statusText = '导出失败'
          this.exportProgress.progressStatus = 'exception'
          this.exportProgress.errorMessage = progress.errorMessage || '导出任务执行失败'
          this.$message.error(this.exportProgress.errorMessage)
          return
        }
      } catch (error) {
        console.error('查询导出进度失败:', error)
      }
      this.exportProgress.timer = setTimeout(this.pollExportProgress, 1500)
    },
    async downloadExportResult() {
      if (!this.exportProgress.taskId) return
      try {
        const response = await createCustomKnowledgeExportDownloadTicket(
          this.exportProgress.taskId
        )
        const ticket = response.data
        if (!ticket) {
          throw new Error('服务端未返回下载凭证')
        }
        const link = document.createElement('a')
        link.href = getCustomKnowledgeExportDownloadUrl(
          this.exportProgress.taskId,
          ticket
        )
        link.style.display = 'none'
        document.body.appendChild(link)
        link.click()
        window.setTimeout(() => document.body.removeChild(link), 1000)
        this.exportProgress.statusText = '导出完成，已开始下载'
        this.exportProgress.errorMessage = ''
        this.$message.success('已开始下载知识库 ZIP')
      } catch (error) {
        console.error('下载知识库导出文件失败:', error)
        this.exportProgress.statusText = '导出完成，下载失败'
        const message = error && error.message ? error.message : ''
        this.exportProgress.errorMessage = message || '获取下载凭证失败，请点击“下载 ZIP”重试'
        this.$message.error(this.exportProgress.errorMessage)
      }
    },
    clearExportProgressTimer() {
      if (this.exportProgress && this.exportProgress.timer) {
        clearTimeout(this.exportProgress.timer)
        this.exportProgress.timer = null
      }
    },
    resetExportDialog() {
      this.clearExportProgressTimer()
      this.exportTargetKnowledge = null
      this.exportLoading = false
      this.exportOptions = {
        downloadRemoteResources: true
      }
      this.exportProgress = {
        started: false,
        running: false,
        taskId: null,
        documentCount: 0,
        directoryCount: 0,
        totalItems: 0,
        completedItems: 0,
        completedDocuments: null,
        elapsedMillis: 0,
        startedAt: 0,
        percentage: 0,
        status: '',
        statusText: '正在准备导出',
        progressStatus: null,
        errorMessage: '',
        timer: null
      }
    },
    beforeCloseExportDialog(done) {
      if (this.exportProgress.running) {
        this.$message.warning('知识库正在导出，请等待任务完成')
        return
      }
      done()
    },
    viewKnowledge(item) {
      console.log('viewKnowledge item:', item)
      this.$router.push(`/knowledge/${item.id}`)
    },
    createKnowledge(type = 'CUSTOM') {
      this.dialogType = 'create'
      this.dialogTitle = type === 'YUQUE' ? '新建语雀知识库' : '新建自定义知识库'
      this.form = {
        id: null,
        type: type,
        name: '',
        description: '',
        isPublic: 0,
        yuqueUrl: '',
        yuqueToken: ''
      }
      this.dialogVisible = true
    },
    editKnowledge(item) {
      this.dialogType = 'edit'
      this.dialogTitle = item.type === 'YUQUE' ? '编辑语雀知识库' : '编辑自定义知识库'

      let yuqueConfig = {}
      try {
        yuqueConfig = item.sourceConfig ? JSON.parse(item.sourceConfig) : {}
      } catch (e) {
        console.error('解析语雀配置失败:', e)
      }

      this.form = {
        id: item.id,
        type: item.type,
        name: item.name,
        description: item.description,
        isPublic: item.isPublic,
        yuqueUrl: yuqueConfig.url || '',
        yuqueToken: yuqueConfig.token || ''
      }

      this.lastYuqueUrl = yuqueConfig.url || ''
      this.lastYuqueToken = yuqueConfig.token || ''
      this.dialogVisible = true
    },
    async saveKnowledge() {
      if (!this.form.name) {
        this.$message.warning('请输入知识库名称')
        return
      }

      if (this.form.type === 'YUQUE' && (!this.form.yuqueUrl || !this.form.yuqueToken)) {
        this.$message.warning('请输入语雀知识库URL和Open Token')
        return
      }

      try {
        if (this.form.type === 'YUQUE' && this.dialogType === 'edit' &&
            this.form.yuqueUrl !== this.lastYuqueUrl && this.form.yuqueToken === this.lastYuqueToken) {
          this.$message.warning('修改语雀地址后请重新输入 Token')
          return
        }
        const tokenToSave = this.form.yuqueToken
        const requestData = {
          id: this.form.id,
          title: this.form.name,
          description: this.form.description,
          type: this.form.type,
          config: {
            url: this.form.yuqueUrl,
            token: tokenToSave
          },
          isPublic: this.form.isPublic
        }

        const response = await upsertKnowledgeBase(requestData)
        const savedKnowledgeId = response && response.data ? response.data : null
        this.$message.success('保存成功')
        this.dialogVisible = false

        if (this.dialogType === 'create' && this.form.type === 'CUSTOM' && savedKnowledgeId) {
          this.$router.push(`/knowledge/${savedKnowledgeId}`)
          return
        }

        this.fetchKnowledgePage() // 刷新列表
      } catch (error) {
        console.error('保存知识库失败:', error)
        this.$message.error('保存知识库失败')
      }
    },
    deleteKnowledge(item) {
      this.$confirm(`确定要删除知识库 "${item.name}" 吗？删除后无法恢复`, '删除确认', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(async () => {
        try {
          await deleteKnowledgeBase(item.id)
          this.$message.success('删除成功')

          // 如果当前页只有一条数据且不是第一页，则返回上一页
          if (this.knowledgeList.length === 1 && this.pagination.currentPage > 1) {
            this.pagination.currentPage--
          }
          this.fetchKnowledgePage()
        } catch (error) {
          console.error('删除知识库失败:', error)
          this.$message.error('删除知识库失败')
        }
      }).catch(() => {
        this.$message.info('已取消删除')
      })
    }
  },
  beforeDestroy() {
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
    this.clearImportProgressTimer()
    this.clearExportProgressTimer()
  }
}
</script>

<style lang="scss" scoped>
.import-form-tip {
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
  line-height: 18px;
}

.import-form-tip.is-success {
  color: #67c23a;
}

.import-form-tip.is-error {
  color: #f56c6c;
}

.import-compatibility-notice {
  margin-bottom: 20px;
}

.import-compatibility-notice ::v-deep .el-alert__description {
  line-height: 1.6;
}

.import-scope-notice {
  margin-bottom: 20px;
  padding: 14px 16px;
  border: 1px solid #f5dab1;
  border-radius: 6px;
  background: #fdf6ec;
  color: #606266;
  font-size: 13px;
  line-height: 1.7;
}

.import-scope-title {
  margin-bottom: 8px;
  color: #b88230;
  font-weight: 600;
}

.import-scope-title i {
  margin-right: 6px;
}

.import-scope-notice ul {
  margin: 0;
  padding-left: 20px;
}

.export-confirm-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 2px 0 6px;
}

.export-summary-card {
  padding: 18px;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  background: #fafbfc;
}

.export-summary-header {
  display: flex;
  align-items: center;
  gap: 12px;
}

.export-summary-icon {
  display: inline-flex;
  flex: 0 0 38px;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: 8px;
  background: #ecf5ff;
  color: #409eff;
  font-size: 19px;
}

.export-summary-title {
  overflow: hidden;
  max-width: 420px;
  color: #303133;
  font-size: 15px;
  font-weight: 600;
  line-height: 22px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.export-summary-subtitle {
  margin-top: 2px;
  color: #909399;
  font-size: 12px;
  line-height: 18px;
}

.export-capability-list {
  display: grid;
  gap: 8px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid #ebeef5;
  color: #606266;
  font-size: 13px;
  line-height: 20px;
}

.export-capability-list i {
  margin-right: 8px;
  color: #67c23a;
  font-weight: 600;
}

.export-resource-option {
  padding: 16px 18px;
  border: 1px solid #dcdfe6;
  border-radius: 8px;
  background: #fff;
  transition: border-color 0.2s, background-color 0.2s;
}

.export-resource-option.is-enabled {
  border-color: #b3d8ff;
  background: #f7fbff;
}

.export-option-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.export-option-header ::v-deep .el-checkbox__label {
  color: #303133;
  font-size: 14px;
  font-weight: 600;
}

.export-option-description {
  margin: 9px 0 12px 24px;
  color: #909399;
  font-size: 12px;
  line-height: 18px;
}

.export-option-result {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin-left: 24px;
  padding: 9px 10px;
  border-radius: 5px;
  background: rgba(144, 147, 153, 0.08);
  color: #606266;
  font-size: 12px;
  line-height: 18px;
}

.export-resource-option.is-enabled .export-option-result {
  background: rgba(64, 158, 255, 0.08);
  color: #337ecc;
}

.export-option-result i {
  margin-top: 2px;
}

.import-progress-panel {
  padding: 10px 8px;
}

.import-progress-title {
  margin-bottom: 18px;
  color: #303133;
  font-size: 15px;
  font-weight: 500;
}

.import-progress-detail {
  margin: 10px 0 16px;
  color: #606266;
  font-size: 13px;
}

.export-knowledge-name {
  margin-bottom: 14px;
  color: #606266;
  font-size: 13px;
  text-align: center;
}

.export-progress-label {
  margin-bottom: 8px;
  color: #606266;
  font-size: 13px;
}

.export-progress-detail {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 10px;
  color: #909399;
  font-size: 13px;
}

.export-progress-detail span:last-child {
  text-align: right;
}

.knowledge-container {
  height: 100%;
  display: flex;
  flex-direction: column;
  padding: 0;
  background: linear-gradient(135deg, #f5f7fa 0%, #e8f4f8 100%);
  position: relative;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 40px;
  margin-bottom: 40px;
  padding: 0 10px;
  flex-shrink: 0;

  h2 {
    font-size: 20px;
    font-weight: 600;
    color: #333;
    margin: 0;
    background: linear-gradient(90deg, #409EFF, #67C23A);
    -webkit-background-clip: text;
    -webkit-text-fill-color: transparent;
  }

  .header-actions {
    display: flex;
    gap: 12px;
    align-items: center;
  }
}

.knowledge-grid {
  flex: 1;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 20px;
  align-content: start;
  min-height: 0;
  overflow-y: auto;
  padding: 0 10px 80px;
}

.knowledge-card {
  position: relative;
  background-color: #fff;
  border-radius: 8px;
  padding: 20px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
  transition: all 0.3s;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  height: 238px;
  border: 2px solid transparent;

  &:hover {
    transform: translateY(-5px);
    box-shadow: 0 8px 24px rgba(64, 158, 255, 0.15);
    border-color: rgba(64, 158, 255, 0.3);
  }

  // 骨架屏样式
  &.skeleton {
    pointer-events: none;
    border: 2px solid transparent;
    animation: skeleton-loading 1.5s ease-in-out infinite;

    .skeleton-avatar {
      width: 36px;
      height: 36px;
      background: linear-gradient(90deg, #f0f2f5 25%, #e6e8eb 50%, #f0f2f5 75%);
      background-size: 200% 100%;
      animation: skeleton-wave 1.5s ease-in-out infinite;
      border-radius: 4px;
      margin-right: 12px;
    }

    .skeleton-title {
      width: 120px;
      height: 20px;
      background: linear-gradient(90deg, #f0f2f5 25%, #e6e8eb 50%, #f0f2f5 75%);
      background-size: 200% 100%;
      animation: skeleton-wave 1.5s ease-in-out infinite;
      border-radius: 4px;
      margin-right: 8px;
    }

    .skeleton-tag {
      width: 50px;
      height: 20px;
      background: linear-gradient(90deg, #f0f2f5 25%, #e6e8eb 50%, #f0f2f5 75%);
      background-size: 200% 100%;
      animation: skeleton-wave 1.5s ease-in-out infinite;
      border-radius: 4px;
    }

    .skeleton-line {
      height: 16px;
      background: linear-gradient(90deg, #f0f2f5 25%, #e6e8eb 50%, #f0f2f5 75%);
      background-size: 200% 100%;
      animation: skeleton-wave 1.5s ease-in-out infinite;
      border-radius: 4px;
      margin-bottom: 8px;
    }

    .skeleton-doc-count {
      width: 80px;
      height: 16px;
      background: linear-gradient(90deg, #f0f2f5 25%, #e6e8eb 50%, #f0f2f5 75%);
      background-size: 200% 100%;
      animation: skeleton-wave 1.5s ease-in-out infinite;
      border-radius: 4px;
    }

    .skeleton-tag-small {
      width: 50px;
      height: 20px;
      background: linear-gradient(90deg, #f0f2f5 25%, #e6e8eb 50%, #f0f2f5 75%);
      background-size: 200% 100%;
      animation: skeleton-wave 1.5s ease-in-out infinite;
      border-radius: 4px;
      margin-right: 8px;
    }

    .skeleton-button {
      width: 24px;
      height: 24px;
      background: linear-gradient(90deg, #f0f2f5 25%, #e6e8eb 50%, #f0f2f5 75%);
      background-size: 200% 100%;
      animation: skeleton-wave 1.5s ease-in-out infinite;
      border-radius: 50%;
      margin-left: 4px;
    }

    .card-header {
      margin-bottom: 14px;
      display: flex;
      align-items: center;
    }

    .card-title {
      display: flex;
      align-items: center;
      flex: 1;
    }

    .card-actions {
      display: flex;
      align-items: center;
    }
  }

  &.add-card {
    border: 1px dashed #dcdfe6;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    color: #909399;

    i {
      font-size: 24px;
      margin-bottom: 10px;
    }

    &:hover {
      border-color: #409EFF;
      color: #409EFF;
      transform: translateY(-5px);
      box-shadow: 0 8px 24px rgba(64, 158, 255, 0.15);
    }
  }
}

@keyframes skeleton-loading {
  0% { opacity: 1; }
  50% { opacity: 0.7; }
  100% { opacity: 1; }
}

@keyframes skeleton-wave {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

.card-header {
  display: flex;
  align-items: center;
  margin-bottom: 15px;
  width: 100%;
  min-width: 0;
  gap: 8px;

  .knowledge-logo {
    flex: 0 0 auto;
    background-color: transparent;
    box-shadow: none;
  }

  .card-logo {
    flex: 0 0 auto;
    margin-right: 10px;
  }

  .card-title {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    justify-content: center;
  }

  .title {
    display: block;
    min-width: 0;
    font-size: 16px;
    font-weight: 600;
    color: #303133;
    line-height: 20px;

    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .title-meta {
    display: flex;
    align-items: center;
    margin-top: 4px;
    min-width: 0;
  }

  .doc-count-badge {
    display: inline-flex;
    align-items: center;
    max-width: 100%;
    padding: 1px 7px;
    border-radius: 999px;
    background: #f5f7fa;
    color: #7a8599;
    font-size: 11px;
    line-height: 18px;
    white-space: nowrap;

    i {
      margin-right: 4px;
      font-size: 11px;
      color: #9aa4b5;
    }
  }

  .type-tag {
    flex: 0 0 auto;
  }

  .card-header-extra {
    flex: 0 0 auto;
    display: inline-flex;
    align-items: center;
    gap: 8px;
  }
}

.card-desc {
  // 禁止被压缩，保证描述区始终有完整两行的高度
  flex: 1 0 auto;
  padding: 8px 0;

  .desc-item {
    font-size: 13px;
    color: #666;
    // 使用整数行高，避免 -webkit-line-clamp 对小数行高取整导致最后一行被裁一半
    line-height: 20px;
    display: -webkit-box;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    overflow: hidden;
    // 两行高度兜底，防止行数裁剪计算异常时出现半行
    max-height: 40px;
  }
}

.card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #999;
  margin-top: auto;

  .card-time-meta {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    justify-content: center;
    gap: 1px;
    color: #adb4c2;
    font-size: 9px;
    line-height: 13px;

    .time-item {
      display: inline-flex;
      align-items: center;
      max-width: 172px;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      letter-spacing: 0.1px;

      i {
        width: 11px;
        margin-right: 3px;
        font-size: 9px;
        color: #c2c8d3;
        transform: translateY(0.5px);
      }
    }
  }

  .card-actions {
    display: flex;
    align-items: center;

    .el-tag {
      margin-right: 8px;
    }

    .el-button {
      padding: 0;
      margin-left: 4px;
    }
  }
}

.empty-state {
  grid-column: 1 / -1;
  text-align: center;
  padding: 80px 20px;
  color: #909399;

  i {
    font-size: 64px;
    margin-bottom: 20px;
    display: block;
    opacity: 0.5;
  }

  p {
    margin: 0 0 20px 0;
    font-size: 16px;
    color: #606266;
  }
}

.pagination-container {
  flex-shrink: 0;
  display: flex;
  justify-content: flex-end;
  padding: 8px 6px 4px;

  :deep(.el-pagination) {
    font-size: 12px;

    .el-pagination__total,
    .el-pagination__jump,
    .el-pagination__sizes .el-input .el-input__inner {
      font-size: 12px;
    }

    .el-pager li {
      font-size: 12px;
      min-width: 24px;
      height: 24px;
      line-height: 24px;
    }

    .btn-prev,
    .btn-next {
      font-size: 12px;
      height: 24px;
      line-height: 24px;
    }

    .el-pagination__sizes {
      .el-input .el-input__inner {
        height: 24px;
        line-height: 24px;
      }
    }

    .el-pagination__jump {
      .el-input__inner {
        height: 24px;
        line-height: 24px;
      }
    }
  }
}

// 滚动条样式
.knowledge-grid::-webkit-scrollbar {
  width: 6px;
}

.knowledge-grid::-webkit-scrollbar-track {
  background: #f1f1f1;
  border-radius: 3px;
}

.knowledge-grid::-webkit-scrollbar-thumb {
  background: #c1c1c1;
  border-radius: 3px;
}

.knowledge-grid::-webkit-scrollbar-thumb:hover {
  background: #a8a8a8;
}

/* 100% 紧凑适配 */
.knowledge-container {
  font-size: 11px;
}

.page-header {
  padding: 0 4px;
  margin-bottom: 12px;
}

.header-actions {
  gap: 8px;
}

.knowledge-grid {
  grid-template-columns: repeat(auto-fill, minmax(228px, 1fr));
  gap: 12px;
  padding: 5px 4px 46px;
}

.knowledge-card {
  padding: 12px;
  height: auto;
  min-height: 196px;
  border-radius: 8px;
}

.card-header .el-avatar {
  width: 30px !important;
  height: 30px !important;
  flex-shrink: 0;
}

.card-header .title {
  font-size: 12px;
}

.card-desc .desc-item {
  font-size: 10px;
}

.card-desc .desc-item {
  // 与主样式保持一致的两行展示（10px 字号配 16px 行高）
  line-height: 16px;
  max-height: 32px;
}

.card-time-meta {
  font-size: 9px;
  line-height: 13px;
}

.card-header .doc-count-badge {
  padding: 0 6px;
  font-size: 9px;
  line-height: 15px;
}

.card-time-meta .time-item {
  max-width: 112px;
}

.card-time-meta .time-item i {
  width: 10px;
  margin-right: 2px;
  font-size: 9px;
}

.card-actions :deep(.el-tag) {
  font-size: 9px;
}

.card-actions :deep(.el-button) {
  font-size: 10px;
}

.pagination-container {
  padding: 8px 6px 4px;
}

</style>
