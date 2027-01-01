<template>
  <div class="custom-editor">
    <div ref="tools" class="editor-tools">
      <div class="editor-bar" aria-label="编辑工具栏">
        <button title="撤销" @click="execEditorCommand('undo')">↶</button>
        <button title="重做" @click="execEditorCommand('redo')">↷</button>
        <span class="sep"></span>
        <el-select v-model="editorFormat" class="format-select" size="mini" title="标题格式" @change="setBlockFormat">
          <el-option label="正文" value="p" />
          <el-option label="H1 标题" value="h1" />
          <el-option label="H2 标题" value="h2" />
          <el-option label="H3 标题" value="h3" />
        </el-select>
        <button title="加粗" @click="execEditorCommand('bold')">B</button>
        <button title="斜体" @click="execEditorCommand('italic')"><i>I</i></button>
        <button title="删除线" @click="execEditorCommand('strikeThrough')">S</button>
        <button title="下划线" @click="execEditorCommand('underline')">U</button>
        <span class="sep"></span>
        <button title="无序列表" @click="execEditorCommand('insertUnorderedList')">•≡</button>
        <button title="有序列表" @click="execEditorCommand('insertOrderedList')">1≡</button>
        <button title="引用" @click="setBlockFormat('blockquote')">❝</button>
        <button title="分割线" @click="execEditorCommand('insertHorizontalRule')">—</button>
        <span class="sep"></span>
        <button title="插入图片" :disabled="uploading" @click="openImagePicker">🖼</button>
        <input
          ref="imageInput"
          type="file"
          accept="image/*"
          style="display:none"
          @change="handleImageFileSelected"
        />
        <button class="attachment-picker-button" title="插入附件" :disabled="uploading" @click="openAttachmentPicker">
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path d="M8.5 12.5 14.8 6.2a3 3 0 0 1 4.2 4.2l-8.1 8.1a5 5 0 0 1-7.1-7.1l8-8"></path>
          </svg>
        </button>
        <input
          ref="attachmentInput"
          type="file"
          style="display:none"
          @change="handleAttachmentFileSelected"
        />
        <template v-if="selectedImage">
          <span class="sep"></span>
          <span class="image-tool-label">图片</span>
          <button
            v-for="item in imageAlignOptions"
            :key="item.value"
            :class="{ active: imageAlignment === item.value }"
            :title="item.title"
            @click="setImageAlignment(item.value)"
          >{{ item.label }}</button>
          <input
            v-model.number="imageWidth"
            class="image-width-range"
            type="range"
            min="10"
            max="100"
            step="1"
            title="图片宽度"
            @input="applyImageWidth"
          />
          <span class="image-width-value">{{ imageWidth }}%</span>
          <button title="恢复图片原始尺寸" @click="resetImageSize">原始</button>
          <button class="image-delete-button" title="删除图片" @click="removeSelectedImage">删除</button>
        </template>
      </div>
      <transition name="markdown-paste-tip">
        <div
          v-if="markdownPasteVisible"
          class="markdown-paste-confirm"
          role="status"
        >
          <span class="markdown-paste-badge">MD</span>
          <span class="markdown-paste-message">
            {{ convertingMarkdown
              ? `正在上传图片 ${markdownImageUploadCurrent}/${markdownImageUploadTotal}`
              : '检测到 Markdown 格式' }}
          </span>
          <button
            type="button"
            class="markdown-paste-plain"
            :disabled="convertingMarkdown"
            @click="keepMarkdownAsText"
          >保留文本</button>
          <button
            type="button"
            class="markdown-paste-convert"
            :disabled="convertingMarkdown"
            @click="convertPastedMarkdown"
          >{{ convertingMarkdown ? '转换中...' : '转换 Markdown' }}</button>
        </div>
      </transition>
    </div>

    <slot name="document-title"></slot>

    <article
      ref="editor"
      class="wysiwyg-editor"
      contenteditable="true"
      @keydown="convertMarkdownShortcut"
      @paste="handleEditorPaste"
      @drop="handleEditorDrop"
      @dragover.prevent
      @input="handleEditorInput"
      @click="handleEditorClick"
      @pointerdown="handleEditorPointerDown"
    ></article>
  </div>
</template>

<script>
const ATTACHMENT_CATEGORY_CONFIG = [
  {
    type: 'word', label: 'W', extensions: ['doc', 'docx', 'odt', 'rtf', 'wps', 'pages'],
    mimeTypes: ['application/msword', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document', 'application/vnd.oasis.opendocument.text', 'application/rtf', 'text/rtf']
  },
  { type: 'pdf', label: 'PDF', extensions: ['pdf'], mimeTypes: ['application/pdf'] },
  {
    type: 'sheet', label: 'X', extensions: ['xls', 'xlsx', 'xlsm', 'csv', 'ods', 'et', 'numbers'],
    mimeTypes: ['application/vnd.ms-excel', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', 'application/vnd.ms-excel.sheet.macroenabled.12', 'text/csv', 'application/vnd.oasis.opendocument.spreadsheet']
  },
  {
    type: 'ppt', label: 'P', extensions: ['ppt', 'pptx', 'odp', 'dps', 'key'],
    mimeTypes: ['application/vnd.ms-powerpoint', 'application/vnd.openxmlformats-officedocument.presentationml.presentation', 'application/vnd.oasis.opendocument.presentation']
  },
  { type: 'md', label: 'MD', extensions: ['md', 'markdown'], mimeTypes: ['text/markdown', 'text/x-markdown'] },
  { type: 'text', label: 'TXT', extensions: ['txt', 'log'], mimeTypes: ['text/plain'] },
  {
    type: 'data', label: '{}', extensions: ['json', 'jsonl', 'xml', 'yaml', 'yml', 'toml', 'ini', 'properties', 'sql'],
    mimeTypes: ['application/json', 'application/ld+json', 'application/xml', 'text/xml', 'application/yaml', 'text/yaml']
  },
  { type: 'code', label: '</>', extensions: ['java', 'py', 'go', 'rs', 'c', 'cpp', 'h', 'hpp'], mimeTypes: [] },
  {
    type: 'archive', label: 'ZIP', extensions: ['zip', 'rar', '7z', 'tar', 'gz', 'tgz', 'bz2', 'xz'],
    mimeTypes: ['application/zip', 'application/x-rar-compressed', 'application/x-7z-compressed', 'application/x-tar', 'application/gzip', 'application/x-bzip2', 'application/x-xz']
  },
  { type: 'ebook', label: 'E', extensions: ['epub', 'mobi', 'azw3'], mimeTypes: ['application/epub+zip', 'application/x-mobipocket-ebook'] },
  { type: 'audio', label: 'A', extensions: ['mp3', 'wav', 'm4a', 'aac', 'flac', 'ogg', 'opus'], mimePrefixes: ['audio/'] },
  { type: 'video', label: 'V', extensions: ['mp4', 'mov', 'avi', 'mkv', 'webm', 'm4v'], mimePrefixes: ['video/'] },
  { type: 'design', label: 'D', extensions: ['psd', 'ai', 'eps', 'sketch', 'xd'], mimeTypes: [] },
  { type: 'diagram', label: 'M', extensions: ['vsd', 'vsdx', 'drawio', 'xmind', 'mind'], mimeTypes: [] },
  { type: 'cad', label: 'C', extensions: ['dwg', 'dxf', 'dws'], mimeTypes: ['application/acad', 'application/dxf'] },
  { type: 'other', label: 'FILE', extensions: [], mimeTypes: [] }
]
const IMAGE_EXTENSIONS = ['png', 'jpg', 'jpeg', 'jfif', 'gif', 'webp', 'bmp', 'svg', 'avif', 'heic', 'heif', 'tif', 'tiff', 'ico']
// 初版允许全部附件类型；后续如需限制，直接向以下名单追加扩展名或 MIME。
const BLOCKED_ATTACHMENT_EXTENSIONS = []
const BLOCKED_ATTACHMENT_MIME_TYPES = []

export default {
  name: 'KnowledgeCustomEditor',
  props: {
    initialHtml: { type: String, default: '' },
    renderMarkdown: { type: Function, required: true },
    uploadImage: { type: Function, default: null },
    uploadRemoteImage: { type: Function, default: null }
  },
  data () {
    return {
      editorFormat: 'p',
      markdownPasteVisible: false,
      pendingMarkdownPasteNode: null,
      pendingMarkdownPasteText: '',
      convertingMarkdown: false,
      markdownImageUploadCurrent: 0,
      markdownImageUploadTotal: 0,
      uploading: false,
      activeUploadCount: 0,
      selectedImage: null,
      selectedAttachment: null,
      imageWidth: 100,
      imageAlignment: 'center',
      imageResizeState: null,
      imageAlignOptions: [
        { value: 'left', label: '左', title: '左对齐' },
        { value: 'center', label: '中', title: '居中对齐' },
        { value: 'right', label: '右', title: '右对齐' }
      ]
    }
  },
  mounted () {
    this.$refs.editor.innerHTML = this.initialHtml
    this.ensureAttachmentDownloadActions(this.$refs.editor)
    this.$emit('ready', this.$refs.editor, this.$refs.tools)
  },
  beforeDestroy () {
    this.clearMarkdownPasteState()
    this.stopImageResize()
    this.clearImageSelection()
    this.clearAttachmentSelection()
  },
  methods: {
    getEditorElement () {
      return this.$refs.editor || null
    },
    getMarkdown () {
      if (this.markdownPasteVisible) this.keepMarkdownAsText()
      return this.htmlToMarkdown(this.$refs.editor)
    },
    getHtml () {
      if (this.markdownPasteVisible) this.keepMarkdownAsText()
      return this.serializeEditorHtml()
    },
    getDraftHtml () {
      return this.serializeEditorHtml()
    },
    serializeEditorHtml () {
      const editor = this.$refs.editor
      if (!editor) return ''
      const clone = editor.cloneNode(true)
      clone.querySelectorAll('.image-resize-handle').forEach(node => node.remove())
      clone.querySelectorAll('.image-keyboard-caret').forEach(node => node.remove())
      clone.querySelectorAll('.attachment-keyboard-caret').forEach(node => node.remove())
      clone.querySelectorAll('.attachment-upload-placeholder').forEach(node => node.remove())
      clone.querySelectorAll('.has-attachment-keyboard-caret').forEach(node => node.classList.remove('has-attachment-keyboard-caret'))
      clone.querySelectorAll('.knowledge-image-selected').forEach(node => node.classList.remove('knowledge-image-selected'))
      clone.querySelectorAll('.knowledge-attachment-block.is-active').forEach(node => node.classList.remove('is-active'))
      clone.querySelectorAll('.knowledge-image-block, .knowledge-image-resize-box').forEach(node => {
        node.removeAttribute('contenteditable')
      })
      clone.querySelectorAll('.knowledge-attachment-block, .knowledge-attachment-link, .knowledge-attachment-download').forEach(node => {
        node.removeAttribute('contenteditable')
      })
      clone.querySelectorAll('img').forEach(node => node.removeAttribute('draggable'))
      return clone.innerHTML
    },
    handleEditorInput () {
      const editor = this.$refs.editor
      this.clearKeyboardImageCaret()
      this.clearKeyboardAttachmentCaret()
      this.cleanupEmptyMarkdownPaste(editor)
      this.normalizeEmptyEditor(editor)
      this.$emit('change', this.htmlToMarkdown(editor), editor)
    },
    cleanupEmptyMarkdownPaste (editor) {
      const pendingNode = this.pendingMarkdownPasteNode
      if (!this.markdownPasteVisible || !pendingNode) return
      if (!pendingNode.isConnected || !pendingNode.textContent.trim()) {
        if (pendingNode.isConnected) pendingNode.remove()
        this.clearMarkdownPasteState()
      }
    },
    normalizeEmptyEditor (editor) {
      if (!editor || editor.textContent.trim()) return
      const meaningfulElement = editor.querySelector('img,video,audio,iframe,table,hr,ul,ol,.knowledge-attachment-block')
      if (meaningfulElement || this.markdownPasteVisible) return
      if (editor.childNodes.length) {
        editor.innerHTML = ''
        this.placeCaretAtStart(editor)
      }
    },
    handleEditorDrop (event) {
      const files = event.dataTransfer && event.dataTransfer.files
      if (!files || !files.length) return
      const attachments = Array.from(files).filter(file => this.isSupportedAttachment(file))
      if (attachments.length) {
        event.preventDefault()
        this.uploadAttachments(attachments)
        return
      }
      for (let i = 0; i < files.length; i++) {
        if (files[i].type && files[i].type.startsWith('image/')) {
          event.preventDefault()
          this.doUploadAndInsertImage(files[i])
          return
        }
      }
    },
    getCurrentBlock () {
      const editor = this.$refs.editor
      const selection = window.getSelection()
      if (!selection || !selection.anchorNode || !editor) return null
      let node = selection.anchorNode.nodeType === 3 ? selection.anchorNode.parentNode : selection.anchorNode
      while (node && node !== editor) {
        if (/^(P|DIV|H1|H2|H3|H4|LI|BLOCKQUOTE)$/.test(node.nodeName)) return node
        node = node.parentNode
      }
      return null
    },
    placeCaretAtStart (el) {
      const range = document.createRange()
      range.selectNodeContents(el)
      range.collapse(true)
      const selection = window.getSelection()
      selection.removeAllRanges()
      selection.addRange(range)
    },
    replaceBlockTag (block, tagName) {
      const next = document.createElement(tagName)
      next.innerHTML = '<br>'
      block.replaceWith(next)
      this.placeCaretAtStart(next)
      this.handleEditorInput()
    },
    replaceBlockWithHorizontalRule (block) {
      const horizontalRule = document.createElement('hr')
      const nextParagraph = document.createElement('p')
      nextParagraph.innerHTML = '<br>'
      block.replaceWith(horizontalRule, nextParagraph)
      this.placeCaretAtStart(nextParagraph)
      this.handleEditorInput()
    },
    convertMarkdownShortcut (event) {
      if (this.selectedAttachment && (event.key === 'Backspace' || event.key === 'Delete')) {
        event.preventDefault()
        this.removeSelectedAttachment()
        return
      }
      if (event.key === 'Backspace' && this.handleBackspaceNearAttachment()) {
        event.preventDefault()
        return
      }
      if (this.selectedImage && (event.key === 'ArrowLeft' || event.key === 'ArrowRight')) {
        event.preventDefault()
        this.moveCaretFromSelectedImage(event.key === 'ArrowLeft' ? 'before' : 'after')
        return
      }
      if (this.selectedImage && (event.key === 'Backspace' || event.key === 'Delete')) {
        event.preventDefault()
        this.removeSelectedImage()
        return
      }
      if (event.key === 'Enter' && !event.shiftKey && !event.ctrlKey && !event.metaKey && !event.altKey) {
        const block = this.getCurrentBlock()
        if (block && block.textContent.trim() === '---') {
          event.preventDefault()
          this.replaceBlockWithHorizontalRule(block)
        }
        return
      }
      if (event.key !== ' ') return
      const block = this.getCurrentBlock()
      if (!block) return
      const text = block.textContent.trim()
      if (/^#{1,4}$/.test(text)) {
        event.preventDefault()
        this.replaceBlockTag(block, 'h' + text.length)
        return
      }
      if (text === '-' || text === '*') {
        event.preventDefault()
        block.innerHTML = ''
        this.placeCaretAtStart(block)
        document.execCommand('insertUnorderedList')
        this.handleEditorInput()
        return
      }
      if (/^\d+\.$/.test(text)) {
        event.preventDefault()
        block.innerHTML = ''
        this.placeCaretAtStart(block)
        document.execCommand('insertOrderedList')
        this.handleEditorInput()
        return
      }
      if (text === '>') {
        event.preventDefault()
        this.replaceBlockTag(block, 'blockquote')
      }
    },
    execEditorCommand (command, value = null) {
      const editor = this.$refs.editor
      if (!editor) return
      editor.focus()
      document.execCommand(command, false, value)
      this.handleEditorInput()
    },
    setBlockFormat (tagName) {
      const editor = this.$refs.editor
      if (!editor) return
      editor.focus()
      document.execCommand('formatBlock', false, tagName === 'p' ? 'p' : tagName)
      this.handleEditorInput()
    },
    looksLikeMarkdown (text) {
      const value = String(text || '').trim()
      if (!value || value.length < 3) return false
      if (/^```[\s\S]*```$/m.test(value)) return true
      if (/^#{1,6}\s+\S+/m.test(value)) return true
      if (/^\s*\|?.+\|.+\r?\n\s*\|?\s*:?-{3,}/m.test(value)) return true
      return [
        /^\s*(?:[-*+]\s+|\d+\.\s+)\S+/m,
        /^\s*>\s+\S+/m,
        /\[[^\]\r\n]+\]\([^) \r\n]+\)/,
        /(?:\*\*|__)\S[\s\S]*?(?:\*\*|__)/,
        /`[^`\r\n]+`/,
        /^---+$/m
      ].some(pattern => pattern.test(value))
    },
    handleEditorPaste (event) {
      const editor = this.$refs.editor
      const clipboard = event.clipboardData || window.clipboardData

      if (clipboard) {
        const items = clipboard.items || clipboard.files
        if (items) {
          for (let i = 0; i < items.length; i++) {
            const item = items[i]
            if (item.type && item.type.startsWith('image/')) {
              const file = item.getAsFile ? item.getAsFile() : item
              if (file) {
                event.preventDefault()
                this.doUploadAndInsertImage(file)
                return
              }
            }
          }
          const attachments = Array.from(items)
            .map(item => item.getAsFile ? item.getAsFile() : item)
            .filter(file => file && this.isSupportedAttachment(file))
          if (attachments.length) {
            event.preventDefault()
            this.uploadAttachments(attachments)
            return
          }
        }
      }

      if (!editor || !clipboard) return
      const markdown = clipboard.getData('text/markdown') || clipboard.getData('text/x-markdown')
      const text = (markdown || clipboard.getData('text/plain') || '').replace(/\r\n?/g, '\n')
      if (!text.trim() || (!markdown && !this.looksLikeMarkdown(text))) return

      event.preventDefault()
      if (this.markdownPasteVisible) this.keepMarkdownAsText()

      const selection = window.getSelection()
      const range = selection && selection.rangeCount ? selection.getRangeAt(0) : document.createRange()
      if (!selection || !editor.contains(range.commonAncestorContainer)) {
        range.selectNodeContents(editor)
        range.collapse(false)
      }
      range.deleteContents()

      const pendingNode = document.createElement('span')
      pendingNode.className = 'markdown-paste-pending'
      pendingNode.textContent = text
      range.insertNode(pendingNode)
      range.setStartAfter(pendingNode)
      range.collapse(true)
      if (selection) {
        selection.removeAllRanges()
        selection.addRange(range)
      }

      this.pendingMarkdownPasteNode = pendingNode
      this.pendingMarkdownPasteText = text
      this.markdownPasteVisible = true
      this.handleEditorInput()
    },
    async convertPastedMarkdown () {
      const node = this.pendingMarkdownPasteNode
      const editor = this.$refs.editor
      if (this.convertingMarkdown) return
      if (!node || !editor || !editor.contains(node) || !node.textContent.trim()) {
        if (node && node.isConnected) node.remove()
        this.clearMarkdownPasteState()
        this.normalizeEmptyEditor(editor)
        return
      }

      this.convertingMarkdown = true
      this.markdownImageUploadCurrent = 0
      this.markdownImageUploadTotal = 0
      try {
        const template = document.createElement('template')
        template.innerHTML = this.renderMarkdown(this.pendingMarkdownPasteText)
        await this.uploadConvertedRemoteImages(template.content)
        const fragment = template.content.cloneNode(true)
        const lastNode = fragment.lastChild
        node.replaceWith(fragment)
        this.clearMarkdownPasteState()
        editor.focus()
        if (lastNode && lastNode.isConnected) {
          const range = document.createRange()
          const selection = window.getSelection()
          range.setStartAfter(lastNode)
          range.collapse(true)
          selection.removeAllRanges()
          selection.addRange(range)
        }
        this.handleEditorInput()
        this.$emit('converted', this.htmlToMarkdown(editor))
      } catch (error) {
        console.error('Markdown图片转存失败:', error)
        this.$message && this.$message.error(error.message || 'Markdown 图片上传失败，请重试')
      } finally {
        this.convertingMarkdown = false
        this.markdownImageUploadCurrent = 0
        this.markdownImageUploadTotal = 0
      }
    },
    async uploadConvertedRemoteImages (root) {
      if (!root || !this.uploadRemoteImage) return
      const images = Array.from(root.querySelectorAll('img')).filter(image => {
        const source = (image.getAttribute('src') || '').trim()
        return /^https?:\/\//i.test(source)
      })
      if (!images.length) return

      const uploadedUrlBySource = new Map()
      const uniqueSources = Array.from(new Set(images.map(image => image.getAttribute('src').trim())))
      this.markdownImageUploadTotal = uniqueSources.length
      for (let index = 0; index < uniqueSources.length; index++) {
        const source = uniqueSources[index]
        const result = await this.uploadRemoteImage(source)
        const uploadedUrl = (result && result.visitUrl) || (result && result.url) || ''
        if (!uploadedUrl) throw new Error(`第 ${index + 1} 张图片上传返回地址为空`)
        uploadedUrlBySource.set(source, uploadedUrl)
        this.markdownImageUploadCurrent = index + 1
      }
      images.forEach(image => {
        const source = image.getAttribute('src').trim()
        const uploadedUrl = uploadedUrlBySource.get(source)
        if (uploadedUrl) image.setAttribute('src', uploadedUrl)
      })
    },
    keepMarkdownAsText () {
      const node = this.pendingMarkdownPasteNode
      if (node && node.isConnected) node.className = 'markdown-paste-raw'
      this.clearMarkdownPasteState()
      this.handleEditorInput()
    },
    clearMarkdownPasteState () {
      this.markdownPasteVisible = false
      this.pendingMarkdownPasteNode = null
      this.pendingMarkdownPasteText = ''
    },
    inlineMd (node) {
      if (node.nodeType === Node.TEXT_NODE) return node.textContent.replace(/\s+/g, ' ')
      if (node.nodeType !== Node.ELEMENT_NODE) return ''
      if (node.classList.contains('image-keyboard-caret')) return ''
      if (node.classList.contains('attachment-upload-placeholder')) return ''
      if (node.classList.contains('knowledge-attachment-download')) return ''
      const tag = node.tagName.toLowerCase()
      if (tag === 'img') return this.imageMd(node)
      if (tag === 'a' && node.classList.contains('knowledge-attachment-link')) {
        return this.attachmentMd(node)
      }
      const content = Array.from(node.childNodes).map(this.inlineMd).join('')
      if (tag === 'strong' || tag === 'b') return `**${content}**`
      if (tag === 'em' || tag === 'i') return `*${content}*`
      if (tag === 's' || tag === 'strike') return `~~${content}~~`
      if (tag === 'u') return content
      if (tag === 'code') return `\`${content}\``
      if (tag === 'a') return `[${content}](${node.getAttribute('href') || ''})`
      if (tag === 'br') return '  \n'
      return content
    },
    imageMd (node) {
      const src = node.getAttribute('src') || ''
      if (!src) return ''
      const alt = (node.getAttribute('alt') || '')
        .replace(/\\/g, '\\\\')
        .replace(/\[/g, '\\[')
        .replace(/\]/g, '\\]')
      return `![${alt}](${src.replace(/ /g, '%20')})`
    },
    attachmentMd (node) {
      const href = node.getAttribute('href') || ''
      if (!href) return ''
      const name = (node.dataset.fileName || node.textContent || '附件')
        .trim()
        .replace(/\\/g, '\\\\')
        .replace(/\[/g, '\\[')
        .replace(/\]/g, '\\]')
      return `[${name}](${href.replace(/ /g, '%20')})`
    },
    blockMd (node, depth = 0) {
      if (node.nodeType === Node.TEXT_NODE) return node.textContent.trim() ? node.textContent.trim() + '\n\n' : ''
      if (node.nodeType !== Node.ELEMENT_NODE) return ''
      const tag = node.tagName.toLowerCase()
      if (node.classList && node.classList.contains('knowledge-image-block')) {
        return `${this.inlineMd(node).trim()}\n\n`
      }
      if (node.classList && node.classList.contains('knowledge-attachment-block')) {
        return `${this.inlineMd(node).trim()}\n\n`
      }
      if (node.classList && node.classList.contains('attachment-upload-placeholder')) return ''
      if (/h[1-6]/.test(tag)) return `${'#'.repeat(Number(tag[1]))} ${this.inlineMd(node).trim()}\n\n`
      if (tag === 'p' || tag === 'div') return `${this.inlineMd(node).trim()}\n\n`
      if (tag === 'blockquote') {
        const text = Array.from(node.childNodes).map(child => this.blockMd(child, depth)).join('').trim()
        return text.split('\n').map(line => line ? `> ${line}` : '>').join('\n') + '\n\n'
      }
      if (tag === 'ul' || tag === 'ol') {
        return Array.from(node.children).filter(li => li.tagName && li.tagName.toLowerCase() === 'li').map((li, index) => {
          const marker = tag === 'ol' ? `${index + 1}. ` : '- '
          return `${'  '.repeat(depth)}${marker}${this.inlineMd(li).trim()}`
        }).join('\n') + '\n\n'
      }
      if (tag === 'pre') return `\`\`\`\n${node.textContent.replace(/\n+$/, '')}\n\`\`\`\n\n`
      if (tag === 'hr') return '---\n\n'
      if (tag === 'img') return `${this.imageMd(node)}\n\n`
      if (tag === 'table') {
        const rows = Array.from(node.querySelectorAll('tr')).map(tr => Array.from(tr.children).map(td => this.inlineMd(td).trim().replace(/\|/g, '\\|')))
        if (!rows.length) return ''
        const header = `| ${rows[0].join(' | ')} |`
        const sep = `| ${rows[0].map(() => '---').join(' | ')} |`
        const body = rows.slice(1).map(row => `| ${row.join(' | ')} |`).join('\n')
        return [header, sep, body].filter(Boolean).join('\n') + '\n\n'
      }
      return Array.from(node.childNodes).map(child => this.blockMd(child, depth)).join('')
    },
    htmlToMarkdown (root) {
      if (!root) return ''
      const markdown = Array.from(root.childNodes)
        .map(node => this.blockMd(node))
        .join('')
        .replace(/\n{3,}/g, '\n\n')
        .trim()
      return markdown ? `${markdown}\n` : ''
    },
    openImagePicker () {
      const input = this.$refs.imageInput
      if (input) input.click()
    },
    async handleImageFileSelected (event) {
      const file = event.target && event.target.files && event.target.files[0]
      if (!file) return
      await this.doUploadAndInsertImage(file)
      if (this.$refs.imageInput) this.$refs.imageInput.value = ''
    },
    openAttachmentPicker () {
      const input = this.$refs.attachmentInput
      if (input) input.click()
    },
    async handleAttachmentFileSelected (event) {
      const files = Array.from((event.target && event.target.files) || [])
      if (files.length) await this.uploadAttachments(files)
      if (this.$refs.attachmentInput) this.$refs.attachmentInput.value = ''
    },
    getFileExtension (file) {
      const name = String((file && file.name) || '')
      const index = name.lastIndexOf('.')
      return index >= 0 ? name.slice(index + 1).toLowerCase() : ''
    },
    isSupportedAttachment (file) {
      if (!file) return false
      const extension = this.getFileExtension(file)
      const mimeType = String(file.type || '').toLowerCase()
      const isImage = mimeType.startsWith('image/') || IMAGE_EXTENSIONS.includes(extension)
      const isBlocked = BLOCKED_ATTACHMENT_EXTENSIONS.includes(extension) || BLOCKED_ATTACHMENT_MIME_TYPES.includes(mimeType)
      return !isImage && !isBlocked
    },
    resolveAttachmentType (file) {
      const extension = this.getFileExtension(file)
      const mimeType = String(file.type || '').toLowerCase()
      const category = ATTACHMENT_CATEGORY_CONFIG.find(item => {
        return item.extensions.includes(extension) ||
          (item.mimeTypes || []).includes(mimeType) ||
          (item.mimePrefixes || []).some(prefix => mimeType.startsWith(prefix))
      })
      return category ? category.type : 'other'
    },
    formatFileSize (size) {
      const bytes = Number(size) || 0
      if (bytes < 1024) return `${bytes} B`
      if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
      return `${(bytes / 1024 / 1024).toFixed(1)} MB`
    },
    createAttachmentIcon (type) {
      const namespace = 'http://www.w3.org/2000/svg'
      const svg = document.createElementNS(namespace, 'svg')
      svg.setAttribute('viewBox', '0 0 24 24')
      svg.setAttribute('aria-hidden', 'true')
      svg.classList.add('attachment-file-icon', `is-${type}`)
      const page = document.createElementNS(namespace, 'path')
      page.setAttribute('d', 'M6 2.75h8l4 4V21.25H6z')
      page.setAttribute('class', 'attachment-icon-page')
      const fold = document.createElementNS(namespace, 'path')
      fold.setAttribute('d', 'M14 2.75v4h4')
      fold.setAttribute('class', 'attachment-icon-fold')
      const label = document.createElementNS(namespace, 'text')
      label.setAttribute('x', '12')
      label.setAttribute('y', '16.5')
      label.setAttribute('text-anchor', 'middle')
      label.setAttribute('class', 'attachment-icon-label')
      const category = ATTACHMENT_CATEGORY_CONFIG.find(item => item.type === type)
      label.textContent = category ? category.label : 'FILE'
      svg.append(page, fold, label)
      return svg
    },
    createAttachmentPlaceholder (file) {
      const placeholder = document.createElement('span')
      placeholder.className = 'attachment-upload-placeholder'
      placeholder.contentEditable = 'false'

      const row = document.createElement('span')
      row.className = 'attachment-upload-row'
      const statusIcon = document.createElementNS('http://www.w3.org/2000/svg', 'svg')
      statusIcon.setAttribute('viewBox', '0 0 16 16')
      statusIcon.setAttribute('aria-hidden', 'true')
      statusIcon.innerHTML = '<path d="m4.5 6 3.5 3.5L11.5 6"></path>'
      const text = document.createElement('span')
      text.className = 'attachment-upload-text'
      text.textContent = `0.00% ${file.name}（${this.formatFileSize(file.size)}）`
      row.append(statusIcon, text)

      const track = document.createElement('span')
      track.className = 'attachment-progress-track'
      const bar = document.createElement('span')
      bar.className = 'attachment-progress-bar'
      track.appendChild(bar)
      placeholder.append(row, track)
      return { placeholder, text, bar }
    },
    insertNodeAtSelection (node) {
      const editor = this.$refs.editor
      if (!editor) return
      editor.focus()
      const selection = window.getSelection()
      const range = selection && selection.rangeCount ? selection.getRangeAt(0) : null
      if (range && editor.contains(range.commonAncestorContainer)) {
        const rangeElement = range.commonAncestorContainer.nodeType === Node.ELEMENT_NODE
          ? range.commonAncestorContainer
          : range.commonAncestorContainer.parentElement
        const attachmentBlock = rangeElement && rangeElement.closest('.knowledge-attachment-block')
        if (attachmentBlock && editor.contains(attachmentBlock)) {
          const referenceNode = this.getAttachmentBlockContainer(attachmentBlock)
          referenceNode.after(node)
        } else {
          range.deleteContents()
          range.insertNode(node)
        }
      } else {
        editor.appendChild(node)
      }
      const afterRange = document.createRange()
      afterRange.setStartAfter(node)
      afterRange.collapse(true)
      if (selection) {
        selection.removeAllRanges()
        selection.addRange(afterRange)
      }
    },
    getAttachmentBlockContainer (block) {
      const editor = this.$refs.editor
      let referenceNode = block
      let parent = block && block.parentElement
      while (parent && parent !== editor) {
        if (/^(P|DIV|H1|H2|H3|H4|LI|BLOCKQUOTE)$/.test(parent.nodeName)) {
          referenceNode = parent
          break
        }
        parent = parent.parentElement
      }
      return referenceNode
    },
    createAttachmentBlock (file, result) {
      const url = (result && result.visitUrl) || (result && result.url) || ''
      const fileName = (result && result.originFileName) || file.name || '附件'
      const fileSize = (result && result.fileSize) != null ? result.fileSize : file.size
      const type = this.resolveAttachmentType(file)
      const block = document.createElement('span')
      block.className = 'knowledge-attachment-block'
      block.contentEditable = 'false'

      const link = document.createElement('a')
      link.className = 'knowledge-attachment-link'
      link.href = url
      link.target = '_blank'
      link.rel = 'noopener noreferrer'
      link.contentEditable = 'false'
      link.dataset.fileName = fileName
      link.dataset.fileType = type
      link.dataset.fileSize = String(fileSize || 0)
      link.appendChild(this.createAttachmentIcon(type))

      const name = document.createElement('span')
      name.className = 'attachment-file-name'
      name.textContent = fileName
      const meta = document.createElement('span')
      meta.className = 'attachment-file-meta'
      meta.textContent = `（${this.formatFileSize(fileSize)}）`
      link.append(name, meta)
      block.append(link, this.createAttachmentDownloadAction())
      return block
    },
    createAttachmentDownloadAction () {
      const button = document.createElement('button')
      button.type = 'button'
      button.className = 'knowledge-attachment-download'
      button.contentEditable = 'false'
      button.title = '下载'
      button.setAttribute('aria-label', '下载附件')
      button.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12"></path><path d="m7.5 10.5 4.5 4.5 4.5-4.5"></path><path d="M5 20h14"></path></svg><span>下载</span>'
      return button
    },
    ensureAttachmentDownloadActions (root) {
      if (!root) return
      root.querySelectorAll('.knowledge-attachment-block').forEach(block => {
        this.ensureAttachmentEditableLine(block)
        block.contentEditable = 'false'
        const link = block.querySelector('.knowledge-attachment-link')
        if (link) link.contentEditable = 'false'
        if (!link) return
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
    ensureAttachmentEditableLine (block) {
      const editor = this.$refs.editor
      if (!editor || !block || !editor.contains(block)) return block
      if (block.parentNode !== editor) return block
      const paragraph = document.createElement('p')
      block.replaceWith(paragraph)
      paragraph.appendChild(block)
      return block
    },
    async uploadAttachments (files) {
      const supportedFiles = files.filter(file => this.isSupportedAttachment(file))
      if (!supportedFiles.length) {
        this.$message && this.$message.warning('暂不支持该文件类型')
        return
      }
      for (const file of supportedFiles) await this.doUploadAndInsertAttachment(file)
    },
    async doUploadAndInsertAttachment (file) {
      if (!this.uploadImage) {
        this.$message && this.$message.warning('附件上传未配置')
        return
      }
      const progress = this.createAttachmentPlaceholder(file)
      this.insertNodeAtSelection(progress.placeholder)
      this.activeUploadCount += 1
      this.uploading = true
      this.handleEditorInput()
      try {
        const result = await this.uploadImage(file, event => {
          const total = Number(event && event.total) || file.size || 0
          const loaded = Number(event && event.loaded) || 0
          const percent = total > 0 ? Math.min(100, loaded / total * 100) : 0
          progress.text.textContent = `${percent.toFixed(2)}% ${file.name}（${this.formatFileSize(file.size)}）`
          progress.bar.style.width = `${percent}%`
        })
        const url = (result && result.visitUrl) || (result && result.url) || ''
        if (!url) throw new Error('上传返回地址为空')
        const attachmentBlock = this.createAttachmentBlock(file, result)
        progress.placeholder.replaceWith(attachmentBlock)
        this.ensureAttachmentEditableLine(attachmentBlock)
        this.handleEditorInput()
        this.clearAttachmentSelection()
        this.placeCaretAfterAttachment(attachmentBlock)
      } catch (error) {
        console.error('附件上传失败:', error)
        if (progress.placeholder.isConnected) progress.placeholder.remove()
        this.handleEditorInput()
        this.$message && this.$message.error(error.message || '附件上传失败')
      } finally {
        this.activeUploadCount = Math.max(0, this.activeUploadCount - 1)
        this.uploading = this.activeUploadCount > 0
      }
    },
    createImageStructure (img) {
      const block = document.createElement('span')
      block.className = 'knowledge-image-block'
      block.dataset.align = 'center'
      block.style.display = 'block'
      block.style.textAlign = 'center'
      // 外层允许放置文字光标；图片本体仍由不可编辑的 resizeBox 管理。
      block.contentEditable = 'true'

      const resizeBox = document.createElement('span')
      resizeBox.className = 'knowledge-image-resize-box'
      resizeBox.style.display = 'inline-block'
      resizeBox.style.position = 'relative'
      resizeBox.style.maxWidth = '100%'
      resizeBox.contentEditable = 'false'

      const originalWidth = img.style.width
      if (originalWidth && originalWidth !== 'auto') {
        resizeBox.style.width = originalWidth
        img.style.width = '100%'
      } else {
        img.style.width = 'auto'
      }
      img.style.maxWidth = '100%'
      img.style.height = 'auto'
      img.style.display = 'block'
      img.draggable = false
      resizeBox.appendChild(img)
      block.appendChild(resizeBox)
      return block
    },
    ensureImageStructure (img) {
      const editor = this.$refs.editor
      if (!img || !editor || !editor.contains(img)) return null
      const currentBlock = img.closest('.knowledge-image-block')
      if (currentBlock && editor.contains(currentBlock)) return currentBlock
      const placeholder = document.createComment('image-position')
      img.replaceWith(placeholder)
      const block = this.createImageStructure(img)
      placeholder.replaceWith(block)
      return block
    },
    handleEditorClick (event) {
      const attachmentBlock = event.target && event.target.closest && event.target.closest('.knowledge-attachment-block')
      const downloadAction = event.target && event.target.closest && event.target.closest('.knowledge-attachment-download')
      if (downloadAction && attachmentBlock) {
        event.preventDefault()
        event.stopPropagation()
        const attachmentLink = attachmentBlock.querySelector('.knowledge-attachment-link')
        if (!attachmentLink) return
        this.$emit('download-attachment', {
          visitUrl: attachmentLink.getAttribute('href') || '',
          fileName: attachmentLink.dataset.fileName || attachmentLink.textContent.trim() || '附件'
        })
        return
      }
      if (attachmentBlock) {
        event.preventDefault()
        this.selectAttachment(attachmentBlock)
        return
      }
      this.clearAttachmentSelection()
      const attachmentAtLine = this.findAttachmentAtLinePoint(event.clientX, event.clientY)
      if (attachmentAtLine) {
        event.preventDefault()
        this.clearImageSelection()
        const rect = attachmentAtLine.getBoundingClientRect()
        this.placeCaretNextToAttachment(attachmentAtLine, event.clientX < rect.left ? 'before' : 'after')
        return
      }
      if (event.target && event.target.tagName === 'IMG') {
        event.preventDefault()
        this.selectImage(event.target)
        return
      }
      if (event.target.closest && event.target.closest('.knowledge-image-resize-box')) return
      this.clearImageSelection()
    },
    selectAttachment (block) {
      const editor = this.$refs.editor
      if (!editor || !block || !editor.contains(block)) return
      this.clearAttachmentSelection()
      this.clearImageSelection()
      block.contentEditable = 'false'
      const link = block.querySelector('.knowledge-attachment-link')
      if (link) link.contentEditable = 'false'
      block.classList.add('is-active')
      this.selectedAttachment = block
      editor.focus()
    },
    handleBackspaceNearAttachment () {
      const editor = this.$refs.editor
      const selection = window.getSelection()
      if (!editor || !selection || !selection.rangeCount || !selection.isCollapsed) return false
      if (this.selectedAttachment && editor.contains(this.selectedAttachment)) return true
      const range = selection.getRangeAt(0)
      if (!editor.contains(range.startContainer)) return false

      const immediateAttachment = this.findAttachmentImmediatelyBeforeRange(range)
      if (immediateAttachment) {
        this.removeAttachmentBlock(immediateAttachment)
        return true
      }

      const currentBlock = this.getCurrentBlock()
      if (!currentBlock || !this.isRangeAtBlockStart(range, currentBlock)) return false
      let previousNode = currentBlock.previousSibling
      while (previousNode && this.isIgnorableCaretSibling(previousNode)) previousNode = previousNode.previousSibling
      const previousAttachment = this.findTrailingAttachment(previousNode)
      if (!previousAttachment) return false

      if (this.isEmptyEditableBlock(currentBlock)) currentBlock.remove()
      this.clearAttachmentSelection()
      this.placeCaretAfterAttachment(previousAttachment)
      return true
    },
    removeSelectedAttachment () {
      const attachment = this.selectedAttachment
      if (!attachment) return
      this.removeAttachmentBlock(attachment)
    },
    removeAttachmentBlock (attachment) {
      const editor = this.$refs.editor
      const parent = attachment && attachment.parentNode
      if (!editor || !attachment || !parent || !editor.contains(attachment)) return

      this.selectedAttachment = null
      const attachmentIndex = Array.prototype.indexOf.call(parent.childNodes, attachment)
      attachment.remove()
      this.clearKeyboardAttachmentCaret()

      if (parent !== editor && !parent.textContent.trim() && !parent.querySelector('img,video,audio,iframe,table,hr,ul,ol,.knowledge-attachment-block')) {
        parent.innerHTML = '<br>'
      }

      editor.focus()
      const range = document.createRange()
      range.setStart(parent, Math.min(attachmentIndex, parent.childNodes.length))
      range.collapse(true)
      const selection = window.getSelection()
      selection.removeAllRanges()
      selection.addRange(range)
      this.handleEditorInput()
    },
    findAttachmentImmediatelyBeforeRange (range) {
      let node = null
      if (range.startContainer.nodeType === Node.ELEMENT_NODE) {
        node = range.startContainer.childNodes[range.startOffset - 1] || null
      } else if (range.startOffset === 0) {
        node = range.startContainer.previousSibling
      }
      while (node && this.isIgnorableCaretSibling(node)) node = node.previousSibling
      return node && node.nodeType === Node.ELEMENT_NODE && node.classList.contains('knowledge-attachment-block') ? node : null
    },
    isIgnorableCaretSibling (node) {
      return (node.nodeType === Node.TEXT_NODE && !node.textContent.trim()) ||
        (node.nodeType === Node.ELEMENT_NODE && node.classList.contains('attachment-keyboard-caret'))
    },
    isRangeAtBlockStart (range, block) {
      try {
        const prefix = document.createRange()
        prefix.selectNodeContents(block)
        prefix.setEnd(range.startContainer, range.startOffset)
        const fragment = prefix.cloneContents()
        fragment.querySelectorAll && fragment.querySelectorAll('br, .attachment-keyboard-caret').forEach(node => node.remove())
        return !fragment.textContent.trim() && !(fragment.querySelector && fragment.querySelector('img,video,audio,iframe,table,hr,ul,ol,.knowledge-attachment-block'))
      } catch (error) {
        return false
      }
    },
    findTrailingAttachment (node) {
      if (!node || node.nodeType !== Node.ELEMENT_NODE) return null
      if (node.classList.contains('knowledge-attachment-block')) return node
      const attachments = node.querySelectorAll('.knowledge-attachment-block')
      const attachment = attachments[attachments.length - 1]
      if (!attachment) return null
      const tail = document.createRange()
      tail.setStartAfter(attachment)
      tail.selectNodeContents(node)
      tail.setStartAfter(attachment)
      const fragment = tail.cloneContents()
      fragment.querySelectorAll('br, .attachment-keyboard-caret').forEach(child => child.remove())
      return !fragment.textContent.trim() && !fragment.querySelector('img,video,audio,iframe,table,hr,ul,ol,.knowledge-attachment-block') ? attachment : null
    },
    isEmptyEditableBlock (block) {
      const clone = block.cloneNode(true)
      clone.querySelectorAll('br, .attachment-keyboard-caret').forEach(node => node.remove())
      return !clone.textContent.trim() && !clone.querySelector('img,video,audio,iframe,table,hr,ul,ol,.knowledge-attachment-block')
    },
    findAttachmentAtLinePoint (clientX, clientY) {
      const editor = this.$refs.editor
      if (!editor) return null
      const caretRange = document.caretRangeFromPoint && document.caretRangeFromPoint(clientX, clientY)
      if (caretRange && caretRange.startContainer && caretRange.startContainer.nodeType === Node.TEXT_NODE && caretRange.startContainer.textContent.trim()) {
        const caretRect = caretRange.getBoundingClientRect()
        if (caretRect && Math.abs(clientX - caretRect.left) <= 4 && clientY >= caretRect.top - 2 && clientY <= caretRect.bottom + 2) return null
      }
      return Array.from(editor.querySelectorAll('.knowledge-attachment-block'))
        .map(block => ({ block, rect: block.getBoundingClientRect() }))
        .filter(item => clientY >= item.rect.top - 4 && clientY <= item.rect.bottom + 4 && (clientX < item.rect.left || clientX > item.rect.right))
        .sort((a, b) => {
          const distanceA = clientX < a.rect.left ? a.rect.left - clientX : clientX - a.rect.right
          const distanceB = clientX < b.rect.left ? b.rect.left - clientX : clientX - b.rect.right
          return distanceA - distanceB
        })
        .map(item => item.block)[0] || null
    },
    placeCaretAfterAttachment (block) {
      this.placeCaretNextToAttachment(block, 'after')
    },
    placeCaretNextToAttachment (block, position) {
      const editor = this.$refs.editor
      this.ensureAttachmentEditableLine(block)
      const parent = block && block.parentNode
      if (!editor || !block || !parent || !editor.contains(block)) return
      this.clearKeyboardAttachmentCaret()
      editor.focus()
      const caretIndicator = document.createElement('span')
      caretIndicator.className = `attachment-keyboard-caret is-${position}`
      caretIndicator.contentEditable = 'false'
      caretIndicator.setAttribute('aria-hidden', 'true')
      caretIndicator.style.height = `${Math.max(16, Math.round(block.getBoundingClientRect().height))}px`
      if (position === 'before') parent.insertBefore(caretIndicator, block)
      else block.after(caretIndicator)
      if (parent.classList) parent.classList.add('has-attachment-keyboard-caret')
      const range = document.createRange()
      const caretIndex = Array.prototype.indexOf.call(parent.childNodes, caretIndicator)
      range.setStart(parent, caretIndex + 1)
      range.collapse(true)
      const selection = window.getSelection()
      selection.removeAllRanges()
      selection.addRange(range)
    },
    clearKeyboardAttachmentCaret () {
      const editor = this.$refs.editor
      if (!editor) return
      editor.querySelectorAll('.attachment-keyboard-caret').forEach(node => node.remove())
      editor.querySelectorAll('.has-attachment-keyboard-caret').forEach(node => node.classList.remove('has-attachment-keyboard-caret'))
      editor.classList.remove('has-attachment-keyboard-caret')
    },
    clearAttachmentSelection () {
      this.clearKeyboardAttachmentCaret()
      const editor = this.$refs.editor
      if (editor) editor.querySelectorAll('.knowledge-attachment-block.is-active').forEach(block => block.classList.remove('is-active'))
      this.selectedAttachment = null
    },
    selectImage (img) {
      if (this.selectedImage === img) return
      this.clearImageSelection()
      const block = this.ensureImageStructure(img)
      if (!block) return
      const resizeBox = block.querySelector('.knowledge-image-resize-box')
      block.contentEditable = 'true'
      resizeBox.contentEditable = 'false'
      block.classList.add('knowledge-image-selected')
      const handle = document.createElement('span')
      handle.className = 'image-resize-handle'
      handle.contentEditable = 'false'
      handle.title = '拖拽调整图片大小'
      resizeBox.appendChild(handle)
      this.selectedImage = img
      this.imageAlignment = block.dataset.align || this.resolveImageAlignment(block)
      this.imageWidth = this.resolveImageWidth(resizeBox)
      const editor = this.$refs.editor
      if (editor) editor.focus()
    },
    moveCaretFromSelectedImage (position) {
      const editor = this.$refs.editor
      const image = this.selectedImage
      const block = image && image.closest('.knowledge-image-block')
      const resizeBox = image && image.closest('.knowledge-image-resize-box')
      if (!editor || !block || !resizeBox || !editor.contains(block)) return

      this.clearImageSelection()
      editor.focus()
      const caretIndicator = document.createElement('span')
      caretIndicator.className = `image-keyboard-caret is-${position}`
      caretIndicator.contentEditable = 'false'
      caretIndicator.setAttribute('aria-hidden', 'true')
      // 图片会把浏览器原生光标拉伸到整行高度，导航状态仅展示文字等高的辅助光标。
      block.classList.add('has-keyboard-caret')
      if (position === 'before') block.insertBefore(caretIndicator, resizeBox)
      else resizeBox.after(caretIndicator)

      const range = document.createRange()
      const caretIndex = Array.prototype.indexOf.call(block.childNodes, caretIndicator)
      range.setStart(block, position === 'before' ? caretIndex : caretIndex + 1)
      range.collapse(true)
      const selection = window.getSelection()
      selection.removeAllRanges()
      selection.addRange(range)
    },
    clearKeyboardImageCaret () {
      const editor = this.$refs.editor
      if (!editor) return
      editor.querySelectorAll('.image-keyboard-caret').forEach(node => node.remove())
      editor.querySelectorAll('.has-keyboard-caret').forEach(node => node.classList.remove('has-keyboard-caret'))
    },
    clearImageSelection () {
      this.stopImageResize()
      this.clearKeyboardImageCaret()
      const editor = this.$refs.editor
      if (editor) {
        editor.querySelectorAll('.knowledge-image-selected').forEach(node => node.classList.remove('knowledge-image-selected'))
        editor.querySelectorAll('.image-resize-handle').forEach(node => node.remove())
      }
      this.selectedImage = null
      this.imageResizeState = null
    },
    resolveImageAlignment (block) {
      const alignment = block && block.style.textAlign
      return ['left', 'center', 'right'].includes(alignment) ? alignment : 'center'
    },
    resolveImageWidth (resizeBox) {
      const editor = this.$refs.editor
      if (!resizeBox || !editor || !editor.clientWidth) return 100
      return Math.max(10, Math.min(100, Math.round(resizeBox.getBoundingClientRect().width / editor.clientWidth * 100)))
    },
    setImageAlignment (alignment) {
      if (!this.selectedImage) return
      const block = this.selectedImage.closest('.knowledge-image-block')
      if (!block) return
      block.dataset.align = alignment
      block.style.textAlign = alignment
      this.imageAlignment = alignment
      this.handleEditorInput()
    },
    applyImageWidth () {
      if (!this.selectedImage) return
      const resizeBox = this.selectedImage.closest('.knowledge-image-resize-box')
      if (!resizeBox) return
      const width = Math.max(10, Math.min(100, Number(this.imageWidth) || 100))
      this.imageWidth = Math.round(width)
      resizeBox.style.width = `${this.imageWidth}%`
      this.selectedImage.style.width = '100%'
      this.handleEditorInput()
    },
    resetImageSize () {
      if (!this.selectedImage) return
      const resizeBox = this.selectedImage.closest('.knowledge-image-resize-box')
      if (!resizeBox) return
      resizeBox.style.removeProperty('width')
      this.selectedImage.style.width = 'auto'
      this.imageWidth = this.resolveImageWidth(resizeBox)
      this.handleEditorInput()
    },
    removeSelectedImage () {
      if (!this.selectedImage) return
      this.stopImageResize()
      const block = this.selectedImage.closest('.knowledge-image-block')
      const resizeBox = this.selectedImage.closest('.knowledge-image-resize-box')
      if (block && resizeBox) {
        resizeBox.remove()
        if (!block.textContent.trim() && !block.querySelector('img,video,iframe')) {
          block.remove()
        } else {
          const paragraph = document.createElement('p')
          while (block.firstChild) paragraph.appendChild(block.firstChild)
          block.replaceWith(paragraph)
        }
      } else if (block) block.remove()
      else this.selectedImage.remove()
      this.selectedImage = null
      this.imageResizeState = null
      this.handleEditorInput()
    },
    handleEditorPointerDown (event) {
      if (!event.target || !event.target.classList.contains('image-resize-handle') || !this.selectedImage) return
      event.preventDefault()
      event.stopPropagation()
      const resizeBox = this.selectedImage.closest('.knowledge-image-resize-box')
      const editor = this.$refs.editor
      if (!resizeBox || !editor) return
      this.imageResizeState = {
        startX: event.clientX,
        startWidth: resizeBox.getBoundingClientRect().width,
        editorWidth: editor.clientWidth
      }
      window.addEventListener('pointermove', this.resizeSelectedImage)
      window.addEventListener('pointerup', this.stopImageResize)
      window.addEventListener('pointercancel', this.stopImageResize)
    },
    resizeSelectedImage (event) {
      if (!this.imageResizeState || !this.selectedImage) return
      event.preventDefault()
      const nextWidth = this.imageResizeState.startWidth + event.clientX - this.imageResizeState.startX
      this.imageWidth = Math.max(10, Math.min(100, Math.round(nextWidth / this.imageResizeState.editorWidth * 100)))
      this.applyImageWidth()
    },
    stopImageResize () {
      window.removeEventListener('pointermove', this.resizeSelectedImage)
      window.removeEventListener('pointerup', this.stopImageResize)
      window.removeEventListener('pointercancel', this.stopImageResize)
      this.imageResizeState = null
    },
    handleImagePaste (event) {
      const clipboard = event.clipboardData || window.clipboardData
      if (!clipboard) return
      const items = clipboard.items || clipboard.files
      if (!items) return
      for (let i = 0; i < items.length; i++) {
        const item = items[i]
        if (item.type && item.type.startsWith('image/')) {
          const file = item.getAsFile ? item.getAsFile() : item
          if (file) {
            event.preventDefault()
            this.doUploadAndInsertImage(file)
            return
          }
        }
      }
    },
    async doUploadAndInsertImage (file) {
      if (!this.uploadImage) {
        this.$message && this.$message.warning('图片上传未配置')
        return
      }
      this.uploading = true
      try {
        const placeholder = document.createElement('span')
        placeholder.className = 'image-upload-placeholder'
        placeholder.textContent = '图片上传中...'
        placeholder.contentEditable = 'false'
        const editor = this.$refs.editor
        editor.focus()
        const selection = window.getSelection()
        const range = selection && selection.rangeCount ? selection.getRangeAt(0) : null
        if (range && editor.contains(range.commonAncestorContainer)) {
          range.insertNode(placeholder)
        } else {
          editor.appendChild(placeholder)
        }
        this.handleEditorInput()

        const result = await this.uploadImage(file)
        const url = (result && result.visitUrl) || (result && result.url) || ''
        if (!url) throw new Error('上传返回地址为空')

        const img = document.createElement('img')
        img.src = url
        img.alt = file.name || ''
        img.style.maxWidth = '100%'
        img.style.height = 'auto'
        const imageBlock = this.createImageStructure(img)
        placeholder.replaceWith(imageBlock)
        this.selectImage(img)

        const afterRange = document.createRange()
        afterRange.setStartAfter(imageBlock)
        afterRange.collapse(true)
        const sel = window.getSelection()
        sel.removeAllRanges()
        sel.addRange(afterRange)
        this.handleEditorInput()
      } catch (e) {
        console.error(e)
        const placeholders = this.$refs.editor.querySelectorAll('.image-upload-placeholder')
        placeholders.forEach(p => p.remove())
        this.$message && this.$message.error(this.$options.filters && this.$options.filters.errMsg ? '' : (e.message || '图片上传失败'))
      } finally {
        this.uploading = false
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.custom-editor {
  display: flex;
  flex-direction: column;
  flex: 1 0 auto;
  width: 100%;
  min-width: 0;
}

.editor-tools {
  position: relative;
  z-index: 3;
}
.editor-bar {
  height: var(--tools-height);
  padding: 0 12px;
  border-bottom: 1px solid var(--line);
  background: rgba(255,255,255,.94);
  backdrop-filter: blur(10px);
  display: flex;
  align-items: center;
  gap: 3px;
  overflow-x: auto;
  white-space: nowrap;
}
.editor-bar button {
  flex: 0 0 auto;
  height: 30px;
  min-width: 30px;
  padding: 0 8px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #28303d;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}
.editor-bar button:hover { background: #f3f4f6; }
.editor-bar button.active {
  background: #e8f2ff;
  color: #1677ff;
}
.editor-bar .attachment-picker-button svg {
  width: 17px;
  height: 17px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.editor-bar .image-delete-button { color: #d93025; }
.image-tool-label,
.image-width-value {
  color: #667085;
  font-size: 12px;
}
.image-width-range {
  width: 92px;
  accent-color: #1677ff;
  cursor: pointer;
}
.image-width-value {
  width: 34px;
  text-align: right;
}
.editor-bar .sep {
  width: 1px;
  height: 20px;
  margin: 0 6px;
  background: #e5e7eb;
  flex: 0 0 auto;
}
.format-select { width: 100px; flex: 0 0 100px; }
::v-deep .format-select .el-input__inner {
  height: 30px;
  line-height: 30px;
  border: 0;
  padding: 0 26px 0 8px;
  background: transparent;
  font-weight: 600;
}
::v-deep .format-select .el-input__suffix { top: 0; }

.wysiwyg-editor {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  flex: 1 0 auto;
  min-height: 6em;
  cursor: text;
  padding: 0 0 32px;
  border: 0;
  outline: none;
  caret-color: #1677ff;
  overflow-wrap: anywhere;
}
.wysiwyg-editor:empty::before {
  pointer-events: none;
  content: "输入正文，支持 Markdown 快捷输入，例如 # 标题、## 二级标题、- 列表";
  color: #a8b0bd;
}
.wysiwyg-editor ::v-deep .markdown-paste-pending,
.wysiwyg-editor ::v-deep .markdown-paste-raw {
  display: block;
  white-space: pre-wrap;
}
.wysiwyg-editor ::v-deep .markdown-paste-pending {
  margin: 8px -10px;
  padding: 10px;
  border-radius: 8px;
  background: #f7f8fa;
  box-shadow: inset 3px 0 0 #aeb6c2;
}
.wysiwyg-editor ::v-deep h1 {
  margin: 0 0 22px;
  font-size: 40px;
  line-height: 1.22;
  letter-spacing: -.02em;
}
.wysiwyg-editor ::v-deep h2 { margin: 36px 0 18px; font-size: 28px; line-height: 1.35; }
.wysiwyg-editor ::v-deep h3 { margin: 30px 0 14px; font-size: 22px; line-height: 1.4; }
.wysiwyg-editor ::v-deep h4 { margin: 24px 0 12px; font-size: 18px; line-height: 1.45; }
.wysiwyg-editor ::v-deep p,
.wysiwyg-editor ::v-deep li { color: #252b35; font-size: 16px; line-height: 1.9; }
.wysiwyg-editor ::v-deep p { margin: 8px 0 12px; }
.wysiwyg-editor ::v-deep a { color: #1677ff; text-decoration: none; }
.wysiwyg-editor ::v-deep a:hover { text-decoration: underline; }
.wysiwyg-editor ::v-deep ul,
.wysiwyg-editor ::v-deep ol { padding-left: 1.5em; }
.wysiwyg-editor ::v-deep blockquote {
  margin: 18px 0;
  padding: 8px 16px;
  border-left: 4px solid #d8dee7;
  border-radius: 6px;
  background: #fafafa;
  color: #5d6675;
}
.wysiwyg-editor ::v-deep code {
  padding: 2px 5px;
  border-radius: 5px;
  background: #f2f4f7;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace;
  font-size: .92em;
}
.wysiwyg-editor ::v-deep pre {
  max-width: 100%;
  margin: 18px 0;
  padding: 14px 18px;
  border: 1px solid #e6eaf0;
  border-radius: 10px;
  background: #f6f8fb;
  color: #334155;
  box-shadow: inset 4px 0 0 #dce3ec;
  overflow: auto;
}
.wysiwyg-editor ::v-deep pre code {
  padding: 0;
  background: transparent;
  color: inherit;
  display: block;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  tab-size: 2;
  font-size: 14px;
  line-height: 1.75;
}
.wysiwyg-editor ::v-deep table {
  display: block;
  width: 100%;
  max-width: 100%;
  margin: 18px 0;
  border-collapse: collapse;
  overflow-x: auto;
  font-size: 15px;
}
.wysiwyg-editor ::v-deep th,
.wysiwyg-editor ::v-deep td {
  padding: 10px 12px;
  border: 1px solid #e5e7eb;
  vertical-align: top;
}
.wysiwyg-editor ::v-deep th { background: #fafafa; font-weight: 700; }
.wysiwyg-editor ::v-deep hr { margin: 28px 0; border: 0; border-top: 1px solid #eceef2; }
.wysiwyg-editor ::v-deep img,
.wysiwyg-editor ::v-deep video,
.wysiwyg-editor ::v-deep iframe { max-width: 100%; height: auto; }
.wysiwyg-editor ::v-deep .knowledge-image-block {
  clear: both;
  width: 100%;
  margin: 18px 0;
  font-size: 16px;
  line-height: 1.9;
  user-select: text;
}
.wysiwyg-editor ::v-deep .knowledge-image-resize-box {
  position: relative;
  max-width: calc(100% - 10px);
  margin: 0 5px;
  /* 底部基线对齐光标，左右 margin 避免输入文字紧贴图片选中边框。 */
  vertical-align: bottom;
  line-height: 0;
  user-select: none;
}
.wysiwyg-editor ::v-deep .knowledge-image-resize-box img {
  display: block;
  width: 100%;
  max-width: 100%;
  height: auto;
  border-radius: 4px;
}
.wysiwyg-editor ::v-deep .knowledge-image-selected .knowledge-image-resize-box {
  outline: 2px solid #1677ff;
  outline-offset: 2px;
}
.wysiwyg-editor ::v-deep .image-resize-handle {
  position: absolute;
  z-index: 2;
  right: -7px;
  bottom: -7px;
  width: 12px;
  height: 12px;
  border: 2px solid #fff;
  border-radius: 3px;
  background: #1677ff;
  box-shadow: 0 1px 4px rgba(22, 119, 255, .35);
  cursor: nwse-resize;
  touch-action: none;
}
.wysiwyg-editor ::v-deep .image-keyboard-caret,
.wysiwyg-editor ::v-deep .attachment-keyboard-caret {
  display: inline-block;
  flex: 0 0 2px;
  width: 2px;
  height: 1em;
  margin: 0 3px;
  border-radius: 1px;
  background: #1677ff;
  vertical-align: text-bottom;
  pointer-events: none;
  animation: image-caret-blink 1s steps(1, end) infinite;
}
.wysiwyg-editor ::v-deep .knowledge-image-block.has-keyboard-caret {
  caret-color: transparent;
}
.wysiwyg-editor ::v-deep .attachment-keyboard-caret { vertical-align: middle; }
.wysiwyg-editor.has-attachment-keyboard-caret,
.wysiwyg-editor ::v-deep .has-attachment-keyboard-caret {
  caret-color: transparent;
}
.wysiwyg-editor ::v-deep .attachment-upload-placeholder,
.wysiwyg-editor ::v-deep .knowledge-attachment-block {
  width: fit-content;
  max-width: 100%;
  margin: 12px 0;
  line-height: 1.5;
}
.wysiwyg-editor ::v-deep .attachment-upload-placeholder {
  display: block;
  min-width: min(420px, 100%);
  color: #3f4652;
  font-size: 14px;
  user-select: none;
}
.wysiwyg-editor ::v-deep .knowledge-attachment-block {
  position: relative;
  display: inline-flex;
  align-items: center;
  vertical-align: middle;
  margin: 0 4px 0 0;
  padding: 0 3px;
  border-radius: 3px;
  font-size: 16px;
  line-height: 1;
  transition: background .15s ease;
}
.wysiwyg-editor ::v-deep .attachment-upload-row {
  display: flex;
  align-items: center;
  min-width: 0;
  gap: 5px;
}
.wysiwyg-editor ::v-deep .attachment-upload-row svg {
  flex: 0 0 auto;
  width: 13px;
  height: 13px;
  fill: none;
  stroke: #777f8d;
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.wysiwyg-editor ::v-deep .attachment-upload-text {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.wysiwyg-editor ::v-deep .attachment-progress-track {
  display: block;
  width: 100%;
  height: 2px;
  margin-top: 5px;
  border-radius: 2px;
  background: #edf0f4;
  overflow: hidden;
}
.wysiwyg-editor ::v-deep .attachment-progress-bar {
  display: block;
  width: 0;
  height: 100%;
  border-radius: inherit;
  background: #1677ff;
  transition: width .12s linear;
}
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
.wysiwyg-editor ::v-deep .knowledge-attachment-link:hover {
  color: #095fc7;
  text-decoration: none;
}
.wysiwyg-editor ::v-deep .knowledge-attachment-block:hover,
.wysiwyg-editor ::v-deep .knowledge-attachment-block.is-active { background: #eaf3ff; }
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
.wysiwyg-editor ::v-deep .knowledge-attachment-block.is-active .knowledge-attachment-download {
  opacity: 1;
  pointer-events: auto;
}
.wysiwyg-editor ::v-deep .knowledge-attachment-download:hover { background: #dbeafe; color: #1677ff; }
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
.wysiwyg-editor ::v-deep .knowledge-attachment-download svg {
  width: 16px;
  height: 16px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.wysiwyg-editor ::v-deep .knowledge-attachment-download span { font-size: 13px; line-height: 1; }
.wysiwyg-editor ::v-deep .attachment-file-icon {
  flex: 0 0 auto;
  width: 14px;
  height: 16px;
  margin-right: 5px;
  overflow: visible;
}
.wysiwyg-editor ::v-deep .attachment-icon-page { fill: #6b7280; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-docx .attachment-icon-page,
.wysiwyg-editor ::v-deep .attachment-file-icon.is-word .attachment-icon-page { fill: #2f80ed; }
.wysiwyg-editor ::v-deep .attachment-icon-fold {
  fill: none;
  stroke: rgba(255,255,255,.9);
  stroke-width: 1.2;
}
.wysiwyg-editor ::v-deep .attachment-file-icon.is-pdf .attachment-icon-page { fill: #e5484d; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-ppt .attachment-icon-page { fill: #ef7a22; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-md .attachment-icon-page { fill: #596579; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-sheet .attachment-icon-page { fill: #2f9e65; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-text .attachment-icon-page { fill: #64748b; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-data .attachment-icon-page { fill: #168aad; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-code .attachment-icon-page { fill: #3c6e71; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-archive .attachment-icon-page { fill: #7c5cba; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-ebook .attachment-icon-page { fill: #9a6b3f; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-audio .attachment-icon-page { fill: #d14d8b; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-video .attachment-icon-page { fill: #5b61d6; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-design .attachment-icon-page { fill: #b54bb5; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-diagram .attachment-icon-page { fill: #357f8c; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-cad .attachment-icon-page { fill: #39798f; }
.wysiwyg-editor ::v-deep .attachment-file-icon.is-other .attachment-icon-page { fill: #6b7280; }
.wysiwyg-editor ::v-deep .attachment-icon-label {
  fill: #fff;
  font-size: 6px;
  font-weight: 800;
  font-family: Arial, sans-serif;
}
.wysiwyg-editor ::v-deep .attachment-file-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.wysiwyg-editor ::v-deep .attachment-file-meta {
  flex: 0 0 auto;
  white-space: nowrap;
}
@keyframes image-caret-blink {
  0%, 52% { opacity: 1; }
  53%, 100% { opacity: .2; }
}

.markdown-paste-confirm {
  margin-top: 6px;
  flex-wrap: wrap;
  box-sizing: border-box;
  min-height: 44px;
  padding: 6px 7px 6px 8px;
  border: 1px solid #e3e7ed;
  border-radius: 11px;
  background: rgba(255,255,255,.97);
  box-shadow: 0 10px 30px rgba(15, 23, 42, .14);
  backdrop-filter: blur(12px);
  display: flex;
  align-items: center;
  gap: 8px;
}
.markdown-paste-badge {
  width: 28px;
  height: 28px;
  border-radius: 7px;
  background: #eef1f5;
  color: #384152;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  font-weight: 800;
}
.markdown-paste-message { flex: 1 1 145px; color: #3d4654; font-size: 13px; }
.markdown-paste-confirm button {
  height: 30px;
  padding: 0 10px;
  border: 0;
  border-radius: 7px;
  font: inherit;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
}
.markdown-paste-confirm button:disabled {
  opacity: .55;
  cursor: not-allowed;
}
.markdown-paste-plain { color: #707988; background: transparent; }
.markdown-paste-plain:hover { color: #303744; background: #f4f5f7; }
.markdown-paste-convert { color: #fff; background: #202733; }
.markdown-paste-convert:hover { background: #343c49; }
.markdown-paste-tip-enter-active,
.markdown-paste-tip-leave-active { transition: opacity .18s ease, transform .18s ease; }
.markdown-paste-tip-enter,
.markdown-paste-tip-leave-to { opacity: 0; transform: translateY(-8px); }
</style>
