<template>
  <el-dialog
    :title="'插件详情 · ' + (plugin ? plugin.name : '')"
    :visible="visible"
    width="600px"
    top="5vh"
    append-to-body
    @update:visible="$emit('update:visible', $event)"
  >
    <div v-if="plugin">
      <div class="lpd-hero">
        <span class="lpd-hero__icon"><LocalPluginIcon :code="plugin.code" :size="46" /></span>
        <div class="lpd-hero__info">
          <div class="lpd-hero__name">{{ plugin.name }}</div>
          <div class="lpd-hero__desc">{{ plugin.description || '暂无插件描述' }}</div>
          <div class="lpd-hero__meta">
            <span class="af-tag lpd-tag--success">内置</span>
            <span class="af-tag" :class="plugin.hasParam ? 'lpd-tag--warning' : ''">{{ plugin.hasParam ? '需配置参数' : '安装即用' }}</span>
            <span class="af-tag">v{{ plugin.version || '1.0.0' }}</span>
            <span class="af-tag">{{ plugin.createdCount > 0 ? '已创建 ' + plugin.createdCount + ' 个实例' : '暂未创建' }}</span>
          </div>
        </div>
      </div>

      <div class="lpd-block">
        <div class="lpd-block__label">工具组（{{ (plugin.tools || []).length }}）</div>
        <div class="lpd-tool-box">
          <div v-for="t in plugin.tools || []" :key="t.name" class="lpd-tool-row">
            <div class="lpd-tool-row__name"><i class="el-icon-cpu"></i>{{ t.name }}</div>
            <div class="lpd-tool-row__desc">{{ t.description }}</div>
          </div>
          <div v-if="!(plugin.tools || []).length" class="lpd-tip">该插件暂无工具声明。</div>
        </div>
        <div class="lpd-tip">工具即该插件暴露给 Agent 的能力；安装后默认全部开启，可在实例管理中逐个关闭。</div>
      </div>

      <div class="lpd-block">
        <div class="lpd-block__label">安装参数（{{ plugin.hasParam ? (plugin.configSchema || []).length : 0 }}）</div>
        <div v-if="plugin.hasParam && (plugin.configSchema || []).length" class="lpd-tool-box">
          <div v-for="f in plugin.configSchema || []" :key="f.name" class="lpd-tool-row">
            <div class="lpd-tool-row__main">
              <div class="lpd-tool-row__name">
                {{ f.label || f.name }}
                <span class="lpd-field-code">{{ f.name }}</span>
                <span v-if="f.required === 1" class="lpd-field-required">必填</span>
              </div>
              <div class="lpd-tool-row__desc">{{ f.description || '—' }}</div>
            </div>
            <div class="lpd-tool-row__default">默认值：{{ defaultOf(plugin, f.name) == null ? '（空）' : defaultOf(plugin, f.name) }}</div>
          </div>
        </div>
        <div v-else class="lpd-tip">该插件无需安装参数（config_schema = NULL），选择「安装插件」命名实例后即可直接创建。</div>
      </div>
    </div>
    <span slot="footer">
      <el-button size="small" @click="$emit('update:visible', false)">关闭</el-button>
      <el-button type="primary" size="small" @click="$emit('install', plugin)">安装插件</el-button>
    </span>
  </el-dialog>
</template>

<script>
import LocalPluginIcon from './LocalPluginIcon.vue'

/**
 * 本地插件详情弹窗（只读）：展示插件介绍、工具组清单与安装参数说明。
 *
 * 数据直接来自插件市场行（LocalPluginVo），不发额外请求；点击「安装插件」
 * 通过 install 事件交给父页面打开 LocalPluginInstallDialog，本组件不感知安装流程。
 */
export default {
  name: 'LocalPluginDetailDialog',
  components: { LocalPluginIcon },
  props: {
    /** 是否可见（.sync） */
    visible: { type: Boolean, default: false },
    /** 插件市场行数据（LocalPluginVo） */
    plugin: { type: Object, default: null }
  },
  methods: {
    /** 读取默认参数值：对象缺失时安全返回 undefined，避免渲染报错。 */
    defaultOf(def, name) {
      const defaults = (def && def.defaultConfig) || {}
      return defaults[name]
    }
  }
}
</script>

<style lang="scss" scoped>
@use '../styles/admin/tokens' as *;

.lpd-hero {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 12px 14px;
  margin-bottom: 14px;
  border: 1px solid $color-border;
  border-radius: $radius-md;
  background: linear-gradient(145deg, #f5f9ff, #fbfdff);

  &__icon {
    flex: 0 0 46px;
  }

  &__name {
    font-size: 14.5px;
    font-weight: 700;
    color: $color-text;
  }

  &__desc {
    margin-top: 3px;
    font-size: 12px;
    color: $color-text-secondary;
    line-height: 1.6;
  }

  &__meta {
    margin-top: 8px;
    display: flex;
    gap: 6px;
    flex-wrap: wrap;
  }
}

.lpd-tag--success {
  background: rgba(22, 163, 74, 0.1);
  border-color: rgba(22, 163, 74, 0.22);
  color: #15803d;
}

.lpd-tag--warning {
  background: rgba(217, 119, 6, 0.1);
  border-color: rgba(217, 119, 6, 0.24);
  color: #b45309;
}

.lpd-block {
  margin-bottom: 14px;

  &:last-child {
    margin-bottom: 0;
  }

  &__label {
    font-size: 12.5px;
    font-weight: 600;
    color: $color-text-secondary;
    margin-bottom: 8px;
  }
}

.lpd-tool-box {
  border: 1px solid $color-border;
  border-radius: $radius-md;
  padding: 2px 12px;
}

.lpd-tool-row {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 8px 0;
  border-bottom: 1px solid $color-border;

  &:last-child {
    border-bottom: none;
  }

  &__main {
    flex: 1;
    min-width: 0;
  }

  &__name {
    font-size: 13px;
    font-weight: 600;
    color: $color-text;

    i {
      color: $color-brand;
      margin-right: 4px;
    }
  }

  &__desc {
    margin-top: 2px;
    font-size: 12px;
    color: $color-text-muted;
    line-height: 1.5;
  }

  &__default {
    flex: 0 0 auto;
    max-width: 45%;
    font-size: 12px;
    color: $color-text-secondary;
    word-break: break-all;
    text-align: right;
  }
}

.lpd-field-code {
  font-size: 11px;
  font-weight: 400;
  color: $color-text-muted;
  margin-left: 6px;
  padding: 0 5px;
  border: 1px solid $color-border;
  border-radius: 4px;
  background: $color-sidebar;
}

.lpd-field-required {
  font-size: 11px;
  font-weight: 400;
  color: #b45309;
  margin-left: 6px;
}

.lpd-tip {
  margin-top: 3px;
  font-size: 12px;
  color: $color-text-muted;
  line-height: 1.6;
}
</style>
