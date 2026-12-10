export const DISPUTE_CATEGORIES = ['NO_ACCESS', 'NOT_AS_DESCRIBED', 'NOT_CLEAN', 'UNSAFE', 'OTHER'] as const
export type DisputeCategory = (typeof DISPUTE_CATEGORIES)[number]

/** A guest's problem with one stay. report is null when nothing was reported. */
export interface StayProblem {
  canReport: boolean
  report: {
    category: DisputeCategory
    description: string
    openedAt: string
    /** Null until an admin has settled it. */
    resolution: string | null
    resolvedAt: string | null
  } | null
}
