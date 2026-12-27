<template>
  <span class="lpi-icon" :style="{ width: size + 'px', height: size + 'px' }" aria-hidden="true">
    <!-- OpenReach 联网插件：圆角底 + 地球 + 放大镜（联网搜索） -->
    <svg v-if="resolvedCode === 'openreach'" :width="size" :height="size" viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <linearGradient id="lpi-or-bg" x1="6" y1="4" x2="42" y2="44" gradientUnits="userSpaceOnUse">
          <stop offset="0" stop-color="#5aa2ff" />
          <stop offset="1" stop-color="#2463d8" />
        </linearGradient>
        <linearGradient id="lpi-or-line" x1="12" y1="10" x2="34" y2="36" gradientUnits="userSpaceOnUse">
          <stop offset="0" stop-color="#ffffff" stop-opacity="0.98" />
          <stop offset="1" stop-color="#d5e6ff" stop-opacity="0.72" />
        </linearGradient>
      </defs>
      <rect x="3" y="3" width="42" height="42" rx="12" fill="url(#lpi-or-bg)" />
      <ellipse cx="17.5" cy="14" rx="10" ry="6" fill="#ffffff" opacity="0.16" />
      <!-- 地球 -->
      <circle cx="23" cy="24" r="12.5" stroke="url(#lpi-or-line)" stroke-width="2" />
      <path d="M23 11.5v25" stroke="url(#lpi-or-line)" stroke-width="1.5" stroke-linecap="round" opacity="0.85" />
      <path d="M11 20.5h24M11 27.5h24" stroke="url(#lpi-or-line)" stroke-width="1.5" stroke-linecap="round" opacity="0.85" />
      <ellipse cx="23" cy="24" rx="5.6" ry="12.5" stroke="url(#lpi-or-line)" stroke-width="1.5" opacity="0.85" />
      <!-- 放大镜：搜索语义 -->
      <circle cx="33" cy="34" r="5.4" fill="#ffffff" fill-opacity="0.95" stroke="#1b55c4" stroke-width="1.6" />
      <path d="M37 38l4.4 4.4" stroke="#1b55c4" stroke-width="2.8" stroke-linecap="round" />
    </svg>

    <!-- LocalTime 本地时间插件：圆角底 + 分钟刻度 + 时针分针 -->
    <svg v-else-if="resolvedCode === 'localtime'" :width="size" :height="size" viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <linearGradient id="lpi-lt-bg" x1="6" y1="4" x2="42" y2="44" gradientUnits="userSpaceOnUse">
          <stop offset="0" stop-color="#3fd0a0" />
          <stop offset="1" stop-color="#0d9a71" />
        </linearGradient>
        <linearGradient id="lpi-lt-line" x1="12" y1="10" x2="36" y2="38" gradientUnits="userSpaceOnUse">
          <stop offset="0" stop-color="#ffffff" />
          <stop offset="1" stop-color="#d6fff1" stop-opacity="0.85" />
        </linearGradient>
      </defs>
      <rect x="3" y="3" width="42" height="42" rx="12" fill="url(#lpi-lt-bg)" />
      <ellipse cx="17" cy="14" rx="9" ry="5.5" fill="#ffffff" opacity="0.18" />
      <!-- 表盘 -->
      <circle cx="24" cy="24" r="13.5" stroke="url(#lpi-lt-line)" stroke-width="2" />
      <!-- 12 点 / 3 点 / 6 点 / 9 点刻度 -->
      <g stroke="url(#lpi-lt-line)" stroke-width="1.8" stroke-linecap="round" opacity="0.9">
        <path d="M24 13.5v2.4M34.5 24h-2.4M24 34.5v-2.4M13.5 24h2.4" />
      </g>
      <!-- 指针：10 点 10 分 -->
      <path d="M24 24l-5.2-6.4" stroke="#ffffff" stroke-width="2.4" stroke-linecap="round" />
      <path d="M24 24l6.6 3.2" stroke="#d6fff1" stroke-width="2.4" stroke-linecap="round" />
      <circle cx="24" cy="24" r="2.1" fill="#ffffff" />
    </svg>

    <!-- 兜底：拼图块（未知编码的本地插件） -->
    <svg v-else :width="size" :height="size" viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <linearGradient id="lpi-ff-piece" x1="12" y1="10" x2="36" y2="38" gradientUnits="userSpaceOnUse">
          <stop offset="0" stop-color="#8b9dc3" />
          <stop offset="1" stop-color="#5b6c94" />
        </linearGradient>
      </defs>
      <path d="M14 10h8.6a4.4 4.4 0 1 1 7.8 0H38a2 2 0 0 1 2 2v8.6a4.4 4.4 0 1 0 0 7.8V36a2 2 0 0 1-2 2H14a2 2 0 0 1-2-2V12a2 2 0 0 1 2-2Z" fill="url(#lpi-ff-piece)" opacity="0.92" />
      <path d="M14 10h8.6a4.4 4.4 0 1 1 7.8 0H38a2 2 0 0 1 2 2v8.6a4.4 4.4 0 1 0 0 7.8V36a2 2 0 0 1-2 2H14a2 2 0 0 1-2-2V12a2 2 0 0 1 2-2Z" stroke="#ffffff" stroke-opacity="0.35" stroke-width="1.4" />
    </svg>
  </span>
</template>

<script>
/**
 * 本地插件图标：按插件编码（code）映射内置 SVG 图标。
 *
 * - openreach ：联网搜索主题（地球 + 轨道 + 信号点）
 * - localtime ：本地时间主题（表盘 + 指针）
 * - 其它编码  ：拼图块兜底
 *
 * 渐变 id 全局唯一（lpi- 前缀 + 插件编码），多实例同屏渲染不会互相污染。
 */
export default {
  name: 'LocalPluginIcon',
  props: {
    /** 插件编码（ai_plugin_local.code），如 openreach / localtime */
    code: { type: String, default: '' },
    /** 图标边长（px），默认适配插件卡片 42px 头像 */
    size: { type: Number, default: 42 }
  },
  computed: {
    resolvedCode() {
      return String(this.code || '').trim().toLowerCase()
    }
  }
}
</script>

<style>
.lpi-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  border-radius: 10px;
  overflow: hidden;
}

.lpi-icon svg {
  display: block;
}
</style>
