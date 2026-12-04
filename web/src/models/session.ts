export interface Account {
  id: string
  username: string
  role?: string | null
  avatarUrl?: string | null
  bio?: string | null
}

export interface Credentials {
  username: string
  password: string
}

export function hasValidUsernameLength(username: string) {
  const length = Array.from(username).length
  return length >= 2 && length <= 10
}
