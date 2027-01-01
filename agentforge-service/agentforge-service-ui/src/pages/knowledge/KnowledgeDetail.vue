<template>
  <div class="knowledge-detail-container">
    <!-- 页面头部：返回按钮 + 标题 + 标签 -->
    <div class="page-header">
      <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="$emit('open-nav')" />
      <el-button type="text" icon="el-icon-arrow-left" @click="goBack">返回</el-button>
      <div class="knowledge-info">
        <h2>{{ knowledge.name }}</h2>
        <el-tag
          v-if="knowledge.type === 'YUQUE'"
          class="type-tag type-tag-yuque"
          size="mini"
          type="success">
          语雀
        </el-tag>
        <el-tag
          v-else
          class="type-tag"
          size="mini"
          type="info">
          自定义
        </el-tag>
      </div>
    </div>

    <!-- 语雀来源与本地同步结果 -->
    <div class="knowledge-content">
      <div class="content-column target-docs">
        <div class="section-header">
          <h3>
            <img src="../../assets/images/knowledge/yuque.png" alt="" />
            语雀知识库
            <span class="sync-role sync-role--source">数据来源</span>
          </h3>
          <el-button
              size="small"
              icon="el-icon-refresh"
              :loading="isRefreshing"
              @click="refreshTargetContent">
            刷新目录
          </el-button>
          <p>选择要同步到本地的语雀目录或文档。</p>
        </div>
        <!-- 文档树容器（添加精准 loading） -->
        <div class="tree-container" v-loading="isLoading">
          <KnowledgeSyncTree @synced="getKnowledgeInfo(curKnowledgeId)" v-if="treeData.length > 0" :tree-data="treeData" :knowledgeBaseId="curKnowledgeId"/>
          <el-empty v-else description="语雀知识库暂无文档"></el-empty>
        </div>
      </div>

      <span class="sync-flow" role="img" aria-label="从语雀同步到本地知识库"></span>

      <div class="content-column imported-docs">
        <div class="section-header">
          <h3>
            <img src="/logo.png" alt="" />
            本地知识库
            <span class="sync-role sync-role--target">AgentForge</span>
          </h3>
          <div class="action-buttons">
              <el-button
                type="danger"
                plain
                size="small"
                icon="el-icon-delete"
                @click="handleDeleteSelected"
                :disabled="!isSelected">
                删除选中
              </el-button>
              <el-button
                size="small"
                icon="el-icon-refresh"
                :loading="isSyncedRefreshing"
                @click="refreshSyncedContent">
                刷新
              </el-button>
            </div>
          <p>这里显示已从语雀同步到 AgentForge 的文档。</p>
        </div>
        <!-- 文档树容器（添加精准 loading） -->
        <div class="tree-container" v-loading="isSyncedLoading">
            <KnowledgeYuqueDocumentTree
                v-if="syncedTreeData.length > 0"
                ref="syncedTree"
                :tree-data="syncedTreeData"
                :knowledge-base-id="curKnowledgeId"
                @checked-change="handleCheckedChange"
                @monitor-added="refreshSyncedContent"
            />
          <el-empty v-else :image-size="88" description="暂无已同步文档">
            <p class="sync-hint">在语雀知识库中选择内容并同步，完成后会显示在这里。</p>
          </el-empty>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import KnowledgeSyncTree from './KnowledgeSyncTree.vue';
import KnowledgeYuqueDocumentTree from './KnowledgeYuqueDocumentTree.vue';
import { getKnowledgeBaseInfo, getYuQueKnowledgeTree, getKnowledgeBaseTree, batchDeleteDocuments} from '../../api/knowledgebaseApi';

export default {
  name: 'KnowledgeDetail',
  components: {
    KnowledgeSyncTree,
    KnowledgeYuqueDocumentTree
  },
  data() {
    return {
      curKnowledgeId: -1,
      knowledge: {}, // 修改 knowledgeInfo 为 knowledge 以匹配模板中的使用
      importedDocs: [],
      syncedTreeData: [],
      treeData: [],
      isSyncedLoading: false, // 已同步文档树加载状态
      isLoading: false, // 来源语雀文档树加载状态
      isRefreshing: false, // 控制刷新按钮的加载状态
      isSyncedRefreshing: false, // 已同步知识库刷新按钮的加载状态
      hasSelectedDocuments: false,
      // 已同步文档的选择状态
      selectedDocumentIds: [], // 用于存储选中的文档ID
      isSelected: false // 是否选中文档
    }
  },
  created() {
    console.log('KnowledgeDetail created, '+  this.$route.params.id);
    this.curKnowledgeId = Number(this.$route.params.id); // 使用 Number() 转换为数字
    let knowledgeId = this.curKnowledgeId;
    this.getKnowledgeInfo(knowledgeId);
  },
  methods: {
    // 记录已同步文档树中的选中节点
    handleCheckedChange(selectDocumentIds) {
      console.log('KnowledgeDetail handleCheckedChange', selectDocumentIds);
      this.selectedDocumentIds = selectDocumentIds;
      this.isSelected = selectDocumentIds.length > 0;
    },
    handleDeleteSelected() {
      if (!this.isSelected) {
          this.$message.warning('请先选择要删除的文档');
          return;
      }

      this.$confirm(`确定要删除选中的 ${this.selectedDocumentIds.length} 个文档吗？`, '删除确认', {
          confirmButtonText: '确定',
          cancelButtonText: '取消',
          type: 'warning'
      }).then(async () => {
          try {
              const response = await batchDeleteDocuments(
                  this.curKnowledgeId,
                  this.selectedDocumentIds
              );

              this.$message.success(`成功删除 ${response.data} 个文档`);
              // 如果需要可以触发事件
              // this.$emit('documents-deleted', this.selectedDocumentIds);

              // 刷新文档列表
              this.getKnowledgeInfo(this.curKnowledgeId);

              // 清空选中状态
              this.selectedDocumentIds = [];
              this.isSelected = false;

          } catch (error) {
              console.error('删除文档失败:', error);
              this.$message.error('删除文档失败');
          }
      }).catch(error => {
          if (error !== 'cancel') {
              console.error('删除操作异常:', error);
          }
      });
    },
    getKnowledgeInfo(knowledgeId) {
      this.fetchKnowledgeById(knowledgeId);
      // 拉取当前的语雀知识库已同步文档
      this.fetchCurYuqueKnowledgeById(knowledgeId)
      // 拉取最新的语雀知识库文档
      this.fetchYuqueKnowledgeById(knowledgeId)
    },

    fetchKnowledgeById(knowledgeId) {
      console.log('Fetching knowledge with ID:', knowledgeId);
      getKnowledgeBaseInfo(knowledgeId)
        .then(response => {
          // console.log('fetchKnowledgeById Response:', response);
          this.knowledge = response.data || {};
          // console.log('knowledge:', this.knowledge);
        })
        .catch(error => {
          this.$message.error(error.message || '获取知识库信息失败');
        });
    },

    fetchYuqueKnowledgeById(knowledgeId) {
      this.isLoading = true; // 开始加载
      let params = {
        knowledgeBaseId: knowledgeId,
        force: false
      }
      getYuQueKnowledgeTree(params)
        .then(response => {
          console.log('getYuQueKnowledgeTree Response:', response);
          this.treeData = response.data || [];
          // console.log('knowledge:', this.knowledge);
        })
        .catch(error => {
          this.$message.error(error.message || '获取知识库信息失败');
        })
        .finally(() => {
          this.isLoading = false; // 结束加载
        });
    },
    goBack() {
      const returnTo = this.$route.query.returnTo
      if (returnTo && typeof returnTo === 'string') {
        this.$router.push(returnTo)
        return
      }
      this.$router.push('/knowledge')
    },
    refreshTargetContent() {
      this.isLoading = true; // 开始加载
      this.isRefreshing = true; // 按钮加载状态
      this.$message.info('正在同步最新知识库目录...');

      let params = {
        knowledgeBaseId: this.curKnowledgeId,
        force: true
      }

      getYuQueKnowledgeTree(params)
        .then(response => {
          this.treeData = response.data || [];
          this.$message.success('同步目标最新知识库目录完成！');
        })
        .catch(error => {
          this.$message.error(error.message || '获取知识库信息失败');
          this.$message.error('同步失败');
        })
        .finally(() => {
          this.isRefreshing = false; // 结束按钮加载状态
          this.isLoading = false; // 开始加载
        });
    },
    refreshSyncedContent() {
      this.isSyncedLoading = true;
      this.isSyncedRefreshing = true;
      this.$message.info('正在刷新已同步文档...');

      getKnowledgeBaseTree(this.curKnowledgeId)
        .then(response => {
          this.syncedTreeData = response.data || [];
          this.$message.success('刷新已同步文档完成！');
        })
        .catch(error => {
          console.error('Error fetching synced documents:', error);
          this.$message.error('刷新失败');
        })
        .finally(() => {
          this.isSyncedRefreshing = false;
          this.isSyncedLoading = false;
        });
    },
    fetchCurYuqueKnowledgeById(knowledgeId) {
      this.isSyncedLoading = true;
      getKnowledgeBaseTree(knowledgeId)
          .then(response => {
            this.syncedTreeData = response.data || [];
            console.log("this.syncedTreeData => ", this.syncedTreeData)
          })
          .catch(error => {
            this.$message.error(error.message || '获取知识库信息失败');
          })
          .finally(() => {
            this.isSyncedLoading = false; // 结束按钮加载状态
          });
    },
  }
}
</script>

<style lang="scss" scoped>
.knowledge-detail-container {
  height: 100%;
  padding: 14px;
  box-sizing: border-box;
  background-color: #f5f7fa;
}

.page-header {
  display: flex;
  align-items: center;
  margin-bottom: 16px;

  .el-button {
    margin-right: 12px;
    font-size: 13px;
    padding: 8px 0;
  }

  .knowledge-info {
    display: flex;
    min-width: 0;
    align-items: center;
    gap: 8px;

    h2 {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      font-size: 17px;
      font-weight: 600;
      color: #333;
      margin: 0;
    }

    :deep(.type-tag.el-tag) {
      height: 20px;
      padding: 0 8px;
      border-radius: 999px;
      line-height: 18px;
      font-size: 11px;
      font-weight: 500;
    }
  }
}

.knowledge-content {
  height: calc(100% - 60px);
  display: flex;
  gap: 5px;
}

.sync-flow {
  flex: none;
  align-self: flex-start;
  margin-top: 35px;
  width: 30px;
  height: 16px;
  background: linear-gradient(90deg, #72cda8, #4588df);
  clip-path: polygon(0 42%, 83% 42%, 65% 10%, 72% 0, 100% 50%, 72% 100%, 65% 90%, 83% 58%, 0 58%);
  pointer-events: none;
}

.target-docs .section-header {
  background: linear-gradient(110deg, #eefaf5, #f9fdfb);
  border-color: #daeee5;
}

.imported-docs .section-header {
  background: linear-gradient(110deg, #edf4ff, #f8fbff);
  border-color: #dae7fa;
}

.content-column {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  padding: 16px;
  background: #fff;
  border: 1px solid #e7ebf0;
  border-radius: 12px;
  box-shadow: 0 2px 6px rgba(15, 23, 42, .03);
}

@media (max-width: 760px) {
  .knowledge-content { flex-direction: column; overflow-y: auto; }
  .sync-flow { align-self: center; margin: 10px 0; transform: rotate(90deg); }
  .content-column { flex: 0 0 auto; min-height: 360px; }
}

.section-header {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  justify-content: space-between;
  align-items: center;
  padding: 16px;
  margin: -16px -16px 16px;
  border-radius: 11px 11px 0 0;
  border-bottom: 1px solid #edf0f4;

  h3 {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 16px;
    font-weight: 600;
    color: #1d2939;
    margin: 0;

    img {
      width: 24px;
      height: 24px;
      object-fit: contain;
      border-radius: 6px;
    }
  }

  p {
    flex: 0 0 100%;
    margin: 0;
    color: #52647a;
    font-size: 12px;
    line-height: 1.6;
  }
}

.sync-role {
  padding: 2px 7px;
  border-radius: 5px;
  font-size: 12px;
  line-height: 18px;

  &--source { color: #08764d; background: #d5f3e5; }
  &--target { color: #205ab4; background: #dceaff; }
}

.action-buttons {
  display: flex;
  gap: 8px;
}

.sync-hint {
  margin: 0;
  font-size: 12px;
  color: #667085;
}

::v-deep .section-header .el-button {
  margin: 0;
  border-radius: 7px;
  font-size: 12px;
  padding: 8px 12px;
}

::v-deep .el-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

/* 新增 tree-container 样式 */
.tree-container {
  flex: 1;
  position: relative;
  min-height: 200px; /* 确保加载动画有足够空间 */
  border-radius: 4px;
  overflow: auto; /* 如果内容过长可滚动 */
}

/* 自定义 loading 样式 */
::v-deep .tree-container .el-loading-mask {
  border-radius: 4px;
  background-color: rgba(255, 255, 255, 0.8);
}

</style>
