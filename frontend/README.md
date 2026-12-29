# Frontend

Angular app for the clinic: Arabic (right to left) and English, computers and phones.

## Run it

| Command | What you get |
|---|---|
| `npm run demo` | The whole app with a made-up clinic inside the browser. No backend, no database. Log in with one click. |
| `npm start` | The app in front of the real backend on port 8080. |
| `npx ng test --watch=false` | All tests. |
| `npx ng build` | The version for the clinic, in `dist/`. |

Both servers open on <http://localhost:4200>. In the demo, changes stay until you close the browser tab.

There are two real backends. `../backend-complete` has everything. `../backend` is the one that is still being
built: pages whose module is missing there say "not found". `npm run demo` shows how each page should behave.

## Where things are

```text
src/app/core/        login, rights, translations, errors, dates and money as text
src/app/shared/      parts that many pages use: form window, date arrows, loading bar, change history
src/app/layout/      the frame around every page, and nav-items.ts: the one list behind both menus
src/app/features/    one folder per subject: the pages, and an *.api.ts file with its requests
src/demo/            the made-up clinic; never part of the real app
public/i18n/         every text, in ar.json and en.json
```

Good files to start reading: `core/auth/access.ts` (who may do what), `core/util/live-data.ts` (how every page
loads its data) and `features/services/services.page.ts` (a small, complete page).

## Building a backend endpoint

1. Open the `*.api.ts` file of the page: it has the address and the exact fields the page expects.
2. Open `src/demo/server.ts` and find the same address: it shows the rules and the error codes.
3. Build the endpoint, run `npm start`, and compare the page with `npm run demo`.
4. Stuck? The same endpoint is finished in `../backend-complete`. Its README says which class it is in.

| Page | Requests |
|---|---|
| Today | `GET /api/calendar`, `/api/bookings/waiting`, `/api/receipts/to-collect` |
| Appointments | `/api/calendar`, `/api/free-times`, `/api/bookings/**`, `/api/visits/{id}/arrive`, `start`, `complete`, `no-show` |
| Patients | `/api/patients/**`, `/api/plans/{id}` |
| Visit | `/api/bookings/{id}`, `/api/visits/{id}/treatments`, `/api/treatments/{id}` |
| Receipts, my cash | `/api/receipts/**`, `/api/patients/{id}/receipts`, `/api/cash/mine` |
| Income, my activity | `/api/reports/revenue`, `/api/reports/my-activity` |
| Working hours | `/api/schedules/**` |
| Price list | `/api/services/**` |
| Supplies | `/api/supplies/**`, `/api/instruments/**` |
| Expenses, salaries | `/api/expenses/**`, `/api/payroll/**` |
| Bell | `/api/notifications/**` |
| Change history (admin) | `/api/audit` |
| Names of the staff | `/api/staff` |

### Added while building the pages (not in the first backend plan)

- `GET /api/bookings/{id}`: one booking, for the visit page.
- `GET /api/bookings/waiting`: bookings that wait for an answer or a new time.
- `GET /api/receipts/to-collect`: finished visits without a paid receipt.
- `except` on `GET /api/free-times`: when a booking is moved, its own time counts as free.
- `total` when a receipt is issued: the amount the receptionist saw. If it changed, the answer is `receipt_changed`.
- `alerts` when a patient is added.
- `GET /api/visits/unfinished`: visits of earlier days that are still "in treatment". Finishing one later uses its planned end.
- `GET /api/instruments/{id}/changes`: who changed an instrument, and when.
- `receipt` and `lateCancellation` in the patient's history; `patientId` in the values of a booking notification.
- `upTo` when all notifications are marked as read: the newest one on the screen.
- Paying is refused with `receipt_changed` if the treatments changed since the receipt was opened. After paying, treatments
  are locked (`visit_paid`), except their notes.
- The change history of treatments belongs to the visit (`type=VISIT`), so removed ones can still be found. A salary entry says its `month`.
- Monthly costs are added to every month that began, even if nobody opened the page.
- `POST /api/receipts` for a visit that already has an unpaid receipt opens that one again, with the treatments as they are now.
- A new salary also changes the current month if its hours were already entered. Past months never change.

## Changing a text, a page or the menu

- A text: change it in both files in `public/i18n`. A test fails if one language misses a key.
- A new page: a file in `features/`, one line in `app.routes.ts`, one line in `layout/nav-items.ts`.
- Who sees a page: `core/auth/access.ts`. This only hides things. The backend must check every request itself.

Fonts and icons come from Google, so the first visit needs internet. Date and time boxes follow the language of the
browser, not of the app.
