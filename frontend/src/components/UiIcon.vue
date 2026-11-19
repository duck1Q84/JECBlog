<script setup>
defineProps({ name: { type: String, required: true } })
const paths = {
  book: 'M12 5c-3-3-7-3-10-1v15c3-2 7-2 10 1 3-3 7-3 10-1V4c-3-2-7-2-10 1Z M12 5v15',
  search: 'M21 21l-5-5 M18 10a8 8 0 1 1-16 0 8 8 0 0 1 16 0',
  pencil: 'm15 4 5 5 M3 21l5-1L21 7a2 2 0 0 0 0-3l-1-1a2 2 0 0 0-3 0L4 16l-1 5Z',
  user: 'M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0 M3 21v-2a7 7 0 0 1 7-7h4a7 7 0 0 1 7 7v2H3Z',
  logout: 'M9 3H3v18h6 M9 12h12 M16 7l5 5-5 5',
  file: 'M14 2H5v20h14V7l-5-5Z M14 2v6h5 M8 12h8 M8 16h6',
  send: 'm22 2-7 20-4-9-9-4L22 2Z M11 13 22 2',
  save: 'M3 3h15l3 3v15H3V3Z M7 3v6h9V3 M7 21v-8h10v8 M13 5v2',
  chart: 'M3 3v18h19 M7 16v-5 M13 16V6 M19 16v-8',
  eye: 'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
  image: 'M3 3h18v18H3V3Z M3 17l6-6 4 4 3-3 5 5 M17 7h.01',
}
</script>
<template><svg class="ui-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false"><path :d="paths[name]"/></svg></template>
<style scoped>.ui-icon { width:1.2em; height:1.2em; flex-shrink:0; display:inline-block; vertical-align:middle; }</style>
