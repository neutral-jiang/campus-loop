import { defineStore } from 'pinia'

export type Role = 'USER' | 'MERCHANT' | 'ADMIN'

interface AuthState {
  token: string
  userId: string | null
  nickname: string
  role: Role | ''
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    token: localStorage.getItem('token') || '',
    userId: localStorage.getItem('userId') || null,
    nickname: localStorage.getItem('nickname') || '',
    role: (localStorage.getItem('role') as Role | '') || '',
  }),
  getters: {
    isLoggedIn: (s) => !!s.token,
  },
  actions: {
    setLogin(payload: { token: string; userId: string; nickname: string; role: Role }) {
      this.token = payload.token
      this.userId = payload.userId
      this.nickname = payload.nickname
      this.role = payload.role
      localStorage.setItem('token', payload.token)
      localStorage.setItem('userId', payload.userId)
      localStorage.setItem('nickname', payload.nickname)
      localStorage.setItem('role', payload.role)
    },
    logout() {
      this.token = ''
      this.userId = null
      this.nickname = ''
      this.role = ''
      localStorage.removeItem('token')
      localStorage.removeItem('userId')
      localStorage.removeItem('nickname')
      localStorage.removeItem('role')
    },
  },
})
