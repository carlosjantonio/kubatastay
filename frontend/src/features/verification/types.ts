export type VerificationStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

/** status is null before any documents were sent. */
export interface Verification {
  status: VerificationStatus | null
  rejectionReason: string | null
  submittedAt: string | null
}
