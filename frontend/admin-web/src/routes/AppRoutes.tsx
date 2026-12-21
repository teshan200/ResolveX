import type { ReactElement } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { AppLayout } from '../layout/AppLayout'
import { areas, navItems } from '../layout/navigation'
import { AdminUsersPage } from '../pages/AdminUsersPage'
import { RequireArea } from '../auth/RequireArea'
import { RequireCompanyAdmin } from '../auth/RequireCompanyAdmin'
import { AuthCallbackPage } from '../pages/AuthCallbackPage'
import { AiReviewQueuePage } from '../pages/AiReviewQueuePage'
import { AnnouncementDetailPage } from '../pages/AnnouncementDetailPage'
import { AnnouncementEditorPage } from '../pages/AnnouncementEditorPage'
import { AnnouncementsPage } from '../pages/AnnouncementsPage'
import { AnalyticsPage } from '../pages/AnalyticsPage'
import { BillingPage } from '../pages/BillingPage'
import { BranchEmployeesPage } from '../pages/BranchEmployeesPage'
import { BranchDetailPage } from '../pages/BranchDetailPage'
import { BranchesPage } from '../pages/BranchesPage'
import { BranchAnalyticsPage } from '../pages/BranchAnalyticsPage'
import { BranchOverviewPage } from '../pages/BranchOverviewPage'
import { BranchTicketDetailPage } from '../pages/BranchTicketDetailPage'
import { BranchTicketsPage } from '../pages/BranchTicketsPage'
import { ChoosePlanPage } from '../pages/ChoosePlanPage'
import { CompaniesPage } from '../pages/CompaniesPage'
import { CouponDetailPage } from '../pages/CouponDetailPage'
import { CouponsPage } from '../pages/CouponsPage'
import { ComplaintDetailPage } from '../pages/ComplaintDetailPage'
import { ComplaintsOverviewPage } from '../pages/ComplaintsOverviewPage'
import { EscalatedToMePage } from '../pages/EscalatedToMePage'
import { FeedbackFormsPage } from '../pages/FeedbackFormsPage'
import { FormBuilderPage } from '../pages/FormBuilderPage'
import { QrCodesPage } from '../pages/QrCodesPage'
import { SettingsPage } from '../pages/SettingsPage'
import { TenantDashboardPage } from '../pages/TenantDashboardPage'
import { EscalationDetailPage } from '../pages/EscalationDetailPage'
import { EmployeesPage } from '../pages/EmployeesPage'
import { EscalationInboxPage } from '../pages/EscalationInboxPage'
import { ForgotPasswordPage } from '../pages/ForgotPasswordPage'
import { GoogleSigninPage } from '../pages/GoogleSigninPage'
import { GoogleSignupPage } from '../pages/GoogleSignupPage'
import { HierarchyConfigurePage } from '../pages/HierarchyConfigurePage'
import { HierarchyPage } from '../pages/HierarchyPage'
import { LandingPage } from '../pages/LandingPage'
import { LoginPage } from '../pages/LoginPage'
import { OnboardingSuccessPage } from '../pages/OnboardingSuccessPage'
import { PaymentPage } from '../pages/PaymentPage'
import { PlaceholderPage } from '../pages/PlaceholderPage'
import { PlansPricingPage } from '../pages/PlansPricingPage'
import { PlatformAuditLogPage } from '../pages/PlatformAuditLogPage'
import { PlatformAnalyticsPage } from '../pages/PlatformAnalyticsPage'
import { PlatformOverviewPage } from '../pages/PlatformOverviewPage'
import { ResetPasswordPage } from '../pages/ResetPasswordPage'
import { RegisterPage } from '../pages/RegisterPage'
import { ReportsPage } from '../pages/ReportsPage'
import { ResolutionApprovalsPage } from '../pages/ResolutionApprovalsPage'
import { SlaPoliciesPage } from '../pages/SlaPoliciesPage'

import { StaffWorkloadPage } from '../pages/StaffWorkloadPage'

import { SubscriptionsPage } from '../pages/SubscriptionsPage'

import { TenantDetailPage } from '../pages/TenantDetailPage'
import { VerifyEmailConfirmPage } from '../pages/VerifyEmailConfirmPage'
import { VerifyEmailPage } from '../pages/VerifyEmailPage'

// Screens that have been built, keyed by full path. Anything else falls back to a placeholder.
const builtPages: Record<string, ReactElement> = {

  '/branch/approvals': <ResolutionApprovalsPage />,
  '/super-admin/overview': <PlatformOverviewPage />,
  '/super-admin/analytics': <PlatformAnalyticsPage />,
  '/super-admin/admin-users': <AdminUsersPage />,
  '/super-admin/companies': <CompaniesPage />,

  '/branch/ai-review': <AiReviewQueuePage />,
  
  '/super-admin/subscriptions': <SubscriptionsPage />,
  '/super-admin/plans': <PlansPricingPage />,
  '/super-admin/coupons': <CouponsPage />,
  '/super-admin/announcements': <AnnouncementsPage />,
  '/super-admin/audit-log': <PlatformAuditLogPage />,
  '/branch/escalations': <EscalationInboxPage />,
  '/branch/analytics': <BranchAnalyticsPage />,
  '/branch/overview': <BranchOverviewPage />,
  '/branch/staff': <StaffWorkloadPage />,
  '/branch/tickets': <BranchTicketsPage />,
  '/branch/employees': <BranchEmployeesPage />,
  '/branch/qr-codes': <QrCodesPage mode="branch" />,
  '/tenant/dashboard': <TenantDashboardPage />,
  '/tenant/feedback-forms': <FeedbackFormsPage />,
  '/tenant/qr-codes': <QrCodesPage />,
  '/tenant/billing': <BillingPage />,
  '/tenant/settings': <SettingsPage />,
  '/tenant/analytics': <AnalyticsPage />,

  '/tenant/complaints': <ComplaintsOverviewPage />,

  '/tenant/branches': <BranchesPage />,
  '/tenant/employees': <EmployeesPage />,
  '/tenant/hierarchy': <HierarchyPage />,
  '/tenant/escalated': <EscalatedToMePage />,
  '/tenant/reports': <ReportsPage />,
  '/tenant/sla-policies': <SlaPoliciesPage />,
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<LandingPage />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/auth/callback" element={<AuthCallbackPage />} />
      <Route path="/forgot-password"element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/verify-email" element={<VerifyEmailPage />} />
      <Route path="/verify-email/confirm" element={<VerifyEmailConfirmPage />} />
      <Route path="/signup/google" element={<GoogleSignupPage />} />
      <Route path="/signin/google" element={<GoogleSigninPage />} />
      <Route path="/choose-plan" element={<RequireCompanyAdmin><ChoosePlanPage /></RequireCompanyAdmin>} />
      <Route path="/payment" element={<RequireCompanyAdmin><PaymentPage /></RequireCompanyAdmin>} />
      <Route path="/onboarding-success" element={<RequireCompanyAdmin><OnboardingSuccessPage /></RequireCompanyAdmin>} />
      {areas.map((area) => (
        <Route key={area.basePath} path={area.basePath}
          element={
            <RequireArea basePath={area.basePath}>
              <AppLayout area={area} />
            </RequireArea>
          }
        >
          <Route index element={<Navigate to={navItems(area)[0].path} replace />} />
          {navItems(area).map((item) => (
            <Route
              key={item.path}
              path={item.path}
              element={
                builtPages[`${area.basePath}/${item.path}`] ?? (
                  <PlaceholderPage title={item.label} />
                )
              }
            />
          ))}
          {area.basePath === '/super-admin' && (
            <>
              <Route path="companies/:companyId" element={<TenantDetailPage />} />
              <Route path="coupons/:couponId" element={<CouponDetailPage />} />
              <Route path="announcements/new" element={<AnnouncementEditorPage />} />
              <Route path="announcements/:announcementId" element={<AnnouncementDetailPage />} />
              <Route path="announcements/:announcementId/edit" element={<AnnouncementEditorPage />} />
            </>
          )}
          {area.basePath === '/branch' && (
            <Route path="tickets/:ticketId" element={<BranchTicketDetailPage />} />
          )}
          {area.basePath === '/tenant' && (
            <>
              <Route path="branches/:branchId" element={<BranchDetailPage />} />
              <Route path="hierarchy/configure" element={<HierarchyConfigurePage />} />
              <Route path="feedback-forms/:formId" element={<FormBuilderPage />} />
              <Route path="complaints/:complaintId" element={<ComplaintDetailPage />} />
              <Route path="escalated/:escalationId" element={<EscalationDetailPage />} />
            </>
          )}
        </Route>
      ))}
      <Route path="*" element={<Navigate to="/login" replace />} />
    </Routes>
  )
}
