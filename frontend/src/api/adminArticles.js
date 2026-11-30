import client from './client'
export const getAdminArticles=params=>client.get('/admin/articles',{params}).then(r=>r.data)
export const getAdminArticle=id=>client.get('/admin/articles/'+id).then(r=>r.data)
export const setAdminArticleStatus=(id,status)=>client.patch('/admin/articles/'+id+'/status',{status}).then(r=>r.data)
export const deleteAdminArticle=id=>client.delete('/admin/articles/'+id)
export const getAdminArticleCategories=()=>client.get('/categories').then(r=>r.data)
