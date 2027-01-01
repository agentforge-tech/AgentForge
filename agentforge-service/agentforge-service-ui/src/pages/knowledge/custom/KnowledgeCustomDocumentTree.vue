<template>
  <div class="custom-doc-tree">
    <div class="tree-toolbar">
      <button
        class="search-trigger"
        type="button"
        aria-label="搜索知识库"
        title="搜索知识库（Ctrl/⌘ + J）"
        @click="$emit('open-search')"
      >
        <svg class="search-icon" viewBox="0 0 24 24" aria-hidden="true">
          <circle cx="10.8" cy="10.8" r="6.3" />
          <path d="m15.5 15.5 4 4" />
        </svg>
        <span class="search-placeholder">搜索知识库</span>
        <kbd>⌘ + J</kbd>
      </button>
      <el-dropdown trigger="click" :disabled="creating" @command="handleCreateCommand">
        <button class="create-btn" type="button" title="新建" aria-label="新建文档或分组" :disabled="creating">
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path d="M12 5v14M5 12h14" />
          </svg>
        </button>
        <el-dropdown-menu slot="dropdown">
          <el-dropdown-item command="doc" icon="el-icon-document">新建文档</el-dropdown-item>
          <el-dropdown-item command="folder" icon="el-icon-folder">新建分组</el-dropdown-item>
        </el-dropdown-menu>
      </el-dropdown>
    </div>

    <div v-if="creatingState && creatingState.targetId === null" class="create-row root-create" @click.stop>
      <el-input
        ref="createInput"
        v-model="creatingTitle"
        size="mini"
        :placeholder="creatingState.kind === 'folder' ? '请输入分组名称' : '请输入文档标题'"
        :disabled="creating"
        @keyup.enter.native="confirmCreate"
        @keyup.esc.native="cancelCreate"
      />
      <button class="create-ok" type="button" title="确认" :disabled="creating" @click="confirmCreate">
        <i v-if="creating" class="el-icon-loading"></i>
        <span v-else>✓</span>
      </button>
      <button class="create-cancel" type="button" title="取消" :disabled="creating" @click="cancelCreate">×</button>
    </div>

    <div v-loading="loading" class="tree-body">
      <el-empty
        v-if="!loading && !displayTreeData.length && !creatingState"
        :image-size="72"
        description="暂无文档"
      >
        <div class="empty-actions">
          <el-button type="primary" size="mini" icon="el-icon-document" @click="startRootCreate('doc')">新建文档</el-button>
          <el-button size="mini" icon="el-icon-folder" @click="startRootCreate('folder')">新建分组</el-button>
        </div>
      </el-empty>

      <el-tree
        v-else
        ref="tree"
        :data="displayTreeData"
        :props="treeProps"
        node-key="id"
        :default-expanded-keys="defaultExpandedKeys"
        :expand-on-click-node="false"
        :highlight-current="true"
        :current-node-key="activeDocId"
        draggable
        :allow-drag="allowDrag"
        :allow-drop="allowDrop"
        @node-click="handleNodeClick"
        @node-expand="handleExpand"
        @node-collapse="handleCollapse"
        @node-drag-start="handleNodeDragStart"
        @node-drag-end="handleNodeDragEnd"
        @node-drop="handleNodeDrop"
      >
        <span
          slot-scope="{ node, data }"
          class="custom-node"
          :class="[
            data.type === 'folder' ? 'is-folder' : 'is-doc',
            {
              'is-active': data.type === 'doc' && String(data.id) === String(activeDocId),
              'is-creating': data.isCreating,
              'is-deleting': String(data.id) === String(deletingNodeId),
              'is-moving': String(data.id) === String(movingNodeId)
            }
          ]"
        >
          <svg v-if="data.type === 'folder'" class="node-icon folder-icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M3.5 7.5h6l1.8 2h9.2v8.8a1.7 1.7 0 0 1-1.7 1.7H5.2a1.7 1.7 0 0 1-1.7-1.7z" />
            <path d="M3.5 9.5V6.8A1.8 1.8 0 0 1 5.3 5h4.2l2 2.5" />
          </svg>
          <svg v-else class="node-icon document-icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M6 3.5h7.5L18 8v12.5H6z" />
            <path d="M13.5 3.5V8H18M9 12h6M9 15.5h6" />
          </svg>
          <template v-if="data.isCreating">
            <el-input
              ref="nestedCreateInput"
              v-model="creatingTitle"
              class="nested-create-input"
              size="mini"
              :placeholder="creatingState.kind === 'folder' ? '请输入分组名称' : '请输入文档标题'"
              :disabled="creating"
              @keyup.enter.native="confirmCreate"
              @keyup.esc.native="cancelCreate"
            />
            <button class="create-ok" type="button" title="确认" :disabled="creating" @click.stop="confirmCreate">
              <i v-if="creating" class="el-icon-loading"></i>
              <span v-else>✓</span>
            </button>
            <button class="create-cancel" type="button" title="取消" :disabled="creating" @click.stop="cancelCreate">×</button>
          </template>
          <span v-else class="node-label" :title="node.label">{{ node.label }}</span>
          <span v-if="!data.isCreating" class="node-actions" @click.stop>
            <i
              v-if="String(data.id) === String(deletingNodeId) || String(data.id) === String(movingNodeId)"
              class="el-icon-loading node-pending"
            />
            <el-dropdown v-else trigger="click" @command="cmd => handleNodeCommand(cmd, data)">
              <i class="el-icon-more node-more" />
              <el-dropdown-menu slot="dropdown">
                <el-dropdown-item command="folder" icon="el-icon-folder-add">新建子分组</el-dropdown-item>
                <el-dropdown-item command="doc" icon="el-icon-document-add">新建文档</el-dropdown-item>
                <el-dropdown-item command="delete" icon="el-icon-delete" divided>删除</el-dropdown-item>
              </el-dropdown-menu>
            </el-dropdown>
          </span>
        </span>
      </el-tree>
    </div>
  </div>
</template>

<script>
export default {
  name: 'KnowledgeCustomDocumentTree',
  props: {
    treeData: { type: Array, default: () => [] },
    activeDocId: { type: [String, Number], default: null },
    expandedMap: { type: Object, default: () => ({}) },
    loading: { type: Boolean, default: false },
    creating: { type: Boolean, default: false },
    deletingNodeId: { type: [String, Number], default: null },
    movingNodeId: { type: [String, Number], default: null }
  },
  data () {
    return {
      creatingState: null,
      creatingTitle: '',
      treeProps: {
        children: 'children',
        label: 'title'
      },
      dragPreviewElement: null
    }
  },
  computed: {
    displayTreeData () {
      if (!this.creatingState || this.creatingState.targetId == null) return this.treeData || []
      const draft = {
        id: `__creating__${this.creatingState.targetId}`,
        title: '',
        type: this.creatingState.kind === 'folder' ? 'folder' : 'doc',
        children: [],
        isCreating: true
      }
      return this.insertCreatingNode(this.treeData || [], this.creatingState.targetId, draft)
    },
    defaultExpandedKeys () {
      return Object.keys(this.expandedMap || {}).filter(k => this.expandedMap[k])
    }
  },
  watch: {
    activeDocId (val) {
      this.$nextTick(() => {
        if (this.$refs.tree && val != null) this.$refs.tree.setCurrentKey(val)
      })
    }
  },
  beforeDestroy () {
    this.removeDragPreview()
  },
  methods: {
    handleNodeDragStart (node, event) {
      this.removeDragPreview()
      if (!node || !node.data || !event || !event.dataTransfer) return
      const preview = document.createElement('div')
      preview.className = 'custom-tree-drag-preview'

      const icon = document.createElement('span')
      icon.className = node.data.type === 'folder'
        ? 'custom-tree-drag-preview__icon is-folder'
        : 'custom-tree-drag-preview__icon is-doc'
      icon.textContent = node.data.type === 'folder' ? '▰' : '▤'

      const label = document.createElement('span')
      label.className = 'custom-tree-drag-preview__label'
      label.textContent = node.data.title || '未命名'

      preview.appendChild(icon)
      preview.appendChild(label)
      document.body.appendChild(preview)
      this.dragPreviewElement = preview
      event.dataTransfer.effectAllowed = 'move'
      // 将卡片放在指针上方，避免遮住节点的子级高亮或同级插入线。
      event.dataTransfer.setDragImage(preview, 16, 42)
    },
    handleNodeDragEnd () {
      this.removeDragPreview()
    },
    removeDragPreview () {
      if (this.dragPreviewElement && this.dragPreviewElement.parentNode) {
        this.dragPreviewElement.parentNode.removeChild(this.dragPreviewElement)
      }
      this.dragPreviewElement = null
    },
    handleNodeClick (data) {
      if (data.isCreating || String(data.id) === String(this.deletingNodeId)) return
      if (data.type === 'folder') {
        this.$emit('toggle-folder', data.id)
        return
      }
      this.$emit('select-doc', data.id)
    },
    handleExpand (data) {
      this.$emit('expand', data.id, true)
    },
    handleCollapse (data) {
      this.$emit('expand', data.id, false)
    },
    allowDrag (node) {
      const data = node && node.data
      return !!data &&
        !data.isCreating &&
        !this.creating &&
        this.movingNodeId == null &&
        String(data.id) !== String(this.deletingNodeId)
    },
    allowDrop (draggingNode, dropNode) {
      if (!draggingNode || !dropNode || !dropNode.data || dropNode.data.isCreating) return false
      return String(draggingNode.data.id) !== String(dropNode.data.id)
    },
    handleNodeDrop (draggingNode, dropNode, dropType) {
      this.removeDragPreview()
      if (!draggingNode || !dropNode) return
      this.$emit('move-node', {
        source: draggingNode.data,
        target: dropNode.data,
        dropType
      })
    },
    handleCreateCommand (kind) {
      this.startRootCreate(kind)
    },
    startRootCreate (kind) {
      this.creatingState = { targetId: null, kind }
      this.creatingTitle = ''
      this.$nextTick(() => {
        const input = this.$refs.createInput
        if (input) input.focus()
      })
    },
    handleNodeCommand (command, data) {
      if (command === 'delete') {
        this.$emit('delete-node', data)
        return
      }
      this.creatingState = { targetId: data.id, kind: command }
      this.creatingTitle = ''
      this.$emit('expand', data.id, true)
      this.$nextTick(() => {
        const treeNode = this.$refs.tree && this.$refs.tree.getNode(data.id)
        if (treeNode) treeNode.expanded = true
        const input = this.$refs.nestedCreateInput
        const targetInput = Array.isArray(input) ? input[input.length - 1] : input
        if (targetInput) targetInput.focus()
      })
    },
    insertCreatingNode (nodes, targetId, draft) {
      return nodes.map(node => {
        const children = this.insertCreatingNode(node.children || [], targetId, draft)
        if (String(node.id) === String(targetId)) children.unshift(draft)
        return { ...node, children }
      })
    },
    getNodeLevel (id, nodes = this.treeData, level = 1) {
      for (const node of nodes) {
        if (String(node.id) === String(id)) return level
        if (node.children && node.children.length) {
          const found = this.getNodeLevel(id, node.children, level + 1)
          if (found) return found
        }
      }
      return level
    },
    confirmCreate () {
      if (this.creating) return
      const title = String(this.creatingTitle || '').trim()
      if (!title) {
        this.$message.warning('请输入名称')
        return
      }
      if (!this.creatingState) return
      this.$emit('create', {
        targetId: this.creatingState.targetId,
        kind: this.creatingState.kind,
        title
      })
    },
    finishCreate () {
      this.creatingState = null
      this.creatingTitle = ''
    },
    focusCreateInput () {
      this.$nextTick(() => {
        const input = this.creatingState && this.creatingState.targetId == null
          ? this.$refs.createInput
          : this.$refs.nestedCreateInput
        const targetInput = Array.isArray(input) ? input[input.length - 1] : input
        if (targetInput) targetInput.focus()
      })
    },
    cancelCreate () {
      if (this.creating) return
      this.creatingState = null
      this.creatingTitle = ''
    }
  }
}
</script>

<style lang="scss" scoped>
.custom-doc-tree {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.tree-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 8px 10px;
  flex: 0 0 auto;
}

.search-trigger {
  flex: 1 1 auto;
  min-width: 0;
  height: 38px;
  padding: 0 10px;
  border: 0;
  border-radius: 9px;
  background: #f6f7f9;
  color: #a5adba;
  display: flex;
  align-items: center;
  gap: 8px;
  text-align: left;
  cursor: pointer;
  transition: background .16s ease, box-shadow .16s ease;
}

.search-trigger:hover {
  background: #f0f2f5;
}

.search-trigger:focus-visible {
  outline: 0;
  box-shadow: 0 0 0 3px rgba(22, 119, 255, .12);
}

.search-icon {
  width: 17px;
  height: 17px;
  flex: 0 0 17px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
}

.search-placeholder {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  color: #8d95a2;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.search-trigger kbd {
  flex: 0 0 auto;
  border: 0;
  color: #a7adb8;
  background: transparent;
  font-family: inherit;
  font-size: 12px;
  font-weight: 400;
  white-space: nowrap;
}

.create-btn {
  width: 38px;
  height: 38px;
  padding: 0;
  border: 1px solid #eceef2;
  border-radius: 9px;
  background: #fff;
  color: #4b5563;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background .16s ease, border-color .16s ease;
}

.create-btn:hover,
.create-btn:focus-visible {
  border-color: #dce1e8;
  outline: 0;
  background: #f3f5f8;
}

.create-btn:disabled {
  cursor: wait;
  opacity: .55;
}

.create-btn svg {
  width: 20px;
  height: 20px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
}

.tree-body {
  flex: 1 1 auto;
  min-height: 0;
  overflow: auto;
  padding: 4px 6px 96px;
  scrollbar-gutter: stable;
  overscroll-behavior: contain;
}

.empty-actions {
  display: flex;
  gap: 8px;
  justify-content: center;
  margin-top: 4px;
}

.custom-node {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
  padding-right: 4px;
  height: 34px;
  transition: opacity .18s ease, transform .18s ease, background-color .18s ease;
}

.node-icon {
  flex: 0 0 auto;
  width: 17px;
  height: 17px;
  fill: none;
  stroke: #7d8694;
  stroke-width: 1.65;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.custom-node.is-folder .node-icon {
  stroke: #788290;
}

.custom-node.is-doc .node-icon {
  stroke: #87909d;
}

.custom-node.is-active {
  color: #1f2937;
  font-weight: 600;
}

.custom-node.is-creating {
  gap: 6px;
  padding-right: 4px;
  animation: tree-row-enter .2s ease-out both;
}

.custom-node.is-deleting {
  pointer-events: none;
  opacity: .42;
  transform: translateX(-5px);
}
.custom-node.is-moving {
  pointer-events: none;
  opacity: .62;
}

.custom-node.is-creating ::v-deep .nested-create-input {
  flex: 1;
  min-width: 0;
}

.custom-node.is-creating ::v-deep .nested-create-input .el-input__inner {
  height: 28px;
  line-height: 28px;
  padding: 0 8px;
  border-radius: 6px;
}

.node-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  color: #303133;
}

.node-actions {
  flex: 0 0 auto;
  opacity: 0;
  transition: opacity .15s ease;
}

.custom-node:hover .node-actions,
.custom-node.is-active .node-actions {
  opacity: 1;
}

.node-more {
  padding: 4px;
  border-radius: 4px;
  color: #909399;
  cursor: pointer;
}

.node-more:hover {
  background: #eef1f6;
  color: #303133;
}

.node-pending {
  display: inline-flex;
  padding: 4px;
  color: #909399;
}

.create-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 36px;
  padding: 2px 10px 6px;
  animation: tree-row-enter .2s ease-out both;
}

.create-row.root-create {
  margin: 0 8px 4px;
  padding: 6px 8px;
  border-radius: 8px;
  background: #f8f9fb;
}

.create-row ::v-deep .el-input {
  flex: 1;
  min-width: 0;
}

.create-row ::v-deep .el-input__inner {
  height: 28px;
  line-height: 28px;
  border-radius: 6px;
  padding: 0 8px;
}

.create-ok,
.create-cancel {
  width: 26px;
  height: 26px;
  border: 0;
  border-radius: 6px;
  background: #f0f2f5;
  color: #606266;
  cursor: pointer;
  flex: 0 0 26px;
}

.create-ok {
  color: #0f9f5f;
}

.create-ok:hover,
.create-cancel:hover {
  background: #e4e7ed;
}

.create-ok:disabled,
.create-cancel:disabled {
  cursor: wait;
  opacity: .62;
}

@keyframes tree-row-enter {
  from {
    opacity: 0;
    transform: translateY(-5px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (prefers-reduced-motion: reduce) {
  .custom-node,
  .create-row,
  .custom-node.is-creating {
    animation: none;
    transition: none;
  }
}

::v-deep .el-tree-node__content {
  height: 34px;
  border-radius: 7px;
}

::v-deep .el-tree-node__content:hover {
  background: #f5f7fa;
}

::v-deep .el-tree--highlight-current .el-tree-node.is-current > .el-tree-node__content {
  background: #eef0f3;
}

::v-deep .el-tree-node__content > .el-tree-node__expand-icon {
  cursor: grab;
}

::v-deep .el-tree-node.is-drop-inner > .el-tree-node__content {
  background: #e8f2ff;
  box-shadow: inset 0 0 0 1px rgba(22, 119, 255, .35);
}

::v-deep .el-tree-node.is-dragging > .el-tree-node__content {
  opacity: .32;
}

::v-deep .el-tree__drop-indicator {
  height: 2px;
  border-radius: 2px;
  background: #1677ff;
  box-shadow: 0 0 0 1px rgba(255,255,255,.9), 0 1px 4px rgba(22,119,255,.35);
}

::v-deep .el-empty {
  padding: 40px 12px;
}

::v-deep .el-empty__description {
  margin-top: 8px;
  font-size: 13px;
  color: #909399;
}
</style>

<style lang="scss">
.custom-tree-drag-preview {
  position: fixed;
  z-index: 99999;
  top: 0;
  left: -10000px;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  width: 168px;
  height: 34px;
  padding: 0 12px;
  border: 1px solid rgba(22, 119, 255, .24);
  border-radius: 7px;
  background: rgba(255, 255, 255, .96);
  color: #303744;
  box-shadow: 0 5px 16px rgba(31, 41, 55, .16);
  font-size: 13px;
  line-height: 34px;
  pointer-events: none;
}

.custom-tree-drag-preview__icon {
  flex: 0 0 auto;
  color: #788290;
  font-size: 12px;
  line-height: 1;
}

.custom-tree-drag-preview__icon.is-folder {
  color: #c18a2d;
}

.custom-tree-drag-preview__label {
  min-width: 0;
  max-width: 136px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
