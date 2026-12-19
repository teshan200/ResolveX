import type { ReactElement } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { CustomerLayout } from '../layout/CustomerLayout'
import { CaseDetailPage } from '../pages/CaseDetailPage'
import { GuestFeedbackPage } from '../pages/GuestFeedbackPage'
import { HomePage } from '../pages/HomePage'
import { InvalidQrPage } from '../pages/InvalidQrPage'
import { PlaceholderPage } from '../pages/PlaceholderPage'
import { QrEntryPage } from '../pages/QrEntryPage'
import { RateLimitedPage } from '../pages/RateLimitedPage'
import { SubmissionSuccessPage } from '../pages/SubmissionSuccessPage'
import { SurveyExpiredPage } from '../pages/SurveyExpiredPage'
import { SurveyPage } from '../pages/SurveyPage'
import { SurveyThankYouPage } from '../pages/SurveyThankYouPage'
import { TrackCasePage } from '../pages/TrackCasePage'

// Route table for the public feedback app. Screens that are not built yet fall back to a placeholder.
const screens: Array<{ path: string; title: string; element?: ReactElement }> = [
  // What a scanned QR code opens: <customer web>/f/<public code>.
  { path: 'f/:code', title: 'Guest Feedback (QR)', element: <QrEntryPage /> },
  { path: 'feedback/:qrId', title: 'Guest Feedback', element: <GuestFeedbackPage /> },
  {
    path: 'feedback/:qrId/success',
    title: 'Submission Success',
    element: <SubmissionSuccessPage />,
  },
  { path: 'track', title: 'Track Your Case', element: <TrackCasePage /> },
  { path: 'track/:caseId', title: 'Case Detail', element: <CaseDetailPage /> },
  { path: 'survey/:caseId', title: 'Post-Resolution Survey', element: <SurveyPage /> },
  { path: 'survey/:caseId/thanks', title: 'Survey Thank You', element: <SurveyThankYouPage /> },
  { path: 'rate-limited', title: 'Rate Limited', element: <RateLimitedPage /> },
  { path: 'already-submitted', title: 'Already Submitted' },
  { path: 'survey-expired', title: 'Survey Link Expired', element: <SurveyExpiredPage /> },
]

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<CustomerLayout />}>
        {screens.map((screen) => (
          <Route
            key={screen.path}
            path={screen.path}
            element={screen.element ?? <PlaceholderPage title={screen.title} />}
          />
        ))}
      </Route>
      {/* No restaurant is known here, so these use the plain ResolveX header. */}
      <Route element={<CustomerLayout branded={false} />}>
        <Route path="/" element={<HomePage />} />
        <Route path="invalid-qr" element={<InvalidQrPage />} />
        <Route path="*" element={<Navigate to="/invalid-qr" replace />} />
      </Route>
    </Routes>
  )
}
