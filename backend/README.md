# ResolveX Backend

Java microservices behind a Spring Cloud Gateway, with one PostgreSQL database shared by all services (one schema per service). Identity is handled by Asgardeo (WSO2).

## Stack and versions

| Part | Choice |
|---|---|
| Java | 21 (Temurin) |
| Framework | Spring Boot 4.1.x, Maven |
| Database | PostgreSQL 16, Flyway migrations |
| Identity | Asgardeo (sign-in, Google login, tokens) |
| Gateway | Spring Cloud Gateway (matching Spring Cloud release for Spring Boot 4) |
| SLA timers | Ballerina 2201.14.2 with its workflow library, Temporal |
| Later | WebSockets, Spring AI with TypeSafe, SMTP, PayHere sandbox |

Use the same Java and Spring Boot version in every service.

## Layout and ports

```
backend/
  docker-compose.yml        PostgreSQL for local development
  db/init/                  one SQL file per service: its schema and database user
  tenant-service/           registration, tenants, tenant users (port 8081)
  org-service/              branches, employees, hierarchy for the tenant dashboard (port 8082)
  feedback-service/         feedback forms and their versions (port 8083)
  ticket-service/           complaint tickets, who has them and their history (port 8084)
  sla-service/              SLA policies per company (port 8085)
  ai-service/               reads feedback and suggests who gets a complaint (port 8086)
  sla-workflow/             runs the SLA timers of tickets, written in Ballerina (port 8088)
  gateway/                  planned (port 8080)
```

Services use ports 8081 onward. The front ends will call the gateway on 8080.

## Run locally

Start Docker Desktop, then:

```bash
cd backend
docker compose up -d
cd tenant-service
mvn spring-boot:run
```

Check `http://localhost:8081/actuator/health`. It should report `UP`.

Run the tests (the database container must be running):

```bash
mvn verify
```

Stop the database with `docker compose stop`. `docker compose down -v` also deletes the data. Init scripts in `db/init/` run only when the data volume is created, so after adding one run `docker compose down -v` and start again.

## Database rules

- One database, `resolvex`. Each service owns one schema (for example `tenant`) and connects as its own user (`tenant_svc`) that can only use that schema.
- Each service runs its own Flyway migrations inside its own schema. Never edit a migration that has already run; add a new `V<n>__description.sql`.
- No queries or foreign keys across schemas. A service stores another service's id as a plain value and asks that service for details.
- Every tenant-owned table has a `tenant_id` column.
- The local passwords in `docker-compose.yml` and `application.yml` are for development only.
- Settings and secrets can be overridden with a `.env` file. Copy `backend/.env.example` (database container) and `backend/tenant-service/.env.example` (service) to `.env` next to it and edit. `.env` files are git-ignored; only the `.env.example` files are committed. Real secrets such as Asgardeo client secrets go only in `.env` or the environment, never in Git. The service user's password is created in `db/init/01-schemas.sql`, so change it there as well if you change `DB_PASSWORD`.

## Authentication (Asgardeo)

Sign-in, Google login and tokens are handled by Asgardeo (organization `org641gf`, front-end application "Resolve X"). The service is an OAuth2 resource server:

- Every request except `/actuator/health` and `/actuator/info` needs `Authorization: Bearer <access token>`.
- The token is a JWT. Its signature is checked with Asgardeo's published keys, and its issuer, expiry and audience (the front-end application's client id) must be valid. Otherwise the answer is 401 in the shared error shape.
- **The tenant and role are never taken from the token or the request.** The token only proves who the person is (its `sub`). The service looks that user up in `tenant_users` and reads the tenant and role from our own database. Asgardeo's attribute settings (read-only and so on) only affect its screens, so a `tenant_id` claim is ignored on purpose.
- A user with no record yet (for example someone who just signed in with Google) is signed in but not registered, and has no roles. A disabled user, or a user of a pending or suspended tenant, also has no roles.

`GET /api/v1/me` returns the caller: `subject`, `email`, `name`, `registered`, `enabled`, `role` and `tenant` (`id`, `name`, `status`, or `null` when not registered).

### Asgardeo console setup (what must be set for sign-in to work)

Three applications exist in the organization. Their settings matter; sign-in fails in specific ways if one is wrong.

| Application | Type | Used for |
|---|---|---|
| **ResolveX Web** | Standard-Based, OpenID Connect | Our own login page (email and password through app-native authentication) and the Google redirect. The front end uses its client id. |
| **Resolve X** | Single-Page Application | The earlier hosted sign-in page. Still accepted as an audience; no longer used by the front end. |
| **ResolveX Backend** | Machine-to-machine | The service creates and deletes users with it (SCIM). Its secret is only in `.env`. |

Settings on **ResolveX Web**:

- **Protocol tab:** allowed grant type `Code`, public client with PKCE, authorized redirect URLs `http://localhost:5174/auth/callback` and `http://localhost:5174/login`, allowed origin `http://localhost:5174`.
- **Protocol tab, Access Token, token type: JWT.** With `Opaque` (the default for this application type) the service answers 401 with `Malformed token`, because it can only verify signed JWTs.
- **Advanced tab:** "Enable app-native authentication API" on. The Single-Page Application type does not offer this option.
- **Sign-in Method tab:** Username & Password, and Google, in the flow.

Tokens from this application have the header type `at+jwt`, which the validators accept on purpose (see `AsgardeoJwtValidators`). Users created by registration can sign in with their plain email address.

**ResolveX Backend** needs the create and delete user scopes on the SCIM2 Users API. All calls to Asgardeo use HTTP/1.1 with timeouts (`IdentityConfig`), because on some networks HTTP/2 connections to Asgardeo are closed before an answer arrives ("EOF reached while reading").

Settings are in `application.yml` and can be overridden in `.env`: `ASGARDEO_ORG`, `ASGARDEO_SPA_CLIENT_ID`, `ASGARDEO_WEB_CLIENT_ID` (a token is accepted when its audience is one of these two apps), and the machine-to-machine `ASGARDEO_M2M_CLIENT_ID` / `ASGARDEO_M2M_CLIENT_SECRET` (secret, only in `.env`). CORS allows the front ends on `http://localhost:5173` and `http://localhost:5174` (`resolvex.cors.allowed-origins`).

## Tenant registration

`POST /api/v1/tenants/register` is public (no token). Body: `companyName`, `adminName`, `phone`, `email`, `password`, `acceptTerms` (must be `true`). Every rule is checked on the server; the front end only shows the messages it gets back.

| Result | When |
|---|---|
| 201 `{ tenantId, email }` | The tenant (status `PENDING`) and its first admin (`TENANT_ADMIN`) were created |
| 400 `errors` per field | A field is invalid, or Asgardeo refused the password (`errors.password`) |
| 409 `errors.email` | The email is already registered (here or in Asgardeo) |
| 503 | Asgardeo could not be reached or is misconfigured. Nothing is saved |

How it works: the user is created in Asgardeo first (SCIM API, authenticated as the machine application, with the token cached), then the tenant and the local user record are saved in one database transaction. If that save fails, the Asgardeo user is deleted again, so no half-finished registration is left behind. A new tenant stays `PENDING` until it is activated; email verification and activation come in a later step. The password goes only to Asgardeo and is never stored or logged here.

Found with a live call: Asgardeo refuses a plain user name ("User store is read only") and only accepts one with the user store prefix, so the service sends `DEFAULT/<email>` (setting `resolvex.asgardeo.api.user-store-domain`).

The machine application "ResolveX Backend" needs these scopes on the **SCIM2 Users API (`/scim2/Users`)**: `internal_user_mgt_create`, `internal_user_mgt_delete` and `internal_user_mgt_update`. The delete scope undoes a failed registration and removes an employee's account; the **update** scope (new) lets an invited employee choose their password. Authorize it in the Asgardeo console (API Authorization, SCIM2 Users, add the scope to the machine application) before using employee invitations.

**Employee accounts and invitations (tenant-service).** `PUT /api/v1/employee-accounts/{employeeId}` (body `name`, `email`, `role` = `BRANCH_MANAGER` or `STAFF`), `DELETE /api/v1/employee-accounts/{employeeId}` and `POST /api/v1/employee-accounts/{employeeId}/invitation` (send the link again) are for tenant administrators, with one exception: a `BRANCH_MANAGER` may call the `PUT` to create a **new `STAFF`** account (403 for any other role, or when the account already exists, so they can never change, delete or re-invite one). The company always comes from the caller's token. A new account is created at Asgardeo with a long random placeholder password that nobody sees, and an invitation is issued. For now the invitation link is **written to the tenant-service log** (`EMPLOYEE INVITE: ... Set-password link`) instead of being emailed (`LoggingInvitationSender`; replace it with a real sender before going live, and keep that log private because the link lets its holder set the password). The link opens the web app's "Set a new password" page (`/reset-password?token=...`), which calls the public `POST /api/v1/invitations/accept` (`token`, `password`): it sets the password at Asgardeo, confirms the email, and the link cannot be used again. Links expire after 7 days (`resolvex.invitation.ttl`). Table `user_invitations` stores only a hash of each token. Its client id and secret go in `.env` as `ASGARDEO_M2M_CLIENT_ID` and `ASGARDEO_M2M_CLIENT_SECRET`.

## Email verification

After registration the new admin gets an email with a link, and using it activates the tenant (`PENDING` to `ACTIVE`). The link is `<FRONTEND_BASE_URL>/verify-email/confirm?token=<token>`; the web app needs a page at that path that calls the endpoint below with the token from the address bar.

| Endpoint (public) | Result |
|---|---|
| `POST /api/v1/tenants/verify-email` `{ token }` | 200 `{ tenantId, email, status }`. 400 with `errors.token` if the link is unknown, expired or replaced. Using the same link twice is harmless (same 200) |
| `POST /api/v1/tenants/resend-verification` `{ email }` | Always 202, whether or not an email was sent, so it cannot be used to find out who is registered. A new link is sent only for a `PENDING` tenant and only after the cooldown (45 seconds, matching the Resend button) |

Details: the token is 256 random bits, only its SHA-256 hash is stored, a link works for 24 hours, and a resend invalidates the earlier link. A suspended tenant is not reactivated by a link. If the email cannot be sent, registration still succeeds and the user can press Resend.

**Mail modes** (`MAIL_MODE`):
- `log` (default, development only): no email is sent; the link is written to the service log as `DEVELOPMENT MODE ... Verification link: ...`. Never use this in production, because the link activates the tenant.
- `smtp`: sends a real email. Also set `MAIL_FROM` and the standard Spring settings through the environment or `.env`: `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, and (for most providers) `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH=true` and `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true`.

## org-service (branches, employees, hierarchy)

Owns the `org` schema (user `org_svc`, port 8082) and serves the Tenant admin tabs Branches, Employees and Hierarchy. **Built so far: Branches, Hierarchy and Employees.**

**Who may call:** only an onboarded tenant administrator (an active `TENANT_ADMIN` of an active, email-verified tenant). Everyone else gets 403: branch managers, staff, someone who signed in but has no company, and an admin whose tenant is still `PENDING`.

**How it knows the tenant:** it checks the Asgardeo token itself (same rules as tenant-service), then asks tenant-service `GET /api/v1/me` with that token and uses the `tenant.id` and `role` it answers. It never reads the `tenant` schema. The answer is reused for 60 seconds (`resolvex.tenant-service.cache-ttl`), so a role change takes effect within a minute. If tenant-service cannot answer, org-service answers 503 (not 401). Every query is limited to the caller's tenant; another company's branch gives 404.

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/branches?search=&status=&manager=&page=&pageSize=` | A page of branches plus the chip counts. `status`: `All`, `Active`, `Inactive`, `No manager`. `manager`: `any`, `assigned`, `none`, or an employee id. Page numbers start at 1. |
| `GET /api/v1/branches/{id}` | One branch with the detail figures. QR codes, open complaints and SLA breach rate belong to other services, so they are 0 / null for now. |
| `POST /api/v1/branches` | Add. Body: `name`, `address`, `phone`, `email`, optional `status` (`Active` or `Inactive`). 201 with the branch, 400 with `errors` per field, 409 `errors.name` if the name is used (any letter case). |
| `PATCH /api/v1/branches/{id}` | Change any of the same fields (also used to activate or deactivate). |

**Hierarchy** (a company's levels and the designations on them):

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/hierarchy` | `{ levels, unused }`, levels from the top: Tenant Admin (n+2), Branch Manager (n+1), then the ordinary levels n..1. The first time a company asks, it is given the standard restaurant hierarchy (3 levels, 11 designations placed, 7 unused). |
| `PUT /api/v1/hierarchy` | Replaces the whole hierarchy in one transaction. Branch Manager and Tenant Admin in the body are ignored (they are always placed on top). Rules, checked again on the server: Level 1 exists, levels run 1 to n with no gaps, every level has a name and at least one designation, each designation is known to the company and on exactly one level, and Branch Manager is not placed by hand. A failure is 400 with `errors` (`levels`, `level-<n>`, `designation-<name>`) and nothing changes. Whatever is not placed becomes unused. |

`GET /api/v1/hierarchy` also returns `employeeCounts` (designation name to number of employees), and `GET /api/v1/hierarchy/eligible` returns `{ groups, unusedCount }`: the designations that can be given to an employee, by level, highest first.

Tables: `org.hierarchy_levels` and `org.designations` (a designation keeps its id when it moves, which Employees will rely on).

**Employees** (the people at each branch):

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/employees?search=&branchId=&designation=&level=&status=&sort=&direction=&page=&pageSize=` | A page of employees. `branchId`, `designation`, `level`, `status` default to `All`. `sort`: `name`, `level`, `lastActive` (with `direction`); without a sort the newest come first. Returns `items`, `total`, `pageCount`, `counts` (follow the branch only, like the chips) and `needsDesignation` (people whose designation is no longer in the hierarchy; flagged, never changed). |
| `GET /api/v1/employees/{id}` and `/profile` | One employee, and the profile drawer (complaints and SLA figure come from the ticket service later, so they are empty for now). |
| `POST /api/v1/employees` | Add. Body: `name`, `email`, `designation` (a name from the hierarchy), `branchId`, optional `status`, or `branchManager: true` instead of a designation. 400 `errors` per field, 409 `errors.email` (taken, any letter case), 409 `errors.branchManager` (the branch already has one). |
| `PATCH /api/v1/employees/{id}` | Change any of `name`, `email`, `designation`, `branchId`, `status`. `designation: "Branch Manager"` makes them manager of the branch; if it has one, send `replaceManager: true` and `previousManagerDesignation` (what the replaced manager becomes). Editing a manager without a designation keeps them manager. Giving a manager an ordinary designation steps them down and leaves the branch Unassigned. |
| `DELETE /api/v1/employees/{id}` | Remove (the row is kept, marked removed, so history stays; the email can be used again). A removed manager leaves the branch Unassigned. |
| `GET /api/v1/branch-options` | Branches with their manager's name, for the Branch dropdown. |

A person's **level is never stored**: it follows their designation (Branch Manager is level n+1), so it changes when the hierarchy changes. One Branch Manager per branch and one email per company are also enforced by the database. The Branches API now returns real `staffCount` and the manager's employee record.

**Sign-in accounts for employees.** Adding, editing or removing an employee also asks tenant-service (which owns Asgardeo and the users table) to create, update or delete their account, passing on the administrator's own token (`EmployeeAccountClient`). If tenant-service refuses or is down, the employee is not added, changed or removed, so the two never disagree. A Branch Manager gets the `BRANCH_MANAGER` role, everyone else `STAFF`; a changed email is a new sign-in and is invited again. Employees added before this existed get their account the next time their name, email or manager status changes. Not done: switching the account off when an employee is set to Inactive, and last-active tracking. The Branch Manager area (`/branch`) keeps its sample data.

Run it (after `docker compose up -d`, and with tenant-service running):

```bash
cd backend/org-service
mvn spring-boot:run
```

The database schema comes from `db/init/02-org.sql`. On a data volume that already exists, apply it once by hand: `docker exec -i resolvex-postgres psql -U resolvex -d resolvex < db/init/02-org.sql`. Settings and `.env` work as for tenant-service (`org-service/.env.example`).

**Branch manager lookup.** `GET /api/v1/my-branch` and the paths under it are all a `BRANCH_MANAGER` may call here (everything else stays Tenant Admin only). It answers `{ id, name, status }` for the branch the caller manages, found from their sign-in email among the company's employees marked Branch Manager and not removed; 404 when there is none. Other services (feedback-service for QR codes) use it to learn the caller's branch.

**Branch manager employees.** For a `BRANCH_MANAGER` only. The branch always comes from who is signed in, never from the request.

| Endpoint | What it does |
|---|---|
| `GET /api/v1/my-branch/employees` | The branch's employees, without the Branch Manager's own record. Query: `search`, `designation`, `level`, `status`, `sort`, `direction`, `page`, `pageSize`. A `branchId` is ignored. |
| `GET /api/v1/my-branch/employees/{id}/profile` | One employee's profile; 404 for someone at another branch. |
| `GET /api/v1/my-branch/designations` | The designations that can be given, grouped by level. |
| `POST /api/v1/my-branch/employees` | Body `name`, `email`, `designation`, `status`. Adds a staff member to the manager's own branch and invites them. A Branch Manager cannot be added; a `branchId` or `branchManager` sent is ignored; an email already used in the company gives 409. |

### Internal API for triage and assignment (org-service)

`GET /internal/v1/tenants/{tenantId}/branches/{branchId}/routing-hierarchy` tells our own services who a complaint of one branch can go to. It takes no user token. It needs the header `X-Internal-Key`, equal to `INTERNAL_API_KEY` in `backend/org-service/.env`; while that is not set, every `/internal` call is refused. The key opens nothing outside `/internal`.

```json
{
  "levels": [
    { "level": 1, "designations": ["Waiter / Waitress"] },
    { "level": 2, "designations": ["Head Waiter"] },
    { "level": 4, "designations": ["Branch Manager"] }
  ],
  "branchManagerFilled": true
}
```

- Only designations held by an active employee of that branch are listed, lowest level first. A level nobody fills is left out, so level numbers can have gaps.
- The Branch Manager level is always listed; `branchManagerFilled` says whether someone holds it.
- The Tenant Admin is never listed, and no names or contact details are returned.
- A branch that does not belong to that company is `404`.

`GET /internal/v1/tenants/{tenantId}/branches/{branchId}/available-employees?designation=Head Waiter` lists who can be given a complaint now, with the same key:

```json
{ "employees": [{ "id": "8b0e...", "name": "Nimal Perera" }] }
```

- Only active employees of that branch who hold the designation. `Branch Manager` gives the branch's manager.
- Someone on a break the Branch Manager has approved is left out. A break still waiting for approval does not count.
- The list is empty when nobody is available or the company has no such designation. No contact details are returned.

## feedback-service (feedback forms)

Owns the `feedback` schema (user `feedback_svc`, port 8083) and serves the Tenant admin tab Feedback forms and its form builder. Who may call and how it knows the tenant work exactly as in org-service (token check, then tenant-service `GET /api/v1/me`). Another company's form gives 404.

**Versions.** A form (`feedback.forms`, Active or Inactive) has numbered versions (`feedback.form_versions`): at most one **Draft** (being edited) and one **Published** (live) at a time, which the database enforces. Publishing turns the draft into the live version and **retires** the previous one. A published version never changes, so a response always points at exactly the questions the customer saw. The questions are stored as JSON on the version.

**Two levels of checks** (`QuestionRules`). Autosave accepts unfinished work (empty question text, a dropdown without options) but checks the structure: a name of at most 120 characters, at most 50 questions with unique ids and known types, at most 20 options. Publish also requires at least one question that is not a section break, text on every question, and at least 2 distinct, non-empty options on Multiple choice, Dropdown and Choice tiles. A failure is 400 with `errors` keyed `name`, `questions` or `questions[<index>].<field>`.

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/forms?status=&search=&sort=&direction=` | The list. `status`: `All`, `Published`, `Draft`, `Inactive`. `sort`: `name`, `status`, `responses`, `completion`, `updated` (without one the newest come first). A live form with a newer draft is two rows (`v4` and `v5 draft`); `formId` opens the builder. `scope`, `responses`, `completion` stay null until QR codes and submissions exist. Returns `items`, `total`, `counts`. |
| `POST /api/v1/forms` | New form with Draft v1. Body optional: `name` (default "Untitled form"), `questions`. 201. |
| `GET /api/v1/forms/{id}` | The form for the builder: `status`, `active`, `draft`, `live`. |
| `GET /api/v1/forms/{id}/versions` | Version history, newest first: draft, live and retired versions with their questions. |
| `PUT /api/v1/forms/{id}/draft` | Autosave: the whole draft, `{ name, questions }`. If only a live version exists, this opens the next draft (v5 after v4). |
| `POST /api/v1/forms/{id}/publish` | The draft goes live and the old live version is retired. 400 with `errors` when not ready, 409 when there is no draft, 409 when two tabs saved or published at the same moment. |
| `PUT /api/v1/forms/{id}/status` | `{ "active": false }` deactivates (the form shows as Inactive and customers can no longer open it), `{ "active": true }` activates again. |
| `GET /public/v1/forms/{id}` | **No sign-in.** What a customer's form page reads: the live version only (`id`, `versionId`, `version`, `name`, `questions`), nothing about the tenant or drafts. A form that is inactive, never published or unknown gives the same 404 "This form is not available". |

Run it (after `docker compose up -d`, and with tenant-service running):

```bash
cd backend/feedback-service
mvn spring-boot:run
```

Java 21 is required. The schema user comes from `db/init/03-feedback.sql` (apply it by hand on an existing data volume, as for org-service); the tables are created by Flyway (`src/main/resources/db/migration`). Settings and `.env` work as for tenant-service (`feedback-service/.env.example`).

### QR codes (feedback-service)

A QR code opens one feedback form for one branch. **A Branch Manager generates it** for the branch they run; the **Tenant Admin** sees every code of the company and can preview, download, enable or disable them (the Tenant Admin does not generate). A code is never deleted: disabling keeps its scans and complaints.

**Who may call.** `POST /api/v1/qr-codes` needs `BRANCH_MANAGER`. The other `/api/v1/qr-codes` endpoints accept `TENANT_ADMIN` and `BRANCH_MANAGER`; a Branch Manager only ever sees and changes the codes of their own branch (another branch's code answers 404). `STAFF` and everyone else get 403. The rest of `/api/v1/**` stays Tenant Admin only.

**Which branch.** It is never sent by the web app. feedback-service asks org-service `GET /api/v1/my-branch` with the caller's own token. org-service finds the Branch Manager's employee record by their sign-in email within their company (a Branch Manager role also needs a matching, not removed, employee marked Branch Manager) and answers `{ id, name, status }`. No manager record gives 403 here; org-service down gives 503.

| Endpoint | Purpose |
|---|---|
| `POST /api/v1/qr-codes` | Branch Manager only. Body `{ name, formId }`. The form must belong to the company, be active and have a live version, else 400 `errors.formId`. A name is unique inside a branch (409 `errors.name`). 201 with the code and its picture. |
| `GET /api/v1/qr-codes?search=&branchId=&formId=&status=&page=&pageSize=` | The list (`status`: `All`, `Enabled`, `Disabled`; default page size 8). Returns `items`, `total`, `pageCount` and `counts` (`all`, `enabled`, `disabled`) for everything the caller may see. |
| `GET /api/v1/qr-codes/filters` | The branches and forms that have codes the caller can see, for the filter lists. |
| `GET /api/v1/qr-codes/form-options` | The forms a code can be generated for. |
| `GET /api/v1/qr-codes/{id}` | One code with `scanUrl` and `svg` (the picture drawn by the server, numbers only). |
| `PUT /api/v1/qr-codes/{id}/status` | `{ "enabled": false }` disables, `{ "enabled": true }` enables. |
| `GET /api/v1/qr-codes/{id}/image?format=png\|svg&size=768` | The picture to print or save, as a download. |
| `GET /public/v1/qr/{code}` | **No sign-in.** What a customer's phone reads after scanning: the branch name and the live form (`formId`, `versionId`, `version`, `name`, `questions`), nothing about the company or who generated the code. A code that is unknown, disabled or tied to an inactive or unpublished form all give the same 404 "This QR code is not available". Each success is counted as a scan. |

A readable id such as `QR-COL-0001` is made from the first three letters of the branch name and counts up per company. A code holds the address `<CUSTOMER_WEB_BASE_URL>/f/<public code>`; the public code is 128 random bits, so another code's link cannot be guessed. Settings in `application.yml` (override in `.env`): `ORG_SERVICE_URL` (default `http://localhost:8082`) and `CUSTOMER_WEB_BASE_URL` (default `http://localhost:5175`).

**Data isolation.** Tables `qr_codes` and `qr_scans` (migration `V2__create_qr_codes.sql`) have `tenant_id` on every row and every query filters by it; the tenant comes only from the verified caller. The database itself also refuses a QR code that points at another company's form (the foreign key to `forms` includes `tenant_id`). The branch belongs to org-service, so `branch_id` is a plain value with no foreign key and no cross-schema query; `branch_name` is a copy taken when the code is generated.

### Customer submissions (feedback-service)

A customer who scanned a QR code sends the filled form without signing in. The long random code in the link is the permission; the company and branch always come from that code, never from the request.

| Endpoint | Purpose |
|---|---|
| `POST /public/v1/qr/{code}/submissions` | **No sign-in.** `multipart/form-data` with the header `Idempotency-Key` (8 to 100 letters, digits or `- _ . :`, a new random one per form) and these parts: `payload` (JSON, below) and one `file:<questionId>` part per photo. 201 `{ "trackingId": "RX-XXXXXXXX" }`, or `{}` when the feedback is praise (see Triage below). |

`payload` is `{ versionId, answers: [{ questionId, type, value }], website, fillMillis, captchaToken }`. `versionId` must be the live version of the form (a retired one gives 409 "This form was updated"). Values: a number 1 to 5 for a rating, text (up to 1000 characters) for text, choice and dropdown, a list of option texts for tiles, `{ name, contact }` for contact details. Optional questions may be left out. A photo question needs its `file:<questionId>` part (its answer entry is optional and its value ignored).

**Tracking ID.** `RX-` and 8 characters from a set without look-alikes (no 0, O, 1, I). It is random (about 40 bits) and unique in the database. It is the only identifier of a submission for its customer. Every submission has one; the customer is shown it unless the feedback is praise.

**Retries.** The same `Idempotency-Key` on the same QR code returns the tracking ID of the submission already made, so a double tap or a bad connection never saves twice. Errors are `{ status, message, errors }`, with `errors` keyed by question id (or `answers`, `versionId`, `idempotencyKey`, `form`, `captcha`, `file:<questionId>`).

**Photos** (private S3 bucket; settings `S3_BUCKET`, `AWS_REGION`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` in `.env`, an IAM user that may only put and get objects, never the root account). Each photo is checked and cleaned before anything is stored:
- the type comes from the file's own first bytes, never from its name or the type the browser claims; only JPEG and PNG are accepted (no PDF, GIF or WebP);
- up to 10 MB a file and 25 MB a request (413 above that), and a size in pixels the server can handle;
- GPS location, camera data, comments, thumbnails and anything after the end of the picture are removed without re-compressing it. Only the rotation of a JPEG is kept, so portrait photos stay upright;
- a truncated or corrupted file is refused;
- stored as `tenants/<tenantId>/submissions/<submissionId>/<fileId>.<jpg|png>`; the customer's file name is never kept. If the submission cannot be saved, the stored photos are removed again. Without `S3_BUCKET`, a photo upload answers 503.

**Protection against bots and floods** (all in `application.yml`, off or tuned by setting):

| Check | Default | What the customer sees |
|---|---|---|
| Rate limit per address (`resolvex.rate-limit`, applies to everything under `/public/v1`) | 20 submissions per 10 minutes, 120 form openings per minute | 429 with a `Retry-After` header and "Too many requests. Please try again in N minutes." |
| Rate limit per QR code, from anyone | 100 submissions per 10 minutes | the same 429 |
| Hidden field (`website`) filled in | always | looks like a success (a made-up tracking ID), nothing is saved |
| Sent too fast (`resolvex.spam.min-fill-time`, from `fillMillis`) | 2 seconds | 400 `errors.form` |
| Same answers again from the same address to the same QR code (`resolvex.spam.duplicate-window`) | 10 minutes | the first tracking ID, no second row |
| Cloudflare Turnstile (`captchaToken`, secret `TURNSTILE_SECRET_KEY`) | on when a secret is set | 400 `errors.captcha`; 503 when Cloudflare cannot be reached |

Notes: the limits and the duplicate memory are kept in the memory of one running service, so with several instances each counts separately (move them to the gateway or a shared store then). The customer's address is the one the web server reports; behind a gateway set `server.forward-headers-strategy=native` so it is not the gateway's address. The Turnstile token works once, so it is checked only after the answers and photos have passed, and the customer app must ask for a new token after any error. Without `TURNSTILE_SECRET_KEY` no CAPTCHA is checked (development only, a warning is logged). No cookies are used, and none of these checks uses AI.

**Data.** Tables `submissions`, `submission_answers` and `submission_files` (migration `V3__create_submissions.sql`) have `tenant_id` on every row, and the database refuses a row that mixes companies (composite foreign keys). An answer is stored as JSON; a photo answer holds `{ "fileId": ... }` pointing at its row in `submission_files`. `branch_id` is a plain value, as for QR codes.

### Triage (feedback-service)

Every saved submission is classified as praise or a complaint, and a complaint is given to a role in that branch.

1. The submission is saved together with a `PENDING` row in `submission_triage`, in one transaction.
2. feedback-service asks org-service for the branch's routing hierarchy, then ai-service what the feedback is.
3. The row becomes `DONE`. A complaint also gets a row in `submission_assignments` (designation, level, the accused designation, whether that level is unfilled, and the time).
4. ticket-service is asked to make the ticket of a complaint (`POST /internal/v1/tenants/{tenantId}/tickets`), with the same tracking code. It gives the ticket to an employee. A complaint without a ticket is tried again in the same way as a submission that is not classified, so a complaint from before ticket-service existed gets one too.
5. A customer whose feedback is praise gets a thank you and no tracking ID. Everyone else gets the tracking ID, including while the submission is still `PENDING`.

This happens during the submit request, so the customer may wait a few seconds. A failure never loses the feedback: the row stays `PENDING` and a job inside feedback-service (every `resolvex.triage.retry-every`, 30 s) tries again after 1, 2, 4... minutes, at most an hour apart, without giving up. With several instances this job would need a lock.

| What the customer sent | Result |
|---|---|
| A written comment | ai-service decides |
| Only star ratings, any of them 3 or lower | complaint, Branch Manager, needs review; no model asked |
| Only star ratings, all 4 or 5 | praise; no model asked |
| No comment, a low rating and some options picked | a complaint; ai-service chooses the role |
| Only a photo or contact details | complaint, Branch Manager, needs review; no model asked |

What is sent to ai-service: each question with its answer, and the designation names. Contact details and photos are never sent. Anything the customer types in a comment is sent as typed.

Set in `backend/feedback-service/.env`:

| Variable | What it is |
|---|---|
| `AI_SERVICE_URL` | where ai-service runs (default `http://localhost:8086`) |
| `TICKET_SERVICE_URL` | where ticket-service runs (default `http://localhost:8084`) |
| `INTERNAL_API_KEY` | the same long random value as in org-service, ai-service and ticket-service. While it is empty, submissions stay `PENDING` |

To run the whole flow, start tenant-service, org-service (8082), ai-service (8086), ticket-service (8084) with the services it needs, and feedback-service (8083), then the customer app.

Not built yet: tracking lookup by tracking ID (the customer app's tracking screens show sample data).

## ticket-service (tickets for staff)

Owns the `ticket` schema (user `ticket_svc`, port 8084). It turns a complaint into a ticket, gives it to an employee and lets that employee work on it from the mobile app. A ticket has one identifier: the tracking code the customer already has (`RX-...`).

### Staff API (ticket-service)

Only active `STAFF` users may call it. The company comes from tenant-service (`GET /api/v1/me`) and the employee from org-service (`GET /api/v1/my-profile`), both asked with the caller's own token. A ticket that was never theirs is a 404.

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/my-tickets` | `{ "tickets": [...] }`: every ticket they have now, then the last 50 they had. `status` is `ASSIGNED`, `CLAIMED`, `IN_PROGRESS`, `ESCALATED` (it moved on to someone else) or `RESOLVED`. |
| `GET /api/v1/my-tickets/{trackingCode}` | One ticket with the full text, its history (newest first) and who it was escalated to. After an escalation the earlier employee no longer sees what is added. |
| `POST .../{trackingCode}/claim` | Takes the ticket. No body. |
| `POST .../{trackingCode}/progress` | `{ "status": "CLAIMED" or "IN_PROGRESS", "note" }`. A new status, a note (up to 250 characters) or both. |
| `POST .../{trackingCode}/escalate` | `{ "reason", "note" }`, both required, the note up to 500 characters. For a ticket they cannot resolve: it goes to the next level, by the same rules as after a passed deadline. |
| `POST .../{trackingCode}/resolve` | `{ "note" }`, required, up to 500 characters. |

Every ticket has `claimDueAt`, `resolveDueAt` and `warnAtPercent` for the countdown. They are null for a moment when sla-service was down while the ticket was given.

The `POST` calls answer the ticket as it stands afterwards. 409 means the change is not possible: the ticket is not claimed yet, already resolved or escalated, or nobody at a higher level can take it over. Claiming, resolving or escalating twice counts once.

### Internal API (ticket-service)

`POST /internal/v1/tenants/{tenantId}/tickets` creates the ticket of a classified complaint. It needs the header `X-Internal-Key`, equal to `INTERNAL_API_KEY` in `backend/ticket-service/.env`; while that is not set, every `/internal` call is refused.

```json
{
  "trackingCode": "RX-7K4M9Q2X", "branchId": "...", "branchName": "Kalutara", "servicePoint": "Table 7",
  "description": "Your feedback: The soup was cold", "priority": "HIGH", "designation": "Head Waiter", "level": 2,
  "accusedDesignation": "Waiter / Waitress", "againstBranchManager": false, "needsReview": false,
  "confidence": 0.8, "submittedAt": "2027-01-01T09:59:00Z"
}
```

`servicePoint`, `accusedDesignation` and `confidence` may be left out. The answer is 201 for a new ticket and 200 when the complaint already has one, so it is safe to send again. Never send the customer's contact details.

`POST /internal/v1/tenants/{tenantId}/tickets/{trackingCode}/deadline-passed` with `{ "assignmentId", "missed": "CLAIM" or "RESOLVE" }` escalates a ticket whose deadline passed. It answers `{ "outcome", "assignmentId" }`, where `assignmentId` is who has the ticket now:

| Outcome | Meaning |
|---|---|
| `ESCALATED` | Someone at a higher level has it, and it has to be claimed again. |
| `NOT_NEEDED` | It was claimed, resolved or escalated in the meantime. Nothing changed, so the call is safe to send again. |
| `NOBODY_AVAILABLE` | There are levels above, but nobody there is available. It stays with the same person; try again later. |
| `AT_THE_TOP` | There is no level above. It stays with the same person, overdue. |

### Who gets a ticket

1. The available employees of the chosen designation in that branch. Someone on an approved break is not available.
2. Of those, the one with the fewest open tickets. When several have equally few, one is picked at random, but not the person who got the previous ticket.
3. When the whole designation is away, or a deadline passed, the nearest level above with someone available. When that level has several designations, ai-service chooses the most relevant one; if it cannot, anyone available on that level may get it. It never goes down a level.
4. When nobody is available, or org-service does not answer, the ticket waits and is tried again about every minute.

A complaint about the Branch Manager has the designation `Tenant Admin` and is never given to an employee.

### Deadlines and the SLA workflow

When an employee gets a ticket, its two deadlines are set from the company's policy for that priority (sla-service). Both count from that moment, and the next person gets new ones after an escalation. A later change of the policy does not move them. If sla-service is down the ticket is still given, and its deadlines are set as soon as it answers.

The [SLA workflow](#sla-workflow-sla-timers) runs the timers. It is told with `POST <SLA_WORKFLOW_URL>/internal/v1/tenants/{tenantId}/tickets/{trackingCode}/sla-events` and the same key:

```json
{ "kind": "ASSIGNED", "assignmentId": "...", "claimDueAt": "2027-01-01T10:15:00Z", "resolveDueAt": "2027-01-01T10:45:00Z" }
```

`kind` is `ASSIGNED` (start the timers), `CLAIMED` or `ENDED` (resolved or escalated). The events are saved in `sla_events` together with the change and removed once the workflow has answered 2xx. The events of one ticket arrive in order; one can arrive twice.

```bash
cd backend/ticket-service
mvn spring-boot:run
```

It needs tenant-service (8081), org-service (8082), sla-service (8085) and ai-service (8086), and the same `INTERNAL_API_KEY` as the last three. The schema user comes from `db/init/05-ticket.sql` (apply it by hand on an existing data volume, as for org-service); the tables are created by Flyway. Settings and `.env` work as for tenant-service (`ticket-service/.env.example`).

## sla-service (SLA policies)

Owns the `sla` schema (user `sla_svc`, port 8085) and serves the Tenant admin tab SLA policies. Who may call and how it knows the tenant work exactly as in org-service (token check, then tenant-service `GET /api/v1/me`); only a Tenant Admin is allowed. It holds the policies only: the timers run in sla-workflow, and ticket-service escalates.

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/sla-policies` | The company's targets, `{ "policies": [{ "priority", "acknowledgeMinutes", "resolveMinutes", "warnAtPercent" }] }`, most urgent first. |
| `PUT /api/v1/sla-policies` | Saves all four priorities, in the same shape. Times are whole minutes from 1 to 43200 (30 days), resolve longer than acknowledge, warn-at 50 to 95. 400 with `errors` keyed like `High.resolveMinutes`, and nothing is saved. A changed row records who changed it and when. |
| `GET /internal/v1/tenants/{tenantId}/sla-policies` | The same targets for our own services, read-only. No user token: it needs the header `X-Internal-Key`, equal to `INTERNAL_API_KEY` in `backend/sla-service/.env`. While that is not set, every `/internal` call is refused. |

**Defaults.** The first read saves these for the company; they stay until the Tenant Admin changes them.

| Priority | Acknowledge | Resolve | Warn at |
|---|---|---|---|
| Critical | 5 min | 30 min | 60% |
| High | 15 min | 45 min | 80% |
| Medium | 30 min | 2 h | 80% |
| Normal | 1 h | 8 h | 90% |

```bash
cd backend/sla-service
mvn spring-boot:run
```

The schema user comes from `db/init/04-sla.sql` (apply it by hand on an existing data volume, as for org-service); the table is created by Flyway. Settings and `.env` work as for tenant-service (`sla-service/.env.example`).

## sla-workflow (SLA timers)

Waits for the claim and resolve deadlines of every ticket (port 8088) and asks ticket-service to escalate when one passes. It is written in Ballerina and has no database: Temporal keeps the timers, so they go on after a restart. There is one workflow per ticket, and its id is the tracking code.

| Event from ticket-service | What happens |
|---|---|
| `ASSIGNED` | Both timers start. |
| `CLAIMED` | The claim timer stops. |
| `ENDED` | Both timers stop. After an escalation the next employee gets new ones. |

When a deadline passes, it calls `deadline-passed` of ticket-service (see the outcomes there). After `NOBODY_AVAILABLE`, or when ticket-service cannot answer, it tries again after 1, 2, 4 and 8 minutes and then every 15. After `AT_THE_TOP` it stops.

The events arrive at `POST /internal/v1/tenants/{tenantId}/tickets/{trackingCode}/sla-events`, described under ticket-service. The answer is 202 once Temporal has the event, 400 for an event that is not valid, 401 without the right `X-Internal-Key` and 503 when Temporal cannot be reached. ticket-service sends an event again until it gets the 202.

### Run it locally

1. Install [Ballerina](https://ballerina.io/downloads/) 2201.14.2 and the [Temporal CLI](https://docs.temporal.io/cli). Ballerina brings its own Java.
2. Copy `backend/sla-workflow/Config.toml.example` to `Config.toml` next to it and set `internalApiKey` to the `INTERNAL_API_KEY` of ticket-service. `Config.toml` is git-ignored.
3. Start Temporal first. Without it the service stops at once. `--db-filename` keeps the timers in a file; leave it out and they are lost when Temporal stops.

```bash
cd backend/sla-workflow
temporal server start-dev --db-filename temporal.db
```

4. Start the service in a second terminal:

```bash
cd backend/sla-workflow
bal run
```

Check `http://localhost:8088/actuator/health`. The tickets that are being timed are listed at `http://localhost:8233`.

`bal test` runs the tests. They need neither Temporal nor ticket-service.

Keep the workflow library at 1.1.0 or later (`Ballerina.toml`): with an older one a workflow gets the first event again instead of the next one, and hangs. Commit `Dependencies.toml` when it changes.

## ai-service (AI triage)

Decides whether a feedback is praise or a complaint and, for a complaint, who gets it and how urgent it is. It uses Jev, TypeSafe AI's decision model, through Spring AI 2.1. It has no database and stores nothing. feedback-service calls it for each submission.

Copy `backend/ai-service/.env.example` to `.env` next to it and set:

| Variable | What it is |
|---|---|
| `TYPESAFE_API_KEY` | API key from TypeSafe AI. Never commit it |
| `INTERNAL_API_KEY` | A long random value, shared with the services that call this one |

The service does not start without `INTERNAL_API_KEY`.

```bash
cd backend/ai-service
./mvnw spring-boot:run
```

Every request except `/actuator/health` needs the header `X-Internal-Key`.

`POST /internal/v1/triage`

```json
{
  "text": "The waiter was very rude to us.",
  "levels": [
    { "level": 1, "designations": ["Waiter / Waitress"] },
    { "level": 2, "designations": ["Head Waiter"] }
  ]
}
```

`levels` is the company's own hierarchy, lowest level first. Do not include the Tenant Admin. The Branch Manager level is added above the others if it is missing. Send no names, contact details or photos.

```json
{
  "sentiment": "COMPLAINT",
  "assignedDesignation": "Head Waiter",
  "assignedLevel": 2,
  "accusedDesignation": "Waiter / Waitress",
  "againstBranchManager": false,
  "priority": "HIGH",
  "confidence": 0.64,
  "needsReview": false
}
```

Answers: `400` for a bad request, `401` without the key, `503` when the feedback cannot be classified right now (try again later).

The model only suggests. These rules decide, in this order:

1. Praise with confidence of 0.5 or more: nobody is assigned.
2. Praise below 0.5 is treated as a complaint.
3. A complaint about the Branch Manager goes to the Tenant Admin, and nothing else does.
4. Below 0.5, the Branch Manager gets it, marked `needsReview`.
5. A complaint about a member of staff goes to the level above them.
6. Otherwise it goes to the designation that can deal with it.

When the person complained about has a role the branch does not have, no listed role is recorded as accused.

Priority is `CRITICAL`, `HIGH`, `MEDIUM` or `NORMAL`, the same names sla-service uses.

`POST /internal/v1/escalation` chooses the role a complaint moves up to when it was not dealt with in time. It needs the same key.

```json
{
  "text": "The table was dirty.",
  "fromDesignation": "Cleaner / Housekeeper",
  "fromLevel": 1,
  "levels": [
    { "level": 1, "designations": ["Cleaner / Housekeeper"] },
    { "level": 2, "designations": ["Head Waiter", "Cleaning Supervisor"] },
    { "level": 4, "designations": ["Branch Manager"] }
  ]
}
```

```json
{ "designation": "Cleaning Supervisor", "level": 2, "confidence": 0.8 }
```

- `levels` is the branch's routing hierarchy from org-service. The complaint goes to the next level listed, one level at a time.
- The model is asked only when that level has several designations. Even an unsure answer never skips a level.
- At the top `designation` and `level` are `null`. The Tenant Admin is never chosen.
- Answers `400`, `401` and `503` as above.

`./mvnw test` never calls Jev. To try made-up sample sentences against the real service with your key:

```bash
RUN_JEV_SAMPLES=true ./mvnw test -Dtest=JevSamplesLiveTests
```

## Conventions

- **API:** `/api/v1/...`, JSON.
- **Errors:** every service returns the same shape, `{ "status", "message", "errors" }`, where `errors` maps field names to messages. Status codes: 400 validation, 401 not signed in, 403 not allowed, 404 not found, 409 conflict (for example a duplicate), 429 too many requests.
- **Validation:** done on the server, never trusted from the front end. Format rules in request objects, business rules in services, constraints in the database.
- **Tenant:** taken from the verified token (`tenant_id` claim), never from the request body or URL.
- **Roles:** `SUPER_ADMIN`, `TENANT_ADMIN`, `BRANCH_MANAGER`, `STAFF`.
- **Logging:** never log passwords, tokens or other secrets.
- **Packages:** `com.resolvex.<service>`, with `controller`, `service`, `repository`, request/response objects and `common`.

## Password reset, plans and payments (tenant-service)

- `POST /api/v1/password-resets` `{email}` always answers 202. `POST /api/v1/password-resets/confirm` `{token, password}` uses the one-time link (valid 1 hour).
- `GET /api/v1/subscription`, `POST /api/v1/subscription/trial` `{planId, outlets}` and `POST /api/v1/subscription/checkout` `{planId, outlets, address, city}` are for `TENANT_ADMIN`. The 14-day trial is run by ResolveX and needs no card (PayHere's sandbox cannot delay a first charge). Checkout returns the signed fields for PayHere's monthly (recurring) payment.
- `POST /public/v1/payhere/notify` is called by PayHere. Only a correctly signed notification makes a subscription `ACTIVE`.

To test payments, put `PAYHERE_MERCHANT_ID` and `PAYHERE_MERCHANT_SECRET` (sandbox) in `tenant-service/.env`, open a tunnel to port 8081 and set `PAYHERE_NOTIFY_URL=https://<tunnel>/public/v1/payhere/notify`. Without a tunnel the payment goes through but is never confirmed. A company is blocked (HTTP 402 from tenant-service, and a subscribe screen in the web app) when its trial has ended, its subscription is cancelled, or a payment has been failing for 7 days. `GET /api/v1/subscription/access` tells any member where they stand. Administrators are emailed 3 days before a trial ends. The org, feedback and SLA services do not check the subscription yet.

Emails (verification, invitation, password reset) are only written to the log unless `MAIL_MODE=smtp` and the `SPRING_MAIL_*` settings are set.

`GET /api/v1/subscription/payments` lists a company's PayHere payments, and `POST /api/v1/subscription/cancel` stops future charges (the paid month stays usable). Cancelling needs a PayHere API key: create one under Settings > API Keys with "Automated Charging API" and set `PAYHERE_APP_ID` and `PAYHERE_APP_SECRET` in `tenant-service/.env`. When a company subscribes again, the subscription it replaces is cancelled automatically.

## First super admin (tenant-service)

There is no public way to become a super admin. To create the first one, add these to `tenant-service/.env`, start the service once, then **delete `SUPERADMIN_PASSWORD`**:

```
SUPERADMIN_EMAIL=an email that is not used by any company account
SUPERADMIN_PASSWORD=a password you choose
SUPERADMIN_NAME=Platform Admin
```

The login is created in Asgardeo and the account belongs to a special "ResolveX Platform" company (`tenants.platform = true`), which is not a customer. Nothing happens once a super admin exists.

