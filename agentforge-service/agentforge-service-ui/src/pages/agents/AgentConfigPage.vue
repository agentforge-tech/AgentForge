<template>
  <div class="agent-config-page">
    <header class="agent-config-head">
      <div class="agent-config-head__main">
        <el-button type="text" icon="el-icon-back" class="agent-config-back" @click="backToList">返回 Agent 列表</el-button>
        <div class="agent-config-title">
          <strong v-if="!loading">{{ form.name || '未命名 Agent' }}</strong>
          <strong v-else class="agent-config-title__loading">正在载入配置…</strong>
        </div>
        <template v-if="!loading">
          <el-tag v-if="isPublished" size="mini" type="success" effect="plain">已发布</el-tag>
          <el-tag v-else size="mini" type="info" effect="plain">未发布</el-tag>
          <span class="agent-config-title__aid">AID {{ detail.aid || '—' }}</span>
        </template>
      </div>

      <div class="agent-config-head-actions">
        <a
          v-if="isPublished"
          class="agent-config-visit"
          :href="publishedChatUrl"
          target="_blank"
          rel="noopener"
          :title="'最新发布 ' + lastPublishTimeText"
        >
          <i class="el-icon-link"></i>打开发布链接<i class="el-icon-top-right agent-config-visit__external"></i>
        </a>

        <el-button
          v-if="isPublished"
          size="small"
          icon="el-icon-refresh"
          :loading="publishing === 'publish'"
          :disabled="publishing || saving || loading"
          @click="publish"
        >重新发布</el-button>
        <el-button
          v-if="isPublished"
          size="small"
          type="danger"
          plain
          icon="el-icon-switch-button"
          :loading="publishing === 'unpublish'"
          :disabled="publishing || saving || loading"
          @click="unpublish"
        >停止发布</el-button>
        <el-button
          v-else
          size="small"
          icon="el-icon-upload2"
          :loading="publishing === 'publish'"
          :disabled="publishing || saving || loading"
          @click="publish"
        >发布</el-button>

        <span class="agent-head-divider" aria-hidden="true"></span>

        <el-button
          size="small"
          type="primary"
          icon="el-icon-check"
          :loading="savingAction === 'save'"
          :disabled="saving || publishing || loading"
          @click="quickSave"
        >保存</el-button>
        <el-button
          size="small"
          type="danger"
          icon="el-icon-finished"
          :loading="savingAction === 'version'"
          :disabled="saving || publishing || loading"
          @click="openVersionRemarkDialog"
        >保存并提交版本</el-button>

        <el-tooltip content="版本历史" placement="bottom-end">
          <el-button
            size="small"
            icon="el-icon-time"
            aria-label="版本历史"
            :disabled="saving || publishing || loading"
            @click="openHistory"
          >版本历史</el-button>
        </el-tooltip>
      </div>
    </header>

    <main class="agent-config-layout" :class="{ 'agent-config-layout--loading': loading }">
      <section class="agent-config-panel agent-config-prompt">
        <div class="agent-config-panel__head">
          <div><b>Prompt 提示词</b><p>定义 Agent 的角色、目标和回答规则</p></div>
        </div>
        <div v-if="loading" class="agent-skeleton agent-skeleton--prompt">
          <span v-for="n in 9" :key="n" :style="{ width: 58 + ((n * 13) % 38) + '%' }"></span>
        </div>
        <textarea v-else v-model="form.systemPrompt" placeholder="请输入系统提示词..."></textarea>
      </section>

      <section class="agent-config-panel agent-config-details">
        <div class="agent-config-panel__head">
          <b>详细配置</b>
        </div>
        <nav class="agent-section-nav" aria-label="详细配置导航">
          <button
            v-for="(label, index) in configSections"
            :key="label"
            type="button"
            :disabled="loading"
            :aria-current="activeConfigSection === index ? 'location' : null"
            @click="goToConfigSection(index)"
          ><span>{{ index + 1 }}</span>{{ label }}</button>
        </nav>
        <div ref="configFields" class="agent-config-fields" @scroll.passive="syncConfigSection">
          <template v-if="loading">
            <div class="agent-skeleton agent-skeleton--summary">
              <span></span><span></span>
            </div>
            <div v-for="n in 4" :key="n" class="agent-skeleton-row"></div>
          </template>
          <el-form v-else :model="form" label-position="top" class="agent-config-form" @submit.native.prevent>
            <h3 class="agent-config-section-title">基础配置</h3>
            <div class="agent-config-overview">
              <div class="agent-config-summary"><span>Agent ID</span><code>{{ detail.aid }}</code></div>
              <div class="agent-config-summary"><span>Agent 类型</span><b>Standard ReAct Agent</b></div>
            </div>

            <!-- Agent 描述统一在「Agent 列表」卡片编辑弹窗维护，这里不再重复 -->
            <el-form-item label="Agent 头像">
              <ImageUploadField v-model="form.avatar" round placeholder-icon="el-icon-user" />
            </el-form-item>
            <el-form-item label="Agent 名称">
              <el-input v-model.trim="form.name" placeholder="请输入 Agent 名称" />
            </el-form-item>

            <el-form-item label="对话模型">
              <el-select v-model.number="form.modelId" placeholder="请选择对话模型" style="width: 100%" @change="applySelectedModelDefaults()">
                <el-option
                  v-for="model in models"
                  :key="model.id"
                  :label="model.name + '（' + (model.modelName || model.modelname || '') + '）'"
                  :value="model.id"
                />
              </el-select>
              <div class="agent-memory-settings agent-model-settings">
                <button
                  type="button"
                  class="agent-memory-settings__head"
                  :aria-expanded="modelParamsExpanded ? 'true' : 'false'"
                  @click="modelParamsExpanded = !modelParamsExpanded"
                >
                  <span class="agent-memory-settings__icon"><i class="el-icon-setting"></i></span>
                  <div>
                    <b>高级模型参数</b>
                  </div>
                  <i class="el-icon-arrow-down agent-memory-settings__arrow" :class="{ 'is-expanded': modelParamsExpanded }"></i>
                </button>
                <el-collapse-transition>
                  <div v-show="modelParamsExpanded" class="agent-model-settings__body">
                    <div class="agent-memory-settings__field">
                      <div class="agent-memory-settings__label">
                        <span>最大上下文（k单位）</span>
                      <small>留空时使用当前模型的注册默认值</small>
                      </div>
                      <el-input-number v-model="form.maxInputToken" :min="0" :step="1" step-strictly controls-position="right" placeholder="如 1000" />
                    </div>
                    <div class="agent-memory-settings__field">
                      <div class="agent-memory-settings__label">
                        <span>最大输出token（k单位）</span>
                        <small>留空由模型默认值决定</small>
                      </div>
                      <el-input-number v-model="form.maxOutputToken" :min="0" :step="1" step-strictly controls-position="right" placeholder="如 8" />
                    </div>
                  </div>
                </el-collapse-transition>
              </div>
              <div class="af-form-tip">配置 Chat 模型的最大上下文和最大输出参数，留空则按默认适配</div>
            </el-form-item>

            <h3 class="agent-config-section-title">关联知识库</h3>
            <el-form-item>
              <div class="agent-knowledge-binding">
                <el-select
                  v-model="form.knowledgeIds"
                  multiple
                  clearable
                  placeholder="选择要关联的知识库（可多选）"
                  aria-label="关联知识库"
                >
                  <el-option
                    v-for="option in knowledgeOptions"
                    :key="option.value"
                    :label="option.label"
                    :value="option.value"
                  />
                </el-select>
                <el-button icon="el-icon-refresh" :loading="knowledgeLoading" aria-label="刷新知识库列表" title="刷新知识库列表" @click="loadKnowledgeOptions" />
              </div>
              <div class="af-form-tip">已关联 {{ form.knowledgeIds.length }} 个知识库，Agent 可按需检索并阅读文档。</div>
            </el-form-item>

            <h3 class="agent-config-section-title">插件配置</h3>
            <el-form-item>
              <div class="agent-plugin-group" role="group" aria-label="插件配置">
                <section class="agent-plugin-group__section" aria-label="本地插件">
                  <div class="agent-plugin-group__head">
                    <button
                      type="button"
                      class="agent-plugin-group__toggle"
                      :aria-expanded="expandedPluginTypes.local ? 'true' : 'false'"
                      aria-controls="agent-plugins-local"
                      @click="expandedPluginTypes.local = !expandedPluginTypes.local"
                    >
                      <span class="agent-plugin-group__icon agent-plugin-group__icon--local" aria-hidden="true">
                        <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                          <rect x="5" y="5" width="14" height="14" rx="3" />
                          <rect x="9" y="9" width="6" height="6" rx="1" />
                          <path d="M9 2v3m6-3v3M9 19v3m6-3v3M2 9h3m-3 6h3M19 9h3m-3 6h3" />
                        </svg>
                      </span>
                      <strong>本地插件</strong>
                      <span class="agent-plugin-group__count" :class="{ 'is-bound': form.localPlugins.length }">
                        {{ form.localPlugins.length ? '已绑定 ' + form.localPlugins.length + ' 个实例' : '未绑定' }}
                      </span>
                      <i class="el-icon-arrow-right agent-plugin-group__arrow" aria-hidden="true"></i>
                    </button>
                    <el-button size="mini" icon="el-icon-plus" aria-label="选择本地插件" @click="openLocalPicker">选择</el-button>
                  </div>
                  <el-collapse-transition>
                    <div v-show="expandedPluginTypes.local" id="agent-plugins-local" class="agent-plugin-group__body">
                      <el-collapse v-if="form.localPlugins.length" class="agent-mcp-collapse">
                        <el-collapse-item v-for="item in form.localPlugins" :key="item.pluginId" :name="'local-' + item.pluginId">
                          <template slot="title">
                            <div class="agent-mcp-item__title">
                              <span class="agent-mcp-icon agent-mcp-icon--compact"><LocalPluginIcon :code="localInstanceCode(item.pluginId)" :size="26" /></span>
                              <b>{{ localInstanceName(item.pluginId) }}</b>
                              <el-tag size="mini" effect="plain">{{ (item.toolNames || []).length ? item.toolNames.length + ' 个工具' : '全部工具' }}</el-tag>
                              <el-button type="text" class="af-text-danger agent-mcp-item__remove" @click.stop="removeLocalPlugin(item.pluginId)">移除</el-button>
                            </div>
                          </template>
                          <ul class="agent-mcp-servers">
                            <li v-for="tool in boundLocalTools(item)" :key="tool.name" :title="tool.name">
                              <span class="agent-mcp-servers__name">{{ tool.name }}</span>
                              <code class="agent-mcp-servers__code">{{ tool.description }}</code>
                              <el-button type="text" class="af-text-danger agent-mcp-servers__remove" title="移除该工具" @click.stop="removeLocalTool(item.pluginId, tool.name)"><i class="el-icon-close"></i></el-button>
                            </li>
                            <li v-if="!boundLocalTools(item).length" class="agent-mcp-servers__empty">该插件实例下暂无已开启的工具。</li>
                          </ul>
                        </el-collapse-item>
                      </el-collapse>
                      <div v-else class="agent-plugin-group__empty">暂未绑定本地插件</div>
                    </div>
                  </el-collapse-transition>
                </section>
                <section class="agent-plugin-group__section" aria-label="MCP 插件">
                  <div class="agent-plugin-group__head">
                    <button
                      type="button"
                      class="agent-plugin-group__toggle"
                      :aria-expanded="expandedPluginTypes.mcp ? 'true' : 'false'"
                      aria-controls="agent-plugins-mcp"
                      @click="expandedPluginTypes.mcp = !expandedPluginTypes.mcp"
                    >
                      <span class="agent-plugin-group__icon agent-plugin-group__icon--mcp" aria-hidden="true">
                        <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                          <path d="M9.5 11 6 7m8.5 4L18 7m-6 8v3" />
                          <circle cx="12" cy="12.5" r="3" />
                          <circle cx="5" cy="5.5" r="2.25" />
                          <circle cx="19" cy="5.5" r="2.25" />
                          <circle cx="12" cy="20" r="2" />
                        </svg>
                      </span>
                      <strong>MCP 插件</strong>
                      <span class="agent-plugin-group__count" :class="{ 'is-bound': form.mcpPlugins.length }">
                        {{ form.mcpPlugins.length ? '已绑定 ' + form.mcpPlugins.length + ' 个插件' : '未绑定' }}
                      </span>
                      <i class="el-icon-arrow-right agent-plugin-group__arrow" aria-hidden="true"></i>
                    </button>
                    <el-button size="mini" icon="el-icon-plus" aria-label="选择MCP 插件" @click="openMcpPicker">选择</el-button>
                  </div>
                  <el-collapse-transition>
                    <div v-show="expandedPluginTypes.mcp" id="agent-plugins-mcp" class="agent-plugin-group__body">
                      <el-collapse v-if="form.mcpPlugins.length" v-model="expandedMcpPlugins" class="agent-mcp-collapse">
                        <el-collapse-item v-for="item in form.mcpPlugins" :key="item.pluginId" :name="String(item.pluginId)">
                          <template slot="title">
                            <div class="agent-mcp-item__title">
                              <span class="agent-mcp-icon agent-mcp-icon--compact">
                                <span>{{ mcpPluginInitial(item.pluginId) }}</span>
                                <img v-if="mcpPluginIcon(item.pluginId)" :src="mcpPluginIcon(item.pluginId)" alt="" />
                              </span>
                              <b>{{ mcpPluginName(item.pluginId) }}</b>
                              <el-tag size="mini" effect="plain">
                                {{ (item.serverIds || []).length ? (item.serverIds || []).length + ' 个服务' : '全部服务' }}
                              </el-tag>
                              <el-button type="text" class="af-text-danger agent-mcp-item__remove" @click.stop="removeMcpPlugin(item.pluginId)">移除</el-button>
                            </div>
                          </template>
                          <ul class="agent-mcp-servers">
                            <li v-for="server in boundMcpServers(item)" :key="server.id">
                              <span>{{ server.serverName }}</span>
                              <el-tag v-if="server.status !== 1" size="mini" type="info">已禁用</el-tag>
                            </li>
                            <li v-if="!boundMcpServers(item).length" class="agent-mcp-servers__empty">
                              未指定具体服务，默认调用该插件下全部 Server（后续新增自动生效）。
                            </li>
                          </ul>
                        </el-collapse-item>
                      </el-collapse>
                      <div v-else class="agent-plugin-group__empty">暂未绑定MCP 插件</div>
                    </div>
                  </el-collapse-transition>
                </section>
                <section class="agent-plugin-group__section" aria-label="HTTP 插件">
                  <div class="agent-plugin-group__head">
                    <button
                      type="button"
                      class="agent-plugin-group__toggle"
                      :aria-expanded="expandedPluginTypes.http ? 'true' : 'false'"
                      aria-controls="agent-plugins-http"
                      @click="expandedPluginTypes.http = !expandedPluginTypes.http"
                    >
                      <span class="agent-plugin-group__icon agent-plugin-group__icon--http" aria-hidden="true">
                        <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                          <path d="M11 21a9 9 0 1 1 10-10M3 12h11M12 3c-5 5-5 13 0 18M12 3c2 2 3 4.5 3.4 6.5" />
                          <path d="M14 17h8m-3.5-3.5L22 17l-3.5 3.5" />
                        </svg>
                      </span>
                      <strong>HTTP 插件</strong>
                      <span class="agent-plugin-group__count" :class="{ 'is-bound': form.httpPlugins.length }">
                        {{ form.httpPlugins.length ? '已绑定 ' + form.httpPlugins.length + ' 个插件' : '未绑定' }}
                      </span>
                      <i class="el-icon-arrow-right agent-plugin-group__arrow" aria-hidden="true"></i>
                    </button>
                    <el-button size="mini" icon="el-icon-plus" aria-label="选择HTTP 插件" @click="openHttpPicker">选择</el-button>
                  </div>
                  <el-collapse-transition>
                    <div v-show="expandedPluginTypes.http" id="agent-plugins-http" class="agent-plugin-group__body">
                      <el-collapse v-if="form.httpPlugins.length" class="agent-mcp-collapse">
                        <el-collapse-item v-for="item in form.httpPlugins" :key="item.pluginId" :name="'http-' + item.pluginId">
                          <template slot="title">
                            <div class="agent-mcp-item__title">
                              <span class="agent-mcp-icon agent-mcp-icon--compact"><i class="el-icon-link"></i></span>
                              <b>{{ httpPluginName(item.pluginId) }}</b>
                              <el-tag size="mini" effect="plain">{{ (item.pluginMethodIds || []).length ? item.pluginMethodIds.length + ' 个工具' : '全部工具' }}</el-tag>
                              <el-button type="text" class="af-text-danger agent-mcp-item__remove" @click.stop="removeHttpPlugin(item.pluginId)">移除</el-button>
                            </div>
                          </template>
                          <ul class="agent-mcp-servers">
                            <li v-for="method in boundHttpMethods(item)" :key="method.id" :title="method.toolName"><span class="agent-mcp-servers__name">{{ method.displayName || method.methodName }}</span><code class="agent-mcp-servers__code">{{ method.toolName }}</code><el-button type="text" class="af-text-danger agent-mcp-servers__remove" title="移除该工具" @click.stop="removeHttpMethod(item.pluginId, method.id)"><i class="el-icon-close"></i></el-button></li>
                          </ul>
                        </el-collapse-item>
                      </el-collapse>
                      <div v-else class="agent-plugin-group__empty">暂未绑定HTTP 插件</div>
                    </div>
                  </el-collapse-transition>
                </section>
              </div>
            </el-form-item>

            <h3 class="agent-config-section-title">记忆与内置能力</h3>
            <el-form-item label="记忆类型">
              <el-select v-model.number="form.chatMemoryType" style="width: 100%">
                <el-option :value="1" label="窗口会话记忆" />
              </el-select>
              <div v-if="form.chatMemoryType === 1" class="agent-memory-settings">
                <button
                  type="button"
                  class="agent-memory-settings__head"
                  :aria-expanded="memorySettingsExpanded ? 'true' : 'false'"
                  @click="memorySettingsExpanded = !memorySettingsExpanded"
                >
                  <span class="agent-memory-settings__icon"><i class="el-icon-chat-line-square"></i></span>
                  <div>
                    <b>窗口记忆参数</b>
                  </div>
                  <i class="el-icon-arrow-down agent-memory-settings__arrow" :class="{ 'is-expanded': memorySettingsExpanded }"></i>
                </button>
                <div v-show="memorySettingsExpanded" class="agent-memory-settings__field">
                  <div class="agent-memory-settings__label">
                    <span>最大记忆消息数</span>
                    <small>限制单个调试会话保留的历史消息数量</small>
                  </div>
                  <el-input-number v-model="form.chatMemoryMaxMessages" :min="1" :max="10000" :step="100" controls-position="right" />
                </div>
              </div>
            </el-form-item>

            <el-form-item label="内置能力">
              <div class="agent-capability-list">
                <div class="agent-capability-row">
                  <span class="agent-capability-name">任务计划</span>
                  <el-switch v-model="form.planEnabled" active-text="开启" inactive-text="关闭" />
                  <el-tooltip content="开启后 Agent 可在多步骤任务中调用 todoplan 维护任务列表" placement="top">
                    <i class="el-icon-info agent-setting-tip"></i>
                  </el-tooltip>
                </div>
                <div class="agent-capability-row">
                  <span class="agent-capability-name">询问用户</span>
                  <el-switch v-model="form.askUserEnabled" active-text="开启" inactive-text="关闭" />
                  <el-tooltip content="开启后 Agent 可在执行中暂停，向用户提问并根据回答继续执行" placement="top">
                    <i class="el-icon-info agent-setting-tip"></i>
                  </el-tooltip>
                </div>
              </div>
            </el-form-item>
          </el-form>
        </div>
      </section>

      <AgentDebugPanel
        v-if="!loading"
        :aid="detail.aid"
        :agent-name="form.name"
        :agent-avatar="form.avatar || '/logo.png'"
      />
      <aside v-else class="agent-config-panel agent-debug agent-debug-skeleton">
        <div class="agent-config-panel__head">
          <div><b>调试专区</b><p>使用当前 Agent 配置进行对话验证</p></div>
        </div>
        <div class="agent-skeleton agent-skeleton--center"><span></span><span></span></div>
      </aside>
    </main>

    <!-- ------------------------------ 版本历史 ------------------------------ -->
    <el-dialog :visible.sync="historyVisible" title="版本历史" width="720px" :close-on-click-modal="false">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="切换版本只回填表单，不会保存"
        description="切换只会把该版本配置回填到编辑页，不会更新已保存的 Agent 配置。确认要使用该版本时，请点击右上角「保存」，在弹窗中选择「仅保存」或「保存并记录版本」。"
      />
      <el-table v-loading="versionLoading" :data="versions" row-key="id" class="agent-version-table" empty-text="暂无历史版本，请点击右上角「保存」并选择「保存并记录版本」">
        <el-table-column label="版本" width="76">
          <template slot-scope="{ row }"><b class="agent-version-no">V{{ row.versionNo }}</b></template>
        </el-table-column>
        <el-table-column prop="name" label="名称" min-width="140" show-overflow-tooltip />
        <el-table-column label="创建时间" width="170">
          <template slot-scope="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="备注" min-width="180" show-overflow-tooltip>
          <template slot-scope="{ row }">
            <span v-if="row.versionRemark">{{ row.versionRemark }}</span>
            <span v-else class="af-cell__sub">暂无备注</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template slot-scope="{ row }">
            <el-button type="text" :disabled="switchingVersion !== null || comparingVersion !== null" @click="openRemarkModal(row)">
              {{ row.versionRemark ? '编辑备注' : '添加备注' }}
            </el-button>
            <el-button type="text" :loading="switchingVersion === row.versionNo" :disabled="switchingVersion !== null || comparingVersion !== null" @click="switchToVersion(row)">
              切换版本
            </el-button>
            <el-button type="text" :loading="comparingVersion === row.versionNo" :disabled="switchingVersion !== null || comparingVersion !== null" @click="compareWithCurrent(row)">
              对比版本
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <!-- ------------------------------ 版本对比 ------------------------------ -->
    <el-dialog :visible.sync="compareVisible" :title="'V' + comparedVersionNo + ' 与当前最新配置对比'" width="90%" top="5vh">
      <div class="agent-compare-toolbar">
        <span class="agent-compare-legend"><i></i>红色边框表示左右内容不一致</span>
        <span class="agent-compare-summary" :class="{ 'agent-compare-summary--same': comparisonChangedCount === 0 }">
          {{ comparisonChangedCount ? '共 ' + comparisonChangedCount + ' 处差异' : '两侧配置完全一致' }}
        </span>
      </div>
      <div class="agent-compare-columns">
        <article v-for="side in compareSides" :key="side.key" class="agent-compare-column">
          <div class="agent-compare-column-title"><b>{{ side.title }}</b><span>{{ side.hint }}</span></div>
          <section class="agent-config-panel agent-compare-prompt" :class="{ 'agent-compare-prompt--changed': comparisonChanged('systemPrompt') }">
            <div class="agent-config-panel__head">
              <div><b>Prompt 提示词</b><p>定义 Agent 的角色、目标和回答规则</p></div>
              <em v-if="comparisonChanged('systemPrompt')" class="agent-compare-badge">存在差异</em>
            </div>
            <pre class="agent-compare-prompt-text">{{ comparisonValue('systemPrompt', side.key) }}</pre>
          </section>

          <section class="agent-config-panel agent-compare-details">
            <div class="agent-config-panel__head"><div><b>详细配置</b><p>配置 Agent 的模型与记忆策略</p></div></div>
            <div class="agent-config-fields">
              <div class="agent-config-overview">
                <div class="agent-config-summary"><span>Agent ID</span><code>{{ detail.aid || '—' }}</code></div>
                <div class="agent-config-summary"><span>Agent 类型</span><b>Standard ReAct Agent</b></div>
              </div>
              <div class="agent-config-group">
                <div class="agent-config-group__title">基本配置</div>
                <div class="af-field">
                  <div class="agent-compare-label"><label class="af-field__label">Agent 名称</label><em v-if="comparisonChanged('name')" class="agent-compare-badge">存在差异</em></div>
                  <el-input :value="comparisonValue('name', side.key)" readonly :class="{ 'agent-compare-input--changed': comparisonChanged('name') }" />
                </div>
                <div class="af-field">
                  <div class="agent-compare-label"><label class="af-field__label">Agent 描述</label><em v-if="comparisonChanged('description')" class="agent-compare-badge">存在差异</em></div>
                  <el-input :value="comparisonValue('description', side.key)" type="textarea" :rows="3" readonly :class="{ 'agent-compare-input--changed': comparisonChanged('description') }" />
                </div>
              </div>
              <div class="af-field">
                <div class="agent-compare-label"><label class="af-field__label">对话模型</label><em v-if="comparisonChanged('modelId')" class="agent-compare-badge">存在差异</em></div>
                <el-input :value="comparisonValue('modelId', side.key)" readonly :class="{ 'agent-compare-input--changed': comparisonChanged('modelId') }" />
              </div>
              <div class="af-field">
                <div class="agent-compare-label"><label class="af-field__label">记忆类型</label><em v-if="comparisonChanged('chatMemoryType')" class="agent-compare-badge">存在差异</em></div>
                <el-input :value="comparisonValue('chatMemoryType', side.key)" readonly :class="{ 'agent-compare-input--changed': comparisonChanged('chatMemoryType') }" />
                <div class="agent-memory-config">
                  <div class="agent-compare-label"><label class="af-field__label">最大记忆消息数</label><em v-if="comparisonChanged('chatMemoryMaxMessages')" class="agent-compare-badge">存在差异</em></div>
                  <el-input :value="comparisonValue('chatMemoryMaxMessages', side.key)" readonly :class="{ 'agent-compare-input--changed': comparisonChanged('chatMemoryMaxMessages') }" />
                  <div class="af-form-tip">限制单个调试会话保留的历史消息数量。</div>
                </div>
              </div>
            </div>
          </section>
        </article>
      </div>
    </el-dialog>

    <!-- ------------------------------ 本地插件选择 ------------------------------ -->
    <el-dialog class="agent-mcp-picker-dialog" :visible.sync="localPickerVisible" title="选择本地插件" width="820px" :close-on-click-modal="false">
      <div class="af-list-toolbar">
        <el-input v-model.trim="localKeyword" class="af-list-toolbar__search" clearable prefix-icon="el-icon-search" placeholder="搜索实例名称 / 插件名称" @input="localPage = 1" />
        <span class="af-list-toolbar__spacer"></span>
        <span class="af-form-tip">已选 {{ localDraft.length }} 个实例 · {{ localSelectedToolCount }} 个工具</span>
      </div>
      <div v-loading="localLoading" class="agent-mcp-picker__body">
        <el-empty v-if="!localLoading && !localInstances.length" description="暂无可用本地插件实例，请先在「本地插件」页面创建" />
        <el-empty v-else-if="!localLoading && !localPagedInstances.length" description="未找到匹配的本地插件实例" />
        <div v-else class="agent-mcp-picker">
          <div v-for="inst in localPagedInstances" :key="inst.id" class="agent-mcp-picker__plugin" :class="{ 'agent-mcp-picker__plugin--selected': localInstanceChecked(inst.id) }">
            <div class="agent-mcp-picker__head">
              <el-checkbox :value="localInstanceAllChecked(inst)" :indeterminate="localInstanceIndeterminate(inst)" @change="toggleLocalInstance(inst.id, $event)" />
              <span class="agent-mcp-icon"><LocalPluginIcon :code="inst.code" :size="36" /></span>
              <div class="agent-mcp-picker__identity"><b>{{ inst.instanceName }}</b><span>{{ inst.name }} · {{ (inst.tools || []).length }} 个工具</span></div>
              <button v-if="(inst.tools || []).length" type="button" class="agent-mcp-picker__expand" :aria-expanded="localInstanceExpanded(inst.id) ? 'true' : 'false'" @click="toggleLocalInstanceExpanded(inst.id)">
                {{ localInstanceExpanded(inst.id) ? '收起工具' : '展开工具' }}
                <i class="el-icon-arrow-down" :class="{ 'is-expanded': localInstanceExpanded(inst.id) }"></i>
              </button>
            </div>
            <p v-if="inst.description" class="agent-mcp-picker__desc">{{ inst.description }}</p>
            <ul v-if="localInstanceExpanded(inst.id) && (inst.tools || []).length" class="agent-mcp-picker__servers">
              <li v-for="tool in inst.tools || []" :key="tool.name">
                <el-checkbox :value="localToolChecked(inst.id, tool.name)" @change="toggleLocalTool(inst.id, tool.name, $event)" />
                <div class="agent-mcp-picker__server-info"><div class="agent-mcp-picker__server-head"><b>{{ tool.name }}</b></div><span>{{ tool.description }}</span></div>
              </li>
            </ul>
          </div>
        </div>
      </div>
      <div class="af-pager">
        <span>共 {{ localFilteredInstances.length }} 个实例 · 第 {{ localPage }} / {{ localTotalPages }} 页</span>
        <el-pagination background layout="sizes, prev, pager, next" :page-sizes="[5, 8, 20]" :page-size="localPageSize" :current-page="localPage" :total="localFilteredInstances.length" @size-change="changeLocalPageSize" @current-change="gotoLocalPage" />
      </div>
      <span slot="footer"><el-button @click="localPickerVisible = false">取消</el-button><el-button type="primary" @click="confirmLocalPicker">确定</el-button></span>
    </el-dialog>

    <!-- ------------------------------ HTTP 插件选择 ------------------------------ -->
    <el-dialog class="agent-mcp-picker-dialog" :visible.sync="httpPickerVisible" title="选择 HTTP 插件工具" width="860px" :close-on-click-modal="false">
      <div class="af-list-toolbar">
        <el-input v-model.trim="httpKeyword" class="af-list-toolbar__search" clearable prefix-icon="el-icon-search" placeholder="搜索插件名称、别名或描述" @input="httpPage = 1" />
        <span class="af-list-toolbar__spacer"></span>
        <span class="af-form-tip">已选 {{ httpDraft.length }} 个插件 · {{ httpSelectedMethodCount }} 个工具</span>
      </div>
      <div v-loading="httpLoading" class="agent-mcp-picker__body">
        <el-empty v-if="!httpLoading && !httpPlugins.length" description="暂无可用 HTTP 插件，请先在「HTTP 插件」页面创建" />
        <el-empty v-else-if="!httpLoading && !httpPagedPlugins.length" description="未找到匹配的 HTTP 插件" />
        <div v-else class="agent-mcp-picker">
          <div v-for="plugin in httpPagedPlugins" :key="plugin.id" class="agent-mcp-picker__plugin" :class="{ 'agent-mcp-picker__plugin--selected': httpPluginSelected(plugin.id) }">
            <div class="agent-mcp-picker__head">
              <el-checkbox :value="httpPluginAllChecked(plugin)" :indeterminate="httpPluginIndeterminate(plugin)" @change="toggleHttpPlugin(plugin.id, $event)" />
              <span class="agent-mcp-icon"><i class="el-icon-link"></i></span>
              <div class="agent-mcp-picker__identity"><b>{{ plugin.name }}</b><span>{{ (plugin.methods || []).length }} 个可用工具 · {{ plugin.alias }}__*</span></div>
              <button v-if="(plugin.methods || []).length" type="button" class="agent-mcp-picker__expand" :aria-expanded="httpPluginExpanded(plugin.id) ? 'true' : 'false'" @click="toggleHttpPluginExpanded(plugin.id)">
                {{ httpPluginExpanded(plugin.id) ? '收起工具' : '展开工具' }}
                <i class="el-icon-arrow-down" :class="{ 'is-expanded': httpPluginExpanded(plugin.id) }"></i>
              </button>
            </div>
            <p v-if="plugin.description" class="agent-mcp-picker__desc">{{ plugin.description }}</p>
            <ul v-if="httpPluginExpanded(plugin.id) && (plugin.methods || []).length" class="agent-mcp-picker__servers">
              <li v-for="method in plugin.methods || []" :key="method.id">
                <el-checkbox :value="httpMethodChecked(plugin.id, method.id)" @change="toggleHttpMethod(plugin.id, method.id, $event)" />
                <div class="agent-mcp-picker__server-info"><div class="agent-mcp-picker__server-head"><b>{{ method.displayName || method.methodName }}</b><el-tag size="mini" type="info" effect="plain">{{ method.methodName }}</el-tag></div><span>{{ method.methodDescription || method.toolName }}</span></div>
              </li>
            </ul>
          </div>
        </div>
      </div>
      <div class="af-pager">
        <span>共 {{ httpFilteredPlugins.length }} 个插件 · 第 {{ httpPage }} / {{ httpTotalPages }} 页</span>
        <el-pagination background layout="sizes, prev, pager, next" :page-sizes="[5, 8, 20]" :page-size="httpPageSize" :current-page="httpPage" :total="httpFilteredPlugins.length" @size-change="changeHttpPageSize" @current-change="gotoHttpPage" />
      </div>
      <span slot="footer"><el-button @click="httpPickerVisible=false">取消</el-button><el-button type="primary" @click="confirmHttpPicker">确定</el-button></span>
    </el-dialog>

    <!-- ------------------------------ MCP 插件选择 ------------------------------ -->
    <el-dialog class="agent-mcp-picker-dialog" :visible.sync="mcpPickerVisible" title="选择 MCP 插件" width="760px" :close-on-click-modal="false">
      <div class="af-list-toolbar">
        <el-input
          v-model.trim="mcpKeyword"
          class="af-list-toolbar__search"
          clearable
          prefix-icon="el-icon-search"
          placeholder="搜索 MCP 插件名称"
        />
        <span class="af-list-toolbar__spacer"></span>
        <span class="af-form-tip">已选 {{ mcpDraft.length }} 个插件</span>
      </div>

      <div v-loading="mcpLoading" class="agent-mcp-picker__body">
        <el-empty v-if="!mcpLoading && !mcpPlugins.length" description="暂无可用 MCP 插件，请先在「MCP 插件」页面创建" />
        <el-empty v-else-if="!mcpLoading && !mcpPagedPlugins.length" description="未找到匹配的 MCP 插件" />
        <div v-else class="agent-mcp-picker">
          <div
            v-for="plugin in mcpPagedPlugins"
            :key="plugin.id"
            class="agent-mcp-picker__plugin"
            :class="{ 'agent-mcp-picker__plugin--selected': mcpPluginChecked(plugin.id) }"
          >
            <div class="agent-mcp-picker__head">
              <el-checkbox :value="mcpPluginAllChecked(plugin)" :indeterminate="mcpPluginIndeterminate(plugin)" @change="toggleMcpPlugin(plugin.id, $event)"></el-checkbox>
              <span class="agent-mcp-icon">
                <span>{{ pluginInitial(plugin) }}</span>
                <img v-if="plugin.icon" :src="plugin.icon" alt="" />
              </span>
              <div class="agent-mcp-picker__identity">
                <b>{{ plugin.name }}</b>
                <span>{{ (plugin.servers || []).length }} 个 Server{{ plugin.status === 1 ? '' : ' · 已禁用' }}</span>
              </div>
              <button
                v-if="(plugin.servers || []).length"
                type="button"
                class="agent-mcp-picker__expand"
                :aria-expanded="mcpPluginExpanded(plugin.id) ? 'true' : 'false'"
                @click="toggleMcpPluginExpanded(plugin.id)"
              >
                {{ mcpPluginExpanded(plugin.id) ? '收起服务' : '展开服务' }}
                <i class="el-icon-arrow-down" :class="{ 'is-expanded': mcpPluginExpanded(plugin.id) }"></i>
              </button>
            </div>
            <p v-if="plugin.description" class="agent-mcp-picker__desc">{{ plugin.description }}</p>
            <ul v-if="mcpPluginExpanded(plugin.id) && (plugin.servers || []).length" class="agent-mcp-picker__servers">
              <li v-for="server in plugin.servers" :key="server.id">
                <el-checkbox
                  :value="mcpServerChecked(plugin.id, server.id)"
                  @change="toggleMcpServer(plugin.id, server.id, $event)"
                />
                <div class="agent-mcp-picker__server-info">
                  <div class="agent-mcp-picker__server-head">
                    <b>{{ server.serverName }}</b>
                    <el-tag size="mini" type="info" effect="plain">{{ mcpTransportLabel(server.transportType) }}</el-tag>
                    <el-tag v-if="server.status !== 1" size="mini" type="info">已禁用</el-tag>
                  </div>
                  <span :title="server.serverUrl || ''">{{ server.serverUrl || '未配置服务地址' }}</span>
                </div>
              </li>
            </ul>
            <div v-else-if="mcpPluginChecked(plugin.id) && !(plugin.servers || []).length" class="af-form-tip">该插件下暂无 Server，默认调用全部（后续新增自动生效）。</div>
          </div>
        </div>
      </div>

      <div class="af-pager">
        <span>共 {{ mcpFilteredPlugins.length }} 个插件 · 第 {{ mcpPage }} / {{ mcpTotalPages }} 页</span>
        <el-pagination
          background
          layout="sizes, prev, pager, next"
          :page-sizes="[5, 8, 20]"
          :page-size="mcpPageSize"
          :current-page="mcpPage"
          :total="mcpFilteredPlugins.length"
          @size-change="changeMcpPageSize"
          @current-change="gotoMcpPage"
        />
      </div>

      <span slot="footer">
        <el-button @click="mcpPickerVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmMcpPicker">确定</el-button>
      </span>
    </el-dialog>

    <!-- ------------------------------ 版本备注 ------------------------------ -->
    <el-dialog
      :visible.sync="remarkModalVisible"
      :title="(remarkModalHasRemark ? '编辑' : '添加') + ' V' + remarkModalVersionNo + ' 版本备注'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form label-width="88px">
        <el-form-item label="版本名称">
          <span class="af-cell__sub">{{ remarkModalVersionName || '—' }}</span>
        </el-form-item>
        <el-form-item label="版本备注">
          <el-input
            v-model="remarkDraft"
            type="textarea"
            :rows="8"
            maxlength="1024"
            show-word-limit
            placeholder="记录这个版本的改动要点、适用范围或回滚说明等（最多 1024 个字符）"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="remarkSaving" @click="closeRemarkModal">取消</el-button>
        <el-button type="primary" :loading="remarkSaving" @click="saveRemark">保存备注</el-button>
      </span>
    </el-dialog>

    <!-- ------------------------------ 版本备注输入 ------------------------------ -->
    <el-dialog
      :visible.sync="versionRemarkDialogVisible"
      title="保存并提交版本"
      width="520px"
      append-to-body
      :close-on-click-modal="false"
      :close-on-press-escape="!saving"
      :show-close="!saving"
    >
      <p class="agent-version-confirm-text">将保存当前配置，并记录一条新的历史版本（版本号 +1）。</p>
      <el-form label-width="88px" @submit.native.prevent>
        <el-form-item label="版本备注">
          <el-input
            v-model.trim="versionRemarkDraft"
            type="textarea"
            :rows="4"
            maxlength="1024"
            show-word-limit
            placeholder="补充本次提交的说明，例如：优化系统提示词、新增 MCP 工具"
          />
          <div class="af-form-tip">选填，备注会展示在版本历史中，提交后仍可随时编辑，最多 1024 个字符。</div>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="saving" @click="cancelVersionRemark">取消</el-button>
        <el-button type="danger" :loading="savingAction === 'version'" :disabled="saving" @click="submitVersionSave">保存并提交版本</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import { fetchAgentVersions, fetchChatModels, getAgent, getAgentVersion, switchAgentVersion, updateAgentPublish, updateAgentVersionRemark, upsertAgent } from '../../api/agent'
import { fetchMcpPlugins } from '../../api/mcp'
import { fetchHttpPluginOptions } from '../../api/httpPlugin'
import { fetchLocalPluginInstanceOptions } from '../../api/localPlugin'
import { getKnowledgeOptions } from '../../api/knowledge'
import AgentDebugPanel from './AgentDebugPanel.vue'
import ImageUploadField from '../../components/ImageUploadField.vue'
import LocalPluginIcon from '../../components/LocalPluginIcon.vue'

export default {
  name: 'AgentConfigPage',
  components: { AgentDebugPanel, ImageUploadField, LocalPluginIcon },
  data() {
    return {
      configSections: ['基础', '知识库', '插件', '记忆与能力'],
      activeConfigSection: 0,
      configScrollTarget: null,
      loading: true,
      saving: false,
      publishing: false,
      historyVisible: false,
      versionLoading: false,
      switchingVersion: null,
      comparingVersion: null,
      compareVisible: false,
      comparedVersionNo: null,
      comparisonRows: [],
      versionRemarkDialogVisible: false,
      savingAction: '',
      versionRemarkDraft: '',
      remarkModalVisible: false,
      remarkModalVersionNo: null,
      remarkModalVersionName: '',
      remarkModalHasRemark: false,
      remarkDraft: '',
      remarkSaving: false,
      versions: [],
      detail: {},
      models: [],
      mcpPlugins: [],
      httpPlugins: [],
      localInstances: [],
      localLoading: false,
      localPickerVisible: false,
      localDraft: [],
      expandedLocalPickerInstances: [],
      localKeyword: '',
      localPage: 1,
      localPageSize: 5,
      httpLoading: false,
      httpPickerVisible: false,
      httpDraft: [],
      expandedHttpPickerPlugins: [],
      httpKeyword: '',
      httpPage: 1,
      httpPageSize: 5,
      mcpLoading: false,
      mcpPickerVisible: false,
      mcpDraft: [],
      expandedMcpPickerPlugins: [],
      expandedPluginTypes: { local: false, mcp: false, http: false },
      expandedMcpPlugins: [],
      mcpKeyword: '',
      mcpPage: 1,
      mcpPageSize: 5,
      memorySettingsExpanded: false,
      modelParamsExpanded: false,
      form: {
        id: null,
        name: '',
        avatar: '',
        description: '',
        modelId: null,
        maxInputToken: 1000,
        maxOutputToken: null,
        systemPrompt: '',
        chatMemoryType: 1,
        chatMemoryMaxMessages: 1000,
        planEnabled: true,
        askUserEnabled: false,
        mcpPlugins: [],
        httpPlugins: [],
        localPlugins: [],
        knowledgeIds: []
      },
      knowledgeOptions: [],
      knowledgeLoading: false,
      baseline: ''
    }
  },
  computed: {
    isPublished() { return Number(this.detail.publish) === 1 },
    isDirty() { return Boolean(this.baseline) && JSON.stringify(this.form) !== this.baseline },
    publishedChatUrl() { return this.$router.resolve({ name: 'published-agent', params: { aid: this.detail.aid || '' } }).href },
    lastPublishTimeText() { return this.formatTime(this.detail.lastPublishTime) },
    httpFilteredPlugins() {
      const kw = this.httpKeyword.trim().toLowerCase()
      if (!kw) return this.httpPlugins
      return this.httpPlugins.filter((item) => [item.name, item.alias, item.description].some((value) => (value || '').toLowerCase().includes(kw)))
    },
    httpTotalPages() { return Math.max(1, Math.ceil(this.httpFilteredPlugins.length / this.httpPageSize)) },
    httpPagedPlugins() {
      const start = (this.httpPage - 1) * this.httpPageSize
      return this.httpFilteredPlugins.slice(start, start + this.httpPageSize)
    },
    httpSelectedMethodCount() {
      return this.httpDraft.reduce((total, item) => {
        const plugin = this.httpPlugins.find((entry) => Number(entry.id) === Number(item.pluginId))
        return total + ((item.pluginMethodIds || []).length || ((plugin && plugin.methods) || []).length)
      }, 0)
    },
    localFilteredInstances() {
      const kw = this.localKeyword.trim().toLowerCase()
      if (!kw) return this.localInstances
      return this.localInstances.filter((item) => [item.instanceName, item.name, item.description].some((value) => (value || '').toLowerCase().includes(kw)))
    },
    localTotalPages() { return Math.max(1, Math.ceil(this.localFilteredInstances.length / this.localPageSize)) },
    localPagedInstances() {
      const start = (this.localPage - 1) * this.localPageSize
      return this.localFilteredInstances.slice(start, start + this.localPageSize)
    },
    localSelectedToolCount() {
      return this.localDraft.reduce((total, item) => {
        const inst = this.localInstances.find((entry) => Number(entry.id) === Number(item.pluginId))
        return total + ((item.toolNames || []).length || ((inst && inst.tools) || []).length)
      }, 0)
    },
    mcpFilteredPlugins() {
      const kw = this.mcpKeyword.trim().toLowerCase()
      if (!kw) return this.mcpPlugins
      return this.mcpPlugins.filter((item) => (item.name || '').toLowerCase().includes(kw) || (item.description || '').toLowerCase().includes(kw))
    },
    mcpTotalPages() { return Math.max(1, Math.ceil(this.mcpFilteredPlugins.length / this.mcpPageSize)) },
    mcpPagedPlugins() {
      const start = (this.mcpPage - 1) * this.mcpPageSize
      return this.mcpFilteredPlugins.slice(start, start + this.mcpPageSize)
    },
    compareSides() {
      return [
        { key: 'version', title: 'V' + this.comparedVersionNo + ' 历史版本', hint: '历史配置快照' },
        { key: 'current', title: '当前最新配置', hint: '当前编辑态已保存配置' }
      ]
    },
    comparisonChangedCount() { return this.comparisonRows.filter((row) => row.changed).length }
  },
  watch: {
    localKeyword() { this.localPage = 1 },
    localPageSize() { this.localPage = 1 },
    mcpKeyword() { this.mcpPage = 1 },
    mcpPageSize() { this.mcpPage = 1 }
  },
  async created() {
    const id = this.$route.query.id
    if (!id) {
      this.$router.replace('/agents')
      return
    }
    try {
      // 三个接口并行请求，模型与插件列表失败不影响配置本体
      const [detail, modelResult, knowledgeResult, pluginList, httpPluginList, localInstanceList] = await Promise.all([
        getAgent(id),
        fetchChatModels().catch(() => null),
        getKnowledgeOptions().catch(() => null),
        fetchMcpPlugins('', true).catch(() => null),
        fetchHttpPluginOptions().catch(() => null),
        fetchLocalPluginInstanceOptions().catch(() => null)
      ])
      // /options/models 返回裸数组；数组形态直接用，兼容分页包装形态
      this.models = Array.isArray(modelResult) ? modelResult : (modelResult && modelResult.data) || []
      this.knowledgeOptions = Array.isArray(knowledgeResult) ? knowledgeResult : []
      this.applyDetail(detail)
      this.mcpPlugins = pluginList || []
      this.httpPlugins = httpPluginList || []
      this.localInstances = localInstanceList || []
    } catch (e) {
      this.toast('加载 Agent 配置失败：' + e.message, true)
    } finally {
      this.loading = false
    }
  },
  methods: {
    goToConfigSection(index) {
      const fields = this.$refs.configFields
      const heading = fields.querySelectorAll('.agent-config-section-title')[index]
      if (!heading) return
      const top = fields.scrollTop + heading.getBoundingClientRect().top - fields.getBoundingClientRect().top
      this.activeConfigSection = index
      // 靠近底部的多个标题可能共用同一个滚动终点，保留用户点击的选项。
      const target = Math.min(fields.scrollHeight - fields.clientHeight, Math.max(0, top - 18))
      this.configScrollTarget = null
      if (Math.abs(fields.scrollTop - target) < 1) return
      this.configScrollTarget = { index, top: target }
      fields.scrollTo({
        top: target,
        behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'
      })
    },
    syncConfigSection() {
      const fields = this.$refs.configFields
      const target = this.configScrollTarget
      if (target && Math.abs(fields.scrollTop - target.top) < 1) {
        this.activeConfigSection = target.index
        this.configScrollTarget = null
        return
      }
      const headings = fields.querySelectorAll('.agent-config-section-title')
      const threshold = fields.getBoundingClientRect().top + 22
      let current = 0
      headings.forEach((heading, index) => {
        if (heading.getBoundingClientRect().top <= threshold) current = index
      })
      if (fields.scrollTop + fields.clientHeight >= fields.scrollHeight - 1) current = headings.length - 1
      this.activeConfigSection = current
    },
    backToList() { this.$router.push('/agents') },
    async loadKnowledgeOptions() {
      this.knowledgeLoading = true
      try {
        const result = await getKnowledgeOptions()
        this.knowledgeOptions = Array.isArray(result) ? result : []
      } catch (e) {
        this.toast('加载知识库选项失败：' + e.message, true)
      } finally {
        this.knowledgeLoading = false
      }
    },
    applyDetail(detail) {
      this.detail = detail
      this.form = {
        id: detail.id,
        name: detail.name,
        avatar: detail.avatar || '',
        description: detail.description || '',
        modelId: detail.modelId,
        maxInputToken: detail.maxInputToken,
        maxOutputToken: detail.maxOutputToken,
        systemPrompt: detail.systemPrompt || '',
        chatMemoryType: detail.chatMemoryType || 1,
        chatMemoryMaxMessages: detail.chatMemoryMaxMessages || 1000,
        planEnabled: !(detail.capabilityConfig && detail.capabilityConfig.planEnabled === false),
        askUserEnabled: !!(detail.capabilityConfig && detail.capabilityConfig.askUserEnabled === true),
        mcpPlugins: ((detail.pluginConfig && detail.pluginConfig.mcpPlugins) || []).map((item) => ({ pluginId: item.pluginId, serverIds: item.serverIds || [] })),
        httpPlugins: ((detail.pluginConfig && detail.pluginConfig.httpPlugins) || []).map((item) => ({ pluginId: item.pluginId, pluginMethodIds: item.pluginMethodIds || [] })),
        localPlugins: ((detail.pluginConfig && detail.pluginConfig.localPlugins) || []).map((item) => ({ pluginId: item.pluginId, toolNames: [...(item.toolNames || [])] })),
        knowledgeIds: Array.isArray(detail.knowledgeIds) ? [...detail.knowledgeIds] : []
      }
      this.applySelectedModelDefaults(false)
      this.baseline = JSON.stringify(this.form)
    },
    applySelectedModelDefaults(overwrite = true) {
      const model = this.models.find((item) => Number(item.id) === Number(this.form.modelId))
      if (!model || !model.modelConfig) return
      // 优先取模型配置页保存的 model_param（后端 modelConfig 已按 model_param > 注册表 > 兜底 求值）
      if (overwrite || this.form.maxInputToken == null) this.form.maxInputToken = model.modelConfig.maxInputKTokens
      if (overwrite || this.form.maxOutputToken == null) this.form.maxOutputToken = model.modelConfig.maxOutputKTokens
    },
    // ---------- HTTP 选择 ----------
    async openHttpPicker() {
      this.httpPickerVisible = true
      this.httpKeyword = ''
      this.httpPage = 1
      this.expandedHttpPickerPlugins = []
      this.httpLoading = true
      try { this.httpPlugins = (await fetchHttpPluginOptions()) || [] } catch (e) { this.toast('加载 HTTP 插件失败：' + e.message, true) } finally { this.httpLoading = false }
      this.httpDraft = this.form.httpPlugins.map((item) => ({ pluginId: item.pluginId, pluginMethodIds: [...(item.pluginMethodIds || [])] }))
    },
    httpPluginSelected(pluginId) { return this.httpDraft.some((item) => Number(item.pluginId) === Number(pluginId)) },
    httpPluginChecked(pluginId) { return this.httpPluginSelected(pluginId) },
    httpPluginExpanded(pluginId) { return this.expandedHttpPickerPlugins.some((id) => Number(id) === Number(pluginId)) },
    toggleHttpPluginExpanded(pluginId) { if (this.httpPluginExpanded(pluginId)) this.expandedHttpPickerPlugins = this.expandedHttpPickerPlugins.filter((id) => Number(id) !== Number(pluginId)); else this.expandedHttpPickerPlugins.push(pluginId) },
    httpPluginAllChecked(plugin) { const item = this.httpDraft.find((entry) => Number(entry.pluginId) === Number(plugin.id)); if (!item) return false; const count = (plugin.methods || []).length; return !count || !item.pluginMethodIds.length || item.pluginMethodIds.length === count },
    httpPluginIndeterminate(plugin) { const item = this.httpDraft.find((entry) => Number(entry.pluginId) === Number(plugin.id)); const count = item && (item.pluginMethodIds || []).length; return Boolean(count && count < (plugin.methods || []).length) },
    httpMethodChecked(pluginId, methodId) { const item = this.httpDraft.find((entry) => Number(entry.pluginId) === Number(pluginId)); return Boolean(item && (!item.pluginMethodIds.length || item.pluginMethodIds.some((id) => Number(id) === Number(methodId)))) },
    toggleHttpPlugin(pluginId, checked) { const plugin = this.httpPlugins.find((item) => Number(item.id) === Number(pluginId)); this.httpDraft = this.httpDraft.filter((item) => Number(item.pluginId) !== Number(pluginId)); if (checked) this.httpDraft.push({ pluginId, pluginMethodIds: ((plugin && plugin.methods) || []).map((method) => method.id) }) },
    toggleHttpMethod(pluginId, methodId, checked) { let item = this.httpDraft.find((entry) => Number(entry.pluginId) === Number(pluginId)); if (!item) { if (!checked) return; item = { pluginId, pluginMethodIds: [] }; this.httpDraft.push(item) } if (checked) { if (!item.pluginMethodIds.some((id) => Number(id) === Number(methodId))) item.pluginMethodIds.push(methodId) } else { if (!item.pluginMethodIds.length) { const plugin = this.httpPlugins.find((entry) => Number(entry.id) === Number(pluginId)); item.pluginMethodIds = ((plugin && plugin.methods) || []).map((method) => method.id) } item.pluginMethodIds = item.pluginMethodIds.filter((id) => Number(id) !== Number(methodId)); if (!item.pluginMethodIds.length) this.httpDraft = this.httpDraft.filter((entry) => Number(entry.pluginId) !== Number(pluginId)) } },
    gotoHttpPage(page) { if (page < 1 || page > this.httpTotalPages) return; this.httpPage = page },
    changeHttpPageSize(size) { this.httpPageSize = size; this.httpPage = 1 },
    confirmHttpPicker() {
      this.form.httpPlugins = this.httpDraft.map((item) => ({ pluginId: item.pluginId, pluginMethodIds: [...item.pluginMethodIds] }))
      this.expandedPluginTypes.http = true
      this.httpPickerVisible = false
    },
    httpPluginName(pluginId) { const plugin = this.httpPlugins.find((item) => Number(item.id) === Number(pluginId)); return plugin ? plugin.name : '插件 #' + pluginId },
    boundHttpMethods(item) { const plugin = this.httpPlugins.find((entry) => Number(entry.id) === Number(item.pluginId)); const methods = (plugin && plugin.methods) || []; const ids = (item.pluginMethodIds || []).map(Number); return ids.length ? methods.filter((method) => ids.includes(Number(method.id))) : methods },
    removeHttpPlugin(pluginId) { this.form.httpPlugins = this.form.httpPlugins.filter((item) => Number(item.pluginId) !== Number(pluginId)) },
    removeHttpMethod(pluginId, methodId) {
      const item = this.form.httpPlugins.find((entry) => Number(entry.pluginId) === Number(pluginId))
      if (!item) return
      if (!(item.pluginMethodIds || []).length) {
        const plugin = this.httpPlugins.find((entry) => Number(entry.id) === Number(pluginId))
        item.pluginMethodIds = ((plugin && plugin.methods) || []).map((method) => method.id)
      }
      item.pluginMethodIds = item.pluginMethodIds.filter((id) => Number(id) !== Number(methodId))
      if (!item.pluginMethodIds.length) this.removeHttpPlugin(pluginId)
    },
    // ---------- 本地插件选择 ----------
    async openLocalPicker() {
      this.localPickerVisible = true
      this.localKeyword = ''
      this.localPage = 1
      this.expandedLocalPickerInstances = []
      this.localLoading = true
      try {
        this.localInstances = (await fetchLocalPluginInstanceOptions()) || []
      } catch (e) {
        this.toast('加载本地插件实例失败：' + e.message, true)
      } finally {
        this.localLoading = false
      }
      // 旧配置里 toolNames 为空数组 = 全部工具：展开成显式清单，让工具复选框能逐个取消
      this.localDraft = this.form.localPlugins.map((item) => {
        const inst = this.localInstances.find((entry) => Number(entry.id) === Number(item.pluginId))
        const allNames = ((inst && inst.tools) || []).map((tool) => tool.name)
        const picked = (item.toolNames || []).filter((name) => !allNames.length || allNames.includes(name))
        return { pluginId: item.pluginId, toolNames: picked.length ? picked : allNames }
      })
    },
    localInstanceChecked(instanceId) {
      return this.localDraft.some((item) => Number(item.pluginId) === Number(instanceId))
    },
    localInstanceAllChecked(inst) {
      const item = this.localDraft.find((entry) => Number(entry.pluginId) === Number(inst.id))
      if (!item) return false
      const total = ((inst && inst.tools) || []).length
      return Boolean(total) && (item.toolNames || []).length === total
    },
    localInstanceExpanded(instanceId) {
      return this.expandedLocalPickerInstances.some((id) => Number(id) === Number(instanceId))
    },
    toggleLocalInstanceExpanded(instanceId) {
      if (this.localInstanceExpanded(instanceId)) this.expandedLocalPickerInstances = this.expandedLocalPickerInstances.filter((id) => Number(id) !== Number(instanceId))
      else this.expandedLocalPickerInstances.push(instanceId)
    },
    localInstanceIndeterminate(inst) {
      const item = this.localDraft.find((entry) => Number(entry.pluginId) === Number(inst.id))
      if (!item) return false
      const count = (item.toolNames || []).length
      const total = ((inst && inst.tools) || []).length
      return Boolean(count && count < total)
    },
    localToolChecked(instanceId, toolName) {
      const item = this.localDraft.find((entry) => Number(entry.pluginId) === Number(instanceId))
      return Boolean(item && (item.toolNames || []).includes(toolName))
    },
    toggleLocalInstance(instanceId, checked) {
      const inst = this.localInstances.find((entry) => Number(entry.id) === Number(instanceId))
      this.localDraft = this.localDraft.filter((entry) => Number(entry.pluginId) !== Number(instanceId))
      if (checked) this.localDraft.push({ pluginId: instanceId, toolNames: ((inst && inst.tools) || []).map((tool) => tool.name) })
    },
    toggleLocalTool(instanceId, toolName, checked) {
      let item = this.localDraft.find((entry) => Number(entry.pluginId) === Number(instanceId))
      if (!item) {
        if (!checked) return
        item = { pluginId: instanceId, toolNames: [] }
        this.localDraft.push(item)
      }
      if (checked) {
        if (!item.toolNames.includes(toolName)) item.toolNames.push(toolName)
      } else {
        item.toolNames = item.toolNames.filter((name) => name !== toolName)
        // 该插件下已无勾选工具 → 移除绑定记录，避免「空数组 = 全部工具」的语义歧义
        if (!item.toolNames.length) this.localDraft = this.localDraft.filter((entry) => Number(entry.pluginId) !== Number(instanceId))
      }
    },
    confirmLocalPicker() {
      this.form.localPlugins = this.localDraft.map((item) => ({ pluginId: item.pluginId, toolNames: [...item.toolNames] }))
      this.expandedPluginTypes.local = true
      this.localPickerVisible = false
    },
    gotoLocalPage(page) { if (page < 1 || page > this.localTotalPages) return; this.localPage = page },
    changeLocalPageSize(size) { this.localPageSize = size; this.localPage = 1 },
    localInstanceOf(instanceId) {
      return this.localInstances.find((item) => Number(item.id) === Number(instanceId))
    },
    localInstanceName(instanceId) {
      const inst = this.localInstanceOf(instanceId)
      return inst ? inst.instanceName : '插件实例 #' + instanceId
    },
    localInstanceCode(instanceId) {
      const inst = this.localInstanceOf(instanceId)
      return (inst && inst.code) || ''
    },
    boundLocalTools(item) {
      const inst = this.localInstanceOf(item.pluginId)
      const tools = (inst && inst.tools) || []
      const names = item.toolNames || []
      return names.length ? tools.filter((tool) => names.includes(tool.name)) : tools
    },
    removeLocalPlugin(pluginId) {
      this.form.localPlugins = this.form.localPlugins.filter((item) => Number(item.pluginId) !== Number(pluginId))
    },
    removeLocalTool(pluginId, toolName) {
      const item = this.form.localPlugins.find((entry) => Number(entry.pluginId) === Number(pluginId))
      if (!item) return
      if (!(item.toolNames || []).length) {
        const inst = this.localInstanceOf(pluginId)
        item.toolNames = ((inst && inst.tools) || []).map((tool) => tool.name)
      }
      item.toolNames = item.toolNames.filter((name) => name !== toolName)
      if (!item.toolNames.length) this.removeLocalPlugin(pluginId)
    },
    // ---------- MCP 选择 ----------
    async openMcpPicker() {
      this.mcpPickerVisible = true
      this.mcpKeyword = ''
      this.mcpPage = 1
      this.expandedMcpPickerPlugins = []
      this.mcpLoading = true
      try {
        this.mcpPlugins = (await fetchMcpPlugins('', true)) || []
      } catch (e) {
        this.toast('加载 MCP 插件失败：' + e.message, true)
      } finally {
        this.mcpLoading = false
      }
      // 旧配置里 serverIds 为空数组 = 全部 Server：展开成显式清单，让 Server 复选框能逐个取消
      this.mcpDraft = this.form.mcpPlugins.map((item) => {
        const servers = this.mcpPluginServers(item.pluginId)
        const allIds = servers.map((server) => server.id)
        const picked = (item.serverIds || []).map(Number).filter((id) => !allIds.length || allIds.includes(Number(id)))
        return { pluginId: item.pluginId, serverIds: picked.length ? picked : allIds }
      })
    },
    mcpPluginChecked(pluginId) { return this.mcpDraft.some((item) => Number(item.pluginId) === Number(pluginId)) },
    mcpPluginExpanded(pluginId) { return this.expandedMcpPickerPlugins.some((id) => Number(id) === Number(pluginId)) },
    toggleMcpPluginExpanded(pluginId) {
      if (this.mcpPluginExpanded(pluginId)) {
        this.expandedMcpPickerPlugins = this.expandedMcpPickerPlugins.filter((id) => Number(id) !== Number(pluginId))
      } else {
        this.expandedMcpPickerPlugins.push(pluginId)
      }
    },
    mcpServerChecked(pluginId, serverId) {
      const item = this.mcpDraft.find((entry) => Number(entry.pluginId) === Number(pluginId))
      return Boolean(item && item.serverIds.some((id) => Number(id) === Number(serverId)))
    },
    /** 全选：该插件下全部 Server 都已在显式清单中（无 Server 的插件：有绑定记录即视为全部）。 */
    mcpPluginAllChecked(plugin) {
      const item = this.mcpDraft.find((entry) => Number(entry.pluginId) === Number(plugin.id))
      if (!item) return false
      const total = ((plugin && plugin.servers) || []).length
      return !total || (item.serverIds || []).length === total
    },
    /** 半选：部分 Server 被勾选。 */
    mcpPluginIndeterminate(plugin) {
      const item = this.mcpDraft.find((entry) => Number(entry.pluginId) === Number(plugin.id))
      if (!item) return false
      const count = (item.serverIds || []).length
      const total = ((plugin && plugin.servers) || []).length
      return Boolean(count && count < total)
    },
    toggleMcpPlugin(pluginId, checked) {
      const plugin = this.mcpPlugins.find((entry) => Number(entry.id) === Number(pluginId))
      const allIds = ((plugin && plugin.servers) || []).map((server) => server.id)
      this.mcpDraft = this.mcpDraft.filter((item) => Number(item.pluginId) !== Number(pluginId))
      if (checked) this.mcpDraft.push({ pluginId, serverIds: allIds })
    },
    toggleMcpServer(pluginId, serverId, checked) {
      let item = this.mcpDraft.find((entry) => Number(entry.pluginId) === Number(pluginId))
      if (!item) {
        if (!checked) return
        item = { pluginId, serverIds: [] }
        this.mcpDraft.push(item)
      }
      if (checked) {
        if (!item.serverIds.some((id) => Number(id) === Number(serverId))) item.serverIds.push(serverId)
      } else {
        item.serverIds = item.serverIds.filter((id) => Number(id) !== Number(serverId))
        // 该插件下已无勾选 Server → 移除绑定记录，避免「空数组 = 全部 Server」的语义歧义
        if (!item.serverIds.length) this.mcpDraft = this.mcpDraft.filter((entry) => Number(entry.pluginId) !== Number(pluginId))
      }
    },
    gotoMcpPage(page) { if (page < 1 || page > this.mcpTotalPages) return; this.mcpPage = page },
    changeMcpPageSize(size) { this.mcpPageSize = size; this.mcpPage = 1 },
    confirmMcpPicker() {
      this.form.mcpPlugins = this.mcpDraft.map((item) => ({ pluginId: item.pluginId, serverIds: [...item.serverIds] }))
      this.expandedPluginTypes.mcp = true
      this.mcpPickerVisible = false
    },
    mcpPluginServers(pluginId) {
      const plugin = this.mcpPlugins.find((item) => Number(item.id) === Number(pluginId))
      return (plugin && plugin.servers) || []
    },
    boundMcpServers(item) {
      const servers = this.mcpPluginServers(item.pluginId)
      const ids = (item.serverIds || []).map(Number)
      if (!ids.length) return servers
      return servers.filter((server) => ids.includes(Number(server.id)))
    },
    mcpPluginName(pluginId) {
      const plugin = this.mcpPlugins.find((item) => Number(item.id) === Number(pluginId))
      return plugin ? plugin.name : '插件 #' + pluginId
    },
    mcpPluginIcon(pluginId) {
      const plugin = this.mcpPlugins.find((item) => Number(item.id) === Number(pluginId))
      return (plugin && plugin.icon) || ''
    },
    pluginInitial(plugin) { return ((plugin && plugin.name) || 'M').trim().charAt(0).toUpperCase() || 'M' },
    mcpPluginInitial(pluginId) {
      const plugin = this.mcpPlugins.find((item) => Number(item.id) === Number(pluginId))
      return this.pluginInitial(plugin)
    },
    mcpTransportLabel(type) {
      const labels = { 1: 'Streamable HTTP', 2: 'SSE' }
      return labels[Number(type)] || '未知协议'
    },
    removeMcpPlugin(pluginId) {
      this.form.mcpPlugins = this.form.mcpPlugins.filter((item) => Number(item.pluginId) !== Number(pluginId))
    },
    async save(submitVersion) {
      if (!this.form.name || !this.form.modelId || !this.form.systemPrompt) {
        this.toast('请完整填写 Agent 配置', true)
        return false
      }
      this.saving = true
      try {
        const { mcpPlugins, httpPlugins, localPlugins, planEnabled, askUserEnabled, knowledgeIds, ...basicForm } = this.form
        const detail = await upsertAgent({ ...basicForm, knowledgeIds: knowledgeIds || [], capabilityConfig: { planEnabled, askUserEnabled }, pluginConfig: { mcpPlugins, httpPlugins, localPlugins }, submitVersion, versionRemark: submitVersion ? this.versionRemarkDraft : '' })
        this.applyDetail(detail)
        this.toast(submitVersion ? 'Agent 配置已保存并提交 V' + detail.submittedVersionNo : 'Agent 配置已保存')
        if (this.historyVisible) await this.loadVersions()
        return true
      } catch (e) {
        this.toast('保存失败：' + e.message, true)
        return false
      } finally {
        this.saving = false
      }
    },
    /** 快速保存：只保存当前配置，不记录版本（无确认弹窗）。 */
    async quickSave() {
      if (this.saving || this.publishing || this.loading) return
      this.savingAction = 'save'
      try {
        await this.save(false)
      } finally {
        this.savingAction = ''
      }
    },
    /** 打开「保存并提交版本」时先校验配置完整性。 */
    openVersionRemarkDialog() {
      if (this.saving || this.publishing || this.loading) return
      if (!this.form.name || !this.form.modelId || !this.form.systemPrompt) {
        this.toast('请完整填写 Agent 配置', true)
        return
      }
      this.versionRemarkDraft = ''
      this.versionRemarkDialogVisible = true
    },
    cancelVersionRemark() {
      if (this.saving) return
      this.versionRemarkDialogVisible = false
      this.versionRemarkDraft = ''
    },
    /** 提交版本：保存当前配置并生成一条新的历史版本记录。 */
    async submitVersionSave() {
      if (this.saving) return
      this.savingAction = 'version'
      try {
        const saved = await this.save(true)
        if (saved) {
          this.versionRemarkDialogVisible = false
          this.versionRemarkDraft = ''
        }
      } finally {
        this.savingAction = ''
      }
    },
    // ---------- 版本备注 ----------
    openRemarkModal(version) {
      this.remarkModalVersionNo = version.versionNo
      this.remarkModalVersionName = version.name || ''
      this.remarkModalHasRemark = Boolean(version.versionRemark)
      this.remarkDraft = version.versionRemark || ''
      this.remarkModalVisible = true
    },
    closeRemarkModal() {
      if (this.remarkSaving) return
      this.remarkModalVisible = false
      this.remarkModalVersionNo = null
      this.remarkModalVersionName = ''
      this.remarkModalHasRemark = false
      this.remarkDraft = ''
    },
    async saveRemark() {
      const version = this.versions.find((item) => Number(item.versionNo) === Number(this.remarkModalVersionNo))
      if (!version) return this.closeRemarkModal()
      const versionRemark = (this.remarkDraft || '').trim()
      if (versionRemark.length > 1024) {
        this.toast('版本备注不能超过 1024 个字符', true)
        return
      }
      this.remarkSaving = true
      try {
        const updated = await updateAgentVersionRemark(this.detail.id, version.versionNo, versionRemark)
        version.versionRemark = updated && updated.versionRemark != null ? updated.versionRemark : versionRemark
        this.toast('V' + version.versionNo + (versionRemark ? ' 备注已更新' : ' 备注已清空'))
        this.remarkModalVisible = false
        this.remarkModalVersionNo = null
        this.remarkModalVersionName = ''
        this.remarkModalHasRemark = false
        this.remarkDraft = ''
      } catch (e) {
        this.toast('更新版本备注失败：' + e.message, true)
      } finally {
        this.remarkSaving = false
      }
    },
    async publish() {
      if (this.publishing) return
      const republish = this.isPublished
      if (republish && this.isDirty) {
        try {
          await this.$confirm('当前有未保存的修改，重新发布只会同步「已保存」的最新配置。是否继续？', '重新发布', { type: 'warning' })
        } catch (_e) {
          return
        }
      }
      this.publishing = 'publish'
      try {
        this.detail = await updateAgentPublish(this.detail.id, true)
        this.toast(republish ? 'Agent 已重新发布（已同步最新保存的配置）' : 'Agent 已发布')
      } catch (e) {
        this.toast((republish ? '重新发布' : '发布') + '失败：' + e.message, true)
      } finally {
        this.publishing = ''
      }
    },
    async unpublish() {
      if (this.publishing) return
      this.publishing = 'unpublish'
      try {
        this.detail = await updateAgentPublish(this.detail.id, false)
        this.toast('Agent 已停止发布')
      } catch (e) {
        this.toast('停止发布失败：' + e.message, true)
      } finally {
        this.publishing = ''
      }
    },
    async openHistory() {
      this.historyVisible = true
      await this.loadVersions()
    },
    async loadVersions() {
      this.versionLoading = true
      try {
        this.versions = (await fetchAgentVersions(this.detail.id)) || []
      } catch (e) {
        this.toast('加载版本历史失败：' + e.message, true)
      } finally {
        this.versionLoading = false
      }
    },
    async switchToVersion(version) {
      try {
        await this.$confirm('切换后将把 V' + version.versionNo + ' 的配置回填到编辑页，仅修改页面内容，不会保存。是否继续？', '切换版本', { type: 'warning' })
      } catch (_e) {
        return
      }
      this.switchingVersion = version.versionNo
      try {
        const snapshot = await switchAgentVersion(this.detail.id, version.versionNo)
        this.applyVersionToForm(snapshot)
        this.historyVisible = false
        this.toast('已载入 V' + version.versionNo + ' 配置，尚未保存')
      } catch (e) {
        this.toast('切换版本失败：' + e.message, true)
      } finally {
        this.switchingVersion = null
      }
    },
    applyVersionToForm(version) {
      const config = this.parseAgentConfig(version.agentConfig)
      this.form = {
        ...this.form,
        name: version.name,
        description: version.description || '',
        modelId: config.modelId,
        maxInputToken: config.maxInputToken,
        maxOutputToken: config.maxOutputToken,
        systemPrompt: config.systemPrompt,
        chatMemoryType: config.chatMemoryType,
        chatMemoryMaxMessages: config.chatMemoryMaxMessages,
        planEnabled: config.planEnabled,
        askUserEnabled: config.askUserEnabled
      }
    },
    async compareWithCurrent(version) {
      this.comparingVersion = version.versionNo
      try {
        const [historical, current] = await Promise.all([getAgentVersion(this.detail.id, version.versionNo), getAgent(this.detail.id)])
        this.comparedVersionNo = version.versionNo
        this.comparisonRows = this.buildComparisonRows(historical, current)
        this.compareVisible = true
      } catch (e) {
        this.toast('加载版本对比失败：' + e.message, true)
      } finally {
        this.comparingVersion = null
      }
    },
    closeCompare() {
      this.compareVisible = false
      this.comparedVersionNo = null
      this.comparisonRows = []
    },
    comparisonValue(key, side) {
      const row = this.comparisonRows.find((item) => item.key === key)
      return row ? row[side + 'Value'] : '—'
    },
    comparisonChanged(key) {
      const row = this.comparisonRows.find((item) => item.key === key)
      return Boolean(row && row.changed)
    },
    buildComparisonRows(historical, current) {
      const versionConfig = this.parseAgentConfig(historical.agentConfig)
      const currentConfig = {
        systemPrompt: current.systemPrompt || '',
        modelId: current.modelId,
        maxInputToken: current.maxInputToken,
        maxOutputToken: current.maxOutputToken,
        chatMemoryType: current.chatMemoryType || 1,
        chatMemoryMaxMessages: current.chatMemoryMaxMessages || 1000,
        planEnabled: !(current.capabilityConfig && current.capabilityConfig.planEnabled === false),
        askUserEnabled: !!(current.capabilityConfig && current.capabilityConfig.askUserEnabled === true)
      }
      const fields = [
        { key: 'name', label: 'Agent 名称', versionValue: historical.name || '', currentValue: current.name || '' },
        { key: 'description', label: 'Agent 描述', versionValue: historical.description || '', currentValue: current.description || '' },
        { key: 'systemPrompt', label: 'Prompt 提示词', versionValue: versionConfig.systemPrompt, currentValue: currentConfig.systemPrompt },
        { key: 'modelId', label: '对话模型', versionValue: this.modelLabel(versionConfig.modelId), currentValue: this.modelLabel(currentConfig.modelId) },
        { key: 'maxInputToken', label: '最大上下文(k)', versionValue: versionConfig.maxInputToken, currentValue: currentConfig.maxInputToken },
        { key: 'maxOutputToken', label: '最大输出(k)', versionValue: versionConfig.maxOutputToken, currentValue: currentConfig.maxOutputToken },
        { key: 'chatMemoryType', label: '记忆类型', versionValue: this.memoryTypeLabel(versionConfig.chatMemoryType), currentValue: this.memoryTypeLabel(currentConfig.chatMemoryType) },
        { key: 'chatMemoryMaxMessages', label: '最大记忆消息数', versionValue: String(versionConfig.chatMemoryMaxMessages), currentValue: String(currentConfig.chatMemoryMaxMessages) },
        { key: 'planEnabled', label: '任务计划', versionValue: versionConfig.planEnabled ? '开启' : '关闭', currentValue: currentConfig.planEnabled ? '开启' : '关闭' },
        { key: 'askUserEnabled', label: '询问用户', versionValue: versionConfig.askUserEnabled ? '开启' : '关闭', currentValue: currentConfig.askUserEnabled ? '开启' : '关闭' }
      ]
      return fields.map((field) => ({
        ...field,
        versionValue: field.versionValue || '—',
        currentValue: field.currentValue || '—',
        changed: String(field.versionValue || '') !== String(field.currentValue || '')
      }))
    },
    parseAgentConfig(raw) {
      try {
        const config = JSON.parse(raw || '{}')
        const chatModel = config.chatModel || {}
        const memory = config.chatMemoryConfig || {}
        let memoryConfig = {}
        try {
          memoryConfig = JSON.parse(memory.memoryConfig || '{}')
        } catch (_e) {
          memoryConfig = {}
        }
        return {
          systemPrompt: config.systemPrompt || '',
          modelId: chatModel.llm_model_id ?? chatModel.llmModelId ?? null,
          maxInputToken: chatModel.maxInputToken ?? null,
          maxOutputToken: chatModel.maxOutputToken ?? null,
          chatMemoryType: memory.type || 1,
          chatMemoryMaxMessages: memoryConfig.maxMessage || 1000,
          planEnabled: !(config.capabilityConfig && config.capabilityConfig.planEnabled === false),
          askUserEnabled: !!(config.capabilityConfig && config.capabilityConfig.askUserEnabled === true),
          knowledgeIds: (config.knowledgeConfig && config.knowledgeConfig.knowledgeIds) || []
        }
      } catch (_e) {
        return { systemPrompt: '', modelId: null, maxInputToken: null, maxOutputToken: null, chatMemoryType: 1, chatMemoryMaxMessages: 1000, planEnabled: true, askUserEnabled: false, knowledgeIds: [] }
      }
    },
    modelLabel(modelId) {
      const model = this.models.find((item) => Number(item.id) === Number(modelId))
      return model ? model.name + '（' + (model.modelName || model.modelname || '') + '）' : modelId == null ? '—' : '模型 ID: ' + modelId
    },
    memoryTypeLabel(type) { return Number(type) === 1 ? '窗口会话记忆' : '记忆类型 ' + type },
    formatTime(value) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '—' },
    toast(text, error = false) {
      this.$message({ message: text, type: error ? 'error' : 'success', duration: 2800 })
    }
  }
}
</script>

<style lang="scss">
@use '../../styles/admin/tokens' as *;
.agent-config-page { min-height: 100vh; background: #f5f7fa; color: $color-text; }
.agent-config-head { height: 64px; display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 0 20px 0 24px; border-bottom: 1px solid $color-border; background: #fff; }
.agent-config-head__main { display: flex; min-width: 0; align-items: center; gap: 10px; }
.agent-config-head__main > .el-button + * { margin-left: 0; }
.agent-config-back { padding: 0 2px; color: $color-text-secondary; font-size: 13px; &:hover, &:focus { color: $color-brand; } }
.agent-config-visit { display: inline-flex; height: 28px; align-items: center; gap: 4px; margin-left: 4px; padding: 0 11px; border: 1px solid rgba(64, 128, 255, .38); border-radius: 6px; background: rgba(64, 128, 255, .09); color: $color-brand-dark; font-size: 13px; font-weight: 600; text-decoration: none; transition: background .15s, border-color .15s, color .15s; i { font-size: 14px; } &__external { margin-left: 1px; font-size: 12px; opacity: .75; } &:hover { border-color: $color-brand; background: $color-brand; color: #fff; text-decoration: none; } }
.agent-config-head-actions { display: flex; flex: 0 0 auto; align-items: center; gap: 8px; }
.agent-config-head-actions > .el-button + .el-button { margin-left: 0; }
.agent-config-head-actions .el-button-group > .el-button + .el-button { margin-left: -1px; }
.agent-head-divider { width: 1px; height: 18px; flex: 0 0 1px; background: $color-border-strong; }
.agent-config-title { display: flex; min-width: 0; align-items: center; gap: 4px; strong { max-width: 240px; overflow: hidden; color: $color-text; font-size: 16px; font-weight: 700; text-overflow: ellipsis; white-space: nowrap; } }
.agent-config-title__loading { color: $color-text-muted !important; font-weight: 600 !important; }
.agent-config-title__aid { overflow: hidden; color: $color-text-muted; font-family: $font-mono; font-size: 11.5px; text-overflow: ellipsis; white-space: nowrap; }
@keyframes agent-skeleton-shimmer { 0% { background-position: -320px 0; } 100% { background-position: 320px 0; } }
@keyframes agent-panel-in { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: none; } }
.agent-skeleton {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px;
  span {
    height: 12px;
    border-radius: 6px;
    background: linear-gradient(90deg, #eef1f6 25%, #f7f9fc 37%, #eef1f6 63%);
    background-size: 640px 100%;
    animation: agent-skeleton-shimmer 1.15s linear infinite;
  }
  &--prompt { flex: 1; padding-top: 22px; }
  &--summary { flex-direction: row; padding: 0 0 4px; gap: 10px; span { flex: 1; height: 58px; border-radius: 8px; } }
  &--center { flex: 1; align-items: center; justify-content: center; gap: 10px; span { width: 40%; height: 14px; } }
}
.agent-skeleton-row {
  height: 38px;
  border-radius: 8px;
  background: linear-gradient(90deg, #eef1f6 25%, #f7f9fc 37%, #eef1f6 63%);
  background-size: 640px 100%;
  animation: agent-skeleton-shimmer 1.15s linear infinite;
}
.agent-debug-skeleton { min-height: 0; }
.agent-config-layout > section,
.agent-config-layout > aside { animation: agent-panel-in .26s cubic-bezier(.4, 0, .2, 1) both; }
.agent-config-layout > section:nth-child(2) { animation-delay: .04s; }
.agent-config-layout > aside:last-child { animation-delay: .08s; }
.agent-config-layout--loading .agent-config-form,
.agent-config-layout--loading textarea { pointer-events: none; }
.agent-config-layout { height: calc(100vh - 64px); display: grid; grid-template-columns: minmax(260px, .78fr) minmax(300px, .9fr) minmax(400px, 1.32fr); gap: 12px; padding: 12px; }
.agent-config-prompt textarea { flex: 1; width: 100%; resize: none; border: 0; outline: 0; padding: 18px; color: $color-text; font: 13px/1.75 $font-mono; }
.agent-config-details > .agent-config-panel__head { padding-bottom: 8px; border-bottom: 0; }
.agent-section-nav {
  display: flex;
  flex: none;
  flex-wrap: wrap;
  gap: 4px;
  padding: 0 10px 10px;
  border-bottom: 1px solid $color-border;
  box-shadow: 0 4px 12px rgba(15, 23, 42, .04);
  button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    flex: auto;
    gap: 4px;
    padding: 5px 4px;
    border: 1px solid transparent;
    border-radius: 999px;
    background: transparent;
    color: $color-text-muted;
    font-family: inherit;
    font-size: 12px;
    font-weight: 500;
    line-height: 16px;
    white-space: nowrap;
    cursor: pointer;
    transition: background .18s, color .18s;
    &:hover { background: $color-hover; color: $color-text; }
    &[aria-current] { background: $color-brand-soft; color: $color-brand-dark; border-color: rgba(64, 158, 255, .2); }
    &:disabled { cursor: default; opacity: .6; }
  }
  span { font-size: 10px; font-weight: 700; opacity: .8; }
}
.agent-config-fields { display: flex; flex-direction: column; gap: 18px; padding: 18px; overflow-y: auto; }
.agent-config-details .agent-config-form { flex: none; }
@media (max-width: 1100px) {
  .agent-config-details { max-height: 85vh; }
}
.agent-config-form {
  display: flex;
  flex-direction: column;
  gap: 4px;
  > .agent-config-overview,
  > .el-form-item {
    margin-left: 12px;
    min-width: 0;
  }
  > .el-form-item {
    margin-bottom: 12px;
    > .el-form-item__label {
      display: block;
      padding: 0 0 6px;
      text-align: left;
      line-height: 20px;
    }
  }
}
.agent-model-settings { margin-top: 10px; }
.agent-capability-list { display: flex; flex-direction: column; gap: 8px; }
.agent-capability-row { display: flex; align-items: center; gap: 12px; min-height: 28px; white-space: nowrap; }
.agent-capability-name { flex: 0 0 72px; color: $color-text-secondary; font-size: 13px; }
.agent-setting-tip { color: $color-text-muted; font-size: 13px; cursor: help; }
.agent-setting-tip:hover { color: $color-brand; }
.agent-memory-settings { margin-top: 10px; overflow: hidden; border: 1px solid #dce7f3; border-radius: 9px; background: #f8fbff; }
.agent-memory-settings__head { display: flex; width: 100%; height: 40px; align-items: center; gap: 8px; padding: 0 10px; border: 0; background: #f1f6fc; cursor: pointer; font-family: inherit; line-height: 1.4; text-align: left; transition: background .15s; > div { min-width: 0; flex: 1; } b { display: block; color: $color-text-secondary; font-size: 12.5px; } &:hover, &:focus { outline: 0; background: #eaf2fb; } }
.agent-memory-settings__icon { display: inline-flex; width: 24px; height: 24px; flex: 0 0 24px; align-items: center; justify-content: center; border-radius: 6px; background: #fff; color: $color-brand; box-shadow: 0 1px 3px rgba(45, 82, 128, .09); font-size: 13px; }
.agent-memory-settings__arrow { flex: 0 0 auto; color: $color-text-muted; font-size: 12px; transition: transform .2s; &.is-expanded { transform: rotate(180deg); } }
.agent-memory-settings__field { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 12px; border-top: 1px solid #e3ebf4; line-height: 1.4; .el-input-number { width: 140px; flex: 0 0 140px; } }
.agent-memory-settings__label { display: flex; min-width: 0; flex-direction: column; gap: 3px; > span { color: $color-text-secondary; font-size: 12.5px; font-weight: 600; } small { color: $color-text-muted; font-size: 11px; line-height: 1.5; } }
.agent-config-group { display: flex; flex-direction: column; padding: 14px 14px 0; border: 1px solid $color-border; border-radius: 9px; }
.agent-config-group__title { color: $color-text-secondary; font-size: 13px; font-weight: 700; margin-bottom: 12px; }
.agent-config-overview { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.agent-config-summary { display: flex; flex-direction: column; gap: 6px; padding: 12px; border-radius: 8px; background: $color-sidebar; span { color: $color-text-muted; font-size: 11px; } code, b { overflow: hidden; color: $color-text-secondary; font-size: 12px; text-overflow: ellipsis; } }
.agent-config-form > .agent-config-overview {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin-bottom: 12px;
}
.agent-config-section-title {
  display: flex;
  align-items: center;
  gap: 9px;
  margin: 0 0 8px;
  color: $color-text;
  font-size: 14px;
  font-weight: 600;
  line-height: 22px;

  &::before {
    content: '';
    width: 3px;
    height: 15px;
    border-radius: 2px;
    background: $color-brand;
  }

  &:not(:first-child) {
    border-top: 1px solid $color-border;
    padding-top: 18px;
  }
}
.agent-knowledge-binding {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  .el-select { flex: 1; min-width: 0; }
  .el-select__tags .el-tag {
    max-width: calc(100% - 6px);
    height: auto;
    padding-block: 2px;
    line-height: 18px;
  }
  .el-select__tags-text {
    white-space: normal;
    overflow-wrap: anywhere;
  }
  .el-button { flex: none; padding-inline: 10px; }
}
.agent-plugin-group {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 10px;
  line-height: 1.5;
  &__section {
    min-width: 0;
    border: 1px solid $color-border;
    border-radius: 10px;
    background: #fff;
  }
  &__head {
    display: flex;
    align-items: center;
    gap: 10px;
    padding-right: 12px;
    .el-button { flex: none; color: $color-brand-dark; }
  }
  &__toggle {
    display: grid;
    grid-template-columns: auto minmax(0, 1fr) auto;
    align-items: center;
    column-gap: 10px;
    flex: 1;
    min-width: 0;
    padding: 10px 0 10px 12px;
    border: 0;
    border-radius: 9px;
    background: transparent;
    font: inherit;
    text-align: left;
    cursor: pointer;
    strong { color: $color-text; font-size: 13px; font-weight: 600; }
    &:focus-visible { outline: 2px solid $color-brand; }
    &:hover strong, &:hover .agent-plugin-group__arrow { color: $color-brand; }
    &[aria-expanded="true"] .agent-plugin-group__arrow { transform: rotate(90deg); }
  }
  &__arrow {
    grid-area: 1 / 3 / 3 / 4;
    color: $color-text-muted;
    font-size: 14px;
    transition: transform .2s ease;
  }
  &__body { padding: 0 12px 12px; }
  &__empty { font-size: 12px; color: $color-text-muted; padding-left: 38px; }
  &__icon {
    grid-row: 1 / 3;
    display: inline-grid;
    place-items: center;
    width: 28px;
    height: 28px;
    border-radius: 7px;
    &--local { color: $color-brand-dark; background: $color-brand-soft; }
    &--mcp { color: #7251c9; background: #f1edff; }
    &--http { color: #087f78; background: #e4f7f3; }
  }
  &__count {
    grid-column: 2;
    color: $color-text-muted;
    font-size: 12px;
    &.is-bound { color: $color-brand-dark; }
  }
}
.agent-mcp-collapse { border: 1px solid $color-border; border-radius: 9px; overflow: hidden; .el-collapse-item__header { height: 46px; padding: 0 12px; border-bottom-color: $color-border; background: $color-sidebar; font-size: 12.5px; } .el-collapse-item__wrap { border-bottom-color: $color-border; background: #fff; } .el-collapse-item:last-child .el-collapse-item__header, .el-collapse-item:last-child .el-collapse-item__wrap { border-bottom: 0; } .el-collapse-item__content { padding-bottom: 0; } }
.agent-mcp-item__title { display: flex; width: 100%; min-width: 0; align-items: center; gap: 8px; b { flex: 0 1 auto; min-width: 0; overflow: hidden; font-size: 12.5px; text-overflow: ellipsis; white-space: nowrap; } }
.agent-mcp-item__remove { margin-left: auto; padding: 0 2px; font-size: 12px; }
.agent-mcp-servers { margin: 0; padding: 8px 12px 10px 26px; list-style: none; display: flex; flex-direction: column; gap: 4px; li { display: flex; align-items: center; gap: 6px; min-width: 0; color: $color-text-secondary; font-size: 12.5px; line-height: 1.6; i { flex: 0 0 auto; color: $color-text-muted; font-size: 13px; } } }
.agent-mcp-servers__name { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.agent-mcp-servers__code { flex: 0 1 auto; min-width: 0; max-width: 48%; overflow: hidden; color: $color-text-muted; font-size: 11px; text-overflow: ellipsis; white-space: nowrap; }
.agent-mcp-servers__empty { padding: 2px 0; color: $color-text-muted; font-size: 12px; }
.agent-mcp-servers__remove { margin-left: auto; padding: 0 2px; font-size: 12px; line-height: 1; }
.agent-mcp-icon { position: relative; display: inline-flex; width: 38px; height: 38px; flex: 0 0 38px; align-items: center; justify-content: center; overflow: hidden; border: 1px solid #dbe6f3; border-radius: 10px; background: linear-gradient(145deg, #edf5ff, #f8fbff); color: $color-brand; font-size: 15px; font-weight: 700; box-shadow: 0 2px 7px rgba(51, 91, 140, .08); img { position: absolute; inset: 0; width: 100%; height: 100%; background: #fff; object-fit: cover; } &--compact { width: 28px; height: 28px; flex-basis: 28px; border-radius: 7px; font-size: 12px; box-shadow: none; } }
.agent-mcp-picker-dialog { .el-dialog__body { padding-top: 16px; padding-bottom: 12px; } .el-dialog__footer { padding-top: 12px; border-top: 1px solid $color-border; } }
.agent-mcp-picker__body { height: 430px; margin-top: 14px; overflow-y: auto; padding: 3px 6px 3px 2px; border-radius: 10px; scrollbar-gutter: stable; }
.agent-mcp-picker { display: flex; flex-direction: column; gap: 10px; }
.agent-mcp-picker__plugin { padding: 14px 16px; border: 1px solid $color-border; border-radius: 11px; background: #fff; box-shadow: 0 2px 8px rgba(31, 56, 88, .035); transition: border-color .18s, box-shadow .18s, background .18s; &:hover { border-color: #bdd1ea; box-shadow: 0 5px 16px rgba(52, 92, 142, .08); } &--selected { border-color: #8eb3e5; background: #f8fbff; box-shadow: 0 0 0 2px rgba(59, 111, 182, .06); } }
.agent-mcp-picker__head { display: flex; align-items: center; gap: 11px; > .el-checkbox { margin-right: 0; } }
.agent-mcp-picker__identity { display: flex; min-width: 0; flex: 1; flex-direction: column; gap: 3px; b { overflow: hidden; color: $color-text; font-size: 14px; text-overflow: ellipsis; white-space: nowrap; } span { color: $color-text-muted; font-size: 11.5px; } }
.agent-mcp-picker__expand { display: inline-flex; flex: 0 0 auto; align-items: center; gap: 5px; padding: 6px 8px; border: 0; border-radius: 6px; background: transparent; color: $color-brand-dark; cursor: pointer; font-size: 12px; transition: background .15s, color .15s; i { font-size: 11px; transition: transform .2s; &.is-expanded { transform: rotate(180deg); } } &:hover, &:focus { outline: 0; background: #eaf2fc; color: $color-brand; } }
.agent-mcp-picker__desc { margin: 10px 0 0 69px; overflow: hidden; color: $color-text-secondary; font-size: 12px; line-height: 1.55; text-overflow: ellipsis; white-space: nowrap; }
.agent-mcp-picker__servers { display: flex; flex-direction: column; gap: 7px; margin: 12px 0 0 69px; padding: 10px 12px; border: 1px solid #dce8f5; border-radius: 8px; background: #eef4fb; list-style: none; li { display: flex; min-width: 0; align-items: center; gap: 9px; padding: 8px 10px; border: 1px solid rgba(205, 220, 238, .8); border-radius: 7px; background: rgba(255, 255, 255, .72); color: $color-text-secondary; i { flex: 0 0 auto; color: #7694b8; font-size: 14px; } > .el-checkbox { flex: 0 0 auto; margin-right: 0; } } }
.agent-mcp-picker__server-info { display: flex; min-width: 0; flex: 1; flex-direction: column; gap: 4px; > span { overflow: hidden; color: $color-text-muted; font-family: $font-mono; font-size: 11px; line-height: 1.4; text-overflow: ellipsis; white-space: nowrap; } }
.agent-mcp-picker__server-head { display: flex; min-width: 0; align-items: center; gap: 6px; b { min-width: 0; overflow: hidden; color: $color-text-secondary; font-size: 12.5px; text-overflow: ellipsis; white-space: nowrap; } .el-tag { flex: 0 0 auto; height: 20px; line-height: 18px; } }
.agent-mcp-picker-dialog .af-pager { margin-top: 12px; }
.af-text-danger { color: #d64545 !important; &:hover, &:focus { color: #f56c6c !important; } }
.agent-version-table { margin-top: 12px; }
.agent-version-no { color: $color-brand; font-size: 13px; }
.agent-version-confirm-text { margin: 0 0 8px; color: $color-text-secondary; font-size: 13px; line-height: 1.7; }
.agent-version-confirm-hint { color: $color-text-muted; font-size: 12px; }
.agent-compare-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.agent-compare-legend { display: inline-flex; align-items: center; gap: 7px; color: $color-text-secondary; font-size: 12px; i { width: 14px; height: 14px; border: 2px solid #e45b52; border-radius: 4px; background: #fff8f7; } }
.agent-compare-summary { padding: 3px 10px; border-radius: 10px; background: #fff0ef; color: #c9423a; font-size: 12px; &--same { background: #eaf7f0; color: #1d8a55; } }
.agent-compare-columns { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 18px; align-items: start; }
.agent-compare-column { display: flex; min-width: 0; flex-direction: column; gap: 12px; }
.agent-compare-column-title { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; padding: 0 2px; b { color: $color-text; font-size: 15px; } span { color: $color-text-muted; font-size: 11px; } }
.agent-compare-prompt { height: 340px; flex: 0 0 340px; &--changed { border: 2px solid #e45b52; background: #fffafa; box-shadow: 0 0 0 3px rgba(228, 91, 82, .08); } .agent-config-panel__head { padding-right: 12px; } }
.agent-compare-prompt-text { flex: 1; min-height: 0; margin: 0; overflow: auto; padding: 18px; color: $color-text; font: 13px/1.75 $font-mono; white-space: pre-wrap; word-break: break-word; }
.agent-compare-details { flex: 1; }
.agent-compare-details .agent-config-fields { padding: 18px; }
.agent-compare-label { display: flex; align-items: center; justify-content: space-between; gap: 8px; min-height: 18px; margin-bottom: 6px; }
.agent-compare-badge { padding: 1px 7px; border-radius: 10px; background: #fff0ef; color: #d33f36; font-size: 11px; font-style: normal; white-space: nowrap; }
.agent-compare-input--changed .el-input__inner, .agent-compare-input--changed .el-textarea__inner { border: 2px solid #e45b52; background: #fff8f7; }
.agent-compare-details .agent-memory-config { margin-top: 12px; padding: 12px; border-radius: 8px; background: $color-sidebar; }
.af-agent-card { cursor: pointer; }
@media (max-width: 1280px) { .agent-config-title__loading { color: $color-text-muted !important; font-weight: 600 !important; }
.agent-config-title__aid { display: none; } .agent-config-title strong { max-width: 160px; } }
@media (max-width: 1100px) { .agent-config-layout { height: auto; grid-template-columns: 1fr 1fr; } .agent-debug { min-height: 520px; grid-column: 1 / -1; } }
@media (max-width: 900px) { .agent-config-head { height: auto; flex-wrap: wrap; gap: 8px; padding: 10px 12px; } .agent-config-head-actions { flex-wrap: wrap; } .agent-head-divider { display: none; } }
@media (max-width: 720px) { .agent-config-layout { grid-template-columns: 1fr; } .agent-config-title strong { max-width: 120px; } }
</style>
