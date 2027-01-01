<template>
  <div class="elegant-tool" :class="{ done: part.isFinish }">
    <div class="elegant-tool-head" @click="open = !open">
      <i v-if="!part.isFinish" class="elegant-tool-icon el-icon-loading" aria-hidden="true"></i>
      <i v-else-if="knowledgeTool" class="elegant-tool-icon" :class="knowledgeTool.icon" aria-hidden="true"></i>
      <svg v-else class="elegant-tool-icon elegant-tool-wrench" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path
          d="M14.7 6.3a4.1 4.1 0 0 0-5.1 5.1L3.5 17.5a2.1 2.1 0 0 0 3 3l6.1-6.1a4.1 4.1 0 0 0 5.1-5.1l-2.5 2.5-3-3 2.5-2.5Z"
          stroke="currentColor"
          stroke-width="1.8"
          stroke-linecap="round"
          stroke-linejoin="round"
        />
      </svg>
      <span class="elegant-tool-name" :title="knowledgeTool ? part.toolName : null">{{ knowledgeTool ? knowledgeTool.label : part.toolName }}</span>
      <span v-if="thought" class="elegant-tool-thought" :title="thought">{{ thought }}</span>
      <span v-if="part.isFinish && durationText" class="elegant-tool-dur">（{{ durationText }}）</span>
      <i class="el-icon-arrow-down elegant-tool-arrow" :class="{ open }"></i>
    </div>
    <el-collapse-transition>
      <div v-show="open" class="elegant-tool-body">
        <div v-if="part.outputResult" class="elegant-tool-section">
          <div class="elegant-tool-label">结果</div>
          <pre class="elegant-tool-code">{{ format(part.outputResult) }}</pre>
        </div>
        <div v-else class="elegant-tool-empty">暂无返回结果</div>
      </div>
    </el-collapse-transition>
  </div>
</template>

<script>
const THOUGHT_PARAMETER_NAME = '__thought'
const KNOWLEDGE_TOOLS = new Map([
  ['searchKnowledgeDocuments', { label: '检索知识库文档', icon: 'el-icon-search' }],
  ['queryDocumentsDetail', { label: '读取文档正文', icon: 'el-icon-document' }],
  ['queryDocumentDetailByVisitUrl', { label: '通过链接读取文档', icon: 'el-icon-link' }],
  ['browseKnowledgeDirectory', { label: '浏览知识库目录', icon: 'el-icon-folder-opened' }]
])

export default {
  name: 'ElegantToolItem',
  props: {
    part: { type: Object, required: true }
  },
  data() {
    return { open: false }
  },
  computed: {
    knowledgeTool() {
      return KNOWLEDGE_TOOLS.get(this.part.toolName)
    },
    thought() {
      const params = this.parseInputParams(this.part.inputParams)
      if (!params || typeof params !== 'object' || Array.isArray(params)) return ''
      const thought = params[THOUGHT_PARAMETER_NAME]
      return typeof thought === 'string' ? thought.trim() : ''
    },
    durationText() {
      const duration = Number(this.part.duration)
      if (!Number.isFinite(duration) || duration <= 0) return ''
      if (duration < 1000) return `${Math.max(1, Math.round(duration))}ms`
      return `${(duration / 1000).toFixed(1)}s`
    }
  },
  methods: {
    parseInputParams(value) {
      if (value == null || typeof value === 'object') return value
      if (typeof value !== 'string' || !value.trim()) return null
      try {
        return JSON.parse(value)
      } catch (_error) {
        return null
      }
    },
    format(value) {
      if (value == null) return ''
      try {
        return typeof value === 'string'
          ? JSON.stringify(JSON.parse(value), null, 2)
          : JSON.stringify(value, null, 2)
      } catch (e) {
        return String(value)
      }
    }
  }
}
</script>

<style scoped>
.elegant-tool { margin: 4px 0 6px; }
.elegant-tool-head {
  display: flex;
  align-items: center;
  gap: 7px;
  width: fit-content;
  max-width: 100%;
  padding: 0;
  cursor: pointer;
  font-size: 12.5px;
  user-select: none;
}
.elegant-tool-head:hover .elegant-tool-name { color: #53657d; }
.elegant-tool-icon { font-size: 13px; color: #91a0b6; flex: 0 0 auto; }
.elegant-tool-wrench { width: 15px; height: 15px; }
.elegant-tool.done .elegant-tool-icon { color: #91a0b6; }
.elegant-tool-name { flex: 0 0 auto; font-weight: 400; color: #718096; }
.elegant-tool-thought {
  min-width: 0;
  overflow: hidden;
  color: #8490a2;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.elegant-tool-dur { flex: 0 0 auto; color: #98a2b3; font-size: 11px; padding: 0; }
.elegant-tool-arrow { color: #b0b8c4; font-size: 11px; transition: transform 0.2s; }
.elegant-tool-arrow.open { transform: rotate(180deg); }
.elegant-tool-body { margin-top: 6px; padding: 9px 10px; border-radius: 6px; background: #f7f9fc; }
.elegant-tool-section { margin-bottom: 8px; }
.elegant-tool-label { font-size: 11px; color: #98a2b3; margin-bottom: 4px; }
.elegant-tool-code {
  margin: 0;
  padding: 8px 10px;
  background: #f7f8fa;
  border: 1px solid #eceff4;
  border-radius: 6px;
  font-size: 11.5px;
  font-family: Consolas, monospace;
  color: #4a5568;
  max-height: 220px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}
.elegant-tool-empty { font-size: 12px; color: #b0b8c4; }
</style>
