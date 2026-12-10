# ResolveX Admin Web

Administration dashboard for ResolveX (React + TypeScript + Vite + Tailwind CSS). It serves three roles: **Super Admin**, **Tenant Admin** and **Branch Manager**. The design is in the ResolveX Figma file, and the Figma screen names are used below.

## Getting started

```bash
npm install
npm run dev
```

Other scripts: `npm run build`, `npm run lint`, `npm run preview`.

## Project structure

```
src/
  components/ui/   Reusable components (Button, Input, Badge, Card, Modal)
  layout/          AppLayout, Sidebar, TopBar and navigation.ts (menu per role)
  pages/           Screens
  features/        Feature code (one folder per feature)
  routes/          AppRoutes.tsx (all routes)
  services/        API calls
  hooks/ types/ mocks/
```

- Colours, fonts and radii come from the Figma design tokens in `src/index.css`.
- The menu for each role is defined in `src/layout/navigation.ts`.
- Sign-in uses our own login page with Asgardeo behind it (`src/auth/`): the form sends the email and password to Asgardeo's app-native authentication API, Google uses a page redirect, and the access token is sent to the backend (`GET /me`), which says who the user is and which area they belong to. Each area (`/super-admin`, `/tenant`, `/branch`) opens only for its own role, and the backend checks every request again. While building screens you can skip the redirects by setting `VITE_DISABLE_ROUTE_GUARDS=true` in a local `.env` (dev server only). See `.env.example`.

## Screens and API endpoints

All endpoints are under `/api/v1` and are **proposed**, to be agreed with the backend team. The tenant is taken from the login token, so the client never sends a tenant id. **Built** means the real screen exists. **Placeholder** means the route exists but shows an empty page. **Planned** means the route does not exist yet.

### Public and onboarding

| Figma screen | Route | Status | Endpoints |
|---|---|---|---|
| Landing Page | `/` | Built | `GET /plans` |
| Company Registration | `/register` | Built, connected to the backend | `POST /api/v1/tenants/register` |
| Email Verification | `/verify-email` | Built, connected to the backend | `POST /api/v1/tenants/resend-verification` |
| Email verification link (not in Figma, needed for the real flow) | `/verify-email/confirm?token=` | Built, connected to the backend | `POST /api/v1/tenants/verify-email` |
| Sign up with Google, Connecting | `/signup/google` | Built | Handled by Asgardeo |
| Login | `/login` | Built | Handled by Asgardeo, then `GET /me` |
| Sign in with Google, Connecting | `/signin/google` | Built | Handled by Asgardeo |
| Forgot / Reset Password | `/forgot-password`, `/reset-password` | Built | Handled by Asgardeo |
| Choose Plan | `/choose-plan` | Built | `GET /plans` |
| Payment | `/payment` | Built | `POST /subscription/checkout` (PayHere sandbox) |
| Onboarding Success | `/onboarding-success` | Built | `POST /tenants/activate` |

Registration, resend and email verification call the real backend (`src/services/registrationService.ts`, through `src/services/api.ts`). Start the backend first (see `backend/README.md`); the app finds it at `VITE_API_BASE_URL` (default `http://localhost:8081`, see `.env.example`). The backend decides what is valid and returns an error per field, which the form shows next to that field. In the backend's development mail mode the verification link is printed in the backend log instead of being emailed.

The plan flow is Choose Plan (`/choose-plan`), Payment (`/payment`), then Onboarding Success. Plans and prices come from `src/services/planService.ts`, and the payment is a mock sandbox in `src/services/paymentService.ts`. In the Payment form, use the card `4242 4242 4242 4242` to succeed, or `4000 0000 0000 0002` to see a declined payment.

### Super Admin (`/super-admin`)

| Figma screen | Route | Status | Endpoints |
|---|---|---|---|
| SA · Platform Overview | `/super-admin/overview` | Built | `GET /admin/usage` |
| SA · Companies, Tenant Detail, Suspend Tenant | `/super-admin/companies` | Built | `GET /admin/tenants`, `GET /admin/tenants/{id}`, `POST /admin/tenants/{id}/suspend`, `POST /admin/tenants/{id}/reactivate`, `POST /admin/tenants/{id}/deactivate` |
| SA · Subscriptions | `/super-admin/subscriptions` | Built | `GET /admin/subscriptions?period=` |
| SA · Plans & Pricing | `/super-admin/plans` | Built | `GET /admin/plans`, `POST /admin/plans`, `PUT /admin/plans/{id}` |
| SA · Platform Audit Log | `/super-admin/audit-log` | Built | `GET /admin/audit-logs` |
| SA · Admin Users | `/super-admin/admin-users` | Built | `GET /admin/tenant-admins` (proposed) |
| SA · Analytics, Custom Range, CSV / PDF report | `/super-admin/analytics` | Built | `GET /admin/analytics?from=&to=`, `GET /admin/analytics/report?format=csv\|pdf` (proposed) |

### Tenant Admin (`/tenant`)

| Figma screen | Route | Status | Endpoints |
|---|---|---|---|
| TA · Dashboard | `/tenant/dashboard` | Placeholder | `GET /analytics/overview` |
| TA · Complaints Overview, Complaint Detail | `/tenant/complaints` | Placeholder | `GET /tickets`, `GET /tickets/{id}`, `GET /tickets/{id}/history` |
| TA · Escalated to Me, Escalated Complaint | `/tenant/escalated` | Placeholder | `GET /escalations`, `GET /tickets/{id}/escalations` |
| TA · Branches, Add Branch, Branch Detail | `/tenant/branches` | Placeholder | `GET /branches`, `POST /branches`, `GET /branches/{id}`, `PUT /branches/{id}`, `DELETE /branches/{id}` |
| TA · Employees, Add / Edit / Remove Employee | `/tenant/employees` | Placeholder | `GET /employees`, `POST /employees`, `GET /employees/{id}`, `PUT /employees/{id}`, `DELETE /employees/{id}` |
| TA · Hierarchy | `/tenant/hierarchy` | Placeholder | `GET /hierarchy`, `PUT /hierarchy` |
| TA · Feedback Forms, Form Builder | `/tenant/feedback-forms`, `/tenant/feedback-forms/:formId` | Built, connected to feedback-service (`VITE_FEEDBACK_API_URL`, default `http://localhost:8083`; sample data with `VITE_FEEDBACK_MOCK=true`). The builder autosaves 0.8 s after each change and Publish makes the draft live. Version history lists every version and each can be previewed; the row menu is not connected yet. | `GET /forms`, `POST /forms`, `GET /forms/{id}`, `GET /forms/{id}/versions`, `PUT /forms/{id}/draft`, `POST /forms/{id}/publish`, `PUT /forms/{id}/status` |
| TA · QR Codes, QR Code Preview, Disable QR Code | `/tenant/qr-codes` | Built, connected to feedback-service (sample data with `VITE_QR_MOCK=true`). Lists every code of the company with search, branch, form and status filters, preview with the QR picture, download PNG, enable and disable. | `GET /qr-codes`, `GET /qr-codes/filters`, `GET /qr-codes/{id}`, `PUT /qr-codes/{id}/status`, `GET /qr-codes/{id}/image` |
| BM · QR Codes | `/branch/qr-codes` | Built, connected to feedback-service. Same page as the Tenant Admin tab, limited to the manager's own branch, plus Generate QR code. No Figma frame yet: it reuses the tab layout. | `POST /qr-codes`, `GET /qr-codes/form-options` and the endpoints above |
| TA · SLA Policies | `/tenant/sla-policies` | Built, connected to sla-service (`VITE_SLA_API_URL`, default `http://localhost:8085`; sample data with `VITE_SLA_MOCK=true`). Shows the company's targets (the service's defaults until edited) and saves changes. Each time is a whole number (typed, or moved with the arrows) with a minutes / hours selector. | `GET /sla-policies`, `PUT /sla-policies` |
| TA · Analytics | `/tenant/analytics` | Placeholder | `GET /analytics/overview`, `GET /analytics/branches`, `GET /analytics/staff` |
| TA · Reports | `/tenant/reports` | Placeholder | `GET /reports`, `GET /reports/{id}/export?format=pdf\|csv` |
| TA · Audit Log | `/tenant/audit-log` | Placeholder | `GET /audit-logs` |
| TA · Billing & Plan, Payment Failed | `/tenant/billing` | Placeholder | `GET /subscription`, `POST /subscription/checkout`, `POST /subscription/upgrade`, `POST /subscription/downgrade`, `POST /subscription/renew` |
| TA · Settings, Branding | `/tenant/settings` | Placeholder | `GET /me`, `PATCH /me` |

### Branch Manager (`/branch`)

| Figma screen | Route | Status | Endpoints |
|---|---|---|---|
| BM · Branch Overview | `/branch/overview` | Placeholder | `GET /analytics/overview` |
| BM · Tickets, Ticket Detail | `/branch/tickets` | Placeholder | `GET /tickets`, `GET /tickets/{id}`, `POST /tickets/{id}/assign`, `POST /tickets/{id}/claim`, `POST /tickets/{id}/reopen`, `POST /tickets/{id}/cancel` |
| BM · AI Review Queue | `/branch/ai-review` | Placeholder | `GET /ai-reviews`, `PATCH /ai-reviews/{ticketId}` |
| BM · Resolution Approvals | `/branch/approvals` | Placeholder | `GET /approvals`, `POST /approvals/{id}/decision` |
| BM · Escalation Inbox | `/branch/escalations` | Placeholder | `GET /escalations` |
| BM · Staff & Workload | `/branch/staff` | Placeholder | `GET /analytics/staff` |
| BM · Employees, Add Employee, Employee Detail | `/branch/employees` | Built, connected to org-service: the manager's own branch only. Breaks (Approve Break, Back to Shift) are not stored by the backend yet. | `GET /my-branch`, `GET /my-branch/employees`, `POST /my-branch/employees`, `GET /my-branch/employees/{id}/profile`, `GET /my-branch/designations` |
| BM · QR Codes, Generate QR Codes, Rename QR Code | `/branch/qr-codes` | Placeholder | `GET /qr-codes`, `POST /qr-codes`, `PATCH /qr-codes/{id}` |
| BM · Branch Analytics | `/branch/analytics` | Placeholder | `GET /analytics/branches` |

### Shared (all roles)

| Purpose | Endpoint |
|---|---|
| Current user | `GET /me`, `PATCH /me` |
| Notifications | `GET /notifications`, `PATCH /notifications/{id}/read` |
| Live ticket updates and dashboard events | `WS /ws` |

When a screen is built, change its **Status** to **Built** in this file.
