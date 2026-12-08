# StudyMate — COMSW4156 Team Project

StudyMate is a REST API that helps students at the same school/course find and join compatible study groups based on schedule, study style, and meeting-mode preferences.

**GitHub repository:** https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject

**Client repository:** https://github.com/hyunwoo-kang0514/preppalAI. PrepPal is a separate, independent client that uses only the StudyMate HTTP API. Its README explains what the client does, how to build and run it, how to connect it to the hosted service on Cloud Run, how multiple client instances are told apart, and how to run the client/service end-to-end tests.

## Authors / Team Members

| Name | UNI | Area of responsibility (this iteration) |
|---|---|---|
| Hyunwoo Kang | hk3382 | Find Compatible Study Groups, Join Study Group |
| Kevin Chuang | hc3689 | Register Student |
| Hyunwoo Kim | hk3418 | Create Study Group |
| Ugorji Benjamin Barrah | ubb2000 | Register/Update Study Preference |
| Ziyue Fang | zf2389 | Leave Study Group |

Task tracking: see [Section 11](#11-project-management).

---

## Use the hosted StudyMate API

StudyMate runs public on Google Cloud Run and stores its data in PostgreSQL on Cloud SQL. This instruction is assuming that the service is runnning healthy on the gcp server. 

### 1. Check the service

Open the [health endpoint](https://studymate-api-1049323201647.us-east1.run.app/api/health) in a browser, or run the following in a terminal:

```bash
export STUDYMATE_URL="https://studymate-api-1049323201647.us-east1.run.app"
curl -i "$STUDYMATE_URL/api/health"
```

Expect HTTP `200` and the message `StudyMate API is running`. Use `/api/health` for the demo link.

### 2. Example: Registering a student

Create a fictional student in the shared database.

```bash
STUDENT_ID="demo-$(date +%s)"
curl -i "$STUDYMATE_URL/api/students" \
  -H 'Content-Type: application/json' \
  --data "{
    \"studentId\": \"$STUDENT_ID\",
    \"name\": \"Demo Student\",
    \"email\": \"$STUDENT_ID@example.com\",
    \"school\": \"Columbia\",
    \"major\": \"Computer Science\",
    \"year\": 1
  }"
```

Expect HTTP `201 Created`. Save the numeric `id` and the `apiKey` from the response. Each client should keep its own registration details and keep the key private.

### 3. Call a protected endpoint

To create a group, replace `YOUR_STUDYMATE_API_KEY` and the sample numeric ID `123` with the values returned in step 2.

```bash
curl -i "$STUDYMATE_URL/api/groups" \
  -H 'Content-Type: application/json' \
  -H 'X-API-KEY: YOUR_STUDYMATE_API_KEY' \
  --data '{
    "creatorStudentId": 123,
    "name": "Thursday Algorithms",
    "course": "COMS4156",
    "maxMembers": 4,
    "meetingMode": "ONLINE",
    "studyStyles": ["DISCUSSION"],
    "schedules": [
      {"day": "THURSDAY", "startTime": "14:00", "endTime": "16:00"}
    ]
  }'
```

Expect HTTP `200` and a saved group with a `groupId`. See the [API reference](#3-api-reference) for the remaining endpoints.

## Redeploy StudyMate to Cloud Run

Following is instruction of how to update the gcp run (so intended for server-side). These steps update the existing `studymate-api` service and reuse its Cloud SQL database. Use an account with permission to deploy from source and use the runtime service account.

### 1. Select the release code

In Google Cloud Shell, start with a fresh checkout. For a graded release, replace `origin/main` below with the exact Git commit the team approved.

```bash
git clone https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject.git
cd COMSW4156-TeamProject
git switch --detach origin/main
git rev-parse HEAD
cd study-mate
```

Record the printed Git SHA. Run the remaining commands in this same terminal from `study-mate/`, the folder containing `pom.xml`.

### 2. Set the database connection details

```bash
PROJECT_ID="project-8f4a59fe-6de2-48eb-aa0"
REGION="us-east1"
SERVICE="studymate-api"
INSTANCE="$PROJECT_ID:$REGION:free-trial-first-project"
DB_URL="jdbc:postgresql:///studymate?cloudSqlInstance=$INSTANCE&socketFactory=com.google.cloud.sql.postgres.SocketFactory&cloudSqlRefreshStrategy=lazy"
```

The runtime account `studymate-run` needs Cloud SQL Client access and permission to read the password secret. Cloud Run supplies the password for PostgreSQL user `studymate_app` from version 1 of `studymate-db-password` in Secret Manager. Keep database passwords and student API keys out of Git.

### 3. Deploy from source

```bash
gcloud run deploy "$SERVICE" \
  --project="$PROJECT_ID" \
  --region="$REGION" \
  --source=. \
  --set-build-env-vars=GOOGLE_RUNTIME_VERSION=17 \
  --service-account="studymate-run@$PROJECT_ID.iam.gserviceaccount.com" \
  --set-env-vars="DB_URL=$DB_URL,DB_USERNAME=studymate_app,SPRING_JPA_SHOW_SQL=false,SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE=5" \
  --set-secrets="DB_PASSWORD=studymate-db-password:1" \
  --memory=1Gi \
  --min-instances=0 \
  --max-instances=2 \
  --no-invoker-iam-check
```

Cloud Build builds the Java app, and Cloud Run deploys a new revision. The last flag keeps the API publicly reachable. StudyMate still checks `X-API-KEY` on its protected endpoints.

### 4. Verify and record the release

```bash
curl -i https://studymate-api-1049323201647.us-east1.run.app/api/health

gcloud run services describe "$SERVICE" \
  --project="$PROJECT_ID" \
  --region="$REGION" \
  --format='yaml(status.latestReadyRevisionName,status.traffic)'
```

Confirm the health check returns HTTP `200` without a Google token and the new revision serves 100% of traffic. Record its revision name alongside the Git SHA from step 1. Run the client end-to-end checks against this URL to verify database-backed operations for the final demo.

## 0. Requirements and Local Environment

The project uses:

- Java 17
- Spring Boot 4.1.1 (Spring Web, Spring Data JPA, Hibernate 7.4.5)
- Apache Maven 3.10.0 (via the `mvnw`/`mvnw.cmd` wrapper — no local Maven install required)
- Checkstyle 9.3 via `maven-checkstyle-plugin` 3.6.0 (ruleset: `google_checks.xml`)
- PMD 7.17.0 (via `maven-pmd-plugin` 3.28.0)
- JaCoCo 0.8.14
- JUnit 5, Mockito, AssertJ (test scope)
- PostgreSQL (hosted on Supabase) as the production datastore; H2 for default tests and PostgreSQL for the opt-in API integration suite
- GitHub Actions for Continuous Integration

Local environment used for the verification run documented below:

```text
Java:  OpenJDK 17.0.14 LTS (Amazon Corretto)
Maven: Apache Maven 3.10.0
OS:    macOS 14.5 (aarch64)
```

> **JDK 23 or newer:** those JDKs turn off implicit annotation processing, so Lombok does not run and
> compilation fails with `cannot find symbol` errors on getters/setters. Build with JDK 17–22 (CI
> uses Temurin 17).

The Maven configuration in `study-mate/pom.xml` targets Java 17. All Maven commands below are run from the `study-mate` directory:

```bash
cd study-mate
```

---

## 1. Implementation Status (final, iteration 2)

All six operations from the proposal are implemented, unit-tested, API-tested, and deployed on Cloud Run:

| Operation | Method & Path                    | Owner |
|---|----------------------------------|---|
| Health check | `GET /api/health`                | — |
| Register Student | `POST /api/students`             | Kevin Chuang |
| Register Study Preference | `POST /api/`                     | Ugorji Benjamin Barrah |
| Update / Get Study Preference | `PUT /api/{id}`, `GET /api/{id}` | Ugorji Benjamin Barrah |
| Create Study Group | `POST /api/groups`               | Hyunwoo Kim |
| Find Compatible Study Groups | `GET /api/find?studentId={id}`   | Hyunwoo Kang |
| Join Study Group | `POST /api/join`                 | Hyunwoo Kang |
| Leave Study Group | `POST /api/leave`                | Ziyue Fang |

Known limitations of the final version:

- `meetingMode` is compared as an exact, case-sensitive string when matching. `POST /api/groups` only accepts `IN_PERSON`, `ONLINE`, or `HYBRID`, while preferences accept any string, so a preference must use one of those three exact values to match groups created through the API.
- Key ownership: `GET /api/find`, `POST /api/join`, and `POST /api/leave` return `403` unless the `X-API-KEY` belongs to the student named in the request, so one client cannot act for another client's student. `POST /api/groups` and the preference endpoints (`POST /api/`, `PUT`/`GET /api/{id}`) check only that the key belongs to *a* registered student.
- The preference endpoints stay at `POST /api/` and `PUT`/`GET /api/{id}` instead of moving to `/api/preferences` as planned after iteration 1. The PrepPal client, the cURL scripts, and the test suites were all built against these paths, and moving them would have broken existing clients without adding functionality.

---

## 2. Updates to the Original Proposal

The following business-logic changes were made after the proposal was submitted and are reflected in the current implementation:

1. **Preferred group size is no longer a strict matching requirement.** It is now a ranking factor only — groups with a slightly different size than requested may still be recommended by `findCompatibleStudyGroups`, just with a lower score.
2. **Same-school is now part of the matching criteria.** We assume students want study mates at the same school *and* course, so `findCompatibleStudyGroups` adds this to its filtering/ranking logic.
3. **Joining a group no longer requires the group to be one of the student's current compatible matches.** The match result returned by `findCompatibleStudyGroups` is a recommendation, not a prerequisite. `joinStudyGroup` now only requires that the student and group both exist, the student is not already a member, and the group has available capacity.
4. **Joining a group the student already belongs to is now idempotent.** Per the proposal's retry-safety requirement ("if the student is already a member, the service returns success with the current group record"), a repeat join call returns `200 OK` with the current group state instead of a `400` error.

---

## 3. API Reference

All endpoints are under `/api` and return JSON unless noted. Every endpoint except `GET /api/health` and `POST /api/students` requires an `X-API-KEY` header, which is checked against the `apiKey` of a registered student. You get a key by registering (`POST /api/students`).

<!-- AI-assisted (Claude Code), reviewed by Ziyue Fang: endpoint summary and call order. -->
**Endpoint summary and required call order.** Each step needs the ones above it; ids come from earlier responses.

| Step | Endpoint | Needs first | Returns what later steps use |
|---|---|---|---|
| 1 | `POST /api/students` | nothing | `id` (student database id) and `apiKey` |
| 2 | `POST /api/` (then `PUT /api/{id}`, `GET /api/{id}`) | step 1; body `id` = the student's `id` | the stored preference |
| 3 | `POST /api/groups` | step 1 (creator) | `groupId`; the creator is the first member |
| 4 | `GET /api/find?studentId={id}` | steps 1 and 2 for that student (otherwise `404` / `400`); the key must belong to that student; groups from step 3 for a non-empty list | up to 3 recommended groups |
| 5 | `POST /api/join` | steps 1 and 3; the key must belong to the student joining; `find` is optional (a recommendation, not a requirement) | the updated group |
| 6 | `POST /api/leave` | steps 1 and 3; the key must belong to the student leaving; changes something only after a join | the updated group |

`GET /api/health` needs nothing. `join` and `leave` are both safe to retry. Clients are told apart by their `X-API-KEY`: each client instance registers its own student and sends that key, so two clients acting on the same group see each other's changes but cannot find, join, or leave on each other's behalf (`403`).

**Errors common to every authenticated endpoint:**

| Status | When |
|---|---|
| `401 Unauthorized` | `X-API-KEY` does not match any registered student. For `POST /api/groups`, also when the header is missing or blank. |
| `400 Bad Request` | The `X-API-KEY` header is missing (all endpoints except `POST /api/groups`), the JSON body is malformed, a field has the wrong type (for example a non-numeric path id or an invalid `day`), or a required primitive such as `preferredGroupSize` is missing. Spring returns its default error JSON for these. |
| `415 Unsupported Media Type` | A JSON endpoint is called without `Content-Type: application/json`. |
| `500 Internal Server Error` | Unexpected server or database failure. |

### `GET /api/health`
Liveness check.

| | |
|---|---|
| **Headers** | none |
| **Success** | `200 OK`, plain-text body `StudyMate API is running` |
| **Side effects** | None. |

### `POST /api/students` — Register Student

Registers one student and issues their API key.

| | |
|---|---|
| **Headers** | `Content-Type: application/json`. Registration requires no `X-API-KEY`. |
| **Request** | `{"studentId":"ab1234","name":"Alex","email":"alex@example.com","school":"Columbia","major":"Computer Science","year":3}` |
| **Validation** | `studentId`, `name`, `email`, `school`, and `major` are required non-blank strings of at most 255 Unicode code points each. Values are stored as supplied. Email has no format or uniqueness check. `studentId` must be unique. Send `year` as a positive JSON integer from 1 to 2,147,483,647. |
| **Success** | `201 Created` with JSON properties `id`, `studentId`, `name`, `email`, `school`, `major`, `year`, and `apiKey`. The database generates numeric `id`, and the service generates a unique UUID v4 `apiKey`. |
| **`400 Bad Request`** | Field validation returns plain text `Invalid student information`. Spring rejects a missing, null, malformed, or unbindable body before the handler runs. This includes an explicit JSON `null` for `year`. |
| **`409 Conflict`** | An existing `studentId`, including the losing request in a concurrent duplicate registration, returns plain text `Student ID already registered`. |
| **`415 Unsupported Media Type`** | A request with a body must use a supported JSON content type. |
| **`500 Internal Server Error`** | An unexpected persistence or server failure. |
| **Persistence** | Success commits one student row. Validation and duplicate rejections leave it unchanged. A repeat registration returns `409`. |
| **Call order** | Register first and retain the returned `id` and `apiKey`. Send the key as `X-API-KEY` on authenticated requests. Use the numeric `id` where a downstream endpoint expects a student database ID. Register study preferences with `POST /api/` before calling `GET /api/find` for that student. |

### `POST /api/` — Register Study Preference
Registers (or replaces) the study preference of an existing student.

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"id": 3, "course": "COMS4156", "meetingMode": "IN_PERSON", "preferredGroupSize": 4, "studyStyles": ["collaborative", "focused"], "availableTimes": [{"day": "MONDAY", "startTime": "14:00", "endTime": "16:00"}]}` — `id` is the student's database `id`; the preference shares that primary key. `day` is a `java.time.DayOfWeek` name. |
| **Success** | `201 Created` — the saved preference (the linked student is not included). |
| **Errors** | `400` — body has no `id` (empty body), plus the common errors.<br>`404 Not Found` — no student with that `id` (empty body). |
| **Side effects** | Inserts or replaces the row in `preference` and its rows in `preference_available_times` and `preference_study_styles`. A student has at most one preference. |
| **Call order** | After `POST /api/students`. Must happen before `GET /api/find` for that student. |
| **Idempotent?** | Yes, in effect — repeating the request leaves the same single preference. |

### `PUT /api/{id}` — Update Study Preference

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Path** | `id` — the student's database `id` |
| **Body** | Same shape as `POST /api/`. The body's `id` is ignored; the path decides which preference is updated. |
| **Success** | `200 OK` — the updated preference. |
| **Errors** | `404` — no preference (or no student) exists for `id`, plus the common errors. |
| **Side effects** | Overwrites `course`, `meetingMode`, `preferredGroupSize`, `studyStyles`, and `availableTimes`. The lists are replaced entirely, not merged. |
| **Call order** | After `POST /api/` for that student. |
| **Idempotent?** | Yes. |

### `GET /api/{id}` — Get Study Preference

| | |
|---|---|
| **Headers** | `X-API-KEY` |
| **Path** | `id` — the student's database `id` |
| **Success** | `200 OK` — the stored preference. |
| **Errors** | `404` — no preference exists for `id`, plus the common errors. |
| **Side effects** | None — read-only. |
| **Call order** | After `POST /api/` for that student. |

### `POST /api/groups` — Create Study Group
Creates a study group with the creator as its first member.

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"creatorStudentId": 3, "name": "Alex Study Group", "course": "COMS4156", "maxMembers": 3, "schedules": [{"day": "MONDAY", "startTime": "14:00", "endTime": "16:00"}], "studyStyles": ["collaborative"], "meetingMode": "IN_PERSON"}` |
| **Validation** | The creator must exist and have a school and `studentId`. `name` and `course` are non-blank; `maxMembers` ≥ 2; at least one schedule, each starting before it ends and not overlapping another on the same day (back-to-back slots are fine); at least one non-blank, unique study style; `meetingMode` is `IN_PERSON`, `ONLINE`, or `HYBRID`. Any other top-level field — including server-controlled ones like `groupId`, `school`, `memberIds`, `numMembers`, `isRecruiting`/`recruiting`, or a misspelling — is rejected, even when `null`. |
| **Success** | `200 OK` — the saved group, e.g. `{"groupId": 3, "name": "Alex Study Group", "school": "Columbia", "course": "COMS4156", "memberIds": ["ab1234"], "numMembers": 1, "maxMembers": 3, "recruiting": true, ...}`. |
| **Errors** | `400` — a validation rule failed (`{"error": "maxMembers must be at least 2."}`), or an unknown/forbidden field was sent (Spring error JSON).<br>`401` — key missing, blank, or unknown.<br>`404` — no student with `creatorStudentId` (`{"error": "Student not found for ID 999"}`). |
| **Side effects** | Inserts one group in a transaction. The server copies the creator's school, adds the creator's `studentId` as the only member, sets `numMembers` to 1, and opens recruiting. Nothing is saved on any error. |
| **Call order** | The creator must be registered first. |
| **Idempotent?** | No — every valid call creates a separate group. |

Spring parses the body before the controller runs, so malformed JSON returns `400` before the API key is checked.

### `GET /api/find?studentId={id}` — Find Compatible Study Groups
Returns up to three compatible groups, best match first.

| | |
|---|---|
| **Headers** | `X-API-KEY` |
| **Query** | `studentId` — the student's database `id` (required) |
| **Success** | `200 OK` — JSON array of up to 3 groups, or `[]` if nothing matches. |
| **Errors** | `404` — no student with that id.<br>`403 Forbidden` — the key is valid but belongs to a different student; a client can only request its own matches.<br>`400` — the student has no preference, or `studentId` is missing or not a number; plus the common errors. |
| **Check order** | `401` (key) → `404` (lookup) → `403` (key owner) → `400` (no preference) → matching. |
| **Side effects** | None — read-only. |
| **Call order** | The student needs a preference (`POST /api/`). Groups must exist (`POST /api/groups`) for a non-empty result. |
| **Idempotent?** | Yes — recomputed from current data on every call. |

**How matching works** (`MatchingService`): candidates are recruiting groups with the same school as the student and the same `course` and `meetingMode` as the preference; full groups are skipped. Each candidate is scored out of 80: group size (25 if `maxMembers` equals the preferred size, 20 if within ±1, 0 if either is not positive), study styles (25 if every preferred style is shared, 20 if at least one is, 0 if the student or group lists none), and weekly time overlap (30 for ≥ 120 min, 25 for ≥ 60 min, 15 for any overlap). The top three by score are returned.

### `POST /api/join` — Join Study Group

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"studentId": 1, "groupId": 3}` — `studentId` is the database `id` |
| **Success** | `200 OK` — the group with the student added (or unchanged if they were already a member). |
| **Errors** | `400` — body missing, `studentId`/`groupId` missing, the student or group does not exist, or the group is full (`numMembers >= maxMembers`) or not recruiting; plus the common errors.<br>`403 Forbidden` — the key is valid but belongs to a different student; a client can only add its own student. |
| **Check order** | `401` (key) → `400` (body) → `400` (lookup) → `403` (key owner) → already a member (`200`) → capacity (`400`). Nothing changes unless every check passes. |
| **Side effects** | Takes a seat with one atomic `UPDATE` (only while `numMembers < maxMembers` and the group is recruiting), then appends the student's `studentId` to `memberIds` and saves, in one transaction. Concurrent joins from different clients therefore cannot overfill a group: when several clients race for the last seat, one gets `200` and the rest get `400`. |
| **Call order** | Student and group must exist. `GET /api/find` does **not** need to be called first — its result is only a recommendation. |
| **Idempotent?** | Yes — joining again returns `200` with the unchanged group and never adds the member twice. |

### `POST /api/leave` — Leave Study Group

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"studentId": 1, "groupId": 3}` — `studentId` is the database `id` |
| **Success** | `200 OK` — the group with the student removed (or unchanged if they were not a member). |
| **Errors** | `400` — body missing, or `studentId`/`groupId` missing.<br>`401` — unknown key.<br>`403 Forbidden` — the key is valid but belongs to a different student; a student can only remove themselves.<br>`404` — no such student or group. |
| **Check order** | `401` (key) → `400` (body) → `404` (lookup) → `403` (key owner) → membership check. Nothing changes unless every check passes. |
| **Side effects** | Removes every occurrence of the student's `studentId` from `memberIds`, decrements `numMembers` by the number removed (never below 0), and saves in one transaction. The group is kept when its last member leaves, and `isRecruiting` is unchanged. |
| **Call order** | Student and group must exist; for anything to change the student must have joined first. |
| **Idempotent?** | Yes — leaving again returns `200` and does not write to the database, so a retry after a lost response is safe. |

---

## 4. Example Usage Scenarios

These were run against the local H2 instance from [Section 5](#run-locally-without-a-postgres-connection-h2-for-quick-manual-testing) on port 8081. The seed data provides students `1` (`hk3382`, key `test-key-1`, has a preference) and `2` (`nopref1`, key `test-key-2`, no preference), plus group `1` (room left) and group `2` (full). Responses are shortened.

**Scenario 1 — a new student from registration to leaving a group:**
```bash
# 1. Register. Save "id" and "apiKey" from the response.
curl -X POST http://localhost:8081/api/students -H "Content-Type: application/json" \
  -d '{"studentId":"ab1234","name":"Alex","email":"alex@example.com","school":"Columbia","major":"Computer Science","year":3}'
# -> 201 {"id":3,"studentId":"ab1234",...,"apiKey":"f376fee4-..."}
KEY=f376fee4-...   # the apiKey you received

# 2. Register a study preference (id = the student's database id)
curl -X POST http://localhost:8081/api/ -H "X-API-KEY: $KEY" -H "Content-Type: application/json" \
  -d '{"id":3,"course":"COMS4156","meetingMode":"IN_PERSON","preferredGroupSize":3,"studyStyles":["collaborative"],"availableTimes":[{"day":"MONDAY","startTime":"13:00","endTime":"16:00"}]}'
# -> 201 {"id":3,"course":"COMS4156","meetingMode":"IN_PERSON",...}

# 3. Create a group; the creator becomes its first member
curl -X POST http://localhost:8081/api/groups -H "X-API-KEY: $KEY" -H "Content-Type: application/json" \
  -d '{"creatorStudentId":3,"name":"Alex Study Group","course":"COMS4156","maxMembers":3,"schedules":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}],"studyStyles":["collaborative"],"meetingMode":"IN_PERSON"}'
# -> 200 {"groupId":3,"memberIds":["ab1234"],"numMembers":1,"recruiting":true,...}

# 4. Find compatible groups
curl "http://localhost:8081/api/find?studentId=3" -H "X-API-KEY: $KEY"
# -> 200 [{"groupId":3,"name":"Alex Study Group",...}]
```

**Scenario 2 — another student joins, retries, and leaves:**
```bash
curl -X POST http://localhost:8081/api/join -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" \
  -d '{"studentId":1,"groupId":3}'
# -> 200 {"groupId":3,"memberIds":["ab1234","hk3382"],"numMembers":2,...}

# Same call again: idempotent, member is not added twice
# -> 200 {"memberIds":["ab1234","hk3382"],"numMembers":2,...}

curl -X POST http://localhost:8081/api/leave -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" \
  -d '{"studentId":1,"groupId":3}'
# -> 200 {"memberIds":["ab1234"],"numMembers":1,...}
```
Group 3 did not have to appear in student 1's `/api/find` results first (Proposal Update #3).

**Scenario 3 — update and read back a preference:**
```bash
curl -X PUT http://localhost:8081/api/3 -H "X-API-KEY: $KEY" -H "Content-Type: application/json" \
  -d '{"course":"COMS4156","meetingMode":"IN_PERSON","preferredGroupSize":4,"studyStyles":["collaborative","focused"],"availableTimes":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}'
# -> 200, lists replaced with the new values
curl http://localhost:8081/api/3 -H "X-API-KEY: $KEY"
# -> 200, same preference
```

**Contrived bad usage (and why it fails):**

| Call | Result | Why |
|---|---|---|
| `POST /api/students` with the same `studentId` twice | `409` | Student ids are unique; no second row is created. |
| `POST /api/students` with only `{"studentId":"cd5678"}` | `400` | Name, email, school, major, and a positive year are required. |
| `GET /api/find?studentId=1` with `X-API-KEY: bogus` | `401` | The key does not belong to any registered student. |
| `POST /api/join` with no `X-API-KEY` header | `400` | The header is required; Spring rejects the request before the controller runs. |
| `GET /api/find?studentId=99999` | `404` | No student with that id. |
| `GET /api/find?studentId=2` (student 2 has no preference) | `400` | There is nothing to match against; call `POST /api/` first. |
| `POST /api/` without `id` | `400` | The preference's key is the student's id, so it is required. |
| `POST /api/` with `"id": 999`, or `GET`/`PUT /api/999` | `404` | No such student/preference; nothing is saved. |
| `POST /api/groups` with `"maxMembers": 1` | `400` `{"error":"maxMembers must be at least 2."}` | A group needs room for at least one more member. |
| `POST /api/groups` with `"meetingMode": "in-person"` | `400` `{"error":"meetingMode must be IN_PERSON, ONLINE, or HYBRID."}` | Only the three enum-style values are accepted. |
| `POST /api/groups` that includes `"numMembers": 0` | `400` | Server-controlled fields cannot be set by the client. |
| `POST /api/groups` with `"creatorStudentId": 999` | `404` `{"error":"Student not found for ID 999"}` | The creator must be registered. |
| `POST /api/join` into group `2` (2/2 members) | `400` | No capacity left. |
| `POST /api/join` with a `groupId` that does not exist | `400` | Lookup fails before any change. |
| `GET /api/find?studentId=1` with student 2's key (`test-key-2`) | `403` | A client can only read its own matches. |
| `POST /api/join` with `{"studentId":1,"groupId":1}` and student 2's key | `403` | A client can only add its own student to a group. |
| `POST /api/leave` for student 1 using student 3's key | `403` | A student can only remove themselves. |
| `POST /api/leave` with `{"studentId":1}` (no `groupId`) | `400` | Both ids are required; rejected before any lookup. |
| `POST /api/leave` twice in a row | Both `200`; `numMembers` drops once | The second call sees the student is not a member and changes nothing. |

---

## 5. Build, Run, and Test Instructions

**Tech stack:** Java 17, Spring Boot 4.1.1 (Spring Web, Spring Data JPA), Hibernate, PostgreSQL (hosted on Supabase) for the live datastore, H2 (in-memory) for the automated tests and local demos, Maven (via the wrapper) for build/dependency management, Lombok for entity boilerplate.

All configuration needed to build, run, and test is in the repo under `study-mate/`: `pom.xml`, `mvnw`/`mvnw.cmd` and `.mvn/wrapper/`, `src/main/resources/application.properties`, and `src/test/resources/` (`application.properties`, `application-api.properties`, `local-seed.sql`, and the Mockito config). Run every command below from `study-mate/`.

### Build
```bash
cd study-mate
./mvnw compile
```

### Run against the real database (Postgres/Supabase)
The datastore connection is read from environment variables (see `src/main/resources/application.properties`; a local `.env` file is also picked up):
```bash
cd study-mate
DB_URL="jdbc:postgresql://<host>:5432/<db>" \
DB_USERNAME="<username>" \
DB_PASSWORD="<password>" \
./mvnw spring-boot:run
```
The app starts on port `8080` (override with `-Dspring-boot.run.arguments="--server.port=8081"`).

### Run locally without a Postgres connection (H2, for quick manual testing)
```bash
cd study-mate
SEED_PATH="$(pwd)/src/test/resources/local-seed.sql"
./mvnw spring-boot:run -Dspring-boot.run.useTestClasspath=true \
  -Dspring-boot.run.arguments="--spring.datasource.url=jdbc:h2:mem:devdb;DB_CLOSE_DELAY=-1;NON_KEYWORDS=YEAR,DAY \
  --spring.datasource.driver-class-name=org.h2.Driver --spring.datasource.username=sa \
  --spring.datasource.password= --spring.jpa.hibernate.ddl-auto=create-drop \
  --spring.jpa.database-platform=org.hibernate.dialect.H2Dialect \
  --spring.jpa.defer-datasource-initialization=true --spring.sql.init.mode=always \
  --spring.sql.init.data-locations=file:$SEED_PATH --server.port=8081"
```
This loads `src/test/resources/local-seed.sql` (2 students, 1 preference, 2 groups) so every endpoint can be tried right away; new students and groups get ids starting at 3. `NON_KEYWORDS=YEAR,DAY` is needed because `year` (on `Student`) and `day` (on `TimeSlot`) are reserved words in H2 2.x. H2 is only used for this path and the automated tests, not in production.

### Run the unit and API test suites (push-button)
```bash
cd study-mate
./mvnw test
```
Runs every JUnit Jupiter test through Maven Surefire (316 tests on this branch), including the live HTTP API suite and the MockMvc + H2 integration tests. No setup is needed: tests use an in-memory H2 database (`src/test/resources/application.properties`, and `application-api.properties` for the live suite). To run one class: `./mvnw -Dtest=LiveStudyMateApiTests test`.

### Run the cURL API scripts
With the app running locally on H2 (above):
```bash
cd study-mate
BASE_URL=http://localhost:8081 ./scripts/api-test-find-join.sh
BASE_URL=http://localhost:8081 ./scripts/api-test-leave.sh
```
Each prints a `PASS`/`FAIL` line per case and a final tally. The scripts can run in either order against the same instance.

### Full verification (tests + style + static analysis + coverage)
```bash
cd study-mate
./mvnw verify
```
Fails if any test fails, if Checkstyle finds a single violation, or if PMD finds a violation. Writes the reports listed in Sections 6 and 8 under `study-mate/target/`.

---

## 6. Testing

### Unit Testing
- **Frameworks:** JUnit 5 (Jupiter) as the test framework and runner (through Maven Surefire), Mockito for test doubles (`@Mock`/`@InjectMocks` with `MockitoExtension`), AssertJ for fluent assertions, and Spring MockMvc for in-memory HTTP tests of the controller. All come in through `spring-boot-starter-webmvc-test` and `spring-boot-starter-data-jpa-test` in `study-mate/pom.xml`.
- **Configuration:** `study-mate/pom.xml` (dependencies, Surefire, JaCoCo), `study-mate/src/test/resources/application.properties` (H2 test datasource), and `study-mate/src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker` (selects Mockito's subclass mock maker so no JVM agent is needed).
- **Grouping:** one test class per unit, with shared fixtures built in `@BeforeEach`. Tests are independent and need no particular order.

| Test class (under `study-mate/src/test/java/com/studymate/`) | Unit under test | Tests | Test doubles |
|---|---|---:|---|
| `controller/ApiControllerTest.java` | Find, join, preference, and register endpoints | 24 | All services mocked |
| `controller/LeaveStudyGroupControllerTest.java` | Leave endpoint partitions `L1`–`L8` with boundary ids | 17 | Services mocked |
| `service/LeaveGroupServiceTest.java` | `isMember` and `leaveGroup` partitions and boundaries, plus a join/leave class test | 28 | Repository mocked |
| `controller/StudyGroupCreationApiTests.java` | Create-group endpoint via MockMvc (JSON binding, 400/401/404/415) | 22 | Services mocked |
| `request/CreateStudyGroupRequestTests.java` | Create-group request JSON (accepted and rejected fields) | 17 | None (Jackson only) |
| `service/StudyGroupCreationTests.java` | Group creation rules, defaults, and save failures | 40 | Repository and `StudentService` mocked |
| `service/StudyGroupServiceTest.java` | Membership: `isMember`, `canJoin`, `joinGroup`, `leaveGroup` | 15 | Repository mocked |
| `service/PreferenceServiceTest.java` | Preference create/update/get and not-found cases | 10 | Repositories mocked |
| `service/StudentServiceTest.java` | Student lookup and registration validation | 31 | Repository mocked |
| `service/MatchingServiceTest.java` | Scoring and ranking | 3 | `StudyGroupService` mocked |
| `service/StudyMateApiServiceTest.java` | API-key validation | 1 | Repository mocked |
| `RegisterStudentIntegrationTest.java` | Register Student through the full Spring context | 43 | None (H2) |
| `LeaveGroupIntegrationTest.java` | Leave Study Group through MockMvc and the full Spring context | 25 | None (H2) |
| `StudyMateApplicationTests.java` | Spring context loads | 1 | None |

### API Testing
Two complementary tools, both in the repo:

1. **JUnit + Java `HttpClient` live suite** — `study-mate/src/test/java/com/studymate/api/LiveStudyMateApiTests.java` (39 tests). It starts the whole application on a random localhost port and sends real HTTP requests. Nothing is mocked: services, repositories, JSON handling, and transactions are real, on an isolated in-memory H2 database (`study-mate/src/test/resources/application-api.properties`). Each test resets the database, seeds the student it needs, and re-reads saved data in a separate transaction to prove the change was committed. It covers health, group creation (success, repeats, every 400/401/404/415 case, and "nothing saved" on rejection), preference create/read/update and their 404s, and matching (ranking, empty results, and every exclusion rule). It runs as part of `./mvnw test`.
2. **cURL scripts** — `study-mate/scripts/api-test-find-join.sh` (9 cases: find/join success, both idempotency cases, 400/401/404) and `study-mate/scripts/api-test-leave.sh` (11 cases: join then leave, idempotent retry, 400/401/403/404). They run against a running server (Section 5) using the fixture data in `study-mate/src/test/resources/local-seed.sql`.

The [iteration 1 API report](reports/api-testing.md) records 38 live tests and the cURL runs. See the registration verification below for the current live-suite result.

### PostgreSQL API integration tests

The opt-in Maven profile `postgres-api` runs
`api/PostgresStudyMateApiIt.java` with Maven Failsafe. It inherits the 39 live
HTTP scenarios from `LiveStudyMateApiTests` and adds a JDBC metadata assertion
that the database really is PostgreSQL, plus a registration/create/join/leave
workflow with direct SQL verification of committed membership. It also runs
PostgreSQL-specific registration concurrency and column-boundary tests.
No services or repositories are mocked. The test configuration is
`study-mate/src/test/resources/application-postgres-api.properties`; the profile
and Failsafe lifecycle are in `study-mate/pom.xml`.

Use a dedicated test database and a role allowed to connect and create schemas.
For example, if Docker is available:

```bash
docker run --rm --name studymate-postgres-tests \
  -e POSTGRES_DB=studymate_test -e POSTGRES_USER=studymate_test \
  -e POSTGRES_PASSWORD=test-password \
  -p 127.0.0.1:5432:5432 postgres:17
```

Once PostgreSQL is ready, from `study-mate/`:

```bash
POSTGRES_TEST_URL=jdbc:postgresql://127.0.0.1:5432/studymate_test \
POSTGRES_TEST_USERNAME=studymate_test \
POSTGRES_TEST_PASSWORD=test-password \
./mvnw -Ppostgres-api verify
```

The test URL and username are required; password defaults to empty for local
trust-authenticated test servers. There is no fallback to H2 or production
`DB_URL`. Do not use the production database. Each run creates a randomly named
`api_test_*` schema and pins both Hibernate and the connection pool to it.
Fixture resets affect only that schema, and `@AfterAll` drops it even if a test
fails. An interrupted/killed JVM may leave a schema requiring manual cleanup.
Hibernate fails startup on DDL errors. No production tables are migrated or
reset. Stop the example container afterward with
`docker stop studymate-postgres-tests`.

`./mvnw verify` without the profile keeps the default H2 behavior. PostgreSQL
integration results are under `study-mate/target/failsafe-reports/`, while the
ordinary test results remain under `study-mate/target/surefire-reports/`.
Do not use `-DskipTests` for a PostgreSQL verification run because it skips
Failsafe too. The recorded PostgreSQL run is in
[reports/postgresql-api-testing.md](reports/postgresql-api-testing.md).

### Test Coverage
- **Tool:** JaCoCo (`jacoco-maven-plugin` 0.8.14), configured in `study-mate/pom.xml`; the report is generated during `./mvnw verify`.
- **Result (final, iteration 2):** in CI, the full suite (536 Surefire tests plus 56 PostgreSQL Failsafe tests) reaches **97.97% branch coverage (241 of 246 branches)**. Locally, `./mvnw verify` without the PostgreSQL profile reaches 96.34% (237 of 246). Both are above the 80% target.
- **Checked-in reports:** final: [reports/t4-final/jacoco-coverage.csv](reports/t4-final/jacoco-coverage.csv) and [reports/t4-final/jacoco-coverage.xml](reports/t4-final/jacoco-coverage.xml); CI: [reports/ci/pr44-d0bdd3e/site/jacoco/](reports/ci/pr44-d0bdd3e/site/jacoco/jacoco.csv). Iteration 1 (91.01%, 162 of 178 branches): [reports/jacoco-coverage.csv](reports/jacoco-coverage.csv) and [reports/jacoco-coverage.xml](reports/jacoco-coverage.xml). The HTML report is regenerated at `study-mate/target/site/jacoco/index.html`.

### Bugs found by the tests and fixed
- `POST /api/join` had two `@RequestBody` parameters and failed over real HTTP; it now takes a `JoinGroupRequest`.
- `GET /api/find` read `studentId` from a request body; it is now a query parameter.
- `joinGroup` never saved the new membership; it now calls `save`.
- Joining twice returned `400`; it is now an idempotent `200`.
- `POST /api/` crashed on every call (Hibernate could not save a `@MapsId` entity with a preset id); the service now attaches the student and saves a managed entity.
- Missing students or preferences on `POST /api/`, `PUT /api/{id}`, and `GET /api/{id}` returned `500`; they now return `404`.
- The local H2 seed did not advance the id counters, so registering a student or creating a group on the demo database failed with a primary-key error; the seed now restarts the counters.

### Create Study Group testing (Iteration 2)

#### Unit partitions

The [service tests](study-mate/src/test/java/com/studymate/service/StudyGroupCreationTests.java) call `createStudyGroup()` with shared fixtures. B marks a boundary value. Cases that share a parameterized test use the input in the fourth column to identify the individual invocation.

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| G-U01 | Missing request | Invalid | `null` | Reject before lookup or save | `rejectsNullRequestWithoutLookingUpStudentOrSaving` |
| G-U02 | Missing or nonpositive creator ID | Invalid | `null`, −1, 0 (B) | Reject before lookup or save | `rejectsMissingOrNonpositiveCreatorId` |
| G-U03 | Unknown creator | Invalid | ID 7 with no matching record | Report missing student and skip save | `rejectsUnknownCreatorWithoutSaving` |
| G-U04 | Incomplete creator profile | Invalid | Blank school or null student identifier | Reject and skip save | `rejectsCreatorWithoutRequiredProfileInformation` |
| G-U05 | Missing name or course | Invalid | Null or blank text | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U06 | Missing or undersized capacity | Invalid | Null or 1 (B: below minimum) | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U07 | Minimum capacity | Valid | 2 (B) | Save group with capacity 2 | `acceptsMinimumCapacityAdjacentTimesAndSameTimesOnDifferentDays` |
| G-U08 | Supported meeting mode | Valid | ONLINE, IN_PERSON, HYBRID with surrounding spaces; capacity 4 | Trim text, save group with creator as first member and recruiting open | `createsGroupWithServerDefaultsAndReturnsRepositoryResult` |
| G-U09 | Unsupported or missing mode | Invalid | Null, blank, ANY | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U10 | Missing or incomplete schedule | Invalid | Null or empty list (B: zero slots), null slot, missing day/start/end | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U11 | Nonpositive slot duration | Invalid | 14:00–14:00 (B), 16:00–14:00 | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U12 | Same-day overlap | Invalid | Partial overlap in either direction, containing interval, identical slots | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U13 | Compatible time slots | Valid | Monday slots touch at 16:00 (B); Tuesday repeats Monday's hours | Retain all three slots | `acceptsMinimumCapacityAdjacentTimesAndSameTimesOnDifferentDays` |
| G-U14 | Invalid study styles | Invalid | Null or empty list, null or blank entry, duplicate after trimming | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U15 | Mutable request data | Valid | Edit original schedule and clear both input lists after creation | Group retains original schedules and styles | `savedGroupDoesNotShareMutableScheduleOrStyleDataWithRequest` |
| G-U16 | Repeated creation | Valid | Same request twice | Save two distinct groups | `repeatedRequestsSaveTwoFreshGroups` |
| G-U17 | Storage failure | Valid input | Repository throws on save | Propagate failure | `propagatesDatabaseFailureInsteadOfReportingSuccess` |
| G-U18 | Capacity immediately above minimum | Valid | 3 (B) | Save group with capacity 3 | `acceptsCapacityOneAboveMinimum` |
| G-U19 | Registered creator at or just above the minimum positive ID | Valid | 1 (B: minimum), 2 (B: one above) | Save group with the creator as its first member | `acceptsRegisteredCreatorAtPositiveIdBoundary` |

#### API partitions for `POST /api/groups`

G-A01 through G-A09 exercise the [HTTP controller](study-mate/src/test/java/com/studymate/controller/StudyGroupCreationApiTests.java). The [live HTTP tests](study-mate/src/test/java/com/studymate/api/LiveStudyMateApiTests.java) check persistence and read-back. G-A11 uses [MockMvc and H2](study-mate/src/test/java/com/studymate/FindJoinIntegrationTest.java) to exercise the controller, services, and repositories together.

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| G-A01 | Valid authenticated request | Valid | Registered key, existing creator, complete group | 200 with saved group | `bindsJsonCallsServiceAndReturnsSavedGroup` |
| G-A02 | Missing key | Invalid | Header omitted | 401; skip creation | `rejectsMissingKeyBeforeCallingService` |
| G-A03 | Blank key | Invalid | Empty string or one space | 401; skip creation | `rejectsBlankKeyBeforeCallingValidator` |
| G-A04 | Unknown key | Invalid | `invalid-key` | 401; skip creation | `rejectsKeyWhenValidatorReturnsFalse` |
| G-A05 | Unknown creator | Invalid | Valid key; creator lookup fails | 404 with error | `mapsMissingStudentToNotFound` |
| G-A06 | Invalid group fields | Invalid | Service reports capacity below minimum | 400 with validation error | `mapsInvalidGroupToBadRequest` |
| G-A07 | Unreadable body | Invalid | Empty body, invalid JSON, array, bad ID/day/time | 400 before creation | `rejectsMissingOrMalformedJsonBeforeCallingService` |
| G-A08 | Unexpected JSON field | Invalid | Server-owned field or misspelling such as `studySytles` | 400 before creation | `rejectsForbiddenOrMisspelledJsonFields` |
| G-A09 | Unsupported media type | Invalid | `text/plain` | 415 before creation | `rejectsUnsupportedContentType` |
| G-A10 | Read after creation | Valid | Create group, then find with matching preference | Find response includes created group | `createdGroupIsReturnedByMatchingEndpoint` |
| G-A11 | Two clients share persisted group data | Valid | Owner creates; second student with a distinct API key searches | 200; returned group ID equals the ID from creation | `findReturnsGroupCreatedThroughApi` |

### Leave Study Group testing (Iteration 2)

| Test class (under `study-mate/src/test/java/com/studymate/`) | Level | Scope and dependencies |
|---|---|---|
| `service/LeaveGroupServiceTest.java` | Unit + class | Real `StudyGroupService` with a Mockito `StudyGroupRepository` whose `save` returns its argument. `@Nested` groups for `isMember`, `leaveGroup`, and a class test (`JoinAndLeaveTogether`) that chains `joinGroup`, `isMember`, `canJoin`, and `leaveGroup`. Boundaries use `@ParameterizedTest`. |
| `service/StudyGroupServiceTest.java` (end of file) | Unit | The five original iteration 1 `leaveGroup` tests. They overlap with `LG-1`, `LG-4`, `LG-5`, and `LG-6` and are kept as is. |
| `controller/LeaveStudyGroupControllerTest.java` | API (mocked) | Calls `ApiController.leaveStudyGroup` directly with every service mocked; checks each status code and that nothing is removed on a rejected call. |
| `LeaveGroupIntegrationTest.java` | Internal integration | MockMvc + H2, no mocks. Integrates `ApiController`, `StudyMateApiService`, `StudentService`, `StudyGroupService`, the JPA repositories, Jackson binding, and H2. Students, groups, and memberships are created through `POST /api/students`, `POST /api/groups`, and `POST /api/join`. Every test reads the group back from the database after clearing the persistence context. |
| `api/PostgresStudyMateApiIt.java` (`registrationJoinAndLeaveCommitOverHttp`) | External integration | Real HTTP against PostgreSQL. Two students with different keys: the owner's attempt to remove the member is `403`, the member leaves twice (`200`, idempotent), and SQL confirms only the owner remains. |

#### Unit partitions

**`StudyGroupService.isMember(student, group)`**

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `LM-1` | Group has no members | Valid | `[]` (B: 0 members) | `false` | `LeaveGroupServiceTest.IsMember.emptyGroupIsNotMember` |
| `LM-2` | Student is the only member | Valid | `[zf2389]` (B: 1 member) | `true` | `LeaveGroupServiceTest.IsMember.onlyMemberIsMember` |
| `LM-3` | Student is one of several members | Valid | `[hk3382, x1, zf2389]` (last position) | `true` | `LeaveGroupServiceTest.IsMember.lastOfSeveralIsMember` |
| `LM-4` | Only other students | Valid | `[hk3382, x1]` | `false` | `LeaveGroupServiceTest.IsMember.otherMembersOnlyIsNotMember` |
| `LM-5` | Near-match id (case, whitespace, prefix) | Invalid | `ZF2389`, `zf2389 `, ` zf2389`, `zf238` (B) | `false`; ids are compared exactly | `LeaveGroupServiceTest.IsMember.nearMatchIsNotMember` |

**`StudyGroupService.leaveGroup(student, group)`**

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `LG-1` | Member leaves | Valid | Group size before: 1 (B), 2 (B), 4 = max (B) | Id removed, `numMembers` − 1, saved once | `LeaveGroupServiceTest.LeaveGroup.memberLeavesAtSizeBoundaries`; `StudyGroupServiceTest.leaveGroupRemovesMemberDecrementsCountAndSaves` |
| `LG-2` | Leaver at any list position | Valid | Index 0 (B), 1, 2 = last (B) | Others kept in order | `LeaveGroupServiceTest.LeaveGroup.positionInListDoesNotMatter` |
| `LG-3` | Last member leaves | Valid | 1 → 0 members (B) | Group kept and saved with 0 members, never deleted | `LeaveGroupServiceTest.LeaveGroup.lastMemberLeavesGroupIsKeptEmpty` |
| `LG-4` | Student is not a member | Valid (no-op) | 0 (B), 1, 3 other members | Same object returned, unchanged, not saved | `LeaveGroupServiceTest.LeaveGroup.notMemberChangesNothing`; `StudyGroupServiceTest.leaveGroupWhenNotMemberChangesNothingAndDoesNotSave` |
| `LG-5` | `numMembers` out of step with `memberIds` (legacy data, duplicate ids) | Invalid | (count, copies) = (0,1) (B below), (1,2), (2,2) (B at), (3,2), (5,1) | Every copy removed; count drops by copies removed, never below 0 | `LeaveGroupServiceTest.LeaveGroup.countNeverNegative`; `StudyGroupServiceTest.leaveGroupRemovesDuplicateEntriesForSameStudent`, `leaveGroupNeverDropsMemberCountBelowZero` |
| `LG-6` | Recruiting flag | Valid | `true`, `false` | Flag unchanged | `LeaveGroupServiceTest.LeaveGroup.recruitingFlagUnchanged`; `StudyGroupServiceTest.leaveGroupKeepsRecruitingFlagUnchanged` |
| `LG-7` | Other members present | Valid | `[hk3382, zf2389, x1]` | Only `zf2389` removed | `LeaveGroupServiceTest.LeaveGroup.otherMembersAreUntouched` |

**Class test: `StudyGroupService` join and leave together**

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `LC-1` | Leave from a full group frees a seat | Valid | 2 of 2 (B: at max) → 1 of 2 → 2 of 2 | `canJoin` false → true after leave → false after a newcomer joins | `LeaveGroupServiceTest.JoinAndLeaveTogether.leavingFullGroupFreesSeat` |
| `LC-2` | Join, leave, leave again | Valid | 1 → 2 → 1 → 1 | Original state restored; 2 saves (no save on the repeat) | `LeaveGroupServiceTest.JoinAndLeaveTogether.joinThenLeaveTwiceRestoresOriginalState` |

#### API partitions: `POST /api/leave`

Checks run in this order: key (`401`) → body (`400`) → lookup (`404`) → key owner (`403`) → membership. The mocked column is `LeaveStudyGroupControllerTest`; the real-class column is `LeaveGroupIntegrationTest` unless noted.

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `L1` | Unknown or blank `X-API-KEY` | Invalid | `not-a-real-key`, `""` (B); bad key + no body | `401`, nothing changes | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.invalidApiKeyReturnsUnauthorized`, `invalidApiKeyWinsOverMissingBody`; `LeaveGroupIntegrationTest.Rejected.unknownKeyReturnsUnauthorized`, `blankKeyReturnsUnauthorized` |
| `L2` | No `X-API-KEY` header | Invalid | header omitted | `400` (Spring) | `LeaveGroupIntegrationTest.Rejected.missingKeyHeaderReturnsBadRequest` |
| `L3a` | Missing body | Invalid | no body / `""` | `400`, no lookup | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.nullBodyReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` (`""`) |
| `L3b` | Missing `studentId` | Invalid | `{"groupId":1}` | `400`, no lookup | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.missingStudentIdReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` |
| `L3c` | Missing `groupId` | Invalid | `{"studentId":1}` | `400`, no lookup | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.missingGroupIdReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` |
| `L3d` | Both ids missing | Invalid | `{}` | `400` | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.bothIdsMissingReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` |
| `L3e` | Unreadable body | Invalid | `{`, `"studentId":"abc"`, `[]` | `400` (Spring) | `LeaveGroupIntegrationTest.Rejected.unreadableBodyReturnsBadRequest` |
| `L4` | Unknown student id | Invalid | `-1`, `0` (B below first id), newest + 1 (B), `Long.MAX_VALUE` (B) | `404`, nothing removed | `LeaveStudyGroupControllerTest.LookupAndOwnership.unknownStudentReturnsNotFound`; `LeaveGroupIntegrationTest.LookupAndOwnership.unknownStudentReturnsNotFound`, `studentIdJustAboveNewestReturnsNotFound` |
| `L5` | Unknown group id | Invalid | `-1`, `0`, newest + 1 (B), `Long.MAX_VALUE` (B) | `404`, nothing removed | `LeaveStudyGroupControllerTest.LookupAndOwnership.unknownGroupReturnsNotFound`; `LeaveGroupIntegrationTest.LookupAndOwnership.unknownGroupReturnsNotFound` |
| `L6` | Valid key of a different student (two clients) | Invalid | owner's key, member's `studentId` | `403`, member still in group | `LeaveStudyGroupControllerTest.LookupAndOwnership.anotherStudentsKeyReturnsForbidden`; `LeaveGroupIntegrationTest.LookupAndOwnership.ownerCannotRemoveAnotherStudent`; `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `L7` | Not a member (never joined, or repeat leave) | Valid (idempotent) | outsider; second leave | `200`, group unchanged, no write | `LeaveStudyGroupControllerTest.Accepted.notMemberIsIdempotentAndReturnsOk`; `LeaveGroupIntegrationTest.Accepted.repeatLeaveIsIdempotent`, `neverJoinedReturnsGroupUnchanged`; `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `L8` | Member leaves (two clients, persistence) | Valid | 2 → 1 members; 3 of 3 (B: full) → 2 | `200` with updated group; stored row matches; the owner's next request sees the change; a freed seat can be joined | `LeaveStudyGroupControllerTest.Accepted.memberLeavesAndReturnsOk`; `LeaveGroupIntegrationTest.Accepted.memberLeavesAndOtherClientSeesIt`, `leavingFullGroupFreesSeat`; `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `L9` | Wrong content type | Invalid | `text/plain` | `415` | `LeaveGroupIntegrationTest.Rejected.nonJsonContentTypeReturnsUnsupportedMediaType` |
| `L10` | Last member leaves | Valid | 1 → 0 members (B) | `200`, `numMembers` 0, group kept | `LeaveGroupIntegrationTest.Accepted.lastMemberLeavesGroupIsKept` |

#### Leave defects

The iteration 2 partition and boundary tests found no new defects in `POST /api/leave`; all 70 leave tests passed on the first run. The two leave-related fixes came from iteration 1: membership changes now call `save`, which was the join bug and is now checked by `LG-1`, and repeated calls are idempotent (`L7`).

---

### Register Student testing (Iteration 2)

| Test class | Scope and dependencies |
|---|---|
| `StudentServiceTest` | JUnit unit and class tests run the real service with a shared `Student` fixture and a Mockito repository. They isolate validation, lookup, duplicate detection, key generation and retry, and save behavior. |
| `ApiControllerTest` | JUnit controller class tests pass a real request DTO to the controller with mocked services. They capture the mapped student and verify the complete response DTO and error mappings. |
| `RegisterStudentIntegrationTest` | MockMvc API and internal integration tests use real JSON binding, controller, service, JPA repository, and H2. Each test rolls back its transaction. |
| `LiveStudyMateApiTests` | Real HTTP to a random-port server with H2. Shared setup resets and seeds records. Two independent clients submit distinct IDs concurrently using the same email. Both return `201` with distinct IDs and keys. A later transaction reads the committed rows; a duplicate retry returns `409` and preserves the original row. |
| `PostgresStudyMateApiIt` | External integration uses real HTTP, JPA, PostgreSQL, and JDBC assertions in a disposable schema. It reruns the live H2 scenarios against PostgreSQL and adds database-specific cases. `registrationJoinAndLeaveCommitOverHttp` uses both issued keys in subsequent API calls. The suite drops its schema afterward. |

#### Equivalence partitions and boundaries

The `RS-01`–`RS-05` text-field rows apply independently to `studentId`, `name`, `email`, `school`, and `major`. Except in whole-body cases, tests vary one input while keeping the others valid.

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `RS-01` | Text with valid content, including a single character, surrounding whitespace, and an email without a required format | `201`; supplied values are returned | `RegisterStudentIntegrationTest.registerStudentSuccess`, `registerStudentAcceptsNonBlankTextWithoutFormattingRules` |
| `RS-02` | Text missing, explicit null, empty (length 0), or whitespace-only | Plain-text `400`; no row | `RegisterStudentIntegrationTest.registerStudentWithInvalidTextField`; `StudentServiceTest.registerStudentWithInvalidTextField` covers null, empty, and whitespace without a repository call |
| `RS-03` | Text supplied as an array | Spring binding `400`; no row | `RegisterStudentIntegrationTest.registerStudentWithUnbindableTextField` |
| `RS-04` | Text at 254, 255, and 256 characters | `201`, `201`, `400` respectively; overflow saves no row | `PostgresStudyMateApiIt.registrationAtPostgresTextColumnBoundaries`; `StudentServiceTest.registerStudentWithInvalidTextField` covers overflow before any repository call |
| `RS-05` | `name` at 255 and 256 supplementary Unicode code points | `201` and `400` respectively | `PostgresStudyMateApiIt.registrationCountsUnicodeCodePointsAtTextBoundary` |
| `RS-06` | Unused ID, registered ID, and concurrent requests for the same unused ID | `201`, `409`, and one `201` plus one `409` with one committed row | `StudentServiceTest.registerStudentSuccess`, `registerStudentWithDuplicateId`; `RegisterStudentIntegrationTest.registerStudentDuplicateId`; `PostgresStudyMateApiIt.concurrentRegistrationsOfSameIdReturnCreatedAndConflict` |
| `RS-07` | Distinct IDs, shared email, simultaneous independent clients | Both `201` with distinct UUIDs and committed rows; a retry returns `409` | `LiveStudyMateApiTests.independentClientsRegisterConcurrentlyAndCommitDistinctKeys` (H2 and PostgreSQL) |
| `RS-08` | `year` at 1, 2, and `Integer.MAX_VALUE` | Accepted and echoed | `StudentServiceTest.registerStudentSuccess`; `RegisterStudentIntegrationTest.registerStudentSuccess` |
| `RS-09` | `year` at `Integer.MIN_VALUE`, −1, and 0; omitted JSON `year` | Service rejects non-positive values. Omitted JSON `year` defaults to 0. | `StudentServiceTest.registerStudentWithNonPositiveYear`; `RegisterStudentIntegrationTest.registerStudentWithNonPositiveYear`, `registerStudentWithMissingYear` |
| `RS-10` | `year` explicitly null, nonnumeric, or immediately outside either signed 32-bit boundary | Spring binding `400`; no row | `RegisterStudentIntegrationTest.registerStudentWithUnbindableYear` |
| `RS-11` | Null service argument; absent, JSON null, malformed, or array request body | Service rejects null; Spring rejects unreadable HTTP input with `400` | `StudentServiceTest.registerStudentWithNullStudent`; `RegisterStudentIntegrationTest.registerStudentWithUnreadableBody` |
| `RS-12` | JSON content type with no API key; body with missing or plain-text content type | JSON succeeds for valid data; unsupported media returns `415` with no row | `RegisterStudentIntegrationTest.registerStudentSuccess`, `registerStudentRejectsUnsupportedContentType` |
| `RS-13` | Generated key unused or already present; lookup ID found or missing | Save a UUID v4; retry on key collision; lookup returns a student or null | `StudentServiceTest.registerStudentSuccess`, `registerStudentRetriesWhenGeneratedKeyAlreadyExists`, `findStudentByIdReturnsStoredStudent`, `findStudentByIdReturnsNullForUnknownId` |
| `RS-14` | Controller receives a saved student, a validation error, or a duplicate error | Full JSON mapping with `201`, validation `400`, or duplicate `409` | `ApiControllerTest.registerStudentSuccessReturnsCreated`, `registerStudentWithInvalidInformationReturnsBadRequest`, `registerStudentWithDuplicateIdReturnsConflict` |
| `RS-15` | Database rejects an unrelated unique constraint | `500`; no second row | `PostgresStudyMateApiIt.registrationDoesNotTranslateUnrelatedUniqueConstraint` |

#### Registration defects and verification

- **Concurrent duplicate.** In a PostgreSQL transaction, hold a `SHARE` lock on `student`, submit the same ID twice, wait until both inserts request a blocked `RowExclusiveLock`, and release the lock. Both requests passed the pre-insert lookup and one insert failed with SQLSTATE `23505`. The old handler returned `500` for the loser. The service now identifies the violated single-column `student_id` unique constraint and uses the established `409` response. The same-ID and unrelated-constraint tests above reproduce both decisions.
- **Column overflow.** Submit 254, 255, then 256 characters for each text field using distinct IDs. The old validation checked only blank values. PostgreSQL rejected overflow with SQLSTATE `22001`, which became `500`. The service now checks Unicode code-point length before persistence and returns `400 Invalid student information`. The PostgreSQL boundary tests confirm acceptance below and at the limit and zero inserts above it.
- **Analysis.** Both defects were discovered through PostgreSQL integration tests. Checkstyle and PMD reported zero violations. See the [pre-fix reproduction](reports/register-student-t4/reproduction.txt) and [clean verification results](reports/register-student-t4/verification.txt).

### Find / Join Study Group testing (Iteration 2)

| Test class | Scope and dependencies |
|---|---|
| `MatchingServiceTest` | JUnit unit tests of each scoring helper in the nested `GetScoresEquivalentPartition` classes, plus class tests of `findCompatibleStudyGroups`. The real `MatchingService` runs with a Mockito `StudyGroupService`. |
| `StudyGroupServiceTest` | JUnit unit tests of `canJoin` and `joinGroup` on the real service with a Mockito `StudyGroupRepository`. |
| `ApiControllerTest` | Controller class tests of `GET /api/find` and `POST /api/join` with all services mocked. They check status codes and response bodies for each partition. |
| `FindJoinIntegrationTest` | MockMvc internal integration tests with the real controller, services, JPA repositories, and H2. Students, preferences, and groups are created through the real HTTP endpoints. |
| `LiveStudyMateApiTests` | Real HTTP to a random-port server with H2. Covers `GET /api/find` with real classes. |
| `PostgresStudyMateApiIt` | Inherits `LiveStudyMateApiTests`, so the find scenarios also run against PostgreSQL. `registrationJoinAndLeaveCommitOverHttp` joins over HTTP and checks the committed membership with SQL. |
| `ConcurrentJoinApiTests` | Multiple clients and persistence. Real HTTP to a random-port server with its own H2 database. Each client registers its own student and key, the join requests are released together from separate threads, and the committed group row is read back from the database afterwards. |

#### Unit test partitions

`MatchingServiceTest.getScores` is the class test for `MatchingService`. It calls `findCompatibleStudyGroups` with five candidates, which exercises `getScores`, `isAlreadyFulled`, and every scoring helper together, and checks that only the top three are returned in score order (`ASE Warriors`, `Mockito Masters`, `Spring Boot Squad`).

**`MatchingService.isAlreadyFulled(currMembers, maxMembers)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MF-1` | Members below max (0 of 1) | `false`; group can be recommended | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`0, 1`) |
| `MF-2` | Members at max (1 of 1) | `true`; group excluded | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`1, 1`) |
| `MF-3` | Members above max (2 of 1) | `true`; group excluded | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`2, 1`) |
| `MF-4` | Invalid capacity (0 of 0) | `true`; never offered | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`0, 0`) |

**`MatchingService.getSizeScore(preferredSize, groupMaxMembers)`** (preferred size 4)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MS-1` | Max at least 2 below preferred (2) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 2`) |
| `MS-2` | Max 1 below preferred (3) | `20` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 3`) |
| `MS-3` | Max equal to preferred (4) | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 4`) |
| `MS-4` | Max 1 above preferred (5) | `20` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 5`) |
| `MS-5` | Max at least 2 above preferred (6) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 6`) |
| `MS-6` | Smallest valid size on both sides (1, 1) | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`1, 1`) |
| `MS-7` | Invalid: preferred size or group max not positive (0, −1) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`0, 1`), (`-1, 0`), (`1, 0`), (`4, -1`) |

**`MatchingService.getStyleScore(preferredStyles, groupStyles)`** (preferred `[collaborative, focused]`)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MY-1` | Group shares all preferred styles | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.allShared` |
| `MY-2` | Group shares some preferred styles | `20` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.someShared` |
| `MY-3` | Group shares no preferred style | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.noneShared` |
| `MY-4` | Invalid: student lists no style (`[]`) | `0` (was `25` — bug, see below) | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.emptyStudentStylesScoreZero` |
| `MY-5` | Invalid: either list is `null` | `0`, no exception | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.nullStylesScoreZero` |
| `MY-6` | Group lists no style (`[]`) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.emptyGroupStylesScoreZero` |

**`MatchingService.getOverlapMinutes(preferredSlots, groupSlots)`** (student slot Monday 14:00–16:00)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MO-1` | Different day (Tuesday 14:00–16:00) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.differentDay` |
| `MO-2` | Same day, slots only touch (Monday 16:00–18:00) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.sameDayTouching` |
| `MO-3` | Partial overlap (Monday 15:00–17:00) | `60` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.partialOverlap` |
| `MO-4` | Group slot inside student slot (Monday 14:30–15:30) | `60` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.containedOverlap` |
| `MO-5` | Several overlapping slots (Monday and Thursday, 60 minutes each) | `120`; overlaps are summed | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.severalSlotsSummed` |
| `MO-6` | Either side has no slots (`[]`) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.emptySlotListsOverlapZero` |
| `MO-7` | Invalid: either list is `null` | `0`, no exception | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.nullSlotListsOverlapZero` |
| `MO-8` | Invalid: group slot ends before it starts (16:00–14:00) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.invertedSlotOverlapsZero` |
| `MO-9` | Boundary: overlap of exactly 1 minute (15:59–17:00) | `1` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.oneMinuteOverlap` |
| `MO-10` | Invalid: a `null` slot, or a slot with no day or no start time (SA-03) | Skipped; the valid slots still count (`60`) | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.incompleteSlotsAreSkipped` |

**`MatchingService.getTimeScore(overlapMinutes)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MT-1` | No overlap (0) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`0`) |
| `MT-2` | 0 < minutes < 60 (1, 59) | `15` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`1`, `59`) |
| `MT-3` | 60 ≤ minutes < 120 (60, 61, 119) | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`60`, `61`, `119`) |
| `MT-4` | minutes ≥ 120 (120, 121) | `30` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`120`, `121`) |
| `MT-5` | Invalid: negative minutes (−1) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`-1`) |

**`MatchingService.getScores(student, candidates)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MG-1` | Full group (2 of 2) | Not in the score map | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.fullGroupExcludedAndOpenGroupScored` |
| `MG-2` | Open group (1 of 4) with matching size, styles, and a 2-hour slot | Scored `25 + 25 + 30 = 80` | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.fullGroupExcludedAndOpenGroupScored` |
| `MG-3` | No candidates | Empty map | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.noCandidatesGivesEmptyMap` |
| `MG-4` | Invalid: preference with no styles and no times | Scored on size only (`25`) | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.emptyPreferenceIsScoredOnSizeOnly` |

**`MatchingService.findCompatibleStudyGroups(student)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `M1` | 0 candidates | Empty list | `MatchingServiceTest.findCompatibleStudyGroupsWithDoesNotMatchBasicCriteria`; `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithZeroMatch` |
| `M2` | Fewer than 3 candidates (1, 2) | All candidates returned | `MatchingServiceTest.findCompatibleStudyGroups`; `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithOneMatch` |
| `M3` | More than 3 candidates (5) | Top 3 returned in score order | `MatchingServiceTest.getScores` (class test); `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithMoreThanThreeMatches` |
| `M4` | Exactly 3 candidates | All 3 returned | `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithThreeMatches` |

**`StudyGroupService.canJoin(group)`** (max members 5)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `CJ-1` | 4 of 5, recruiting | `true` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 4, true`); `StudyGroupServiceTest.canJoinWhenSpaceAvailableAndRecruiting` |
| `CJ-2` | 5 of 5, recruiting | `false` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 5, true`); `StudyGroupServiceTest.canJoinWhenGroupIsFull` |
| `CJ-3` | 6 of 5, recruiting | `false` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 6, true`) |
| `CJ-4` | 4 of 5, not recruiting | `false` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 4, false`); `StudyGroupServiceTest.canJoinWhenNotRecruiting` |

**`StudyGroupService.joinGroup(student, group)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `JG-1` | New student joins a group | Student ID added to `memberIds`, `numMembers` + 1, group saved once | `StudyGroupServiceTest.joinGroup` |

**`StudyGroupService.joinGroupAtomically(student, groupId)`** (used by `POST /api/join`)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `JG-2` | Seat reserved, new student | Student ID added to `memberIds`; `numMembers` + 1 comes from the atomic `UPDATE`; group saved once | `StudyGroupServiceTest.JoinGroupAtomic.seatReservedAddsMemberAndSaves` |
| `JG-3` | No seat left when the `UPDATE` runs (full, not recruiting, or missing) | `null`; nothing read or saved | `StudyGroupServiceTest.JoinGroupAtomic.noSeatLeftReturnsNullAndSavesNothing` |
| `JG-4` | Seat reserved, but the same student got in first through a concurrent request | Seat given back; no duplicate ID | `StudyGroupServiceTest.JoinGroupAtomic.concurrentDuplicateJoinGivesSeatBack` |

#### API partitions

Each row lists the `ApiControllerTest` method (mocked services) and, where one exists, the test that runs the same case with real classes.

**`GET /api/find`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `F1` | Invalid API key | `401` | `ApiControllerTest.findCompatibleStudyGroupsWithInvalidApiKeyReturnsUnauthorized`; `FindJoinIntegrationTest.Find.findReturnUnauthorized` |
| `F2` | Unknown student, including boundaries `0` and `-1` (below the smallest id, 1) and `Long.MAX_VALUE` | `404` | `ApiControllerTest.findCompatibleStudyGroupsWithNonExistentStudentReturnsNotFound`; `FindJoinIntegrationTest.Find.findReturnNotFound`, `findWithNonPositiveStudentIdReturnsNotFound`; `LiveStudyMateApiTests.matchingRejectsUnknownStudentsAndStudentsWithoutPreferences` |
| `F3` | Student without a preference | `400` | `ApiControllerTest.findCompatibleStudyGroupsWithoutPreferenceReturnsBadRequest`; `FindJoinIntegrationTest.Find.findReturnBadRequest`; `LiveStudyMateApiTests.matchingRejectsUnknownStudentsAndStudentsWithoutPreferences` |
| `F4` | No compatible group | `200` with `[]` | `ApiControllerTest.findCompatibleStudyGroupsWithNoCompatibleGroupsReturnsEmptyList`; `LiveStudyMateApiTests.matchingReturnsEmptyListWhenNoGroupsExist`, `matchingExcludesDifferentCoursesModesSchoolsClosedAndFullGroups` |
| `F5` | At least one compatible group | `200` with the ranked list | `ApiControllerTest.findCompatibleStudyGroupsSuccessReturnsRankedMatches`; `FindJoinIntegrationTest.Find.findReturnsGroupCreatedThroughApi`; `LiveStudyMateApiTests.createdGroupIsReturnedByMatchingEndpoint`, `matchingReturnsOnlyTopThreeGroupsInScoreOrder` |
| `F6` | Missing `X-API-KEY` header | `400` from Spring before the handler | `FindJoinIntegrationTest.Find.findWithoutApiKeyHeaderReturnsBadRequest` |
| `F7` | Non-numeric `studentId` | `400` from Spring before the handler | `FindJoinIntegrationTest.Find.findWithNonNumericStudentIdReturnsBadRequest` |
| `F8` | Valid key of a different student (two clients) | `403`; matching never runs; the owner's own key still gets `200` | `ApiControllerTest.findCompatibleStudyGroupsWithAnotherStudentsKeyReturnsForbidden`; `FindJoinIntegrationTest.Find.findForAnotherStudentReturnsForbidden` |

`LiveStudyMateApiTests` already covers `F2`–`F5` with real classes, and `PostgresStudyMateApiIt` reruns those tests against PostgreSQL.

**`POST /api/join`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `J1` | Invalid API key | `401` | `ApiControllerTest.joinStudyGroupWithInvalidApiKeyReturnsUnauthorized`; `FindJoinIntegrationTest.Join.joinWithoutValidApiKey` |
| `J2` | Unknown student, including boundaries `0` and `-1` | `400` | `ApiControllerTest.joinStudyGroupWithNonExistentStudentReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithNonExistStudentId`, `joinWithNonPositiveIdsReturnsBadRequest` |
| `J3` | Unknown group, including boundaries `0` and `-1` | `400` | `ApiControllerTest.joinStudyGroupWithNonExistentGroupReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithNonExistGroupId`, `joinWithNonPositiveIdsReturnsBadRequest` |
| `J4` | Student already a member | `200`; idempotent, no duplicate member | `ApiControllerTest.joinStudyGroupWhenAlreadyMemberIsIdempotentAndReturnsOk`; `FindJoinIntegrationTest.Join.joinGroupAndIsAlreadyMember` |
| `J5` | Group cannot be joined (full or not recruiting). Boundary: max 3 with 2 members accepts one more (at max, `200`), then rejects the next (above max, `400`) | `400` | `ApiControllerTest.joinStudyGroupWhenGroupFullReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinGroupNotAvailableGroupSize` (full), `joinFillsLastSeatThenRejects` (below/at/above max). The not-recruiting case is covered by `CJ-4` and `JG-3`. |
| `J6` | Valid join | `200`; member added and saved | `ApiControllerTest.joinStudyGroupSuccessAddsMemberAndReturnsOk`; `FindJoinIntegrationTest.Join.joinGroupAndIsAlreadyMember` and `joinGroupNotAvailableGroupSize` (first join); `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `J7` | Valid key of a different student (two clients) | `403`; group unchanged; the owner's own key still gets `200` | `ApiControllerTest.joinStudyGroupWithAnotherStudentsKeyReturnsForbidden`; `FindJoinIntegrationTest.Join.joinWithAnotherStudentsKeyReturnsForbidden` |
| `J8a` | Missing request body | `400` | `ApiControllerTest.joinStudyGroupWithMissingBodyReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithoutRequest` |
| `J8b` | Missing `studentId` | `400` before any database lookup | `ApiControllerTest.joinStudyGroupWithMissingStudentIdReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithoutStudentId` |
| `J8c` | Missing `groupId` | `400` before any database lookup | `ApiControllerTest.joinStudyGroupWithMissingGroupIdReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithoutGroupId` |
| `J9` | Seat was free at the check but taken by another client before the update | `400` | `ApiControllerTest.joinStudyGroupWhenLastSeatTakenConcurrentlyReturnsBadRequest` |
| `J10` | Six clients, each with its own key, race for the last seat of a group (max 2) | Exactly one `200`, five `400`; the committed row has 2 members | `ConcurrentJoinApiTests.manyClientsRaceForLastSeatAndOnlyOneWins` |
| `J11` | One client sends the same join four times at once | All `200`; the student is stored once and `numMembers` rises by 1 | `ConcurrentJoinApiTests.sameClientJoiningConcurrentlyIsStoredOnce` |

#### Internal integration tests

`FindJoinIntegrationTest` runs `ApiController`, the services (`StudentService`, `PreferenceService`, `StudyGroupService`, `MatchingService`, `StudyMateApiService`), the JPA repositories, and H2 together with no mocks. It reuses the `ApiControllerTest` scenarios (`F1`–`F8`, `J1`–`J8c`) with the mocks replaced by real classes, and creates every student, preference, and group through the real endpoints. `ConcurrentJoinApiTests` adds `J10`–`J11` over real HTTP and integrates the atomic seat `UPDATE` in `StudyGroupRepository` with the database's row locking. Find is also covered against real PostgreSQL through `PostgresStudyMateApiIt`, which inherits the `LiveStudyMateApiTests` find scenarios.

#### Find/join defects and verification

- **Over-capacity groups recommended.** `isAlreadyFulled` compared `currMembers == maxMembers`, so a group with more members than its maximum was not treated as full and was still recommended. The boundary case for members above max (`MF-3`) found it. The method now uses `>=`.
- **Missing join ids returned `500`.** `POST /api/join` with a missing `studentId` or `groupId` passed `null` to `findById` and returned `500`. The controller now returns `400` before any database lookup, and a missing body is also `400` (`@RequestBody(required = false)`). Found by `J8a`–`J8c`.
- **Concurrent joins overfilled a group.** `joinGroup` read the group, checked capacity, and saved it, with nothing stopping two requests from passing the check together. Against the old code, `J10` showed five of six clients getting `200` for a group with one open seat. The endpoint now calls `StudyGroupService.joinGroupAtomically`, which takes the seat with a single conditional `UPDATE` (`StudyGroupRepository.reserveSeat`) inside a transaction, so only one client wins. `J11` checks that the same student racing itself is still stored once.
- **Any valid key could act for any student.** `GET /api/find` and `POST /api/join` only checked that the key existed, so one client could read another student's matches or add another student to a group. Both now return `403` unless the key belongs to the student in the request, like `POST /api/leave`. Found by `F8` and `J7`.
- **Students with no study style scored full style points.** `getStyleScore` returned `25` when the student listed no style, because `0` shared equals `0` preferred, so an empty preference outranked real matches. A null list threw an exception (a `500` from `/api/find`). Both now score `0`. Found by `MY-4`, `MY-5`, and `MG-4`.
- **Incomplete time slots crashed matching (static analysis SA-03).** Preferences store time slots as sent, and `getOverlapMinutes` dereferenced the start and end times of every slot on a matching day, so a slot with a missing time made `GET /api/find` fail. Incomplete slots are now skipped. Checked by `MO-10`.

## 7. Manual End-to-End Verification (against real Postgres/Supabase)

This check was run on the `harry/matching` branch before the other components were merged.
Beyond the automated suite, `/api/find` and `/api/join` were manually run against the team's actual Supabase-hosted PostgreSQL instance (not just the H2 test database) to confirm real persistence:
- Confirmed the Supabase schema's column names (`year`, `day`) match the JPA entity mappings exactly.
- Found and fixed a pre-existing schema bug: `preference_available_times`/`preference_study_styles` each had a second, stale foreign key pointing at an orphaned legacy table (`study_preferences`, 0 rows, unused by any current entity) in addition to the correct one pointing at `preference`. This silently blocked saving a student's available times/study styles. The two stale constraints were dropped (non-destructive — no data loss).
- Called `/api/join` over HTTP, then independently queried Postgres directly (`psql`) and confirmed `study_group.num_members` and `study_group_member_ids` reflected the change — i.e., the join is durably persisted, not just echoed back in the HTTP response.

### Verified commands and results (run against the live Supabase instance, app on port 8080)

Fixture state at the time of this run: student `hk3382` (key `test-key-1`) has a registered preference and is a member of group 1; student `nopref1` (key `test-key-2`) exists but has no preference; group 1 has room (2/4 members); group 2 is full (2/2 members).

| # | Command | Expected | Actual result |
|---|---|---|---|
| 1 | `curl http://localhost:8080/api/health` | `StudyMate API is running` | Matched |
| 2 | `curl -X GET "http://localhost:8080/api/find?studentId=1" -H "X-API-KEY: test-key-1"` | `200` + group 1 JSON | Matched exactly: `[{"course":"COMS4156","groupId":1,"maxMembers":4,"meetingMode":"in-person","memberIds":["other-student","hk3382"],"name":"COMS4156 Study Group","numMembers":2,"recruiting":true,"schedules":[{"day":"MONDAY","endTime":"16:00:00","startTime":"14:00:00"}],"school":"Columbia","studyStyles":["collaborative","focused"]}]` |
| 3 | `curl -w "\n%{http_code}\n" -X GET "http://localhost:8080/api/find?studentId=1" -H "X-API-KEY: bogus"` | `401` | Matched |
| 4 | `curl -w "\n%{http_code}\n" -X GET "http://localhost:8080/api/find?studentId=999" -H "X-API-KEY: test-key-1"` | `404` | Matched |
| 5 | `curl -w "\n%{http_code}\n" -X GET "http://localhost:8080/api/find?studentId=2" -H "X-API-KEY: test-key-2"` | `400` (no preference) | Matched |
| 6 | `curl -X POST "http://localhost:8080/api/join" -H "X-API-KEY: test-key-2" -H "Content-Type: application/json" -d '{"studentId":2,"groupId":1}'` | `200`, `numMembers` 2→3, `memberIds` gains `nopref1` | Matched — confirmed by a direct `psql` query afterward showing `num_members = 3` and `nopref1` in `study_group_member_ids` |
| 7 | `curl -X POST "http://localhost:8080/api/join" -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" -d '{"studentId":1,"groupId":1}'` | `200`, unchanged (idempotent, already a member) | Matched |
| 8 | `curl -w "\n%{http_code}\n" -X POST "http://localhost:8080/api/join" -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" -d '{"studentId":1,"groupId":2}'` | `400` (group 2 full) | Matched |
| 9 | `curl -w "\n%{http_code}\n" -X POST "http://localhost:8080/api/join" -H "X-API-KEY: bogus" -H "Content-Type: application/json" -d '{"studentId":1,"groupId":1}'` | `401` | Matched |

All 9/9 matched the documented contract in Section 3. The same 9 cases are automated in `study-mate/scripts/api-test-find-join.sh`.

---

### Deployed API verification (Cloud Run and Cloud SQL)

From the repository root, run the [GCP verification script](study-mate/scripts/verify-gcp-api.py) with Python 3:

```bash
python3 study-mate/scripts/verify-gcp-api.py
```

The script calls the [public deployment](https://studymate-api-1049323201647.us-east1.run.app/api/health) from outside GCP. Each run creates three fictional students, one preference, and one group in the hosted database under a unique course name. These records remain after the run. The test keeps student keys in memory and exits with an error if an expected status or membership check fails.

**Recorded run, December 7, 2026.** All 17 requests completed with the expected status. Course `GCP-164c76814521`, group ID `11`, searching student database ID `28`.

| Operation | Expected | Observed |
|---|---|---|
| Check health and register owner, member, and visitor | 200; three 201 responses with distinct keys | Passed |
| Create with capacity 1, then with capacity 2 | 400; then 200 with only the owner in the group | Passed |
| Find using an invalid key, an unknown ID, and a student without preferences | 401, 404, 400 respectively | Passed |
| Save the member’s matching preference, then find the owner’s group | 201; then 200 with group 11 and one member | Passed |
| Join with an invalid key, join with the member’s key, then repeat | 401; then 200 twice, with exactly the owner and member both times | Passed |
| Attempt to join the full group as the visitor | 400 | Passed |
| Leave as the member, then find again in a separate request | 200 twice; both responses show only the owner | Passed |

The recorded read-back used the deployed API. For an independent database check, open the `studymate` database in Cloud SQL Studio and run the query below, substituting the group ID printed by a fresh run. Expect one row with `num_members = 1` and the test owner's student identifier. This SQL check was not executed in the recorded run.

```sql
SELECT g.group_id, g.num_members, m.member_ids
FROM study_group AS g
LEFT JOIN study_group_member_ids AS m ON m.study_group_group_id = g.group_id
WHERE g.group_id = 11;
```

## 8. Style Checking + Self-Documenting Code

- **Tool:** Checkstyle, via `maven-checkstyle-plugin` 3.6.0 (Checkstyle 9.3).
- **Ruleset:** the bundled **`google_checks.xml`** (Google Java Style).
- **Configuration:** `study-mate/pom.xml`. It checks both `src/main` and `src/test` (`includeTestSourceDirectory=true`) and counts every Google-style warning as a violation (`violationSeverity=warning`), so `./mvnw verify` fails unless the whole codebase is clean.
- **Latest report (final, iteration 2):** [reports/t4-final/checkstyle-result.xml](reports/t4-final/checkstyle-result.xml). **Result: 0 violations** across all main and test sources. The CI copy for the release is under [reports/ci/](reports/ci/). The iteration 1 reports remain at [reports/checkstyle-report.txt](reports/checkstyle-report.txt) and [reports/checkstyle-result.xml](reports/checkstyle-result.xml).
- Code was formatted with google-java-format (via `com.spotify.fmt:fmt-maven-plugin`, which is not part of the build). To reformat after editing:
  ```bash
  ./mvnw com.spotify.fmt:fmt-maven-plugin:2.25:format
  ```
- Run the style check on its own:
  ```bash
  ./mvnw checkstyle:check
  # [INFO] You have 0 Checkstyle violations.
  ```

**Self-documenting code:** classes and methods use descriptive names (`findCompatibleStudyGroups`, `isMember`, `canJoin`, `joinGroup`, `leaveGroup`, `validateApiKey`). Every class has a Javadoc header, and public methods document their parameters, return values, and status codes. Inline comments explain the reasoning where it is not obvious, such as the idempotency short-circuits in join/leave and the scoring rules in `MatchingService`.

### Static Analysis
- **Tools:** PMD 7.17.0 (`maven-pmd-plugin` 3.28.0) with the default ruleset, run in CI and during `./mvnw verify`. For the T4 before/after reports we also used PMD's stricter Error Prone and Multithreading categories, SpotBugs 4.9.8 (Max effort, Low threshold, default detectors), and an AI-assisted source review for real bugs. No checks were disabled. The stricter PMD categories only reported 5 style advisories (literals in `if` conditions, one duplicate literal, a method-local `HashMap`), so the AI review was added to look for genuine bugs.
- **Before (pre-fix):** [before.txt](reports/static-analysis-t4/before.txt), [default PMD](reports/static-analysis-t4/pmd-default.xml), [broader PMD](reports/static-analysis-t4/pmd-broader.xml), and [SpotBugs](reports/static-analysis-t4/spotbugs.xml). The source review found SA-01 to SA-05. The report records the rules, commands, prompt, revision, and proposed fixes.
- **After (post-fix):** [after.txt](reports/static-analysis-t4/after.txt) with [default PMD](reports/static-analysis-t4/after/pmd-default.xml), [broader PMD](reports/static-analysis-t4/after/pmd-broader.xml), and [SpotBugs](reports/static-analysis-t4/after/spotbugs.xml), run with the same commands. Fixed: SA-01 (missing join IDs), SA-02 for join (concurrent joins overfilling a group), SA-03 in matching (incomplete time slots), and SA-04 (over-capacity groups recommended). Each fix has a regression test, and re-applying the review criteria no longer reports these findings. Still open: SA-02 for leave, SA-03 validation on the preference side, and SA-05 (group text length). The after report gives each owner and the remaining fix.

---

## 9. Continuous Integration

<!-- AI-assisted (Claude Code), reviewed by Ziyue Fang. -->
**Tool:** GitHub Actions. **Workflow:** [`.github/workflows/ci.yml`](.github/workflows/ci.yml).
**Triggers:** every pull request to `main`, every push to `main`, every `v*` release tag, and manual runs (**Actions → CI → Run workflow**).

The job starts a PostgreSQL 17 service container and runs these steps from `study-mate/` on Java 17. Any failing step fails the run, and the PR shows a red check.

| Step | Command | What it checks |
|---|---|---|
| Style check | `./mvnw -B checkstyle:check` | Checkstyle with `google_checks.xml`; any warning fails (Section 8) |
| Static analysis | `./mvnw -B compile pmd:check` | PMD default rule set; any violation fails (Section 8) |
| Tests, coverage, PostgreSQL | `./mvnw -B -Ppostgres-api verify` | Surefire: unit, API (mocked controller), class, live-HTTP H2, and MockMvc + H2 integration tests. Failsafe: `PostgresStudyMateApiIt` against the service container. Also writes the JaCoCo report and re-runs Checkstyle and PMD. |
| Write CI summary | `scripts/ci-summary.sh` | Collects test totals, violation counts, and branch coverage into one Markdown table shown on the run page |
| Upload CI reports | `actions/upload-artifact` | Artifact `ci-reports-<commit sha>`: the summary, `checkstyle-result.xml`, `pmd.xml`, Surefire and Failsafe XML, and JaCoCo CSV/XML. Uploaded even when a step fails. |

**Building and testing through CI.**
1. Push a branch and open a pull request into `main`. CI runs on the PR automatically.
2. Open the PR's **Checks** tab (or **Actions → CI**) for the step logs. The run page shows the CI summary table.
3. Download the `ci-reports-<sha>` artifact from the run page for the raw reports.
4. To reproduce CI locally, run the same commands from `study-mate/`, with the PostgreSQL environment from Section 6 for the Failsafe suite. Then run `scripts/ci-summary.sh` for the same table.

**Committed CI reports** are under [`reports/ci/`](reports/ci/): one folder per recorded run, holding the summary and the raw reports from the artifact. [`reports/ci/pr44-d0bdd3e/`](reports/ci/pr44-d0bdd3e/ci-summary.md) is the run for the iteration 2 release code (PR #44, run 47974924473). The tagged release commit differs from it only by these committed report files. The CI run on the release tag itself is listed under **Actions → CI**.

---

## 10. Third-Party Code Disclosure

**Code included in the repository:**

| Code | Location | Source |
|---|---|---|
| Apache Maven Wrapper 3.3.4 scripts (Apache License 2.0) | `study-mate/mvnw`, `study-mate/mvnw.cmd`, `study-mate/.mvn/wrapper/maven-wrapper.properties` | Generated by the Apache Maven Wrapper, https://maven.apache.org/wrapper/. The scripts download Maven 3.10.0 from Maven Central on first use. |

No other third-party source code is copied into the repository. Libraries and tools are declared in `study-mate/pom.xml` and downloaded from Maven Central at build time:

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-data-jpa`, `spring-boot-starter-webmvc` | Web framework, JPA/ORM |
| `org.postgresql:postgresql` | PostgreSQL JDBC driver (production datastore, Supabase) |
| `com.h2database:h2` | In-memory database for tests and local demos |
| `org.projectlombok:lombok` | Generates getters/setters/constructors on entities and DTOs |
| JUnit 5, Mockito, AssertJ, Spring MockMvc (via the Spring Boot test starters) | Testing |
| `org.jacoco:jacoco-maven-plugin` | Coverage reporting |
| `maven-checkstyle-plugin` with its bundled `google_checks.xml` | Style checking |
| `maven-pmd-plugin` | Static analysis |
| `com.spotify.fmt:fmt-maven-plugin` (run from the command line only, not in `pom.xml`) | google-java-format formatting |

---

## 11. Project Management

Tasks for each team member are tracked with **GitHub Issues** and a **GitHub Projects** board:

- **Project board:** [StudyMate — Iterations 1 & 2](https://github.com/users/hyunwoo-kang0514/projects/1/views/1) (public and linked to this repository, so the Mentor and Instructor can view it without an invite). Each issue shows its assignee, status (Todo / In Progress / Done) and linked pull requests.
- **Issues:** https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues?q=is%3Aissue

| Issue | Task | Owner |
|---|---|---|
| [#10](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/10) | Project setup: Spring Boot, PostgreSQL/Supabase, H2 test config, CI | Hyunwoo Kang (hyunwoo-kang0514) |
| [#11](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/11) | Find Compatible Study Groups (`GET /api/find`) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#12](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/12) | Register Student (`POST /api/students`) | Kevin Chuang (kchua220) |
| [#13](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/13) | Join Study Group (`POST /api/join`) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#14](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/14) | Register / Update / Get Study Preference | Ugorji Benjamin Barrah (ubb2000) |
| [#15](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/15) | Create Study Group (`POST /api/groups`) | Hyunwoo Kim (hywkim-brian) |
| [#16](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/16) | Leave Study Group (`POST /api/leave`) | Ziyue Fang (Tobbs2005) |
| [#17](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/17) | Iteration 1 cleanup: Checkstyle, preference 404 fixes, reports | Ziyue Fang (Tobbs2005) |
| [#18](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/18) | Document AI usage for every component | All members |
| [#19](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/19) | Tag the first-iteration release on `main` | All members |
| [#46](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/46) | Iteration 2 Find / Join: partition, integration and concurrency tests; bug fixes (PRs #36, #42) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#47](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/47) | Iteration 2 Register Student: testing, bug fixes, static analysis audit (PRs #34, #35) | Kevin Chuang (kchua220) |
| [#48](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/48) | Iteration 2 cloud deployment (Cloud Run + Cloud SQL) and Create Study Group tests (PRs #37, #39, #40) | Hyunwoo Kim (hywkim-brian) |
| [#49](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/49) | Iteration 2 Leave Study Group: tests, CI reports, API docs (PR #38) | Ziyue Fang (Tobbs2005) |
| [#50](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/50) | Iteration 2 Study Preference: error handling and documentation (PR #41) | Ugorji Benjamin Barrah (ubb2000) |
| [#51](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/51) | PrepPal client and client/service end-to-end tests ([preppalAI](https://github.com/hyunwoo-kang0514/preppalAI) PRs #1, #2) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#52](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/52) | Final release: static analysis after report, final reports, release tag (PR #44) | Hyunwoo Kang (hyunwoo-kang0514) |

Every component was developed on its own branch and merged into `main` through a pull request.

---

## 12. AI Documentation

**Tool used:** Claude Code (Anthropic), via its CLI/terminal integration (model: Claude Opus/Sonnet 5 family, accessed through Hyunwoo Kang's Claude account).

**How it was used (this component — Find Compatible Study Groups / Join Study Group):**
- Generated the full unit test suite in `study-mate/src/test/java/com/studymate/controller/ApiControllerTest.java` from scratch, based on the existing `MatchingServiceTest`/`StudyGroupServiceTest` Mockito patterns already in the repo.
- Debugged and fixed real bugs found while writing/running those tests and while doing manual API testing:
  - A double-`@RequestBody` parameter bug on `POST /api/join` that would have failed at runtime over real HTTP (fixed by introducing `JoinGroupRequest` DTO — see `study-mate/src/main/java/com/studymate/dto/JoinGroupRequest.java`).
  - `GET /api/find` incorrectly used `@RequestBody` for a GET request's `studentId`; changed to `@RequestParam`.
  - `joinStudyGroup` previously returned `400` when the student was already a member, instead of the idempotent `200` the proposal requires; fixed in `ApiController.java`.
  - `StudyGroupService.joinGroup()` never actually persisted the new membership to the database (missing `repository.save()` call); fixed, and verified live against the real Supabase Postgres instance.
  - A stale/orphaned foreign-key constraint in the production Postgres schema that silently blocked saving preference sub-collections (see Section 7).
- Wrote the local API-test fixture (`study-mate/src/test/resources/local-seed.sql`) and the cURL test script (`study-mate/scripts/api-test-find-join.sh`).
- Drafted and polished this README (English; original proposal content provided in Korean/English by the team was translated/organized into the structure above).

**Representative prompts used:**
- "Based on the code I wrote for APIController write a test code for APIControllerTest"
- "Based on the code I wrote and Postgres DB instance write Curl Command" (while doing this, Claude found and fixed the bugs listed above)
- "Refine README in more formal and structured way"

**Claude attribution:** AI-authored or AI-debugged portions described in this Claude section are marked inline with a comment (e.g., `// AI-generated (Claude Code)` / `// AI-fixed (Claude Code)`) at the top of each affected file or at the specific changed lines, including test code (`ApiControllerTest.java`, the updated `joinGroup` test in `StudyGroupServiceTest.java`), so changes are traceable even after manual review/edits.

**Estimated token usage (this component, this session):** ~400,000–600,000 tokens (combined input + output, including tool/command output consumed as context). This is a rough self-reported estimate based on session length and complexity, not an exact billing figure — for the precise number, pull actual usage from the Claude Code session cost report (`/cost`) or the Anthropic Console usage dashboard tied to the account used.

**Iteration 2 (Claude Code, Claude Opus 5.5, CLI, Hyunwoo Kang's account).** Code written without AI is not marked: `MatchingService` and `MatchingServiceTest` were written by Hyunwoo Kang, and so were the iteration 2 partition tests in `MatchingServiceTest`, `StudyGroupServiceTest` (`CanJoin`) and most of `FindJoinIntegrationTest` (its AI-generated helpers are marked). Claude Code was used for the following, each marked inline with `AI-generated (Claude Code)` or `AI-fixed (Claude Code)` and reviewed by Hyunwoo Kang:
- Reviewed the find/join component against the T4 rubric, then found and fixed three defects listed under [Find/join defects and verification](#findjoin-defects-and-verification): concurrent joins overfilling a group (`StudyGroupRepository.reserveSeat`, `StudyGroupService.joinGroupAtomically`), missing key-ownership checks on find and join (`ApiController`), and the empty-style score (`MatchingService.getStyleScore`, plus input guards in `getSizeScore` and `getOverlapMinutes`).
- Added the invalid and boundary partitions `MF-4`, `MS-6`–`MS-7`, `MY-4`–`MY-6`, `MO-6`–`MO-10`, `MT-5`, `MG-3`–`MG-4`, `JG-2`–`JG-4`, `F8`, `J7`, `J9`–`J11`, the `0`/`-1` cases of `F2`/`J2`/`J3`, and the `J5` last-seat boundary. Wrote `ConcurrentJoinApiTests` (whole class) and updated `api-test-find-join.sh` and the README tables for find/join.

Representative prompts (translated from Korean):
- "Fetch the latest main, then check my part, find and join, against this rubric." (rubric pasted)
- "Fix everything you listed, only for find and join, without conflicting with teammates' code, and document the partitions so nothing loses points. Write what was changed in the commit message."

**Token usage (iteration 2):** about 50,000 tokens (input + output, estimate).

### Leave Study Group component (Ziyue Fang)

**Tool used:** Claude (Anthropic), model Claude Opus 5.5, via Ziyue Fang's Claude account.

**What it generated (all reviewed by Ziyue Fang and marked inline with `AI-generated` comments, following the team convention):**
- `POST /api/leave` handler in `ApiController.java` and `StudyGroupService.leaveGroup()`.
- `dto/LeaveGroupRequest.java`.
- `controller/LeaveStudyGroupControllerTest.java` and the `leaveGroup` tests at the end of `service/StudyGroupServiceTest.java`.
- `scripts/api-test-leave.sh`.
- The `/api/leave` parts of this README, plus the `NON_KEYWORDS=YEAR,DAY` fix to the local H2 run command (found while running the API tests).
- The preference 404 fix: `POST /api/`, `PUT /api/{id}` and `GET /api/{id}` now return 404 for a missing student or preference (and 400 for a body without an id) instead of a 500, and `POST /api/` now works over HTTP. Changes are in `PreferenceService.java` and the three preference handlers in `ApiController.java`, with new tests in `PreferenceServiceTest.java` and `LiveStudyMateApiTests.java`.
- The identity counter restart in `src/test/resources/local-seed.sql`, so new students and groups can be created on the local H2 instance.
- The Checkstyle cleanup (commit `ffa913c`): reformatting every main and test source file to Google Java Style, adding missing class Javadoc, and replacing star imports. These changes are formatting and Javadoc only and don't change behavior, so those files aren't marked line by line. The `pom.xml` setting that makes any Checkstyle warning fail the build is marked.

**Prompts used:**

1. Understand first: "Read the `harry/matching` branch, especially `/api/join`, `StudyGroupService.joinGroup()`, the entities and tests. Summarize the conventions I should follow and which tables and columns leaving a group touches. Don't write code yet."
2. Design the contract: "Propose the API contract for Leave Study Group: method/path, request body and status codes. List every failure case (student or group missing, not a member, owner leaving, last member, repeated requests) with a status code for each, and justify 400 vs 404 vs 403. Keep it consistent with `/api/join`."
3. Implement in steps: "Implement the DTO and `leaveGroup()` service first, then the controller, based on the contract we agreed on. Make sure the membership change actually persists (join had a missing `save()` bug). Show me the diff after each step."
4. Test deliberately: "Write a test plan covering every failure case, then implement unit tests (mocked repos, MockMvc) and a cURL script that checks the row is really gone. Run `./mvnw verify` and report any uncovered branches."
5. Review and document: "Review your code as a strict reviewer (races, error consistency, Checkstyle/PMD). Then split the work into commits that each compile, write the README section in the `/api/join` format, and list the open questions I should bring to the team."
6. Bug check and Checkstyle fixes: "Now that every component is merged, run each endpoint over HTTP against the local H2 instance and list anything that returns a 500 or doesn't match the README. Fix the bugs you find with a failing test first. Then make the whole codebase, including tests, Checkstyle-clean under Google style without changing behavior, and make `./mvnw verify` fail on any Checkstyle warning."

**Token usage (iteration 1):** about 6,000,000 tokens total (input + output) across all of the prompts above.

**Iteration 2 (Claude Code, Claude Opus 5.5, Claude desktop app, Ziyue Fang's account).** Generated, then reviewed by Ziyue Fang and marked inline:
- `service/LeaveGroupServiceTest.java`, the regrouped `controller/LeaveStudyGroupControllerTest.java`, and `LeaveGroupIntegrationTest.java` (partitions, boundaries, two-client and persistence checks).
- The "Leave Study Group testing" partition tables in Section 6.
- The CI workflow split and report upload in `.github/workflows/ci.yml`, `study-mate/scripts/ci-summary.sh`, and the Section 9 CI documentation.
- The endpoint summary and call-order table in Section 3.

Example prompts:
1. "Finish my iteration 2 checklist items for `POST /api/leave`: unit tests with equivalence partitions and boundaries using `@Nested` and `@ParameterizedTest`, API tests for every status code with partition IDs, a two-client test, a persistence read-back, a class test, and a MockMvc + H2 integration test like `RegisterStudentIntegrationTest`."
2. "Write the partition doc in the format `ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test`."
3. "Make CI run style, static analysis, and all test levels as separate steps, keep the reports, and document the endpoints' call order and how to build and test through CI."

**Token usage (iteration 2):** about 1,500,000 tokens (input + output, estimate).



### Create Study Group component (Hyunwoo Kim)

OpenAI Codex also helped organize the create-group tests into nested suites, add the capacity-3 and distinct-client checks, and map partition IDs to tests.

**Tool used:** OpenAI Codex through the Codex application.

**What it generated (marked inline with `AI-generated` ):**

- `POST /api/groups` handler in `ApiController.java`, including request handling and HTTP error responses.
- Group-creation logic in `StudyGroupService`, including input validation, creator membership, and database persistence.
- `request/CreateStudyGroupRequest.java`, defining accepted input fields and rejecting server-controlled fields.
- `request/CreateStudyGroupRequestTests.java`, `service/StudyGroupCreationTests.java`, and `controller/StudyGroupCreationApiTests.java`.
- `api/LiveStudyMateApiTests.java`, exercising endpoints through HTTP and checking saved data.
- `api/PostgresStudyMateApiIt.java`, PostgreSQL test configuration, and Maven/CI settings for running API tests against PostgreSQL.
- README documentation covering endpoint inputs, outputs, status codes, side effects, example requests, and test instructions.


**Representative example prompts:**

- “Create a request class for study-group creation. Accept the group name, course, capacity, schedules, study styles, meeting mode, and creator ID. Reject server-controlled fields.”
- “Implement group creation in `StudyGroupService`. Validate the input, add the creator as the first member, and save the group.”
- “Add `POST /api/groups` to `ApiController`, following our existing conventions. Return appropriate success and error responses.”
- “Isolate each PostgreSQL test run in a temporary schema and remove it afterward.”
- “Document the endpoint’s inputs, outputs, errors, side effects, and example usage in the README.”

**Illustrative token usage:** 100,000-200,000 tokens. 

### Iteration 2 (Hyunwoo Kim)


**What Codex helped implement and verify**

- Organized the create-group service and controller tests into JUnit `@Nested` suites. Added a test for group capacity `3`, one above the minimum, and a parameterized test for registered creator IDs `1` and `2`.
- Added a distinct-API-key assertion to the existing two-student test in `FindJoinIntegrationTest.java`. 
- Documented 19 unit partitions and 11 API partitions for `POST /api/groups` in the README. 
- Added the Cloud SQL PostgreSQL connector to `pom.xml` and configured `application.properties` to use Cloud Run’s assigned port. Documented how to call the public API, redeploy the service, and supply the database password through Secret Manager.
- Wrote and ran `study-mate/scripts/verify-gcp-api.py` against the deployed service. This is a literal translation of our preexisting supabase tests to gcp version

**Representative prompts from this iteration**

- “Implement these tests into nested suites and update the tables accordingly.”
- “Give me an example of a README structure for public access and redeployment”
- “CAn you suggest an equivalent test version of this (supabase db) for our new gcp endpoint (including the tests) ?”

**Token usage:** 100,000-200,000 tokens

### Register Student component (Kevin Chuang)

**Tools:** OpenAI Codex (Codex application) and ChatGPT (OpenAI).

- **Iteration 1:** AI-assisted implementation, testing, and debugging of student registration.
- **Iteration 2:** Test expansion, boundary analysis, bug investigation, static analysis, and documentation.
- ChatGPT was used for planning and rubric clarification.

AI-assisted code and tests are marked with inline attribution comments.

**Representative prompts:**

- “Expand registration tests to cover valid and invalid equivalence partitions.”
- “Investigate concurrent duplicate registration.”
- “Verify boundary values and database persistence.”
- “Perform static analysis to identify potential correctness issues.”

**Token usage:** Self-reported estimates are approximately 1.9M processed tokens for StudyMate and 800k for PrepPal, including cached input and repeated context. Exact ChatGPT and Iteration 1 token usage is unavailable. The [measured usage report](reports/static-analysis-t4/codex-usage.txt) and [final verification checkpoint](reports/static-analysis-t4/final-codex-usage.txt) record the local session totals separately.

### Study Preference component (Ugorji Benjamin Barrah)

**Tool used:** Claude (Anthropic), via the Claude app (model: Claude Opus 5.5), accessed through Ugo Barrah's Claude account.

**How it was used (this component — Add / Update / Get Study Preferences):**

* Wrote most of the unit tests for this component, including the preference-endpoint tests (`POST /api/`, `PUT /api/{id}`, `GET /api/{id}`) in `study-mate/src/test/java/com/studymate/controller/ApiControllerTest.java`, following the existing Mockito Arrange/Act/Assert patterns

* Helped debug errors in `PreferenceService.java`, `ApiController.java`, and the `Preference` entity found while building and manually testing the endpoints:
   * **Spring wiring and repository typing:** the controller and service created their dependencies with `new` instead of constructor injection, a `final` field had no constructor to set it, and `PreferenceRepository` extended a raw `JpaRepository` (no `<Preference, Long>`), so `save()` returned `Object`. Fixed with constructor injection (`@AllArgsConstructor`) and the correct generics.
   * **`Optional` handling in update/get:** `findById()` returns `Optional<Preference>`, which was assigned directly to a `Preference`. Fixed with `.orElseThrow(...)`. The update also stopped modifying the primary key, which would have caused a Hibernate "identifier altered" error.
   * **Linking `Preference` to `Student` with a shared primary key:** `Student`'s `mappedBy = "student"` pointed to a field that didn't exist, and the relationship annotations were attached to the wrong field (`school`). Fixed with a `@OneToOne` + `@MapsId` `student` field, `@JsonIgnore` to prevent JSON infinite recursion, and setting the `Student` in `addStudentStudyPreferences()` before saving.
   * **CI `./mvnw verify` failures:** the app ran locally, but CI failed on PMD violations (unused and duplicate imports in `ApiController.java`, `PreferenceService.java`, and `Preference.java`). Fixed by removing them and running `./mvnw clean verify` locally before pushing.
* Helped draft the Javadoc comments for the preference service methods and the API Reference entries for the three preference endpoints in this README.

**Representative prompts used:**

* "What is wrong with my project from seeing this error code?" (with the Maven / Spring stack trace pasted)
* "Add tests in this format for the other 3 API controller tests."

All AI-authored or AI-debugged code in this component is marked inline with the same comment markers used elsewhere in this README (e.g., `// AI-generated (Claude)` / `// AI-fixed (Claude)`), at the top of each affected file or at the specific changed lines, including test code in `ApiControllerTest.java`, so changes remain traceable after manual review and edits.

**Estimated token usage (this component):** ~150,000–250,000 tokens (combined input + output of the conversation). This is a rough self-reported estimate based on conversation length, not an exact billing figure. Actual processed tokens are higher, because earlier conversation context is re-read on each turn.

### Token usage summary

| Member | Component | Tool                                    | Total tokens |
|---|---|-----------------------------------------|--|
| Hyunwoo Kang | Find / Join Study Group | Claude Code (Anthropic)                 | ~400,000–600,000 (iteration 1) + ~50,000 (iteration 2) (estimates) |
| Ziyue Fang | Leave Study Group, iteration 1 fixes, iteration 2 leave tests and CI | Claude Opus 5.5 (Anthropic)             | ~6,000,000 (iteration 1) + ~1,500,000 (iteration 2, estimate) |
| Hyunwoo Kim | Create Study Group, live and PostgreSQL API tests | OpenAI Codex                            | ~100,000–200,000 (self-reported estimate) |
| Kevin Chuang | Register Student and T4 audit | OpenAI Codex, ChatGPT | ~1.9M StudyMate + ~800K PrepPal (Codex estimate); ChatGPT unavailable |
| Ugorji Benjamin Barrah | Study Preference | Claude Opus 5.5 (Anthropic, Claude app) | ~150,000–250,000 (self-reported estimate) |

---

## 13. Final Verification

**Iteration 2 (final) project-wide record**, run from `study-mate/` on December 7, 2026 with every component merged. The CI evidence for PR #44 and merged main `382b959cf42c0016fb9390fa27ae0c3609b0180b` have the same `study-mate` tree (`d6c25482a35424430705ecccf6666c33339280c0`):

| Check | Command | Result | Report |
|---|---|---|---|
| Style | `./mvnw -B checkstyle:check` | 0 violations | [reports/t4-final/checkstyle-result.xml](reports/t4-final/checkstyle-result.xml) |
| Static analysis | `./mvnw -B compile pmd:check` | 0 violations | [reports/t4-final/pmd.xml](reports/t4-final/pmd.xml) |
| Tests and coverage | `./mvnw -B verify` | 541 tests, 0 failures, 0 errors; 96.34% branch coverage | [reports/t4-final/jacoco-coverage.csv](reports/t4-final/jacoco-coverage.csv) |
| CI (adds the PostgreSQL Failsafe suite) | GitHub Actions `-Ppostgres-api verify` | Checkstyle 0, PMD 0; 536 Surefire + 56 Failsafe tests, 0 failures; 97.97% branch coverage | [reports/ci/pr44-d0bdd3e/ci-summary.md](reports/ci/pr44-d0bdd3e/ci-summary.md) |

See the [Register Student T4 clean verification](reports/register-student-t4/verification.txt) for the registration-specific PostgreSQL run and before/after reports.

Iteration 1 project-wide record, run from `study-mate/` with every component merged:

```text
./mvnw verify

Tests run: 187, Failures: 0, Errors: 0, Skipped: 0
You have 0 Checkstyle violations.
PMD violations: 0
Branch coverage: 91.01% (162/178)
BUILD SUCCESS
```

cURL scripts against the local H2 instance: `api-test-find-join.sh` 9/9 passed, `api-test-leave.sh` 11/11 passed. The checked-in reports are in [`reports/`](reports/).
# StudyMate — COMSW4156 Team Project

StudyMate is a REST API that helps students at the same school/course find and join compatible study groups based on schedule, study style, and meeting-mode preferences.

**GitHub repository:** https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject

**Client repository:** https://github.com/hyunwoo-kang0514/preppalAI. PrepPal is a separate, independent client that uses only the StudyMate HTTP API. Its README explains what the client does, how to build and run it, how to connect it to the hosted service on Cloud Run, how multiple client instances are told apart, and how to run the client/service end-to-end tests.

## Authors / Team Members

| Name | UNI | Area of responsibility (this iteration) |
|---|---|---|
| Hyunwoo Kang | hk3382 | Find Compatible Study Groups, Join Study Group |
| Kevin Chuang | hc3689 | Register Student |
| Hyunwoo Kim | hk3418 | Create Study Group |
| Ugorji Benjamin Barrah | ubb2000 | Register/Update Study Preference |
| Ziyue Fang | zf2389 | Leave Study Group |

Task tracking: see [Section 11](#11-project-management).

---

## Use the hosted StudyMate API

StudyMate runs public on Google Cloud Run and stores its data in PostgreSQL on Cloud SQL. This instruction is assuming that the service is runnning healthy on the gcp server. 

### 1. Check the service

Open the [health endpoint](https://studymate-api-1049323201647.us-east1.run.app/api/health) in a browser, or run the following in a terminal:

```bash
export STUDYMATE_URL="https://studymate-api-1049323201647.us-east1.run.app"
curl -i "$STUDYMATE_URL/api/health"
```

Expect HTTP `200` and the message `StudyMate API is running`. Use `/api/health` for the demo link.

### 2. Example: Registering a student

Create a fictional student in the shared database.

```bash
STUDENT_ID="demo-$(date +%s)"
curl -i "$STUDYMATE_URL/api/students" \
  -H 'Content-Type: application/json' \
  --data "{
    \"studentId\": \"$STUDENT_ID\",
    \"name\": \"Demo Student\",
    \"email\": \"$STUDENT_ID@example.com\",
    \"school\": \"Columbia\",
    \"major\": \"Computer Science\",
    \"year\": 1
  }"
```

Expect HTTP `201 Created`. Save the numeric `id` and the `apiKey` from the response. Each client should keep its own registration details and keep the key private.

### 3. Call a protected endpoint

To create a group, replace `YOUR_STUDYMATE_API_KEY` and the sample numeric ID `123` with the values returned in step 2.

```bash
curl -i "$STUDYMATE_URL/api/groups" \
  -H 'Content-Type: application/json' \
  -H 'X-API-KEY: YOUR_STUDYMATE_API_KEY' \
  --data '{
    "creatorStudentId": 123,
    "name": "Thursday Algorithms",
    "course": "COMS4156",
    "maxMembers": 4,
    "meetingMode": "ONLINE",
    "studyStyles": ["DISCUSSION"],
    "schedules": [
      {"day": "THURSDAY", "startTime": "14:00", "endTime": "16:00"}
    ]
  }'
```

Expect HTTP `200` and a saved group with a `groupId`. See the [API reference](#3-api-reference) for the remaining endpoints.

## Redeploy StudyMate to Cloud Run

Following is instruction of how to update the gcp run (so intended for server-side). These steps update the existing `studymate-api` service and reuse its Cloud SQL database. Use an account with permission to deploy from source and use the runtime service account.

### 1. Select the release code

In Google Cloud Shell, start with a fresh checkout. For a graded release, replace `origin/main` below with the exact Git commit the team approved.

```bash
git clone https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject.git
cd COMSW4156-TeamProject
git switch --detach origin/main
git rev-parse HEAD
cd study-mate
```

Record the printed Git SHA. Run the remaining commands in this same terminal from `study-mate/`, the folder containing `pom.xml`.

### 2. Set the database connection details

```bash
PROJECT_ID="project-8f4a59fe-6de2-48eb-aa0"
REGION="us-east1"
SERVICE="studymate-api"
INSTANCE="$PROJECT_ID:$REGION:free-trial-first-project"
DB_URL="jdbc:postgresql:///studymate?cloudSqlInstance=$INSTANCE&socketFactory=com.google.cloud.sql.postgres.SocketFactory&cloudSqlRefreshStrategy=lazy"
```

The runtime account `studymate-run` needs Cloud SQL Client access and permission to read the password secret. Cloud Run supplies the password for PostgreSQL user `studymate_app` from version 1 of `studymate-db-password` in Secret Manager. Keep database passwords and student API keys out of Git.

### 3. Deploy from source

```bash
gcloud run deploy "$SERVICE" \
  --project="$PROJECT_ID" \
  --region="$REGION" \
  --source=. \
  --set-build-env-vars=GOOGLE_RUNTIME_VERSION=17 \
  --service-account="studymate-run@$PROJECT_ID.iam.gserviceaccount.com" \
  --set-env-vars="DB_URL=$DB_URL,DB_USERNAME=studymate_app,SPRING_JPA_SHOW_SQL=false,SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE=5" \
  --set-secrets="DB_PASSWORD=studymate-db-password:1" \
  --memory=1Gi \
  --min-instances=0 \
  --max-instances=2 \
  --no-invoker-iam-check
```

Cloud Build builds the Java app, and Cloud Run deploys a new revision. The last flag keeps the API publicly reachable. StudyMate still checks `X-API-KEY` on its protected endpoints.

### 4. Verify and record the release

```bash
curl -i https://studymate-api-1049323201647.us-east1.run.app/api/health

gcloud run services describe "$SERVICE" \
  --project="$PROJECT_ID" \
  --region="$REGION" \
  --format='yaml(status.latestReadyRevisionName,status.traffic)'
```

Confirm the health check returns HTTP `200` without a Google token and the new revision serves 100% of traffic. Record its revision name alongside the Git SHA from step 1. Run the client end-to-end checks against this URL to verify database-backed operations for the final demo.

## 0. Requirements and Local Environment

The project uses:

- Java 17
- Spring Boot 4.1.1 (Spring Web, Spring Data JPA, Hibernate 7.4.5)
- Apache Maven 3.10.0 (via the `mvnw`/`mvnw.cmd` wrapper — no local Maven install required)
- Checkstyle 9.3 via `maven-checkstyle-plugin` 3.6.0 (ruleset: `google_checks.xml`)
- PMD 7.17.0 (via `maven-pmd-plugin` 3.28.0)
- JaCoCo 0.8.14
- JUnit 5, Mockito, AssertJ (test scope)
- PostgreSQL (hosted on Supabase) as the production datastore; H2 for default tests and PostgreSQL for the opt-in API integration suite
- GitHub Actions for Continuous Integration

Local environment used for the verification run documented below:

```text
Java:  OpenJDK 17.0.14 LTS (Amazon Corretto)
Maven: Apache Maven 3.10.0
OS:    macOS 14.5 (aarch64)
```

> **JDK 23 or newer:** those JDKs turn off implicit annotation processing, so Lombok does not run and
> compilation fails with `cannot find symbol` errors on getters/setters. Build with JDK 17–22 (CI
> uses Temurin 17).

The Maven configuration in `study-mate/pom.xml` targets Java 17. All Maven commands below are run from the `study-mate` directory:

```bash
cd study-mate
```

---

## 1. Implementation Status (final, iteration 2)

All six operations from the proposal are implemented, unit-tested, API-tested, and deployed on Cloud Run:

| Operation | Method & Path                    | Owner |
|---|----------------------------------|---|
| Health check | `GET /api/health`                | — |
| Register Student | `POST /api/students`             | Kevin Chuang |
| Register Study Preference | `POST /api/`                     | Ugorji Benjamin Barrah |
| Update / Get Study Preference | `PUT /api/{id}`, `GET /api/{id}` | Ugorji Benjamin Barrah |
| Create Study Group | `POST /api/groups`               | Hyunwoo Kim |
| Find Compatible Study Groups | `GET /api/find?studentId={id}`   | Hyunwoo Kang |
| Join Study Group | `POST /api/join`                 | Hyunwoo Kang |
| Leave Study Group | `POST /api/leave`                | Ziyue Fang |

Known limitations of the final version:

- `meetingMode` is compared as an exact, case-sensitive string when matching. `POST /api/groups` only accepts `IN_PERSON`, `ONLINE`, or `HYBRID`, while preferences accept any string, so a preference must use one of those three exact values to match groups created through the API.
- Key ownership: `GET /api/find`, `POST /api/join`, and `POST /api/leave` return `403` unless the `X-API-KEY` belongs to the student named in the request, so one client cannot act for another client's student. `POST /api/groups` and the preference endpoints (`POST /api/`, `PUT`/`GET /api/{id}`) check only that the key belongs to *a* registered student.
- The preference endpoints stay at `POST /api/` and `PUT`/`GET /api/{id}` instead of moving to `/api/preferences` as planned after iteration 1. The PrepPal client, the cURL scripts, and the test suites were all built against these paths, and moving them would have broken existing clients without adding functionality.

---

## 2. Updates to the Original Proposal

The following business-logic changes were made after the proposal was submitted and are reflected in the current implementation:

1. **Preferred group size is no longer a strict matching requirement.** It is now a ranking factor only — groups with a slightly different size than requested may still be recommended by `findCompatibleStudyGroups`, just with a lower score.
2. **Same-school is now part of the matching criteria.** We assume students want study mates at the same school *and* course, so `findCompatibleStudyGroups` adds this to its filtering/ranking logic.
3. **Joining a group no longer requires the group to be one of the student's current compatible matches.** The match result returned by `findCompatibleStudyGroups` is a recommendation, not a prerequisite. `joinStudyGroup` now only requires that the student and group both exist, the student is not already a member, and the group has available capacity.
4. **Joining a group the student already belongs to is now idempotent.** Per the proposal's retry-safety requirement ("if the student is already a member, the service returns success with the current group record"), a repeat join call returns `200 OK` with the current group state instead of a `400` error.

---

## 3. API Reference

All endpoints are under `/api` and return JSON unless noted. Every endpoint except `GET /api/health` and `POST /api/students` requires an `X-API-KEY` header, which is checked against the `apiKey` of a registered student. You get a key by registering (`POST /api/students`).

<!-- AI-assisted (Claude Code), reviewed by Ziyue Fang: endpoint summary and call order. -->
**Endpoint summary and required call order.** Each step needs the ones above it; ids come from earlier responses.

| Step | Endpoint | Needs first | Returns what later steps use |
|---|---|---|---|
| 1 | `POST /api/students` | nothing | `id` (student database id) and `apiKey` |
| 2 | `POST /api/` (then `PUT /api/{id}`, `GET /api/{id}`) | step 1; body `id` = the student's `id` | the stored preference |
| 3 | `POST /api/groups` | step 1 (creator) | `groupId`; the creator is the first member |
| 4 | `GET /api/find?studentId={id}` | steps 1 and 2 for that student (otherwise `404` / `400`); the key must belong to that student; groups from step 3 for a non-empty list | up to 3 recommended groups |
| 5 | `POST /api/join` | steps 1 and 3; the key must belong to the student joining; `find` is optional (a recommendation, not a requirement) | the updated group |
| 6 | `POST /api/leave` | steps 1 and 3; the key must belong to the student leaving; changes something only after a join | the updated group |

`GET /api/health` needs nothing. `join` and `leave` are both safe to retry. Clients are told apart by their `X-API-KEY`: each client instance registers its own student and sends that key, so two clients acting on the same group see each other's changes but cannot find, join, or leave on each other's behalf (`403`).

**Errors common to every authenticated endpoint:**

| Status | When |
|---|---|
| `401 Unauthorized` | `X-API-KEY` does not match any registered student. For `POST /api/groups`, also when the header is missing or blank. |
| `400 Bad Request` | The `X-API-KEY` header is missing (all endpoints except `POST /api/groups`), the JSON body is malformed, a field has the wrong type (for example a non-numeric path id or an invalid `day`), or a required primitive such as `preferredGroupSize` is missing. Spring returns its default error JSON for these. |
| `415 Unsupported Media Type` | A JSON endpoint is called without `Content-Type: application/json`. |
| `500 Internal Server Error` | Unexpected server or database failure. |

### `GET /api/health`
Liveness check.

| | |
|---|---|
| **Headers** | none |
| **Success** | `200 OK`, plain-text body `StudyMate API is running` |
| **Side effects** | None. |

### `POST /api/students` — Register Student

Registers one student and issues their API key.

| | |
|---|---|
| **Headers** | `Content-Type: application/json`. Registration requires no `X-API-KEY`. |
| **Request** | `{"studentId":"ab1234","name":"Alex","email":"alex@example.com","school":"Columbia","major":"Computer Science","year":3}` |
| **Validation** | `studentId`, `name`, `email`, `school`, and `major` are required non-blank strings of at most 255 Unicode code points each. Values are stored as supplied. Email has no format or uniqueness check. `studentId` must be unique. Send `year` as a positive JSON integer from 1 to 2,147,483,647. |
| **Success** | `201 Created` with JSON properties `id`, `studentId`, `name`, `email`, `school`, `major`, `year`, and `apiKey`. The database generates numeric `id`, and the service generates a unique UUID v4 `apiKey`. |
| **`400 Bad Request`** | Field validation returns plain text `Invalid student information`. Spring rejects a missing, null, malformed, or unbindable body before the handler runs. This includes an explicit JSON `null` for `year`. |
| **`409 Conflict`** | An existing `studentId`, including the losing request in a concurrent duplicate registration, returns plain text `Student ID already registered`. |
| **`415 Unsupported Media Type`** | A request with a body must use a supported JSON content type. |
| **`500 Internal Server Error`** | An unexpected persistence or server failure. |
| **Persistence** | Success commits one student row. Validation and duplicate rejections leave it unchanged. A repeat registration returns `409`. |
| **Call order** | Register first and retain the returned `id` and `apiKey`. Send the key as `X-API-KEY` on authenticated requests. Use the numeric `id` where a downstream endpoint expects a student database ID. Register study preferences with `POST /api/` before calling `GET /api/find` for that student. |

### `POST /api/` — Register Study Preference
Registers (or replaces) the study preference of an existing student.

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"id": 3, "course": "COMS4156", "meetingMode": "IN_PERSON", "preferredGroupSize": 4, "studyStyles": ["collaborative", "focused"], "availableTimes": [{"day": "MONDAY", "startTime": "14:00", "endTime": "16:00"}]}` — `id` is the student's database `id`; the preference shares that primary key. `day` is a `java.time.DayOfWeek` name. |
| **Success** | `201 Created` — the saved preference (the linked student is not included). |
| **Errors** | `400` — body has no `id` (empty body), plus the common errors.<br>`404 Not Found` — no student with that `id` (empty body). |
| **Side effects** | Inserts or replaces the row in `preference` and its rows in `preference_available_times` and `preference_study_styles`. A student has at most one preference. |
| **Call order** | After `POST /api/students`. Must happen before `GET /api/find` for that student. |
| **Idempotent?** | Yes, in effect — repeating the request leaves the same single preference. |

### `PUT /api/{id}` — Update Study Preference

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Path** | `id` — the student's database `id` |
| **Body** | Same shape as `POST /api/`. The body's `id` is ignored; the path decides which preference is updated. |
| **Success** | `200 OK` — the updated preference. |
| **Errors** | `404` — no preference (or no student) exists for `id`, plus the common errors. |
| **Side effects** | Overwrites `course`, `meetingMode`, `preferredGroupSize`, `studyStyles`, and `availableTimes`. The lists are replaced entirely, not merged. |
| **Call order** | After `POST /api/` for that student. |
| **Idempotent?** | Yes. |

### `GET /api/{id}` — Get Study Preference

| | |
|---|---|
| **Headers** | `X-API-KEY` |
| **Path** | `id` — the student's database `id` |
| **Success** | `200 OK` — the stored preference. |
| **Errors** | `404` — no preference exists for `id`, plus the common errors. |
| **Side effects** | None — read-only. |
| **Call order** | After `POST /api/` for that student. |

### `POST /api/groups` — Create Study Group
Creates a study group with the creator as its first member.

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"creatorStudentId": 3, "name": "Alex Study Group", "course": "COMS4156", "maxMembers": 3, "schedules": [{"day": "MONDAY", "startTime": "14:00", "endTime": "16:00"}], "studyStyles": ["collaborative"], "meetingMode": "IN_PERSON"}` |
| **Validation** | The creator must exist and have a school and `studentId`. `name` and `course` are non-blank; `maxMembers` ≥ 2; at least one schedule, each starting before it ends and not overlapping another on the same day (back-to-back slots are fine); at least one non-blank, unique study style; `meetingMode` is `IN_PERSON`, `ONLINE`, or `HYBRID`. Any other top-level field — including server-controlled ones like `groupId`, `school`, `memberIds`, `numMembers`, `isRecruiting`/`recruiting`, or a misspelling — is rejected, even when `null`. |
| **Success** | `200 OK` — the saved group, e.g. `{"groupId": 3, "name": "Alex Study Group", "school": "Columbia", "course": "COMS4156", "memberIds": ["ab1234"], "numMembers": 1, "maxMembers": 3, "recruiting": true, ...}`. |
| **Errors** | `400` — a validation rule failed (`{"error": "maxMembers must be at least 2."}`), or an unknown/forbidden field was sent (Spring error JSON).<br>`401` — key missing, blank, or unknown.<br>`404` — no student with `creatorStudentId` (`{"error": "Student not found for ID 999"}`). |
| **Side effects** | Inserts one group in a transaction. The server copies the creator's school, adds the creator's `studentId` as the only member, sets `numMembers` to 1, and opens recruiting. Nothing is saved on any error. |
| **Call order** | The creator must be registered first. |
| **Idempotent?** | No — every valid call creates a separate group. |

Spring parses the body before the controller runs, so malformed JSON returns `400` before the API key is checked.

### `GET /api/find?studentId={id}` — Find Compatible Study Groups
Returns up to three compatible groups, best match first.

| | |
|---|---|
| **Headers** | `X-API-KEY` |
| **Query** | `studentId` — the student's database `id` (required) |
| **Success** | `200 OK` — JSON array of up to 3 groups, or `[]` if nothing matches. |
| **Errors** | `404` — no student with that id.<br>`403 Forbidden` — the key is valid but belongs to a different student; a client can only request its own matches.<br>`400` — the student has no preference, or `studentId` is missing or not a number; plus the common errors. |
| **Check order** | `401` (key) → `404` (lookup) → `403` (key owner) → `400` (no preference) → matching. |
| **Side effects** | None — read-only. |
| **Call order** | The student needs a preference (`POST /api/`). Groups must exist (`POST /api/groups`) for a non-empty result. |
| **Idempotent?** | Yes — recomputed from current data on every call. |

**How matching works** (`MatchingService`): candidates are recruiting groups with the same school as the student and the same `course` and `meetingMode` as the preference; full groups are skipped. Each candidate is scored out of 80: group size (25 if `maxMembers` equals the preferred size, 20 if within ±1, 0 if either is not positive), study styles (25 if every preferred style is shared, 20 if at least one is, 0 if the student or group lists none), and weekly time overlap (30 for ≥ 120 min, 25 for ≥ 60 min, 15 for any overlap). The top three by score are returned.

### `POST /api/join` — Join Study Group

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"studentId": 1, "groupId": 3}` — `studentId` is the database `id` |
| **Success** | `200 OK` — the group with the student added (or unchanged if they were already a member). |
| **Errors** | `400` — body missing, `studentId`/`groupId` missing, the student or group does not exist, or the group is full (`numMembers >= maxMembers`) or not recruiting; plus the common errors.<br>`403 Forbidden` — the key is valid but belongs to a different student; a client can only add its own student. |
| **Check order** | `401` (key) → `400` (body) → `400` (lookup) → `403` (key owner) → already a member (`200`) → capacity (`400`). Nothing changes unless every check passes. |
| **Side effects** | Takes a seat with one atomic `UPDATE` (only while `numMembers < maxMembers` and the group is recruiting), then appends the student's `studentId` to `memberIds` and saves, in one transaction. Concurrent joins from different clients therefore cannot overfill a group: when several clients race for the last seat, one gets `200` and the rest get `400`. |
| **Call order** | Student and group must exist. `GET /api/find` does **not** need to be called first — its result is only a recommendation. |
| **Idempotent?** | Yes — joining again returns `200` with the unchanged group and never adds the member twice. |

### `POST /api/leave` — Leave Study Group

| | |
|---|---|
| **Headers** | `X-API-KEY`, `Content-Type: application/json` |
| **Body** | `{"studentId": 1, "groupId": 3}` — `studentId` is the database `id` |
| **Success** | `200 OK` — the group with the student removed (or unchanged if they were not a member). |
| **Errors** | `400` — body missing, or `studentId`/`groupId` missing.<br>`401` — unknown key.<br>`403 Forbidden` — the key is valid but belongs to a different student; a student can only remove themselves.<br>`404` — no such student or group. |
| **Check order** | `401` (key) → `400` (body) → `404` (lookup) → `403` (key owner) → membership check. Nothing changes unless every check passes. |
| **Side effects** | Removes every occurrence of the student's `studentId` from `memberIds`, decrements `numMembers` by the number removed (never below 0), and saves in one transaction. The group is kept when its last member leaves, and `isRecruiting` is unchanged. |
| **Call order** | Student and group must exist; for anything to change the student must have joined first. |
| **Idempotent?** | Yes — leaving again returns `200` and does not write to the database, so a retry after a lost response is safe. |

---

## 4. Example Usage Scenarios

These were run against the local H2 instance from [Section 5](#run-locally-without-a-postgres-connection-h2-for-quick-manual-testing) on port 8081. The seed data provides students `1` (`hk3382`, key `test-key-1`, has a preference) and `2` (`nopref1`, key `test-key-2`, no preference), plus group `1` (room left) and group `2` (full). Responses are shortened.

**Scenario 1 — a new student from registration to leaving a group:**
```bash
# 1. Register. Save "id" and "apiKey" from the response.
curl -X POST http://localhost:8081/api/students -H "Content-Type: application/json" \
  -d '{"studentId":"ab1234","name":"Alex","email":"alex@example.com","school":"Columbia","major":"Computer Science","year":3}'
# -> 201 {"id":3,"studentId":"ab1234",...,"apiKey":"f376fee4-..."}
KEY=f376fee4-...   # the apiKey you received

# 2. Register a study preference (id = the student's database id)
curl -X POST http://localhost:8081/api/ -H "X-API-KEY: $KEY" -H "Content-Type: application/json" \
  -d '{"id":3,"course":"COMS4156","meetingMode":"IN_PERSON","preferredGroupSize":3,"studyStyles":["collaborative"],"availableTimes":[{"day":"MONDAY","startTime":"13:00","endTime":"16:00"}]}'
# -> 201 {"id":3,"course":"COMS4156","meetingMode":"IN_PERSON",...}

# 3. Create a group; the creator becomes its first member
curl -X POST http://localhost:8081/api/groups -H "X-API-KEY: $KEY" -H "Content-Type: application/json" \
  -d '{"creatorStudentId":3,"name":"Alex Study Group","course":"COMS4156","maxMembers":3,"schedules":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}],"studyStyles":["collaborative"],"meetingMode":"IN_PERSON"}'
# -> 200 {"groupId":3,"memberIds":["ab1234"],"numMembers":1,"recruiting":true,...}

# 4. Find compatible groups
curl "http://localhost:8081/api/find?studentId=3" -H "X-API-KEY: $KEY"
# -> 200 [{"groupId":3,"name":"Alex Study Group",...}]
```

**Scenario 2 — another student joins, retries, and leaves:**
```bash
curl -X POST http://localhost:8081/api/join -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" \
  -d '{"studentId":1,"groupId":3}'
# -> 200 {"groupId":3,"memberIds":["ab1234","hk3382"],"numMembers":2,...}

# Same call again: idempotent, member is not added twice
# -> 200 {"memberIds":["ab1234","hk3382"],"numMembers":2,...}

curl -X POST http://localhost:8081/api/leave -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" \
  -d '{"studentId":1,"groupId":3}'
# -> 200 {"memberIds":["ab1234"],"numMembers":1,...}
```
Group 3 did not have to appear in student 1's `/api/find` results first (Proposal Update #3).

**Scenario 3 — update and read back a preference:**
```bash
curl -X PUT http://localhost:8081/api/3 -H "X-API-KEY: $KEY" -H "Content-Type: application/json" \
  -d '{"course":"COMS4156","meetingMode":"IN_PERSON","preferredGroupSize":4,"studyStyles":["collaborative","focused"],"availableTimes":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}'
# -> 200, lists replaced with the new values
curl http://localhost:8081/api/3 -H "X-API-KEY: $KEY"
# -> 200, same preference
```

**Contrived bad usage (and why it fails):**

| Call | Result | Why |
|---|---|---|
| `POST /api/students` with the same `studentId` twice | `409` | Student ids are unique; no second row is created. |
| `POST /api/students` with only `{"studentId":"cd5678"}` | `400` | Name, email, school, major, and a positive year are required. |
| `GET /api/find?studentId=1` with `X-API-KEY: bogus` | `401` | The key does not belong to any registered student. |
| `POST /api/join` with no `X-API-KEY` header | `400` | The header is required; Spring rejects the request before the controller runs. |
| `GET /api/find?studentId=99999` | `404` | No student with that id. |
| `GET /api/find?studentId=2` (student 2 has no preference) | `400` | There is nothing to match against; call `POST /api/` first. |
| `POST /api/` without `id` | `400` | The preference's key is the student's id, so it is required. |
| `POST /api/` with `"id": 999`, or `GET`/`PUT /api/999` | `404` | No such student/preference; nothing is saved. |
| `POST /api/groups` with `"maxMembers": 1` | `400` `{"error":"maxMembers must be at least 2."}` | A group needs room for at least one more member. |
| `POST /api/groups` with `"meetingMode": "in-person"` | `400` `{"error":"meetingMode must be IN_PERSON, ONLINE, or HYBRID."}` | Only the three enum-style values are accepted. |
| `POST /api/groups` that includes `"numMembers": 0` | `400` | Server-controlled fields cannot be set by the client. |
| `POST /api/groups` with `"creatorStudentId": 999` | `404` `{"error":"Student not found for ID 999"}` | The creator must be registered. |
| `POST /api/join` into group `2` (2/2 members) | `400` | No capacity left. |
| `POST /api/join` with a `groupId` that does not exist | `400` | Lookup fails before any change. |
| `GET /api/find?studentId=1` with student 2's key (`test-key-2`) | `403` | A client can only read its own matches. |
| `POST /api/join` with `{"studentId":1,"groupId":1}` and student 2's key | `403` | A client can only add its own student to a group. |
| `POST /api/leave` for student 1 using student 3's key | `403` | A student can only remove themselves. |
| `POST /api/leave` with `{"studentId":1}` (no `groupId`) | `400` | Both ids are required; rejected before any lookup. |
| `POST /api/leave` twice in a row | Both `200`; `numMembers` drops once | The second call sees the student is not a member and changes nothing. |

---

## 5. Build, Run, and Test Instructions

**Tech stack:** Java 17, Spring Boot 4.1.1 (Spring Web, Spring Data JPA), Hibernate, PostgreSQL (hosted on Supabase) for the live datastore, H2 (in-memory) for the automated tests and local demos, Maven (via the wrapper) for build/dependency management, Lombok for entity boilerplate.

All configuration needed to build, run, and test is in the repo under `study-mate/`: `pom.xml`, `mvnw`/`mvnw.cmd` and `.mvn/wrapper/`, `src/main/resources/application.properties`, and `src/test/resources/` (`application.properties`, `application-api.properties`, `local-seed.sql`, and the Mockito config). Run every command below from `study-mate/`.

### Build
```bash
cd study-mate
./mvnw compile
```

### Run against the real database (Postgres/Supabase)
The datastore connection is read from environment variables (see `src/main/resources/application.properties`; a local `.env` file is also picked up):
```bash
cd study-mate
DB_URL="jdbc:postgresql://<host>:5432/<db>" \
DB_USERNAME="<username>" \
DB_PASSWORD="<password>" \
./mvnw spring-boot:run
```
The app starts on port `8080` (override with `-Dspring-boot.run.arguments="--server.port=8081"`).

### Run locally without a Postgres connection (H2, for quick manual testing)
```bash
cd study-mate
SEED_PATH="$(pwd)/src/test/resources/local-seed.sql"
./mvnw spring-boot:run -Dspring-boot.run.useTestClasspath=true \
  -Dspring-boot.run.arguments="--spring.datasource.url=jdbc:h2:mem:devdb;DB_CLOSE_DELAY=-1;NON_KEYWORDS=YEAR,DAY \
  --spring.datasource.driver-class-name=org.h2.Driver --spring.datasource.username=sa \
  --spring.datasource.password= --spring.jpa.hibernate.ddl-auto=create-drop \
  --spring.jpa.database-platform=org.hibernate.dialect.H2Dialect \
  --spring.jpa.defer-datasource-initialization=true --spring.sql.init.mode=always \
  --spring.sql.init.data-locations=file:$SEED_PATH --server.port=8081"
```
This loads `src/test/resources/local-seed.sql` (2 students, 1 preference, 2 groups) so every endpoint can be tried right away; new students and groups get ids starting at 3. `NON_KEYWORDS=YEAR,DAY` is needed because `year` (on `Student`) and `day` (on `TimeSlot`) are reserved words in H2 2.x. H2 is only used for this path and the automated tests, not in production.

### Run the unit and API test suites (push-button)
```bash
cd study-mate
./mvnw test
```
Runs every JUnit Jupiter test through Maven Surefire (316 tests on this branch), including the live HTTP API suite and the MockMvc + H2 integration tests. No setup is needed: tests use an in-memory H2 database (`src/test/resources/application.properties`, and `application-api.properties` for the live suite). To run one class: `./mvnw -Dtest=LiveStudyMateApiTests test`.

### Run the cURL API scripts
With the app running locally on H2 (above):
```bash
cd study-mate
BASE_URL=http://localhost:8081 ./scripts/api-test-find-join.sh
BASE_URL=http://localhost:8081 ./scripts/api-test-leave.sh
```
Each prints a `PASS`/`FAIL` line per case and a final tally. The scripts can run in either order against the same instance.

### Full verification (tests + style + static analysis + coverage)
```bash
cd study-mate
./mvnw verify
```
Fails if any test fails, if Checkstyle finds a single violation, or if PMD finds a violation. Writes the reports listed in Sections 6 and 8 under `study-mate/target/`.

---

## 6. Testing

### Unit Testing
- **Frameworks:** JUnit 5 (Jupiter) as the test framework and runner (through Maven Surefire), Mockito for test doubles (`@Mock`/`@InjectMocks` with `MockitoExtension`), AssertJ for fluent assertions, and Spring MockMvc for in-memory HTTP tests of the controller. All come in through `spring-boot-starter-webmvc-test` and `spring-boot-starter-data-jpa-test` in `study-mate/pom.xml`.
- **Configuration:** `study-mate/pom.xml` (dependencies, Surefire, JaCoCo), `study-mate/src/test/resources/application.properties` (H2 test datasource), and `study-mate/src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker` (selects Mockito's subclass mock maker so no JVM agent is needed).
- **Grouping:** one test class per unit, with shared fixtures built in `@BeforeEach`. Tests are independent and need no particular order.

| Test class (under `study-mate/src/test/java/com/studymate/`) | Unit under test | Tests | Test doubles |
|---|---|---:|---|
| `controller/ApiControllerTest.java` | Find, join, preference, and register endpoints | 24 | All services mocked |
| `controller/LeaveStudyGroupControllerTest.java` | Leave endpoint partitions `L1`–`L8` with boundary ids | 17 | Services mocked |
| `service/LeaveGroupServiceTest.java` | `isMember` and `leaveGroup` partitions and boundaries, plus a join/leave class test | 28 | Repository mocked |
| `controller/StudyGroupCreationApiTests.java` | Create-group endpoint via MockMvc (JSON binding, 400/401/404/415) | 22 | Services mocked |
| `request/CreateStudyGroupRequestTests.java` | Create-group request JSON (accepted and rejected fields) | 17 | None (Jackson only) |
| `service/StudyGroupCreationTests.java` | Group creation rules, defaults, and save failures | 40 | Repository and `StudentService` mocked |
| `service/StudyGroupServiceTest.java` | Membership: `isMember`, `canJoin`, `joinGroup`, `leaveGroup` | 15 | Repository mocked |
| `service/PreferenceServiceTest.java` | Preference create/update/get and not-found cases | 10 | Repositories mocked |
| `service/StudentServiceTest.java` | Student lookup and registration validation | 31 | Repository mocked |
| `service/MatchingServiceTest.java` | Scoring and ranking | 3 | `StudyGroupService` mocked |
| `service/StudyMateApiServiceTest.java` | API-key validation | 1 | Repository mocked |
| `RegisterStudentIntegrationTest.java` | Register Student through the full Spring context | 43 | None (H2) |
| `LeaveGroupIntegrationTest.java` | Leave Study Group through MockMvc and the full Spring context | 25 | None (H2) |
| `StudyMateApplicationTests.java` | Spring context loads | 1 | None |

### API Testing
Two complementary tools, both in the repo:

1. **JUnit + Java `HttpClient` live suite** — `study-mate/src/test/java/com/studymate/api/LiveStudyMateApiTests.java` (39 tests). It starts the whole application on a random localhost port and sends real HTTP requests. Nothing is mocked: services, repositories, JSON handling, and transactions are real, on an isolated in-memory H2 database (`study-mate/src/test/resources/application-api.properties`). Each test resets the database, seeds the student it needs, and re-reads saved data in a separate transaction to prove the change was committed. It covers health, group creation (success, repeats, every 400/401/404/415 case, and "nothing saved" on rejection), preference create/read/update and their 404s, and matching (ranking, empty results, and every exclusion rule). It runs as part of `./mvnw test`.
2. **cURL scripts** — `study-mate/scripts/api-test-find-join.sh` (9 cases: find/join success, both idempotency cases, 400/401/404) and `study-mate/scripts/api-test-leave.sh` (11 cases: join then leave, idempotent retry, 400/401/403/404). They run against a running server (Section 5) using the fixture data in `study-mate/src/test/resources/local-seed.sql`.

The [iteration 1 API report](reports/api-testing.md) records 38 live tests and the cURL runs. See the registration verification below for the current live-suite result.

### PostgreSQL API integration tests

The opt-in Maven profile `postgres-api` runs
`api/PostgresStudyMateApiIt.java` with Maven Failsafe. It inherits the 39 live
HTTP scenarios from `LiveStudyMateApiTests` and adds a JDBC metadata assertion
that the database really is PostgreSQL, plus a registration/create/join/leave
workflow with direct SQL verification of committed membership. It also runs
PostgreSQL-specific registration concurrency and column-boundary tests.
No services or repositories are mocked. The test configuration is
`study-mate/src/test/resources/application-postgres-api.properties`; the profile
and Failsafe lifecycle are in `study-mate/pom.xml`.

Use a dedicated test database and a role allowed to connect and create schemas.
For example, if Docker is available:

```bash
docker run --rm --name studymate-postgres-tests \
  -e POSTGRES_DB=studymate_test -e POSTGRES_USER=studymate_test \
  -e POSTGRES_PASSWORD=test-password \
  -p 127.0.0.1:5432:5432 postgres:17
```

Once PostgreSQL is ready, from `study-mate/`:

```bash
POSTGRES_TEST_URL=jdbc:postgresql://127.0.0.1:5432/studymate_test \
POSTGRES_TEST_USERNAME=studymate_test \
POSTGRES_TEST_PASSWORD=test-password \
./mvnw -Ppostgres-api verify
```

The test URL and username are required; password defaults to empty for local
trust-authenticated test servers. There is no fallback to H2 or production
`DB_URL`. Do not use the production database. Each run creates a randomly named
`api_test_*` schema and pins both Hibernate and the connection pool to it.
Fixture resets affect only that schema, and `@AfterAll` drops it even if a test
fails. An interrupted/killed JVM may leave a schema requiring manual cleanup.
Hibernate fails startup on DDL errors. No production tables are migrated or
reset. Stop the example container afterward with
`docker stop studymate-postgres-tests`.

`./mvnw verify` without the profile keeps the default H2 behavior. PostgreSQL
integration results are under `study-mate/target/failsafe-reports/`, while the
ordinary test results remain under `study-mate/target/surefire-reports/`.
Do not use `-DskipTests` for a PostgreSQL verification run because it skips
Failsafe too. The recorded PostgreSQL run is in
[reports/postgresql-api-testing.md](reports/postgresql-api-testing.md).

### Test Coverage
- **Tool:** JaCoCo (`jacoco-maven-plugin` 0.8.14), configured in `study-mate/pom.xml`; the report is generated during `./mvnw verify`.
- **Result (final, iteration 2):** in CI, the full suite (536 Surefire tests plus 56 PostgreSQL Failsafe tests) reaches **97.97% branch coverage (241 of 246 branches)**. Locally, `./mvnw verify` without the PostgreSQL profile reaches 96.34% (237 of 246). Both are above the 80% target.
- **Checked-in reports:** final: [reports/t4-final/jacoco-coverage.csv](reports/t4-final/jacoco-coverage.csv) and [reports/t4-final/jacoco-coverage.xml](reports/t4-final/jacoco-coverage.xml); CI: [reports/ci/pr44-d0bdd3e/site/jacoco/](reports/ci/pr44-d0bdd3e/site/jacoco/jacoco.csv). Iteration 1 (91.01%, 162 of 178 branches): [reports/jacoco-coverage.csv](reports/jacoco-coverage.csv) and [reports/jacoco-coverage.xml](reports/jacoco-coverage.xml). The HTML report is regenerated at `study-mate/target/site/jacoco/index.html`.

### Bugs found by the tests and fixed
- `POST /api/join` had two `@RequestBody` parameters and failed over real HTTP; it now takes a `JoinGroupRequest`.
- `GET /api/find` read `studentId` from a request body; it is now a query parameter.
- `joinGroup` never saved the new membership; it now calls `save`.
- Joining twice returned `400`; it is now an idempotent `200`.
- `POST /api/` crashed on every call (Hibernate could not save a `@MapsId` entity with a preset id); the service now attaches the student and saves a managed entity.
- Missing students or preferences on `POST /api/`, `PUT /api/{id}`, and `GET /api/{id}` returned `500`; they now return `404`.
- The local H2 seed did not advance the id counters, so registering a student or creating a group on the demo database failed with a primary-key error; the seed now restarts the counters.

### Create Study Group testing (Iteration 2)

#### Unit partitions

The [service tests](study-mate/src/test/java/com/studymate/service/StudyGroupCreationTests.java) call `createStudyGroup()` with shared fixtures. B marks a boundary value. Cases that share a parameterized test use the input in the fourth column to identify the individual invocation.

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| G-U01 | Missing request | Invalid | `null` | Reject before lookup or save | `rejectsNullRequestWithoutLookingUpStudentOrSaving` |
| G-U02 | Missing or nonpositive creator ID | Invalid | `null`, −1, 0 (B) | Reject before lookup or save | `rejectsMissingOrNonpositiveCreatorId` |
| G-U03 | Unknown creator | Invalid | ID 7 with no matching record | Report missing student and skip save | `rejectsUnknownCreatorWithoutSaving` |
| G-U04 | Incomplete creator profile | Invalid | Blank school or null student identifier | Reject and skip save | `rejectsCreatorWithoutRequiredProfileInformation` |
| G-U05 | Missing name or course | Invalid | Null or blank text | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U06 | Missing or undersized capacity | Invalid | Null or 1 (B: below minimum) | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U07 | Minimum capacity | Valid | 2 (B) | Save group with capacity 2 | `acceptsMinimumCapacityAdjacentTimesAndSameTimesOnDifferentDays` |
| G-U08 | Supported meeting mode | Valid | ONLINE, IN_PERSON, HYBRID with surrounding spaces; capacity 4 | Trim text, save group with creator as first member and recruiting open | `createsGroupWithServerDefaultsAndReturnsRepositoryResult` |
| G-U09 | Unsupported or missing mode | Invalid | Null, blank, ANY | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U10 | Missing or incomplete schedule | Invalid | Null or empty list (B: zero slots), null slot, missing day/start/end | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U11 | Nonpositive slot duration | Invalid | 14:00–14:00 (B), 16:00–14:00 | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U12 | Same-day overlap | Invalid | Partial overlap in either direction, containing interval, identical slots | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U13 | Compatible time slots | Valid | Monday slots touch at 16:00 (B); Tuesday repeats Monday's hours | Retain all three slots | `acceptsMinimumCapacityAdjacentTimesAndSameTimesOnDifferentDays` |
| G-U14 | Invalid study styles | Invalid | Null or empty list, null or blank entry, duplicate after trimming | Reject and skip save | `rejectsInvalidGroupWithoutSaving` |
| G-U15 | Mutable request data | Valid | Edit original schedule and clear both input lists after creation | Group retains original schedules and styles | `savedGroupDoesNotShareMutableScheduleOrStyleDataWithRequest` |
| G-U16 | Repeated creation | Valid | Same request twice | Save two distinct groups | `repeatedRequestsSaveTwoFreshGroups` |
| G-U17 | Storage failure | Valid input | Repository throws on save | Propagate failure | `propagatesDatabaseFailureInsteadOfReportingSuccess` |
| G-U18 | Capacity immediately above minimum | Valid | 3 (B) | Save group with capacity 3 | `acceptsCapacityOneAboveMinimum` |
| G-U19 | Registered creator at or just above the minimum positive ID | Valid | 1 (B: minimum), 2 (B: one above) | Save group with the creator as its first member | `acceptsRegisteredCreatorAtPositiveIdBoundary` |

#### API partitions for `POST /api/groups`

G-A01 through G-A09 exercise the [HTTP controller](study-mate/src/test/java/com/studymate/controller/StudyGroupCreationApiTests.java). The [live HTTP tests](study-mate/src/test/java/com/studymate/api/LiveStudyMateApiTests.java) check persistence and read-back. G-A11 uses [MockMvc and H2](study-mate/src/test/java/com/studymate/FindJoinIntegrationTest.java) to exercise the controller, services, and repositories together.

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| G-A01 | Valid authenticated request | Valid | Registered key, existing creator, complete group | 200 with saved group | `bindsJsonCallsServiceAndReturnsSavedGroup` |
| G-A02 | Missing key | Invalid | Header omitted | 401; skip creation | `rejectsMissingKeyBeforeCallingService` |
| G-A03 | Blank key | Invalid | Empty string or one space | 401; skip creation | `rejectsBlankKeyBeforeCallingValidator` |
| G-A04 | Unknown key | Invalid | `invalid-key` | 401; skip creation | `rejectsKeyWhenValidatorReturnsFalse` |
| G-A05 | Unknown creator | Invalid | Valid key; creator lookup fails | 404 with error | `mapsMissingStudentToNotFound` |
| G-A06 | Invalid group fields | Invalid | Service reports capacity below minimum | 400 with validation error | `mapsInvalidGroupToBadRequest` |
| G-A07 | Unreadable body | Invalid | Empty body, invalid JSON, array, bad ID/day/time | 400 before creation | `rejectsMissingOrMalformedJsonBeforeCallingService` |
| G-A08 | Unexpected JSON field | Invalid | Server-owned field or misspelling such as `studySytles` | 400 before creation | `rejectsForbiddenOrMisspelledJsonFields` |
| G-A09 | Unsupported media type | Invalid | `text/plain` | 415 before creation | `rejectsUnsupportedContentType` |
| G-A10 | Read after creation | Valid | Create group, then find with matching preference | Find response includes created group | `createdGroupIsReturnedByMatchingEndpoint` |
| G-A11 | Two clients share persisted group data | Valid | Owner creates; second student with a distinct API key searches | 200; returned group ID equals the ID from creation | `findReturnsGroupCreatedThroughApi` |

### Leave Study Group testing (Iteration 2)

| Test class (under `study-mate/src/test/java/com/studymate/`) | Level | Scope and dependencies |
|---|---|---|
| `service/LeaveGroupServiceTest.java` | Unit + class | Real `StudyGroupService` with a Mockito `StudyGroupRepository` whose `save` returns its argument. `@Nested` groups for `isMember`, `leaveGroup`, and a class test (`JoinAndLeaveTogether`) that chains `joinGroup`, `isMember`, `canJoin`, and `leaveGroup`. Boundaries use `@ParameterizedTest`. |
| `service/StudyGroupServiceTest.java` (end of file) | Unit | The five original iteration 1 `leaveGroup` tests. They overlap with `LG-1`, `LG-4`, `LG-5`, and `LG-6` and are kept as is. |
| `controller/LeaveStudyGroupControllerTest.java` | API (mocked) | Calls `ApiController.leaveStudyGroup` directly with every service mocked; checks each status code and that nothing is removed on a rejected call. |
| `LeaveGroupIntegrationTest.java` | Internal integration | MockMvc + H2, no mocks. Integrates `ApiController`, `StudyMateApiService`, `StudentService`, `StudyGroupService`, the JPA repositories, Jackson binding, and H2. Students, groups, and memberships are created through `POST /api/students`, `POST /api/groups`, and `POST /api/join`. Every test reads the group back from the database after clearing the persistence context. |
| `api/PostgresStudyMateApiIt.java` (`registrationJoinAndLeaveCommitOverHttp`) | External integration | Real HTTP against PostgreSQL. Two students with different keys: the owner's attempt to remove the member is `403`, the member leaves twice (`200`, idempotent), and SQL confirms only the owner remains. |

#### Unit partitions

**`StudyGroupService.isMember(student, group)`**

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `LM-1` | Group has no members | Valid | `[]` (B: 0 members) | `false` | `LeaveGroupServiceTest.IsMember.emptyGroupIsNotMember` |
| `LM-2` | Student is the only member | Valid | `[zf2389]` (B: 1 member) | `true` | `LeaveGroupServiceTest.IsMember.onlyMemberIsMember` |
| `LM-3` | Student is one of several members | Valid | `[hk3382, x1, zf2389]` (last position) | `true` | `LeaveGroupServiceTest.IsMember.lastOfSeveralIsMember` |
| `LM-4` | Only other students | Valid | `[hk3382, x1]` | `false` | `LeaveGroupServiceTest.IsMember.otherMembersOnlyIsNotMember` |
| `LM-5` | Near-match id (case, whitespace, prefix) | Invalid | `ZF2389`, `zf2389 `, ` zf2389`, `zf238` (B) | `false`; ids are compared exactly | `LeaveGroupServiceTest.IsMember.nearMatchIsNotMember` |

**`StudyGroupService.leaveGroup(student, group)`**

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `LG-1` | Member leaves | Valid | Group size before: 1 (B), 2 (B), 4 = max (B) | Id removed, `numMembers` − 1, saved once | `LeaveGroupServiceTest.LeaveGroup.memberLeavesAtSizeBoundaries`; `StudyGroupServiceTest.leaveGroupRemovesMemberDecrementsCountAndSaves` |
| `LG-2` | Leaver at any list position | Valid | Index 0 (B), 1, 2 = last (B) | Others kept in order | `LeaveGroupServiceTest.LeaveGroup.positionInListDoesNotMatter` |
| `LG-3` | Last member leaves | Valid | 1 → 0 members (B) | Group kept and saved with 0 members, never deleted | `LeaveGroupServiceTest.LeaveGroup.lastMemberLeavesGroupIsKeptEmpty` |
| `LG-4` | Student is not a member | Valid (no-op) | 0 (B), 1, 3 other members | Same object returned, unchanged, not saved | `LeaveGroupServiceTest.LeaveGroup.notMemberChangesNothing`; `StudyGroupServiceTest.leaveGroupWhenNotMemberChangesNothingAndDoesNotSave` |
| `LG-5` | `numMembers` out of step with `memberIds` (legacy data, duplicate ids) | Invalid | (count, copies) = (0,1) (B below), (1,2), (2,2) (B at), (3,2), (5,1) | Every copy removed; count drops by copies removed, never below 0 | `LeaveGroupServiceTest.LeaveGroup.countNeverNegative`; `StudyGroupServiceTest.leaveGroupRemovesDuplicateEntriesForSameStudent`, `leaveGroupNeverDropsMemberCountBelowZero` |
| `LG-6` | Recruiting flag | Valid | `true`, `false` | Flag unchanged | `LeaveGroupServiceTest.LeaveGroup.recruitingFlagUnchanged`; `StudyGroupServiceTest.leaveGroupKeepsRecruitingFlagUnchanged` |
| `LG-7` | Other members present | Valid | `[hk3382, zf2389, x1]` | Only `zf2389` removed | `LeaveGroupServiceTest.LeaveGroup.otherMembersAreUntouched` |

**Class test: `StudyGroupService` join and leave together**

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `LC-1` | Leave from a full group frees a seat | Valid | 2 of 2 (B: at max) → 1 of 2 → 2 of 2 | `canJoin` false → true after leave → false after a newcomer joins | `LeaveGroupServiceTest.JoinAndLeaveTogether.leavingFullGroupFreesSeat` |
| `LC-2` | Join, leave, leave again | Valid | 1 → 2 → 1 → 1 | Original state restored; 2 saves (no save on the repeat) | `LeaveGroupServiceTest.JoinAndLeaveTogether.joinThenLeaveTwiceRestoresOriginalState` |

#### API partitions: `POST /api/leave`

Checks run in this order: key (`401`) → body (`400`) → lookup (`404`) → key owner (`403`) → membership. The mocked column is `LeaveStudyGroupControllerTest`; the real-class column is `LeaveGroupIntegrationTest` unless noted.

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `L1` | Unknown or blank `X-API-KEY` | Invalid | `not-a-real-key`, `""` (B); bad key + no body | `401`, nothing changes | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.invalidApiKeyReturnsUnauthorized`, `invalidApiKeyWinsOverMissingBody`; `LeaveGroupIntegrationTest.Rejected.unknownKeyReturnsUnauthorized`, `blankKeyReturnsUnauthorized` |
| `L2` | No `X-API-KEY` header | Invalid | header omitted | `400` (Spring) | `LeaveGroupIntegrationTest.Rejected.missingKeyHeaderReturnsBadRequest` |
| `L3a` | Missing body | Invalid | no body / `""` | `400`, no lookup | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.nullBodyReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` (`""`) |
| `L3b` | Missing `studentId` | Invalid | `{"groupId":1}` | `400`, no lookup | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.missingStudentIdReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` |
| `L3c` | Missing `groupId` | Invalid | `{"studentId":1}` | `400`, no lookup | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.missingGroupIdReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` |
| `L3d` | Both ids missing | Invalid | `{}` | `400` | `LeaveStudyGroupControllerTest.RejectedBeforeLookup.bothIdsMissingReturnsBadRequest`; `LeaveGroupIntegrationTest.Rejected.missingFieldsReturnBadRequest` |
| `L3e` | Unreadable body | Invalid | `{`, `"studentId":"abc"`, `[]` | `400` (Spring) | `LeaveGroupIntegrationTest.Rejected.unreadableBodyReturnsBadRequest` |
| `L4` | Unknown student id | Invalid | `-1`, `0` (B below first id), newest + 1 (B), `Long.MAX_VALUE` (B) | `404`, nothing removed | `LeaveStudyGroupControllerTest.LookupAndOwnership.unknownStudentReturnsNotFound`; `LeaveGroupIntegrationTest.LookupAndOwnership.unknownStudentReturnsNotFound`, `studentIdJustAboveNewestReturnsNotFound` |
| `L5` | Unknown group id | Invalid | `-1`, `0`, newest + 1 (B), `Long.MAX_VALUE` (B) | `404`, nothing removed | `LeaveStudyGroupControllerTest.LookupAndOwnership.unknownGroupReturnsNotFound`; `LeaveGroupIntegrationTest.LookupAndOwnership.unknownGroupReturnsNotFound` |
| `L6` | Valid key of a different student (two clients) | Invalid | owner's key, member's `studentId` | `403`, member still in group | `LeaveStudyGroupControllerTest.LookupAndOwnership.anotherStudentsKeyReturnsForbidden`; `LeaveGroupIntegrationTest.LookupAndOwnership.ownerCannotRemoveAnotherStudent`; `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `L7` | Not a member (never joined, or repeat leave) | Valid (idempotent) | outsider; second leave | `200`, group unchanged, no write | `LeaveStudyGroupControllerTest.Accepted.notMemberIsIdempotentAndReturnsOk`; `LeaveGroupIntegrationTest.Accepted.repeatLeaveIsIdempotent`, `neverJoinedReturnsGroupUnchanged`; `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `L8` | Member leaves (two clients, persistence) | Valid | 2 → 1 members; 3 of 3 (B: full) → 2 | `200` with updated group; stored row matches; the owner's next request sees the change; a freed seat can be joined | `LeaveStudyGroupControllerTest.Accepted.memberLeavesAndReturnsOk`; `LeaveGroupIntegrationTest.Accepted.memberLeavesAndOtherClientSeesIt`, `leavingFullGroupFreesSeat`; `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `L9` | Wrong content type | Invalid | `text/plain` | `415` | `LeaveGroupIntegrationTest.Rejected.nonJsonContentTypeReturnsUnsupportedMediaType` |
| `L10` | Last member leaves | Valid | 1 → 0 members (B) | `200`, `numMembers` 0, group kept | `LeaveGroupIntegrationTest.Accepted.lastMemberLeavesGroupIsKept` |

#### Leave defects

The iteration 2 partition and boundary tests found no new defects in `POST /api/leave`; all 70 leave tests passed on the first run. The two leave-related fixes came from iteration 1: membership changes now call `save`, which was the join bug and is now checked by `LG-1`, and repeated calls are idempotent (`L7`).

---

### Register Student testing (Iteration 2)

| Test class | Scope and dependencies |
|---|---|
| `StudentServiceTest` | JUnit unit and class tests run the real service with a shared `Student` fixture and a Mockito repository. They isolate validation, lookup, duplicate detection, key generation and retry, and save behavior. |
| `ApiControllerTest` | JUnit controller class tests pass a real request DTO to the controller with mocked services. They capture the mapped student and verify the complete response DTO and error mappings. |
| `RegisterStudentIntegrationTest` | MockMvc API and internal integration tests use real JSON binding, controller, service, JPA repository, and H2. Each test rolls back its transaction. |
| `LiveStudyMateApiTests` | Real HTTP to a random-port server with H2. Shared setup resets and seeds records. Two independent clients submit distinct IDs concurrently using the same email. Both return `201` with distinct IDs and keys. A later transaction reads the committed rows; a duplicate retry returns `409` and preserves the original row. |
| `PostgresStudyMateApiIt` | External integration uses real HTTP, JPA, PostgreSQL, and JDBC assertions in a disposable schema. It reruns the live H2 scenarios against PostgreSQL and adds database-specific cases. `registrationJoinAndLeaveCommitOverHttp` uses both issued keys in subsequent API calls. The suite drops its schema afterward. |

#### Equivalence partitions and boundaries

The `RS-01`–`RS-05` text-field rows apply independently to `studentId`, `name`, `email`, `school`, and `major`. Except in whole-body cases, tests vary one input while keeping the others valid.

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `RS-01` | Text with valid content, including a single character, surrounding whitespace, and an email without a required format | `201`; supplied values are returned | `RegisterStudentIntegrationTest.registerStudentSuccess`, `registerStudentAcceptsNonBlankTextWithoutFormattingRules` |
| `RS-02` | Text missing, explicit null, empty (length 0), or whitespace-only | Plain-text `400`; no row | `RegisterStudentIntegrationTest.registerStudentWithInvalidTextField`; `StudentServiceTest.registerStudentWithInvalidTextField` covers null, empty, and whitespace without a repository call |
| `RS-03` | Text supplied as an array | Spring binding `400`; no row | `RegisterStudentIntegrationTest.registerStudentWithUnbindableTextField` |
| `RS-04` | Text at 254, 255, and 256 characters | `201`, `201`, `400` respectively; overflow saves no row | `PostgresStudyMateApiIt.registrationAtPostgresTextColumnBoundaries`; `StudentServiceTest.registerStudentWithInvalidTextField` covers overflow before any repository call |
| `RS-05` | `name` at 255 and 256 supplementary Unicode code points | `201` and `400` respectively | `PostgresStudyMateApiIt.registrationCountsUnicodeCodePointsAtTextBoundary` |
| `RS-06` | Unused ID, registered ID, and concurrent requests for the same unused ID | `201`, `409`, and one `201` plus one `409` with one committed row | `StudentServiceTest.registerStudentSuccess`, `registerStudentWithDuplicateId`; `RegisterStudentIntegrationTest.registerStudentDuplicateId`; `PostgresStudyMateApiIt.concurrentRegistrationsOfSameIdReturnCreatedAndConflict` |
| `RS-07` | Distinct IDs, shared email, simultaneous independent clients | Both `201` with distinct UUIDs and committed rows; a retry returns `409` | `LiveStudyMateApiTests.independentClientsRegisterConcurrentlyAndCommitDistinctKeys` (H2 and PostgreSQL) |
| `RS-08` | `year` at 1, 2, and `Integer.MAX_VALUE` | Accepted and echoed | `StudentServiceTest.registerStudentSuccess`; `RegisterStudentIntegrationTest.registerStudentSuccess` |
| `RS-09` | `year` at `Integer.MIN_VALUE`, −1, and 0; omitted JSON `year` | Service rejects non-positive values. Omitted JSON `year` defaults to 0. | `StudentServiceTest.registerStudentWithNonPositiveYear`; `RegisterStudentIntegrationTest.registerStudentWithNonPositiveYear`, `registerStudentWithMissingYear` |
| `RS-10` | `year` explicitly null, nonnumeric, or immediately outside either signed 32-bit boundary | Spring binding `400`; no row | `RegisterStudentIntegrationTest.registerStudentWithUnbindableYear` |
| `RS-11` | Null service argument; absent, JSON null, malformed, or array request body | Service rejects null; Spring rejects unreadable HTTP input with `400` | `StudentServiceTest.registerStudentWithNullStudent`; `RegisterStudentIntegrationTest.registerStudentWithUnreadableBody` |
| `RS-12` | JSON content type with no API key; body with missing or plain-text content type | JSON succeeds for valid data; unsupported media returns `415` with no row | `RegisterStudentIntegrationTest.registerStudentSuccess`, `registerStudentRejectsUnsupportedContentType` |
| `RS-13` | Generated key unused or already present; lookup ID found or missing | Save a UUID v4; retry on key collision; lookup returns a student or null | `StudentServiceTest.registerStudentSuccess`, `registerStudentRetriesWhenGeneratedKeyAlreadyExists`, `findStudentByIdReturnsStoredStudent`, `findStudentByIdReturnsNullForUnknownId` |
| `RS-14` | Controller receives a saved student, a validation error, or a duplicate error | Full JSON mapping with `201`, validation `400`, or duplicate `409` | `ApiControllerTest.registerStudentSuccessReturnsCreated`, `registerStudentWithInvalidInformationReturnsBadRequest`, `registerStudentWithDuplicateIdReturnsConflict` |
| `RS-15` | Database rejects an unrelated unique constraint | `500`; no second row | `PostgresStudyMateApiIt.registrationDoesNotTranslateUnrelatedUniqueConstraint` |

#### Registration defects and verification

- **Concurrent duplicate.** In a PostgreSQL transaction, hold a `SHARE` lock on `student`, submit the same ID twice, wait until both inserts request a blocked `RowExclusiveLock`, and release the lock. Both requests passed the pre-insert lookup and one insert failed with SQLSTATE `23505`. The old handler returned `500` for the loser. The service now identifies the violated single-column `student_id` unique constraint and uses the established `409` response. The same-ID and unrelated-constraint tests above reproduce both decisions.
- **Column overflow.** Submit 254, 255, then 256 characters for each text field using distinct IDs. The old validation checked only blank values. PostgreSQL rejected overflow with SQLSTATE `22001`, which became `500`. The service now checks Unicode code-point length before persistence and returns `400 Invalid student information`. The PostgreSQL boundary tests confirm acceptance below and at the limit and zero inserts above it.
- **Analysis.** Both defects were discovered through PostgreSQL integration tests. Checkstyle and PMD reported zero violations. See the [pre-fix reproduction](reports/register-student-t4/reproduction.txt) and [clean verification results](reports/register-student-t4/verification.txt).

### Find / Join Study Group testing (Iteration 2)

| Test class | Scope and dependencies |
|---|---|
| `MatchingServiceTest` | JUnit unit tests of each scoring helper in the nested `GetScoresEquivalentPartition` classes, plus class tests of `findCompatibleStudyGroups`. The real `MatchingService` runs with a Mockito `StudyGroupService`. |
| `StudyGroupServiceTest` | JUnit unit tests of `canJoin` and `joinGroup` on the real service with a Mockito `StudyGroupRepository`. |
| `ApiControllerTest` | Controller class tests of `GET /api/find` and `POST /api/join` with all services mocked. They check status codes and response bodies for each partition. |
| `FindJoinIntegrationTest` | MockMvc internal integration tests with the real controller, services, JPA repositories, and H2. Students, preferences, and groups are created through the real HTTP endpoints. |
| `LiveStudyMateApiTests` | Real HTTP to a random-port server with H2. Covers `GET /api/find` with real classes. |
| `PostgresStudyMateApiIt` | Inherits `LiveStudyMateApiTests`, so the find scenarios also run against PostgreSQL. `registrationJoinAndLeaveCommitOverHttp` joins over HTTP and checks the committed membership with SQL. |
| `ConcurrentJoinApiTests` | Multiple clients and persistence. Real HTTP to a random-port server with its own H2 database. Each client registers its own student and key, the join requests are released together from separate threads, and the committed group row is read back from the database afterwards. |

#### Unit test partitions

`MatchingServiceTest.getScores` is the class test for `MatchingService`. It calls `findCompatibleStudyGroups` with five candidates, which exercises `getScores`, `isAlreadyFulled`, and every scoring helper together, and checks that only the top three are returned in score order (`ASE Warriors`, `Mockito Masters`, `Spring Boot Squad`).

**`MatchingService.isAlreadyFulled(currMembers, maxMembers)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MF-1` | Members below max (0 of 1) | `false`; group can be recommended | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`0, 1`) |
| `MF-2` | Members at max (1 of 1) | `true`; group excluded | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`1, 1`) |
| `MF-3` | Members above max (2 of 1) | `true`; group excluded | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`2, 1`) |
| `MF-4` | Invalid capacity (0 of 0) | `true`; never offered | `MatchingServiceTest.GetScoresEquivalentPartition.IsAlreadyFulled.boundaries` (`0, 0`) |

**`MatchingService.getSizeScore(preferredSize, groupMaxMembers)`** (preferred size 4)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MS-1` | Max at least 2 below preferred (2) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 2`) |
| `MS-2` | Max 1 below preferred (3) | `20` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 3`) |
| `MS-3` | Max equal to preferred (4) | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 4`) |
| `MS-4` | Max 1 above preferred (5) | `20` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 5`) |
| `MS-5` | Max at least 2 above preferred (6) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`4, 6`) |
| `MS-6` | Smallest valid size on both sides (1, 1) | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`1, 1`) |
| `MS-7` | Invalid: preferred size or group max not positive (0, −1) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetSizeScore.boundaries` (`0, 1`), (`-1, 0`), (`1, 0`), (`4, -1`) |

**`MatchingService.getStyleScore(preferredStyles, groupStyles)`** (preferred `[collaborative, focused]`)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MY-1` | Group shares all preferred styles | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.allShared` |
| `MY-2` | Group shares some preferred styles | `20` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.someShared` |
| `MY-3` | Group shares no preferred style | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.noneShared` |
| `MY-4` | Invalid: student lists no style (`[]`) | `0` (was `25` — bug, see below) | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.emptyStudentStylesScoreZero` |
| `MY-5` | Invalid: either list is `null` | `0`, no exception | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.nullStylesScoreZero` |
| `MY-6` | Group lists no style (`[]`) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetStyleScore.emptyGroupStylesScoreZero` |

**`MatchingService.getOverlapMinutes(preferredSlots, groupSlots)`** (student slot Monday 14:00–16:00)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MO-1` | Different day (Tuesday 14:00–16:00) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.differentDay` |
| `MO-2` | Same day, slots only touch (Monday 16:00–18:00) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.sameDayTouching` |
| `MO-3` | Partial overlap (Monday 15:00–17:00) | `60` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.partialOverlap` |
| `MO-4` | Group slot inside student slot (Monday 14:30–15:30) | `60` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.containedOverlap` |
| `MO-5` | Several overlapping slots (Monday and Thursday, 60 minutes each) | `120`; overlaps are summed | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.severalSlotsSummed` |
| `MO-6` | Either side has no slots (`[]`) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.emptySlotListsOverlapZero` |
| `MO-7` | Invalid: either list is `null` | `0`, no exception | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.nullSlotListsOverlapZero` |
| `MO-8` | Invalid: group slot ends before it starts (16:00–14:00) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.invertedSlotOverlapsZero` |
| `MO-9` | Boundary: overlap of exactly 1 minute (15:59–17:00) | `1` | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.oneMinuteOverlap` |
| `MO-10` | Invalid: a `null` slot, or a slot with no day or no start time (SA-03) | Skipped; the valid slots still count (`60`) | `MatchingServiceTest.GetScoresEquivalentPartition.GetOverlapMinutes.incompleteSlotsAreSkipped` |

**`MatchingService.getTimeScore(overlapMinutes)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MT-1` | No overlap (0) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`0`) |
| `MT-2` | 0 < minutes < 60 (1, 59) | `15` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`1`, `59`) |
| `MT-3` | 60 ≤ minutes < 120 (60, 61, 119) | `25` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`60`, `61`, `119`) |
| `MT-4` | minutes ≥ 120 (120, 121) | `30` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`120`, `121`) |
| `MT-5` | Invalid: negative minutes (−1) | `0` | `MatchingServiceTest.GetScoresEquivalentPartition.GetTimeScore.boundaries` (`-1`) |

**`MatchingService.getScores(student, candidates)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `MG-1` | Full group (2 of 2) | Not in the score map | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.fullGroupExcludedAndOpenGroupScored` |
| `MG-2` | Open group (1 of 4) with matching size, styles, and a 2-hour slot | Scored `25 + 25 + 30 = 80` | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.fullGroupExcludedAndOpenGroupScored` |
| `MG-3` | No candidates | Empty map | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.noCandidatesGivesEmptyMap` |
| `MG-4` | Invalid: preference with no styles and no times | Scored on size only (`25`) | `MatchingServiceTest.GetScoresEquivalentPartition.GetScores.emptyPreferenceIsScoredOnSizeOnly` |

**`MatchingService.findCompatibleStudyGroups(student)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `M1` | 0 candidates | Empty list | `MatchingServiceTest.findCompatibleStudyGroupsWithDoesNotMatchBasicCriteria`; `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithZeroMatch` |
| `M2` | Fewer than 3 candidates (1, 2) | All candidates returned | `MatchingServiceTest.findCompatibleStudyGroups`; `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithOneMatch` |
| `M3` | More than 3 candidates (5) | Top 3 returned in score order | `MatchingServiceTest.getScores` (class test); `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithMoreThanThreeMatches` |
| `M4` | Exactly 3 candidates | All 3 returned | `MatchingServiceTest.FindCompatibleStudyGroupsEquivalencePartition.findCompatibleStudyGroupsWithThreeMatches` |

**`StudyGroupService.canJoin(group)`** (max members 5)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `CJ-1` | 4 of 5, recruiting | `true` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 4, true`); `StudyGroupServiceTest.canJoinWhenSpaceAvailableAndRecruiting` |
| `CJ-2` | 5 of 5, recruiting | `false` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 5, true`); `StudyGroupServiceTest.canJoinWhenGroupIsFull` |
| `CJ-3` | 6 of 5, recruiting | `false` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 6, true`) |
| `CJ-4` | 4 of 5, not recruiting | `false` | `StudyGroupServiceTest.CanJoin.boundaries` (`5, 4, false`); `StudyGroupServiceTest.canJoinWhenNotRecruiting` |

**`StudyGroupService.joinGroup(student, group)`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `JG-1` | New student joins a group | Student ID added to `memberIds`, `numMembers` + 1, group saved once | `StudyGroupServiceTest.joinGroup` |

**`StudyGroupService.joinGroupAtomically(student, groupId)`** (used by `POST /api/join`)

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `JG-2` | Seat reserved, new student | Student ID added to `memberIds`; `numMembers` + 1 comes from the atomic `UPDATE`; group saved once | `StudyGroupServiceTest.JoinGroupAtomic.seatReservedAddsMemberAndSaves` |
| `JG-3` | No seat left when the `UPDATE` runs (full, not recruiting, or missing) | `null`; nothing read or saved | `StudyGroupServiceTest.JoinGroupAtomic.noSeatLeftReturnsNullAndSavesNothing` |
| `JG-4` | Seat reserved, but the same student got in first through a concurrent request | Seat given back; no duplicate ID | `StudyGroupServiceTest.JoinGroupAtomic.concurrentDuplicateJoinGivesSeatBack` |

#### API partitions

Each row lists the `ApiControllerTest` method (mocked services) and, where one exists, the test that runs the same case with real classes.

**`GET /api/find`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `F1` | Invalid API key | `401` | `ApiControllerTest.findCompatibleStudyGroupsWithInvalidApiKeyReturnsUnauthorized`; `FindJoinIntegrationTest.Find.findReturnUnauthorized` |
| `F2` | Unknown student, including boundaries `0` and `-1` (below the smallest id, 1) and `Long.MAX_VALUE` | `404` | `ApiControllerTest.findCompatibleStudyGroupsWithNonExistentStudentReturnsNotFound`; `FindJoinIntegrationTest.Find.findReturnNotFound`, `findWithNonPositiveStudentIdReturnsNotFound`; `LiveStudyMateApiTests.matchingRejectsUnknownStudentsAndStudentsWithoutPreferences` |
| `F3` | Student without a preference | `400` | `ApiControllerTest.findCompatibleStudyGroupsWithoutPreferenceReturnsBadRequest`; `FindJoinIntegrationTest.Find.findReturnBadRequest`; `LiveStudyMateApiTests.matchingRejectsUnknownStudentsAndStudentsWithoutPreferences` |
| `F4` | No compatible group | `200` with `[]` | `ApiControllerTest.findCompatibleStudyGroupsWithNoCompatibleGroupsReturnsEmptyList`; `LiveStudyMateApiTests.matchingReturnsEmptyListWhenNoGroupsExist`, `matchingExcludesDifferentCoursesModesSchoolsClosedAndFullGroups` |
| `F5` | At least one compatible group | `200` with the ranked list | `ApiControllerTest.findCompatibleStudyGroupsSuccessReturnsRankedMatches`; `FindJoinIntegrationTest.Find.findReturnsGroupCreatedThroughApi`; `LiveStudyMateApiTests.createdGroupIsReturnedByMatchingEndpoint`, `matchingReturnsOnlyTopThreeGroupsInScoreOrder` |
| `F6` | Missing `X-API-KEY` header | `400` from Spring before the handler | `FindJoinIntegrationTest.Find.findWithoutApiKeyHeaderReturnsBadRequest` |
| `F7` | Non-numeric `studentId` | `400` from Spring before the handler | `FindJoinIntegrationTest.Find.findWithNonNumericStudentIdReturnsBadRequest` |
| `F8` | Valid key of a different student (two clients) | `403`; matching never runs; the owner's own key still gets `200` | `ApiControllerTest.findCompatibleStudyGroupsWithAnotherStudentsKeyReturnsForbidden`; `FindJoinIntegrationTest.Find.findForAnotherStudentReturnsForbidden` |

`LiveStudyMateApiTests` already covers `F2`–`F5` with real classes, and `PostgresStudyMateApiIt` reruns those tests against PostgreSQL.

**`POST /api/join`**

| ID | Input / partition | Expected result | Test class and method |
|---|---|---|---|
| `J1` | Invalid API key | `401` | `ApiControllerTest.joinStudyGroupWithInvalidApiKeyReturnsUnauthorized`; `FindJoinIntegrationTest.Join.joinWithoutValidApiKey` |
| `J2` | Unknown student, including boundaries `0` and `-1` | `400` | `ApiControllerTest.joinStudyGroupWithNonExistentStudentReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithNonExistStudentId`, `joinWithNonPositiveIdsReturnsBadRequest` |
| `J3` | Unknown group, including boundaries `0` and `-1` | `400` | `ApiControllerTest.joinStudyGroupWithNonExistentGroupReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithNonExistGroupId`, `joinWithNonPositiveIdsReturnsBadRequest` |
| `J4` | Student already a member | `200`; idempotent, no duplicate member | `ApiControllerTest.joinStudyGroupWhenAlreadyMemberIsIdempotentAndReturnsOk`; `FindJoinIntegrationTest.Join.joinGroupAndIsAlreadyMember` |
| `J5` | Group cannot be joined (full or not recruiting). Boundary: max 3 with 2 members accepts one more (at max, `200`), then rejects the next (above max, `400`) | `400` | `ApiControllerTest.joinStudyGroupWhenGroupFullReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinGroupNotAvailableGroupSize` (full), `joinFillsLastSeatThenRejects` (below/at/above max). The not-recruiting case is covered by `CJ-4` and `JG-3`. |
| `J6` | Valid join | `200`; member added and saved | `ApiControllerTest.joinStudyGroupSuccessAddsMemberAndReturnsOk`; `FindJoinIntegrationTest.Join.joinGroupAndIsAlreadyMember` and `joinGroupNotAvailableGroupSize` (first join); `PostgresStudyMateApiIt.registrationJoinAndLeaveCommitOverHttp` |
| `J7` | Valid key of a different student (two clients) | `403`; group unchanged; the owner's own key still gets `200` | `ApiControllerTest.joinStudyGroupWithAnotherStudentsKeyReturnsForbidden`; `FindJoinIntegrationTest.Join.joinWithAnotherStudentsKeyReturnsForbidden` |
| `J8a` | Missing request body | `400` | `ApiControllerTest.joinStudyGroupWithMissingBodyReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithoutRequest` |
| `J8b` | Missing `studentId` | `400` before any database lookup | `ApiControllerTest.joinStudyGroupWithMissingStudentIdReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithoutStudentId` |
| `J8c` | Missing `groupId` | `400` before any database lookup | `ApiControllerTest.joinStudyGroupWithMissingGroupIdReturnsBadRequest`; `FindJoinIntegrationTest.Join.joinWithoutGroupId` |
| `J9` | Seat was free at the check but taken by another client before the update | `400` | `ApiControllerTest.joinStudyGroupWhenLastSeatTakenConcurrentlyReturnsBadRequest` |
| `J10` | Six clients, each with its own key, race for the last seat of a group (max 2) | Exactly one `200`, five `400`; the committed row has 2 members | `ConcurrentJoinApiTests.manyClientsRaceForLastSeatAndOnlyOneWins` |
| `J11` | One client sends the same join four times at once | All `200`; the student is stored once and `numMembers` rises by 1 | `ConcurrentJoinApiTests.sameClientJoiningConcurrentlyIsStoredOnce` |

#### Internal integration tests

`FindJoinIntegrationTest` runs `ApiController`, the services (`StudentService`, `PreferenceService`, `StudyGroupService`, `MatchingService`, `StudyMateApiService`), the JPA repositories, and H2 together with no mocks. It reuses the `ApiControllerTest` scenarios (`F1`–`F8`, `J1`–`J8c`) with the mocks replaced by real classes, and creates every student, preference, and group through the real endpoints. `ConcurrentJoinApiTests` adds `J10`–`J11` over real HTTP and integrates the atomic seat `UPDATE` in `StudyGroupRepository` with the database's row locking. Find is also covered against real PostgreSQL through `PostgresStudyMateApiIt`, which inherits the `LiveStudyMateApiTests` find scenarios.

#### Find/join defects and verification

- **Over-capacity groups recommended.** `isAlreadyFulled` compared `currMembers == maxMembers`, so a group with more members than its maximum was not treated as full and was still recommended. The boundary case for members above max (`MF-3`) found it. The method now uses `>=`.
- **Missing join ids returned `500`.** `POST /api/join` with a missing `studentId` or `groupId` passed `null` to `findById` and returned `500`. The controller now returns `400` before any database lookup, and a missing body is also `400` (`@RequestBody(required = false)`). Found by `J8a`–`J8c`.
- **Concurrent joins overfilled a group.** `joinGroup` read the group, checked capacity, and saved it, with nothing stopping two requests from passing the check together. Against the old code, `J10` showed five of six clients getting `200` for a group with one open seat. The endpoint now calls `StudyGroupService.joinGroupAtomically`, which takes the seat with a single conditional `UPDATE` (`StudyGroupRepository.reserveSeat`) inside a transaction, so only one client wins. `J11` checks that the same student racing itself is still stored once.
- **Any valid key could act for any student.** `GET /api/find` and `POST /api/join` only checked that the key existed, so one client could read another student's matches or add another student to a group. Both now return `403` unless the key belongs to the student in the request, like `POST /api/leave`. Found by `F8` and `J7`.
- **Students with no study style scored full style points.** `getStyleScore` returned `25` when the student listed no style, because `0` shared equals `0` preferred, so an empty preference outranked real matches. A null list threw an exception (a `500` from `/api/find`). Both now score `0`. Found by `MY-4`, `MY-5`, and `MG-4`.
- **Incomplete time slots crashed matching (static analysis SA-03).** Preferences store time slots as sent, and `getOverlapMinutes` dereferenced the start and end times of every slot on a matching day, so a slot with a missing time made `GET /api/find` fail. Incomplete slots are now skipped. Checked by `MO-10`.

## 7. Manual End-to-End Verification (against real Postgres/Supabase)

This check was run on the `harry/matching` branch before the other components were merged.
Beyond the automated suite, `/api/find` and `/api/join` were manually run against the team's actual Supabase-hosted PostgreSQL instance (not just the H2 test database) to confirm real persistence:
- Confirmed the Supabase schema's column names (`year`, `day`) match the JPA entity mappings exactly.
- Found and fixed a pre-existing schema bug: `preference_available_times`/`preference_study_styles` each had a second, stale foreign key pointing at an orphaned legacy table (`study_preferences`, 0 rows, unused by any current entity) in addition to the correct one pointing at `preference`. This silently blocked saving a student's available times/study styles. The two stale constraints were dropped (non-destructive — no data loss).
- Called `/api/join` over HTTP, then independently queried Postgres directly (`psql`) and confirmed `study_group.num_members` and `study_group_member_ids` reflected the change — i.e., the join is durably persisted, not just echoed back in the HTTP response.

### Verified commands and results (run against the live Supabase instance, app on port 8080)

Fixture state at the time of this run: student `hk3382` (key `test-key-1`) has a registered preference and is a member of group 1; student `nopref1` (key `test-key-2`) exists but has no preference; group 1 has room (2/4 members); group 2 is full (2/2 members).

| # | Command | Expected | Actual result |
|---|---|---|---|
| 1 | `curl http://localhost:8080/api/health` | `StudyMate API is running` | Matched |
| 2 | `curl -X GET "http://localhost:8080/api/find?studentId=1" -H "X-API-KEY: test-key-1"` | `200` + group 1 JSON | Matched exactly: `[{"course":"COMS4156","groupId":1,"maxMembers":4,"meetingMode":"in-person","memberIds":["other-student","hk3382"],"name":"COMS4156 Study Group","numMembers":2,"recruiting":true,"schedules":[{"day":"MONDAY","endTime":"16:00:00","startTime":"14:00:00"}],"school":"Columbia","studyStyles":["collaborative","focused"]}]` |
| 3 | `curl -w "\n%{http_code}\n" -X GET "http://localhost:8080/api/find?studentId=1" -H "X-API-KEY: bogus"` | `401` | Matched |
| 4 | `curl -w "\n%{http_code}\n" -X GET "http://localhost:8080/api/find?studentId=999" -H "X-API-KEY: test-key-1"` | `404` | Matched |
| 5 | `curl -w "\n%{http_code}\n" -X GET "http://localhost:8080/api/find?studentId=2" -H "X-API-KEY: test-key-2"` | `400` (no preference) | Matched |
| 6 | `curl -X POST "http://localhost:8080/api/join" -H "X-API-KEY: test-key-2" -H "Content-Type: application/json" -d '{"studentId":2,"groupId":1}'` | `200`, `numMembers` 2→3, `memberIds` gains `nopref1` | Matched — confirmed by a direct `psql` query afterward showing `num_members = 3` and `nopref1` in `study_group_member_ids` |
| 7 | `curl -X POST "http://localhost:8080/api/join" -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" -d '{"studentId":1,"groupId":1}'` | `200`, unchanged (idempotent, already a member) | Matched |
| 8 | `curl -w "\n%{http_code}\n" -X POST "http://localhost:8080/api/join" -H "X-API-KEY: test-key-1" -H "Content-Type: application/json" -d '{"studentId":1,"groupId":2}'` | `400` (group 2 full) | Matched |
| 9 | `curl -w "\n%{http_code}\n" -X POST "http://localhost:8080/api/join" -H "X-API-KEY: bogus" -H "Content-Type: application/json" -d '{"studentId":1,"groupId":1}'` | `401` | Matched |

All 9/9 matched the documented contract in Section 3. The same 9 cases are automated in `study-mate/scripts/api-test-find-join.sh`.

---

### Deployed API verification (Cloud Run and Cloud SQL)

From the repository root, run the [GCP verification script](study-mate/scripts/verify-gcp-api.py) with Python 3:

```bash
python3 study-mate/scripts/verify-gcp-api.py
```

The script calls the [public deployment](https://studymate-api-1049323201647.us-east1.run.app/api/health) from outside GCP. Each run creates three fictional students, one preference, and one group in the hosted database under a unique course name. These records remain after the run. The test keeps student keys in memory and exits with an error if an expected status or membership check fails.

**Recorded run, December 7, 2026.** All 17 requests completed with the expected status. Course `GCP-164c76814521`, group ID `11`, searching student database ID `28`.

| Operation | Expected | Observed |
|---|---|---|
| Check health and register owner, member, and visitor | 200; three 201 responses with distinct keys | Passed |
| Create with capacity 1, then with capacity 2 | 400; then 200 with only the owner in the group | Passed |
| Find using an invalid key, an unknown ID, and a student without preferences | 401, 404, 400 respectively | Passed |
| Save the member’s matching preference, then find the owner’s group | 201; then 200 with group 11 and one member | Passed |
| Join with an invalid key, join with the member’s key, then repeat | 401; then 200 twice, with exactly the owner and member both times | Passed |
| Attempt to join the full group as the visitor | 400 | Passed |
| Leave as the member, then find again in a separate request | 200 twice; both responses show only the owner | Passed |

The recorded read-back used the deployed API. For an independent database check, open the `studymate` database in Cloud SQL Studio and run the query below, substituting the group ID printed by a fresh run. Expect one row with `num_members = 1` and the test owner's student identifier. This SQL check was not executed in the recorded run.

```sql
SELECT g.group_id, g.num_members, m.member_ids
FROM study_group AS g
LEFT JOIN study_group_member_ids AS m ON m.study_group_group_id = g.group_id
WHERE g.group_id = 11;
```

## 8. Style Checking + Self-Documenting Code

- **Tool:** Checkstyle, via `maven-checkstyle-plugin` 3.6.0 (Checkstyle 9.3).
- **Ruleset:** the bundled **`google_checks.xml`** (Google Java Style).
- **Configuration:** `study-mate/pom.xml`. It checks both `src/main` and `src/test` (`includeTestSourceDirectory=true`) and counts every Google-style warning as a violation (`violationSeverity=warning`), so `./mvnw verify` fails unless the whole codebase is clean.
- **Latest report (final, iteration 2):** [reports/t4-final/checkstyle-result.xml](reports/t4-final/checkstyle-result.xml). **Result: 0 violations** across all main and test sources. The CI copy for the release is under [reports/ci/](reports/ci/). The iteration 1 reports remain at [reports/checkstyle-report.txt](reports/checkstyle-report.txt) and [reports/checkstyle-result.xml](reports/checkstyle-result.xml).
- Code was formatted with google-java-format (via `com.spotify.fmt:fmt-maven-plugin`, which is not part of the build). To reformat after editing:
  ```bash
  ./mvnw com.spotify.fmt:fmt-maven-plugin:2.25:format
  ```
- Run the style check on its own:
  ```bash
  ./mvnw checkstyle:check
  # [INFO] You have 0 Checkstyle violations.
  ```

**Self-documenting code:** classes and methods use descriptive names (`findCompatibleStudyGroups`, `isMember`, `canJoin`, `joinGroup`, `leaveGroup`, `validateApiKey`). Every class has a Javadoc header, and public methods document their parameters, return values, and status codes. Inline comments explain the reasoning where it is not obvious, such as the idempotency short-circuits in join/leave and the scoring rules in `MatchingService`.

### Static Analysis
- **Tools:** PMD 7.17.0 (`maven-pmd-plugin` 3.28.0) with the default ruleset, run in CI and during `./mvnw verify`. For the T4 before/after reports we also used PMD's stricter Error Prone and Multithreading categories, SpotBugs 4.9.8 (Max effort, Low threshold, default detectors), and an AI-assisted source review for real bugs. No checks were disabled. The stricter PMD categories only reported 5 style advisories (literals in `if` conditions, one duplicate literal, a method-local `HashMap`), so the AI review was added to look for genuine bugs.
- **Before (pre-fix):** [before.txt](reports/static-analysis-t4/before.txt), [default PMD](reports/static-analysis-t4/pmd-default.xml), [broader PMD](reports/static-analysis-t4/pmd-broader.xml), and [SpotBugs](reports/static-analysis-t4/spotbugs.xml). The source review found SA-01 to SA-05. The report records the rules, commands, prompt, revision, and proposed fixes.
- **After (post-fix):** [after.txt](reports/static-analysis-t4/after.txt) with [default PMD](reports/static-analysis-t4/after/pmd-default.xml), [broader PMD](reports/static-analysis-t4/after/pmd-broader.xml), and [SpotBugs](reports/static-analysis-t4/after/spotbugs.xml), run with the same commands. Fixed: SA-01 (missing join IDs), SA-02 for join (concurrent joins overfilling a group), SA-03 in matching (incomplete time slots), and SA-04 (over-capacity groups recommended). Each fix has a regression test, and re-applying the review criteria no longer reports these findings. Still open: SA-02 for leave, SA-03 validation on the preference side, and SA-05 (group text length). The after report gives each owner and the remaining fix.

---

## 9. Continuous Integration

<!-- AI-assisted (Claude Code), reviewed by Ziyue Fang. -->
**Tool:** GitHub Actions. **Workflow:** [`.github/workflows/ci.yml`](.github/workflows/ci.yml).
**Triggers:** every pull request to `main`, every push to `main`, every `v*` release tag, and manual runs (**Actions → CI → Run workflow**).

The job starts a PostgreSQL 17 service container and runs these steps from `study-mate/` on Java 17. Any failing step fails the run, and the PR shows a red check.

| Step | Command | What it checks |
|---|---|---|
| Style check | `./mvnw -B checkstyle:check` | Checkstyle with `google_checks.xml`; any warning fails (Section 8) |
| Static analysis | `./mvnw -B compile pmd:check` | PMD default rule set; any violation fails (Section 8) |
| Tests, coverage, PostgreSQL | `./mvnw -B -Ppostgres-api verify` | Surefire: unit, API (mocked controller), class, live-HTTP H2, and MockMvc + H2 integration tests. Failsafe: `PostgresStudyMateApiIt` against the service container. Also writes the JaCoCo report and re-runs Checkstyle and PMD. |
| Write CI summary | `scripts/ci-summary.sh` | Collects test totals, violation counts, and branch coverage into one Markdown table shown on the run page |
| Upload CI reports | `actions/upload-artifact` | Artifact `ci-reports-<commit sha>`: the summary, `checkstyle-result.xml`, `pmd.xml`, Surefire and Failsafe XML, and JaCoCo CSV/XML. Uploaded even when a step fails. |

**Building and testing through CI.**
1. Push a branch and open a pull request into `main`. CI runs on the PR automatically.
2. Open the PR's **Checks** tab (or **Actions → CI**) for the step logs. The run page shows the CI summary table.
3. Download the `ci-reports-<sha>` artifact from the run page for the raw reports.
4. To reproduce CI locally, run the same commands from `study-mate/`, with the PostgreSQL environment from Section 6 for the Failsafe suite. Then run `scripts/ci-summary.sh` for the same table.

**Committed CI reports** are under [`reports/ci/`](reports/ci/): one folder per recorded run, holding the summary and the raw reports from the artifact. [`reports/ci/pr44-d0bdd3e/`](reports/ci/pr44-d0bdd3e/ci-summary.md) is the run for the iteration 2 release code (PR #44, run 47974924473). The tagged release commit differs from it only by these committed report files. The CI run on the release tag itself is listed under **Actions → CI**.

---

## 10. Third-Party Code Disclosure

**Code included in the repository:**

| Code | Location | Source |
|---|---|---|
| Apache Maven Wrapper 3.3.4 scripts (Apache License 2.0) | `study-mate/mvnw`, `study-mate/mvnw.cmd`, `study-mate/.mvn/wrapper/maven-wrapper.properties` | Generated by the Apache Maven Wrapper, https://maven.apache.org/wrapper/. The scripts download Maven 3.10.0 from Maven Central on first use. |

No other third-party source code is copied into the repository. Libraries and tools are declared in `study-mate/pom.xml` and downloaded from Maven Central at build time:

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-data-jpa`, `spring-boot-starter-webmvc` | Web framework, JPA/ORM |
| `org.postgresql:postgresql` | PostgreSQL JDBC driver (production datastore, Supabase) |
| `com.h2database:h2` | In-memory database for tests and local demos |
| `org.projectlombok:lombok` | Generates getters/setters/constructors on entities and DTOs |
| JUnit 5, Mockito, AssertJ, Spring MockMvc (via the Spring Boot test starters) | Testing |
| `org.jacoco:jacoco-maven-plugin` | Coverage reporting |
| `maven-checkstyle-plugin` with its bundled `google_checks.xml` | Style checking |
| `maven-pmd-plugin` | Static analysis |
| `com.spotify.fmt:fmt-maven-plugin` (run from the command line only, not in `pom.xml`) | google-java-format formatting |

---

## 11. Project Management

Tasks for each team member are tracked with **GitHub Issues** and a **GitHub Projects** board:

- **Project board:** [StudyMate — Iterations 1 & 2](https://github.com/users/hyunwoo-kang0514/projects/1/views/1) (public and linked to this repository, so the Mentor and Instructor can view it without an invite). Each issue shows its assignee, status (Todo / In Progress / Done) and linked pull requests.
- **Issues:** https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues?q=is%3Aissue

| Issue | Task | Owner |
|---|---|---|
| [#10](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/10) | Project setup: Spring Boot, PostgreSQL/Supabase, H2 test config, CI | Hyunwoo Kang (hyunwoo-kang0514) |
| [#11](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/11) | Find Compatible Study Groups (`GET /api/find`) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#12](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/12) | Register Student (`POST /api/students`) | Kevin Chuang (kchua220) |
| [#13](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/13) | Join Study Group (`POST /api/join`) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#14](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/14) | Register / Update / Get Study Preference | Ugorji Benjamin Barrah (ubb2000) |
| [#15](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/15) | Create Study Group (`POST /api/groups`) | Hyunwoo Kim (hywkim-brian) |
| [#16](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/16) | Leave Study Group (`POST /api/leave`) | Ziyue Fang (Tobbs2005) |
| [#17](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/17) | Iteration 1 cleanup: Checkstyle, preference 404 fixes, reports | Ziyue Fang (Tobbs2005) |
| [#18](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/18) | Document AI usage for every component | All members |
| [#19](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/19) | Tag the first-iteration release on `main` | All members |
| [#46](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/46) | Iteration 2 Find / Join: partition, integration and concurrency tests; bug fixes (PRs #36, #42) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#47](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/47) | Iteration 2 Register Student: testing, bug fixes, static analysis audit (PRs #34, #35) | Kevin Chuang (kchua220) |
| [#48](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/48) | Iteration 2 cloud deployment (Cloud Run + Cloud SQL) and Create Study Group tests (PRs #37, #39, #40) | Hyunwoo Kim (hywkim-brian) |
| [#49](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/49) | Iteration 2 Leave Study Group: tests, CI reports, API docs (PR #38) | Ziyue Fang (Tobbs2005) |
| [#50](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/50) | Iteration 2 Study Preference: error handling and documentation (PR #41) | Ugorji Benjamin Barrah (ubb2000) |
| [#51](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/51) | PrepPal client and client/service end-to-end tests ([preppalAI](https://github.com/hyunwoo-kang0514/preppalAI) PRs #1, #2) | Hyunwoo Kang (hyunwoo-kang0514) |
| [#52](https://github.com/hyunwoo-kang0514/COMSW4156-TeamProject/issues/52) | Final release: static analysis after report, final reports, release tag (PR #44) | Hyunwoo Kang (hyunwoo-kang0514) |

Every component was developed on its own branch and merged into `main` through a pull request.

---

## 12. AI Documentation

**Tool used:** Claude Code (Anthropic), via its CLI/terminal integration (model: Claude Opus/Sonnet 5 family, accessed through Hyunwoo Kang's Claude account).

**How it was used (this component — Find Compatible Study Groups / Join Study Group):**
- Generated the full unit test suite in `study-mate/src/test/java/com/studymate/controller/ApiControllerTest.java` from scratch, based on the existing `MatchingServiceTest`/`StudyGroupServiceTest` Mockito patterns already in the repo.
- Debugged and fixed real bugs found while writing/running those tests and while doing manual API testing:
  - A double-`@RequestBody` parameter bug on `POST /api/join` that would have failed at runtime over real HTTP (fixed by introducing `JoinGroupRequest` DTO — see `study-mate/src/main/java/com/studymate/dto/JoinGroupRequest.java`).
  - `GET /api/find` incorrectly used `@RequestBody` for a GET request's `studentId`; changed to `@RequestParam`.
  - `joinStudyGroup` previously returned `400` when the student was already a member, instead of the idempotent `200` the proposal requires; fixed in `ApiController.java`.
  - `StudyGroupService.joinGroup()` never actually persisted the new membership to the database (missing `repository.save()` call); fixed, and verified live against the real Supabase Postgres instance.
  - A stale/orphaned foreign-key constraint in the production Postgres schema that silently blocked saving preference sub-collections (see Section 7).
- Wrote the local API-test fixture (`study-mate/src/test/resources/local-seed.sql`) and the cURL test script (`study-mate/scripts/api-test-find-join.sh`).
- Drafted and polished this README (English; original proposal content provided in Korean/English by the team was translated/organized into the structure above).

**Representative prompts used:**
- "Based on the code I wrote for APIController write a test code for APIControllerTest"
- "Based on the code I wrote and Postgres DB instance write Curl Command" (while doing this, Claude found and fixed the bugs listed above)
- "Refine README in more formal and structured way"

**Claude attribution:** AI-authored or AI-debugged portions described in this Claude section are marked inline with a comment (e.g., `// AI-generated (Claude Code)` / `// AI-fixed (Claude Code)`) at the top of each affected file or at the specific changed lines, including test code (`ApiControllerTest.java`, the updated `joinGroup` test in `StudyGroupServiceTest.java`), so changes are traceable even after manual review/edits.

**Estimated token usage (this component, this session):** ~400,000–600,000 tokens (combined input + output, including tool/command output consumed as context). This is a rough self-reported estimate based on session length and complexity, not an exact billing figure — for the precise number, pull actual usage from the Claude Code session cost report (`/cost`) or the Anthropic Console usage dashboard tied to the account used.

**Iteration 2 (Claude Code, Claude Opus 5.5, CLI, Hyunwoo Kang's account).** Code written without AI is not marked: `MatchingService` and `MatchingServiceTest` were written by Hyunwoo Kang, and so were the iteration 2 partition tests in `MatchingServiceTest`, `StudyGroupServiceTest` (`CanJoin`) and most of `FindJoinIntegrationTest` (its AI-generated helpers are marked). Claude Code was used for the following, each marked inline with `AI-generated (Claude Code)` or `AI-fixed (Claude Code)` and reviewed by Hyunwoo Kang:
- Reviewed the find/join component against the T4 rubric, then found and fixed three defects listed under [Find/join defects and verification](#findjoin-defects-and-verification): concurrent joins overfilling a group (`StudyGroupRepository.reserveSeat`, `StudyGroupService.joinGroupAtomically`), missing key-ownership checks on find and join (`ApiController`), and the empty-style score (`MatchingService.getStyleScore`, plus input guards in `getSizeScore` and `getOverlapMinutes`).
- Added the invalid and boundary partitions `MF-4`, `MS-6`–`MS-7`, `MY-4`–`MY-6`, `MO-6`–`MO-10`, `MT-5`, `MG-3`–`MG-4`, `JG-2`–`JG-4`, `F8`, `J7`, `J9`–`J11`, the `0`/`-1` cases of `F2`/`J2`/`J3`, and the `J5` last-seat boundary. Wrote `ConcurrentJoinApiTests` (whole class) and updated `api-test-find-join.sh` and the README tables for find/join.

Representative prompts (translated from Korean):
- "Fetch the latest main, then check my part, find and join, against this rubric." (rubric pasted)
- "Fix everything you listed, only for find and join, without conflicting with teammates' code, and document the partitions so nothing loses points. Write what was changed in the commit message."

**Token usage (iteration 2):** about 50,000 tokens (input + output, estimate).

### Leave Study Group component (Ziyue Fang)

**Tool used:** Claude (Anthropic), model Claude Opus 5.5, via Ziyue Fang's Claude account.

**What it generated (all reviewed by Ziyue Fang and marked inline with `AI-generated` comments, following the team convention):**
- `POST /api/leave` handler in `ApiController.java` and `StudyGroupService.leaveGroup()`.
- `dto/LeaveGroupRequest.java`.
- `controller/LeaveStudyGroupControllerTest.java` and the `leaveGroup` tests at the end of `service/StudyGroupServiceTest.java`.
- `scripts/api-test-leave.sh`.
- The `/api/leave` parts of this README, plus the `NON_KEYWORDS=YEAR,DAY` fix to the local H2 run command (found while running the API tests).
- The preference 404 fix: `POST /api/`, `PUT /api/{id}` and `GET /api/{id}` now return 404 for a missing student or preference (and 400 for a body without an id) instead of a 500, and `POST /api/` now works over HTTP. Changes are in `PreferenceService.java` and the three preference handlers in `ApiController.java`, with new tests in `PreferenceServiceTest.java` and `LiveStudyMateApiTests.java`.
- The identity counter restart in `src/test/resources/local-seed.sql`, so new students and groups can be created on the local H2 instance.
- The Checkstyle cleanup (commit `ffa913c`): reformatting every main and test source file to Google Java Style, adding missing class Javadoc, and replacing star imports. These changes are formatting and Javadoc only and don't change behavior, so those files aren't marked line by line. The `pom.xml` setting that makes any Checkstyle warning fail the build is marked.

**Prompts used:**

1. Understand first: "Read the `harry/matching` branch, especially `/api/join`, `StudyGroupService.joinGroup()`, the entities and tests. Summarize the conventions I should follow and which tables and columns leaving a group touches. Don't write code yet."
2. Design the contract: "Propose the API contract for Leave Study Group: method/path, request body and status codes. List every failure case (student or group missing, not a member, owner leaving, last member, repeated requests) with a status code for each, and justify 400 vs 404 vs 403. Keep it consistent with `/api/join`."
3. Implement in steps: "Implement the DTO and `leaveGroup()` service first, then the controller, based on the contract we agreed on. Make sure the membership change actually persists (join had a missing `save()` bug). Show me the diff after each step."
4. Test deliberately: "Write a test plan covering every failure case, then implement unit tests (mocked repos, MockMvc) and a cURL script that checks the row is really gone. Run `./mvnw verify` and report any uncovered branches."
5. Review and document: "Review your code as a strict reviewer (races, error consistency, Checkstyle/PMD). Then split the work into commits that each compile, write the README section in the `/api/join` format, and list the open questions I should bring to the team."
6. Bug check and Checkstyle fixes: "Now that every component is merged, run each endpoint over HTTP against the local H2 instance and list anything that returns a 500 or doesn't match the README. Fix the bugs you find with a failing test first. Then make the whole codebase, including tests, Checkstyle-clean under Google style without changing behavior, and make `./mvnw verify` fail on any Checkstyle warning."

**Token usage (iteration 1):** about 6,000,000 tokens total (input + output) across all of the prompts above.

**Iteration 2 (Claude Code, Claude Opus 5.5, Claude desktop app, Ziyue Fang's account).** Generated, then reviewed by Ziyue Fang and marked inline:
- `service/LeaveGroupServiceTest.java`, the regrouped `controller/LeaveStudyGroupControllerTest.java`, and `LeaveGroupIntegrationTest.java` (partitions, boundaries, two-client and persistence checks).
- The "Leave Study Group testing" partition tables in Section 6.
- The CI workflow split and report upload in `.github/workflows/ci.yml`, `study-mate/scripts/ci-summary.sh`, and the Section 9 CI documentation.
- The endpoint summary and call-order table in Section 3.

Example prompts:
1. "Finish my iteration 2 checklist items for `POST /api/leave`: unit tests with equivalence partitions and boundaries using `@Nested` and `@ParameterizedTest`, API tests for every status code with partition IDs, a two-client test, a persistence read-back, a class test, and a MockMvc + H2 integration test like `RegisterStudentIntegrationTest`."
2. "Write the partition doc in the format `ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test`."
3. "Make CI run style, static analysis, and all test levels as separate steps, keep the reports, and document the endpoints' call order and how to build and test through CI."

**Token usage (iteration 2):** about 1,500,000 tokens (input + output, estimate).



### Create Study Group component (Hyunwoo Kim)

OpenAI Codex also helped organize the create-group tests into nested suites, add the capacity-3 and distinct-client checks, and map partition IDs to tests.

**Tool used:** OpenAI Codex through the Codex application.

**What it generated (marked inline with `AI-generated` ):**

- `POST /api/groups` handler in `ApiController.java`, including request handling and HTTP error responses.
- Group-creation logic in `StudyGroupService`, including input validation, creator membership, and database persistence.
- `request/CreateStudyGroupRequest.java`, defining accepted input fields and rejecting server-controlled fields.
- `request/CreateStudyGroupRequestTests.java`, `service/StudyGroupCreationTests.java`, and `controller/StudyGroupCreationApiTests.java`.
- `api/LiveStudyMateApiTests.java`, exercising endpoints through HTTP and checking saved data.
- `api/PostgresStudyMateApiIt.java`, PostgreSQL test configuration, and Maven/CI settings for running API tests against PostgreSQL.
- README documentation covering endpoint inputs, outputs, status codes, side effects, example requests, and test instructions.


**Representative example prompts:**

- “Create a request class for study-group creation. Accept the group name, course, capacity, schedules, study styles, meeting mode, and creator ID. Reject server-controlled fields.”
- “Implement group creation in `StudyGroupService`. Validate the input, add the creator as the first member, and save the group.”
- “Add `POST /api/groups` to `ApiController`, following our existing conventions. Return appropriate success and error responses.”
- “Isolate each PostgreSQL test run in a temporary schema and remove it afterward.”
- “Document the endpoint’s inputs, outputs, errors, side effects, and example usage in the README.”

**Illustrative token usage:** 100,000-200,000 tokens. 

### Iteration 2 (Hyunwoo Kim)


**What Codex helped implement and verify**

- Organized the create-group service and controller tests into JUnit `@Nested` suites. Added a test for group capacity `3`, one above the minimum, and a parameterized test for registered creator IDs `1` and `2`.
- Added a distinct-API-key assertion to the existing two-student test in `FindJoinIntegrationTest.java`. 
- Documented 19 unit partitions and 11 API partitions for `POST /api/groups` in the README. 
- Added the Cloud SQL PostgreSQL connector to `pom.xml` and configured `application.properties` to use Cloud Run’s assigned port. Documented how to call the public API, redeploy the service, and supply the database password through Secret Manager.
- Wrote and ran `study-mate/scripts/verify-gcp-api.py` against the deployed service. This is a literal translation of our preexisting supabase tests to gcp version

**Representative prompts from this iteration**

- “Implement these tests into nested suites and update the tables accordingly.”
- “Give me an example of a README structure for public access and redeployment”
- “CAn you suggest an equivalent test version of this (supabase db) for our new gcp endpoint (including the tests) ?”

**Token usage:** 100,000-200,000 tokens

### Register Student component (Kevin Chuang)

**Tools:** OpenAI Codex (Codex application) and ChatGPT (OpenAI).

- **Iteration 1:** AI-assisted implementation, testing, and debugging of student registration.
- **Iteration 2:** Test expansion, boundary analysis, bug investigation, static analysis, and documentation.
- ChatGPT was used for planning and rubric clarification.

AI-assisted code and tests are marked with inline attribution comments.

**Representative prompts:**

- “Expand registration tests to cover valid and invalid equivalence partitions.”
- “Investigate concurrent duplicate registration.”
- “Verify boundary values and database persistence.”
- “Perform static analysis to identify potential correctness issues.”

**Token usage:** Self-reported estimates are approximately 1.9M processed tokens for StudyMate and 800k for PrepPal, including cached input and repeated context. Exact ChatGPT and Iteration 1 token usage is unavailable. The [measured usage report](reports/static-analysis-t4/codex-usage.txt) and [final verification checkpoint](reports/static-analysis-t4/final-codex-usage.txt) record the local session totals separately.

### Study Preference component (Ugorji Benjamin Barrah)

**Tool used:** Claude (Anthropic), via the Claude app (model: Claude Opus 5.5), accessed through Ugo Barrah's Claude account.

**How it was used (this component — Add / Update / Get Study Preferences):**

* Wrote most of the unit tests for this component, including the preference-endpoint tests (`POST /api/`, `PUT /api/{id}`, `GET /api/{id}`) in `study-mate/src/test/java/com/studymate/controller/ApiControllerTest.java`, following the existing Mockito Arrange/Act/Assert patterns

* Helped debug errors in `PreferenceService.java`, `ApiController.java`, and the `Preference` entity found while building and manually testing the endpoints:
   * **Spring wiring and repository typing:** the controller and service created their dependencies with `new` instead of constructor injection, a `final` field had no constructor to set it, and `PreferenceRepository` extended a raw `JpaRepository` (no `<Preference, Long>`), so `save()` returned `Object`. Fixed with constructor injection (`@AllArgsConstructor`) and the correct generics.
   * **`Optional` handling in update/get:** `findById()` returns `Optional<Preference>`, which was assigned directly to a `Preference`. Fixed with `.orElseThrow(...)`. The update also stopped modifying the primary key, which would have caused a Hibernate "identifier altered" error.
   * **Linking `Preference` to `Student` with a shared primary key:** `Student`'s `mappedBy = "student"` pointed to a field that didn't exist, and the relationship annotations were attached to the wrong field (`school`). Fixed with a `@OneToOne` + `@MapsId` `student` field, `@JsonIgnore` to prevent JSON infinite recursion, and setting the `Student` in `addStudentStudyPreferences()` before saving.
   * **CI `./mvnw verify` failures:** the app ran locally, but CI failed on PMD violations (unused and duplicate imports in `ApiController.java`, `PreferenceService.java`, and `Preference.java`). Fixed by removing them and running `./mvnw clean verify` locally before pushing.
* Helped draft the Javadoc comments for the preference service methods and the API Reference entries for the three preference endpoints in this README.

**Representative prompts used:**

* "What is wrong with my project from seeing this error code?" (with the Maven / Spring stack trace pasted)
* "Add tests in this format for the other 3 API controller tests."

All AI-authored or AI-debugged code in this component is marked inline with the same comment markers used elsewhere in this README (e.g., `// AI-generated (Claude)` / `// AI-fixed (Claude)`), at the top of each affected file or at the specific changed lines, including test code in `ApiControllerTest.java`, so changes remain traceable after manual review and edits.

**Estimated token usage (this component):** ~150,000–250,000 tokens (combined input + output of the conversation). This is a rough self-reported estimate based on conversation length, not an exact billing figure. Actual processed tokens are higher, because earlier conversation context is re-read on each turn.

### Token usage summary

| Member | Component | Tool                                    | Total tokens |
|---|---|-----------------------------------------|--|
| Hyunwoo Kang | Find / Join Study Group | Claude Code (Anthropic)                 | ~400,000–600,000 (iteration 1) + ~50,000 (iteration 2) (estimates) |
| Ziyue Fang | Leave Study Group, iteration 1 fixes, iteration 2 leave tests and CI | Claude Opus 5.5 (Anthropic)             | ~6,000,000 (iteration 1) + ~1,500,000 (iteration 2, estimate) |
| Hyunwoo Kim | Create Study Group, live and PostgreSQL API tests | OpenAI Codex                            | ~100,000–200,000 (self-reported estimate) |
| Kevin Chuang | Register Student and T4 audit | OpenAI Codex, ChatGPT | ~1.9M StudyMate + ~800K PrepPal (Codex estimate); ChatGPT unavailable |
| Ugorji Benjamin Barrah | Study Preference | Claude Opus 5.5 (Anthropic, Claude app) | ~150,000–250,000 (self-reported estimate) |

---

## 13. Final Verification

**Iteration 2 (final) project-wide record**, run from `study-mate/` on December 7, 2026 with every component merged. The CI evidence for PR #44 and merged main `382b959cf42c0016fb9390fa27ae0c3609b0180b` have the same `study-mate` tree (`d6c25482a35424430705ecccf6666c33339280c0`):

| Check | Command | Result | Report |
|---|---|---|---|
| Style | `./mvnw -B checkstyle:check` | 0 violations | [reports/t4-final/checkstyle-result.xml](reports/t4-final/checkstyle-result.xml) |
| Static analysis | `./mvnw -B compile pmd:check` | 0 violations | [reports/t4-final/pmd.xml](reports/t4-final/pmd.xml) |
| Tests and coverage | `./mvnw -B verify` | 541 tests, 0 failures, 0 errors; 96.34% branch coverage | [reports/t4-final/jacoco-coverage.csv](reports/t4-final/jacoco-coverage.csv) |
| CI (adds the PostgreSQL Failsafe suite) | GitHub Actions `-Ppostgres-api verify` | Checkstyle 0, PMD 0; 536 Surefire + 56 Failsafe tests, 0 failures; 97.97% branch coverage | [reports/ci/pr44-d0bdd3e/ci-summary.md](reports/ci/pr44-d0bdd3e/ci-summary.md) |

See the [Register Student T4 clean verification](reports/register-student-t4/verification.txt) for the registration-specific PostgreSQL run and before/after reports.

Iteration 1 project-wide record, run from `study-mate/` with every component merged:

```text
./mvnw verify

Tests run: 187, Failures: 0, Errors: 0, Skipped: 0
You have 0 Checkstyle violations.
PMD violations: 0
Branch coverage: 91.01% (162/178)
BUILD SUCCESS
```

cURL scripts against the local H2 instance: `api-test-find-join.sh` 9/9 passed, `api-test-leave.sh` 11/11 passed. The checked-in reports are in [`reports/`](reports/).

---

## 14. Changes from Iteration 1 to Iteration 2

<!-- AI-assisted (Claude app), reviewed by Ugorji Benjamin Barrah. -->

What behaves differently in the final iteration 2 service compared with iteration 1, and why.

| Area | Change in iteration 2 | Reason |
|---|---|---|
| Deployment | The service runs on Google Cloud Run with its data in PostgreSQL on Cloud SQL, so clients on other machines can call it (see "Use the hosted StudyMate API"). | Iteration 2 requires the API to be reachable remotely by API tools and by our client. |
| Register Student (`POST /api/students`) | Two concurrent registrations of the same `studentId` now give one `201` and one `409` (the loser used to get `500`). A text field longer than 255 characters is now `400` (it used to reach the database and give `500`). `year` must be 1 to 5 (iteration 1 accepted any positive number). | Found by the PostgreSQL integration tests; a client mistake should never be a server error. A bounded `year` means the same thing (year of study) for every student. |
| Study preferences (`POST /api/`, `PUT /api/{id}`) | Values are now checked and invalid ones get `400` (iteration 1 stored anything): course required (1–255 characters); meeting mode `IN_PERSON`, `ONLINE`, `HYBRID` or `ANY`; preferred group size 2 to 5 (less than the maximum group size of 6); at least one study style from a fixed list of eleven (`Online`, `In person`, `Alone`, `With music`, `Collaborative`, `Practice tests`, `Flashcards`, `Discussion`, `Practice`, `Focused`, `Independent`, any letter case, stored as sent), no duplicates. Time slots are not limited. `PUT /api/{id}` now answers `400` for invalid values instead of an unhandled error. | The proposal says the call fails when preference information is missing or invalid. An invalid preference could never match a group, or scored wrongly. |
| Find (`GET /api/find`) | Returns `403` unless the API key belongs to the student. Groups with more members than their maximum are no longer recommended. A preference with no study style scores `0` style points (it used to score full points, or `500` for a missing list). Time slots with a missing time are skipped instead of causing `500`. | Found by the find partition tests and static analysis (SA-03, SA-04); one client must not read another student's matches. |
| Join (`POST /api/join`) | Returns `403` unless the API key belongs to the student. A missing body, `studentId` or `groupId` is `400` (it used to be `500`). Concurrent joins can no longer overfill a group: the seat is taken with a single conditional update. | Found by the join partition and concurrency tests (`J7`, `J8a`–`J8c`, `J10`); one client must not add another student to a group. |
| Client | New: PrepPal, a separate client with a Study Groups tab and an AI tutor tab, uses StudyMate only through its documented HTTP API. | Iteration 2 requires a client that would work with any service implementing the same API. |

`POST /api/groups` and `POST /api/leave` behave as in iteration 1; iteration 2 added tests for them but found no defects that changed their behavior.

**Known gaps carried into the next iteration:** a preference with meeting mode `ANY` matches no group until `MatchingService` expands it to the three group modes; the preference endpoints and `POST /api/groups` do not yet check that the API key belongs to the student; groups still accept any study-style text, and matching compares styles exactly.

---

## 15. Study Preference Partition Doc (Iteration 2)

<!-- AI-assisted (Claude app), reviewed by Ugorji Benjamin Barrah. -->

| Test class (under `study-mate/src/test/java/com/studymate/`) | Level | Scope and dependencies |
|---|---|---|
| `service/PreferenceServiceTest.java` | Unit + class | Real `PreferenceService` with Mockito `PreferenceRepository` and `StudentRepository`. `@Nested` groups `Add`, `ValueRules`, `Update`, `Get` and a class test `Lifecycle`, whose repository mock is backed by a map so add, get and update see each other's writes. Boundaries use `@ParameterizedTest`; a shared `valid(id)` fixture builds each preference. |
| `controller/PreferenceControllerTest.java` | API (mocked) | Calls the three `ApiController` preference methods directly with every service mocked; checks each status code and that the service is not called when the key is wrong. |
| `PreferenceIntegrationTest.java` | Internal integration | MockMvc + H2, no mocks. Integrates `ApiController`, `StudyMateApiService`, `StudentService`, `PreferenceService`, the JPA repositories, Jackson binding and H2; the last test adds `StudyGroupService` and `MatchingService` (`GET /api/find`). Students are created through `POST /api/students`, groups through `POST /api/groups`. Every stored value is read back from the database after clearing the persistence context, and also through a second request. |
| `api/PostgresStudyMateApiIt.java` (4 `preference…` test methods) | External integration | Real HTTP against PostgreSQL in a disposable schema: create, replace, update and read with SQL checks; group-size boundaries 1, 2, 5, 6; the `course` column limit read from the database metadata; unknown students and invalid values store nothing. |

### Unit partitions: `PreferenceService`

Order of checks in `addStudentStudyPreferences`: id → student lookup → values. In `updateStudentStudyPreferences`: preference lookup → student lookup → values. So "not found" wins over "invalid" (`PS15`), and nothing is changed or saved when any value is invalid (`PS10`).

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `PS1` | New preference, valid values | Valid | COMS4156, ONLINE, size 3, `["Collaborative"]`, Monday 14:00–16:00 | Saved with the student attached | `PreferenceServiceTest.Add.newPreferenceCopiesValuesAndAttachesStudent` |
| `PS2` | Preference already exists | Valid | second save with MATH200, HYBRID | Same entity updated and saved; still one row | `PreferenceServiceTest.Add.existingPreferenceIsReplacedInPlace`; `PreferenceIntegrationTest.Create.savingAgainReplacesTheOnePreference` |
| `PS3` | No id | Invalid | `id` null | `IllegalArgumentException`, no lookup, no save | `PreferenceServiceTest.Add.missingIdThrows` |
| `PS4` | Id of no student | Invalid | `8` | `NoSuchElementException`, no save | `PreferenceServiceTest.Add.studentNotFoundThrows` |
| `PS5a` | Course blank | Invalid | null, `""`, `" "`, `"\t "` | `IllegalArgumentException`, nothing saved | `PreferenceServiceTest.ValueRules.blankCourseIsRejected` |
| `PS5b` | Course length in range | Valid | 1 (B), 255 (B), with surrounding spaces | Accepted, stored trimmed | `PreferenceServiceTest.ValueRules.courseAtLengthBoundariesIsAccepted`; `PreferenceIntegrationTest.Create.courseAtLengthBoundariesIsAccepted` |
| `PS5c` | Course too long | Invalid | 256 (B) | `IllegalArgumentException` | `PreferenceServiceTest.ValueRules.courseJustAboveMaximumLengthIsRejected`; `PostgresStudyMateApiIt.preferenceCourseAtPostgresColumnBoundary` (column size − 1, = , + 1) |
| `PS6a` | Known meeting mode | Valid | `IN_PERSON`, `ONLINE`, `HYBRID`, `ANY` | Accepted | `PreferenceServiceTest.ValueRules.knownMeetingModesAreAccepted`; `PreferenceIntegrationTest.Create.anyMeetingModeIsAccepted` |
| `PS6b` | Unknown meeting mode | Invalid | null, `""`, `online`, `any`, `in-person`, `IN PERSON`, `" ONLINE"`, `REMOTE` | `IllegalArgumentException` | `PreferenceServiceTest.ValueRules.unknownMeetingModeIsRejected` |
| `PS7a` | Group size in range (less than the maximum of 6) | Valid | 2 (B lowest), 3, 5 (B highest) | Accepted | `PreferenceServiceTest.ValueRules.groupSizeInRangeIsAccepted`; `PreferenceIntegrationTest.Create.groupSizeInRangeIsAccepted`; `PostgresStudyMateApiIt.preferenceGroupSizeBoundaries` |
| `PS7b` | Group size out of range | Invalid | 1 (B below), 0 (field left out), −1, `Integer.MIN_VALUE`, 6 (B: equal to the maximum), 7, `Integer.MAX_VALUE` | `IllegalArgumentException` | `PreferenceServiceTest.ValueRules.groupSizeOutsideRangeIsRejected`; `PreferenceIntegrationTest.Create.missingGroupSizeReturnsBadRequest`; `PostgresStudyMateApiIt.preferenceGroupSizeBoundaries` |
| `PS8a` | Allowed study styles | Valid | each of the 11 alone; all 11 at once (B); `[" flashcards ", "DISCUSSION", "focused", "independent"]` | Accepted, stored as sent (trimmed), order kept | `PreferenceServiceTest.ValueRules.eachAllowedStudyStyleIsAccepted`, `studyStylesAreStoredAsSentAndTrimmed`, `allElevenStudyStylesAtOnceAreAccepted`; `PreferenceIntegrationTest.Create.studyStylesAreStoredAsSent` |
| `PS8b` | No study styles | Invalid | null, `[]` (B: 0 styles) | `IllegalArgumentException` | `PreferenceServiceTest.ValueRules.missingStudyStylesAreRejected` |
| `PS8c` | Invalid style entry | Invalid | `[null]`, `["Flashcards", null]`, `[""]`, `[" "]`; not one of the 11: `focus`, `Independant`, `Discussions`, `Practice test`, `Flash cards`, `Inperson`; duplicates `["Flashcards","Flashcards"]`, `["Flashcards","flashcards"]`, `["DISCUSSION","discussion"]` | `IllegalArgumentException` | `PreferenceServiceTest.ValueRules.invalidStudyStyleEntriesAreRejected` |
| `PS9a` | Ordinary time slots | Valid | 1-minute slot (B), 00:00–23:59 (B: whole day), touching slots, same times on different days | Accepted | `PreferenceServiceTest.ValueRules.validTimeSlotsAreAccepted`; `PreferenceIntegrationTest.Create.wholeDaySlotIsAccepted` |
| `PS9b` | Unusual time slots (not limited) | Valid | zero-length (B), reversed, overlapping by 1 minute (B), missing day or end, `[]` (B: 0 slots), null | Stored as sent | `PreferenceServiceTest.ValueRules.timeSlotsAreNotLimited`; `PreferenceIntegrationTest.Create.timeSlotsAreNotLimited` |
| `PS9c` | Not a time at all | Invalid | `24:00` (B), `25:00`, `12:60` (B), `-01:00`, `2:00 PM`, `noon` | `400` from Spring when the JSON is read; nothing stored | `PreferenceIntegrationTest.Create.invalidClockTimeReturnsBadRequest` |
| `PS10` | Rejected request | Valid | any `PS5`–`PS8` invalid case | Nothing saved, stored values unchanged | `PreferenceServiceTest.ValueRules` (every rejected case) |
| `PS11` | Valid update | Valid | MATH200, IN_PERSON, size 5, `["Flashcards"]`, Tuesday; body id 999 | All fields copied, student attached, stored id kept | `PreferenceServiceTest.Update.copiesAllFieldsAndAttachesStudent`, `keepsOriginalId` |
| `PS12` | Update, no preference | Invalid | `99` | `NoSuchElementException`, student not looked up | `PreferenceServiceTest.Update.preferenceNotFoundThrows` |
| `PS13` | Update, preference but no student | Invalid | `5` | `NoSuchElementException`, no save | `PreferenceServiceTest.Update.studentNotFoundThrows` |
| `PS14` | Update with an invalid value | Invalid | size 1 (B) | `IllegalArgumentException`, existing preference unchanged | `PreferenceServiceTest.Update.invalidValuesAreRejectedAndExistingIsUnchanged` |
| `PS15` | Not found and invalid at once | Invalid | unknown student + blank course; missing preference + empty body | `NoSuchElementException` (not found wins) | `PreferenceServiceTest.Add.unknownStudentIsReportedBeforeInvalidValues`; `PreferenceServiceTest.Update.missingPreferenceIsReportedBeforeInvalidValues` |
| `PS16` | Get, preference exists | Valid | `1` | Stored preference returned | `PreferenceServiceTest.Get.returnsPreference` |
| `PS17` | Get, no preference | Invalid | `42` | `NoSuchElementException` | `PreferenceServiceTest.Get.notFoundThrows` |
| `PS18` | Class test: add, get, rejected update, valid update | Valid | add → get → update with `online` → update size 4 → get | The rejected update changes nothing; the valid one is read back; one stored preference | `PreferenceServiceTest.Lifecycle.addGetUpdateAndRejectedUpdateWorkTogether` |

### API partitions: `POST /api/`, `PUT /api/{id}`, `GET /api/{id}`

Checks run in this order: header (`400`, Spring) → key (`401`) → service (`400` invalid, `404` not found). These endpoints never return `409` (saving again replaces the student's one preference) and do not return `403` yet: the owner check needs a change in `ApiController` (see "Changes needed outside preferences" below). On `PUT`, an invalid value raises `InvalidPreferenceException`, whose `@ResponseStatus(BAD_REQUEST)` makes Spring answer `400` without a change to the controller. The mocked column is `PreferenceControllerTest`; the real-class column is `PreferenceIntegrationTest` unless noted.

| ID | Partition | Valid/Invalid | Test values (B = boundary) | Expected | Test |
|---|---|---|---|---|---|
| `PA1` | POST, unknown or blank key | Invalid | `invalid-key`, `""` (B) | `401`, nothing stored | `PreferenceControllerTest.Create.unknownKeyReturnsUnauthorized`; `PreferenceIntegrationTest.Create.unknownKeyReturnsUnauthorized` |
| `PA2` | POST, valid key and values (persistence, two clients) | Valid | `PS1` values; Alice and Bob each save their own | `201` with the preference; a second request (`GET`) and the database show it | `PreferenceControllerTest.Create.validKeyAndValuesReturnCreated`; `PreferenceIntegrationTest.Create.validPreferenceIsStoredAndReadBack`, `groupSizeInRangeIsAccepted` (2, 3, 5), `MultipleClients.eachClientKeepsItsOwnPreference`; `PostgresStudyMateApiIt.preferenceCreateReplaceUpdateAndReadCommitToPostgres` |
| `PA3` | POST, no id | Invalid | `id` left out | `400` | `PreferenceControllerTest.Create.missingIdReturnsBadRequest`; `PreferenceIntegrationTest.Create.missingIdReturnsBadRequest` |
| `PA4` | POST, invalid value | Invalid | blank or null course, `online`, `any`, `REMOTE`, size 1 (B), 0 and 6 (B), `[]` styles, duplicate or blank style, `focus`, `Independant`, 256-char course (B) | `400`, nothing stored | `PreferenceControllerTest.Create.invalidValueReturnsBadRequest`; `PreferenceIntegrationTest.Create.invalidValueReturnsBadRequestAndStoresNothing`, `courseJustAboveMaximumLengthReturnsBadRequest`; `PostgresStudyMateApiIt.preferenceForUnknownStudentOrWithInvalidValuesStoresNothing` |
| `PA5` | POST, id of no student | Invalid | −1, 0 (B), newest + 1 (B), `Long.MAX_VALUE` (B) | `404`, nothing stored | `PreferenceControllerTest.Create.unknownStudentReturnsNotFound`; `PreferenceIntegrationTest.Create.unknownStudentReturnsNotFound` |
| `PA6` | PUT, unknown key | Invalid | `invalid-key` | `401` | `PreferenceControllerTest.Update.unknownKeyReturnsUnauthorized`; `PreferenceIntegrationTest.Update.unknownKeyReturnsUnauthorized` |
| `PA7` | PUT, valid key and values (persistence) | Valid | HYBRID, size 5 | `200`; a second request and the database show the new values | `PreferenceControllerTest.Update.validKeyAndValuesReturnOk`; `PreferenceIntegrationTest.Update.validUpdateIsStoredAndReadBack`; `PostgresStudyMateApiIt.preferenceCreateReplaceUpdateAndReadCommitToPostgres` |
| `PA8` | PUT, invalid value | Invalid | size 6 (B), `online` | `400` (via `@ResponseStatus`), stored preference unchanged | `PreferenceControllerTest.Update.invalidValueIsAnsweredWithBadRequest`; `PreferenceIntegrationTest.Update.invalidUpdateReturnsBadRequestAndKeepsStoredValues` |
| `PA9` | PUT, no preference or no student | Invalid | own id before any POST; `Long.MAX_VALUE` (B) | `404` | `PreferenceControllerTest.Update.missingPreferenceReturnsNotFound`; `PreferenceIntegrationTest.Update.missingPreferenceOrStudentReturnsNotFound`; `PostgresStudyMateApiIt.preferenceForUnknownStudentOrWithInvalidValuesStoresNothing` |
| `PA10` | GET, unknown key | Invalid | `invalid-key` | `401` | `PreferenceControllerTest.Read.unknownKeyReturnsUnauthorized`; `PreferenceIntegrationTest.Read.unknownKeyReturnsUnauthorized` |
| `PA11` | GET, valid key (two clients) | Valid | Alice and Bob each read their own | `200` with the stored values | `PreferenceControllerTest.Read.validKeyReturnsOk`; `PreferenceIntegrationTest.MultipleClients.eachClientKeepsItsOwnPreference` |
| `PA12` | GET, no preference | Invalid | registered student, nothing saved | `404` | `PreferenceControllerTest.Read.missingPreferenceReturnsNotFound`; `PreferenceIntegrationTest.Read.noPreferenceReturnsNotFound`; `PostgresStudyMateApiIt.preferenceForUnknownStudentOrWithInvalidValuesStoresNothing` |
| `PA13` | No `X-API-KEY` header | Invalid | header left out (POST, GET) | `400` (Spring) | `PreferenceIntegrationTest.Create.missingKeyHeaderReturnsBadRequest`, `Read.missingKeyHeaderReturnsBadRequest` |
| `PA14` | Unreadable body | Invalid | `{`, `[]`, `"id":"abc"`, `"preferredGroupSize":"three"`, `"day":"FUNDAY"` | `400` (Spring) | `PreferenceIntegrationTest.Create.unreadableBodyReturnsBadRequest` |
| `PA15` | Non-numeric path id | Invalid | `PUT /api/abc` | `400` (Spring) | `PreferenceIntegrationTest.Update.nonNumericIdReturnsBadRequest` |
| `PA16` | Wrong content type | Invalid | `text/plain` | `415` | `PreferenceIntegrationTest.Create.nonJsonContentTypeReturnsUnsupportedMediaType` |

The stored preference is what matching uses (two clients, same data): `PreferenceIntegrationTest.MultipleClients.storedPreferenceIsUsedByFind` saves Alice's preference through `POST /api/` and checks that `GET /api/find` recommends the group Bob created with the same course, mode, style and time.

### Preference defects and fixes

- **Invalid values were stored.** `POST /api/` and `PUT /api/{id}` saved any values: a blank course, a meeting mode such as `online` that can never match a group (groups accept only `IN_PERSON` / `ONLINE` / `HYBRID`), a group size of 0 or 1, and no study styles. Such a preference could never match, or scored wrongly (an empty style list counted as "all styles shared"). The proposal says the call fails when preference information is missing or invalid. `PreferenceService` now checks these values and the endpoints answer `400`. Found by `PS5`–`PS8`. Time slots are deliberately not limited (`PS9b`).
- **Free-text styles and unbounded sizes.** Any style text and any group size of 2 or more were accepted, so a preference could ask for a 100-person group or use a style no group uses. Styles are now one of eleven allowed values and the size is 2 to 5 (`PS7`, `PS8`).
- **Over-long values reached the database.** A course longer than the 255-character column was sent to the database instead of being rejected. It is now a `400` before any write (`PS5c`, `PostgresStudyMateApiIt.preferenceCourseAtPostgresColumnBoundary`).
- **`PUT /api/{id}` had no `400` path.** Invalid values on update now raise `InvalidPreferenceException`, which Spring answers with `400` (`PA8`), instead of an unhandled exception.

### Changes needed outside preferences (noted, not made in this iteration)

Outside the preference code, only the registration year changed: `StudentService` accepts years 1 to 5, and the year cases in Kevin Chuang's `StudentServiceTest` and `RegisterStudentIntegrationTest` were updated to match (`RS-08`, `RS-09`). The rest is left for the owners of those files; the edits are in `outside-changes-NOT-applied.patch` (shared separately, not committed).

- **Meeting mode `ANY` in matching.** `MatchingService.findCompatibleStudyGroups` compares the mode exactly, so a preference with `ANY` matches no group. It should search `IN_PERSON`, `ONLINE` and `HYBRID` when the mode is `ANY`. Owner: Hyunwoo Kang.
- **Owner check (`403`).** Any registered key can create, change or read any student's preference. `ApiController`'s three preference handlers should compare the key with the student's key, as `POST /api/leave` does.
- **Group styles.** `POST /api/groups` still accepts any style text, and matching compares styles exactly (including letter case), so a group's style counts only if spelled like the preference's. Groups could use the same eleven styles. Owner: Hyunwoo Kim.
- **PrepPal client (no test affected).** Its group-size field allows 6 or more and its registration form allows years above 5; the service now answers `400` for those. Owner: Hyunwoo Kang.