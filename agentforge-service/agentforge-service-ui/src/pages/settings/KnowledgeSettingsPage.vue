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
        <el-button icon="el-icon-refresh" :loading="knowledgeConfigLoading" @click="loadConfig">刷新配置</el-button>
      </header>
      <section class="af-content">
    <div class="knowledge-config-layout" v-loading="knowledgeConfigLoading">
      <div class="system-config-panel knowledge-vector-panel">
        <div class="panel-header">
          <div>
            <h3>知识库向量化支持</h3>
            <span>默认关闭；开启后文档同步和知识库查询将使用 Milvus 与知识库 Embedding 模型</span>
          </div>
        </div>

        <div class="knowledge-step">
          <div class="knowledge-step__index">1</div>
          <div class="knowledge-step__content">
            <div class="config-item__label">是否开启知识库向量化支持</div>
            <div class="config-item__desc">关闭时，文档同步、删除、补偿任务和查询都会省略 Milvus。</div>
            <div class="knowledge-step__actions">
              <el-switch v-model="knowledgeVectorEnabled" active-text="开启" inactive-text="关闭" />
              <el-button type="primary" :loading="savingKnowledgeVectorEnabled" @click="saveKnowledgeVectorEnabled">保存开关</el-button>
            </div>
          </div>
        </div>

        <template v-if="knowledgeVectorEnabled">
          <div class="knowledge-step">
            <div class="knowledge-step__index">2</div>
            <div class="knowledge-step__content">
              <div class="config-item__label">Milvus 配置</div>
              <div class="config-item__desc">首次启动会从 application.yml 读取 Milvus 配置并写入数据库，之后以此处配置为准。</div>
              <el-form label-position="top" class="knowledge-milvus-form">
                <el-form-item label="Milvus 地址" required>
                  <el-input v-model.trim="knowledgeMilvusConfig.uri" placeholder="例：http://127.0.0.1:19530" />
                </el-form-item>
                <el-form-item label="默认库" required>
                  <el-input v-model.trim="knowledgeMilvusConfig.databaseName" placeholder="例：default" />
                </el-form-item>
                <el-form-item label="默认集合" required>
                  <el-input v-model.trim="knowledgeMilvusConfig.collectionName" placeholder="例：yuque_collection" />
                </el-form-item>
                <el-form-item label="向量大小" required>
                  <el-input-number v-model="knowledgeMilvusConfig.dimension" :min="1" :max="65536" controls-position="right" />
                </el-form-item>
                <el-form-item label="用户名（可选）">
                  <el-input v-model.trim="knowledgeMilvusConfig.username" autocomplete="off" />
                </el-form-item>
                <el-form-item label="密码（可选）">
                  <el-input v-model="knowledgeMilvusConfig.password" type="password" show-password autocomplete="new-password" />
                </el-form-item>
              </el-form>
              <div class="knowledge-step__actions">
                <el-button type="primary" :loading="savingKnowledgeMilvusConfig" @click="saveKnowledgeMilvusConfig()">保存 Milvus 配置</el-button>
                <el-button :loading="testingMilvus" @click="runMilvusTest">测试 Milvus</el-button>
              </div>
            </div>
          </div>

          <div class="knowledge-step">
            <div class="knowledge-step__index">3</div>
            <div class="knowledge-step__content">
              <div class="config-item__label">Embedding 模型配置</div>
              <div class="config-item__desc">测试使用当前表单，仅验证模型能否生成向量，不保存配置。向量维度与 Milvus 是否一致，可在一键测试中检查。切换模型后请重新生成已有文档的向量。</div>
              <el-form label-position="top" class="knowledge-milvus-form">
                <el-form-item label="模型协议" required>
                  <el-select v-model="embedding.provider" style="width: 100%" @change="changeProtocol">
                    <el-option v-for="item in protocols" :key="item.value" :label="item.label" :value="item.value" />
                  </el-select>
                </el-form-item>
                <el-form-item label="模型 ID" required>
                  <el-input v-model.trim="embedding.modelName" :placeholder="protocol.example" />
                </el-form-item>
                <el-form-item label="服务地址（Base URL）" required>
                  <el-input v-model.trim="embedding.url" :placeholder="protocol.url" />
                </el-form-item>
                <el-form-item label="API Key">
                  <el-input v-model.trim="embedding.apiKey" type="password" show-password autocomplete="new-password"
                    :disabled="clearApiKey" :placeholder="hasApiKey ? '已配置，留空保留原密钥' : '无需鉴权时可留空'" />
                  <el-checkbox v-if="hasApiKey" v-model="clearApiKey">清除已保存的密钥</el-checkbox>
                </el-form-item>
                <el-form-item label="Embedding 请求批次大小" required>
                  <el-input-number v-model="embedding.batchSize" :min="1" :max="1000" :step="1" step-strictly controls-position="right" />
                  <div class="config-item__desc">单次提交给 Embedding 服务的文本片段数，默认 10；请根据模型服务的批次上限调整。</div>
                </el-form-item>
              </el-form>
              <div class="knowledge-step__actions">
                <el-button type="primary" :loading="savingEmbedding" @click="saveEmbedding">保存 Embedding 配置</el-button>
                <el-button :loading="testingEmbedding" @click="runEmbeddingTest">测试 Embedding 模型配置</el-button>
              </div>
            </div>
          </div>

          <div class="knowledge-test-all">
            <div>
              <div class="config-item__label">一键测试</div>
              <div class="config-item__desc">保存当前 Milvus 和 Embedding 配置，验证连接和向量维度。</div>
            </div>
            <el-button type="success" icon="el-icon-connection" :loading="testingAll" @click="runAllKnowledgeTests">一键测试全部配置</el-button>
          </div>
        </template>
      </div>
    </div>
      </section>
    </main>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import {getVectorConfig, setVectorEnabled, saveMilvusConfig, saveEmbeddingConfig, testMilvus, testEmbedding} from '../../api/knowledge'

const protocols = [
  { value: 1, label: 'OpenAI 兼容', url: 'https://api.openai.com/v1', example: 'text-embedding-3-small' },
  { value: 4, label: 'DashScope（阿里云百炼）', url: 'https://dashscope.aliyuncs.com/compatible-mode/v1', example: 'text-embedding-v3' },
  { value: 5, label: 'Xinference', url: 'http://127.0.0.1:9997/v1', example: '输入已部署模型的 UID' }
]
const newEmbedding = () => ({ provider: 1, url: '', modelName: '', apiKey: '', batchSize: 10 })

const createDefaultKnowledgeMilvusConfig = () => ({
  uri: '',
  databaseName: 'default',
  collectionName: 'yuque_collection',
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
  components: {AppSidebar},
  data() {
    return {
      navOpen: false,
      protocols,
      embedding: newEmbedding(),
      hasApiKey: false,
      clearApiKey: false,
      savingEmbedding: false,
      knowledgeConfigLoading: false,
      knowledgeVectorEnabled: false,
      knowledgeMilvusConfig: createDefaultKnowledgeMilvusConfig(),
      savingKnowledgeVectorEnabled: false,
      savingKnowledgeMilvusConfig: false,
      testingAll: false,
      testingMilvus: false,
      testingEmbedding: false
    }
  },
  created() { this.loadConfig() },
  computed: {
    protocol() {
      return protocols.find(item => item.value === this.embedding.provider) || protocols[0]
    }
  },
  methods: {
    changeProtocol(value) {
      this.embedding = { ...newEmbedding(), provider: value, url: this.protocol.url }
      this.clearApiKey = false
    },
    async persistEmbedding() {
      const saved = await saveEmbeddingConfig(this.embedding, this.clearApiKey)
      this.hasApiKey = saved.hasEmbeddingApiKey
      this.embedding.apiKey = ''
      this.clearApiKey = false
    },
    saveEmbedding() {
      if (!this.validateEmbedding()) return
      return this.perform('savingEmbedding', async () => {
        await this.persistEmbedding()
        this.$message.success('Embedding 配置已保存')
      })
    },
    validateKnowledgeMilvusConfig() {
      if (!this.knowledgeMilvusConfig.uri || !this.knowledgeMilvusConfig.databaseName || !this.knowledgeMilvusConfig.collectionName || !this.knowledgeMilvusConfig.dimension) {
        this.$message.warning('请填写 Milvus 地址、默认库、默认集合和向量大小')
        return false
      }
      return true
    },
    validateEmbedding() {
      if (!this.embedding.modelName || !this.embedding.url) {
        this.$message.warning('请填写 Embedding 模型 ID 和服务地址')
        return false
      }
      const batchSize = Number(this.embedding.batchSize)
      if (!Number.isInteger(batchSize) || batchSize < 1 || batchSize > 1000) {
        this.$message.warning('Embedding 请求批次大小必须是 1 到 1000 之间的整数')
        return false
      }
      return true
    },
    async perform(flag, action) {
      if (this[flag]) return
      this[flag] = true
      try {
        await action()
      } catch (error) {
        this.$message.error(error.message || '操作失败')
      } finally {
        this[flag] = false
      }
    },
    loadConfig() {
      return this.perform('knowledgeConfigLoading', async () => {
        const config = await getVectorConfig()
        this.knowledgeVectorEnabled = config.enabled
        this.embedding = { ...newEmbedding(), batchSize: config.milvusConfig?.embeddingBatchSize || 10, ...config.embeddingConfig, apiKey: '' }
        this.hasApiKey = config.hasEmbeddingApiKey
        this.clearApiKey = false
        this.knowledgeMilvusConfig = {...createDefaultKnowledgeMilvusConfig(), ...config.milvusConfig}
      })
    },
    saveKnowledgeVectorEnabled() {
      const enabled = this.knowledgeVectorEnabled
      if (enabled && (!this.validateKnowledgeMilvusConfig() || !this.validateEmbedding())) return
      return this.perform('savingKnowledgeVectorEnabled', async () => {
        if (enabled) {
          await saveMilvusConfig(this.knowledgeMilvusConfig)
          await this.persistEmbedding()
        }
        await setVectorEnabled(enabled)
        this.$message.success('向量化开关已保存')
      })
    },
    saveKnowledgeMilvusConfig() {
      if (!this.validateKnowledgeMilvusConfig()) return
      return this.perform('savingKnowledgeMilvusConfig', async () => {
        await saveMilvusConfig(this.knowledgeMilvusConfig)
        this.$message.success('Milvus 配置已保存')
      })
    },
    async check(test) {
      const result = await test()
      if (!result.success) throw new Error(result.message || '连接失败')
      return result.message
    },
    runMilvusTest() {
      if (!this.validateKnowledgeMilvusConfig()) return
      return this.perform('testingMilvus', async () => {
        await saveMilvusConfig(this.knowledgeMilvusConfig)
        this.$message.success(await this.check(testMilvus) || 'Milvus 连接正常')
      })
    },
    runEmbeddingTest() {
      if (!this.validateEmbedding()) return
      return this.perform('testingEmbedding', async () => {
        const message = await this.check(() => testEmbedding(this.embedding, this.clearApiKey))
        this.$message.success(message || 'Embedding 模型配置测试通过')
      })
    },
    runAllKnowledgeTests() {
      if (!this.validateKnowledgeMilvusConfig() || !this.validateEmbedding()) return
      return this.perform('testingAll', async () => {
        await saveMilvusConfig(this.knowledgeMilvusConfig)
        await this.persistEmbedding()
        const results = await Promise.allSettled([this.check(testMilvus), this.check(testEmbedding)])
        const errors = results.filter(r => r.status === 'rejected').map(r => r.reason.message)
        if (errors.length) throw new Error(errors.join('，'))
        this.$message.success('Milvus 与知识库 Embedding 模型连接均正常')
      })
    }
  }
}
</script>
<style lang="scss" scoped>
.system-config-panel {
  width: 100%;
  padding: 24px 28px;
  border-radius: 18px;
  background: #fff;
  border: 1px solid #ebeef5;
  box-shadow: 0 10px 30px rgba(15, 23, 42, 0.04);
}

.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 20px;

  h3 {
    margin: 0 0 6px;
    font-size: 18px;
    color: #1f2937;
  }

  span {
    color: #6b7280;
    font-size: 13px;
  }
}

.config-item__label {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
  margin-bottom: 6px;
}

.config-item__desc {
  font-size: 12px;
  color: #6b7280;
  line-height: 1.5;
}

.knowledge-config-layout {
  max-width: 1080px;
}

.knowledge-vector-panel {
  border-color: #dbeafe;
  background: linear-gradient(180deg, #ffffff 0%, #f8fbff 100%);
}

.knowledge-step {
  display: flex;
  gap: 16px;
  padding: 22px 0;
  border-top: 1px solid #edf2f7;
}

.knowledge-step__index {
  flex: 0 0 30px;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: #409eff;
  font-weight: 600;
}

.knowledge-step__content {
  flex: 1;
  min-width: 0;
}

.knowledge-step__actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
}

.knowledge-milvus-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 18px;
  margin-top: 18px;
}

.knowledge-test-all {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  margin-top: 8px;
  padding: 20px;
  border-radius: 12px;
  background: #f0f9eb;
  border: 1px solid #c2e7b0;
}

 .knowledge-step__actions { flex-wrap: wrap; }
@media (max-width: 1200px) {
  .knowledge-milvus-form {
    grid-template-columns: 1fr;
  }

  .knowledge-test-all {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
