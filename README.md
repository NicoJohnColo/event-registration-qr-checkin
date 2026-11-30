# EventRegister — Cebu Event Registration & QR Check-in

EventRegister is a mobile-friendly web app for Cebu events (**Asia/Manila · UTC+8**). Attendees can browse upcoming events, reserve a free seat (or join a waitlist when an event is full), get a signed QR boarding pass on screen and by email, and look up or cancel their ticket anytime. Event staff can sign in from a phone or laptop to scan QR codes at the door, manage events, promote waitlisted guests, export CSV rosters, and track activity in an audit log.

---

## Quick Links

- **Level Reached:** **Level 3 · Advanced** (All Level 1, Level 2, and all 6 Level 3 items completed)
- **Live App (HTTPS):** [https://event-registration-qr-checkin.onrender.com](https://event-registration-qr-checkin.onrender.com)
- **Backend Health Check:** [https://eventregister-cebu-api.onrender.com/api/health](https://eventregister-cebu-api.onrender.com/api/health)
- **Demo Video Walkthrough:** [Watch Demo Video on Google Drive](https://drive.google.com/file/d/14x25ZTbarMi-DhkukDmiBo9hg7eeSF0C/view?usp=sharing)
- **Database Schema:** [`docs/schema.sql`](docs/schema.sql)

> **Note for Reviewers:** The backend runs on Render's free tier and goes to sleep after ~15 minutes of inactivity. Please open [`/api/health`](https://eventregister-cebu-api.onrender.com/api/health) first and wait ~50–120 seconds for it to wake up before testing the live site.

---

## Demo Staff Logins (`/staff/login`)

| Role | Username | Password | What They Can Access |
|---|---|---|---|
| **Organizer** | `organizer` | `Demo@Cebu2026` | Full access: Dashboard & CSV export, Create/Edit/Close/Delete Events, Door Check-In + Undo, Attendee Roster + Waitlist Promotion/Cancel, Audit Logs |
| **Door Staff** | `doorstaff` | `Door@Cebu2026` | Door Check-In + Undo (`/staff/check-in`) and Attendee Roster (`/staff/attendees`). Blocked (`403`) from managing events, dashboard, promotions, or audit logs |

---

## Tech Stack

- **Backend:** Java 21, Spring Boot 4.2.0, Spring Security (JWT + BCrypt), Spring Data JPA / Hibernate (`ddl-auto: validate`), Bean Validation, Spring Mail (`@Async`), ZXing QR PNG generation
- **Database:** PostgreSQL 17 (Supabase) using [`docs/schema.sql`](docs/schema.sql)
- **Frontend:** React 19, TypeScript 5, Vite 6, Tailwind CSS v4, React Router 7, TanStack Query, React Hook Form + Zod, `qrcode.react`, `html5-qrcode` (camera scanner)
- **Deployment:** Render (Docker Web Service for backend + Static Site for frontend over HTTPS)

---

## Local Setup & Run Instructions

### Prerequisites
- **Java 21+**
- **Node.js 20+** and `npm`
- **PostgreSQL 15+** (or a Supabase PostgreSQL database)

### 1. Set Up Environment Variables
Copy `.env.example` to `.env` in the project root and add your PostgreSQL credentials, JWT secret, and optional sandbox SMTP settings:

```powershell
Copy-Item .env.example .env
```

Main variables in `.env`:
- `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` — PostgreSQL connection
- `JWT_SECRET`, `QR_HMAC_SECRET` — Secret keys (at least 32 characters)
- `CORS_ALLOWED_ORIGIN`, `APP_PUBLIC_BASE_URL` — Frontend URL (`http://localhost:5173` locally)
- `VITE_API_URL` — Backend URL (`http://localhost:8080` locally)
- `APP_TIMEZONE` — `Asia/Manila`
- `MAIL_ENABLED`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` — Optional sandbox email (`MAIL_ENABLED=false` logs email previews to console cleanly)

### 2. Create Tables & Start the Backend (`http://localhost:8080`)
Run [`docs/schema.sql`](docs/schema.sql) once on a fresh PostgreSQL database (via `psql` or Supabase SQL Editor). On startup, `DataSeeder.java` automatically ensures the two staff accounts (`organizer`, `doorstaff`) exist and keeps the 4 sample events up to date relative to today's Cebu date:

```powershell
cd backend
.\mvnw.cmd -DskipTests package
java -Xms128m -Xmx256m -jar target\eventreg-0.0.1-SNAPSHOT.jar
```

Check health:
```powershell
curl http://localhost:8080/api/health
```

### 3. Start the Frontend (`http://localhost:5173`)
```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173` in your browser. *(Camera scanning works on `localhost` and HTTPS sites.)*

### 4. Run Tests & Build Checks
```powershell
# Backend tests (67 tests covering rules, RBAC, QR signing, rate limits, email, and race conditions)
cd backend ; .\mvnw.cmd test

# Frontend TypeScript check + production build
cd frontend ; npm run build
```

---

## Seed Data Overview

`DataSeeder.java` sets up 4 published events relative to today in **Asia/Manila (12-hour AM/PM)**:

| Event | Schedule | Capacity | Status on Start |
|---|---|---|---|
| **Cebu Dev Meetup 2026** (`CDM`) | Today, `8:00 AM – 11:59 PM` | 30 | Open (3 seeded, 27 spots left) |
| **Cebu Startup Pitch Night** (`CSP`) | Today + 3 days, `6:00 PM – 9:00 PM` | 5 | **Full** (5 seeded — ready to test waitlist) |
| **Cebu Web Design Workshop** (`CWD`) | Today + 7 days, `1:00 PM – 5:00 PM` | 50 | Open (0 registered) |
| **Cebu Code Camp** (`CCC`) | Today − 7 days, `9:00 AM – 3:00 PM` | 40 | **Ended** |

---

## Data Model & How Concurrency / Security Work

### Database Tables ([`docs/schema.sql`](docs/schema.sql))
- **`events`**: `id`, `title`, `description`, `venue`, `code_prefix`, `starts_at`, `ends_at`, `capacity`, `status` (`DRAFT`, `PUBLISHED`, `CLOSED`), `created_at`
- **`registrations`**: `id`, `event_id`, `full_name`, `email`, `mobile`, `ticket_code` (`UNIQUE`), `status` (`CONFIRMED`, `CHECKED_IN`, `WAITLISTED`, `CANCELLED`), `waitlist_position`, `registered_at`, `checked_in_at`, `checked_in_by`, `cancelled_at`, `cancelled_by_staff_id`
- **`staff_users`**: `id`, `name`, `username` (`UNIQUE`), `password_hash` (BCrypt), `role` (`ORGANIZER`, `DOOR_STAFF`), `created_at`
- **`audit_logs`**: `id`, `action`, `entity_type`, `entity_id`, `performed_by_id`, `details`, `created_at`

### Key Protections
- **Last-Spot Race Condition:** Registering and promoting from the waitlist run inside `@Transactional` with a PostgreSQL **`SELECT ... FOR UPDATE`** row lock (`PESSIMISTIC_WRITE`) on the event row. Concurrent requests wait in line before counting seats, so only one person can claim the last confirmed spot while the next goes cleanly to the waitlist.
- **Double-Scan Race Condition:** Door check-in uses an atomic conditional SQL update (`UPDATE registrations SET status = 'CHECKED_IN' ... WHERE id = :id AND status = 'CONFIRMED'`). If two phones scan the same ticket simultaneously, only one succeeds and the second returns **Already Checked In** with the first check-in time.
- **Duplicate Email Guard:** Active registrations (`CONFIRMED` / `CHECKED_IN` / `WAITLISTED`) block duplicate emails per event (case-insensitive, backed by a partial unique index), while cancelled registrations can register again.
- **Signed QR Passes & Rate Limiting:** Each QR embeds an HMAC-SHA256 signature (`ER1.<TICKET_CODE>.<HMAC24>`) tied to the event and ticket code. Fake, tampered, or guessed sequential codes (e.g. `CDM-000001`) are rejected as **Invalid ticket**, and lookup, registration, cancel, and check-in routes enforce per-IP rate limits (`HTTP 429`).
- **Privacy & Roles:** Ticket lookup and self-cancel require both ticket code and registered email (returning `404 Ticket not found` on mismatch without exposing data). Staff routes are protected by stateless JWT auth and separated into `ORGANIZER` and `DOOR_STAFF` roles, with key actions logged to `audit_logs`.

---

## Completed Features & Known Limitations

### Completed Features
- **Level 1 (Core):** Mobile-friendly event directory, Cebu 12-hour schedules, form validation (email + 11-digit `09` mobile), QR ticket pass with tap-to-enlarge full-screen zoom modal, private ticket lookup, hashed staff sign-in, green/yellow/red door check-in, and searchable attendee list.
- **Level 2 (Intermediate):** Create/edit/publish/close/delete events (with end-time and capacity-floor guards), automatic waitlist & FIFO `#1` promotion, attendee self-cancel & staff cancel, check-in undo, live dashboard metrics, and Excel-ready CSV export.
- **Level 3 (Advanced — 6/6):** Live camera QR scanner with ~2s auto-ready & manual fallback, PostgreSQL concurrency locks, signed HMAC QR + rate limiting, async sandbox confirmation/promotion emails with embedded QR image, `ORGANIZER` vs `DOOR_STAFF` RBAC + audit logs, and HTTPS Render deployment.

### Known Limitations
- **Render Cold Start:** Free-tier backend instances sleep after ~15 minutes without traffic (~50–120s wake-up on the first request).
- **Sandbox Email:** Emails use a sandbox SMTP provider (such as Mailtrap / Ethereal) rather than live public delivery for safe demo testing, and free sandbox tiers limit monthly/inbox message counts.

---

## Acceptance Checklists

### Level 1 · Core (12 / 12 Pass)
| ID | Check | Status |
|---|---|---|
| **L1-01** | Register for Cebu Dev Meetup 2026 on a phone screen and see QR ticket | **Pass** |
| **L1-02** | Scan QR code and verify it matches the ticket code | **Pass** |
| **L1-03** | Refresh browser and retrieve ticket using ticket code + email | **Pass** |
| **L1-04** | Wrong code or email returns "Ticket not found" with no leaked details | **Pass** |
| **L1-05** | Duplicate email for the same event is blocked | **Pass** |
| **L1-06** | Bad email and 10-digit mobile show clear field validation errors | **Pass** |
| **L1-07** | Full seeded event shows "Full" and blocks confirmed overbooking | **Pass** |
| **L1-08** | Opening staff pages while signed out redirects to sign-in (`401` on API) | **Pass** |
| **L1-09** | Valid ticket check-in shows green "Checked in" with attendee name | **Pass** |
| **L1-10** | Rescanning checked-in ticket shows yellow "Already checked in" + first time | **Pass** |
| **L1-11** | Made-up or other-event codes show red "Invalid ticket" | **Pass** |
| **L1-12** | Attendee list shows accurate registered and checked-in totals + search | **Pass** |

### Level 2 · Intermediate (10 / 10 Pass)
| ID | Check | Status |
|---|---|---|
| **L2-01** | Draft events stay hidden from attendees until published | **Pass** |
| **L2-02** | End time before start time is blocked | **Pass** |
| **L2-03** | Lowering capacity below registered count is blocked with message | **Pass** |
| **L2-04** | Full event switches to waitlist and displays queue position (`#1`, `#2`) | **Pass** |
| **L2-05** | Scanning a waitlisted ticket shows "On waitlist — not confirmed" | **Pass** |
| **L2-06** | Cancelling a confirmed ticket frees 1 spot; scanning shows "Cancelled" | **Pass** |
| **L2-07** | Promoting `#1` waitlist attendee upgrades ticket to confirmed and scans green | **Pass** |
| **L2-08** | Cancelling an already checked-in ticket is blocked | **Pass** |
| **L2-09** | Undoing check-in allows re-checking-in and logs staff user & time | **Pass** |
| **L2-10** | Dashboard totals match roster; CSV export opens cleanly in Excel | **Pass** |

### Level 3 · Advanced (7 / 7 Pass)
| ID | Item | Check | Status |
|---|---|---|---|
| **L3-01** | 12 · Camera Scan | Live camera scans phone QR and resets for next scan (~2s) | **Pass** |
| **L3-02** | 13 · Last-Spot Race | Simultaneous last-spot registrations allow only 1 confirmed seat | **Pass** |
| **L3-03** | 13 · Double-Scan Race | Simultaneous check-ins on one ticket succeed only once | **Pass** |
| **L3-04** | 14 · Secure QR | Guessed/forged codes rejected; lookup/check-in rate-limited (`429`) | **Pass** |
| **L3-05** | 15 · Sandbox Email | Registration & promotion emails arrive in sandbox with QR/link | **Pass** |
| **L3-06** | 16 · Roles & Audit Log | Door staff blocked from organizer actions (`403`); actions logged | **Pass** |
| **L3-07** | 17 · Deployment | Live HTTPS links work on mobile browsers including camera scan | **Pass** |
