<template>
  <div class="knowledge-tree">
    <div class="tree-actions">
      <div class="button-group">
        <el-button size="small" @click="selectAll">全选</el-button>
        <el-button size="small" @click="deselectAll">清空选择</el-button>
        <el-button size="small" @click="selectAllUnsynced">全选未同步</el-button>
        <el-button
            size="small"
            @click="filterSelectedUnsynced"
            :disabled="!hasSelectedDocument"
        >
          保留未同步项
        </el-button>
      </div>
      <div class="button-group">
        <el-button
            size="small"
            type="primary"
            @click="confirmFullSync"
            :loading="isFullSyncing"
        >
          同步全部
        </el-button>
        <el-button
            size="small"
            type="primary"
            plain
            @click="confirmDirectorySync"
            :loading="isSyncing"
            :disabled="!hasSelectedDirectory"
        >
          同步所选目录
        </el-button>
        <el-button
            size="small"
            type="primary"
            plain
            @click="confirmDocumentSync"
            :loading="isSyncing"
            :disabled="!hasSelectedDocument"
        >
          同步所选文档
        </el-button>
      </div>
    </div>

    <!-- 同步进度条 -->
    <div v-if="syncProgress.visible" class="sync-progress">
      <el-progress
          :percentage="syncProgress.percentage"
          :status="syncProgress.status || undefined"
          :text-inside="true"
          :stroke-width="20"
      />
      <div class="progress-details">
        <span>已同步: {{ syncProgress.syncedDocuments }}/{{ syncProgress.totalDocuments }}</span>
        <span>状态: {{ syncProgress.statusText }}</span>
        <span>耗时: {{ formatElapsedTime(syncProgress.elapsedMillis) }}</span>
        <span>预计剩余: {{ syncProgress.estimatedRemaining }}</span>
      </div>
      <div v-if="syncProgress.errorMsg" class="progress-error">
        <el-tooltip :content="syncProgress.errorMsg" placement="top" :disabled="syncProgress.errorMsg.length <= 50">
          <span class="error-text">错误: {{ syncProgress.errorMsg.length > 50 ? syncProgress.errorMsg.substring(0, 50) + '...' : syncProgress.errorMsg }}</span>
        </el-tooltip>
      </div>
      <el-button
          size="small"
          @click="syncProgress.visible = false"
          style="margin-top: 10px;"
      >
        关闭
      </el-button>
    </div>

    <!-- 搜索框 -->
    <div class="search-group" style="margin-bottom: 15px; display: flex; gap: 10px; align-items: center;">
      <el-input
          v-model="searchText"
          placeholder="搜索语雀文档标题"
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
        :default-expanded-keys="defaultExpandedKeys"
        node-key="uuid"
        show-checkbox
        :expand-on-click-node="false"
        @node-click="handleNodeClick"
        @check="handleCheck"
    >
      <template #default="{ node, data }">
        <span :class="['custom-node', data.type === 'TITLE' ? 'is-folder' : 'is-doc']">
          <i :class="data.type === 'TITLE' ? 'el-icon-folder' : 'el-icon-document'"></i>
          {{ node.label }}
          <span
              v-if="data.synced && data.type === 'DOC'"
              class="synced-dot"
              title="已同步"
          ></span>
        </span>
      </template>
    </el-tree>
  </div>
</template>

<script>
import { syncKnowledge} from '../../api/knowledgebaseApi';
import { getSyncProgress } from '../../api/syncApi';

export default {
  name: 'KnowledgeTree',
  props: {
    treeData: {
      type: Array,
      required: true,
      default: () => []
    },
    knowledgeBaseId: {
      type: Number,
      required: true,
      default: () => []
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
      defaultExpandedKeys: [],
      checkedNodes: [],
      searchText: '',
      isSyncing: false,
      isFullSyncing: false,
      hasSelectedDirectory: false,
      syncProgress: {
        visible: false,
        percentage: 0,
        totalDocuments: 0,
        syncedDocuments: 0,
        status: '',
        statusText: '',
        elapsedMillis: 0,
        timer: null,
        startTime: null,
        estimatedRemaining: '计算中...',
        errorMsg: ''
      },
      selectUuids: [],
      hasSelectedDocument: false
    };
  },
  watch: {
    treeData: {
      immediate: true,
      handler(newVal) {
        if (newVal) {
          this.selectUuids = [];
          this.hasSelectedDirectory = false;
          this.hasSelectedDocument = false;
          this.displayTreeData = JSON.parse(JSON.stringify(newVal));
          this.originalTreeData = JSON.parse(JSON.stringify(newVal));
        }
      }
    }
  },
  methods: {

    handleCheck(checkedNode, checkedStatus) {
      // 选中的所有uuids
      console.log('handleCheck', checkedNode, checkedStatus);
      this.selectUuids = checkedStatus.checkedKeys;
      this.hasSelectedDirectory = checkedStatus.checkedNodes.length > 0 ? checkedStatus.checkedNodes[0].type === 'TITLE' || checkedStatus.checkedNodes[0].type === 'DOC' : false;
      this.hasSelectedDocument = checkedStatus.checkedNodes.length > 0;
    },

    handleNodeClick(data, node) {
      if (data.type === 'DOC' && data.jumpUrl) {
        window.open(data.jumpUrl, '_blank');
      } else if (data.type === 'TITLE') {
        this.$message.info('这是一个文件夹，无法直接跳转');
      }
    },

    selectAllUnsynced() {
      if (!this.$refs.tree) return;

      // First deselect all
      this.deselectAll();

      // Find all unsynced documents
      const findUnsyncedNodes = (nodes) => {
        let unsyncedNodes = [];
        nodes.forEach(node => {
          if (!node.synced) {
            unsyncedNodes.push(node);
          }
          if (node.children && node.children.length > 0) {
            unsyncedNodes = unsyncedNodes.concat(findUnsyncedNodes(node.children));
          }
        });
        return unsyncedNodes;
      };

      const unsyncedNodes = findUnsyncedNodes(this.displayTreeData);

      if (unsyncedNodes.length === 0) {
        this.$message.success('所有文档已同步，无需操作');
        return;
      }

      // Select all unsynced documents
      unsyncedNodes.forEach(node => {
        this.$refs.tree.setChecked(node.uuid, true);

        // 只展开少量父级文件夹，不重复添加展开节点
        if (this.defaultExpandedKeys.length < 10 && !this.defaultExpandedKeys.includes(node.parentUuid)) {
          this.defaultExpandedKeys.push(node.parentUuid);
        }
      });

      this.$message.success(`已勾选 ${unsyncedNodes.length} 个未同步文档`);

      // 更新选中状态 - 关键修复点
      this.hasSelectedDocument = unsyncedNodes.length > 0;
      this.hasSelectedDirectory = false; // 确保目录选择状态为false
      this.selectUuids = unsyncedNodes.map(node => node.uuid);
    },

    selectAll() {
      if (!this.$refs.tree) return;
      const selectAllNodes = (nodes) => {
        nodes.forEach(node => {
          this.$refs.tree.setChecked(node, true);
          if (node.children && node.children.length > 0) {
            selectAllNodes(node.children);
          }
        });
      };
      selectAllNodes(this.displayTreeData);
      this.handleCheck(null, {checkedKeys: this.$refs.tree.getCheckedKeys(), checkedNodes: this.$refs.tree.getCheckedNodes()});
    },

    deselectAll() {
      if (!this.$refs.tree) return;

      // 按钮禁用
      this.selectUuids = []
      this.hasSelectedDocument = false
      this.hasSelectedDirectory = false

      const deselectAllNodes = (nodes) => {
        nodes.forEach(node => {
          this.$refs.tree.setChecked(node, false);
          if (node.children && node.children.length > 0) {
            deselectAllNodes(node.children);
          }
        });
      };
      deselectAllNodes(this.displayTreeData);
    },

    search() {
      if (!this.searchText.trim()) {
        // 直接使用原始数据，不再使用JSON.parse/stringify
        this.displayTreeData = [...this.originalTreeData];
        return;
      }

      const filterTree = (nodes) => {
        if (!nodes) return [];

        const result = [];
        for (const node of nodes) {
          // 检查当前节点是否匹配
          const isNodeMatch = node.title.toLowerCase().includes(this.searchText.toLowerCase());

          // 如果当前节点匹配，包含其所有子节点
          if (isNodeMatch) {
            const newNode = { ...node, children: JSON.parse(JSON.stringify(node.children)) };
            result.push(newNode);
            continue;
          }

          // 递归检查子节点
          const childrenResult = filterTree(node.children);
          const hasMatchingChildren = childrenResult.length > 0;

          // 如果子节点有匹配的，保留当前节点及其匹配的子树
          if (hasMatchingChildren) {
            const newNode = { ...node, children: childrenResult };
            result.push(newNode);
          }
        }

        return result;
      };

      // 直接传入原始数据进行过滤
      this.displayTreeData = filterTree(this.originalTreeData);

      if (this.displayTreeData.length === 0) {
        this.$message.info('没有找到匹配的内容');
      } else {
        this.expandMatchedNodes();
      }
    },

    expandMatchedNodes() {
      this.$nextTick(() => {
        if (!this.$refs.tree) return;
        const expandAll = (node) => {
          this.$refs.tree.store.nodesMap[node.uuid].expanded = true;
          if (node.children && node.children.length > 0) {
            node.children.forEach(child => expandAll(child));
          }
        };
        this.displayTreeData.forEach(root => expandAll(root));
      });
    },

    resetSearch() {
      this.searchText = '';
      this.displayTreeData = JSON.parse(JSON.stringify(this.originalTreeData));
    },

    confirmFullSync() {
      this.$confirm('确定要开始全量同步吗? 这将覆盖现有数据', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        this.startFullSync();
      }).catch(() => {
        this.$message.info('已取消同步');
      });
    },

    async submitSync(syncType, syncConfig, label) {
      if (this.isSyncing || this.isFullSyncing) return
      const flag = syncType === 'FULL' ? 'isFullSyncing' : 'isSyncing'
      this[flag] = true
      try {
        const response = await syncKnowledge({targetKnowledgeId: this.knowledgeBaseId, syncType, syncConfig})
        this.$message.success(label + '任务已提交')
        this.startProgressMonitoring(response.data)
      } catch (error) {
        this.$message.error(error.message || label + '提交失败')
      } finally {
        this[flag] = false
      }
    },
    startFullSync() {
      return this.submitSync('FULL', undefined, '全量同步')
    },
    confirmDocumentSync() {
      if (!this.hasSelectedDocument) {
        this.$message.warning('您还未选择任何文档');
        return;
      }

      // 统计选中的节点数量
      const selectedDocsCount = this.$refs.tree.getCheckedNodes().length;


      this.$confirm(
          `确定要同步选中的 ${selectedDocsCount} 个文档吗？这将覆盖所选文档数据`,
          '提示',
          {
            confirmButtonText: '确定',
            cancelButtonText: '取消',
            type: 'warning'
          }
      ).then(() => {
        this.submitSync('DOCUMENT', {uuids: this.selectUuids}, '多选文档同步');
      }).catch(() => {
        this.$message.info('已取消同步');
      });
    },
    confirmDirectorySync() {
      const checkedNodes = this.$refs.tree.getCheckedNodes();
      console.log('confirmDirectorySync, checkedNodes:', checkedNodes);
      if (checkedNodes.length === 0) {
        this.$message.warning('请先选择要同步的目录');
        return;
      }
      const selectedNode = checkedNodes[0];
      if (!selectedNode.children || selectedNode.children.length === 0) {
        this.$message.warning('只能选择目录进行同步');
        return;
      }
      this.$confirm(`确定要同步目录"${selectedNode.title}"及其所有子文档吗？这将覆盖现有数据`, '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        this.submitSync('DIRECTORY', {uuid: selectedNode.uuid}, '目录同步');
      }).catch(() => {
        this.$message.info('已取消同步');
      });
    },

    // 开始进度监控
    startProgressMonitoring(syncRecordId) {
      // 先停止之前的定时器
      if (this.syncProgress.timer) {
        clearInterval(this.syncProgress.timer);
      }

      // 初始化进度条
      this.syncProgress = {
        visible: true,
        percentage: 0,
        totalDocuments: 0,
        syncedDocuments: 0,
        status: '',
        statusText: '初始化中...',
        elapsedMillis: 0,
        timer: null,
        startTime: new Date().getTime(), // 记录开始时间
        estimatedRemaining: '计算中...'
      };

      // 开始轮询进度
      this.syncProgress.timer = setInterval(() => {
        this.checkSyncProgress(syncRecordId);
      }, 2000);
    },

    // 检查同步进度
    async checkSyncProgress(syncRecordId) {
      try {
        const response = await getSyncProgress(syncRecordId);
        const { totalDocuments, syncedDocuments, status, elapsedMillis, errorMsg } = response.data;

        // 计算百分比
        let percentage = 0;
        if (totalDocuments > 0) {
          percentage = Math.min(Math.round((syncedDocuments / totalDocuments) * 100), 99);
        }

        // 如果同步完成
        if (status === 'SUCCESS') {
          this.$emit('synced');
          percentage = 100; // 设置为100%
          clearInterval(this.syncProgress.timer); // 停止轮询

          this.syncProgress = {
            ...this.syncProgress,
            percentage,
            totalDocuments,
            syncedDocuments,
            elapsedMillis,
            status: 'success', // 设置为success状态
            statusText: '同步完成', // 更新状态文本
            estimatedRemaining: '已完成' // 更新剩余时间
          };
          return;
        }

        // 如果同步失败
        if (status === 'FAILED' || status === 'NOT_FOUND') {
          clearInterval(this.syncProgress.timer); // 停止轮询

          this.syncProgress = {
            ...this.syncProgress,
            percentage,
            totalDocuments,
            syncedDocuments,
            elapsedMillis,
            status: 'exception', // 设置为exception状态（红色进度条）
            statusText: '同步失败', // 状态文本
            estimatedRemaining: '失败', // 更新剩余时间
            errorMsg: errorMsg || '未知错误' // 存储失败原因
          };
          this.$message.error('同步失败: ' + (errorMsg || '未知错误'));
          return;
        }

        // 计算预计剩余时间
        let estimatedRemaining = '计算中...';
        if (syncedDocuments > 0 && totalDocuments > 0) {
          const elapsedSeconds = elapsedMillis / 1000;
          const docsPerSecond = syncedDocuments / elapsedSeconds;
          const remainingDocs = totalDocuments - syncedDocuments;
          const remainingSeconds = docsPerSecond > 0 ? Math.round(remainingDocs / docsPerSecond) : 0;

          // 格式化剩余时间
          if (remainingSeconds > 0) {
            const hours = Math.floor(remainingSeconds / 3600);
            const minutes = Math.floor((remainingSeconds % 3600) / 60);
            const seconds = remainingSeconds % 60;

            estimatedRemaining = '';
            if (hours > 0) estimatedRemaining += `${hours}小时`;
            if (minutes > 0) estimatedRemaining += `${minutes}分`;
            estimatedRemaining += `${seconds}秒`;
          } else {
            estimatedRemaining = '即将完成';
          }
        }

        // 更新进度数据
        this.syncProgress = {
          ...this.syncProgress,
          percentage,
          totalDocuments,
          syncedDocuments,
          elapsedMillis,
          status: '',
          statusText: '同步中...',
          estimatedRemaining
        };

      } catch (error) {
        console.error('获取同步进度失败:', error);
        clearInterval(this.syncProgress.timer);
        this.syncProgress.statusText = '获取进度失败';
        this.syncProgress.estimatedRemaining = '未知';
        this.$message.error('获取同步进度失败: ' + error.message);
      }
    },

    formatElapsedTime(millis) {
      if (!millis) return '0秒';
      const seconds = Math.floor(millis / 1000);
      const minutes = Math.floor(seconds / 60);
      const hours = Math.floor(minutes / 60);
      const remainingSeconds = seconds % 60;
      const remainingMinutes = minutes % 60;
      let result = '';
      if (hours > 0) result += `${hours}小时`;
      if (remainingMinutes > 0) result += `${remainingMinutes}分`;
      result += `${remainingSeconds}秒`;
      return result || '0秒';
    },
    filterSelectedUnsynced() {
      if (!this.$refs.tree || !this.hasSelectedDocument) return;

      const checkedNodes = this.$refs.tree.getCheckedNodes();
      const unsyncedNodes = checkedNodes.filter(node => !node.synced);

      if (unsyncedNodes.length === 0) {
        this.$message.success('选中的文档已全部同步');
        return;
      }

      // 先取消所有选中
      this.$refs.tree.setCheckedKeys([]);

      // 只选中未同步的文档
      this.$refs.tree.setCheckedKeys(unsyncedNodes.map(node => node.uuid));

      this.$message.success(`已从选中内容中筛选出 ${unsyncedNodes.length} 个未同步文档`);

      // 更新选中状态
      this.hasSelectedDocument = unsyncedNodes.length > 0;
      this.hasSelectedDirectory = false;
      this.selectUuids = unsyncedNodes.map(node => node.uuid);
    },
  },
  beforeDestroy() {
    if (this.syncProgress.timer) {
      clearInterval(this.syncProgress.timer);
    }
  }
};
</script>

<style scoped>
.tree-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.button-group {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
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

.progress-error {
  margin-top: 8px;
  padding: 8px;
  background-color: #fef0f0;
  border: 1px solid #fde2e2;
  border-radius: 4px;
  font-size: 12px;
  color: #f56c6c;
  word-break: break-all;
}

.progress-error .error-text {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 100%;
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

/* 响应式设计 - 在小屏幕上让按钮组垂直排列 */
@media (max-width: 768px) {
  .tree-actions {
    flex-direction: column;
    align-items: flex-start;
  }

  .button-group {
    margin-bottom: 8px;
  }
}
</style>
