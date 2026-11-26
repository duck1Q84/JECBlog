import client from './client'
export async function getDashboard() { return (await client.get('/admin/dashboard')).data }
