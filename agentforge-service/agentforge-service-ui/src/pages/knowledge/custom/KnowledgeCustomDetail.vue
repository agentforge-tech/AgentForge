<template>
  <div class="knowledge-base-page" :class="{ 'sidebar-resizing': sidebarResizing }">
    <div class="app" :style="{ '--sidebar-width': sidebarWidth + 'px' }">
      <aside class="knowledge-sidebar">
        <div class="space-head">
          <el-button class="page-back-button" type="text" icon="el-icon-arrow-left" title="返回上一页" @click="goBack">返回</el-button>
          <div class="kb-name" :title="knowledgeBaseName">{{ knowledgeBaseName || '加载中...' }}</div>
        </div>

        <div class="sidebar-tree-panel">
          <knowledge-custom-document-tree
            ref="customTree"
            :tree-data="treeData"
            :active-doc-id="activeDocId"
            :expanded-map="expandedMap"
            :loading="treeLoading"
            :creating="creating"
            :deleting-node-id="deletingNodeId"
            :moving-node-id="movingNodeId"
            @select-doc="selectDoc"
            @toggle-folder="toggleFolder"
            @expand="handleTreeExpand"
            @open-search="openSearchModal"
            @create="handleTreeCreate"
            @delete-node="deleteNode"
            @move-node="moveNode"
          />
        </div>
      </aside>

      <div
        class="sidebar-resizer"
        role="separator"
        aria-label="调整左侧目录宽度"
        aria-orientation="vertical"
        :aria-valuemin="sidebarMinWidth"
        :aria-valuemax="sidebarMaxWidth"
        :aria-valuenow="sidebarWidth"
        tabindex="0"
        title="拖动调整目录宽度，双击恢复默认宽度"
        @pointerdown="startSidebarResize"
        @keydown="handleSidebarResizeKeydown"
        @dblclick="resetSidebarWidth"
      ></div>

      <main class="main" :class="{ 'editing-main': editMode }">
        <header class="topbar">
          <div class="crumb">
            <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="$emit('open-nav')" />
            <span ref="crumbTitle" class="doc-name"
                  :contenteditable="editMode ? 'true' : 'false'"
                  :role="editMode ? 'textbox' : null"
                  :tabindex="editMode ? 0 : null"
                  :title="editMode ? '点击修改文档标题' : ''"
                  @input="handleTitleInput"
                  @keydown="handleTitleKeydown" @paste="handleTitlePaste" @blur="normalizeTitle">{{ currentTitle }}</span>
            <span style="color:#a0a7b2;">☮</span>
            <span class="latest-tip">已加载最新版 ↑</span>
          </div>
          <div class="toolbar toolbar-simple">
            <el-tooltip
              v-if="activeDocId"
              content="复制 Markdown"
              placement="bottom"
              :open-delay="300"
            >
              <el-button
                class="ghost-btn copy-markdown-btn"
                icon="el-icon-document-copy"
                aria-label="复制 Markdown"
                :disabled="docLoading"
                @click="copyCurrentMarkdown"
              ></el-button>
            </el-tooltip>
            <el-button
              v-if="activeDocId"
              class="green-btn"
              :loading="saving"
              @click="toggleEdit"
            >{{ editMode ? '更新' : '编辑' }}</el-button>
          </div>
        </header>

        <div class="watermark-layer"></div>

        <div v-if="editMode" ref="editorToolsRow" class="editor-tools-row"></div>
        <section ref="contentShell" class="content-shell" :class="{ 'toc-hidden': !tocVisible }" @scroll.passive="updateActiveToc">
          <el-button v-if="!tocVisible" class="toc-show-btn" title="展开大纲" aria-label="展开大纲" @click="setTocVisible(true)">
            <span class="toc-show-content">
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <rect x="3" y="4" width="18" height="16" rx="2"></rect>
                <path d="M17 4v16"></path>
                <path d="m13 8.5-3.5 3.5 3.5 3.5"></path>
              </svg>
              <span class="toc-show-label">展开大纲</span>
            </span>
          </el-button>

          <div class="article-scroll">
            <div class="article-inner" :class="{ editing: editMode }">
              <div v-if="!activeDocId && !docLoading" class="kb-empty-body">
                <el-empty :image-size="96" description="暂无选中文档">
                  <p class="empty-hint">左侧新建文档后，可在此阅读与编辑</p>
                </el-empty>
              </div>
              <div v-if="!editMode && activeDocId" ref="documentPreview" class="document-preview" v-loading="docLoading">
                <h1 ref="previewTitle" class="preview-document-title">{{ currentTitle }}</h1>
                <article ref="readView" class="read-view" v-html="renderedHtml" @click="handleReadViewClick"></article>
              </div>
              <div ref="editorWrap" v-show="editMode" class="editor-wrap">
                <knowledge-custom-editor
                  v-if="editMode"
                  ref="customEditor"
                  :initial-html="editorInitialHtml"
                  :render-markdown="renderMarkdown"
                  :upload-image="handleUploadImage"
                  :upload-remote-image="handleUploadRemoteImage"
                  @ready="handleEditorReady"
                  @change="handleEditorChange"
                  @converted="handleMarkdownConverted"
                  @download-attachment="handleAttachmentDownload"
                >
                  <template #document-title>
                    <h1
                      ref="editorTitle"
                      class="editor-document-title"
                      contenteditable="true"
                      role="textbox"
                      tabindex="0"
                      aria-label="文档标题"
                      title="点击修改文档标题"
                      @input="handleTitleInput"
                      @keydown="handleTitleKeydown"
                      @paste="handleTitlePaste"
                      @blur="normalizeTitle"
                    >{{ currentTitle }}</h1>
                  </template>
                </knowledge-custom-editor>
              </div>
            </div>
          </div>

          <aside class="toc-panel">
            <div class="toc-inner">
              <div class="toc-title">
                <span>大纲</span>
                <div class="toc-actions">
                  <el-button class="toc-mini" title="收起大纲" aria-label="收起大纲" @click="setTocVisible(false)">
                    <svg viewBox="0 0 24 24" aria-hidden="true">
                      <rect x="3" y="4" width="18" height="16" rx="2"></rect>
                      <path d="M17 4v16"></path>
                      <path d="m9.5 8.5 3.5 3.5-3.5 3.5"></path>
                    </svg>
                  </el-button>
                </div>
              </div>
              <nav class="toc-list">
                <div v-if="!tocItems.length" class="toc-empty">当前页面暂无可展示的大纲。</div>
                <a v-for="(item, index) in tocItems" :key="item.id" href="#"
                   class="toc-item" :class="['level-' + item.displayLevel, { active: index === activeTocIndex }]"
                   @click.prevent="scrollToHeading(item.id)">{{ item.text }}</a>
              </nav>
            </div>
          </aside>
        </section>
      </main>
    </div>

    <div v-if="searchVisible" class="search-modal show" aria-hidden="false">
      <div class="search-modal-backdrop" @click="closeSearchModal"></div>
      <section class="search-dialog has-results" role="dialog" aria-modal="true" aria-label="搜索知识库内容">
        <div class="search-dialog-head">
          <span class="dialog-search-icon">⌕</span>
          <el-input ref="globalSearchInput" v-model="searchQuery" class="global-search-input" autocomplete="off"
                    placeholder="搜索文档标题或内容" @keydown.native="handleSearchKeydown" />
          <span class="search-shortcut">ESC</span>
        </div>
        <div class="search-result-panel" v-loading="searchLoading">
          <div class="search-result-head">
            <span>{{ searchQuery ? '搜索结果' : '文档' }}</span>
            <span>{{ searchQuery ? `${visibleSearchResults.length} 项` : `最近 ${visibleSearchResults.length} 篇` }}</span>
          </div>
          <div class="search-result-list">
            <button v-for="(item, index) in visibleSearchResults" :key="item.id" type="button"
                    class="search-result-item" :class="{ active: index === activeSearchIndex, 'is-recent': !searchQuery, 'has-snippet': !!searchQuery }"
                    @mouseenter="activeSearchIndex = index" @click="activateSearchResult(item)">
              <span class="search-result-icon" :class="item.type">
                <svg v-if="item.type === 'folder'" class="search-node-icon" viewBox="0 0 24 24" aria-hidden="true">
                  <path d="M3.5 7.5h6l1.8 2h9.2v8.8a1.7 1.7 0 0 1-1.7 1.7H5.2a1.7 1.7 0 0 1-1.7-1.7z" />
                  <path d="M3.5 9.5V6.8A1.8 1.8 0 0 1 5.3 5h4.2l2 2.5" />
                </svg>
                <svg v-else class="search-node-icon" viewBox="0 0 24 24" aria-hidden="true">
                  <path d="M6 3.5h7.5L18 8v12.5H6z" />
                  <path d="M13.5 3.5V8H18M9 12h6M9 15.5h6" />
                </svg>
              </span>
              <span class="search-result-main">
                <span class="search-result-title-row">
                  <span class="search-result-title">{{ item.title }}</span>
                  <span v-if="searchQuery" class="search-result-path">{{ item.path || knowledgeBaseName }}</span>
                </span>
                <span v-if="searchQuery && item.snippet" class="search-result-snippet">
                  <template v-for="(part, partIndex) in highlightSearchSnippet(item.snippet)">
                    <strong v-if="part.highlight" :key="`highlight-${partIndex}`" class="search-snippet-highlight">{{ part.text }}</strong>
                    <span v-else :key="`text-${partIndex}`">{{ part.text }}</span>
                  </template>
                </span>
              </span>
              <span class="search-result-meta">{{ item.updatedAt }}</span>
            </button>
            <div v-if="!searchLoading && !visibleSearchResults.length" class="search-empty">
              {{ searchQuery ? (searchError ? '搜索暂时不可用，请稍后重试' : '未找到匹配的文档') : '暂无最近更新的文档' }}
            </div>
          </div>
        </div>
      </section>
    </div>

    <div class="lang-float">译</div>
    <transition name="fade-tip">
      <div v-if="statusVisible" class="status-tip show">{{ statusText }}</div>
    </transition>
  </div>
</template>

<script>
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js'
import 'highlight.js/lib/common'
import 'highlight.js/styles/github.css'
import {
  getCustomKnowledgeDocumentTree,
  addCustomKnowledgeDir,
  addCustomKnowledgeDoc,
  updateCustomKnowledgeDoc,
  getCustomKnowledgeDocDetail,
  deleteCustomKnowledgeDoc,
  moveCustomKnowledgeDocument,
  searchCustomKnowledgeDocuments,
  uploadKnowledgeDocumentImage,
  createKnowledgeDocumentAttachmentDownloadTicket,
  getKnowledgeDocumentAttachmentDownloadUrl,
  uploadKnowledgeDocumentRemoteImage
} from '../../../api/customKnowledgeDocumentApi'
import { getKnowledgeBaseInfo, getKnowledgeBaseInfoBySlug } from '../../../api/knowledgebaseApi'
import KnowledgeCustomDocumentTree from './KnowledgeCustomDocumentTree.vue'
import KnowledgeCustomEditor from './KnowledgeCustomEditor.vue'

const md = new MarkdownIt({
  html: true,
  breaks: true,
  linkify: true,
  highlight (str, lang) {
    if (lang && hljs.getLanguage(lang)) {
      try {
        return hljs.highlight(str, { language: lang }).value
      } catch (e) { /* ignore */ }
    }
    return ''
  }
})

const EXPAND_KEY_PREFIX = 'kb_custom_expanded_'
const SIDEBAR_WIDTH_KEY = 'kb_custom_sidebar_width'
const SIDEBAR_DEFAULT_WIDTH = 304
const SIDEBAR_MIN_WIDTH = 240
const SIDEBAR_MAX_WIDTH = 480
const DOCUMENT_DRAFT_KEY_PREFIX = 'kb_custom_document_draft_v1:'
const DOCUMENT_DRAFT_SAVE_DELAY = 300

export default {
  name: 'KnowledgeCustomDetail',
  components: { KnowledgeCustomDocumentTree, KnowledgeCustomEditor },
  data () {
    return {
      knowledgeBaseId: null,
      knowledgeBaseSlug: '',
      knowledgeBaseName: '',
      treeData: [],
      docsCache: {},
      originContentCache: {},
      expandedMap: {},
      activeDocId: null,
      activeDocumentDbId: null,
      activeParentUuid: null,
      currentView: 'doc',
      editMode: false,
      tocVisible: true,
      tocItems: [],
      activeTocIndex: 0,
      lastSavedMarkdown: '',
      lastSavedOriginContent: '',
      lastSavedTitle: '',
      editingMarkdown: '',
      currentMarkdown: '',
      currentOriginContent: '',
      currentTitle: '',
      searchVisible: false,
      searchQuery: '',
      remoteSearchResults: [],
      searchLoading: false,
      searchError: false,
      searchDebounceTimer: null,
      searchRequestSeq: 0,
      activeSearchIndex: -1,
      statusVisible: false,
      statusText: '',
      statusTimer: null,
      treeLoading: false,
      docLoading: false,
      saving: false,
      creating: false,
      deletingNodeId: null,
      movingNodeId: null,
      sidebarWidth: SIDEBAR_DEFAULT_WIDTH,
      sidebarMinWidth: SIDEBAR_MIN_WIDTH,
      sidebarMaxWidth: SIDEBAR_MAX_WIDTH,
      sidebarResizing: false,
      sidebarResizeStartX: 0,
      sidebarResizeStartWidth: SIDEBAR_DEFAULT_WIDTH,
      draftSaveTimer: null,
      restoringDraft: false,
      draftStorageWarned: false
    }
  },
  computed: {
    expandStorageKey () {
      return EXPAND_KEY_PREFIX + (this.knowledgeBaseId || 'default')
    },
    renderedHtml () {
      return this.currentOriginContent ? DOMPurify.sanitize(this.currentOriginContent) : this.renderMarkdown(this.currentMarkdown)
    },
    editorInitialHtml () {
      return this.currentOriginContent ? DOMPurify.sanitize(this.currentOriginContent) : this.renderMarkdown(this.currentMarkdown)
    },
    searchResults () {
      return this.remoteSearchResults
    },
    recentDocuments () {
      return this.flattenCatalog(this.treeData)
        .filter(item => item.type === 'doc')
        .sort((a, b) => b.updatedAtTimestamp - a.updatedAtTimestamp || Number(b.documentId || 0) - Number(a.documentId || 0))
        .slice(0, 20)
    },
    visibleSearchResults () {
      return this.searchQuery.trim() ? this.searchResults : this.recentDocuments
    }
  },
  watch: {
    renderedHtml () {
      if (!this.editMode) {
        this.$nextTick(() => {
          this.ensureAttachmentDownloadActions(this.$refs.readView)
          this.refreshToc()
        })
      }
    },
    searchQuery (value) { this.handleSearchQueryChange(value) },
    '$route.params.id': {
      handler (val) {
        if (val) this.bootstrap()
      }
    },
    '$route.params.slug': {
      handler (val, oldVal) {
        if (val && val !== oldVal) this.bootstrap()
      }
    },
    '$route.params.documentUuid': {
      handler (val) {
        if (val && this.treeData.length && String(val) !== String(this.activeDocId)) {
          this.selectDoc(val, { skipRouteSync: true })
        }
      }
    }
  },
  created () {
    this.loadSidebarWidth()
    this.bootstrap()
  },
  mounted () {
    window.addEventListener('keydown', this.handleGlobalKeydown)
    window.addEventListener('resize', this.handleWindowResize)
    window.addEventListener('pagehide', this.persistCurrentDraft)
  },
  beforeDestroy () {
    this.persistCurrentDraft()
    window.removeEventListener('keydown', this.handleGlobalKeydown)
    window.removeEventListener('resize', this.handleWindowResize)
    window.removeEventListener('pagehide', this.persistCurrentDraft)
    this.stopSidebarResize()
    clearTimeout(this.statusTimer)
    clearTimeout(this.searchDebounceTimer)
    clearTimeout(this.draftSaveTimer)
  },
  methods: {
    clampSidebarWidth (width) {
      return Math.min(this.sidebarMaxWidth, Math.max(this.sidebarMinWidth, Math.round(width)))
    },
    loadSidebarWidth () {
      const savedWidth = Number(localStorage.getItem(SIDEBAR_WIDTH_KEY))
      if (Number.isFinite(savedWidth) && savedWidth > 0) {
        this.sidebarWidth = this.clampSidebarWidth(savedWidth)
      }
    },
    saveSidebarWidth () {
      localStorage.setItem(SIDEBAR_WIDTH_KEY, String(this.sidebarWidth))
    },
    startSidebarResize (event) {
      if (event.button !== 0) return
      event.preventDefault()
      this.sidebarResizing = true
      this.sidebarResizeStartX = event.clientX
      this.sidebarResizeStartWidth = this.sidebarWidth
      window.addEventListener('pointermove', this.resizeSidebar)
      window.addEventListener('pointerup', this.stopSidebarResize)
      window.addEventListener('pointercancel', this.stopSidebarResize)
    },
    resizeSidebar (event) {
      if (!this.sidebarResizing) return
      event.preventDefault()
      this.sidebarWidth = this.clampSidebarWidth(
        this.sidebarResizeStartWidth + event.clientX - this.sidebarResizeStartX
      )
    },
    stopSidebarResize () {
      if (this.sidebarResizing) this.saveSidebarWidth()
      this.sidebarResizing = false
      window.removeEventListener('pointermove', this.resizeSidebar)
      window.removeEventListener('pointerup', this.stopSidebarResize)
      window.removeEventListener('pointercancel', this.stopSidebarResize)
    },
    handleSidebarResizeKeydown (event) {
      const direction = event.key === 'ArrowLeft' ? -1 : event.key === 'ArrowRight' ? 1 : 0
      if (!direction) return
      event.preventDefault()
      this.sidebarWidth = this.clampSidebarWidth(this.sidebarWidth + direction * (event.shiftKey ? 20 : 8))
      this.saveSidebarWidth()
    },
    resetSidebarWidth () {
      this.sidebarWidth = SIDEBAR_DEFAULT_WIDTH
      this.saveSidebarWidth()
    },
    handleWindowResize () {
      this.sidebarWidth = this.clampSidebarWidth(this.sidebarWidth)
    },
    async bootstrap () {
      const routeKnowledgeId = Number(this.$route.params.id)
      const routeKnowledgeSlug = this.$route.params.slug || ''
      this.knowledgeBaseId = routeKnowledgeId || null
      this.knowledgeBaseSlug = routeKnowledgeSlug
      const loaded = await this.loadKnowledgeInfo()
      if (!loaded || !this.knowledgeBaseId) {
        this.$message.error('知识库地址无效')
        return
      }
      this.loadExpanded()
      await this.loadTree(true)
    },
    safeParse (value, fallback) {
      try { return JSON.parse(value) } catch (e) { return fallback }
    },
    loadExpanded () {
      this.expandedMap = this.safeParse(localStorage.getItem(this.expandStorageKey), null) || {}
    },
    saveExpanded () {
      localStorage.setItem(this.expandStorageKey, JSON.stringify(this.expandedMap))
    },
    async loadKnowledgeInfo () {
      try {
        const res = this.knowledgeBaseId
          ? await getKnowledgeBaseInfo(this.knowledgeBaseId)
          : await getKnowledgeBaseInfoBySlug(this.knowledgeBaseSlug)
        const info = res.data || {}
        this.knowledgeBaseId = Number(info.id) || this.knowledgeBaseId
        this.knowledgeBaseSlug = info.slug || this.knowledgeBaseSlug
        this.knowledgeBaseName = info.name || info.title || '自定义知识库'
        return !!this.knowledgeBaseId
      } catch (e) {
        console.error(e)
        this.knowledgeBaseName = '自定义知识库'
        return false
      }
    },
    mapTreeNode (node) {
      if (!node) return null
      const isDoc = String(node.type).toUpperCase() === 'DOC'
      return {
        id: node.uuid,
        documentId: node.documentId,
        type: isDoc ? 'doc' : 'folder',
        title: node.title || '未命名',
        parentUuid: node.parentUuid || null,
        contentUpdatedAt: node.contentUpdatedAt || null,
        children: Array.isArray(node.children) ? node.children.map(child => this.mapTreeNode(child)).filter(Boolean) : []
      }
    },
    async loadTree (selectFirst = false, options = {}) {
      const showLoading = !options.silent
      if (showLoading) this.treeLoading = true
      try {
        const res = await getCustomKnowledgeDocumentTree(this.knowledgeBaseId)
        const list = Array.isArray(res.data) ? res.data : []
        this.treeData = list.map(item => this.mapTreeNode(item)).filter(Boolean)
        if (selectFirst) {
          const routeDocumentUuid = this.$route.params.documentUuid
          const routeDocument = routeDocumentUuid && this.findNodeAndParent(routeDocumentUuid)
          const initialDoc = routeDocument && routeDocument.node.type === 'doc'
            ? routeDocument.node
            : this.findFirstDoc(this.treeData)
          if (initialDoc) await this.selectDoc(initialDoc.id, { replaceRoute: true })
          else {
            this.activeDocId = null
            this.activeDocumentDbId = null
            this.currentMarkdown = ''
            this.currentOriginContent = ''
            this.currentTitle = ''
            this.lastSavedMarkdown = ''
            this.lastSavedOriginContent = ''
            this.lastSavedTitle = ''
          }
        } else if (this.activeDocId) {
          const hit = this.findNodeAndParent(this.activeDocId)
          if (!hit) {
            const firstDoc = this.findFirstDoc(this.treeData)
            if (firstDoc) await this.selectDoc(firstDoc.id)
            else {
              this.activeDocId = null
              this.activeDocumentDbId = null
              this.currentMarkdown = ''
              this.currentOriginContent = ''
              this.currentTitle = ''
            }
          }
        }
      } catch (e) {
        console.error(e)
        this.$message.error('加载文档树失败')
        if (showLoading) this.treeData = []
      } finally {
        if (showLoading) this.treeLoading = false
      }
    },
    findFirstDoc (nodes = this.treeData) {
      for (const node of nodes) {
        if (node.type === 'doc') return node
        if (node.children && node.children.length) {
          const found = this.findFirstDoc(node.children)
          if (found) return found
        }
      }
      return null
    },
    findNodeAndParent (id, nodes = this.treeData, parent = null) {
      for (let index = 0; index < nodes.length; index++) {
        const node = nodes[index]
        if (String(node.id) === String(id)) return { node, parent, index, siblings: nodes }
        const found = node.children ? this.findNodeAndParent(id, node.children, node) : null
        if (found) return found
      }
      return null
    },
    getDocTitle (id) {
      const hit = this.findNodeAndParent(id)
      return hit ? hit.node.title : '未命名文档'
    },
    async selectDoc (id, options = {}) {
      const force = !!options.force
      if (!force && String(id) === String(this.activeDocId) && !this.editMode) return
      if (this.editMode) this.persistCurrentDraft()
      if (this.editMode && this.hasUnsavedChanges()) {
        const confirmed = await this.confirmSwitchDocument()
        if (!confirmed) {
          if (options.skipRouteSync) {
            const current = this.findNodeAndParent(this.activeDocId)
            if (current) await this.syncDocumentRoute(current.node, true)
          }
          return
        }
      }
      const hit = this.findNodeAndParent(id)
      if (!hit || hit.node.type !== 'doc') return
      if (!hit.node.documentId) {
        this.$message.warning('文档 ID 无效，请刷新后重试')
        return
      }
      this.activeDocId = hit.node.id
      this.activeDocumentDbId = hit.node.documentId
      this.activeParentUuid = hit.node.parentUuid || null
      this.currentView = 'doc'
      this.editMode = false
      this.docLoading = true
      try {
        if (!force && Object.prototype.hasOwnProperty.call(this.docsCache, hit.node.documentId)) {
          this.currentMarkdown = this.docsCache[hit.node.documentId]
          this.currentOriginContent = this.originContentCache[hit.node.documentId] || ''
          this.currentTitle = hit.node.title
        } else {
          const res = await getCustomKnowledgeDocDetail(this.knowledgeBaseId, hit.node.documentId)
          const doc = res.data || {}
          this.currentMarkdown = this.stripLeadingDocumentTitle(doc.content || '')
          this.currentOriginContent = doc.originContent || ''
          this.currentTitle = doc.title || hit.node.title
          this.$set(this.docsCache, hit.node.documentId, this.currentMarkdown)
          this.$set(this.originContentCache, hit.node.documentId, this.currentOriginContent)
        }
        this.lastSavedMarkdown = this.currentMarkdown
        this.lastSavedOriginContent = this.currentOriginContent
        this.lastSavedTitle = this.currentTitle
        const draft = this.loadDocumentDraft(hit.node.id)
        if (draft && this.isDraftDifferentFromSaved(draft)) {
          this.currentTitle = draft.title
          this.currentMarkdown = draft.markdown
          this.currentOriginContent = draft.originContent
          this.editingMarkdown = draft.markdown
          this.restoringDraft = true
          this.editMode = true
        } else if (draft) {
          this.clearDocumentDraft(hit.node.id)
        }
        await this.$nextTick()
        if (!this.editMode) this.ensureAttachmentDownloadActions(this.$refs.readView)
        if (this.$refs.contentShell) this.$refs.contentShell.scrollTop = 0
        if (this.$refs.crumbTitle) this.$refs.crumbTitle.textContent = this.currentTitle
        this.refreshToc()
        if (draft && this.editMode) this.showTip('已恢复未保存的本地草稿')
        if (!options.skipRouteSync) {
          await this.syncDocumentRoute(hit.node, !!options.replaceRoute)
        }
      } catch (e) {
        console.error(e)
        this.$message.error(this.errMsg(e, '加载文档失败'))
      } finally {
        this.docLoading = false
      }
    },
    async syncDocumentRoute (documentNode, replace = false) {
      if (!this.knowledgeBaseSlug || !documentNode || !documentNode.id) return
      const path = `/knowledge/${encodeURIComponent(this.knowledgeBaseSlug)}/${encodeURIComponent(documentNode.id)}`
      if (this.$route.path === path) return
      try {
        if (replace) await this.$router.replace(path)
        else await this.$router.push(path)
      } catch (e) {
        if (!e || e.name !== 'NavigationDuplicated') throw e
      }
    },
    hasUnsavedChanges () {
      const title = this.getEditingTitle()
      const body = this.$refs.customEditor ? this.getEditorMarkdown() : this.currentMarkdown
      const originContent = this.$refs.customEditor ? this.getEditorHtml() : this.currentOriginContent
      return title !== this.lastSavedTitle ||
        body !== this.lastSavedMarkdown ||
        originContent !== this.lastSavedOriginContent
    },
    documentDraftStorageKey (documentUuid) {
      if (!this.knowledgeBaseId || !documentUuid) return ''
      return `${DOCUMENT_DRAFT_KEY_PREFIX}${this.knowledgeBaseId}:${documentUuid}`
    },
    scheduleDraftSave () {
      if (!this.editMode || !this.activeDocId) return
      clearTimeout(this.draftSaveTimer)
      this.draftSaveTimer = setTimeout(() => this.persistCurrentDraft(), DOCUMENT_DRAFT_SAVE_DELAY)
    },
    persistCurrentDraft () {
      clearTimeout(this.draftSaveTimer)
      this.draftSaveTimer = null
      if (!this.editMode || !this.activeDocId) return
      const storageKey = this.documentDraftStorageKey(this.activeDocId)
      if (!storageKey) return
      const draft = {
        version: 1,
        knowledgeBaseId: this.knowledgeBaseId,
        documentUuid: this.activeDocId,
        documentId: this.activeDocumentDbId,
        title: this.getEditingTitle(),
        markdown: this.editingMarkdown,
        originContent: this.getEditorDraftHtml(),
        updatedAt: Date.now()
      }
      if (!this.isDraftDifferentFromSaved(draft)) {
        this.clearDocumentDraft(this.activeDocId)
        return
      }
      try {
        localStorage.setItem(storageKey, JSON.stringify(draft))
        this.draftStorageWarned = false
      } catch (error) {
        console.warn('保存知识库本地草稿失败:', error)
        if (!this.draftStorageWarned) {
          this.draftStorageWarned = true
          this.$message.warning('浏览器存储空间不足，本地草稿保存失败')
        }
      }
    },
    loadDocumentDraft (documentUuid) {
      const storageKey = this.documentDraftStorageKey(documentUuid)
      if (!storageKey) return null
      try {
        const content = localStorage.getItem(storageKey)
        if (!content) return null
        const draft = JSON.parse(content)
        if (!draft || draft.version !== 1 || String(draft.documentUuid) !== String(documentUuid)) {
          localStorage.removeItem(storageKey)
          return null
        }
        return {
          title: typeof draft.title === 'string' ? draft.title : this.currentTitle,
          markdown: typeof draft.markdown === 'string' ? draft.markdown : '',
          originContent: typeof draft.originContent === 'string'
            ? draft.originContent
            : this.renderMarkdown(draft.markdown || '')
        }
      } catch (error) {
        console.warn('读取知识库本地草稿失败:', error)
        this.clearDocumentDraft(documentUuid)
        return null
      }
    },
    isDraftDifferentFromSaved (draft) {
      if (!draft) return false
      return draft.title !== this.lastSavedTitle ||
        draft.markdown !== this.lastSavedMarkdown ||
        draft.originContent !== this.lastSavedOriginContent
    },
    clearDocumentDraft (documentUuid) {
      const storageKey = this.documentDraftStorageKey(documentUuid)
      if (!storageKey) return
      try {
        localStorage.removeItem(storageKey)
      } catch (error) {
        console.warn('清理知识库本地草稿失败:', error)
      }
    },
    async confirmSwitchDocument () {
      try {
        await this.$confirm('当前文档还未更新，内容已保存到浏览器草稿。确认切换文档吗？', '提示', {
          confirmButtonText: '确认切换', cancelButtonText: '继续编辑', type: 'warning'
        })
        return true
      } catch (e) { return false }
    },
    toggleFolder (id) {
      this.$set(this.expandedMap, id, !this.expandedMap[id])
      this.saveExpanded()
    },
    handleTreeExpand (id, expanded) {
      this.$set(this.expandedMap, id, !!expanded)
      this.saveExpanded()
    },
    resolveParentUuid (targetId) {
      if (targetId == null) return null
      const hit = this.findNodeAndParent(targetId)
      if (!hit) return null
      return hit.node.id
    },
    async handleTreeCreate ({ targetId, kind, title }) {
      if (this.creating) return
      const name = String(title || '').trim()
      if (!name) return this.showTip('请输入名称')
      const parentUuid = this.resolveParentUuid(targetId)
      this.creating = true
      try {
        if (kind === 'folder') {
          const payload = { knowledgeBaseId: this.knowledgeBaseId, title: name }
          if (parentUuid) payload.parentUuid = parentUuid
          await addCustomKnowledgeDir(payload)
          if (parentUuid) this.$set(this.expandedMap, parentUuid, true)
          this.saveExpanded()
          await this.loadTree(false, { silent: true })
          if (this.$refs.customTree) this.$refs.customTree.finishCreate()
          this.showTip('已创建分组')
        } else {
          const payload = { knowledgeBaseId: this.knowledgeBaseId, title: name, content: '' }
          if (parentUuid) payload.parentUuid = parentUuid
          const res = await addCustomKnowledgeDoc(payload)
          const created = res.data || {}
          if (parentUuid) this.$set(this.expandedMap, parentUuid, true)
          this.saveExpanded()
          if (created.documentId) {
            this.$delete(this.docsCache, created.documentId)
            this.$delete(this.originContentCache, created.documentId)
          }
          await this.loadTree(false, { silent: true })
          if (this.$refs.customTree) this.$refs.customTree.finishCreate()
          if (created.uuid) {
            await this.selectDoc(created.uuid, { force: true })
            this.enterEdit()
            this.showTip('已新建空白文档')
          } else {
            this.showTip('文档已创建，请从目录中打开')
          }
        }
      } catch (e) {
        console.error(e)
        this.$message.error(this.errMsg(e, '创建失败'))
        if (this.$refs.customTree) this.$refs.customTree.focusCreateInput()
      } finally {
        this.creating = false
      }
    },
    collectDocumentIds (node, acc = []) {
      if (!node) return acc
      if (node.documentId) acc.push(node.documentId)
      if (node.children && node.children.length) {
        node.children.forEach(child => this.collectDocumentIds(child, acc))
      }
      return acc
    },
    isNodeOrDescendantActive (node) {
      if (!this.activeDocId || !node) return false
      if (String(node.id) === String(this.activeDocId)) return true
      if (!node.children || !node.children.length) return false
      return node.children.some(child => this.isNodeOrDescendantActive(child))
    },
    async deleteNode (node) {
      if (!node || !node.documentId) {
        this.$message.warning('无法删除该节点')
        return
      }
      try {
        await this.$confirm(
          node.type === 'folder'
            ? `确定删除分组「${node.title}」及其全部子内容吗？`
            : `确定删除文档「${node.title}」吗？`,
          '删除确认',
          { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
        )
      } catch (e) { return }
      if (this.deletingNodeId != null) return
      this.deletingNodeId = node.id
      try {
        await deleteCustomKnowledgeDoc({
          knowledgeBaseId: this.knowledgeBaseId,
          documentId: node.documentId
        })
        this.clearNodeDrafts(node)
        this.collectDocumentIds(node).forEach(id => {
          if (this.docsCache[id]) this.$delete(this.docsCache, id)
          if (this.originContentCache[id]) this.$delete(this.originContentCache, id)
        })
        const wasActive = this.isNodeOrDescendantActive(node)
        await this.loadTree(false, { silent: true })
        if (wasActive) {
          const firstDoc = this.findFirstDoc(this.treeData)
          if (firstDoc) await this.selectDoc(firstDoc.id)
          else {
            this.activeDocId = null
            this.activeDocumentDbId = null
            this.currentMarkdown = ''
            this.currentOriginContent = ''
            this.currentTitle = ''
            this.editMode = false
          }
        }
        this.showTip('已删除')
      } catch (e) {
        console.error(e)
        this.$message.error(this.errMsg(e, '删除失败'))
      } finally {
        this.deletingNodeId = null
      }
    },
    clearNodeDrafts (node) {
      if (!node) return
      this.clearDocumentDraft(node.id)
      if (node.children && node.children.length) {
        node.children.forEach(child => this.clearNodeDrafts(child))
      }
    },
    async moveNode ({ source, target, dropType }) {
      if (!source || !target || this.movingNodeId != null) return
      this.movingNodeId = source.id
      try {
        await moveCustomKnowledgeDocument({
          knowledgeBaseId: this.knowledgeBaseId,
          sourceUuid: source.id,
          targetUuid: target.id,
          dropType
        })
        const expandedId = dropType === 'inner' ? target.id : target.parentUuid
        if (expandedId) {
          this.$set(this.expandedMap, expandedId, true)
          this.saveExpanded()
        }
        await this.loadTree(false, { silent: true })
        this.showTip(dropType === 'inner' ? '已移动为子级' : '已调整同级顺序')
      } catch (e) {
        console.error(e)
        await this.loadTree(false, { silent: true })
        this.$message.error(this.errMsg(e, '移动失败'))
      } finally {
        this.movingNodeId = null
      }
    },
    toggleEdit () { this.editMode ? this.saveDoc() : this.enterEdit() },
    async copyCurrentMarkdown () {
      const title = (this.editMode ? this.getEditingTitle() : this.currentTitle) || '未命名文档'
      const editorMarkdown = this.$refs.customEditor
        ? this.getEditorMarkdown()
        : this.editingMarkdown
      const body = this.stripLeadingDocumentTitle(
        this.editMode ? editorMarkdown : this.currentMarkdown
      ).replace(/^(?:\r?\n)+/, '')
      const markdown = `# ${title}${body ? `\n\n${body}` : ''}`

      try {
        if (!navigator.clipboard || !window.isSecureContext) {
          throw new Error('Clipboard API unavailable')
        }
        await navigator.clipboard.writeText(markdown)
        this.$message.success('Markdown 已复制到剪贴板')
      } catch (error) {
        try {
          this.copyMarkdownWithFallback(markdown)
          this.$message.success('Markdown 已复制到剪贴板')
        } catch (fallbackError) {
          console.error('复制Markdown失败:', fallbackError)
          this.$message.error('复制失败，请检查浏览器剪贴板权限')
        }
      }
    },
    copyMarkdownWithFallback (markdown) {
      const textarea = document.createElement('textarea')
      textarea.value = markdown
      textarea.setAttribute('readonly', '')
      textarea.style.position = 'fixed'
      textarea.style.left = '-9999px'
      textarea.style.top = '0'
      document.body.appendChild(textarea)
      textarea.select()
      textarea.setSelectionRange(0, textarea.value.length)
      try {
        if (!document.execCommand('copy')) throw new Error('execCommand copy failed')
      } finally {
        document.body.removeChild(textarea)
      }
    },
    getEditorElement () {
      const editor = this.$refs.customEditor
      return editor ? editor.getEditorElement() : null
    },
    getEditorMarkdown () {
      const editor = this.$refs.customEditor
      return editor ? editor.getMarkdown() : ''
    },
    getEditorHtml () {
      const editor = this.$refs.customEditor
      return editor ? editor.getHtml() : ''
    },
    getEditorDraftHtml () {
      const editor = this.$refs.customEditor
      return editor ? editor.getDraftHtml() : this.currentOriginContent
    },
    handleEditorReady (editor, tools) {
      // 工具栏随编辑器维护状态，布局独立于正文滚动区。
      this.$refs.editorToolsRow.appendChild(tools)
      this.normalizeCodeBlocks(editor)
      this.enhanceHeadings(editor)
      this.editingMarkdown = this.stripLeadingDocumentTitle(this.getEditorMarkdown())
      // innerHTML 赋值后浏览器可能规范化标签与属性，以编辑器实际 DOM 作为未修改基线。
      if (!this.restoringDraft) this.lastSavedOriginContent = this.getEditorHtml()
      this.restoringDraft = false
      this.syncTitleElements(this.currentTitle)
      this.refreshToc()
    },
    handleEditorChange (markdown) {
      this.editingMarkdown = this.stripLeadingDocumentTitle(markdown)
      this.refreshToc()
      this.scheduleDraftSave()
    },
    handleMarkdownConverted (markdown) {
      this.editingMarkdown = this.stripLeadingDocumentTitle(markdown)
      const editor = this.getEditorElement()
      this.normalizeCodeBlocks(editor)
      this.enhanceHeadings(editor)
      this.refreshToc()
      this.scheduleDraftSave()
      this.showTip('已转换为 Markdown')
    },
    async handleUploadImage (file, onUploadProgress) {
      if (!this.knowledgeBaseId || !this.activeDocId) {
        throw new Error('当前文档信息无效，请刷新后重试')
      }
      return uploadKnowledgeDocumentImage(
        file,
        this.knowledgeBaseId,
        this.activeDocId,
        onUploadProgress
      )
    },
    async handleUploadRemoteImage (sourceUrl) {
      if (!this.knowledgeBaseId || !this.activeDocId) {
        throw new Error('当前文档信息无效，请刷新后重试')
      }
      return uploadKnowledgeDocumentRemoteImage(
        sourceUrl,
        this.knowledgeBaseId,
        this.activeDocId
      )
    },
    handleReadViewClick (event) {
      const attachmentBlock = event.target && event.target.closest && event.target.closest('.knowledge-attachment-block')
      const downloadAction = event.target && event.target.closest && event.target.closest('.knowledge-attachment-download')
      const readView = this.$refs.readView
      if (downloadAction && attachmentBlock) {
        event.preventDefault()
        const link = attachmentBlock.querySelector('.knowledge-attachment-link')
        if (!link) return
        this.handleAttachmentDownload({
          visitUrl: link.getAttribute('href') || '',
          fileName: link.dataset.fileName || link.textContent.trim() || '附件'
        })
        return
      }
      if (attachmentBlock) {
        event.preventDefault()
        if (readView) readView.querySelectorAll('.knowledge-attachment-block.is-active').forEach(block => block.classList.remove('is-active'))
        attachmentBlock.classList.add('is-active')
        return
      }
      if (readView) readView.querySelectorAll('.knowledge-attachment-block.is-active').forEach(block => block.classList.remove('is-active'))
    },
    createAttachmentDownloadAction () {
      const button = document.createElement('button')
      button.type = 'button'
      button.className = 'knowledge-attachment-download'
      button.title = '下载'
      button.setAttribute('aria-label', '下载附件')
      button.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12"></path><path d="m7.5 10.5 4.5 4.5 4.5-4.5"></path><path d="M5 20h14"></path></svg><span>下载</span>'
      return button
    },
    ensureAttachmentDownloadActions (root) {
      if (!root) return
      root.querySelectorAll('.knowledge-attachment-block').forEach(block => {
        if (!block.querySelector('.knowledge-attachment-link')) return
        let action = block.querySelector('.knowledge-attachment-download')
        if (!action) {
          action = this.createAttachmentDownloadAction()
          block.appendChild(action)
        } else if (!action.querySelector('span')) {
          const label = document.createElement('span')
          label.textContent = '下载'
          action.appendChild(label)
        }
      })
    },
    async handleAttachmentDownload ({ visitUrl }) {
      if (!visitUrl) {
        this.$message.error('文件下载地址为空')
        return
      }
      try {
        const response = await createKnowledgeDocumentAttachmentDownloadTicket(visitUrl)
        const ticket = response && response.data
        if (!ticket) throw new Error('服务端未返回下载凭证')
        const downloadLink = document.createElement('a')
        downloadLink.href = getKnowledgeDocumentAttachmentDownloadUrl(ticket)
        downloadLink.style.display = 'none'
        document.body.appendChild(downloadLink)
        downloadLink.click()
        window.setTimeout(() => downloadLink.remove(), 1000)
      } catch (error) {
        console.error('附件下载失败:', error)
        this.$message.error((error && error.message) || '附件下载失败')
      }
    },
    enterEdit () {
      if (!this.activeDocId) return
      const previousTitleRect = this.getElementRect(this.$refs.previewTitle)
      this.lastSavedMarkdown = this.currentMarkdown
      this.lastSavedOriginContent = this.currentOriginContent
      this.lastSavedTitle = this.currentTitle
      this.editingMarkdown = this.currentMarkdown
      this.editMode = true
      this.$nextTick(() => {
        this.animateEditorModeSwitch(previousTitleRect, this.$refs.editorTitle, this.$refs.editorWrap)
      })
    },
    async saveDoc () {
      if (!this.activeDocumentDbId || this.saving) return
      const nextTitle = this.getEditingTitle()
      const safeTitle = nextTitle || this.lastSavedTitle || '未命名文档'
      const markdown = this.stripLeadingDocumentTitle(this.getEditorMarkdown() || this.editingMarkdown)
      const originContent = this.getEditorHtml()
      this.saving = true
      try {
        // 内容保存只提交标题+正文，不带 parentUuid，避免误改挂载关系
        const res = await updateCustomKnowledgeDoc({
          knowledgeBaseId: this.knowledgeBaseId,
          documentId: this.activeDocumentDbId,
          title: safeTitle,
          content: markdown,
          originContent
        })
        const saved = res.data || {}
        this.currentTitle = saved.title || safeTitle
        // 以当前提交内容驱动预览，避免保存响应或已销毁编辑器导致预览仍使用旧缓存。
        this.currentMarkdown = markdown
        this.currentOriginContent = saved.originContent != null ? saved.originContent : originContent
        this.editingMarkdown = markdown
        this.lastSavedTitle = this.currentTitle
        this.lastSavedMarkdown = this.currentMarkdown
        this.lastSavedOriginContent = this.currentOriginContent
        this.clearDocumentDraft(this.activeDocId)
        this.$set(this.docsCache, this.activeDocumentDbId, this.currentMarkdown)
        this.$set(this.originContentCache, this.activeDocumentDbId, this.currentOriginContent)
        const hit = this.findNodeAndParent(this.activeDocId)
        if (hit) hit.node.title = this.currentTitle
        const previousTitleRect = this.getElementRect(this.$refs.editorTitle)
        this.editMode = false
        this.$nextTick(() => {
          this.syncTitleElements(this.currentTitle)
          this.refreshToc()
          this.animateEditorModeSwitch(previousTitleRect, this.$refs.previewTitle, this.$refs.documentPreview)
        })
        this.$message({
          message: '更新成功',
          type: 'success',
          customClass: 'compact-message',
          duration: 1800,
          offset: 72
        })
      } catch (e) {
        console.error(e)
        this.persistCurrentDraft()
        this.$message.error(this.errMsg(e, '保存失败'))
      } finally {
        this.saving = false
      }
    },
    getElementRect (element) {
      if (!element || typeof element.getBoundingClientRect !== 'function') return null
      const rect = element.getBoundingClientRect()
      return { top: rect.top, left: rect.left }
    },
    animateEditorModeSwitch (previousRect, nextAnchor, animatedElement) {
      if (!previousRect || !nextAnchor || !animatedElement) return
      if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
      const nextRect = nextAnchor.getBoundingClientRect()
      const offsetY = previousRect.top - nextRect.top
      if (Math.abs(offsetY) < 1 || typeof animatedElement.animate !== 'function') return
      // 先保持切换前标题的视觉位置，再平滑落到新布局，避免工具栏卸载造成正文瞬移。
      animatedElement.animate([
        { transform: `translate3d(0, ${offsetY}px, 0)`, opacity: 0.86 },
        { transform: 'translate3d(0, 0, 0)', opacity: 1 }
      ], {
        duration: 220,
        easing: 'cubic-bezier(.22, .8, .3, 1)'
      })
    },
    errMsg (e, fallback) {
      if (!e) return fallback
      if (typeof e === 'string') return e
      return e.msg || e.message || fallback
    },
    renderMarkdown (mkdn) {
      try {
        return DOMPurify.sanitize(md.render(mkdn || ''))
      } catch (e) {
        return this.fallbackMarkdown(mkdn || '')
      }
    },
    fallbackMarkdown (mkdn) {
      const escaped = mkdn.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      return escaped.replace(/^### (.*)$/gm, '<h3>$1</h3>')
        .replace(/^## (.*)$/gm, '<h2>$1</h2>').replace(/^# (.*)$/gm, '<h1>$1</h1>')
        .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>').replace(/`([^`]+)`/g, '<code>$1</code>')
        .replace(/\n{2,}/g, '</p><p>').replace(/^/, '<p>').replace(/$/, '</p>')
    },
    stripLeadingDocumentTitle (mkdn) {
      return String(mkdn || '').replace(/^(?:\uFEFF)?[ \t]*#(?!#)[ \t]+[^\r\n]*(?:\r?\n[ \t]*)?(?:\r?\n)?/, '')
    },
    slugify (text, index) {
      return `heading-${index}-${String(text).trim().toLowerCase().replace(/[\s#\/\\?&.]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 40) || 'item'}`
    },
    enhanceHeadings (container) {
      if (!container) return []
      const headings = Array.from(container.querySelectorAll('h1, h2, h3, h4'))
      headings.forEach((h, index) => {
        h.id = this.slugify(h.textContent, index)
        h.dataset.level = h.tagName.slice(1)
      })
      return headings
    },
    normalizeCodeBlocks (container) {
      if (!container) return
      container.querySelectorAll('pre code').forEach(code => {
        const raw = code.textContent.replace(/^\n+|\n+$/g, '')
        const lines = raw.split('\n')
        const indents = lines.filter(line => line.trim()).map(line => (line.match(/^[\t ]*/) || [''])[0].length)
        if (!indents.length) return
        const minIndent = Math.min(...indents)
        if (minIndent > 0) code.textContent = lines.map(line => line.slice(minIndent)).join('\n')
      })
    },
    refreshToc () {
      this.$nextTick(() => {
        const container = this.editMode ? this.getEditorElement() : this.$refs.readView
        const headings = this.enhanceHeadings(container)
        if (!headings.length) { this.tocItems = []; this.activeTocIndex = 0; return }
        const baseLevel = Math.min(...headings.map(h => Number(h.dataset.level || h.tagName.slice(1))))
        this.tocItems = headings.map((h, index) => ({
          id: h.id || this.slugify(h.textContent, index),
          text: h.textContent || '未命名标题',
          level: Number(h.dataset.level || h.tagName.slice(1)),
          displayLevel: Math.min(4, Math.max(1, Number(h.dataset.level || h.tagName.slice(1)) - baseLevel + 1))
        }))
        this.activeTocIndex = Math.min(this.activeTocIndex, this.tocItems.length - 1)
      })
    },
    setTocVisible (visible) { this.tocVisible = visible },
    scrollToHeading (id) {
      const shell = this.$refs.contentShell
      const container = this.editMode ? this.getEditorElement() : this.$refs.readView
      if (!shell || !container) return
      const target = container.querySelector(`#${this.escapeSelector(id)}`)
      if (!target) return
      const shellRect = shell.getBoundingClientRect()
      const targetRect = target.getBoundingClientRect()
      const top = targetRect.top - shellRect.top + shell.scrollTop - 24
      shell.scrollTo({ top, behavior: 'smooth' })
    },
    escapeSelector (value) {
      return window.CSS && CSS.escape ? CSS.escape(value) : String(value).replace(/([^a-zA-Z0-9_-])/g, '\\$1')
    },
    updateActiveToc () {
      const shell = this.$refs.contentShell
      const container = this.editMode ? this.getEditorElement() : this.$refs.readView
      if (!shell || !container || !this.tocItems.length) return
      const headings = Array.from(container.querySelectorAll('h1, h2, h3, h4'))
      const shellTop = shell.getBoundingClientRect().top
      let active = 0
      headings.forEach((h, index) => { if (h.getBoundingClientRect().top - shellTop <= 72) active = index })
      this.activeTocIndex = active
    },
    handleTitleKeydown (event) {
      if (!this.editMode) return
      if (event.key === 'Enter') { event.preventDefault(); event.target.blur() }
      if (event.key === 'Escape') {
        event.preventDefault()
        this.syncTitleElements(this.lastSavedTitle)
        event.target.blur()
      }
    },
    handleTitleInput (event) {
      if (!this.editMode) return
      this.syncTitleElements(event.target.textContent, event.target)
      this.scheduleDraftSave()
    },
    handleTitlePaste (event) {
      if (!this.editMode) return
      event.preventDefault()
      const text = (event.clipboardData || window.clipboardData).getData('text').replace(/\s+/g, ' ')
      document.execCommand('insertText', false, text)
    },
    getEditingTitle () {
      const titleElement = this.$refs.editorTitle || this.$refs.crumbTitle
      return titleElement
        ? titleElement.textContent.replace(/\s+/g, ' ').trim()
        : this.currentTitle
    },
    syncTitleElements (title, source = null) {
      const value = String(title == null ? '' : title)
      const elements = [this.$refs.crumbTitle, this.$refs.editorTitle]
      elements.forEach(element => {
        if (element && element !== source && element.textContent !== value) element.textContent = value
      })
    },
    normalizeTitle () {
      if (!this.editMode) return
      const title = this.getEditingTitle() || this.lastSavedTitle || '未命名文档'
      this.syncTitleElements(title)
      this.scheduleDraftSave()
    },
    flattenCatalog (nodes, parents = []) {
      const list = []
      nodes.forEach(node => {
        list.push({
          id: node.id, type: node.type, title: node.title,
          documentId: node.documentId,
          path: parents.map(item => item.title).join(' / '),
          parents: parents.map(item => item.id),
          updatedAtTimestamp: this.parseDocumentTime(node.contentUpdatedAt),
          updatedAt: this.formatDocumentUpdatedAt(node.contentUpdatedAt)
        })
        if (node.children && node.children.length) list.push(...this.flattenCatalog(node.children, [...parents, node]))
      })
      return list
    },
    parseDocumentTime (value) {
      if (!value) return 0
      const normalized = typeof value === 'string' ? value.replace(' ', 'T') : value
      const timestamp = new Date(normalized).getTime()
      return Number.isFinite(timestamp) ? timestamp : 0
    },
    formatDocumentUpdatedAt (value) {
      const timestamp = this.parseDocumentTime(value)
      if (!timestamp) return '-'
      const date = new Date(timestamp)
      const now = new Date()
      const startToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
      const startYesterday = startToday - 24 * 60 * 60 * 1000
      const time = `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
      if (timestamp >= startToday) return `今天 ${time}`
      if (timestamp >= startYesterday) return `昨天 ${time}`
      return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${time}`
    },
    handleSearchQueryChange (value) {
      this.activeSearchIndex = -1
      this.searchError = false
      clearTimeout(this.searchDebounceTimer)
      const keyword = String(value || '').trim()
      if (!keyword) {
        this.searchRequestSeq += 1
        this.searchLoading = false
        this.remoteSearchResults = []
        return
      }
      this.searchDebounceTimer = setTimeout(() => this.fetchSearchResults(keyword), 260)
    },
    highlightSearchSnippet (snippet) {
      const text = String(snippet || '')
      const keywords = String(this.searchQuery || '').trim().split(/\s+/)
        .filter(Boolean)
        .sort((left, right) => right.length - left.length)
      if (!text || !keywords.length) {
        return [{ text, highlight: false }]
      }
      const escapedKeywords = keywords.map(keyword =>
        keyword.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))
      const keywordPattern = new RegExp(`(${escapedKeywords.join('|')})`, 'ig')
      const normalizedKeywords = new Set(keywords.map(keyword => keyword.toLowerCase()))
      return text.split(keywordPattern)
        .filter(part => part !== '')
        .map(part => ({
          text: part,
          highlight: normalizedKeywords.has(part.toLowerCase())
        }))
    },
    async fetchSearchResults (keyword) {
      const requestSeq = ++this.searchRequestSeq
      this.searchLoading = true
      this.searchError = false
      try {
        const res = await searchCustomKnowledgeDocuments(this.knowledgeBaseId, keyword, 20)
        if (requestSeq !== this.searchRequestSeq || keyword !== this.searchQuery.trim()) return
        const documents = Array.isArray(res.data) ? res.data : []
        const catalog = new Map(this.flattenCatalog(this.treeData).map(item => [String(item.id), item]))
        this.remoteSearchResults = documents.map(document => {
          const localItem = catalog.get(String(document.uuid)) || {}
          return {
            ...localItem,
            id: document.uuid,
            documentId: document.documentId,
            type: 'doc',
            title: document.title || localItem.title || '未命名文档',
            path: [this.knowledgeBaseName, localItem.path].filter(Boolean).join(' / '),
            parents: localItem.parents || this.resolveSearchParents(document.parentUuid),
            snippet: document.snippet || '',
            updatedAtTimestamp: this.parseDocumentTime(document.contentUpdatedAt),
            updatedAt: this.formatDocumentUpdatedAt(document.contentUpdatedAt)
          }
        })
      } catch (e) {
        if (requestSeq !== this.searchRequestSeq) return
        console.error(e)
        this.remoteSearchResults = []
        this.searchError = true
      } finally {
        if (requestSeq === this.searchRequestSeq) this.searchLoading = false
      }
    },
    resolveSearchParents (parentUuid) {
      if (!parentUuid) return []
      const hit = this.findNodeAndParent(parentUuid)
      if (!hit) return []
      const parentCatalog = this.flattenCatalog(this.treeData).find(item => String(item.id) === String(parentUuid))
      return parentCatalog ? [...parentCatalog.parents, parentCatalog.id] : []
    },
    openSearchModal () {
      this.searchVisible = true
      this.searchQuery = ''
      this.remoteSearchResults = []
      this.searchError = false
      this.activeSearchIndex = -1
      this.$nextTick(() => { if (this.$refs.globalSearchInput) this.$refs.globalSearchInput.focus() })
    },
    closeSearchModal () {
      this.searchVisible = false
      this.searchQuery = ''
      this.remoteSearchResults = []
      this.searchRequestSeq += 1
      this.searchLoading = false
      this.activeSearchIndex = -1
      clearTimeout(this.searchDebounceTimer)
    },
    handleSearchKeydown (event) {
      if (event.key === 'ArrowDown') { event.preventDefault(); this.moveSearchSelection(1) }
      else if (event.key === 'ArrowUp') { event.preventDefault(); this.moveSearchSelection(-1) }
      else if (event.key === 'Enter' && this.visibleSearchResults.length) {
        event.preventDefault(); this.activateSearchResult(this.visibleSearchResults[this.activeSearchIndex >= 0 ? this.activeSearchIndex : 0])
      } else if (event.key === 'Escape') { event.preventDefault(); this.closeSearchModal() }
    },
    moveSearchSelection (direction) {
      const length = this.visibleSearchResults.length; if (!length) return
      const current = this.activeSearchIndex < 0 ? (direction > 0 ? 0 : length - 1) : (this.activeSearchIndex + direction + length) % length
      this.activeSearchIndex = current
      this.$nextTick(() => {
        const items = this.$el.querySelectorAll('.search-result-item')
        if (items[current]) items[current].scrollIntoView({ block: 'nearest' })
      })
    },
    async activateSearchResult (item) {
      this.closeSearchModal()
      item.parents.forEach(parentId => this.$set(this.expandedMap, parentId, true))
      if (item.type === 'folder') {
        this.$set(this.expandedMap, item.id, true)
        this.saveExpanded(); this.scrollTreeNodeIntoView(item.id); return
      }
      this.saveExpanded(); await this.selectDoc(item.id); this.scrollTreeNodeIntoView(item.id)
    },
    scrollTreeNodeIntoView (id) {
      this.$nextTick(() => {
        const tree = this.$refs.customTree && this.$refs.customTree.$el
        if (!tree) return
        const row = tree.querySelector('.el-tree-node.is-current')
        if (row) row.scrollIntoView({ block: 'center', behavior: 'smooth' })
      })
    },
    handleGlobalKeydown (event) {
      const key = event.key.toLowerCase()
      if ((event.metaKey || event.ctrlKey) && key === 's' && this.editMode) { event.preventDefault(); this.saveDoc() }
      if ((event.metaKey || event.ctrlKey) && key === 'j') { event.preventDefault(); this.openSearchModal() }
      if (event.key === 'Escape' && this.searchVisible) { event.preventDefault(); this.closeSearchModal() }
    },
    goBack () {
      const returnTo = this.$route.query.returnTo
      if (returnTo && typeof returnTo === 'string') {
        this.$router.push(returnTo)
        return
      }
      this.$router.push('/knowledge')
    },
    showTip (text) {
      this.statusText = text; this.statusVisible = true; clearTimeout(this.statusTimer)
      this.statusTimer = setTimeout(() => { this.statusVisible = false }, 1500)
    }
  }
}
</script>

<style scoped>

.knowledge-base-page {
  --bg: #ffffff;
  --line: #eceef2;
  --line-2: #e5e7eb;
  --text: #242933;
  --muted: #78808f;
  --muted-2: #a5adba;
  --brand: #00b96b;
  --brand-hover: #00a660;
  --blue: #1677ff;
  --hover: #f6f7f9;
  --active: #eef0f3;
  --shadow: 0 8px 28px rgba(15, 23, 42, .08);
  --sidebar-width: 304px;
  --toc-width: 276px;
  --top-height: 64px;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, "PingFang SC", "Microsoft YaHei", sans-serif;
}
.knowledge-base-page, .knowledge-base-page * { box-sizing: border-box; }
button, input { font: inherit; }
button { border: 0; background: transparent; cursor: pointer; color: inherit; }

.app {
  height: 100%;
  display: grid;
  grid-template-columns: var(--sidebar-width) 10px minmax(0, 1fr);
  overflow: hidden;
  min-height: 0;
  position: relative;
}

.knowledge-sidebar {
  grid-column: 1;
  grid-row: 1;
  height: 100%;
  max-height: 100%;
  background: #fff;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}
.sidebar-resizer {
  position: relative;
  z-index: 20;
  grid-column: 2;
  grid-row: 1;
  width: 10px;
  height: 100%;
  cursor: col-resize;
  touch-action: none;
  outline: none;
}
.sidebar-resizer::after {
  content: "";
  position: absolute;
  top: 0;
  bottom: 0;
  left: 4px;
  width: 1px;
  background: var(--line);
  transition: width .14s ease, background .14s ease;
}
.sidebar-resizer:hover::after,
.sidebar-resizer:focus-visible::after,
.sidebar-resizing .sidebar-resizer::after {
  width: 2px;
  background: #9aa3af;
}
.sidebar-resizing,
.sidebar-resizing * {
  cursor: col-resize !important;
  user-select: none !important;
}
.space-head {
  min-height: 104px;
  padding: 12px 14px 14px;
  border-bottom: 1px solid #f5f6f8;
  flex: 0 0 auto;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: space-between;
}
.space-head .page-back-button.el-button--text {
  color: #409eff;
}
.space-head .page-back-button.el-button--text:hover,
.space-head .page-back-button.el-button--text:focus {
  color: #66b1ff;
}
.kb-name {
  width: 100%;
  padding: 0 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #202632;
  font-size: 18px;
  line-height: 1.4;
  font-weight: 700;
  letter-spacing: -.01em;
}


.sidebar-tree-panel {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.search-row {
  display: flex;
  gap: 8px;
  padding: 14px 8px 10px;
  align-items: center;
  flex: 0 0 auto;
  position: relative;
}
.search-box {
  flex: 1;
  height: 38px;
  border-radius: 9px;
  background: #f6f7f9;
  display: flex;
  align-items: center;
  padding: 0 10px;
  color: var(--muted-2);
  min-width: 0;
}
.search-box input {
  border: 0;
  outline: 0;
  background: transparent;
  width: 100%;
  color: var(--text);
  margin-left: 8px;
  min-width: 0;
}
.search-box kbd {
  color: #a7adb8;
  font-size: 12px;
  font-weight: 400;
  white-space: nowrap;
}
.plus-btn {
  width: 38px;
  height: 38px;
  border-radius: 9px;
  border: 1px solid var(--line);
  background: #fff;
  color: #4b5563;
  font-size: 24px;
  line-height: 1;
  transition: background .16s ease, border-color .16s ease;
}
.plus-btn:hover,
.plus-btn.active {
  background: #f3f5f8;
  border-color: #dce1e8;
}
.quick-create-menu {
  position: absolute;
  top: 58px;
  right: 8px;
  width: 154px;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 12px 34px rgba(15, 23, 42, .14);
  z-index: 50;
  display: none;
}
.quick-create-menu.show { display: block; }
.quick-create-menu button {
  width: 100%;
  min-height: 36px;
  padding: 0 10px;
  border-radius: 7px;
  display: flex;
  align-items: center;
  gap: 9px;
  color: #303846;
  text-align: left;
}
.quick-create-menu button:hover { background: #f5f6f8; }
.quick-create-menu .menu-icon {
  width: 20px;
  height: 20px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #687386;
  font-size: 15px;
}
.root-create-row {
  margin: 2px 6px 6px;
  padding-left: 10px !important;
  border-radius: 8px;
  background: #f8f9fb;
}

.nav-main {
  display: flex;
  align-items: center;
  gap: 12px;
  height: 38px;
  padding: 0 18px;
  color: #353b45;
  font-weight: 500;
  flex: 0 0 auto;
}
.tree-wrap {
  flex: 1 1 auto;
  min-height: 0;
  height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 4px 6px 96px;
  scrollbar-gutter: stable;
  overscroll-behavior: contain;
  -webkit-overflow-scrolling: touch;
}
.tree-wrap::-webkit-scrollbar { width: 8px; }
.tree-wrap::-webkit-scrollbar-thumb { background: #d6d9de; border-radius: 8px; }
.tree-wrap::-webkit-scrollbar-track { background: transparent; }

.tree-node { user-select: none; }
.tree-row {
  height: 34px;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 10px;
  border-radius: 7px;
  color: #3f4652;
  white-space: nowrap;
  overflow: hidden;
  line-height: 34px;
}
.tree-row:hover { background: var(--hover); }
.tree-row.folder { font-weight: 400; background: transparent !important; }
.tree-row.folder:hover { background: #fafafa !important; }
.tree-row.doc.active {
  background: var(--active);
  color: #1f2937;
  font-weight: 700;
}
.tree-row .label { overflow: hidden; text-overflow: ellipsis; flex: 1; min-width: 0; }
.tree-actions {
  margin-left: auto;
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 28px;
  opacity: 0;
  pointer-events: none;
}
.tree-row:hover .tree-actions, .tree-row.menu-open .tree-actions { opacity: 1; pointer-events: auto; }
.tree-more {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  color: #6b7280;
  letter-spacing: 1px;
  line-height: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.tree-more:hover { background: #e9edf3; color: #111827; }
.tree-node { position: relative; }
.tree-menu {
  position: absolute;
  right: 10px;
  top: 32px;
  width: 136px;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 10px 28px rgba(15, 23, 42, .14);
  z-index: 30;
}
.tree-menu button {
  width: 100%;
  height: 32px;
  padding: 0 10px;
  border-radius: 7px;
  text-align: left;
  color: #303846;
  display: flex;
  align-items: center;
  gap: 8px;
}
.tree-menu button:hover { background: #f5f6f8; }
.create-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 38px;
  padding-right: 10px;
  margin: 2px 0 4px;
}
.create-row input {
  flex: 1;
  min-width: 0;
  height: 30px;
  border: 1px solid #d8dde6;
  border-radius: 7px;
  outline: none;
  padding: 0 8px;
  color: #1f2937;
  background: #fff;
}
.create-row input:focus { border-color: #8bbcff; box-shadow: 0 0 0 3px rgba(22,119,255,.10); }
.create-ok, .create-cancel {
  width: 28px;
  height: 28px;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #4b5563;
  background: #f6f7f9;
  flex: 0 0 28px;
}
.create-ok { color: #0f9f5f; }
.create-ok:hover, .create-cancel:hover { background: #e9edf3; }
.twisty {
  width: 16px;
  height: 16px;
  color: #737b88;
  text-align: center;
  flex: 0 0 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 16px;
  transform: translateY(1px);
  font-size: 11px;
}
.children { display: none; }
.tree-node.expanded > .children { display: block; }
.nav-main {
  cursor: pointer;
  border-radius: 7px;
  margin: 0 8px;
}
.nav-main:hover { background: var(--hover); }
.nav-main.active {
  background: var(--active);
  color: #1f2937;
  font-weight: 700;
}

.main {
  grid-column: -2 / -1;
  grid-row: 1;
  min-width: 0;
  min-height: 0;
  display: grid;
  grid-template-rows: var(--top-height) 1fr;
  overflow: hidden;
  position: relative;
  background: #fff;
}
.editing-main {
  --tools-height: 46px;
  grid-template-rows: var(--top-height) var(--tools-height) minmax(0, 1fr);
}
.editor-tools-row { min-width: 0; }
.editing-main .toc-panel { height: calc(100vh - var(--top-height) - var(--tools-height)); }
.editing-main .toc-show-btn { top: calc(84px + var(--tools-height)); }
.topbar {
  height: var(--top-height);
  border-bottom: 1px solid var(--line);
  display: flex;
  align-items: center;
  padding: 0 16px 0 20px;
  gap: 16px;
  min-width: 0;
  background: rgba(255,255,255,.96);
  backdrop-filter: blur(10px);
  z-index: 5;
}
.crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  color: #5d6675;
}
.crumb .doc-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 480px;
  min-width: 28px;
  padding: 5px 7px;
  margin-left: -7px;
  border-radius: 6px;
  outline: none;
  border: 1px solid transparent;
  transition: background .16s ease, border-color .16s ease, box-shadow .16s ease;
}
.editing-main .crumb .doc-name {
  cursor: text;
}
.editing-main .crumb .doc-name:hover {
  background: #f6f7f9;
}
.editing-main .crumb .doc-name:focus {
  overflow: visible;
  text-overflow: clip;
  background: #fff;
  border-color: #b9d3ff;
  box-shadow: 0 0 0 3px rgba(22,119,255,.10);
}
.latest-tip {
  color: #96a0ad;
  font-size: 13px;
  white-space: nowrap;
  display: none;
}
.editing-main .latest-tip { display: inline; }

.toolbar {
  margin-left: auto;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 9px;
  white-space: nowrap;
  flex-wrap: nowrap;
  min-width: max-content;
}
.icon-btn {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #1f2937;
  flex: 0 0 auto;
}
.icon-btn:hover { background: var(--hover); }
.ai-dot {
  color: #fff;
  background: linear-gradient(135deg, #49d17c, #16b56b);
  font-weight: 800;
  font-size: 13px;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 26px;
}
.text-btn {
  height: 34px;
  padding: 0 16px;
  border: 1px solid var(--line-2);
  border-radius: 8px;
  background: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  white-space: nowrap;
  flex: 0 0 auto;
}
.text-btn:hover { background: #fafafa; }
.green-btn {
  width: 56px;
  height: 34px;
  padding: 0;
  border-radius: 8px;
  color: #fff;
  background: var(--brand);
  font-weight: 700;
  white-space: nowrap;
  flex: 0 0 auto;
}
.green-btn:hover { background: var(--brand-hover); }
.copy-markdown-btn {
  width: 34px;
  padding: 0;
}
.ghost-btn {
  height: 34px;
  padding: 0 12px;
  border-radius: 8px;
  border: 1px solid var(--line-2);
  background: #fff;
  color: #4b5563;
  white-space: nowrap;
  flex: 0 0 auto;
}

.content-shell {
  height: 100%;
  min-height: 0;
  display: grid;
  grid-template-columns: minmax(0, 1fr) var(--toc-width);
  overflow: auto;
  transition: grid-template-columns .18s ease;
  position: relative;
  align-items: start;
  scroll-behavior: smooth;
  scroll-padding-bottom: 320px;
}
.content-shell.toc-hidden { grid-template-columns: minmax(0, 1fr) 0; }
.content-shell::-webkit-scrollbar { width: 8px; height: 8px; }
.content-shell::-webkit-scrollbar-thumb { background: #cfd3da; border-radius: 10px; }
.content-shell::-webkit-scrollbar-track { background: transparent; }

.article-scroll {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: clip;
  overflow-y: visible;
  padding: 0 36px 24px;
  position: relative;
  background: #fff;
}

.watermark-layer {
  pointer-events: none;
  position: fixed;
  inset: var(--top-height) 0 0 var(--sidebar-width);
  z-index: 0;
  opacity: .045;
  background-image: repeating-linear-gradient(-15deg, transparent 0 160px, rgba(120,130,145,.7) 160px 161px, transparent 161px 320px);
}
.watermark-layer::after {
  content: "袋鼠云K2 · 知识库示例";
  position: absolute;
  top: 18%;
  left: 4%;
  width: 100%;
  height: 100%;
  color: #64748b;
  font-size: 16px;
  font-weight: 700;
  transform: rotate(-15deg);
  text-shadow: 0 160px 0 currentColor, 260px 80px 0 currentColor, 520px 180px 0 currentColor, 800px 60px 0 currentColor, 1080px 160px 0 currentColor, 120px 360px 0 currentColor, 420px 460px 0 currentColor, 760px 360px 0 currentColor;
}

.article-inner {
  width: 100%;
  max-width: 850px;
  min-width: 0;
  margin: 0 auto;
  padding-top: 42px;
  padding-bottom: 24px;
  position: relative;
  z-index: 1;
}

.read-view, .wysiwyg-editor {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  outline: none;
  overflow-wrap: anywhere;
}
.document-preview {
  width: 100%;
  min-height: 160px;
}
.preview-document-title {
  margin: 0 0 34px;
  color: #1f2630;
  font-size: 36px;
  font-weight: 750;
  line-height: 1.22;
  letter-spacing: -.025em;
  overflow-wrap: anywhere;
}
.read-view ::v-deep img,
.wysiwyg-editor ::v-deep img,
.read-view ::v-deep video,
.wysiwyg-editor ::v-deep video,
.read-view ::v-deep iframe,
.wysiwyg-editor ::v-deep iframe {
  max-width: 100%;
  height: auto;
}
.read-view ::v-deep pre,
.wysiwyg-editor ::v-deep pre,
.read-view ::v-deep table,
.wysiwyg-editor ::v-deep table {
  display: block;
  max-width: 100%;
  overflow-x: auto;
}

.editor-wrap { display: none; }
.editing .read-view { display: none; }
/* 将正文列的可用高度传给编辑器，空文档也能点击标题下方的空白。 */
.editing-main .article-scroll {
  align-self: stretch;
  display: flex;
  flex-direction: column;
  padding-bottom: 0;
}
.article-inner.editing { padding-top: 24px; }
.article-inner.editing,
.editing .editor-wrap {
  display: flex;
  flex-direction: column;
  flex: 1 0 auto;
  padding-bottom: 0;
}
.editor-document-title {
  width: 100%;
  min-height: 54px;
  margin: 0 0 32px;
  padding: 2px 0 10px;
  border-bottom: 1px solid transparent;
  outline: none;
  color: #1f2630;
  font-size: 36px;
  font-weight: 750;
  line-height: 1.22;
  letter-spacing: -.025em;
  overflow-wrap: anywhere;
  transition: border-color .16s ease, box-shadow .16s ease;
}
.editor-document-title:empty::before {
  content: "未命名文档";
  color: #b1b7c1;
  pointer-events: none;
}
.editor-document-title:hover {
  border-bottom-color: #e5e8ed;
}
.editor-document-title:focus {
  border-bottom-color: #9fc3ff;
  box-shadow: 0 2px 0 rgba(22,119,255,.08);
}

.toc-panel {
  min-width: 0;
  height: calc(100vh - var(--top-height));
  overflow: hidden;
  background: rgba(255,255,255,.84);
  z-index: 2;
  transition: opacity .18s ease, transform .18s ease;
  position: sticky;
  top: 0;
  align-self: start;
}
.toc-hidden .toc-panel { opacity: 0; transform: translateX(16px); pointer-events: none; }
.toc-inner {
  position: static;
  height: 100%;
  padding: 34px 22px 96px 18px;
  overflow: auto;
}
.toc-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 700;
  color: #222832;
  margin-bottom: 14px;
}
.toc-title .toc-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 6px;
}
.toc-mini {
  width: 30px;
  height: 30px;
  padding: 0;
  border: 1px solid transparent;
  border-radius: 8px;
  color: #77808e;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background .16s ease, border-color .16s ease, color .16s ease, transform .16s ease;
}
.toc-mini svg {
  width: 17px;
  height: 17px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
  pointer-events: none;
}
.toc-mini:hover {
  background: #f4f6f8;
  border-color: #e7eaf0;
  color: #242b35;
}
.toc-mini:active { transform: scale(.94); }
.toc-list { padding-left: 0; font-size: 14px; }
.toc-item {
  display: flex;
  align-items: center;
  min-height: 28px;
  color: #4b5563;
  text-decoration: none;
  line-height: 1.45;
  padding: 4px 0 4px 12px;
  border-left: 2px solid transparent;
  margin-left: -2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.toc-item:hover { color: #111827; }
.toc-item.active { border-left-color: #1f2937; color: #111827; font-weight: 700; }
.toc-item.level-1 { padding-left: 12px; }
.toc-item.level-2 { padding-left: 24px; }
.toc-item.level-3 { padding-left: 36px; }
.toc-item.level-4 { padding-left: 48px; }
.toc-empty { color: #a3abb8; padding: 20px 12px; line-height: 1.7; }
.toc-show-btn {
  position: fixed;
  right: 16px;
  top: 84px;
  z-index: 8;
  display: none;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 32px;
  padding: 0 12px 0 10px;
  border: 1px solid #e5e9ef;
  border-radius: 16px;
  background: rgba(255,255,255,.98);
  color: #667085;
  box-shadow: 0 3px 12px rgba(15,23,42,.07);
  white-space: nowrap;
  font-size: 12px;
  font-weight: 600;
  transition: background .16s ease, border-color .16s ease, color .16s ease, box-shadow .16s ease, transform .16s ease;
}
.toc-show-btn svg {
  width: 16px;
  height: 16px;
  flex: 0 0 16px;
  display: block;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.toc-show-content {
  height: 100%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  line-height: 1;
  vertical-align: middle;
}
.toc-show-label {
  display: block;
  line-height: 16px;
}
.toc-show-btn:hover {
  background: #fff;
  border-color: #d5dbe4;
  color: #344054;
  box-shadow: 0 5px 16px rgba(15,23,42,.10);
  transform: translateY(1px);
}
.toc-show-btn:active { transform: translateY(0) scale(.98); }
.toc-hidden .toc-show-btn { display: inline-flex; }
.lang-float {
  position: fixed;
  right: 18px;
  top: 54%;
  width: 42px;
  height: 42px;
  border-radius: 50%;
  background: #ff85ad;
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-weight: 800;
  box-shadow: var(--shadow);
  z-index: 12;
}
.status-tip {
  position: fixed;
  left: 50%;
  bottom: 28px;
  transform: translateX(-50%) translateY(16px);
  background: rgba(17,24,39,.88);
  color: #fff;
  padding: 9px 14px;
  border-radius: 999px;
  opacity: 0;
  pointer-events: none;
  transition: .2s ease;
  z-index: 20;
  font-size: 13px;
}
.status-tip.show { opacity: 1; transform: translateX(-50%) translateY(0); }

.search-box {
  cursor: pointer;
  transition: background .16s ease, box-shadow .16s ease;
}
.search-box:hover {
  background: #f1f3f6;
  box-shadow: inset 0 0 0 1px #e5e8ed;
}
.search-box input[readonly] { cursor: pointer; }

.search-modal {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: none;
  align-items: flex-start;
  justify-content: center;
  padding: 12vh 24px 40px;
}
.search-modal.show { display: flex; }
.search-modal-backdrop {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, .42);
  backdrop-filter: blur(2px);
  animation: searchFadeIn .16s ease-out;
}
.search-dialog {
  position: relative;
  z-index: 1;
  width: min(760px, calc(100vw - 48px));
  max-height: min(620px, 76vh);
  overflow: hidden;
  border: 1px solid rgba(229, 231, 235, .94);
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 24px 72px rgba(15, 23, 42, .24), 0 4px 14px rgba(15, 23, 42, .08);
  animation: searchDialogIn .18s ease-out;
}
.search-dialog-head {
  height: 68px;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 18px;
  border-bottom: 1px solid transparent;
}
.search-dialog.has-results .search-dialog-head { border-bottom-color: var(--line); }
.dialog-search-icon {
  color: #6f7785;
  font-size: 25px;
  line-height: 1;
  transform: translateY(1px);
  flex: 0 0 auto;
}
#globalSearchInput {
  flex: 1;
  min-width: 0;
  height: 100%;
  border: 0;
  outline: 0;
  background: transparent;
  color: #202632;
  font-size: 17px;
}
#globalSearchInput::placeholder { color: #a7aebb; }
.search-shortcut {
  height: 26px;
  padding: 0 8px;
  border: 1px solid #e2e5ea;
  border-radius: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #929aa7;
  background: #fafbfc;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: .04em;
  flex: 0 0 auto;
}
.search-result-panel {
  max-height: min(540px, calc(76vh - 68px));
  overflow: hidden;
}
.search-result-panel[hidden] { display: none; }
.search-result-head {
  height: 42px;
  padding: 0 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #929aa7;
  font-size: 12px;
  font-weight: 600;
}
.search-result-list {
  max-height: min(498px, calc(76vh - 110px));
  overflow-y: auto;
  padding: 0 8px 10px;
  scrollbar-gutter: stable;
}
.search-result-list::-webkit-scrollbar { width: 8px; }
.search-result-list::-webkit-scrollbar-thumb { background: #d7dbe1; border-radius: 8px; }
.search-result-item {
  width: 100%;
  min-height: 58px;
  padding: 8px 12px;
  border-radius: 10px;
  display: grid;
  grid-template-columns: 30px minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
  text-align: left;
  color: #303744;
}
.search-result-item:hover,
.search-result-item.active {
  background: #f3f5f7;
}
.search-result-item.is-recent {
  min-height: 40px;
  padding: 5px 12px;
  border-radius: 7px;
  grid-template-columns: 26px minmax(0, 1fr) auto;
  gap: 8px;
}
.search-result-item.is-recent .search-result-icon {
  width: 22px;
  height: 22px;
}
.search-result-item.is-recent .search-result-title {
  max-width: 100%;
  font-weight: 500;
}
.search-result-item.is-recent .search-result-main {
  display: block;
}
.search-result-icon {
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
}
.search-node-icon {
  width: 17px;
  height: 17px;
  fill: none;
  stroke: #87909d;
  stroke-width: 1.65;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.search-result-icon.folder .search-node-icon {
  stroke: #788290;
}
.search-result-main {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 12px;
}
.search-result-item.has-snippet {
  min-height: 64px;
}
.search-result-item.has-snippet .search-result-main {
  display: block;
}
.search-result-title-row {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 12px;
}
.search-result-title {
  flex: 0 1 auto;
  max-width: 46%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #303744;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.45;
}
.search-result-path {
  flex: 1 1 auto;
  min-width: 0;
  padding-left: 12px;
  border-left: 1px solid #e7eaf0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #9aa2ae;
  font-size: 12px;
  line-height: 1.35;
}
.search-result-snippet {
  display: block;
  margin-top: 3px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #8d96a3;
  font-size: 12px;
  line-height: 1.4;
}
.search-snippet-highlight {
  color: #475467;
  font-weight: 700;
}
.search-result-meta {
  color: #9aa2ae;
  font-size: 12px;
  white-space: nowrap;
}
.search-empty {
  min-height: 140px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #a0a8b4;
  font-size: 14px;
}
@keyframes searchFadeIn { from { opacity: 0; } to { opacity: 1; } }
@keyframes searchDialogIn {
  from { opacity: 0; transform: translateY(-10px) scale(.985); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}

@media (max-width: 1200px) {
  :root { --sidebar-width: 280px; --toc-width: 232px; }
  .article-inner { max-width: 780px; }
  .toolbar .optional { display: none; }
}
@media (max-width: 980px) {
  .app { grid-template-columns: minmax(0, 1fr); }
  .knowledge-sidebar { display: none; }
  .sidebar-resizer { display: none; }
  .watermark-layer { left: 0; }
  .content-shell { grid-template-columns: minmax(0, 1fr) 0; }
  .toc-panel { display: none; }
  .toc-show-btn { display: none !important; }
  .article-scroll { padding: 0 22px 24px; }
  .preview-document-title,
  .editor-document-title { margin-bottom: 28px; font-size: 30px; }
  .search-modal { padding: 9vh 12px 24px; }
  .search-dialog { width: calc(100vw - 24px); border-radius: 14px; }
  .search-result-meta { display: none; }
  .search-result-main { gap: 8px; }
  .search-result-title { max-width: 42%; }
  .search-result-path { padding-left: 8px; }
}

.knowledge-base-page {
  width: 100%;
  height: 100%;
  min-height: 0;
  color: var(--text);
  background: var(--bg);
  overflow: hidden;
  font-size: 14px;
}
.knowledge-base-page button,
.knowledge-base-page input { font: inherit; }
.knowledge-base-page button { cursor: pointer; }
.element-reset.el-button {
  border: 0;
  background: transparent;
  padding: 0;
  color: inherit;
}
.plus-btn.el-button { padding: 0; }
.green-btn.el-button {
  border: 0;
  color: #fff;
  background: var(--brand);
  padding: 0;
}
.green-btn.el-button:hover,
.green-btn.el-button:focus { color: #fff; background: var(--brand-hover); }
.ghost-btn.el-button {
  height: 34px;
  padding: 0 12px;
  border: 1px solid var(--line-2);
  border-radius: 8px;
  background: #fff;
  color: #4b5563;
}
.copy-markdown-btn.el-button {
  width: 34px;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.copy-markdown-btn.el-button ::v-deep i {
  margin: 0;
  line-height: 1;
}
.ghost-btn.el-button:hover,
.ghost-btn.el-button:focus {
  color: #1f2937;
  background: #fafafa;
  border-color: #d8dde6;
}
.toc-mini.el-button { padding: 0; }
.toc-show-btn.el-button { padding: 0 12px 0 10px; }
.tree-root-create { margin: 2px 6px 6px; }
.create-row .create-input { flex: 1; min-width: 0; }
.create-row .create-input ::v-deep .el-input__inner,
.create-row ::v-deep .create-input .el-input__inner {
  height: 30px;
  line-height: 30px;
  border-radius: 7px;
  padding: 0 8px;
}
.search-dialog-head .global-search-input { flex: 1; min-width: 0; }
.search-dialog-head ::v-deep .global-search-input .el-input__inner {
  height: 66px;
  border: 0;
  padding: 0;
  color: #202632;
  font-size: 17px;
  background: transparent;
}
.search-dialog-head ::v-deep .global-search-input .el-input__inner:focus { box-shadow: none; }
.quick-create-menu { display: block; }
.search-modal { display: flex; }
.search-result-item { border: 0; background: transparent; }
.tree-row { cursor: pointer; }
.tree-row.folder .folder-symbol { color: #8a6a18; }
.tree-row.doc .doc-symbol { color: #3278ef; }
.tree-symbol {
  width: 16px;
  height: 16px;
  flex: 0 0 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
}
.fade-tip-enter-active, .fade-tip-leave-active { transition: .2s ease; }
.fade-tip-enter, .fade-tip-leave-to { opacity: 0; transform: translateX(-50%) translateY(16px); }
.kb-empty-body {
  min-height: 280px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #a0a8b4;
}
.kb-empty-body .empty-hint {
  margin: 0;
  font-size: 13px;
  color: #94a3b8;
}
@media (max-width: 980px) {
  .knowledge-base-page { min-height: 0; }
}

.read-view ::v-deep h1,
.wysiwyg-editor ::v-deep h1 { font-size: 40px; line-height: 1.22; margin: 0 0 22px; letter-spacing: -.02em; }
.read-view ::v-deep h2,
.wysiwyg-editor ::v-deep h2 { font-size: 28px; line-height: 1.35; margin: 36px 0 18px; }
.read-view ::v-deep h3,
.wysiwyg-editor ::v-deep h3 { font-size: 22px; line-height: 1.4; margin: 30px 0 14px; }
.read-view ::v-deep h4,
.wysiwyg-editor ::v-deep h4 { font-size: 18px; line-height: 1.45; margin: 24px 0 12px; }
.read-view ::v-deep p,
.read-view ::v-deep li,
.wysiwyg-editor ::v-deep p,
.wysiwyg-editor ::v-deep li { font-size: 16px; line-height: 1.9; color: #252b35; }
.read-view ::v-deep p,
.wysiwyg-editor ::v-deep p { margin: 8px 0 12px; }
.read-view ::v-deep a,
.wysiwyg-editor ::v-deep a { color: var(--blue); text-decoration: none; }
.read-view ::v-deep ul,
.read-view ::v-deep ol,
.wysiwyg-editor ::v-deep ul,
.wysiwyg-editor ::v-deep ol { padding-left: 1.5em; }
.read-view ::v-deep blockquote,
.wysiwyg-editor ::v-deep blockquote { margin: 18px 0; padding: 8px 16px; border-left: 4px solid #d8dee7; background: #fafafa; color: #5d6675; border-radius: 6px; }
.read-view ::v-deep code,
.wysiwyg-editor ::v-deep code { padding: 2px 5px; border-radius: 5px; background: #f2f4f7; font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace; font-size: .92em; }
.read-view ::v-deep pre,
.wysiwyg-editor ::v-deep pre { margin: 18px 0; padding: 14px 18px; border-radius: 10px; background: #f6f8fb; color: #334155; border: 1px solid #e6eaf0; box-shadow: inset 4px 0 0 #dce3ec; overflow: auto; text-align: left; }
.read-view ::v-deep pre code,
.wysiwyg-editor ::v-deep pre code { padding: 0; background: transparent; color: inherit; display: block; white-space: pre-wrap; overflow-wrap: anywhere; tab-size: 2; font-size: 14px; line-height: 1.75; text-align: left; }
.read-view ::v-deep table,
.wysiwyg-editor ::v-deep table { width: 100%; border-collapse: collapse; margin: 18px 0; font-size: 15px; }
.read-view ::v-deep th,
.read-view ::v-deep td,
.wysiwyg-editor ::v-deep th,
.wysiwyg-editor ::v-deep td { border: 1px solid var(--line-2); padding: 10px 12px; vertical-align: top; }
.read-view ::v-deep th,
.wysiwyg-editor ::v-deep th { background: #fafafa; font-weight: 700; }
.read-view ::v-deep hr,
.wysiwyg-editor ::v-deep hr { border: 0; border-top: 1px solid var(--line); margin: 28px 0; }
.read-view ::v-deep .knowledge-attachment-block,
.wysiwyg-editor ::v-deep .knowledge-attachment-block {
  position: relative;
  display: inline-flex;
  align-items: center;
  vertical-align: middle;
  width: fit-content;
  max-width: 100%;
  margin: 0 4px 0 0;
  padding: 0 3px;
  border-radius: 3px;
  font-size: 16px;
  line-height: 1;
  transition: background .15s ease;
}
.read-view ::v-deep .knowledge-attachment-link,
.wysiwyg-editor ::v-deep .knowledge-attachment-link {
  display: inline-flex;
  align-items: center;
  max-width: 100%;
  color: #1677ff;
  font-size: inherit;
  line-height: inherit;
  text-decoration: none;
  vertical-align: middle;
  transform: translateY(-1px);
}
.read-view ::v-deep .knowledge-attachment-link:hover,
.wysiwyg-editor ::v-deep .knowledge-attachment-link:hover { color: #095fc7; text-decoration: none; }
.read-view ::v-deep .knowledge-attachment-block:hover,
.read-view ::v-deep .knowledge-attachment-block.is-active,
.wysiwyg-editor ::v-deep .knowledge-attachment-block:hover,
.wysiwyg-editor ::v-deep .knowledge-attachment-block.is-active { background: #eaf3ff; }
.read-view ::v-deep .knowledge-attachment-download,
.wysiwyg-editor ::v-deep .knowledge-attachment-download {
  position: absolute;
  z-index: 4;
  right: 0;
  bottom: calc(100% + 7px);
  width: auto;
  height: 32px;
  margin: 0;
  padding: 0 10px;
  border: 1px solid #d9e2ef;
  border-radius: 6px;
  background: #fff;
  color: #475467;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  white-space: nowrap;
  box-shadow: 0 5px 16px rgba(31, 41, 55, .16);
  opacity: 0;
  pointer-events: none;
  cursor: pointer;
  transition: opacity .15s ease, background .15s ease, color .15s ease;
}
.read-view ::v-deep .knowledge-attachment-block.is-active .knowledge-attachment-download,
.wysiwyg-editor ::v-deep .knowledge-attachment-block.is-active .knowledge-attachment-download { opacity: 1; pointer-events: auto; }
.read-view ::v-deep .knowledge-attachment-download:hover,
.wysiwyg-editor ::v-deep .knowledge-attachment-download:hover { background: #dbeafe; color: #1677ff; }
.read-view ::v-deep .knowledge-attachment-download::after,
.wysiwyg-editor ::v-deep .knowledge-attachment-download::after {
  content: '';
  position: absolute;
  right: 12px;
  bottom: -5px;
  width: 8px;
  height: 8px;
  border-right: 1px solid #d9e2ef;
  border-bottom: 1px solid #d9e2ef;
  background: inherit;
  transform: rotate(45deg);
}
.read-view ::v-deep .knowledge-attachment-download svg,
.wysiwyg-editor ::v-deep .knowledge-attachment-download svg {
  width: 16px;
  height: 16px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.read-view ::v-deep .knowledge-attachment-download span,
.wysiwyg-editor ::v-deep .knowledge-attachment-download span { font-size: 13px; line-height: 1; }
.read-view ::v-deep .attachment-file-icon,
.wysiwyg-editor ::v-deep .attachment-file-icon {
  flex: 0 0 auto;
  width: 14px;
  height: 16px;
  margin-right: 5px;
  overflow: visible;
}
.read-view ::v-deep .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-icon-page { fill: #6b7280; }
.read-view ::v-deep .attachment-file-icon.is-docx .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-docx .attachment-icon-page,
.read-view ::v-deep .attachment-file-icon.is-word .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-word .attachment-icon-page { fill: #2f80ed; }
.read-view ::v-deep .attachment-icon-fold,
.wysiwyg-editor ::v-deep .attachment-icon-fold { fill: none; stroke: rgba(255,255,255,.9); stroke-width: 1.2; }
.read-view ::v-deep .attachment-file-icon.is-pdf .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-pdf .attachment-icon-page { fill: #e5484d; }
.read-view ::v-deep .attachment-file-icon.is-ppt .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-ppt .attachment-icon-page { fill: #ef7a22; }
.read-view ::v-deep .attachment-file-icon.is-md .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-md .attachment-icon-page { fill: #596579; }
.read-view ::v-deep .attachment-file-icon.is-sheet .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-sheet .attachment-icon-page { fill: #2f9e65; }
.read-view ::v-deep .attachment-file-icon.is-text .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-text .attachment-icon-page { fill: #64748b; }
.read-view ::v-deep .attachment-file-icon.is-data .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-data .attachment-icon-page { fill: #168aad; }
.read-view ::v-deep .attachment-file-icon.is-code .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-code .attachment-icon-page { fill: #3c6e71; }
.read-view ::v-deep .attachment-file-icon.is-archive .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-archive .attachment-icon-page { fill: #7c5cba; }
.read-view ::v-deep .attachment-file-icon.is-ebook .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-ebook .attachment-icon-page { fill: #9a6b3f; }
.read-view ::v-deep .attachment-file-icon.is-audio .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-audio .attachment-icon-page { fill: #d14d8b; }
.read-view ::v-deep .attachment-file-icon.is-video .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-video .attachment-icon-page { fill: #5b61d6; }
.read-view ::v-deep .attachment-file-icon.is-design .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-design .attachment-icon-page { fill: #b54bb5; }
.read-view ::v-deep .attachment-file-icon.is-diagram .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-diagram .attachment-icon-page { fill: #357f8c; }
.read-view ::v-deep .attachment-file-icon.is-cad .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-cad .attachment-icon-page { fill: #39798f; }
.read-view ::v-deep .attachment-file-icon.is-other .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-other .attachment-icon-page { fill: #6b7280; }
.read-view ::v-deep .attachment-icon-label,
.wysiwyg-editor ::v-deep .attachment-icon-label { fill: #fff; font: 800 6px Arial, sans-serif; }
.read-view ::v-deep .attachment-file-name,
.wysiwyg-editor ::v-deep .attachment-file-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.read-view ::v-deep .attachment-file-meta,
.wysiwyg-editor ::v-deep .attachment-file-meta { flex: 0 0 auto; white-space: nowrap; }

</style>

<style>
.knowledge-base-page .tree-node { position: relative; user-select: none; }
.knowledge-base-page .tree-row {
  height: 34px;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 10px;
  border-radius: 7px;
  color: #3f4652;
  white-space: nowrap;
  overflow: hidden;
  line-height: 34px;
  cursor: pointer;
}
.knowledge-base-page .tree-row:hover { background: var(--hover); }
.knowledge-base-page .tree-row.folder { font-weight: 400; background: transparent !important; }
.knowledge-base-page .tree-row.folder:hover { background: #fafafa !important; }
.knowledge-base-page .tree-row.doc.active {
  background: var(--active);
  color: #1f2937;
  font-weight: 700;
}
.knowledge-base-page .tree-row .label {
  overflow: hidden;
  text-overflow: ellipsis;
  flex: 1;
  min-width: 0;
}
.knowledge-base-page .tree-actions {
  margin-left: auto;
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 28px;
  opacity: 0;
  pointer-events: none;
}
.knowledge-base-page .tree-row:hover .tree-actions,
.knowledge-base-page .tree-row.menu-open .tree-actions {
  opacity: 1;
  pointer-events: auto;
}
.knowledge-base-page .tree-more {
  width: 24px;
  height: 24px;
  padding: 0;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #6b7280;
  letter-spacing: 1px;
  line-height: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.knowledge-base-page .tree-more:hover { background: #e9edf3; color: #111827; }
.knowledge-base-page .tree-menu {
  position: absolute;
  right: 10px;
  top: 32px;
  width: 136px;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 10px 28px rgba(15, 23, 42, .14);
  z-index: 30;
}
.knowledge-base-page .tree-menu button {
  width: 100%;
  height: 32px;
  padding: 0 10px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  text-align: left;
  color: #303846;
  display: flex;
  align-items: center;
  gap: 8px;
}
.knowledge-base-page .tree-menu button:hover { background: #f5f6f8; }
.knowledge-base-page .twisty {
  width: 16px;
  height: 16px;
  color: #737b88;
  text-align: center;
  flex: 0 0 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 16px;
  transform: translateY(1px);
  font-size: 11px;
}
.knowledge-base-page .tree-symbol {
  width: 16px;
  height: 16px;
  flex: 0 0 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
}
.knowledge-base-page .tree-row.folder .folder-symbol { color: #8a6a18; }
.knowledge-base-page .tree-row.doc .doc-symbol { color: #3278ef; }
.knowledge-base-page .children { display: none; }
.knowledge-base-page .tree-node.expanded > .children { display: block; }
.knowledge-base-page .create-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 38px;
  padding-right: 10px;
  margin: 2px 0 4px;
}
.knowledge-base-page .create-row .create-input { flex: 1; min-width: 0; }
.knowledge-base-page .create-row .el-input__inner {
  height: 30px;
  line-height: 30px;
  border: 1px solid #d8dde6;
  border-radius: 7px;
  padding: 0 8px;
}
.knowledge-base-page .create-ok,
.knowledge-base-page .create-cancel {
  width: 28px;
  height: 28px;
  padding: 0;
  border: 0;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #4b5563;
  background: #f6f7f9;
  flex: 0 0 28px;
}
.knowledge-base-page .create-ok { color: #0f9f5f; }
.knowledge-base-page .create-ok:hover,
.knowledge-base-page .create-cancel:hover { background: #e9edf3; }

.knowledge-base-page .read-view h1,
.knowledge-base-page .wysiwyg-editor h1 { font-size: 40px; line-height: 1.22; margin: 0 0 22px; letter-spacing: -.02em; }
.knowledge-base-page .read-view h2,
.knowledge-base-page .wysiwyg-editor h2 { font-size: 28px; line-height: 1.35; margin: 36px 0 18px; }
.knowledge-base-page .read-view h3,
.knowledge-base-page .wysiwyg-editor h3 { font-size: 22px; line-height: 1.4; margin: 30px 0 14px; }
.knowledge-base-page .read-view h4,
.knowledge-base-page .wysiwyg-editor h4 { font-size: 18px; line-height: 1.45; margin: 24px 0 12px; }
.knowledge-base-page .read-view p,
.knowledge-base-page .read-view li,
.knowledge-base-page .wysiwyg-editor p,
.knowledge-base-page .wysiwyg-editor li { font-size: 16px; line-height: 1.9; color: #252b35; }
.knowledge-base-page .read-view p,
.knowledge-base-page .wysiwyg-editor p { margin: 8px 0 12px; }
.knowledge-base-page .read-view a,
.knowledge-base-page .wysiwyg-editor a { color: var(--blue); text-decoration: none; }
.knowledge-base-page .read-view a:hover,
.knowledge-base-page .wysiwyg-editor a:hover { text-decoration: underline; }
.knowledge-base-page .read-view ul,
.knowledge-base-page .read-view ol,
.knowledge-base-page .wysiwyg-editor ul,
.knowledge-base-page .wysiwyg-editor ol { padding-left: 1.5em; }
.knowledge-base-page .read-view blockquote,
.knowledge-base-page .wysiwyg-editor blockquote {
  margin: 18px 0;
  padding: 8px 16px;
  border-left: 4px solid #d8dee7;
  background: #fafafa;
  color: #5d6675;
  border-radius: 6px;
}
.knowledge-base-page .read-view code,
.knowledge-base-page .wysiwyg-editor code {
  padding: 2px 5px;
  border-radius: 5px;
  background: #f2f4f7;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace;
  font-size: .92em;
}
.knowledge-base-page .read-view pre,
.knowledge-base-page .wysiwyg-editor pre {
  margin: 18px 0;
  padding: 14px 18px;
  border-radius: 10px;
  background: #f6f8fb;
  color: #334155;
  border: 1px solid #e6eaf0;
  box-shadow: inset 4px 0 0 #dce3ec;
  overflow: auto;
  text-align: left;
}
.knowledge-base-page .read-view pre code,
.knowledge-base-page .wysiwyg-editor pre code {
  padding: 0;
  background: transparent;
  color: inherit;
  display: block;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  tab-size: 2;
  font-size: 14px;
  line-height: 1.75;
  text-align: left;
}
.knowledge-base-page .read-view table,
.knowledge-base-page .wysiwyg-editor table { width: 100%; border-collapse: collapse; margin: 18px 0; font-size: 15px; }
.knowledge-base-page .read-view th,
.knowledge-base-page .read-view td,
.knowledge-base-page .wysiwyg-editor th,
.knowledge-base-page .wysiwyg-editor td { border: 1px solid var(--line-2); padding: 10px 12px; vertical-align: top; }
.knowledge-base-page .read-view th,
.knowledge-base-page .wysiwyg-editor th { background: #fafafa; font-weight: 700; }
.knowledge-base-page .read-view hr,
.knowledge-base-page .wysiwyg-editor hr { border: 0; border-top: 1px solid var(--line); margin: 28px 0; }
.compact-message { min-width: auto !important; padding: 10px 20px !important; }
</style>
