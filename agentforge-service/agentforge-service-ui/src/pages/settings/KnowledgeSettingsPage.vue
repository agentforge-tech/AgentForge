<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>
    <AppSidebar />

    <main class="af-workspace">
      <header class="af-topbar">
        <div class="af-crumb">
          <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="navOpen = true" />
          <span>系统设置</span>
          <span class="af-crumb__sep">/</span>
          <span class="af-crumb__current">知识库配置</span>
        </div>
        <div class="af-topbar__actions">
          <el-button icon="el-icon-refresh" :loading="loading" @click="loadConfig">刷新配置</el-button>
          <el-button type="primary" icon="el-icon-s-promotion" :loading="testingAll" @click="quickTest">快速测试</el-button>
        </div>
      </header>

      <section class="af-content">
        <div class="af-content__inner knowledge-settings">
          <div class="af-page-head">
            <div class="af-page-head__text">
              <h1 class="af-page-head__title">知识库配置</h1>
              <p class="af-page-head__desc">完成三步配置后，知识库即可使用 Embedding 向量化和 Milvus 混合检索能力。</p>
            </div>
            <el-tag :type="enabled ? 'success' : 'info'" effect="plain">
              {{ enabled ? '向量能力已开启' : '向量能力已关闭' }}
            </el-tag>
          </div>

          <el-steps :active="step" finish-status="success" align-center class="knowledge-steps">
            <el-step title="开启向量能力" description="启用 Embedding 与检索" />
            <el-step title="配置 Milvus" description="设置向量数据库连接" />
            <el-step title="测试并保存" description="验证服务连通性" />
          </el-steps>

          <div v-loading="loading" class="knowledge-settings__body">
            <el-card v-show="step === 0" shadow="never" class="knowledge-settings__card">
              <div class="settings-card-title">第一步：开启向量能力</div>
              <div class="settings-card-desc">开启后，自定义知识库和语雀知识库可以执行文档向量化，并通过向量检索和关键词检索进行混合召回。</div>
              <div class="settings-switch-row">
                <div>
                  <div class="settings-switch-row__title">知识库向量化</div>
                  <div class="settings-switch-row__desc">Embedding 模型由宿主模型注册配置提供，Milvus 用于保存文档向量。</div>
                </div>
                <el-switch v-model="enabled" active-text="已开启" inactive-text="已关闭" />
              </div>
              <el-alert title="建议先配置 Embedding 模型，再开启向量能力。没有可用 Embedding 模型时，知识库仍可保存文档，但无法完成向量化。" type="info" :closable="false" show-icon />
            </el-card>

            <el-card v-show="step === 1" shadow="never" class="knowledge-settings__card">
              <div class="settings-card-title">第二步：配置 Milvus</div>
              <div class="settings-card-desc">填写 Milvus 服务地址和默认集合参数。字段映射保持默认即可，只有使用已有集合时才需要调整。</div>
              <el-form label-width="132px" class="settings-form" @submit.native.prevent>
                <el-form-item label="Milvus 地址" required>
                  <el-input v-model.trim="milvus.uri" placeholder="例如：http://127.0.0.1:19530" />
                </el-form-item>
                <el-form-item label="数据库名称">
                  <el-input v-model.trim="milvus.databaseName" placeholder="default" />
                </el-form-item>
                <el-form-item label="默认集合" required>
                  <el-input v-model.trim="milvus.collectionName" placeholder="agentforge_knowledge" />
                </el-form-item>
                <el-row :gutter="16">
                  <el-col :span="12">
                    <el-form-item label="向量维度" required>
                      <el-input-number v-model="milvus.dimension" :min="1" :max="65536" controls-position="right" style="width: 100%" />
                    </el-form-item>
                  </el-col>
                  <el-col :span="12">
                    <el-form-item label="Embedding 批次">
                      <el-input-number v-model="milvus.embeddingBatchSize" :min="1" :max="1000" controls-position="right" style="width: 100%" />
                    </el-form-item>
                  </el-col>
                </el-row>
                <el-row :gutter="16">
                  <el-col :span="12">
                    <el-form-item label="用户名">
                      <el-input v-model.trim="milvus.username" placeholder="选填" />
                    </el-form-item>
                  </el-col>
                  <el-col :span="12">
                    <el-form-item label="密码">
                      <el-input v-model="milvus.password" type="password" show-password placeholder="选填" />
                    </el-form-item>
                  </el-col>
                </el-row>
              </el-form>
              <el-collapse class="settings-advanced">
                <el-collapse-item title="高级字段映射" name="mapping">
                  <el-form label-width="132px" class="settings-form">
                    <el-form-item label="ID 字段"><el-input v-model.trim="milvus.idFieldName" placeholder="id" /></el-form-item>
                    <el-form-item label="文本字段"><el-input v-model.trim="milvus.textFieldName" placeholder="text" /></el-form-item>
                    <el-form-item label="元数据字段"><el-input v-model.trim="milvus.metadataFieldName" placeholder="metadata" /></el-form-item>
                    <el-form-item label="向量字段"><el-input v-model.trim="milvus.vectorFieldName" placeholder="vector" /></el-form-item>
                  </el-form>
                </el-collapse-item>
              </el-collapse>
            </el-card>

            <el-card v-show="step === 2" shadow="never" class="knowledge-settings__card">
              <div class="settings-card-title">第三步：测试并保存</div>
              <div class="settings-card-desc">先保存当前配置，再测试 Milvus 和 Embedding 服务。测试结果会显示在下方。</div>
              <div class="settings-summary">
                <div class="settings-summary__item"><span>向量能力</span><b>{{ enabled ? '开启' : '关闭' }}</b></div>
                <div class="settings-summary__item"><span>Milvus 地址</span><b>{{ milvus.uri || '未填写' }}</b></div>
                <div class="settings-summary__item"><span>数据库 / 集合</span><b>{{ milvus.databaseName || 'default' }} / {{ milvus.collectionName || '未填写' }}</b></div>
                <div class="settings-summary__item"><span>向量维度</span><b>{{ milvus.dimension || '未填写' }}</b></div>
              </div>
              <el-alert v-if="testMessage" :title="testMessage" :type="testSuccess ? 'success' : 'error'" :closable="false" show-icon />
              <div class="settings-test-actions">
                <el-button :loading="testingMilvus" @click="test('milvus')">测试 Milvus</el-button>
                <el-button :loading="testingEmbedding" @click="test('embedding')">测试 Embedding</el-button>
                <el-button type="primary" :loading="saving" @click="save">保存全部配置</el-button>
              </div>
            </el-card>
          </div>

          <div class="knowledge-settings__footer">
            <el-button :disabled="step === 0 || loading || saving" @click="previousStep">上一步</el-button>
            <el-button v-if="step < 2" type="primary" :disabled="loading" @click="nextStep">下一步</el-button>
            <el-button v-else type="primary" :loading="saving" @click="save">保存配置</el-button>
          </div>
        </div>
      </section>
    </main>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import { getVectorConfig, saveMilvusConfig, setVectorEnabled, testEmbedding, testMilvus } from '../../api/knowledge'

const defaultMilvus = () => ({
  uri: '',
  databaseName: 'default',
  collectionName: 'agentforge_knowledge',
  dimension: 1024,
  embeddingBatchSize: 10,
  username: '',
  password: '',
  retrieveEmbeddingsOnSearch: true,
  idFieldName: 'id',
  textFieldName: 'text',
  metadataFieldName: 'metadata',
  vectorFieldName: 'vector'
})

export default {
  name: 'KnowledgeSettingsPage',
  components: { AppSidebar },
  data() {
    return {
      navOpen: false,
      loading: false,
      saving: false,
      testingAll: false,
      testingMilvus: false,
      testingEmbedding: false,
      step: 0,
      enabled: false,
      milvus: defaultMilvus(),
      testMessage: '',
      testSuccess: false
    }
  },
  created() {
    this.loadConfig()
  },
  methods: {
    async loadConfig() {
      this.loading = true
      try {
        const data = await getVectorConfig()
        this.enabled = Boolean(data && data.enabled)
        this.milvus = { ...defaultMilvus(), ...((data && data.milvusConfig) || {}) }
      } catch (e) {
        this.$message.error('加载知识库配置失败：' + e.message)
      } finally {
        this.loading = false
      }
    },
    nextStep() {
      if (this.step === 1 && !this.validateMilvus()) return
      this.step = Math.min(2, this.step + 1)
    },
    previousStep() {
      this.step = Math.max(0, this.step - 1)
    },
    validateMilvus() {
      if (!this.milvus.uri) {
        this.$message.warning('请输入 Milvus 地址')
        return false
      }
      if (!this.milvus.collectionName) {
        this.$message.warning('请输入默认集合名称')
        return false
      }
      if (!this.milvus.dimension || this.milvus.dimension < 1) {
        this.$message.warning('请输入有效的向量维度')
        return false
      }
      return true
    },
    async save() {
      if (!this.validateMilvus()) return
      this.saving = true
      try {
        await setVectorEnabled(this.enabled)
        await saveMilvusConfig(this.milvus)
        this.$message.success('知识库配置已保存')
        this.testMessage = '配置已保存，可以开始连通性测试。'
        this.testSuccess = true
        return true
      } catch (e) {
        this.$message.error('保存知识库配置失败：' + e.message)
        return false
      } finally {
        this.saving = false
      }
    },
    async test(type) {
      if (type === 'milvus') this.testingMilvus = true
      else this.testingEmbedding = true
      try {
        const result = type === 'milvus' ? await testMilvus() : await testEmbedding()
        this.testSuccess = Boolean(result && result.success)
        this.testMessage = (result && result.message) || (this.testSuccess ? '测试通过' : '测试未通过')
      } catch (e) {
        this.testSuccess = false
        this.testMessage = '测试失败：' + e.message
      } finally {
        this.testingMilvus = false
        this.testingEmbedding = false
      }
    },
    async quickTest() {
      if (!this.validateMilvus()) return
      this.testingAll = true
      try {
        const saved = await this.save()
        if (!saved) return
        await this.test('milvus')
        if (this.testSuccess) await this.test('embedding')
      } finally {
        this.testingAll = false
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.knowledge-settings { max-width: 1120px; }
.knowledge-steps { margin: 4px 0 24px; }
.knowledge-settings__body { min-height: 390px; }
.knowledge-settings__card { border-radius: 12px; }
.settings-card-title { font-size: 17px; font-weight: 700; color: #1f2a44; margin-bottom: 8px; }
.settings-card-desc { color: #74809a; line-height: 1.7; margin-bottom: 24px; }
.settings-switch-row { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 18px; margin-bottom: 20px; border: 1px solid #e7ebf2; border-radius: 10px; background: #fafcff; }
.settings-switch-row__title { font-weight: 600; color: #27334d; margin-bottom: 5px; }
.settings-switch-row__desc { color: #8a94a8; font-size: 12px; }
.settings-form { max-width: 820px; }
.settings-advanced { margin-top: 8px; }
.settings-summary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin-bottom: 20px; }
.settings-summary__item { padding: 14px 16px; border: 1px solid #e7ebf2; border-radius: 8px; background: #fafcff; }
.settings-summary__item span, .settings-summary__item b { display: block; }
.settings-summary__item span { color: #8a94a8; font-size: 12px; margin-bottom: 5px; }
.settings-summary__item b { color: #27334d; font-size: 13px; word-break: break-all; }
.settings-test-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 20px; }
.knowledge-settings__footer { display: flex; justify-content: space-between; margin-top: 20px; }
@media (max-width: 700px) { .settings-summary { grid-template-columns: 1fr; } .settings-test-actions { flex-wrap: wrap; justify-content: flex-start; } }
</style>
