export type Role = 'GUEST' | 'HOST' | 'PROPERTY_MANAGER' | 'ADMIN'

export interface User {
  id: string
  fullName: string
  email: string
  phone: string
  phoneVerified: boolean
  locale: string
  roles: Role[]
}

export interface AuthResponse {
  accessToken: string
  expiresAt: string
  user: User
}

export interface RegisterInput {
  fullName: string
  email: string
  phone: string
  password: string
  accountType: Exclude<Role, 'ADMIN'>
}
