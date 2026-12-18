# Java FSD Exercise

Five Spring Boot REST APIs backed by MongoDB, plus a core-Java OOPs project (`Chennai_ride_app`).

| App | Folder | Port | Base path |
|-----|--------|------|-----------|
| User Management | `User_management` | 8081 | `/api/users` |
| Employee Management | `Employee_management` | 8080 | `/api/employees` |
| Approval Workflow | `Approval_workflow` | 8082 | `/api/users`, `/api/requests` |
| JWT Authentication | `approval_workflow_jwt` | 8080 | `/api/auth`, `/api/users`, `/api/admin` |
| Approval Workflow (HttpOnly cookie + CSRF) | `approval_workflow_react` | 8080 | `/api/auth`, `/api/users`, `/api/requests` |

## Run

```bash
docker compose up -d          # starts MongoDB on localhost:27017
cd User_management && ./mvnw spring-boot:run
cd Employee_management && ./mvnw spring-boot:run
cd Approval_workflow && ./mvnw spring-boot:run
```

The Chennai Ride App needs no database or Maven: run `build.bat` (Windows) or `./build.sh` inside `Chennai_ride_app`.

Set `MONGODB_URI` to use a different MongoDB. Swagger UI is at `http://localhost:<port>/swagger-ui/index.html`.

## User Management API (`:8081`)

| Method | Path | Description | Success |
|--------|------|-------------|---------|
| POST | `/api/users/register` | Register a user (password stored as BCrypt hash) | 201 |
| GET | `/api/users` | List users | 200 |
| GET | `/api/users/{id}` | Get a user | 200 |
| PUT | `/api/users/{id}` | Update name, email, mobile | 200 |
| DELETE | `/api/users/{id}` | Delete a user | 200 |

Responses are wrapped as `{ success, message, data, timestamp }`. Passwords are never returned.

```bash
curl -X POST localhost:8081/api/users/register -H 'Content-Type: application/json' \
  -d '{"firstName":"Asha","lastName":"Rao","email":"asha@example.com","password":"secret123","mobileNumber":"9876543210"}'
```

## Employee Management API (`:8080`)

| Method | Path | Description | Success |
|--------|------|-------------|---------|
| POST | `/api/employees` | Add an employee | 201 |
| GET | `/api/employees?department=HR` | List employees, optional case-insensitive department filter | 200 |
| GET | `/api/employees/{id}` | Get an employee | 200 |
| PUT | `/api/employees/{id}` | Update an employee | 200 |
| DELETE | `/api/employees/{id}` | Delete an employee | 204 |

```bash
curl -X POST localhost:8080/api/employees -H 'Content-Type: application/json' \
  -d '{"firstName":"Ravi","lastName":"Kumar","email":"ravi@x.com","department":"Engineering","designation":"Developer","salary":50000,"mobileNumber":"9876543210"}'
```

## Approval Workflow API (`:8082`)

Users raise requests and reviewers approve or reject them. It uses exactly two collections in `approval_flow_db`:
`users` and `requests`. SLA, decision and history are embedded inside each request document.

```
DRAFT --submit--> PENDING --approve/reject--> APPROVED / REJECTED --close--> CLOSED --archive
                     |                              ^
                     +--escalate (SLA passed)--> ESCALATED
```

Load the sample data (7 users, 13 requests) once MongoDB is running:

```bash
mongoimport --uri="mongodb://localhost:27017/approval_flow_db" --collection=users --jsonArray --file=Approval_workflow/data/users.json
mongoimport --uri="mongodb://localhost:27017/approval_flow_db" --collection=requests --jsonArray --file=Approval_workflow/data/requests.json
```

| Method | Path | What it does |
|--------|------|--------------|
| GET | `/api/users` | List users (never returns `passwordHash`) |
| GET | `/api/users/{id}` | Get one user |
| POST | `/api/users` | Create a user `{name, email, password, role}` |
| PATCH | `/api/users/{id}/active` | `{"active": false}` to deactivate |
| POST | `/api/requests` | Create a DRAFT `{title, description, category, priority, createdByUserId}` |
| GET | `/api/requests?status=&category=&priority=&includeArchived=&page=&size=` | Paged list, soft-deleted always hidden |
| GET | `/api/requests/{id}` | Details with history |
| GET | `/api/requests/by-user/{userId}` | Requests a user raised |
| GET | `/api/requests/by-reviewer/{reviewerId}?status=PENDING` | A reviewer's queue |
| POST | `/api/requests/{id}/submit` | `{userId, reviewerUserId}` - creator only, reviewer must be REVIEWER/ADMIN |
| POST | `/api/requests/{id}/approve` | `{reviewerUserId, reason?}` - assigned reviewer or any ADMIN |
| POST | `/api/requests/{id}/reject` | `{reviewerUserId, reason}` - reason required |
| POST | `/api/requests/{id}/escalate` | `{userId, remarks?}` - only after the SLA due date |
| POST | `/api/requests/{id}/close` | `{userId}` - APPROVED/REJECTED to CLOSED, creator or ADMIN |
| POST | `/api/requests/{id}/archive` | `{userId}` - CLOSED requests only |
| DELETE | `/api/requests/{id}?userId=` | Soft delete - creators can delete their drafts, ADMIN anything |

SLA by priority: CRITICAL 4h, HIGH 1 day, MEDIUM 2 days, LOW 5 days.
Request numbers look like `REQ-2026-000014`. A unique index plus a retry stops two requests from getting the same number.

```bash
curl -X POST localhost:8082/api/requests -H 'Content-Type: application/json' \
  -d '{"title":"New monitor for design team","description":"A 27-inch monitor for the design workstation.","category":"IT","priority":"MEDIUM","createdByUserId":"6744b0a1f1a2b3c4d5e6f004"}'
```

Errors come back as `{ success:false, message, status, path, timestamp, fieldErrors }`: 400 bad input or inactive user,
403 not allowed (wrong reviewer, not the creator), 404 unknown id, 409 wrong state or duplicate.

## JWT Authentication (`approval_workflow_jwt`, `:8080`)

Login returns an access token (15 min) and a refresh token (7 days); protected endpoints need
`Authorization: Bearer <accessToken>`. A default ADMIN (`admin@example.com` / `Admin@12345`) is created on first start.
Full walkthrough in [approval_workflow_jwt/README.md](approval_workflow_jwt/README.md).

It uses port 8080 like the guide, the same as Employee_management. To run both at once, start one with
`./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8083`.

## Approval Workflow - HttpOnly cookie + CSRF (`approval_workflow_react`)

Two MongoDB collections (`users`, `requests`) with the request history embedded. Login puts the JWT in an
HttpOnly `accessToken` cookie, so every POST / PUT / PATCH / DELETE also needs the `XSRF-TOKEN` cookie value
in the `X-XSRF-TOKEN` header. Import `sample-data/` with `mongoimport` first; every seeded user's password is
`Password@123`. Details and curl examples in [approval_workflow_react/README.md](approval_workflow_react/README.md).

The React frontend is in `approval_workflow_react/frontend` (Vite, function components, React Router, Axios). Start the
backend first, then:

```bash
cd approval_workflow_react/frontend
npm install
npm run dev        # http://localhost:5173, /api is proxied to the backend on :8080
```

Every role has its own screens: USER (drafts, submit), REVIEWER (queue, approve, reject, escalate) and ADMIN
(assign, close, archive, users). Another backend URL goes in `frontend/.env` as `API_TARGET`.

## Chennai Ride App (`Chennai_ride_app`)

Plain Java 17 (no Spring, no database): the business engine of a bike, auto and cab ride-hailing app.
`main()` simulates one day in Chennai (bookings, captain matching, OTPs, surge and night fares,
cancellations, UPI / cash / wallet payments, ratings and a balanced earnings report), and `SelfCheck`
runs 59 checks including the handout's three worked examples. Details in
[Chennai_ride_app/README.md](Chennai_ride_app/README.md).

## Errors (User and Employee apps)

Both of these APIs return errors as `{ timestamp, status, error, message, validationErrors }`:

| Status | When |
|--------|------|
| 400 | Validation failed (field messages in `validationErrors`) or malformed JSON |
| 404 | Unknown id or path |
| 409 | Email already used (also enforced by a unique MongoDB index) |
| 415 / 405 | Wrong `Content-Type` / HTTP method |

## Tests

```bash
cd User_management && ./mvnw test
```

Unit and MockMvc tests need no database; the `contextLoads` test expects MongoDB running. CI builds and tests all five Spring projects and compiles and self-checks the Chennai Ride App on every push.
