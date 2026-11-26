// Iterative traversal retains orphans/cycles and caps indentation without losing replies.
export function commentThreads(comments) {
  const nodes = new Map()
  for (const comment of comments) if (comment?.id != null && !nodes.has(String(comment.id))) nodes.set(String(comment.id), comment)
  const children = new Map(), roots = []
  for (const [id, comment] of nodes) {
    const parent = comment.parentCommentId == null ? null : String(comment.parentCommentId)
    if (parent === null || parent === id || !nodes.has(parent)) roots.push(id)
    else { if (!children.has(parent)) children.set(parent, []); children.get(parent).push(id) }
  }
  const seen = new Set(), result = []
  function walk(id) {
    const stack = [{ id, depth: 0 }]
    while (stack.length) {
      const entry = stack.pop()
      if (seen.has(entry.id)) continue
      seen.add(entry.id)
      result.push({ comment: nodes.get(entry.id), depth: Math.min(entry.depth, 4) })
      const next = children.get(entry.id) || []
      for (let i = next.length - 1; i >= 0; i--) stack.push({ id: next[i], depth: entry.depth + 1 })
    }
  }
  roots.forEach(walk)
  for (const id of nodes.keys()) walk(id)
  return result
}
