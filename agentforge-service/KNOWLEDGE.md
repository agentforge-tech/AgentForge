# 知识库功能对照与验收

以 AgentForge 的 `44e332ff` 为对照，参考 dt-ai-chat-ui 的 `views/knowledge`、`views/admin/AdminSystemConfig.vue` 和 dt-ai-chat-server 的知识库、语雀控制器。页面保留 AgentForge 导航，组件使用 Vue 2 和 Element UI。

| 场景 | 页面操作 | 服务端链路 |
| --- | --- | --- |
| 知识库列表 | 搜索、分页、选择、批量转让、新建下拉菜单、卡片编辑与删除 | `/api/knowledge` 下的 `page`、`upsert`、`batchTransfer`、按 ID 删除 |
| 自定义库 | 新建知识库 → 自定义知识库 → 确定，自动进入详情。左侧加号创建文档或分组，行内菜单创建子节点，回车确认，Esc 取消 | `/api/knowledge/custom/document` 下的 `tree`、`addDir`、`addDoc` |
| 文档 | 编辑标题和正文、富文本工具栏、粘贴 Markdown、上传图片或附件、更新、草稿恢复、目录、搜索、拖动、删除 | `detail`、`update`、`search`、`move`、`delete`、`uploadImage`、`uploadRemoteImage`。文档地址为 `/knowledge/{slug}/{uuid}` |
| 导入 | 列表顶部导入新库，卡片导入现有库。按父节点、类型与标题覆盖同名文档，保留未出现在 ZIP 中的旧节点 | `import` → `import/progress/{syncRecordId}`，逐篇保存。失败后已提交的节点保留 |
| 导出 | 卡片导出 → 选择是否下载远程资源 → 查看进度 → 下载 | `export/{id}/task` → `export/progress/{taskId}` → `export/download-ticket/{taskId}` → `export/download/{taskId}` |
| 语雀 | 新建语雀知识库并填写地址和 Token。左侧展示已导入树，右侧展示源目录。拉取最新目录会跳过缓存 | `info/{id}`、`tree/{id}`、`yuque/tree`。目录最多缓存 5 分钟，编辑配置时失效 |
| 语雀同步 | 全选、全不选、筛选未同步、全量同步、选中目录同步、选中文档同步。完成后刷新两棵树 | `POST /api/knowledge/sync` 提交 FULL、DIRECTORY 或 DOCUMENT，轮询 `GET /api/yuque/syncProgress/{id}` |
| 已导入文档 | 选中目录新增自动监控，点击眼睛图标取消监控。选中文档查看内容、复制 Markdown 或批量删除 | `monitor/add`、`monitor/remove`、`documents/contentDetail`、`documents/combineMarkdown`、`documents/batchDelete` |
| 系统设置 → 知识库配置 | 第 2 步配置 Milvus，第 3 步独立配置 Embedding（OpenAI 兼容、DashScope、Xinference）。启用和一键测试前会保存两项配置；不再读取模型列表，旧用户需在第 3 步重新填写。 | `/api/knowledge/vector-config` 下的 `enabled`、`milvus`、`embedding`、`test-milvus`、`test-embedding` |

## 部署差异

- 现有服务使用默认用户 ID 1。转让表单按目标用户 ID 输入，未接入外部用户目录。转让给其他 ID 后，私有库可能不再显示在默认用户列表里。
- 语雀 Token 沿用 AgentForge 的提交和脱敏方式，部署时使用 HTTPS。切换地址需要重新输入 Token。旧版按 URL 与 Token 同步的入口匹配本地已配置的语雀库。
- 上传受宿主服务 multipart 限制。默认请求上限 10 MB，可同步配置后端 `AGENTFORGE_FILE_MAX_SIZE` 与前端 `VITE_KNOWLEDGE_IMPORT_MAX_FILE_MB`。ZIP 解压后总计最多 200 MB，单条目最多 20 MB，最多 5000 项。新图片和附件存放在 `upload/knowledge/{知识库ID}/{文档ID}/`（根目录属性 `user.dir.upload.knowledge`）。旧链接仍读取 `data/knowledge-assets/`，备份时请将两处资源与数据库一起保存。
- 导出包含 `.knowledge-manifest.json`、Markdown 和引用的资源。带子节点的文档用目录中的 `.document.md` 保存正文。远程资源无法下载时保留原链接。任务进度和临时下载文件在本机管理，完成约一小时后清理，下载票据五分钟内一次有效。

## 验证范围

独立 SQLite 库与浏览器已验证自定义库、分组、文档更新和刷新回读，及设置页开关展开。ZIP 接口验证覆盖导入、附件下载和导出后重新导入。语雀浏览器验证使用本地模拟目录与链接节点，覆盖三种同步、进度与监控增删。正文抓取与增量同步使用替身客户端做单元测试。真实语雀账号、Milvus 与知识库 Embedding 模型需在部署环境验证。
