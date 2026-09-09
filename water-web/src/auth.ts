// Token 工具类：localStorage 存储 token
const TOKEN_KEY = 'water_token'
const USER_KEY = 'water_user'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

export function removeToken(): void {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

export function getUser(): any {
  const s = localStorage.getItem(USER_KEY)
  return s ? JSON.parse(s) : null
}

export function setUser(user: any): void {
  localStorage.setItem(USER_KEY, JSON.stringify(user))
}
