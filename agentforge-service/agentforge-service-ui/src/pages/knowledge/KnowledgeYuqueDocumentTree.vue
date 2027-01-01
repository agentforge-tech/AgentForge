<template>
  <div class="knowledge-tree">
    <div class="button-group">
      <el-button
          type="primary"
          plain
          size="small"
          @click="handleAddMonitor"
          :disabled="!manualCheckedNodes.length"
      >
        设置目录自动同步
      </el-button>
      <el-button
          size="small"
          @click="handleCopyMarkdown"
          :disabled="!selectedDocumentIds.length"
      >
        复制 Markdown
      </el-button>
      <el-button
          size="small"
          @click="handleViewDocumentContent"
          :disabled="!selectedDocumentIds.length"
      >
        查看内容
      </el-button>
    </div>
    <!-- 搜索框 -->
    <div class="search-group" style="margin-bottom: 15px; display: flex; gap: 10px; align-items: center;">
      <el-input
          v-model="searchText"
          placeholder="搜索已同步文档标题"
          size="small"
          style="flex: 1;"
      ></el-input>
      <el-button
          type="primary"
          size="small"
          @click="search"
      >
        搜索
      </el-button>
      <el-button
          type="default"
          size="small"
          @click="resetSearch"
      >
        重置
      </el-button>
    </div>

    <el-tree
        ref="tree"
        :data="displayTreeData"
        :props="defaultProps"
        node-key="documentId"
        show-checkbox
        :expand-on-click-node="false"
        @check-change="handleNodeChange"
        @node-click="handleNodeClick"
        @check="handleCheck"
    >
      <template #default="{ node, data }">
        <span :class="['custom-node', ['TITLE', 'DIR'].includes(data.type) ? 'is-folder' : 'is-doc']">
          <i :class="['TITLE', 'DIR'].includes(data.type) ? 'el-icon-folder' : 'el-icon-document'"></i>
          {{ node.label }}
          <span
              v-if="data.synced && data.type === 'DOC'"
              class="synced-dot"
              title="已同步"
          ></span>
          <!--              v-if="data.monitor"-->
          <i
              v-if="data.monitor"
              class="el-icon-view monitor-icon"
              title="监控中"
              @click.stop="handleRemoveMonitor(data)"
          ></i>
        </span>
      </template>
    </el-tree>
    <el-dialog
        title="当前同步内容"
        :visible.sync="contentDialogVisible"
        width="70%"
        top="6vh"
    >
      <div v-loading="contentDialogLoading" class="document-content-dialog">
        <div class="detail-meta">
          <div class="detail-meta__item">
            <span class="detail-meta__label">文档标题：</span>
            <span>{{ documentContentDetail.title || '-' }}</span>
          </div>
          <div class="detail-meta__item">
            <span class="detail-meta__label">来源链接：</span>
            <a
                v-if="documentContentDetail.visitUrl"
                :href="documentContentDetail.visitUrl"
                target="_blank"
                rel="noopener noreferrer"
                class="detail-link"
            >
              {{ documentContentDetail.visitUrl }}
            </a>
            <span v-else>-</span>
          </div>
        </div>
        <div class="detail-content-shell" :class="{ 'with-outline': outlineItems.length > 0 }">
          <div v-if="outlineItems.length > 0" class="detail-outline-sidebar">
            <div class="outline-header">
              <span>内容导航</span>
              <span class="outline-tip">基于 Markdown 标题</span>
            </div>
            <div class="outline-list">
              <button
                  v-for="item in outlineItems"
                  :key="item.key"
                  :ref="`outlineItem-${item.key}`"
                  type="button"
                  class="outline-item"
                  :class="[
                    `level-${item.level}`,
                    { 'is-active': activeOutlineKey === item.key }
                  ]"
                  @click="scrollToOutline(item)"
              >
                <span class="outline-item__text" :class="{ 'is-bold': activeOutlineKey === item.key }">{{ item.text }}</span>
              </button>
            </div>
          </div>
          <div ref="detailContent" class="detail-content" @scroll="handleDetailScroll">
            <markdown-renderer
                v-if="documentContentDetail.content"
                :content="documentContentDetail.content"
            />
            <el-empty v-else description="当前文档暂无同步内容" />
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { addMonitorSync, removeMonitorSync, getCombinedMarkdownContent, getKnowledgeDocumentContentDetail } from '../../api/knowledgebaseApi'
import MarkdownRenderer from '../../components/MarkdownView.vue'

export default {
  name: 'KnowledgeYuqueTree',
  components: {
    MarkdownRenderer
  },
  props: {
    treeData: {
      type: Array,
      required: true,
      default: () => []
    },
    knowledgeBaseId: {
      type: [Number, String],
      required: true
    }
  },
  data() {
    return {
      defaultProps: {
        children: 'children',
        label: 'title'
      },
      displayTreeData: [],
      originalTreeData: [],
      checkedNodes: [],
      searchText: '',
      allSingleClickNodes: [],
      manualCheckedNodes: [],
      contentDialogVisible: false,
      contentDialogLoading: false,
      activeOutlineKey: '',
      scrollTimer: null,
      documentContentDetail: {
        title: '',
        content: '',
        visitUrl: ''
      }
    };
  },
  computed: {
    selectedDocumentIds() {
      return this.allSingleClickNodes
        .filter(node => node.type === 'DOC' && node.documentId && node.documentId !== -1)
        .map(node => node.documentId)
    },
    outlineItems() {
      const lines = (this.documentContentDetail.content || '').split('\n')
      const items = []
      let inFenceBlock = false
      let fenceMarker = ''

      lines.forEach((line, index) => {
        const trimmedLine = line.trim()
        const fenceMatch = trimmedLine.match(/^(```+|~~~+)/)
        if (fenceMatch) {
          const currentMarker = fenceMatch[1][0]
          if (!inFenceBlock) {
            inFenceBlock = true
            fenceMarker = currentMarker
          } else if (fenceMarker === currentMarker) {
            inFenceBlock = false
            fenceMarker = ''
          }
          return
        }

        if (inFenceBlock) {
          return
        }

        const match = line.match(/^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$/)
        if (!match) {
          return
        }

        const text = match[2].trim()
        if (!text) {
          return
        }

        items.push({
          key: `doc-outline-${items.length}-${index}`,
          level: match[1].length,
          text,
          lineIndex: index,
          outlineIndex: items.length
        })
      })

      return items
    }
  },
  watch: {
    treeData: {
      immediate: true,
      handler(newVal) {
        if (newVal) {
          this.displayTreeData = JSON.parse(JSON.stringify(newVal));
          this.originalTreeData = JSON.parse(JSON.stringify(newVal));
          this.allSingleClickNodes = []
          this.manualCheckedNodes = []
        }
      }
    },
    knowledgeBaseId: {
      immediate: true,
      handler(newVal) {
        if (newVal) {
          this.knowledgeBaseId = newVal
        }
      }
    },
    contentDialogVisible(visible) {
      if (!visible) {
        this.activeOutlineKey = ''
        return
      }

      this.$nextTick(() => {
        this.syncOutlineHeadingTargets()
      })
    },
    'documentContentDetail.content'() {
      this.$nextTick(() => {
        this.syncOutlineHeadingTargets()
      })
    },
    outlineItems() {
      this.$nextTick(() => {
        this.syncOutlineHeadingTargets()
      })
    }
  },
  beforeDestroy() {
    if (this.scrollTimer) {
      clearTimeout(this.scrollTimer)
    }
  },
  methods: {
    handleCheck(checkedNode, checkedStatus) {
      this.allSingleClickNodes = checkedStatus.checkedNodes || [];
      const isCurrentNodeChecked = (checkedStatus.checkedKeys || []).includes(checkedNode.documentId)
      const existingIndex = this.manualCheckedNodes.findIndex(node => node.documentId === checkedNode.documentId)

      if (isCurrentNodeChecked) {
        if (existingIndex === -1) {
          this.manualCheckedNodes.push(checkedNode)
        } else {
          this.$set(this.manualCheckedNodes, existingIndex, checkedNode)
        }
      } else if (existingIndex !== -1) {
        this.manualCheckedNodes.splice(existingIndex, 1)
      }
      // 通知父组件选中的所有节点
      this.$emit('checked-change', checkedStatus.checkedKeys);
    },

    handleNodeClick(data, node) {
      if (data.type === 'DOC' && data.jumpUrl) {
        window.open(data.jumpUrl, '_blank');
      } else if (['TITLE', 'DIR'].includes(data.type)) {
        this.$message.info('这是一个文件夹，无法直接跳转');
      }
    },
    handleNodeChange(p1, p2, p3) {
      // console.log("p1:", p1, ", p2:", p2, ", p3:", p3)
    },
    search() {
      if (!this.searchText.trim()) {
        this.displayTreeData = [...this.originalTreeData];
        return;
      }

      const filterTree = (nodes) => {
        if (!nodes) return [];

        const result = [];
        for (const node of nodes) {
          // Check if current node matches
          const isNodeMatch = node.title.toLowerCase().includes(this.searchText.toLowerCase());

          // If current node matches, include it with all its children
          if (isNodeMatch) {
            const newNode = { ...node, children: JSON.parse(JSON.stringify(node.children)) };
            result.push(newNode);
            continue;
          }

          // Recursively check children
          const childrenResult = filterTree(node.children);
          const hasMatchingChildren = childrenResult.length > 0;

          // If children match, include current node with only matching subtree
          if (hasMatchingChildren) {
            const newNode = { ...node, children: childrenResult };
            result.push(newNode);
          }
        }

        return result;
      };

      this.displayTreeData = filterTree(this.originalTreeData);

      if (this.displayTreeData.length === 0) {
        this.$message.info('没有找到匹配的内容');
      } else {
        this.expandMatchedNodes();
      }
    },

    expandMatchedNodes() {
      this.$nextTick(() => {
        if (!this.$refs.tree || !this.$refs.tree.store) return;

        const expandAll = (node) => {
          try {
            // Try both possible keys
            const key = node.documentId || node.uuid;
            if (key && this.$refs.tree.store.nodesMap[key]) {
              this.$refs.tree.store.nodesMap[key].expanded = true;

              // Expand children if they exist
              if (node.children && node.children.length > 0) {
                node.children.forEach(child => expandAll(child));
              }
            }
          } catch (e) {
            console.warn('Error expanding node:', e);
          }
        };

        if (this.displayTreeData && this.displayTreeData.length > 0) {
          this.displayTreeData.forEach(root => expandAll(root));
        }
      });
    },


    resetSearch() {
      this.searchText = '';
      this.displayTreeData = JSON.parse(JSON.stringify(this.originalTreeData));
    },

    handleAddMonitor() {
      if (!this.manualCheckedNodes.length) {
        this.$message.warning('请先选择要监控的节点');
        return;
      }
      const selectedNodeNames = this.manualCheckedNodes
          .slice(0, 3)
          .map(node => node.title)
          .join('、');
      const displayText = this.manualCheckedNodes.length > 3
          ? `${selectedNodeNames} 等 ${this.manualCheckedNodes.length} 个节点`
          : selectedNodeNames;

      this.$confirm(
          `是否自动监控同步名称为\n\n${displayText}` + `目录下的所有文档？`,
          '提示',
          {
            confirmButtonText: '确定',
            cancelButtonText: '取消',
            type: 'warning',
          }
      ).then(() => {
        let uuids = this.manualCheckedNodes.map(node => node.uuid)
        let form = {
          knowledgeBaseId: this.knowledgeBaseId,
          uuids: uuids,
        }
        addMonitorSync(form).then(response => {
          this.$message.success('监控设置成功');
          // 触发自定义事件，通知父组件刷新
          this.$emit('monitor-added');
        }).catch(error => {
          console.error('Error handleAddMonitor', error);
          this.$message.error(error.message || '监控设置失败');
        });
      })
    },
    // 新增删除监控方法
    handleRemoveMonitor(nodeData) {
      // console.log("handleRemoveMonitor nodeData:", nodeData)
      if (!nodeData.uuid) {
        this.$message.warning('该节点没有监控记录');
        return;
      }

      this.$confirm(
          `确定要删除对文档 "${nodeData.title}" 的监控吗？`,
          '删除监控确认',
          {
            confirmButtonText: '确定',
            cancelButtonText: '取消',
            type: 'warning',
          }
      ).then(() => {
        removeMonitorSync({
          knowledgeBaseId: this.knowledgeBaseId,
          uuid: nodeData.uuid
        }).then(response => {
          this.$message.success('监控删除成功');
          // 关闭掉当前点击节点的监控按钮
          nodeData.monitor = false;
        }).catch(error => {
          console.error('Error removing monitor', error);
          this.$message.error(error.message || '监控删除失败');
        });
      }).catch(() => {
        // 用户取消操作
      });
    },
    handleCopyMarkdown() {
      if (!this.selectedDocumentIds.length) {
        this.$message.warning('请先选择要复制的文档');
        return;
      }

      // 构建表单
      const requestData = {
        knowledgeBaseId: this.knowledgeBaseId,
        documentIds: this.selectedDocumentIds
      };

      // console.log("requestData: ", requestData);

      // 加载中
      const loading = this.$loading({
        lock: true,
        text: '正在生成Markdown内容...',
        spinner: 'el-icon-loading',
        background: 'rgba(0, 0, 0, 0.7)'
      });

      // 调用合并接口
      getCombinedMarkdownContent(requestData)
        .then(response => {
          if (response.data) {
            this.copyToClipboard(response.data);
          } else {
            this.$message.warning('没有获取到可复制的内容');
          }
        })
        .catch(error => {
          console.error('Error getting combined markdown:', error);
          this.$message.error(error.message || '获取Markdown内容失败');
        })
        .finally(() => {
          loading.close();
        });
    },
    // 新增的复制方法，包含现代API和传统fallback
    copyToClipboard(text) {
      // 方法1: 使用现代Clipboard API
      if (navigator.clipboard) {
        navigator.clipboard.writeText(text)
          .then(() => {
            this.$message.success('Markdown内容已复制到剪贴板');
          })
          .catch(err => {
            console.error('Clipboard API failed, trying fallback:', err);
            this.useFallbackCopy(text);
          });
      }
      // 方法2: 直接使用fallback
      else {
        this.useFallbackCopy(text);
      }
    },

    // 传统复制方法作为fallback
    useFallbackCopy(text) {
      try {
        const textarea = document.createElement('textarea');
        textarea.value = text;
        textarea.style.position = 'fixed';  // 防止页面滚动
        document.body.appendChild(textarea);
        textarea.select();

        const successful = document.execCommand('copy');
        document.body.removeChild(textarea);

        if (successful) {
          this.$message.success('Markdown内容已复制到剪贴板');
        } else {
          throw new Error('Fallback copy failed');
        }
      } catch (err) {
        console.error('Fallback copy error:', err);
        this.$message.error('复制失败，请手动选择文本后复制');
        // 可选: 自动选中文本让用户可以手动复制
        this.showTextForManualCopy(text);
      }
    },

    // 可选: 显示文本让用户可以手动复制
    showTextForManualCopy(text) {
      // 这里可以实现一个模态框显示文本内容
      // 或者创建一个临时的可见textarea
      const textarea = document.createElement('textarea');
      textarea.value = text;
      textarea.style.position = 'fixed';
      textarea.style.top = '50%';
      textarea.style.left = '50%';
      textarea.style.transform = 'translate(-50%, -50%)';
      textarea.style.width = '80%';
      textarea.style.height = '200px';
      document.body.appendChild(textarea);
      textarea.select();

      // 点击其他地方移除textarea
      const clickHandler = () => {
        document.body.removeChild(textarea);
        document.removeEventListener('click', clickHandler);
      };
      document.addEventListener('click', clickHandler);
    },
    handleViewDocumentContent() {
      if (!this.selectedDocumentIds.length) {
        this.$message.warning('请先选择要查看的文档');
        return;
      }

      this.contentDialogVisible = true;
      this.contentDialogLoading = true;

      getKnowledgeDocumentContentDetail({
        knowledgeBaseId: this.knowledgeBaseId,
        documentIds: this.selectedDocumentIds
      }).then(response => {
        this.documentContentDetail = response.data || {
          title: '',
          content: '',
          visitUrl: ''
        };
      }).catch(error => {
        console.error('Error getting document content detail:', error);
        this.$message.error(error.message || '获取文档内容详情失败');
      }).finally(() => {
        this.contentDialogLoading = false;
      });
    },
    syncOutlineHeadingTargets() {
      if (!this.contentDialogVisible) {
        return
      }

      if (!this.outlineItems.length) {
        this.activeOutlineKey = ''
        return
      }

      const container = this.$refs.detailContent
      if (!container) {
        return
      }

      const headings = container.querySelectorAll('.markdown-body h1, .markdown-body h2, .markdown-body h3, .markdown-body h4, .markdown-body h5, .markdown-body h6')
      this.outlineItems.forEach((item, index) => {
        const heading = headings[index]
        if (heading) {
          heading.setAttribute('data-outline-key', item.key)
        }
      })

      this.activeOutlineKey = this.outlineItems[0]?.key || ''
      this.ensureActiveOutlineVisible()
    },
    handleDetailScroll() {
      this.throttleScroll(() => {
        this.syncOutlineFromContentScroll()
      })
    },
    syncOutlineFromContentScroll() {
      const container = this.$refs.detailContent
      if (!container || !this.outlineItems.length) {
        return
      }

      const headings = Array.from(
        container.querySelectorAll('.markdown-body h1, .markdown-body h2, .markdown-body h3, .markdown-body h4, .markdown-body h5, .markdown-body h6')
      )

      if (!headings.length) {
        this.activeOutlineKey = this.outlineItems[0]?.key || ''
        return
      }

      const scrollTop = container.scrollTop
      const threshold = 24
      let activeKey = this.outlineItems[0].key

      headings.forEach((heading) => {
        const key = heading.getAttribute('data-outline-key')
        if (!key) {
          return
        }

        if (heading.offsetTop - threshold <= scrollTop) {
          activeKey = key
        }
      })

      this.activeOutlineKey = activeKey
      this.ensureActiveOutlineVisible()
    },
    scrollToOutline(item) {
      this.activeOutlineKey = item.key

      const container = this.$refs.detailContent
      if (!container) {
        return
      }

      const target = container.querySelector(`[data-outline-key="${item.key}"]`)
      if (!target) {
        return
      }

      container.scrollTo({
        top: Math.max(0, target.offsetTop - 12),
        behavior: 'smooth'
      })

      this.ensureActiveOutlineVisible()
    },
    ensureActiveOutlineVisible() {
      const outlineList = this.$el?.querySelector('.detail-outline-sidebar .outline-list')
      const outlineItemRef = this.$refs[`outlineItem-${this.activeOutlineKey}`]
      const activeItem = Array.isArray(outlineItemRef) ? outlineItemRef[0] : outlineItemRef

      if (!outlineList || !activeItem) {
        return
      }

      const itemTop = activeItem.offsetTop
      const itemBottom = itemTop + activeItem.offsetHeight
      const viewTop = outlineList.scrollTop
      const viewBottom = viewTop + outlineList.clientHeight
      const padding = 12

      if (itemTop < viewTop + padding) {
        outlineList.scrollTo({
          top: Math.max(0, itemTop - padding),
          behavior: 'smooth'
        })
      } else if (itemBottom > viewBottom - padding) {
        outlineList.scrollTo({
          top: itemBottom - outlineList.clientHeight + padding,
          behavior: 'smooth'
        })
      }
    },
    throttleScroll(callback) {
      if (this.scrollTimer) {
        return
      }

      this.scrollTimer = setTimeout(() => {
        callback()
        this.scrollTimer = null
      }, 50)
    }
  }
}
</script>

<style scoped>
.tree-actions {
  display: flex;
  gap: 8px;
}

.custom-node {
  font-size: 12px;
  padding: 0 2px;
  cursor: pointer;
  line-height: 1.4;
}

.is-folder {
  font-weight: bold;
  color: #409EFF;
}

.is-doc {
  color: #67C23A;
}
.is-doc:hover {
  text-decoration: underline;
}

.sync-progress {
  margin: 12px 0;
  padding: 12px;
  border: 1px solid #ebeef5;
  border-radius: 4px;
  background-color: #f5f7fa;
}

.progress-details {
  display: flex;
  justify-content: space-between;
  margin-top: 8px;
  font-size: 11px;
  color: #606266;
  gap: 10px;
  flex-wrap: wrap;
}

.synced-dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: linear-gradient(135deg, #409EFF 0%, #79bbff 100%);
  box-shadow: 0 0 6px rgba(64, 158, 255, 0.3);
  margin-left: 6px;
  vertical-align: middle;
  position: relative;
  animation: pulse 1.5s infinite;
}

@keyframes pulse {
  0% { opacity: 0.6; transform: scale(0.95); }
  50% { opacity: 1; transform: scale(1.05); }
  100% { opacity: 0.6; transform: scale(0.95); }
}

.synced-dot:hover::after {
  content: '已同步';
  position: absolute;
  left: 100%;
  top: 50%;
  transform: translateY(-50%);
  margin-left: 5px;
  padding: 2px 6px;
  background: #333;
  color: white;
  border-radius: 4px;
  font-size: 12px;
  white-space: nowrap;
  z-index: 10;
}

.monitor-icon {
  margin-left: 4px;
  color: #8FBC8F;
  font-size: 12px;
  vertical-align: middle;
  cursor: pointer; /* 将默认的cursor改为pointer，表示可点击 */
}

.document-content-dialog {
  min-height: 240px;
}

.detail-content-shell {
  display: flex;
  gap: 12px;
  min-height: 0;
}

.detail-outline-sidebar {
  width: 210px;
  max-height: 280px;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  align-self: flex-start;
  position: sticky;
  top: 0;
  border: 1px solid #e4ebf5;
  border-radius: 10px;
  background: #fafcff;
  overflow: hidden;
}

.outline-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid #e4ebf5;
  background: #f8fafd;
  font-weight: 500;
  font-size: 12px;
  color: #334155;
}

.outline-tip {
  font-size: 10px;
  color: #94a3b8;
  font-weight: 400;
}

.outline-list {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 8px;
}

.outline-item {
  width: 100%;
  display: flex;
  align-items: center;
  padding: 6px 8px;
  margin-bottom: 4px;
  border: 1px solid transparent;
  border-radius: 6px;
  background: transparent;
  color: #475569;
  cursor: pointer;
  text-align: left;
  transition: all 0.2s ease;
}

.outline-item:hover {
  background: rgba(64, 158, 255, 0.06);
  border-color: rgba(64, 158, 255, 0.12);
  color: #2563eb;
}

.outline-item.is-active {
  background: rgba(64, 158, 255, 0.1);
  border-color: rgba(64, 158, 255, 0.18);
  color: #2563eb;
}

.outline-item.level-2 {
  padding-left: 16px;
}

.outline-item.level-3 {
  padding-left: 24px;
}

.outline-item.level-4,
.outline-item.level-5,
.outline-item.level-6 {
  padding-left: 32px;
}

.outline-item__text {
  min-width: 0;
  flex: 1;
  font-size: 11px;
  font-weight: 500;
  color: inherit;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.outline-item__text.is-bold {
  font-weight: 700;
}

.detail-meta {
  margin-bottom: 16px;
  padding: 12px 14px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  background: #fafafa;
}

.detail-meta__item {
  line-height: 1.8;
  word-break: break-all;
}

.detail-meta__label {
  color: #606266;
  font-weight: 600;
}

.detail-link {
  color: #409EFF;
  text-decoration: none;
}

.detail-link:hover {
  text-decoration: underline;
}

.detail-content {
  max-height: 60vh;
  overflow: auto;
  padding: 8px 4px;
  flex: 1;
  min-width: 0;
}

@media (max-width: 1200px) {
  .detail-content-shell {
    flex-direction: column;
  }

  .detail-outline-sidebar {
    width: 100%;
    max-height: 180px;
    position: static;
  }
}

.button-group {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-bottom: 10px;
}

::v-deep .button-group .el-button,
::v-deep .search-group .el-button {
  margin: 0;
  border-radius: 7px;
  font-size: 12px;
  padding: 8px;
}

::v-deep .search-group {
  margin-bottom: 12px !important;
  gap: 8px !important;
}

::v-deep .search-group .el-input__inner {
  height: 32px;
  line-height: 32px;
  font-size: 12px;
}

::v-deep .el-tree-node__content {
  height: 30px;
}

::v-deep .el-tree-node__expand-icon,
::v-deep .el-checkbox {
  font-size: 12px;
}

</style>

<style>
body[data-theme='dark'] .document-content-dialog .detail-meta {
  background: rgba(15, 23, 42, 0.88);
  border: 1px solid rgba(148, 163, 184, 0.18);
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.28);
}

body[data-theme='dark'] .document-content-dialog .detail-meta__item {
  color: #e5e7eb;
}

body[data-theme='dark'] .document-content-dialog .detail-meta__label {
  color: #94a3b8;
  font-weight: 600;
}

body[data-theme='dark'] .document-content-dialog .detail-meta__item span:not(.detail-meta__label) {
  color: #e5e7eb;
}

body[data-theme='dark'] .document-content-dialog .detail-link {
  color: #60a5fa;
  text-decoration: none;
  transition: color 0.2s ease, text-decoration-color 0.2s ease;
}

body[data-theme='dark'] .document-content-dialog .detail-link:hover,
body[data-theme='dark'] .document-content-dialog .detail-link:focus {
  color: #93c5fd;
  text-decoration: underline;
}
</style>
