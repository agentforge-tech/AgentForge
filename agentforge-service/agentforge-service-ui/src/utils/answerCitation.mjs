const PREFIX = '[[cite:'
const MAX_SIZE = 4096
const sources = new Map([
  ['yuque', '语雀'],
  ['knowledge', '知识库'],
  ['github', 'GitHub'],
  ['web', '网页']
])

function parseAddress(href, origin) {
  if (!/^(?:https?:\/\/[^/]|\/(?!\/))/i.test(href) || /[\s\\\u0000-\u001f\u007f]/.test(href)) return null
  try {
    const url = new URL(href, origin)
    if (url.username || url.password) return null
    return url
  } catch {
    return null
  }
}

function matchesSource(type, url, origin) {
  switch (type) {
    case 'knowledge': return url.origin === origin && /^\/knowledge\/[^/]+\/[^/]+\/?$/.test(url.pathname)
    case 'yuque': return /(^|\.)yuque\.com$/.test(url.hostname) && /^\/[^/]+\/[^/]+\/[^/]+\/?$/.test(url.pathname)
    case 'github': return url.hostname === 'github.com' && url.pathname !== '/'
    case 'web': return true
    default: return false
  }
}

// Use an opaque token so linkify and typographer cannot rewrite the title or URL.
export function installAnswerCitations(md) {
  md.inline.ruler.before('link', 'af_citation', (state, silent) => {
    const { src, pos, posMax, env } = state
    // During link-label lookahead markdown-it must count the brackets itself.
    if (silent || !env.citations || state.linkLevel || src[pos] !== '[' || src[pos + 1] !== '[') return false
    const candidate = src.slice(pos, Math.min(posMax, pos + MAX_SIZE))
    const pending = env.pendingTail && posMax === src.length && env.tail.endsWith(src)
    if (!candidate.startsWith(PREFIX)) {
      if (!pending || !PREFIX.startsWith(candidate)) return false
      state.pos = posMax
      return true
    }
    const end = candidate.search(/\]\]|\n/)
    const closed = end >= 0 && candidate[end] === ']'
    const length = closed ? end + 2 : end < 0 ? candidate.length : end
    state.pos += length
    if (!closed && end < 0 && pending && length < MAX_SIZE) return true
    const token = state.push('af_citation', '', 0)
    token.content = candidate.slice(0, length)
    if (!closed) return true
    const parts = candidate.slice(PREFIX.length, end).split('|').map(value => value.trim())
    if (parts.length === 3 && parts.every(Boolean)) token.meta = parts
    return true
  })

  md.renderer.rules.af_citation = (tokens, idx, options, env) => {
    const token = tokens[idx]
    const escape = md.utils.escapeHtml
    if (!token.meta) return escape(token.content)
    const [type, title, href] = token.meta
    const url = parseAddress(href, env.origin)
    if (!url || !md.validateLink(href)) return escape(title)
    const attrs = `href="${escape(href)}" target="_blank" rel="noopener noreferrer"`
    if (!matchesSource(type, url, env.origin) || (type !== 'knowledge' && href.startsWith('/'))) {
      return `<a ${attrs}>${escape(title)}</a>`
    }
    const label = sources.get(type)
    return `<a ${attrs} class="af-citation af-citation--${type}" data-cite-source="${label}" data-cite-title="${escape(title)}" aria-label="${label}：${escape(title)}"></a>`
  }
}
