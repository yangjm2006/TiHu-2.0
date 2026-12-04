import type { Account } from '../models/session'

export const demoAccount: Account = { id: '1', username: '演示读者', role: 'USER' }
export const demoToken = 'tihu-local-demo'

const profileKey = 'tihu.demo.profile'

export function readDemoProfile(): Account {
  const saved = sessionStorage.getItem(profileKey)
  return saved ? JSON.parse(saved) : demoAccount
}

export function writeDemoProfile(account: Account) {
  sessionStorage.setItem(profileKey, JSON.stringify(account))
}
