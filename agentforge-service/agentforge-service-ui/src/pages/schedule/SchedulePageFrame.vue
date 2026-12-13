<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>
    <AppSidebar />
    <main class="af-workspace">
      <header class="af-topbar">
        <div class="af-crumb">
          <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="navOpen = true" />
          <span>Agent 驾驶舱</span><span class="af-crumb__sep">/</span>
          <span>任务调度</span><span class="af-crumb__sep">/</span>
          <span class="af-crumb__current">{{ title }}</span>
        </div>
        <div class="af-topbar__actions"><slot name="actions"></slot></div>
      </header>
      <section class="af-content schedule-content">
        <div class="af-content__inner schedule-content__inner"><slot></slot></div>
      </section>
    </main>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'

export default {
  name: 'SchedulePageFrame',
  components: { AppSidebar },
  props: { title: { type: String, required: true } },
  data: () => ({ navOpen: false })
}
</script>

<style lang="scss">
.af-content.schedule-content { min-height: 0; overflow: auto; padding: 0; }
.af-content__inner.schedule-content__inner { width: 100%; max-width: none; min-height: 100%; margin: 0; }
.schedule-card { display: flex; flex: 1; flex-direction: column; min-height: 100%; padding: 18px 20px; border: 0; border-radius: 0; background: #fff; box-shadow: none; }
.schedule-toolbar { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-bottom: 16px; }
.schedule-toolbar .el-select, .schedule-toolbar .el-input { width: 240px; }
.schedule-toolbar .el-date-editor.el-range-editor { width: 360px; }
.schedule-toolbar__break { width: 100%; height: 0; flex: 0 0 100%; }
.schedule-table { width: 100%; }
.schedule-table ::v-deep .el-table__row td { padding: 12px 0; }
.schedule-pagination { display: flex; justify-content: flex-end; padding-top: 16px; }
.schedule-empty { padding: 45px 20px; color: #98a1b5; text-align: center; font-size: 13px; }
.schedule-empty--compact { padding: 20px; }
.schedule-section-title { display: flex; align-items: center; gap: 8px; margin: 6px 0 10px; color: #35415d; font-size: 14px; font-weight: 600; }
.schedule-section-title__tip { color: #98a1b5; font-size: 12px; font-weight: 400; }
.schedule-queue-summary { margin-bottom: 18px; }
.schedule-queue-summary__table ::v-deep .el-table__row { cursor: pointer; }
.schedule-form-tip { margin-top: 5px; color: #98a1b5; font-size: 12px; line-height: 1.5; }
.schedule-log { min-height: 180px; max-height: 60vh; overflow: auto; padding: 15px; border: 1px solid #e8ebf2; border-radius: 8px; background: #f8f9fc; }
.schedule-log pre { margin: 0; color: #35415d; font-family: Menlo, Monaco, Consolas, monospace; font-size: 12px; line-height: 1.7; white-space: pre-wrap; word-break: break-word; }
.schedule-log__markdown { padding: 16px 18px; border-radius: 6px; background: #fff; }
.schedule-detail { padding: 0 20px 20px; }
.schedule-detail ::v-deep .el-descriptions-item__label { width: 118px; color: #5c6781; }
.schedule-detail ::v-deep .el-descriptions-item__content { word-break: break-all; color: #35415d; }
.danger-text { color: #e06a6a; }
@media (max-width: 900px) { .schedule-card { min-width: 0; padding: 14px; } .schedule-toolbar .el-select, .schedule-toolbar .el-input, .schedule-toolbar .el-date-editor.el-range-editor { width: 100%; } }
</style>
