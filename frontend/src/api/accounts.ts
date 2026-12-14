import { getApiError, requestApi, resetCsrfToken } from './client'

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

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
  newPasswordConfirmation: string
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

export function changePassword(details: ChangePasswordRequest): Promise<null> {
  resetCsrfToken()
  return requestApi<null, ChangePasswordRequest>({ method: 'patch', url: '/accounts/me/password', data: details })
}

export async function cancelAccount(currentPassword: string): Promise<void> {
  resetCsrfToken()
  await requestApi<null, { currentPassword: string }>({
    method: 'post', url: '/accounts/me/cancellation', data: { currentPassword },
  })
  resetCsrfToken()
}

export async function logoutAccount(): Promise<void> {
  // 其他标签页可能已更新共享的 CSRF Cookie，退出前按当前 Cookie 初始化凭证。
  resetCsrfToken()
  try {
    await requestApi<null>({ method: 'delete', url: '/sessions/current' })
  } catch (error) {
    if (getApiError(error)?.data?.code !== 'AUTH_REQUIRED') throw error
  }
  resetCsrfToken()
}
