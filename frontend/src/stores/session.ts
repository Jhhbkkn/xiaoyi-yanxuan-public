import { defineStore } from 'pinia'

export type SessionStatus = 'unknown' | 'anonymous' | 'authenticated'

export const useSessionStore = defineStore('session', {
  state: () => ({
    status: 'unknown' as SessionStatus,
    user: null as null | { id: string; displayName: string },
    permissions: [] as string[],
  }),
})
