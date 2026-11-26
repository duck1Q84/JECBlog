import { test } from 'node:test'
import assert from 'node:assert/strict'
import { commentThreads } from './commentThreads.js'
test('replies follow parents and deleted parents remain',()=>{
 const result=commentThreads([{id:2,parentCommentId:1},{id:1,parentCommentId:null,hidden:true},{id:3,parentCommentId:2}])
 assert.deepEqual(result.map(r=>r.comment.id),[1,2,3]);assert.deepEqual(result.map(r=>r.depth),[0,1,2])
})
test('orphans, cycles, self references and duplicates appear once',()=>{
 const result=commentThreads([{id:1,parentCommentId:2},{id:2,parentCommentId:1},{id:3,parentCommentId:99},{id:4,parentCommentId:4},{id:1,parentCommentId:2}])
 assert.equal(result.length,4);assert.equal(new Set(result.map(r=>r.comment.id)).size,4)
})
test('deep threads have bounded indentation without recursive stack overflow',()=>{
 const result=commentThreads(Array.from({length:10000},(_,i)=>({id:i+1,parentCommentId:i||null})))
 assert.equal(result.length,10000);assert.equal(Math.max(...result.map(r=>r.depth)),4)
})
