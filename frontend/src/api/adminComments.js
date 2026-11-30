import client from './client'
export const getAdminComments=params=>client.get('/admin/comments',{params}).then(r=>r.data)
export const getAdminComment=(id,params)=>client.get('/admin/comments/'+id,{params}).then(r=>r.data)
export const setCommentVisibility=(id,hidden)=>client.patch('/admin/comments/'+id+'/visibility',{hidden}).then(r=>r.data)
