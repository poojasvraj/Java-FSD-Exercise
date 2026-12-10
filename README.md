# Java FSD Exercise

Two Spring Boot 3.5 (Java 21) REST APIs backed by MongoDB.

| App | Folder | Port | Base path |
|-----|--------|------|-----------|
| User Management | `01-Spring-Boot-User-Management` | 8081 | `/api/users` |
| Employee Management | `02-Spring-Boot-Employee-Management` | 8080 | `/api/employees` |

## Run

```bash
docker compose up -d          # starts MongoDB on localhost:27017
cd 01-Spring-Boot-User-Management && ./mvnw spring-boot:run
cd 02-Spring-Boot-Employee-Management && ./mvnw spring-boot:run
```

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

## Errors

Both APIs return errors as `{ timestamp, status, error, message, validationErrors }`:

| Status | When |
|--------|------|
| 400 | Validation failed (field messages in `validationErrors`) or malformed JSON |
| 404 | Unknown id or path |
| 409 | Email already used (also enforced by a unique MongoDB index) |
| 415 / 405 | Wrong `Content-Type` / HTTP method |

## Tests

```bash
cd 01-Spring-Boot-User-Management && ./mvnw test
```

Unit and MockMvc tests need no database; the `contextLoads` test expects MongoDB running. CI runs both projects on every push.
