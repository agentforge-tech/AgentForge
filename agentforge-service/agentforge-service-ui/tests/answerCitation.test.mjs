import test from 'node:test'
import assert from 'node:assert/strict'
import MarkdownIt from 'markdown-it'
import { installAnswerCitations } from '../src/utils/answerCitation.mjs'

const origin = 'https://agent.example'
const md = new MarkdownIt({ linkify: true }).use(installAnswerCitations)
function render(text, pendingTail = false) {
  return md.render(text, { origin, citations: true, pendingTail, tail: text })
}

test('four sources, adjacent tags, and original query and fragment', () => {
  const items = [
    ['knowledge', '/knowledge/book/abc'],
    ['knowledge', origin + '/knowledge/book/abc'],
    ['yuque', 'https://www.yuque.com/team/book/doc'],
    ['github', 'https://github.com/example/repo'],
    ['web', 'https://example.org/guide?a=1&b=2#part']
  ]
  const html = render(items.map(([type, url]) => `[[cite:${type}|标题|${url}]]`).join(''))
  assert.equal(html.match(/class="af-citation /g).length, items.length)
  assert.equal(html.match(/data-cite-source="[^"]+"[^>]*><\/a>/g).length, items.length)
  assert.match(html, /aria-label="知识库：标题"/)
  for (const [type] of items) assert.ok(html.includes('af-citation--' + type))
  assert.match(html, /guide\?a=1&amp;b=2#part/)
  assert.match(html, /rel="noopener noreferrer"/)
})

test('plain links, code, link labels and non-answer renderers do not produce badges', () => {
  const tag = '[[cite:github|标题|https://github.com/example/repo]]'
  assert.doesNotMatch(md.render(tag), /af-citation/)
  for (const text of ['[普通](https://github.com/example/repo)', 'https://github.com/example/repo',
    '`' + tag + '`', '```\n' + tag + '\n```', '[说明 ' + tag + '](https://example.org)']) {
    assert.doesNotMatch(render(text), /af-citation/)
  }
})

test('citations stay inline at phrase, sentence and paragraph boundaries', () => {
  const tag = '[[cite:web|指南|https://example.org/guide]]'
  const text = `模型${tag}和工具均可配置。${tag}请先保存。\n\n然后调试。${tag}`
  for (const streaming of [true, false]) {
    const html = render(text, streaming).replace(/<a [^>]*><\/a>/g, '●')
    assert.equal(html.trim(), '<p>模型●和工具均可配置。●请先保存。</p>\n<p>然后调试。●</p>')
  }
})

test('partial streaming markers are inert and restored on interruption', () => {
  const tag = '[[cite:web|文档|https://example.org/path]]'
  for (let n = 2; n < tag.length; n++) {
    assert.doesNotMatch(render('回答' + tag.slice(0, n), true), /<a |\[\[/)
  }
  assert.match(render(tag, true), /af-citation--web/)
  assert.match(render(tag.slice(0, -1)), /\[\[cite:web/)
  assert.match(render('[[cite:web|缺字段]]后续正文'), /后续正文/)
})

test('incorrect brands fall back to links, unsafe URLs stay inert and titles are escaped', () => {
  for (const item of ['github|https://github.com.example.org/repo', 'yuque|https://notyuque.com/a/b/c',
    'knowledge|https://other.example/knowledge/k/doc', 'unknown|https://example.org/']) {
    const html = render('[[cite:' + item.replace('|', '|标题|') + ']]')
    assert.match(html, /<a href=/)
    assert.doesNotMatch(html, /af-citation/)
  }
  for (const url of ['javascript:alert(1)', 'data:text/html,x', '//example.org', 'https://a:b@example.org']) {
    assert.doesNotMatch(render(`[[cite:web|标题|${url}]]`), /<a /)
  }
  assert.doesNotMatch(render('[[cite:web|"><img src=x>|https://example.org]]'), /<img/)
})
