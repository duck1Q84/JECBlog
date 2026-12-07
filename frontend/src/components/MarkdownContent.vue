<script setup>
import { computed } from 'vue'
import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js/lib/common'
import DOMPurify from 'dompurify'
import 'highlight.js/styles/github.css'
const props = defineProps({ content: { type: String, default: '' } })
const markdown = new MarkdownIt({ html: false, highlight(code, language) {
  if (language && hljs.getLanguage(language)) {
    return hljs.highlight(code, { language, ignoreIllegals: true }).value
  }
  return ''
} })
const rendered = computed(() => DOMPurify.sanitize(markdown.render(props.content), {
  USE_PROFILES: { html: true }, FORBID_TAGS: ['img', 'style', 'form'],
}))
</script>
<template><div class="markdown-content" v-html="rendered"></div></template>
<style scoped>
.markdown-content { line-height:1.8; overflow-wrap:anywhere; min-width:0; }
.markdown-content :deep(pre) { overflow:auto; padding:16px; background:#f4f7fb; border-radius:8px; }
.markdown-content :deep(code) { font-family:Consolas,monospace; }
.markdown-content :deep(table) { display:block; overflow:auto; border-collapse:collapse; }
.markdown-content :deep(th), .markdown-content :deep(td) { border:1px solid #b6c2d2; padding:8px 12px; min-width:7em; }
.markdown-content :deep(blockquote) { border-left:4px solid #9bb7df; margin-left:0; padding-left:16px; color:#526174; }
</style>
