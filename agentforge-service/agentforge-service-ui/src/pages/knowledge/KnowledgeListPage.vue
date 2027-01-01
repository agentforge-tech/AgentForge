<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>
    <AppSidebar />
    <main class="af-workspace">
      <header class="af-topbar">
        <div class="af-crumb">
          <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="navOpen = true" />
          <span>Agent组件</span>
          <span class="af-crumb__sep">/</span>
          <span class="af-crumb__current">知识库</span>
        </div>
        <div class="af-topbar__actions">
          <el-button icon="el-icon-refresh" @click="$refs.view.fetchKnowledgePage()">刷新</el-button>
          <el-button icon="el-icon-setting" @click="$router.push('/settings/knowledge')">知识库配置</el-button>
        </div>
      </header>
      <section class="af-content">
        <KnowledgeList ref="view" class="af-content__inner" />
      </section>
    </main>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import KnowledgeList from './KnowledgeList.vue'

export default {
  components: { AppSidebar, KnowledgeList },
  data: () => ({ navOpen: false })
}
</script>

<style lang="scss" scoped>
.af-content > .knowledge-container {
  background: transparent;
  height: auto;
  min-height: 100%;

  ::v-deep .page-header {
    margin: 0 0 16px;
    padding: 0;

    .header-actions {
      width: 100%;
      flex-wrap: wrap;
      gap: 10px;

      > .el-input {
        width: min(300px, 100%) !important;
        margin-right: 0 !important;
      }

      > .el-button {
        margin-left: 0;
      }
    }
  }
}
</style>
