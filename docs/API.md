# ClassSync REST API Reference

Base URL: `/api/v1`. Send `Authorization: Bearer <jwt>` except on public endpoints. Errors use the `ApiError` JSON format (see [epics/CONVENTIONS.md](epics/CONVENTIONS.md) §3). Interactive docs: `/swagger-ui.html`.

Each epic appends its endpoints here in the same PR that adds them.

## Common

### E9 classroom routes

Historical content routes (including files, assignments, comments, forms, routines, subjects, notices and the assistant) require approved membership in the designated legacy classroom. The existing role and authorship checks still apply. Classroom membership elsewhere cannot open those routes.

All paths below are relative to `/api/v1/classrooms` and require login. Classroom roles come from the membership in the addressed room.

| Method and path | Behavior |
|---|---|
| GET / · POST / | List own memberships, including pending requests; create with `{name, role}` as CR or TEACHER. |
| POST /join | Submit `{key}` for CR approval. Repeating a request preserves its status. |
| GET /{roomId} | Approved member's workspace, available sections and selected section. |
| GET /{roomId}/requests · POST /{roomId}/requests/{userId}/approve | Room CR lists and accepts student requests. |
| POST /{roomId}/representatives | Appoint with `{email}`; teacher creators can appoint a CR, and CRs can promote approved members. |
| POST /{roomId}/sections · POST /{roomId}/sections/{sectionId}/select | Managers add a named section with `{name}`; approved members select a section belonging to this room. |
| POST /{roomId}/student-key/rotate | Room CR replaces the student key. |
| POST /{roomId}/teacher-invite · POST /{roomId}/teacher-invite/revoke | Room CR issues a 24-hour single-use link token or revokes it. |
| POST /teacher-invite/redeem | Signed-in user redeems `{key}` for teacher membership. |
| GET /{roomId}/notices · GET /{roomId}/notices/{id} | Approved members list/search with optional `q`, `page`, `size`, or read one notice. |
| POST /{roomId}/notices | Room CR or teacher publishes with `{title, body, pinned}`; returns 201. |

### Health
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/health | public | none | 200 `{status:"UP"}` | none |

## Auth (E1)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| POST | /api/v1/auth/register | public | `{name, email, password, role?}`; role is `STUDENT` (default) or `CR` | 201 `UserResponse` + `Location` | 400 validation / weak password / role not allowed, 409 email taken |
| POST | /api/v1/auth/login | public | `{email, password}` | 200 `{token, tokenType:"Bearer", expiresIn, user}` | 400, 401 invalid credentials, 403 disabled account |
| POST | /api/v1/auth/logout | authenticated | none (uses the Bearer header) | 204; the token is revoked | 401 |
| GET | /api/v1/auth/me | authenticated | none | 200 `UserResponse` | 401 |

`UserResponse` = `{id, name, email, roles:[…], enabled, createdAt}`. It never contains the password.

## Admin users (E1)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/admin/users?page&size&sort | ADMIN | none | 200 `PageResponse<UserResponse>` | 401, 403 |
| GET | /api/v1/admin/users/{id} | ADMIN | none | 200 `UserResponse` | 401, 403, 404 |
| PUT | /api/v1/admin/users/{id}/roles | ADMIN | `{roles:["TEACHER"]}` | 200 `UserResponse` | 400 (empty, or removing your own ADMIN), 403, 404 |
| PATCH | /api/v1/admin/users/{id}/status | ADMIN | `{enabled:false}` | 200 `UserResponse` | 400 (disabling yourself), 403, 404 |
| DELETE | /api/v1/admin/users/{id} | ADMIN | none | 204 | 400 (deleting yourself), 403, 404 |

`PageResponse<T>` = `{content:[…], number, size, totalElements, totalPages}`.

### Quick curl examples
```bash
API=http://localhost:8080/api/v1

# 1. Register as CR and login
curl -X POST $API/auth/register -H 'Content-Type: application/json' \
     -d '{"name":"Rafi","email":"rafi@kuet.ac.bd","password":"secret123","role":"CR"}'
TOKEN=$(curl -s -X POST $API/auth/login -H 'Content-Type: application/json' \
     -d '{"email":"rafi@kuet.ac.bd","password":"secret123"}' | jq -r .token)

# 2. Check current profile
curl $API/auth/me -H "Authorization: Bearer $TOKEN"

# 3. Create a notice using the JWT token
curl -X POST $API/notices -H "Authorization: Bearer $TOKEN" \
     -H 'Content-Type: application/json' \
     -d '{"title":"CT-2 Tomorrow","body":"CSE 3220 at 10:00 AM in Room 301","pinned":true}'

# 4. Ask the AI (RAG) assistant
curl -X POST $API/assistant/ask -H "Authorization: Bearer $TOKEN" \
     -H 'Content-Type: application/json' \
     -d '{"prompt":"When is CT-2?"}'
```

<!-- E2: Subjects, Routine, Notices -->

## Subjects (E2)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/subjects | authenticated | none | 200 `List<SubjectResponse>` (sorted by code) | 401 |
| GET | /api/v1/subjects/{id} | authenticated | none | 200 `SubjectResponse` | 401, 404 |
| POST | /api/v1/subjects | CR, ADMIN | `{code, title, teacherIds?}` | 201 `SubjectResponse` + `Location` | 400 (validation / non-TEACHER), 401, 403, 404 (missing user), 409 (duplicate code) |
| PUT | /api/v1/subjects/{id} | CR, ADMIN | `{code, title, teacherIds?}` | 200 `SubjectResponse` | 400, 401, 403, 404, 409 |
| DELETE | /api/v1/subjects/{id} | CR, ADMIN | none | 204 | 401, 403, 404, 409 (in use by routine slots or assignments) |

`SubjectResponse` = `{id, code, title, teachers:[{id, name}]}`.

## Routine (E2)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/routine | authenticated | none | 200 `RoutineResponse` (`{days:[{day, slots:[…]}], totalSlots}`) | 401 |
| GET | /api/v1/routine/slots/{id} | authenticated | none | 200 `RoutineSlotResponse` | 401, 404 |
| POST | /api/v1/routine/slots | CR | `{day, startTime, endTime, room, subjectId, teacherId?}` | 201 `RoutineSlotResponse` + `Location` | 400 (endTime <= startTime / non-TEACHER), 401, 403, 404, 409 (overlap) |
| PUT | /api/v1/routine/slots/{id} | CR | `{day, startTime, endTime, room, subjectId, teacherId?}` | 200 `RoutineSlotResponse` | 400, 401, 403, 404, 409 (overlap) |
| DELETE | /api/v1/routine/slots/{id} | CR | none | 204 | 401, 403, 404 |
| POST | /api/v1/routine/undo | CR | none | 200 `RoutineResponse` | 401, 403, 409 (`"Nothing to undo"`) |
| GET | /api/v1/routine/history | Approved legacy CR | none | Own routine changes, newest first, with before/after, operation ID, state and revision | 401, 403 |
| POST | /api/v1/routine/history/{id}/undo or /redo | Approved legacy CR and change creator | `{"revision":0}` from the preview | Updated week. A retry with the same revision after success returns the current week. | 403 membership/role, 404 other actor, 409 stale revision, newer edit, superseded redo or overlap |

## Notices (E2)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/notices?page&size&q | authenticated | none (pinned first, then newest; `q` searches title/body) | 200 `PageResponse<NoticeResponse>` | 401 |
| GET | /api/v1/notices/{id} | authenticated | none | 200 `NoticeResponse` | 401, 404 |
| POST | /api/v1/notices | CR, TEACHER | `{title, body?, pinned}` | 201 `NoticeResponse` + `Location` | 400, 401, 403 |
| PUT | /api/v1/notices/{id} | CR, TEACHER, ADMIN | `{title, body?, pinned}` | 200 `NoticeResponse` | 400, 401, 403 (not author/ADMIN), 404 |
| DELETE | /api/v1/notices/{id} | CR, TEACHER, ADMIN | none | 204 | 401, 403 (not author/ADMIN), 404 |

`NoticeResponse` = `{id, title, body, pinned, author:{id, name}, createdAt, updatedAt}`.

<!-- E3: Assignments, Comments, Files, Forms -->

## Assignments (E3)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/assignments?subjectId&status=pending\|completed&sort=due\|newest\|subject&page&size | authenticated | none (students see only `PUBLISHED`/`CLOSED`; `status` filters by current user's submissions) | 200 `PageResponse<AssignmentResponse>` | 400 (invalid status/sort), 401 |
| GET | /api/v1/assignments/{id} | authenticated | none | 200 `AssignmentResponse` | 401, 404 (missing, or DRAFT requested by STUDENT) |
| POST | /api/v1/assignments | TEACHER, CR | `{title, description?, subjectId, dueAt?, link?, attachmentId?}` | 201 `AssignmentResponse` + `Location` (starts in `DRAFT`) | 400, 401, 403, 404 (missing subject/attachment) |
| PUT | /api/v1/assignments/{id} | TEACHER, CR, ADMIN | `{title, description?, subjectId, dueAt?, link?, attachmentId?}` | 200 `AssignmentResponse` | 400 (validation or CLOSED), 401, 403 (not author/ADMIN), 404 |
| POST | /api/v1/assignments/{id}/publish | TEACHER, CR | none (`DRAFT` → `PUBLISHED`) | 200 `AssignmentResponse` | 400 (not DRAFT), 401, 403 (not author), 404 |
| POST | /api/v1/assignments/{id}/close | TEACHER, CR | none (`PUBLISHED` → `CLOSED`) | 200 `AssignmentResponse` | 400 (not PUBLISHED), 401, 403 (not author), 404 |
| DELETE | /api/v1/assignments/{id} | TEACHER, CR, ADMIN | none | 204 | 401, 403 (not author/ADMIN), 404 |
| POST | /api/v1/assignments/{id}/complete | STUDENT | none | 201 `SubmissionResponse` + `Location` | 400 (not PUBLISHED / CLOSED), 401, 403, 404, 409 (already completed) |
| DELETE | /api/v1/assignments/{id}/complete | STUDENT | none | 204 | 401, 403, 404 |
| GET | /api/v1/assignments/{id}/submissions | TEACHER, CR | none | 200 `List<SubmissionResponse>` | 401, 403, 404 |

`AssignmentResponse` = `{id, title, description, subject:{id, code}, author:{id, name}, dueAt, link, attachment:{id, name, url}?, status, completedByMe, completedCount}`.  
`SubmissionResponse` = `{student:{id, name}, completedAt}`.

## Comments (E3)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/assignments/{id}/comments | authenticated | none (filtered by `CommentVisibilityStrategy`) | 200 `List<CommentResponse>` | 401, 404 |
| POST | /api/v1/assignments/{id}/comments | authenticated | `{text, visibility?}` (`PUBLIC` default, or `TEACHER_ONLY`) | 201 `CommentResponse` + `Location` | 400, 401, 404 |
| DELETE | /api/v1/comments/{id} | authenticated | none | 204 | 401, 403 (not author/ADMIN), 404 |

`CommentResponse` = `{id, assignmentId, author:{id, name}, text, visibility, createdAt}`.

## Files (E3)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| POST | /api/v1/files | TEACHER, CR | `multipart/form-data` (`file`; allowed: pdf, docx, pptx, png, jpg, zip; max 10 MB) | 201 `FileUploadResponse` + `Location` | 400 (empty/size/type), 401, 403 |
| GET | /api/v1/files/{id} | authenticated | none | 200 binary stream with `Content-Disposition: attachment` | 401, 404 |
| DELETE | /api/v1/files/{id} | TEACHER, CR, ADMIN | none | 204 | 401, 403 (not uploader/ADMIN), 404 |

`FileUploadResponse` = `{id, name, url, size}`.

## Forms (E3)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/forms?status=pending\|completed&page&size | authenticated | none (`status` filters by current user's responses) | 200 `PageResponse<ClassFormResponse>` | 400 (invalid status), 401 |
| GET | /api/v1/forms/{id} | authenticated | none | 200 `ClassFormResponse` | 401, 404 |
| POST | /api/v1/forms | CR, TEACHER | `{title, description?, url, deadline?}` | 201 `ClassFormResponse` + `Location` | 400, 401, 403 |
| PUT | /api/v1/forms/{id} | CR, TEACHER, ADMIN | `{title, description?, url, deadline?}` | 200 `ClassFormResponse` | 400, 401, 403 (not author/ADMIN), 404 |
| DELETE | /api/v1/forms/{id} | CR, TEACHER, ADMIN | none | 204 | 401, 403 (not author/ADMIN), 404 |
| POST | /api/v1/forms/{id}/submit | STUDENT | none | 201 `FormSubmissionResponse` + `Location` | 400 (deadline passed), 401, 403, 404, 409 (already submitted) |
| DELETE | /api/v1/forms/{id}/submit | STUDENT | none | 204 | 401, 403, 404 |

`ClassFormResponse` = `{id, title, description, url, deadline, author:{id, name}, submittedByMe, submittedCount, createdAt}`.  
`FormSubmissionResponse` = `{formId, student:{id, name}, submittedAt}`.

See [Classroom Chat & Live Notifications (E4)](#classroom-chat--live-notifications-e4) below for classroom-scoped chat, presence, and live STOMP notifications (legacy `/api/v1/chat/**` routes are preserved for E4 compatibility).

## Assistant (E5)

| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| POST | /api/v1/assistant/ask | authenticated | `{"prompt":"When is the quiz?"}` | 200 `AssistantReply` (`ANSWER`, `CLARIFY`, or `CONFIRM`) | 400 (blank/long prompt), 401, 503 (configured LLM unavailable) |
| POST | /api/v1/assistant/actions/{id}/confirm | CR, TEACHER; action creator | none | 200 `{status:"APPLIED", result}` | 401, 403, 404, 409 |
| POST | /api/v1/assistant/actions/{id}/cancel | action creator | none | 200 `{status:"CANCELLED"}` | 401, 403, 404, 409 |
| POST | /api/v1/assistant/actions/{id}/undo | CR, TEACHER; action creator | none | 200 `{status:"UNDONE"}` | 401, 403, 404, 409 |
| GET | /api/v1/assistant/actions?status=PENDING | CR, TEACHER | optional status (`PENDING` by default) | 200 list of the caller's actions | 400 (invalid status), 401, 403 |

`AssistantReply` = `{type, message, sources:[{type,id,title}], action}`. Question replies use `ANSWER` with source citations; unclear action requests use `CLARIFY`; supported action requests use `CONFIRM` with `{id,summary,before,after}`. Changes are persisted as PENDING and execute only after confirmation. Action status transitions are PENDING → APPLIED or CANCELLED, then APPLIED → UNDONE. When `LLM_API_KEY` is blank, the assistant returns a deterministic fallback answer assembled from matching class documents. Gemini uses `LLM_MODEL` and `LLM_BASE_URL`; optional values are listed in `.env.example`.

## Classroom Section Routine (E11)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/classrooms/{roomId}/routine?sectionId&weekOf | approved classroom member | `weekOf` (`YYYY-MM-DD`, optional; overlays dated exceptions for that Sunday–Saturday week) | 200 `SectionRoutineResponse` | 401, 403, 404 |
| GET | /api/v1/classrooms/{roomId}/routine/meta | approved classroom member | none | 200 `SectionRoutineMetaResponse` (`{sections, subjects, teachers}`) | 401, 403 |
| POST | /api/v1/classrooms/{roomId}/routine/subjects | classroom CR | `{code, title, teacherIds?}` | 201 `SubjectResponse` + `Location` | 400, 401, 403, 409 |
| POST | /api/v1/classrooms/{roomId}/routine/slots | classroom CR | `{sectionId, day, startTime, endTime, room, subjectId, teacherId?}` | 201 `SectionRoutineSlotResponse` + `Location` | 400, 401, 403, 404, 409 (same-section overlap) |
| PUT | /api/v1/classrooms/{roomId}/routine/slots/{slotId} | classroom CR | `{sectionId, day, startTime, endTime, room, subjectId, teacherId?}` | 200 `SectionRoutineSlotResponse` | 400, 401, 403, 404, 409 |
| DELETE | /api/v1/classrooms/{roomId}/routine/slots/{slotId} | classroom CR | none | 204 | 401, 403, 404 |
| POST | /api/v1/classrooms/{roomId}/routine/slots/{slotId}/exceptions | classroom CR | `{date, type: CANCELLED\|RESCHEDULED, startTime?, endTime?, room?, teacherId?, note?}` | 200 `RoutineExceptionResponse` | 400, 401, 403, 404, 409 |
| DELETE | /api/v1/classrooms/{roomId}/routine/exceptions/{exceptionId} | classroom CR | none | 204 | 401, 403, 404 |
| POST | /api/v1/classrooms/{roomId}/routine/copy/preview | classroom CR | `{sourceSectionId, targetSectionId, scope: WEEK\|DAY\|SLOTS, day?, slotIds?, replaceConflicting}` | 200 `RoutineCopyPreview` | 400, 401, 403, 404 |
| POST | /api/v1/classrooms/{roomId}/routine/copy | classroom CR | `{sourceSectionId, targetSectionId, scope: WEEK\|DAY\|SLOTS, day?, slotIds?, replaceConflicting}` | 200 `SectionRoutineResponse` | 400, 401, 403, 404, 409 (replacement confirmation required) |
| GET | /api/v1/classrooms/{roomId}/routine/history | classroom CR | none | 200 `List<SectionHistoryItem>` | 401, 403 |
| POST | /api/v1/classrooms/{roomId}/routine/history/{changeId}/{undo\|redo}?sectionId&weekOf | classroom CR (actor) | `{revision}` | 200 `SectionRoutineResponse` | 401, 403, 404, 409 (conflict / stale revision) |

`SectionRoutineResponse` = `{classroomId, sectionId, sectionName, weekStart, weekEnd, days:[{day, date, slots:[…]}], totalSlots, activeSlots, teacherConflicts}`.  
`RoutineCopyPreview` = `{sourceSectionId, sourceSectionName, targetSectionId, targetSectionName, toAdd, toReplace, teacherConflicts, requiresReplaceConfirmation}`.

## Classroom Feed, Teaching, References & Polls (E12)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/classrooms/{roomId}/feed?sectionId&subjectId&noSubject&type&q | approved member | filters (`sectionId`, `subjectId`, `noSubject=true`, `type=NOTICE\|ASSIGNMENT\|FORM\|POLL`, `q`) | 200 `List<ClassroomFeedItem>` | 401, 403 |
| GET | /api/v1/classrooms/{roomId}/teaching | classroom `CR`, `TEACHER` | none | 200 `MyTeachingResponse` (caller's own coursework & polls) | 401, 403 |
| GET/POST/PUT/DELETE | /api/v1/classrooms/{roomId}/notices (`/{id}`, `/{id}/archive`) | member read; staff create; author modify (`CR` blocked on `TEACHER` notice) | `ClassroomNoticeRequest` (`title, body?, pinned, sectionIds?, subjectIds?`) | 200 / 201 / 204 | 400, 401, 403, 404 |
| GET/POST/PUT/DELETE | /api/v1/classrooms/{roomId}/assignments (`/{id}`, `/publish`, `/close`, `/archive`) | member read (`PUBLISHED`/`CLOSED`); staff create; author modify | `ClassroomAssignmentRequest` (`title, description?, dueAt?, link?, attachmentId?, sectionIds?, subjectIds?`) | 200 / 201 / 204 | 400, 401, 403, 404, 409 |
| POST/DELETE | /api/v1/classrooms/{roomId}/assignments/{id}/complete | classroom `STUDENT` | none | 201 `SubmissionResponse` / 204 | 400 (CLOSED), 401, 403, 404, 409 |
| GET | /api/v1/classrooms/{roomId}/assignments/{id}/submissions | assignment author (`CR` allowed on `CR` item) | none | 200 `List<SubmissionResponse>` | 401, 403, 404 |
| GET/POST/PUT/DELETE | /api/v1/classrooms/{roomId}/forms (`/{id}`, `/{id}/archive`, `/submit`, `/responses`) | member read; staff create; `STUDENT` submit; author view responses | `ClassroomFormRequest` (`title, description?, url, deadline?, sectionIds?, subjectIds?`) | 200 / 201 / 204 | 400, 401, 403, 404, 409 |
| POST/GET/DELETE | /api/v1/classrooms/{roomId}/files (`/{fileId}`) | staff upload; member download; uploader delete | `multipart/form-data` (`file`) | 201 `FileUploadResponse` / 200 stream / 204 | 400, 401, 403, 404, 409 |
| POST/DELETE | /api/v1/classrooms/{roomId}/references (`/{refId}`) | source item author (`CR` blocked on `TEACHER` item) | `{sourceType, sourceId, targetType, targetId}` | 201 `ResolvedReferenceResponse` / 204 | 400, 401, 403, 404, 409 |
| GET/POST | /api/v1/classrooms/{roomId}/polls (`/{pollId}`, `/vote`, `/close`, `/archive`) | member read; staff create; `STUDENT` vote; author close/archive | `PollCreateRequest` (`question, options, identityMode: ANONYMOUS\|NAMED, resultVisibility: AFTER_VOTE\|AFTER_CLOSE, sectionIds?, subjectIds?`) | 200 / 201 | 400 (closed), 401, 403, 404, 409 (already voted) |

## Classroom Threaded Assignment Discussions (E13)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/classrooms/{roomId}/assignments/{id}/discussion/recipients | approved classroom member | none | 200 `List<DiscussionParticipant>` (`{id, name, role, assignmentAuthor, self}`) | 401, 403, 404 |
| GET | /api/v1/classrooms/{roomId}/assignments/{id}/comments?q | approved classroom member | optional query `q` (searches only caller-visible nodes) | 200 `DiscussionThreadResponse` (`{assignmentId, assignmentAuthorId, totalVisibleCount, comments:[…]}`) | 401, 403, 404 |
| POST | /api/v1/classrooms/{roomId}/assignments/{id}/comments | approved classroom member | `{parentId?, text, visibility: PUBLIC\|PRIVATE\|TEACHER_ONLY, recipientIds?}` | 201 `ClassroomCommentResponse` + `Location` | 400 (`PRIVATE`→`PUBLIC` or expanded audience or empty/non-member recipient), 401, 403 (invisible parent), 404 |
| DELETE | /api/v1/classrooms/{roomId}/comments/{commentId} | comment author only | none | 204 (cascades nested replies) | 401, 403, 404 |

Notes: `PRIVATE` threads and migrated `TEACHER_ONLY` threads are visible only to approved classroom members in `{author} ∪ recipients`; assignment teacher ownership does not implicitly grant access to a private thread addressed to others. Assignment previews (`visibleCommentCount`), reply counts (`visibleReplyCount`), and search results are filtered per caller.

## Classroom AI Assistant & Notifications (E14)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| POST | /api/v1/classrooms/{roomId}/assistant/ask | approved classroom member (staff for mutations) | `{prompt, timeZone?}` | 200 `ClassroomAssistantReply` (`ANSWER`, `CLARIFY`, or `CONFIRM` with `previewHash`, `before`, `after`, `warnings`, `audienceSummary`) | 400, 401, 403, 404 |
| POST | /api/v1/classrooms/{roomId}/assistant/actions/{id}/confirm | creator + live classroom CR/TEACHER | optional `{previewHash?}` | 200 `ClassroomActionTransitionResponse` (`APPLIED`, `idempotent`, `notification`) | 401, 403, 404, 409 (hash/version conflict) |
| POST | /api/v1/classrooms/{roomId}/assistant/actions/{id}/repreview | creator + live classroom CR/TEACHER | none | 200 refreshed `ClassroomActionPreview` | 401, 403, 404, 409 |
| POST | /api/v1/classrooms/{roomId}/assistant/actions/{id}/cancel | creator (approved member) | none | 200 `ClassroomActionTransitionResponse` (`CANCELLED`) | 401, 403, 404, 409 |
| POST | /api/v1/classrooms/{roomId}/assistant/actions/{id}/undo | creator + live classroom CR/TEACHER | none | 200 `ClassroomActionTransitionResponse` (`UNDONE`, correction notification) | 401, 403, 404, 409 |
| POST | /api/v1/classrooms/{roomId}/assistant/actions/{id}/redo | creator + live classroom CR/TEACHER | none | 200 `ClassroomActionTransitionResponse` (`APPLIED`, notification) | 401, 403, 404, 409 |
| GET | /api/v1/classrooms/{roomId}/assistant/actions?status=PENDING | approved classroom member | optional `status` | 200 `List<ClassroomActionSummary>` | 400, 401, 403 |
| GET | /api/v1/classrooms/{roomId}/notifications?afterId | approved classroom member | optional `afterId` cursor for reconnect catch-up | 200 `List<ClassroomNotificationResponse>` (staff see all; students see room-wide + their section; E13 private notifications visible only to recipients) | 401, 403 |

## Classroom Google Drive Storage (E15)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/classrooms/{roomId}/storage/google-drive | approved classroom member | none | 200 `DriveStorageStatusResponse` (never exposes tokens; includes `sharingBoundaryNotice`) | 401, 403 |
| POST | /api/v1/classrooms/{roomId}/storage/google-drive/authorize | classroom CR | `{mode?: CONNECT\|RECONNECT\|HANDOVER}` | 200 `AuthorizeResponse` (`authorizationUrl`, `state`, `scope: drive.file`, `expiresAt`) | 400, 401, 403 |
| POST | /api/v1/classrooms/{roomId}/storage/google-drive/callback | initiating classroom CR | `{code, state}` | 200 `DriveStorageStatusResponse` (`CONNECTED`) | 400, 401, 403 |
| GET | /api/v1/classrooms/{roomId}/storage/google-drive/folders | classroom CR | none | 200 `List<DriveFolder>` | 401, 403, 409, 503 |
| POST | /api/v1/classrooms/{roomId}/storage/google-drive/folders | classroom CR | `{name}` | 200 `DriveStorageStatusResponse` (sets default folder for future uploads only) | 400, 401, 403, 409, 503 |
| PUT | /api/v1/classrooms/{roomId}/storage/google-drive/folder | classroom CR | `{folderId}` | 200 `DriveStorageStatusResponse` (sets default folder for future uploads only) | 400, 401, 403, 409, 503 |
| POST | /api/v1/classrooms/{roomId}/storage/google-drive/disconnect | classroom CR | none | 200 `DriveStorageStatusResponse` (`DISCONNECTED`) | 400, 401, 403 |
| GET | /api/v1/classrooms/{roomId}/files | approved classroom member | none | 200 `List<ClassroomAttachmentResponse>` (`storageType`, `providerFileId`, `providerFolderId`, `parentItemType`, `parentItemId`) | 401, 403 |
| POST | /api/v1/classrooms/{roomId}/files | classroom CR, TEACHER | `multipart/form-data` (`file`), optional header `Idempotency-Key` | 201 `FileUploadResponse` (routes to Drive folder when connected, else local) | 400, 401, 403, 409 (expired/handover), 503 |
| POST | /api/v1/classrooms/{roomId}/assignments/{id}/attachment/detach | assignment author (`CR` blocked on `TEACHER` item) | none | 200 `DetachAttachmentResponse` (`driveFileDeleted: false`, explanation) | 400, 401, 403, 404 |
| POST | /api/v1/classrooms/{roomId}/assignments/{id}/attachment/reattach/{attachmentId} | assignment author (`CR` blocked on `TEACHER` item) | none | 200 `ClassroomAssignmentResponse` (restores link without duplicating Drive file) | 400, 401, 403, 404, 409 |

## Classroom Chat & Live Notifications (E4)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /api/v1/classrooms/{roomId}/chat/messages?before&afterId&size | approved classroom member | optional `before` ISO timestamp, `afterId` cursor for reconnect catch-up, `size` (default `30`) | 200 `List<ChatMessageResponse>` | 401, 403 |
| POST | /api/v1/classrooms/{roomId}/chat/messages | approved classroom member | `{content, clientMessageId?}` | 201 `ChatMessageResponse` + `Location` (deduplicated by `clientMessageId`) | 400, 401, 403 |
| DELETE | /api/v1/classrooms/{roomId}/chat/messages/{messageId} | author, classroom `CR`, or global `ADMIN` | none | 204 (broadcasts deletion on `/topic/classrooms/{roomId}/chat`) | 401, 403, 404 |
| GET | /api/v1/classrooms/{roomId}/chat/online | approved classroom member | none | 200 `OnlineUsersResponse` (`{count, users}`) | 401, 403 |

WebSocket / STOMP (`/ws`, SockJS):
- `CONNECT`: validates `Authorization: Bearer <token>` in `StompAuthChannelInterceptor`.
- `SUBSCRIBE` / `SEND`: requires approved classroom membership on `/topic/classrooms/{roomId}/chat`, `/topic/classrooms/{roomId}/presence`, `/topic/classrooms/{roomId}/notifications`, and `/app/classrooms/{roomId}/chat.send` (all sections share one classroom room).
- Live notifications: persisted in `classroom_notifications` inside business transactions and dispatched `AFTER_COMMIT` to `/topic/classrooms/{roomId}/notifications` (room/section items) or exclusively to `/user/{email}/queue/notifications` (`/user/queue/notifications`) for E13 `PRIVATE` / `TEACHER_ONLY` comment notifications.

## Classroom Leave Policy
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| POST | /api/v1/classrooms/{roomId}/leave | classroom member (pending or approved) | optional `{successorEmail?}` (required if caller is the only CR or `teacherCreator` while other approved members remain) | 200 `LeaveResult` (`{roomId, roomName, previousRole, withdrawnRequest, driveHandoverRequired, successorEmail, message}`) | 400 (invalid successor), 401, 403 (not a member), 404, 409 (sole CR / manager must appoint successor while others remain) |

Notes: Pending students withdraw their join request; approved students and teachers leave immediately (preserving authored coursework/chats); departing CR/teacher-creator sole managers must provide an approved student `successorEmail` unless no other approved members remain; if a departing CR owns the classroom's Google Drive connection (`CONNECTED`/`EXPIRED`), Drive transitions to `HANDOVER_REQUIRED` with stored tokens cleared (`folderId` preserved) and active WebSocket room presence is evicted `AFTER_COMMIT`.

## Observability & Actuator (E7)
| Method | Path | Roles | Request | Success | Errors |
|---|---|---|---|---|---|
| GET | /actuator/health | public | none | 200 `{"status":"UP"}` (details shown only when authorized); probes also at `/actuator/health/liveness` and `/actuator/health/readiness` | 503 if DOWN |
| GET | /actuator/info | public | none | 200 `{"app":{"name":"ClassSync","version":"0.1.0"}}` | — |
| GET | /actuator/prometheus | HTTP Basic (`PROMETHEUS_USER` / `PROMETHEUS_PASSWORD`) | `Authorization: Basic …` | 200 Prometheus text exposition (`http_server_requests_seconds_*`, `jvm_memory_used_bytes`, `process_uptime_seconds`, `classsync_notices_total`, `classsync_assignments_completed_total`, `classsync_chat_messages_total`) | 401 |
| GET | /actuator/metrics | `ADMIN` (`Bearer` JWT) | none | 200 `{"names":[...]}` | 401, 403 |
