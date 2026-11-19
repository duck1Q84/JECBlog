import { test } from 'node:test'
import assert from 'node:assert/strict'
import { isSafeImageUrl } from './imageUrl.js'
import { errorMessage } from './api/client.js'
test('image protocols and credentials are restricted',()=>{
 for(const value of ['', 'http://example.com/a.png','https://example.com/a.png']) assert.equal(isSafeImageUrl(value),true)
 for(const value of ['javascript:alert(1)','data:image/png,x','//example.com/a','https://user:pass@example.com/a','https://','https://example.com/'+'a'.repeat(1000)]) assert.equal(isSafeImageUrl(value),false)
})
test('errors never display raw exception messages or field values',()=>{
 for(const status of [400,401,403,404,409,500]) {
   const text=errorMessage({response:{status,data:{message:'SECRET_STACK',fieldErrors:{email:'SECRET_VALUE'}}}})
   assert.ok(!text.includes('SECRET'));assert.ok(/[ぁ-んァ-ヶ]/u.test(text))
 }
 assert.equal(errorMessage({response:{status:404,data:{code:'ARTICLE_NOT_FOUND'}}}),'記事が見つかりません。')
})
