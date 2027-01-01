<template>
  <div class="af-citation-preview" :style="position" role="tooltip"
       @mouseenter="keepOpen" @mouseleave="scheduleClose">
    <div class="af-citation-preview__source">
      <span :class="['af-citation', sourceClass]">{{ anchor.dataset.citeSource }}</span>
      <span>{{ anchor.host }}</span>
    </div>
    <strong>{{ anchor.dataset.citeTitle }}</strong>
    <div class="af-citation-preview__url">{{ anchor.href }}</div>
  </div>
</template>

<script>
export default {
  name: 'CitationPreview',
  props: { anchor: { type: HTMLAnchorElement, required: true } },
  data: () => ({ position: { visibility: 'hidden' } }),
  computed: {
    sourceClass() { return Array.from(this.anchor.classList).find(name => name.startsWith('af-citation--')) }
  },
  mounted() {
    document.body.appendChild(this.$el)
    this.place()
    window.addEventListener('scroll', this.onScroll, true)
    window.addEventListener('resize', this.place)
    window.addEventListener('keydown', this.onKey)
  },
  watch: {
    anchor() { this.$nextTick(this.place) }
  },
  beforeDestroy() {
    this.keepOpen()
    window.removeEventListener('scroll', this.onScroll, true)
    window.removeEventListener('resize', this.place)
    window.removeEventListener('keydown', this.onKey)
    this.$el.remove()
  },
  methods: {
    keepOpen() { clearTimeout(this.closeTimer) },
    scheduleClose() {
      this.keepOpen()
      if (this.$el.matches(':hover')) return
      this.closeTimer = setTimeout(this.close, 250)
    },
    onScroll(event) {
      if (!this.$el.contains(event.target)) this.close()
    },
    close() { this.$emit('close') },
    onKey(event) { if (event.key === 'Escape') this.close() },
    place() {
      if (!this.anchor.isConnected) return this.close()
      const rect = this.anchor.getBoundingClientRect()
      const width = this.$el.offsetWidth
      const left = Math.max(12, Math.min(rect.left, window.innerWidth - width - 12))
      const below = window.innerHeight - rect.bottom - 18
      const above = rect.top - 18
      const flip = this.$el.scrollHeight + 2 > below && above > below
      this.position = {
        left: left + 'px',
        maxHeight: Math.max(0, flip ? above : below) + 'px',
        ...(flip ? { bottom: window.innerHeight - rect.top + 6 + 'px' } : { top: rect.bottom + 6 + 'px' })
      }
    }
  }
}
</script>

<style>
.af-citation--yuque { --cite-icon: url('../assets/images/knowledge/cite-yuque.svg'); }
.af-citation--knowledge { --cite-icon: url('../assets/images/knowledge/cite-knowledge.svg'); }
.af-citation--github { --cite-icon: url('../assets/images/knowledge/cite-github.svg'); }
.af-citation--web { --cite-icon: url('../assets/images/knowledge/cite-web.svg'); }
.af-citation::before {
  content: '';
  display: inline-block;
  width: .86em;
  height: .86em;
  vertical-align: -.1em;
  background: var(--cite-icon) center / contain no-repeat;
}
.af-citation-preview .af-citation::before { margin-right: 4px; }
.af-markdown .markdown-body a.af-citation {
  display: inline-grid;
  place-items: center;
  vertical-align: -.1em;
  width: 1.3em;
  height: 1.3em;
  border-radius: 4px;
  text-decoration: none;
}
.af-markdown .markdown-body a.af-citation:is(:hover, :focus-visible) {
  color: #1e3552;
  background: #e2eaf4;
}
.af-markdown .markdown-body a.af-citation:focus-visible { outline: 2px solid #4582cc; }
.af-citation-preview {
  position: fixed;
  z-index: 3000;
  user-select: text;
  overflow-y: auto;
  overscroll-behavior: contain;
  box-sizing: border-box;
  width: max-content;
  max-width: min(320px, 100vw - 24px);
  padding: 12px 14px;
  border: 1px solid #e6eaf0;
  border-radius: 12px;
  background: white;
  box-shadow: 0 6px 24px #172b4d1a;
  color: #657185;
  font-size: 12px;
  line-height: 18px;
  overflow-wrap: anywhere;
}
.af-citation-preview__source { display: flex; gap: 10px; align-items: center; }
.af-citation-preview .af-citation { white-space: nowrap; color: #26344a; }
.af-citation-preview strong {
  display: block;
  margin: 6px 0 3px;
  font-size: 14px;
  line-height: 21px;
  color: #1e293b;
}
.af-citation-preview__url { overflow-wrap: anywhere; }
</style>
