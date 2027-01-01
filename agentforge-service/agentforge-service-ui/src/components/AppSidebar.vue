<template>
  <aside class="af-sidebar" :class="{ 'af-sidebar--collapsed': collapsed }">
    <div class="af-sidebar__head">
      <div v-show="!collapsed" class="af-brand">
        <span class="af-brand__logo"><img src="/logo.png" alt="AgentForge" /></span>
        <div>
          <div class="af-brand__name">AgentForge</div>
          <div class="af-brand__sub">AgentForge Service</div>
        </div>
      </div>
      <button
        type="button"
        class="af-sidebar__toggle"
        :title="collapsed ? '展开主导航' : '收起主导航'"
        :aria-label="collapsed ? '展开主导航' : '收起主导航'"
        :aria-expanded="String(!collapsed)"
        @click="toggleSidebar"
      >
        <i :class="collapsed ? 'el-icon-s-unfold' : 'el-icon-s-fold'" aria-hidden="true"></i>
      </button>
    </div>

    <nav class="af-sidebar__scroll">
      <el-menu
        :key="String(collapsed)"
        :collapse="collapsed"
        :collapse-transition="false"
        class="af-menu"
        router
        :default-active="activeIndex"
        :default-openeds="defaultOpeneds"
      >
        <el-submenu index="resources">
          <template slot="title">
            <AppNavIcon name="components" />
            <span>Agent组件</span>
          </template>
          <el-menu-item index="/">
            <AppNavIcon name="models" />
            <span slot="title">模型列表</span>
          </el-menu-item>
          <el-menu-item index="/knowledge">
            <AppNavIcon name="knowledge" />
            <span slot="title">知识库</span>
          </el-menu-item>
          <el-submenu index="plugins">
            <template slot="title">
              <AppNavIcon name="plugins" />
              <span>插件列表</span>
            </template>
            <el-menu-item index="/mcp">
              <AppNavIcon name="mcp" />
              <span slot="title">MCP 插件</span>
            </el-menu-item>
            <el-menu-item index="/http-plugins">
              <AppNavIcon name="http" />
              <span slot="title">HTTP 插件</span>
            </el-menu-item>
            <el-menu-item index="/local-plugins">
              <AppNavIcon name="local" />
              <span slot="title">本地插件</span>
            </el-menu-item>
          </el-submenu>
        </el-submenu>

        <el-submenu index="agent">
          <template slot="title">
            <AppNavIcon name="cockpit" />
            <span>Agent 驾驶舱</span>
          </template>
          <el-menu-item index="/agents">
            <AppNavIcon name="agents" />
            <span slot="title">Agent 列表</span>
          </el-menu-item>
          <el-menu-item index="/agent-trace">
            <AppNavIcon name="trace" />
            <span slot="title">Agent Trace 监控</span>
          </el-menu-item>
        </el-submenu>

        <el-submenu index="schedule">
          <template slot="title">
            <AppNavIcon name="schedule" />
            <span>任务调度</span>
          </template>
          <el-menu-item index="/schedule/agent-task">Agent任务</el-menu-item>
          <el-menu-item index="/schedule/cycle-task">Agent周期任务</el-menu-item>
          <el-menu-item index="/schedule/cycle-instance">Agent周期实例</el-menu-item>
          <el-menu-item index="/schedule/job-queue">调度看板</el-menu-item>
        </el-submenu>

        <el-submenu index="settings">
          <template slot="title">
            <AppNavIcon name="settings" />
            <span>系统设置</span>
          </template>
          <el-menu-item index="/settings/knowledge">
            <AppNavIcon name="agents" />
            <span slot="title">知识库配置</span>
          </el-menu-item>
        </el-submenu>
      </el-menu>
    </nav>

    <div class="af-sidebar__footer"><AppUserPanel /></div>
  </aside>
</template>

<script>
import AppUserPanel from './AppUserPanel.vue'
import AppNavIcon from './AppNavIcon.vue'

export default {
  name: 'AppSidebar',
  components: { AppNavIcon, AppUserPanel },
  data: () => ({
    defaultOpeneds: ['resources', 'plugins', 'agent', 'schedule', 'settings'],
    desktopCollapsed: localStorage.getItem('af_sidebar_collapsed') === '1',
    mobile: window.matchMedia('(max-width: 960px)').matches
  }),
  mounted() {
    this.mobileQuery = window.matchMedia('(max-width: 960px)')
    this.mobileQuery.addEventListener('change', this.updateMobile)
  },
  beforeDestroy() {
    this.mobileQuery.removeEventListener('change', this.updateMobile)
  },
  methods: {
    updateMobile(event) { this.mobile = event.matches },
    toggleSidebar() {
      this.desktopCollapsed = !this.desktopCollapsed
      localStorage.setItem('af_sidebar_collapsed', this.desktopCollapsed ? '1' : '0')
    }
  },
  computed: {
    collapsed() { return !this.mobile && this.desktopCollapsed },
    activeIndex() {
      const path = this.$route.path
      if (path === '/knowledge' || path.startsWith('/knowledge/')) return '/knowledge'
      if (path.startsWith('/settings/')) return path
      if (path.startsWith('/agents')) return '/agents'
      if (path === '/mcp') return '/mcp'
      if (path === '/http-plugins') return '/http-plugins'
      if (path === '/local-plugins') return '/local-plugins'
      if (path === '/agent-trace' || path.startsWith('/agent-trace/')) return path
      if (path.startsWith('/schedule/')) return path
      return '/'
    }
  }
}
</script>
