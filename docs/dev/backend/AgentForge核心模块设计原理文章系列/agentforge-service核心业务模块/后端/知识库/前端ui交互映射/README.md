# 知识库工具在发布模式中的名称与 SVG 映射

[打开交互原型](./preview.html) · 本文是设计方案，未修改运行代码。原型使用模拟数据，默认展开一次搜索以便评审；正式页面仍默认折叠。

**建议首版只改发布态工具行的名称和完成图标。** 用户看到“搜索知识库文档”而非 Java 方法名；流式更新、回放、调试和调用协议继续使用原值。结构化结果可独立上线，不作为名称映射的前置条件。

## 1. 对照表

以 `KnowledgesTool.java` 的 `@Tool(name = …)` 为准，严格区分大小写。最后一列是展开后的示例，不是固定文案。

| 原始 toolName | 发布态名称 | SVG 资源 | 展开摘要示例（二期） |
|---|---|---|---|
| `browseKnowledgeDirectory` | 浏览知识库目录 | ![文件夹与分支](icons/folder-tree.svg) [folder-tree](icons/folder-tree.svg) · 文件夹与分支 | 本页 2 项 · 共 2 项 |
| `searchKnowledgeDocuments` | 搜索知识库文档 | ![文档与放大镜](icons/file-search.svg) [file-search](icons/file-search.svg) · 文档与放大镜 | 返回 2 篇文档 |
| `queryDocumentsDetail` | 阅读知识库文档 | ![展开的书页](icons/book-open.svg) [book-open](icons/book-open.svg) · 展开的书页 | 读取 1 篇文档 |
| `queryDocumentDetailByVisitUrl` | 通过链接读取文档 | ![相扣的链环](icons/link.svg) [link](icons/link.svg) · 相扣的链环 | 读取 1 篇文档 |

`getAvailableKnowledgeBases()` 由 `combineSystemPrompt` 用于注入可用库列表，没有 `@Tool`，不增加第五行。链接读取是跨当前可访问库查询，不要求指定某个库，也不代表访问任意网页。

## 2. 用户看到什么

```text
运行中   [转圈] 搜索知识库文档    查找成员权限相关说明                 ﹀
已结束   [文档⌕] 搜索知识库文档    查找成员权限相关说明   （326ms）    ﹀
展开后   [文档⌕] 搜索知识库文档    查找成员权限相关说明   （326ms）    ︿
                  返回 2 篇文档
                  · 成员角色与权限
                  · 如何邀请新成员
```

- 保留 `ElegantToolItem.vue` 的紧凑单行。不加知识库徽标、彩色底板或额外成功勾。名称 12.5px，间隔 7px，完成图标 15×15px、颜色 `#91a0b6`。SVG 均为 24 单位画布、1.8 圆头描边、无填充。内联继承 `currentColor`，不要用外部 img 期待继承文字颜色。
- 从首帧识别到名字就用中文。运行中保持 `el-icon-loading`，结束切换对应 SVG；`isFinish` 仅表示结束，不标记成功。缺少有效耗时则隐藏括号。保留现有 `thought` 作为可选说明，不从入参拼出库 ID、UUID、链接或关键词。窄屏先省略说明，不挤掉名称、耗时和箭头。
- 点击标题切换当前行，结束事件不要重置展开状态。建议标题用原生 button，支持 Enter/空格、焦点轮廓及 `aria-expanded`；装饰图标不重复朗读。首版展开区仍为现有结果，原型展示二期摘要。

## 3. 最小接入点

前端根目录 `agentforge-service/agentforge-service-ui/src/`。`pages/published/PublishedAgentChatPage.vue` 传入 `mode="elegant"`，实时事件与 `utils/sessionReplay.js` 都构建 `tool_card`。`modes/elegant/ElegantMessage.vue` 把 `part` 交给 `ElegantToolItem.vue`。**仅在最后一层计算展示信息**，不要在事件归并时翻译 `part.toolName`，也不要改 `toolCallId`、历史记录或 `modes/debug/ToolCard.vue`。此改动会覆盖所有使用 elegant 的入口。

建议新增 `modes/elegant/knowledgeToolMeta.js`：

```js
const tools = {
  "browseKnowledgeDirectory": {
    "label": "浏览知识库目录",
    "icon": "folder-tree"
  },
  "searchKnowledgeDocuments": {
    "label": "搜索知识库文档",
    "icon": "file-search"
  },
  "queryDocumentsDetail": {
    "label": "阅读知识库文档",
    "icon": "book-open"
  },
  "queryDocumentDetailByVisitUrl": {
    "label": "通过链接读取文档",
    "icon": "link"
  }
}

export function knowledgeToolMeta(name) {
  return typeof name === 'string' && Object.prototype.hasOwnProperty.call(tools, name)
    ? tools[name] : null
}
```

在 `ElegantToolItem.vue` 引入函数，增加 computed `meta() { return knowledgeToolMeta(this.part.toolName) }`。按下列顺序替换原图标与名称，后面的说明、耗时、箭头保持不变：

```vue
<i v-if="!part.isFinish" class="elegant-tool-icon el-icon-loading" aria-hidden="true"></i>
<KnowledgeToolIcon v-else-if="meta" :icon="meta.icon" class="elegant-tool-icon" />
<!-- v-else 放原扳手 svg，保留原 path 与 class -->
<svg v-else class="elegant-tool-icon elegant-tool-wrench" viewBox="0 0 24 24" fill="none" aria-hidden="true">…</svg>
<span class="elegant-tool-name">{{ meta ? meta.label : part.toolName }}</span>
```

`KnowledgeToolIcon.vue` 为建议新增的本地注册组件：复用附件 SVG 公共外壳，按文件名（去掉 `.svg`）静态选择四个 `path`，无需图标依赖或 `v-html`。不模糊匹配，不剥离第三方前缀。若第三方与内置工具完全同名，仅靠名称无法区分，需引入可信来源字段后再联合判断。

## 4. 二期：展开结果按返回类型展示

按需在展开时读取 `part.outputResult`（现有 `v-show` 仍会执行格式化，改用 `v-if` 延迟创建内容）。对象直接读，字符串尝试一次 JSON 解析。只在预期数组存在时展示数量；字段缺失或格式异常不等于零条。知识库卡片不直接渲染异常栈或全文。普通工具沿用现有格式化。

| 工具 | 返回依据 | 展示与边界 |
|---|---|---|
| 浏览目录 | `KnowledgeDirectoryVo.nodes / totalCount / page / depth` | 本页 `nodes.length` 项，共 `totalCount` 项；页码显示 `page + 1`。仅缩进已有 `children`，孙级不计入本页。空页且总数大于零提示“本页暂无条目”。 |
| 搜索 | `KnowledgeSearchVo.hits` | 按返回顺序显示 `title`，最多返回 20 篇，不能写成全库总数。`relationParagraphs` 可空，不把向量降级当作失败。 |
| 阅读文档 | `DocumentDetailVo.documents` | 以返回篇数为准，不用 `ids` 或 `documentNames` 的长度。展示标题，不渲染 `content`，避免长文阻塞。 |
| 链接读取 | `DocumentDetailVo.documents` | 按后端去重后的数组显示，不能假设只有一篇。空数组提示“当前可访问的知识库中未找到对应文档”。 |

建议首屏列 3 个标题，其余本地展开。仅当 `visitUrl` 为允许访问的绝对 HTTP(S) 地址时提供新窗口链接，设置 `rel="noopener noreferrer"`；无有效链接用纯文本，缺标题显示“未命名文档”。运行中无结果显示“正在执行…”，已结束无载荷显示“暂无返回结果”，无法解析显示“暂无法展示结果”。仅明确错误信号才提示失败。前端折叠不构成权限控制；若发布端不允许收到原文，需服务端裁剪实时及回放载荷。

## 5. 验收清单

- [ ] 对照表四个 key 分别走实时和历史回放，中文、图形一致；同一工具并发调用可分别展开。
- [ ] 运行中展开，结束后原位替换图标，耗时仅出现一次；无说明、超长说明、320px 宽度均不溢出。
- [ ] 未知工具、大小写变体、带前缀工具、`constructor` 不误命中；调试态保留原名。首版展开行为不回归。
- [ ] 二期覆盖空数组、非 JSON、无正文、无链接、两层目录、跨库链接多结果和长正文；对照真实事件样本确认序列化结构再开启摘要。

