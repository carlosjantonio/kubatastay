import { createBrowserRouter } from 'react-router'
import { AdminPage } from '../features/admin/AdminPage'
import { LoginPage } from '../features/auth/LoginPage'
import { BookingPage } from '../features/booking/BookingPage'
import { HostDashboardPage } from '../features/host/HostDashboardPage'
import { ListingPage } from '../features/listing/ListingPage'
import { SearchPage } from '../features/search/SearchPage'
import { Layout } from './Layout'

export const router = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { index: true, element: <SearchPage /> },
      { path: 'listings/:listingId', element: <ListingPage /> },
      { path: 'bookings/:bookingId', element: <BookingPage /> },
      { path: 'host', element: <HostDashboardPage /> },
      { path: 'admin', element: <AdminPage /> },
      { path: 'login', element: <LoginPage /> },
    ],
  },
])
