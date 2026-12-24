/**
 * 模型参数（modelParam）前端处理工具。
 *
 * <p>模型容量等可调参数统一收在 `modelParam` JSON 字符串内，未填写表示「按框架模型注册表推断」。
 * 这里集中处理空值归一、三态布尔与展示，避免多个配置入口各写一份导致行为不一致。
 * 与后端 `ModelParam` / `ModelParamSupport` 的契约保持一致。
 */

/** 单个 K 值归一：空值 / 非数字 / 非正数一律视为未配置（null）。 */
export function kTokensValue(value) {
  const k = Number(value)
  return Number.isFinite(k) && k > 0 ? Math.round(k) : null
}

/** 三态布尔归一：非 true/false（含 undefined/null）一律视为未声明（null）。 */
export function booleanValue(value) {
  return value === true || value === false ? value : null
}

/**
 * 解析后端下发的 modelParam JSON 字符串为干净对象。
 *
 * <p>解析失败（历史脏数据）时返回空白对象，不阻塞列表渲染与编辑回填。
 */
export function parseModelParam(raw) {
  const result = { maxInputKTokens: null, maxOutputKTokens: null, supportsImage: null }
  if (!raw) return result
  try {
    const parsed = typeof raw === 'string' ? JSON.parse(raw) : raw
    if (!parsed || typeof parsed !== 'object') return result
    result.maxInputKTokens = kTokensValue(parsed.maxInputKTokens)
    result.maxOutputKTokens = kTokensValue(parsed.maxOutputKTokens)
    result.supportsImage = booleanValue(parsed.supportsImage)
  } catch (e) {
    // 历史脏数据不阻塞编辑，按未配置处理
  }
  return result
}

/**
 * 把表单 modelParam（对象）归一成干净对象。
 *
 * @returns 三字段全空时返回 null，避免把空对象提交给后端
 */
export function normalizeModelParam(param, supportsImage) {
  const source = param || {}
  const normalized = {
    maxInputKTokens: kTokensValue(source.maxInputKTokens),
    maxOutputKTokens: kTokensValue(source.maxOutputKTokens)
  }
  // 三态：auto → 不写键（未声明）；yes → true；no → false
  const image = booleanValue(supportsImage === undefined ? source.supportsImage : supportsImage)
  if (image !== null) normalized.supportsImage = image
  const hasValue =
    normalized.maxInputKTokens !== null ||
    normalized.maxOutputKTokens !== null ||
    normalized.supportsImage !== undefined
  return hasValue ? normalized : null
}

/** 表单用的空白 modelParam：保证 v-model 始终有可写对象。 */
export function emptyModelParam() {
  return { maxInputKTokens: null, maxOutputKTokens: null }
}

/**
 * 编辑/回填用：有值用归一后的对象，无值回退空白对象。
 *
 * @returns {param: Object, supportsImageMode: 'auto'|'yes'|'no'}
 */
export function resolveModelParam(raw) {
  const parsed = parseModelParam(raw)
  const param = {
    maxInputKTokens: parsed.maxInputKTokens,
    maxOutputKTokens: parsed.maxOutputKTokens
  }
  const supportsImageMode =
    parsed.supportsImage === true ? 'yes' : parsed.supportsImage === false ? 'no' : 'auto'
  return { param, supportsImageMode }
}

/** 列表展示：未配置显示「自动」，已配置显示 `128K`。 */
export function formatKTokens(value) {
  const k = Number(value)
  if (!Number.isFinite(k) || k <= 0) return '自动'
  return `${Math.round(k)}K`
}

/** 图片能力三态展示：true → 支持图片；false → 仅文本；null → 自动。 */
export function formatImageSupport(value) {
  if (value === true) return '图片'
  if (value === false) return '仅文本'
  return '自动'
}
