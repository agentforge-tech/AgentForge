<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>

    <AppSidebar />

    <main class="af-workspace">
      <header class="af-topbar">
        <div class="af-crumb">
          <el-button class="af-mobile-menu" type="text" icon="el-icon-s-fold" aria-label="打开导航菜单" @click="navOpen = true" />
          <span>插件列表</span>
          <span class="af-crumb__sep">/</span>
          <span class="af-crumb__current">本地插件</span>
        </div>
      </header>

      <section class="af-content"><div class="af-content__inner">
        <div class="af-list-toolbar">
          <el-input
            v-model="instKeyword"
            class="af-list-toolbar__search"
            clearable
            prefix-icon="el-icon-search"
            placeholder="搜索实例名称 / 插件名称"
            @keyup.enter.native="loadInstances"
            @clear="loadInstances"
            @input="onInstKeywordChange"
          />
          <el-button icon="el-icon-refresh" :loading="instLoading" @click="loadInstances">刷新</el-button>
          <span class="af-list-toolbar__spacer"></span>
          <el-button type="primary" icon="el-icon-shopping-cart-full" @click="openMarket">插件市场</el-button>
        </div>

        <div v-if="instLoading" class="af-loading"><span class="af-spinner"></span>正在加载本地插件实例...</div>

        <div v-else-if="instPaged.length" class="af-grid">
          <article v-for="row in instPaged" :key="row.id" class="af-model-card">
            <div class="af-model-card__head">
              <span class="af-model-card__avatar"><LocalPluginIcon :code="row.pluginCode" :size="42" /></span>
              <div class="af-model-card__heading">
                <div class="af-model-card__title">
                  <span class="af-model-card__name" :title="row.instanceName">{{ row.instanceName }}</span>
                </div>
                <div class="af-model-card__provider">{{ row.pluginName }} · {{ row.pluginCode }}</div>
              </div>
            </div>
            <p class="af-model-card__desc">{{ row.description || '暂无插件描述' }}</p>
            <div class="af-model-card__tags">
              <span class="af-tag" :class="row.status === 1 ? 'lp-tag--success' : ''">{{ row.status === 1 ? '启用中' : '已停用' }}</span>
              <span class="af-tag af-tag--brand">{{ row.toolCount }} 个工具</span>
            </div>
            <div class="af-model-card__footer">
              <div class="af-model-card__meta">{{ formatTime(row.modifyTime) }}</div>
              <div class="af-model-card__ops">
                <button class="af-btn af-btn--ghost af-btn--sm" @click.stop="openTools(row)">查看工具</button>
                <button class="af-btn af-btn--ghost af-btn--sm" @click.stop="openManage(row)">编辑</button>
                <button class="af-btn af-btn--ghost af-btn--sm" @click.stop="toggleInstanceStatus(row)">{{ row.status === 1 ? '停用' : '启用' }}</button>
                <button class="af-btn af-btn--ghost af-btn--sm af-btn--danger" @click.stop="uninstall(row)">删除</button>
              </div>
            </div>
          </article>
        </div>

        <div v-else-if="instKeyword.trim()" class="af-empty">
          <div class="af-empty__title">未找到匹配「{{ instKeyword.trim() }}」的插件实例</div>
          <div class="af-empty__tip">请调整搜索关键字，或清空搜索条件查看全部实例。</div>
          <el-button size="small" @click="instKeyword = ''; loadInstances()">清空搜索</el-button>
        </div>

        <div v-else class="af-empty">
          <div class="af-empty__title">还没有创建任何本地插件</div>
          <div class="af-empty__tip">在插件市场中选择内置插件并完成初始化配置；同一插件可创建多个实例（配置参数不同）。</div>
          <el-button type="primary" size="small" icon="el-icon-shopping-cart-full" @click="openMarket">打开插件市场</el-button>
        </div>

        <div v-if="instTotal" class="af-pagination">
          <span class="af-pagination__summary">共 {{ instTotal }} 个插件实例</span>
          <el-pagination
            background
            layout="prev, pager, next, sizes"
            :page-sizes="[6, 12, 24]"
            :page-size.sync="instPageSize"
            :current-page.sync="instPage"
            :total="instTotal"
            @current-change="changeInstPage"
            @size-change="changeInstSize"
          />
        </div>
      </div></section>
    </main>

    <!-- ============ 弹窗一：插件市场 ============ -->
    <el-dialog :visible.sync="marketVisible" width="1080px" top="6vh" custom-class="lp-market-dialog">
      <span slot="title" class="lp-dialog-title">🛒 插件市场 · 内置插件
        <span class="lp-dialog-title__sub">点击卡片查看插件详情；右下角「安装插件」直接进入安装配置</span>
      </span>
      <div class="lp-market-cats">
        <div class="lp-market-cat" :class="{ active: marketCategory === null }" @click="selectMarketCategory(null)">全部</div>
        <div
          v-for="cat in categories"
          :key="cat.id"
          class="lp-market-cat"
          :class="{ active: marketCategory === cat.id }"
          @click="selectMarketCategory(cat.id)"
        ><span>{{ cat.icon }}</span>{{ cat.name }}</div>
        <el-input
          v-model="marketKeyword"
          class="lp-market-search"
          size="small"
          clearable
          prefix-icon="el-icon-search"
          placeholder="搜索插件名称 / 描述"
          @input="onMarketKeywordChange"
        />
      </div>

      <div class="lp-market-scroll">
        <div v-if="marketLoading" class="af-loading"><span class="af-spinner"></span>正在加载内置插件...</div>
        <div v-else-if="marketRows.length" class="af-grid">
          <article v-for="row in marketRows" :key="row.id" class="af-model-card af-model-card--clickable" @click="openDetail(row)">
            <div class="af-model-card__head">
              <span class="af-model-card__avatar"><LocalPluginIcon :code="row.code" :size="42" /></span>
              <div class="af-model-card__heading">
                <div class="af-model-card__title">
                  <span class="af-model-card__name" :title="row.name">{{ row.name }}</span>
                </div>
                <div class="af-model-card__provider">{{ row.categoryIcon || '📦' }} {{ row.categoryName || '未分类' }}</div>
              </div>
            </div>
            <p class="af-model-card__desc">{{ row.description || '暂无插件描述' }}</p>
            <div class="af-model-card__tags lp-market-tags">
              <span class="af-tag lp-tag--success">内置</span>
              <span class="af-tag" :class="row.hasParam ? 'lp-tag--warning' : ''">{{ row.hasParam ? '需配置参数' : '安装即用' }}</span>
              <span class="af-tag af-tag--brand">{{ (row.tools || []).length }} 个工具</span>
            </div>
            <div class="af-model-card__footer">
              <div class="af-model-card__meta">{{ row.createdCount > 0 ? '已创建 ' + row.createdCount + ' 个实例' : '暂未创建' }}</div>
              <div class="af-model-card__ops" @click.stop>
                <button class="lp-install-btn" @click="openInstall(row)">
                  <i class="el-icon-download"></i>安装插件
                </button>
              </div>
            </div>
          </article>
        </div>
        <el-empty v-else :description="marketKeyword.trim() ? '未找到匹配「' + marketKeyword.trim() + '」的插件' : '该分类下暂无内置插件'" :image-size="60" />
      </div>

      <div class="af-pager lp-pager lp-pager--market">
        <span>共 {{ marketTotal }} 个插件 · 第 {{ marketPage }} / {{ marketTotalPage }} 页</span>
        <el-pagination
          background
          layout="sizes, prev, pager, next, jumper"
          :page-sizes="[6, 9, 12]"
          :page-size="marketPageSize"
          :current-page.sync="marketPage"
          :total="marketTotal"
          @size-change="changeMarketSize"
          @current-change="changeMarketPage"
        />
      </div>
      <span slot="footer"><el-button @click="marketVisible = false">关闭</el-button></span>
    </el-dialog>

    <!-- ============ 弹窗二：插件详情（只读） ============ -->
    <LocalPluginDetailDialog
      :visible.sync="detailVisible"
      :plugin="detailDef"
      @install="openInstall"
    />

    <!-- ============ 弹窗三：创建安装（表单） ============ -->
    <LocalPluginInstallDialog
      :visible.sync="createVisible"
      :plugin="createDef"
      @installed="onInstalled"
    />

    <!-- ============ 弹窗：查看工具（只读） ============ -->
    <el-dialog
      :title="'工具组 · ' + (toolsDetail ? toolsDetail.instanceName : '')"
      :visible.sync="toolsVisible"
      width="560px"
      top="8vh"
      append-to-body
    >
      <div v-if="toolsDetail" v-loading="toolsLoading" class="lp-tools">
        <div class="lp-tools__hint">{{ toolsDetail.name }} · 共 {{ (toolsDetail.tools || []).length }} 个工具（在「编辑」中管理实例参数；工具勾选在 Agent 配置页完成）</div>
        <ul class="lp-tools__list">
          <li v-for="tool in toolsDetail.tools || []" :key="tool.name" class="lp-tools__row">
            <div class="lp-tools__name">{{ tool.name }}</div>
            <div class="lp-tools__desc">{{ tool.description || '暂无描述' }}</div>
          </li>
          <li v-if="!(toolsDetail.tools || []).length" class="lp-tools__empty">该插件暂无工具声明。</li>
        </ul>
      </div>
      <span slot="footer">
        <el-button size="small" @click="toolsVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <!-- ============ 弹窗三：实例编辑 ============ -->
    <el-dialog
      :title="'编辑 · ' + (manageDetail ? manageDetail.instanceName : '')"
      :visible.sync="manageVisible"
      width="600px"
      top="5vh"
      append-to-body
    >
      <div v-if="manageDetail" v-loading="manageLoading" size="small" class="lp-manage">
        <div class="lp-manage__block">
          <div class="lp-manage__label">实例名称</div>
          <el-input v-model.trim="manageForm.instanceName" size="small" maxlength="128" />
        </div>

        <div v-if="manageDetail.hasParam" class="lp-manage__block">
          <div class="lp-manage__label">配置参数</div>
          <el-form label-width="130px" size="small">
            <el-form-item
              v-for="f in manageDetail.configSchema || []"
              :key="f.name"
              :label="f.label || f.name"
              :required="f.required === 1"
              class="lp-form-item"
            >
              <el-input
                v-model="manageForm.config[f.name]"
                :placeholder="'默认值：' + (defaultOf(manageDetail, f.name) == null ? '' : defaultOf(manageDetail, f.name))"
              />
              <div class="lp-tip">{{ f.description }}</div>
            </el-form-item>
          </el-form>
        </div>

      </div>
      <span slot="footer">
        <el-button size="small" @click="manageVisible = false">关闭</el-button>
        <el-button v-if="manageDetail && manageDetail.hasParam" type="primary" size="small" :loading="manageSaving" @click="saveManage">保存</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import LocalPluginIcon from '../../components/LocalPluginIcon.vue'
import LocalPluginDetailDialog from '../../components/LocalPluginDetailDialog.vue'
import LocalPluginInstallDialog from '../../components/LocalPluginInstallDialog.vue'
import {
  pageLocalPlugins,
  listLocalPluginCategories,
  pageLocalPluginInstances,
  getLocalPluginDetail,
  uninstallLocalPlugin,
  saveLocalPluginConfig,
  setLocalPluginStatus
} from '../../api/localPlugin'

export default {
  name: 'LocalPluginPage',
  components: { AppSidebar, LocalPluginIcon, LocalPluginDetailDialog, LocalPluginInstallDialog },
  data() {
    return {
      navOpen: false,
      loading: false,
      // 我的本地插件
      instList: [],
      instLoading: false,
      instKeyword: '',
      instPage: 1,
      instPageSize: 12,
      instTotal: 0,
      instTotalPage: 1,
      // 插件市场
      marketVisible: false,
      marketLoading: false,
      categories: [],
      marketList: [],
      marketCategory: null,
      marketKeyword: '',
      marketPage: 1,
      marketPageSize: 6,
      marketTotal: 0,
      marketTotalPage: 1,
      // 插件详情（只读，市场卡片点击进入）
      detailVisible: false,
      detailDef: null,
      // 创建安装（卡片按钮 / 详情弹窗入口）
      createVisible: false,
      createDef: null,
      // 实例管理
      manageVisible: false,
      manageLoading: false,
      manageSaving: false,
      manageDetail: null,
      manageForm: { instanceName: '', config: {} },
      // 查看工具（只读）
      toolsVisible: false,
      toolsLoading: false,
      toolsDetail: null
    }
  },
  computed: {
    instPaged() {
      return this.instList
    },
    marketRows() {
      return this.marketList
    }
  },
  created() {
    this.reloadAll()
  },
  methods: {
    toast(text, error = false) {
      this.$message({ message: text, type: error ? 'error' : 'success', duration: 2800 })
    },
    /** 读取插件定义/详情的默认参数值：对象缺失时安全返回 undefined，避免渲染报错。 */
    defaultOf(def, name) {
      const defaults = (def && def.defaultConfig) || {}
      return defaults[name]
    },
    /** 修改时间格式化（对齐 HTTP 插件页）。 */
    formatTime(v) {
      return v ? new Date(v).toLocaleString('zh-CN', { hour12: false }) : '—'
    },
    reloadAll() {
      this.loadInstances()
      this.loadCategories()
    },
    // ---------------- 我的本地插件（后端分页） ----------------
    async loadInstances() {
      this.instLoading = true
      try {
        const result = await pageLocalPluginInstances({
          keyword: this.instKeyword.trim(),
          pageNum: this.instPage,
          pageSize: this.instPageSize
        })
        this.instList = (result && result.data) || []
        this.instTotal = (result && result.totalCount) || 0
        this.instTotalPage = Math.max(1, (result && result.totalPage) || 1)
        if (this.instPage > this.instTotalPage) {
          this.instPage = this.instTotalPage
          await this.loadInstances()
        }
      } catch (e) {
        this.toast('加载本地插件实例失败：' + e.message, true)
      } finally {
        this.instLoading = false
      }
    },
    onInstKeywordChange() {
      this.instPage = 1
      this.loadInstances()
    },
    changeInstSize(size) {
      this.instPageSize = size
      this.instPage = 1
      this.loadInstances()
    },
    changeInstPage(page) {
      this.instPage = page
      this.loadInstances()
    },
    // ---------------- 插件市场（后端分页） ----------------
    async openMarket() {
      this.marketVisible = true
      this.marketPage = 1
      await this.loadMarket()
    },
    async loadCategories() {
      try {
        this.categories = (await listLocalPluginCategories()) || []
      } catch (e) {
        this.categories = []
      }
    },
    async loadMarket() {
      this.marketLoading = true
      try {
        const result = await pageLocalPlugins({
          categoryId: this.marketCategory === null ? '' : this.marketCategory,
          keyword: this.marketKeyword.trim(),
          pageNum: this.marketPage,
          pageSize: this.marketPageSize
        })
        this.marketList = (result && result.data) || []
        this.marketTotal = (result && result.totalCount) || 0
        this.marketTotalPage = Math.max(1, (result && result.totalPage) || 1)
        if (this.marketPage > this.marketTotalPage) {
          this.marketPage = this.marketTotalPage
          await this.loadMarket()
        }
      } catch (e) {
        this.toast('加载插件市场失败：' + e.message, true)
      } finally {
        this.marketLoading = false
      }
    },
    selectMarketCategory(categoryId) {
      this.marketCategory = categoryId
      this.marketPage = 1
      this.loadMarket()
    },
    onMarketKeywordChange() {
      this.marketPage = 1
      this.loadMarket()
    },
    changeMarketSize(size) {
      this.marketPageSize = size
      this.marketPage = 1
      this.loadMarket()
    },
    changeMarketPage(page) {
      this.marketPage = page
      this.loadMarket()
    },
    // ---------------- 插件详情 / 快速安装 ----------------
    /** 点击市场卡片：打开只读详情弹窗（不发请求，直接用市场行数据渲染）。 */
    openDetail(row) {
      this.detailDef = row
      this.detailVisible = true
    },
    /** 安装入口（卡片按钮 / 详情弹窗按钮）：打开安装表单弹窗。 */
    openInstall(row) {
      if (!row) return
      this.detailVisible = false
      this.createDef = row
      this.createVisible = true
    },
    /** 安装成功回调：刷新实例列表与市场卡片"已创建"计数。 */
    onInstalled() {
      this.loadInstances()
      if (this.marketVisible) this.loadMarket()
    },
    // ---------------- 查看工具（只读） ----------------
    async openTools(row) {
      if (!row) return
      this.toolsVisible = true
      this.toolsDetail = { instanceName: row.instanceName, name: row.pluginName, tools: [] }
      this.toolsLoading = true
      try {
        this.toolsDetail = await getLocalPluginDetail(row.id)
      } catch (e) {
        this.toast('加载工具组失败：' + e.message, true)
        this.toolsVisible = false
      } finally {
        this.toolsLoading = false
      }
    },
    // ---------------- 实例管理 ----------------
    async openManage(row) {
      this.manageVisible = true
      this.manageLoading = true
      try {
        await this.loadManageDetail(row.id)
      } catch (e) {
        this.toast('加载实例详情失败：' + e.message, true)
        this.manageVisible = false
      } finally {
        this.manageLoading = false
      }
    },
    async loadManageDetail(id) {
      const detail = await getLocalPluginDetail(id)
      this.manageDetail = detail
      const config = {}
      const current = detail.pluginConfig || {}
      ;(detail.configSchema || []).forEach((field) => {
        if (current[field.name] != null) config[field.name] = String(current[field.name])
      })
      this.manageForm = { instanceName: detail.instanceName || '', config }
    },
    async saveManage() {
      if (!this.manageDetail) return
      const config = {}
      Object.keys(this.manageForm.config).forEach((key) => {
        const value = this.manageForm.config[key]
        if (value !== undefined && value !== null && String(value).trim() !== '') config[key] = value
      })
      this.manageSaving = true
      try {
        const detail = await saveLocalPluginConfig(this.manageDetail.id, {
          instanceName: this.manageForm.instanceName,
          pluginConfig: this.manageDetail.hasParam ? config : undefined
        })
        this.manageDetail = detail
        this.toast('配置已保存')
        this.loadInstances()
      } catch (e) {
        this.toast('保存失败：' + e.message, true)
      } finally {
        this.manageSaving = false
      }
    },
    // ---------------- 启停 / 删除 ----------------
    async toggleInstanceStatus(row) {
      const target = row.status === 1 ? 0 : 1
      try {
        await setLocalPluginStatus(row.id, target)
        this.toast(target === 1 ? '插件实例已启用' : '插件实例已停用')
        this.loadInstances()
      } catch (e) {
        this.toast('操作失败：' + e.message, true)
      }
    },
    async uninstall(row) {
      try {
        await this.$confirm(
          '删除后该实例的配置参数将一并移除（插件定义保留，可重新创建）。',
          '删除插件实例「' + row.instanceName + '」',
          { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
        )
      } catch (e) {
        return
      }
      try {
        await uninstallLocalPlugin(row.id)
        this.toast('插件实例已删除')
        this.loadInstances()
        if (this.marketVisible) this.loadMarket()
      } catch (e) {
        this.toast('删除失败：' + e.message, true)
      }
    }
  }
}
</script>

<style lang="scss" scoped>
@use '../../styles/admin/tokens' as *;
@use '../../styles/admin/mixins' as *;

.lp-tag--success {
  background: rgba(22, 163, 74, 0.1);
  border-color: rgba(22, 163, 74, 0.22);
  color: #15803d;
}

.lp-tag--warning {
  background: rgba(217, 119, 6, 0.1);
  border-color: rgba(217, 119, 6, 0.24);
  color: #b45309;
}

/* 市场卡片：整卡可点，hover 上浮提示可查看详情 */
.af-model-card--clickable {
  cursor: pointer;
  transition: $transition;

  &:hover {
    transform: translateY(-2px);
    box-shadow: 0 6px 18px rgba(23, 43, 77, 0.1);
  }
}

/* 市场卡片紧凑化：压内边距与行距，卡片接近方正比例 */
.lp-market-dialog {
  .af-grid {
    gap: 10px;
  }

  .af-model-card--clickable {
    padding: 12px 14px;
  }

  .af-model-card__head {
    margin-bottom: 8px;
    gap: 10px;

    .af-model-card__avatar {
      width: 38px;
      height: 38px;
    }
  }

  .af-model-card__title {
    font-size: 14px;
  }

  .af-model-card__desc {
    margin-bottom: 8px;
    min-height: 0;
    font-size: 12.5px;
    line-height: 1.55;
  }

  .af-model-card__tags {
    margin-bottom: 10px;
  }

  .af-model-card__footer {
    padding-top: 8px;
  }
}

/* 市场卡片：标签行贴底（无工具名行后与 footer 间距收紧） */
.lp-market-tags {
  margin-bottom: 0;
}

/* 分页区 */
.lp-dialog-title {
  font-size: 14.5px;
  font-weight: 600;
}

.lp-dialog-title__sub {
  font-weight: 400;
  margin-left: 8px;
  font-size: 12px;
  color: $color-text-muted;
}

.lp-market-cats {
  @include flex(flex-start, center);
  gap: 8px;
  padding-bottom: 10px;
  flex-wrap: wrap;
}

.lp-market-cat {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 12px;
  font-size: 12.5px;
  border-radius: $radius-pill;
  border: 1px solid $color-border;
  background: $color-bg;
  color: $color-text-secondary;
  cursor: pointer;
  transition: $transition;

  &:hover {
    border-color: $color-brand;
    color: $color-brand-dark;
  }

  &.active {
    background: $color-brand-softer;
    border-color: rgba(75, 142, 247, 0.28);
    color: $color-brand-dark;
    font-weight: 600;
  }
}

.lp-market-search {
  width: 230px;
  margin-left: auto;
}

.lp-market-scroll {
  min-height: 320px;
  max-height: 58vh;
  overflow-y: auto;
  padding-right: 2px;
}

.lp-tip {
  margin-top: 3px;
  font-size: 12px;
  color: $color-text-muted;
  line-height: 1.6;
}

.lp-form-item {
  margin-bottom: 12px;
}

.lp-install-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 12px;
  border: 1px solid rgba(75, 142, 247, 0.35);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.9);
  color: $color-brand-dark;
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition: background .18s, border-color .18s, box-shadow .18s, transform .18s;

  i {
    font-size: 12px;
    line-height: 1;
  }

  &:hover {
    border-color: $color-brand;
    background: $color-brand-softer;
    box-shadow: 0 3px 10px rgba(75, 142, 247, 0.22);
  }

  &:active {
    transform: translateY(1px);
  }
}

.lp-manage__block {
  margin-bottom: $space-4;

  &:last-child {
    margin-bottom: 0;
  }
}

.lp-manage__label {
  font-size: 12.5px;
  font-weight: 600;
  color: $color-text-secondary;
  margin-bottom: 8px;
}

.lp-tools__hint {
  margin-bottom: 12px;
  font-size: 12px;
  color: $color-text-muted;
  line-height: 1.6;
}

.lp-tools__list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.lp-tools__row {
  padding: 10px 12px;
  border: 1px solid #dce8f5;
  border-radius: 8px;
  background: #f7fafd;
}

.lp-tools__name {
  font-size: 13px;
  font-weight: 600;
  color: $color-text;
  font-family: $font-mono;
}

.lp-tools__desc {
  margin-top: 4px;
  font-size: 12px;
  color: $color-text-muted;
  line-height: 1.55;
}

.lp-tools__empty {
  padding: 16px 0;
  text-align: center;
  font-size: 12.5px;
  color: $color-text-muted;
}
</style>
