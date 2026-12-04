import type { Account, Credentials } from '../models/session'
import { demoAccount, demoToken, readDemoProfile, writeDemoProfile } from '../demo/account'
import { demoMode } from '../demo/mode'
import { request, requestData } from './request'

export { compressAvatar } from './local-image'

interface SessionResponse {
  token: string
  userInfo: Account
}

export async function signIn(credentials: Credentials): Promise<SessionResponse> {
  if (demoMode) return { token: demoToken, userInfo: readDemoProfile() }

  const result = await requestData<SessionResponse>('/users/login', {
    method: 'POST',
    data: credentials,
  })
  if (!result.token || !result.userInfo?.username) throw new Error('服务器未返回有效会话。')
  return { token: result.token, userInfo: normalizeAccount(result.userInfo) }
}

export async function register(credentials: Credentials) {
  await request('/users/register', { method: 'POST', data: credentials })
}

export async function fetchCurrentUser() {
  if (demoMode) return readDemoProfile()
  return normalizeAccount(await requestData<Account>('/users/me', undefined, true))
}

export async function signOut() {
  if (!demoMode) await request('/users/logout', { method: 'POST' }, true)
}

export interface EmailStatus {
  enabled: boolean
  address: string | null
}

export function fetchMailStatus(signal: AbortSignal) {
  return requestData<{ enabled: boolean }>('/account/mail-status', { signal })
}

export function fetchEmailStatus(signal: AbortSignal) {
  return requestData<EmailStatus>('/account/email', { signal }, true)
}

export function requestEmailBinding(address: string, password: string) {
  return request('/account/email/code', { method: 'POST', data: { address, password } }, true)
}

export function bindEmail(address: string, password: string, code: string) {
  return requestData<EmailStatus>('/account/email', { method: 'PUT', data: { address, password, code } }, true)
}

export function requestPasswordReset(address: string) {
  return request('/account/password-reset/code', { method: 'POST', data: { address } })
}

export function resetPassword(address: string, code: string, newPassword: string) {
  return request('/account/password-reset', { method: 'POST', data: { address, code, newPassword } })
}

function normalizeAccount(account: Account): Account {
  const { id, username, role, avatarUrl, bio } = account
  return { id: String(id), username, role, avatarUrl, bio }
}

export interface ProfileInput {
  username: string
  avatarUrl: string
  bio: string
}

export async function updateProfile({ username, avatarUrl, bio }: ProfileInput) {
  if (demoMode) {
    const updated = { ...demoAccount, username, avatarUrl, bio }
    writeDemoProfile(updated)
    return updated
  }
  return normalizeAccount(await requestData<Account>('/users/me', {
    method: 'PUT',
    data: { newUsername: username, avatarUrl, bio },
  }, true))
}

export function changePassword(id: string, oldPassword: string, newPassword: string) {
  const data = new URLSearchParams({ oldPassword, newPassword })
  return request(`/users/${id}/password`, { method: 'PUT', data }, true)
}

