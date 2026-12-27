import { buildQuery, request } from '../utils/request'

const BASE = '/api/plugin/local'

const json = (method, payload) => ({ method, body: JSON.stringify(payload || {}) })

/** 插件市场：内置插件定义列表（分类 + 关键字 + 分页） */
export const pageLocalPlugins = (query) => request(BASE + '/list' + buildQuery(query))
/** 插件市场分类 */
export const listLocalPluginCategories = () => request(BASE + '/category/list')
/** 我的本地插件：插件实例列表（关键字 + 分页） */
export const pageLocalPluginInstances = (query) => request(BASE + '/instance/page' + buildQuery(query))
/** 可供 Agent 绑定的插件实例（启用中实例 + 当前开放工具） */
export const fetchLocalPluginInstanceOptions = () => request(BASE + '/instance/options')
/** 插件实例详情 */
export const getLocalPluginDetail = (id) => request(`${BASE}/${id}/detail`)
/** 安装：基于插件定义创建插件实例 */
export const installLocalPlugin = (id, payload) => request(`${BASE}/${id}/install`, json('POST', payload))
/** 卸载：实例软删 */
export const uninstallLocalPlugin = (id) => request(`${BASE}/${id}/uninstall`, { method: 'DELETE' })
/** 保存实例名称与安装参数 */
export const saveLocalPluginConfig = (id, payload) => request(`${BASE}/${id}/config`, json('PUT', payload))
/** 插件实例启用/停用 */
export const setLocalPluginStatus = (id, status) => request(`${BASE}/${id}/status`, json('PUT', { status }))
