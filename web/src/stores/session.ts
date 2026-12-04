import { defineStore } from 'pinia'
import { ref, shallowRef } from 'vue'
import { demoMode } from '../demo/mode'
import type { Account, Credentials } from '../models/session'
import { fetchCurrentUser, signIn, signOut, updateProfile, type ProfileInput } from '../services/account'
import { configureSession } from '../services/request'

const storageKey = demoMode ? 'tihu.demo.session' : 'tihu.session'

export const useSession = defineStore('session', () => {
  const user = shallowRef<Account>()
  const restoring = ref(false)
  let token = sessionStorage.getItem(storageKey) || ''
  let pendingRestore: Promise<void> | undefined
  configureSession(token, clearSession)

  function clearSession() {
    token = ''
    user.value = undefined
    sessionStorage.removeItem(storageKey)
    configureSession('', clearSession)
  }

  function restore() {
    if (!token || user.value) return Promise.resolve()
    if (pendingRestore) return pendingRestore

    const restoringToken = token
    restoring.value = true
    pendingRestore = fetchCurrentUser().then(account => {
      if (token === restoringToken) user.value = account
    }).catch(error => {
      // Invalid sessions have already been cleared by the request client.
      if (token === restoringToken) throw error
    }).finally(() => {
      restoring.value = false
      pendingRestore = undefined
    })
    return pendingRestore
  }

  async function login(credentials: Credentials) {
    const result = await signIn(credentials)
    token = result.token
    configureSession(token, clearSession)
    sessionStorage.setItem(storageKey, token)
    user.value = result.userInfo
  }

  async function logout() {
    await signOut()
    clearSession()
  }

  async function saveProfile(input: ProfileInput) {
    const activeToken = token
    const account = await updateProfile(input)
    if (activeToken === token) user.value = account
  }

  return { user, restoring, restore, login, logout, saveProfile }
})
