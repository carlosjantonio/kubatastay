import { createBrowserRouter } from 'react-router'
import { AdminPage } from '../features/admin/AdminPage'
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
      { path: 'host/properties/new', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><PropertyEditorPage /></RequireAuth> },
      { path: 'host/properties/:propertyId', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><PropertyEditorPage /></RequireAuth> },
      { path: 'host/properties/:propertyId/calendar', element: <RequireAuth roles={['HOST', 'PROPERTY_MANAGER']}><PricingCalendarPage /></RequireAuth> },
      { path: 'admin', element: <RequireAuth roles={['ADMIN']}><AdminPage /></RequireAuth> },
      { path: 'login', element: <LoginPage /> },
      { path: 'register', element: <RegisterPage /> },
      { path: 'verify-phone', element: <RequireAuth><VerifyPhonePage /></RequireAuth> },
    ],
  },
])
