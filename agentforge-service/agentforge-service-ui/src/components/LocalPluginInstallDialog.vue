<template>
  <el-dialog
    :title="'创建安装 · ' + (plugin ? plugin.name : '')"
    :visible="visible"
    width="600px"
    top="5vh"
    append-to-body
    @update:visible="$emit('update:visible', $event)"
  >
    <el-form v-if="plugin" label-width="110px" size="small" @submit.native.prevent>
      <div class="lpi-hero">
        <span class="lpi-hero__icon"><LocalPluginIcon :code="plugin.code" :size="46" /></span>
        <div class="lpi-hero__info">
          <div class="lpi-hero__name">{{ plugin.name }}</div>
          <div class="lpi-hero__desc">{{ plugin.hasParam ? '填写初始化配置并命名实例后创建；同一插件可创建多个实例。' : '该插件安装即用，命名实例后即可创建。' }}</div>
        </div>
      </div>

      <el-form-item label="实例名称" required>
        <el-input v-model.trim="form.instanceName" maxlength="128" placeholder="不填则自动生成：插件名-序号" clearable />
        <div class="lpi-tip">同一插件可创建多个实例（初始化配置参数不一样），实例名称用于在 Agent 配置中区分。</div>
      </el-form-item>

      <el-form-item v-if="plugin.hasParam" label="初始化配置" required>
        <div class="lpi-form-box">
          <el-form-item
            v-for="f in plugin.configSchema || []"
            :key="f.name"
            :label="f.label || f.name"
            label-width="130px"
            :required="f.required === 1"
            class="lpi-form-item"
          >
            <el-input
              v-model="form.config[f.name]"
              :placeholder="defaultPlaceholder(plugin, f.name)"
              clearable
            />
            <div class="lpi-tip">{{ f.description }}</div>
          </el-form-item>
        </div>
        <div class="lpi-tip">不填的字段回落预设计默认值；创建后可在「实例管理」中随时修改。</div>
      </el-form-item>
      <el-form-item v-else label="初始化配置">
        <span class="lpi-tip">该插件无需配置参数（config_schema = NULL），保持默认实例名称即可创建。</span>
      </el-form-item>
    </el-form>
    <span slot="footer">
      <el-button size="small" @click="$emit('update:visible', false)">取消</el-button>
      <el-button type="primary" size="small" :loading="submitting" @click="submit">{{ plugin && plugin.hasParam ? '初始化并安装' : '立即安装' }}</el-button>
    </span>
  </el-dialog>
</template>

<script>
import LocalPluginIcon from './LocalPluginIcon.vue'
import { installLocalPlugin } from '../api/localPlugin'

/**
 * 本地插件安装弹窗：按 config_schema 渲染初始化配置表单（预填 default_config）+ 实例命名。
 *
 * 安装请求由本组件内聚（installLocalPlugin），成功后通过 installed 事件通知父页面刷新；
 * 详情展示职责在 LocalPluginDetailDialog，两者互不依赖、由父页面串联。
 */
export default {
  name: 'LocalPluginInstallDialog',
  components: { LocalPluginIcon },
  props: {
    /** 是否可见（.sync） */
    visible: { type: Boolean, default: false },
    /** 插件市场行数据（LocalPluginVo），null 时弹窗内容为空 */
    plugin: { type: Object, default: null }
  },
  data() {
    return {
      submitting: false,
      form: { instanceName: '', config: {} }
    }
  },
  watch: {
    /** 打开弹窗或切换插件时，按 default_config 重置表单。 */
    visible(val) {
      if (val) this.resetForm()
    },
    plugin(val) {
      if (val && this.visible) this.resetForm()
    }
  },
  methods: {
    resetForm() {
      const config = {}
      const defaults = (this.plugin && this.plugin.defaultConfig) || {}
      ;((this.plugin && this.plugin.configSchema) || []).forEach((field) => {
        if (defaults[field.name] != null) config[field.name] = String(defaults[field.name])
      })
      this.form = { instanceName: '', config }
    },
    /** 生成"默认值：xxx"占位提示；缺省安全兜底。 */
    defaultPlaceholder(plugin, name) {
      const value = ((plugin && plugin.defaultConfig) || {})[name]
      return '默认值：' + (value == null ? '' : value)
    },
    async submit() {
      if (!this.plugin || !this.plugin.id) return
      // 必填参数缺失直接拦截（服务端也会校验，这里前置提示）
      if (this.plugin.hasParam) {
        const missing = (this.plugin.configSchema || [])
          .filter((f) => f.required === 1)
          .filter((f) => {
            const value = this.form.config[f.name]
            return value === undefined || value === null || String(value).trim() === ''
          })
        if (missing.length) {
          this.$message({ message: '请填写必填参数：' + missing.map((f) => f.label || f.name).join('、'), type: 'error', duration: 2800 })
          return
        }
      }
      const payload = {}
      if (this.form.instanceName) payload.instanceName = this.form.instanceName
      if (this.plugin.hasParam) {
        const config = {}
        Object.keys(this.form.config).forEach((key) => {
          const value = this.form.config[key]
          if (value !== undefined && value !== null && String(value).trim() !== '') config[key] = value
        })
        payload.pluginConfig = config
      }
      this.submitting = true
      try {
        await installLocalPlugin(this.plugin.id, payload)
        this.$emit('update:visible', false)
        this.$emit('installed', this.plugin)
        this.$message({ message: '插件实例创建成功', type: 'success', duration: 2800 })
      } catch (e) {
        this.$message({ message: '创建失败：' + e.message, type: 'error', duration: 2800 })
      } finally {
        this.submitting = false
      }
    }
  }
}
</script>

<style lang="scss" scoped>
@use '../styles/admin/tokens' as *;

.lpi-hero {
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
}

.lpi-form-box {
  border: 1px solid $color-border;
  border-radius: $radius-md;
  padding: 12px 14px 2px;
}

.lpi-form-item {
  margin-bottom: 12px;
}

.lpi-tip {
  margin-top: 3px;
  font-size: 12px;
  color: $color-text-muted;
  line-height: 1.6;
}
</style>
