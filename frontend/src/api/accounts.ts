import { requestApi, resetCsrfToken } from './client'

export interface Account {
  accountName: string
}

export interface LoginRequest {
  accountName: string
  password: string
}

export interface RegistrationRequest extends LoginRequest {
  passwordConfirmation: string
}

export async function registerAccount(details: RegistrationRequest): Promise<Account> {
  const account = await requestApi<Account, RegistrationRequest>({ method: 'post', url: '/accounts', data: details })
  // 服务端在注册成功时清除了旧凭证，下次写请求需要重新获取。
  resetCsrfToken()
  return account
}

export function getCurrentAccount(): Promise<Account> {
  return requestApi<Account>({ url: '/accounts/me' })
}

export async function loginAccount(credentials: LoginRequest): Promise<Account> {
  const account = await requestApi<Account, LoginRequest>({ method: 'post', url: '/sessions', data: credentials })
  resetCsrfToken()
  return account
}
