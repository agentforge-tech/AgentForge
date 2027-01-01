import Vue from 'vue'
import VueRouter from 'vue-router'

Vue.use(VueRouter)

const routes = [
  {
    path: '/',
    name: 'models',
    component: () => import('../pages/models/ModelsPage.vue'),
    meta: { title: '我的模型' }
  },
  {
    path: '/agents',
    name: 'agents',
    component: () => import('../pages/agents/AgentsPage.vue'),
    meta: { title: 'Agent 列表' }
  },
  {
    path: '/agents/config',
    name: 'agent-config',
    component: () => import('../pages/agents/AgentConfigPage.vue'),
    meta: { title: 'Agent 配置' }
  },
  {
    path: '/knowledge',
    name: 'knowledge',
    component: () => import('../pages/knowledge/KnowledgeListPage.vue'),
    meta: { title: '知识库' }
  },
  {
    path: '/knowledge/:slug/:documentUuid',
    component: () => import('../pages/knowledge/KnowledgeDetailPage.vue'),
    meta: { title: '知识库文档' }
  },
  {
    path: '/knowledge/:id',
    name: 'knowledge-detail',
    component: () => import('../pages/knowledge/KnowledgeDetailPage.vue'),
    meta: { title: '知识库详情' }
  },
  {
    path: '/mcp',
    name: 'mcp',
    component: () => import('../pages/mcp/McpPage.vue'),
    meta: { title: 'MCP 插件' }
  },
  {
    path: '/http-plugins',
    name: 'http-plugins',
    component: () => import('../pages/http/HttpPluginPage.vue'),
    meta: { title: 'HTTP 插件' }
  },
  {
    path: '/local-plugins',
    name: 'local-plugins',
    component: () => import('../pages/plugins/LocalPluginPage.vue'),
    meta: { title: '本地插件' }
  },
  {
    path: '/settings/knowledge',
    name: 'settings-knowledge',
    component: () => import('../pages/settings/KnowledgeSettingsPage.vue'),
    meta: { title: '知识库配置' }
  },
  {
    path: '/agent-trace',
    name: 'agent-trace',
    component: () => import('../pages/trace/AgentTracePage.vue'),
    meta: { title: 'Agent Trace 监控' }
  },
  {
    path: '/agent-trace/schedule',
    name: 'agent-trace-schedule',
    redirect: '/schedule/agent-task'
  },
  {
    path: '/schedule/agent-task',
    name: 'schedule-agent-task',
    component: () => import('../pages/schedule/AgentTaskPage.vue'),
    meta: { title: 'Agent任务' }
  },
  {
    path: '/schedule/cycle-task',
    name: 'schedule-cycle-task',
    component: () => import('../pages/schedule/CycleTaskPage.vue'),
    meta: { title: 'Agent周期任务' }
  },
  {
    path: '/schedule/cycle-instance',
    name: 'schedule-cycle-instance',
    component: () => import('../pages/schedule/CycleInstancePage.vue'),
    meta: { title: 'Agent周期实例' }
  },
  {
    path: '/schedule/job-queue',
    name: 'schedule-job-queue',
    component: () => import('../pages/schedule/JobQueuePage.vue'),
    meta: { title: '调度看板' }
  },
  {
    path: '/chat',
    name: 'chat',
    component: () => import('../pages/published/PublishedAgentChatPage.vue'),
    meta: { title: '对话' }
  },
  {
    path: '/agent/published/:aid',
    name: 'published-agent',
    component: () => import('../pages/published/PublishedAgentChatPage.vue'),
    meta: { title: '对话' }
  },
  {
    path: '*',
    redirect: '/'
  }
]

const router = new VueRouter({
  mode: 'history',
  routes,
  scrollBehavior: () => ({ x: 0, y: 0 })
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · AgentForge` : 'AgentForge'
})

export default router
