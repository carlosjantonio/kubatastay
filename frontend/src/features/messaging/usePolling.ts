import { useEffect } from 'react'

/** Runs the action now, every few seconds while the page is visible, and when it becomes visible again. */
export function usePolling(action: () => void, seconds: number) {
  useEffect(() => {
    const run = () => {
      if (document.visibilityState === 'visible') action()
    }
    run()
    const timer = setInterval(run, seconds * 1000)
    document.addEventListener('visibilitychange', run)
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', run)
    }
  }, [action, seconds])
}
