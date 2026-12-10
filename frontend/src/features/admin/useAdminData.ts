import { useEffect, useState } from 'react'
import { useOutletContext } from 'react-router'
import { apiGet } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'

/** What AdminLayout gives its pages: counts the waiting work again. */
export interface AdminContext {
  recount: () => void
}

/** Loads what is at this address, and again after every step an admin takes. */
export function useAdminData<T>(path: string) {
  const errorMessage = useErrorMessage()
  const { recount } = useOutletContext<AdminContext>()
  const [loaded, setLoaded] = useState<{ path: string; data: T } | null>(null)
  const [version, setVersion] = useState(0)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    let current = true
    apiGet<T>(path)
      .then((data) => { if (current) setLoaded({ path, data }) })
      .catch((e) => { if (current) setError(errorMessage(e)) })
    return () => { current = false }
  }, [path, version, errorMessage])

  async function act(step: () => Promise<unknown>) {
    setBusy(true)
    setError(null)
    try {
      await step()
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      // Also after a refusal: usually someone else was faster
      setVersion((v) => v + 1)
      recount()
      setBusy(false)
    }
  }

  return { data: loaded?.path === path ? loaded.data : null, error, busy, act }
}
