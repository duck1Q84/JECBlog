import { test } from 'node:test'
import assert from 'node:assert/strict'
import { isSafeImageUrl } from './imageUrl.js'
import { errorMessage } from './api/client.js'
import { IMAGE_TYPES, MAX_IMAGE_BYTES, imageFileError } from './imageUpload.js'
test('image protocols and credentials are restricted',()=>{
 for(const value of ['', 'http://example.com/a.png','https://example.com/a.png','/api/images/'+'0a'.repeat(16)]) assert.equal(isSafeImageUrl(value),true)
 for(const value of ['javascript:alert(1)','data:image/png,x','//example.com/a','https://user:pass@example.com/a','https://','https://example.com/'+'a'.repeat(1000),
   '/api/images/abc','/api/images/'+'A'.repeat(32),'/api/images/'+'a'.repeat(32)+'/x','/api/users/me','/etc/passwd']) assert.equal(isSafeImageUrl(value),false)
})
test('errors never display raw exception messages or field values',()=>{
 for(const status of [400,401,403,404,409,500]) {
   const text=errorMessage({response:{status,data:{message:'SECRET_STACK',fieldErrors:{email:'SECRET_VALUE'}}}})
   assert.ok(!text.includes('SECRET'));assert.ok(/[ぁ-んァ-ヶ]/u.test(text))
 }
 assert.equal(errorMessage({response:{status:404,data:{code:'ARTICLE_NOT_FOUND'}}}),'記事が見つかりません。')
})
test('image files are checked before upload',()=>{
 const file=(type,size)=>({type,size})
 for(const type of IMAGE_TYPES) assert.equal(imageFileError(file(type,MAX_IMAGE_BYTES)),'')
 assert.match(imageFileError(file('image/svg+xml',10)),/JPEG/)
 assert.match(imageFileError(file('text/html',10)),/JPEG/)
 assert.match(imageFileError(file('image/png',MAX_IMAGE_BYTES+1)),/2MB/)
 assert.match(imageFileError(file('image/png',0)),/選択/)
 assert.match(imageFileError(null),/選択/)
 assert.equal(errorMessage({response:{status:413,data:''}}),'画像は2MB以下にしてください。')
})
