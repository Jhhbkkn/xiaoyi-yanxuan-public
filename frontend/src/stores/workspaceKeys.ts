export const COMPARISON_GUEST_KEY = 'xiaoyi-comparison-v1-guest'
export const SELECTION_GUEST_KEY = 'xiaoyi-selection-schemes-v2-guest'
export const BROWSING_GUEST_KEY = 'xiaoyi-browsing-history'
export const SELECTION_OWNED_KEY = (id: number) => `xiaoyi-selection-schemes-v2-${id}`
export const SELECTION_MIGRATED_KEY = (id: number) => `xiaoyi-selection-migrated-v1-${id}`
export const GUEST_ASKED_KEY = (id: number) => `xiaoyi-guest-migration-asked-v1-${id}`
export const GUEST_CLAIMED_KEY = 'xiaoyi-guest-migration-claimed-v1'

// Keep the original source as well as a stable, content-addressed backup.
export function preserveMigrationSource(key: string) {
  const raw = localStorage.getItem(key)
  if (raw === null) return
  let hash = 2166136261
  for (let i = 0; i < raw.length; i++) hash = Math.imul(hash ^ raw.charCodeAt(i), 16777619)
  localStorage.setItem(`xiaoyi-migration-backup-v1:${key}:${hash >>> 0}`, raw)
}
