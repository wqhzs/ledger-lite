import { client, resetCsrfToken } from './client'

export async function registerAccount(details) {
  const { data } = await client.post('/accounts', details)
  resetCsrfToken()
  return data
}

export async function getCurrentAccount() {
  const { data } = await client.get('/accounts/me')
  return data
}
