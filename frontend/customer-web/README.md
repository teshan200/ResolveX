# ResolveX customer web

The public, no-sign-in web app a restaurant guest opens after scanning a QR code: leave feedback, get a case ID, track the case and answer a short survey once it is resolved. Mobile first; it also works on tablets and desktops (a centred card from 640px up).

Built with React 19, Vite, TypeScript, Tailwind CSS 4, react-router and zod. It follows the ResolveX Figma design.

## Run it

```bash
cd frontend/customer-web
npm install
npm run dev
```

Open the address Vite prints (normally http://localhost:5173). `npm run build` makes a production build and `npm run lint` checks the code.

## How it fits the system

| Service | Used for | Status in this app |
|---|---|---|
| API Gateway `:8080` | Single entry point, rate limiting (planned) | Switchable with `VITE_API_GATEWAY_URL` |
| feedback-service `:8083` | Shows the published form for a QR code, receives answers | Form: real. Submit: mock (no endpoint yet) |
| ticket-service `:8084` | Turns a complaint into a case, case status, survey | Mock (planned service) |
| notification-service `:8087` | Live case updates | Not used yet |

The app sends no sign-in token: everything it calls is public.

## Settings

Copy `.env.example` to `.env` to change them (`.env` is git-ignored). Without a `.env` the defaults apply.

| Variable | Default | Meaning |
|---|---|---|
| `VITE_API_GATEWAY_URL` | not set | When set, every call goes here (the future API Gateway). |
| `VITE_FEEDBACK_API_URL` | `http://localhost:8083` | feedback-service, used until the gateway exists. |
| `VITE_FEEDBACK_MOCK` | `false` | `true` shows built-in sample data and does not call the backend. |

Restart `npm run dev` after changing `.env`.

## Screens

| Address | Screen |
|---|---|
| `/f/:code` | What a scanned QR code opens: loads the form, then the feedback form |
| `/feedback/:qrId` | The earlier fixed form, kept for demos |
| `/feedback/:qrId/success` | Thank you and the case ID |
| `/track`, `/track/:caseId` | Look up a case, then its progress |
| `/survey/:caseId`, `/survey/:caseId/thanks` | Post-resolution survey |
| `/invalid-qr` | The QR code is unknown, disabled or its form is not published (API 404) |
| `/rate-limited` | Too many submissions from this device (API 429) |
| `/survey-expired` | The survey closed (7 days after resolution) |

## Try a QR code

### Without the backend (mock)

Put `VITE_FEEDBACK_MOCK=true` in `.env`, then open:

- http://localhost:5173/f/QR-12 for a sample form with every question type
- http://localhost:5173/f/invalid for the Invalid QR screen
- http://localhost:5173/f/limited for the Rate Limited screen

Submitting a mock form gives the demo case `RX-1042`, which you can track at `/track`.

### With the real backend

1. Start PostgreSQL and tenant-service, org-service and feedback-service (see `backend/README.md`).
2. In `backend/feedback-service/.env` set `CUSTOMER_WEB_BASE_URL=http://localhost:5173`. Its default is port 5175, so QR codes would open the wrong address.
3. Sign in to admin-web as a Tenant Admin and publish a feedback form.
4. Sign in as a Branch Manager and create a QR code for that form.
5. Open `http://localhost:5173/f/<public code>`, the address the QR code holds.

The form is fetched with `GET /public/v1/qr/{code}`. A 404 opens Invalid QR and a 429 opens Rate Limited.

### Testing on a phone

Run `npm run dev -- --host`, open `http://<your-computer-ip>:5173/f/<code>` on a phone on the same network, and make sure `VITE_FEEDBACK_API_URL` points to an address the phone can reach (not `localhost`). The backend must also allow that origin.

## Submitting answers (not built in the backend yet)

feedback-service has no submit endpoint, so with the mock off a submit fails. The app is written for this contract, to agree with the feedback-service owner:

```
POST /public/v1/qr/{code}/submissions        multipart/form-data, header Idempotency-Key
  part "payload"    JSON { versionId, answers: [{ questionId, type, value }] }
  part "file:<id>"  the photo for a photo question
201 -> { caseId }     404 code not available · 409 form changed · 429 too many submissions
```

## Code map

- `src/pages/` one file per screen
- `src/features/forms/` the dynamic form: types, answers and checks, question controls, skeleton
- `src/features/feedback/`, `tracking/`, `survey/` the fixed forms and case screens
- `src/services/` API calls (`apiClient`, `qrService`, `submissionService`) and mocks for planned services
- `src/mocks/` sample data
- `src/components/ui/` shared building blocks
- `src/layout/` the page frame and headers
