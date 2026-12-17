import { createBrowserRouter } from 'react-router'
import { AdminBookingsPage } from '../features/admin/AdminBookingsPage'
import { AdminDisputesPage } from '../features/admin/AdminDisputesPage'
import { AdminEmailPage } from '../features/admin/AdminEmailPage'
import { AdminLayout } from '../features/admin/AdminLayout'
import { AdminListingsPage } from '../features/admin/AdminListingsPage'
import { AdminOwnersPage } from '../features/admin/AdminOwnersPage'
import { AdminVerificationsPage } from '../features/admin/AdminVerificationsPage'
import { AccountPage } from '../features/auth/AccountPage'
import { LoginPage } from '../features/auth/LoginPage'
import { RegisterPage } from '../features/auth/RegisterPage'
import { RequireAuth } from '../features/auth/RequireAuth'
import { VerifyPhonePage } from '../features/auth/VerifyPhonePage'
import { BookingPage } from '../features/booking/BookingPage'
import { MyBookingsPage } from '../features/booking/MyBookingsPage'
import { HostBookingsPage } from '../features/host/HostBookingsPage'
import { HostDashboardPage } from '../features/host/HostDashboardPage'
import { PricingCalendarPage } from '../features/host/PricingCalendarPage'
import { PropertyEditorPage } from '../features/host/PropertyEditorPage'
import { ListingPage } from '../features/listing/ListingPage'
import { ConversationPage } from '../features/messaging/ConversationPage'
import { MessagesPage } from '../features/messaging/MessagesPage'
import { SearchPage } from '../features/search/SearchPage'
import { VerificationPage } from '../features/verification/VerificationPage'
import { Layout } from './Layout'

export const router = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { index: true, element: <SearchPage /> },
      { path: 'listings/:listingId', element: <ListingPage /> },
      { path: 'bookings', element: <RequireAuth><MyBookingsPage /></RequireAuth> },
      { path: 'bookings/:bookingId', element: <RequireAuth><BookingPage /></RequireAuth> },
      { path: 'messages', element: <RequireAuth><MessagesPage /></RequireAuth> },
      { path: 'messages/:conversationId', element: <RequireAuth><ConversationPage /></RequireAuth> },
      { path: 'host', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><HostDashboardPage /></RequireAuth> },
      { path: 'host/bookings', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><HostBookingsPage /></RequireAuth> },
      { path: 'host/verification', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><VerificationPage /></RequireAuth> },
      { path: 'host/properties/new', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><PropertyEditorPage /></RequireAuth> },
      { path: 'host/properties/:propertyId', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><PropertyEditorPage /></RequireAuth> },
      { path: 'host/properties/:propertyId/calendar', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><PricingCalendarPage /></RequireAuth> },
      {
        path: 'admin',
        element: <RequireAuth roles={['ADMIN']}><AdminLayout /></RequireAuth>,
        children: [
          { index: true, element: <AdminListingsPage /> },
          { path: 'verifications', element: <AdminVerificationsPage /> },
          { path: 'disputes', element: <AdminDisputesPage /> },
          { path: 'bookings', element: <AdminBookingsPage /> },
          { path: 'owners', element: <AdminOwnersPage /> },
          { path: 'email', element: <AdminEmailPage /> },
        ],
      },
      { path: 'login', element: <LoginPage /> },
      { path: 'register', element: <RegisterPage /> },
      { path: 'account', element: <RequireAuth><AccountPage /></RequireAuth> },
      { path: 'verify-phone', element: <RequireAuth><VerifyPhonePage /></RequireAuth> },
    ],
  },
])
