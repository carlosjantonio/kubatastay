import { execFileSync } from 'node:child_process'

/** Removes the throwaway database and mail catcher. */
export default function teardown() {
  execFileSync('docker', ['compose', 'down', '--volumes'], { cwd: import.meta.dirname + '/..', stdio: 'ignore' })
}
