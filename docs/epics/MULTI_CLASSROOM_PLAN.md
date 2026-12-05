# ClassSync multi-classroom implementation plan

**Status: E9 in progress.** Deliver one phase at a time. The release scenario is a student joining two classrooms, seeing a different routine in each, discussing coursework with the right people, and receiving a confirmed schedule change. The existing single-classroom release and its E6 deployment work are a separate milestone.

## Product decisions used for this plan

- A person has one account and a separate membership in each classroom. The same person can teach in one, represent another and study in a third. Platform administration remains a separate capability. Creating a classroom as a teacher or CR grants that role in the new classroom only.
- A classroom contains named sections. Proposed default: a student has one primary section per classroom. Staff can manage multiple sections. Show all classroom notices, assignments, forms and group chat across sections. Section and subject tags indicate applicability and support filters. Private conversations and unpublished drafts have their own visibility rules.
- Teachers manage their own posts, attachments, deadlines, submissions and form responses. They can read shared published material. CRs manage classroom settings, sections, routines, membership and CR-managed content. Teacher authorship protects the entire post, including tags, attachments, links, deletion and undo. A teacher or CR can create a room; its teacher creator can appoint a CR, and a CR can promote an existing member. Role changes take effect only within that classroom.
- E4 means human group chat and notifications. The AI conversation uses the existing E5 assistant and gains new commands later. Both use the same classroom and permission rules.

## Serial delivery order

### 1. E9 — Classroom membership, onboarding and migration

1. Add Classroom, Section, Membership and Invitation with stable IDs and a unique membership per user and classroom. Track creator and membership role separately. Define explicit transfer or replacement before the last classroom manager leaves.
2. After sign-up or sign-in show **My classrooms**, **Create as CR**, **Create as teacher**, and **Join with student key**. Creation lets the user add sections. Joining accepts a valid room key and selects a section. Add a classroom switcher and display the active role.
3. Give CRs a separate **Invite teacher** link. Require login before redemption, bind the invitation to its classroom and teacher role, and support expiry, revocation and single redemption. Allow rotating the student join key while preserving existing memberships. Assign or promote CRs from the joined-member list.
4. Introduce versioned PostgreSQL migrations. Inventory existing users, authors, posts, files and routine slots, then rehearse a backfill into a designated legacy classroom and default section on a database copy. Review the legacy membership mapping before rollout. Add references and constraints in stages; verify row counts, author IDs and working legacy links. Take a restorable backup before production cutover.
5. Enforce membership in backend services and queries before exposing a second classroom. Scope lists, individual reads, writes, search, file downloads, assistant retrieval and caches. Partition browser data by account and classroom and clear private cached data on sign-out. Keep any unfinished unscoped feature unavailable in new classrooms.

Student join keys submit a pending request. Only an active CR of the same classroom can accept it. Pending applicants see their own request status and gain classroom access only after acceptance.

**Implementation notes (local E9 branch).** Each new room starts with General. Students request admission first and select one section after approval. The classroom switcher opens an approved room; designation as CR or teacher is room-specific. Teacher creators can appoint an existing account as the initial CR. A CR can replace the student key or issue one active teacher link per room; issuing another replaces the earlier link. Teacher links expire after 24 hours and can be revoked or redeemed once.

Room-scoped content is being introduced by resource type. Room notices support publishing, listing, keyword search and individual reads. Both sections share the room feed. Legacy notice routes and legacy assistant retrieval exclude these rows. Existing notices still have no classroom assignment pending the legacy roster decision. Membership, section and invitation writes require an online request. The offline queue binds queued writes to an account and drops them on logout. Shared authenticated API response caches are disabled; room-specific offline reading remains future work. Remaining E9 release gates include other legacy content access, migration rehearsal and browser verification.

**Pass when** one account can switch between two rooms with different roles; a student key cannot grant teacher access; pending students cannot access classroom material; a revoked teacher invite fails; and direct requests for another room's objects are denied. Existing users can still open their migrated coursework.

### 2. E10 — Action history and undo/redo

1. Extend the existing routine memento and assistant command work into durable history. For each supported mutation store the classroom, actor, affected IDs, before/after changes and versions. Commit the mutation and history together. Group a multi-record action, such as copying a routine, into one operation.
2. Offer **Undo** and **Redo** with a plain-language preview. Undo restores the previous state. Redo reapplies the change. Recheck current membership, ownership, permissions and affected versions on both. Keep the history after refresh and prevent duplicate execution on retries.
3. Example: a CR copies A's Thursday into B, replacing two slots. **Undo** restores B's two original slots and leaves A alone. **Redo** reapplies the copy. If another CR has since edited a slot in B that the reversal would overwrite, show the conflicting change and let the user review it. An unrelated change in another section does not block undo. A new edit on the same undone history branch closes that redo path.
4. Give every later write story an explicit reversal rule: restore edits and archived posts, reverse membership changes subject to current authority, remove or restore links and tags, and reverse confirmed AI batches. Use a correction for notifications already delivered; retraction cannot make a previously read message unseen. For external actions describe the compensating action, such as detaching a Drive upload. Never restore expired credentials or an audience broader than current permissions. Label any irreversible effect before confirmation.

**Pass when** a routine operation survives refresh, undoes and redoes exactly once, detects a concurrent edit and refuses reversal after permission loss. Apply that same contract to each subsequent feature.

**E10 implementation note.** The first executable history covers the legacy timetable: every manual slot create, edit or delete and every assistant slot mutation records actor, classroom, stable slot ID, before/after values and a revision. Changes in one transaction share an operation ID. Preview and retry-safe undo/redo are available in Routine → Action history. The original unversioned undo route remains for compatibility. A conflicting later edit or overlapping restored time returns 409. The assistant checks its saved slot preview again before applying or reversing it. Room notices, role changes and Drive operations use the reversal rules in step 4 as their owning stories add support; they do not appear in the routine history. Section-copy UI belongs to E11. The current implementation uses the E9 designated legacy classroom for the timetable.

### 3. E11 — Section routines and selective copy


1. Give each slot a classroom, section, subject, teacher, weekday and start/end times. Distinguish recurring timetable edits from dated exceptions. A cancellation for one Thursday must preserve next week's class.
2. Add a section selector, section-specific weekly view and CR editing. Validate section overlaps and flag teacher conflicts across sections. Include section and date in cached routine views and invalidate affected entries after changes.
3. Add **Copy routine** with source section, destination section, and selection of week, day or individual slots. Show what will be added or replaced and any clashes. Require explicit replacement, copy independent records, and commit all selected slots together.

**Pass when** A and B can show different Thursdays, copying selected slots leaves the source untouched, and undo restores the destination exactly.

**E11 implementation note (`feature/E11-section-routines`, Status: Done — merged into `develop` via #19).** Added `classroom_id` & `section_id` to `RoutineSlot` (legacy `/api/v1/routine` keeps filtering `classroom IS NULL`), `RoutineException` (`CANCELLED`/`RESCHEDULED` on `routine_exceptions`) for single-date overrides, cross-section `TeacherConflict` flags, section+week cache entries in `CachingRoutineServiceProxy` (`invalidateSection` / `invalidateRoom`), `ClassroomRoutineController` (`/api/v1/classrooms/{roomId}/routine/**`), and frontend section routine / copy preview / action history UI in `frontend/js/app.js`. Atomic `executeCopy` (`WEEK|DAY|SLOTS`) shares a single E10 `operationId` so undo restores replaced destination slots and deletes copied slots together while leaving unrelated sections unaffected. Verified with 6 unit tests (`SectionRoutineServiceTest`) and 6 integration tests (`ClassroomRoutineControllerIT`), all passing in the 131-test `mvn -B -o clean verify` suite.

### 4. E12 — Shared classroom feed, teacher workspace, tags and references

1. Extend existing notice, assignment, form and attachment services. Add a classroom feed and **My teaching** view for the teacher's own coursework and responses. Keep draft, published, closed and archived states where relevant. Enforce author rules for changes through every entry point.
2. Give each published item multiple tags. Offer **All sections** or one or more named sections; allow zero or more classroom subjects. Display a two-section example as “Sections A + B · Subject 3200”. An empty subject selection displays “No subject”. Shared posts appear once across sections; filters narrow the view.
3. Add typed links between posts, for example a notice linking to an earlier notice, an assignment and its form. Show the target title and type; clicking opens the target in the active classroom. Validate source edit permission and target visibility. Handle archived or inaccessible targets without exposing titles or creating broken navigation.

**Pass when** both sections see one shared item, tag filtering works, links survive title edits, and a CR cannot change a teacher's assignment through direct edit, tag update, upload, removal or history. Teacher A cannot inspect Teacher B's private submission list.

**E12 implementation note (`feature/E12-classroom-feed`, Status: In review).** Extended `Assignment`, `Notice`, `ClassForm`, and `Attachment` with classroom scoping, multi-section/subject `@ManyToMany` tags (`TagFormatter`), and `ARCHIVED` lifecycle support (keeping legacy `/api/v1/assignments`, `/api/v1/forms`, `/api/v1/notices`, and `/api/v1/files/{id}` isolated via `classroom IS NULL`). Added `ClassroomCourseworkController`, `ClassroomCourseworkService`, `ClassroomAuthorshipGuard`, `PostReference`/`PostReferenceService`, and `ClassroomPollController`/`ClassroomPollService` (`Poll`, `PollOption`, `PollVoterRecord` separate from nullable-voter `PollBallot`), plus shared feed / My teaching / poll UI in `frontend/js/app.js`. Verified with 7 unit tests (`TagFormatterTest`, `ClassroomPollServiceTest`) and 7 integration tests (`ClassroomFeedAndTeachingIT`, `ClassroomPollControllerIT`) in the 145-test `mvn -B -o clean verify` suite.

### 5. E13 — Threaded public and private assignment discussions

1. Extend the existing public/teacher-only comments with parent comment IDs and explicit recipient membership. In the composer choose **Public to classroom** or **Private**, then select one or more eligible people, including teachers, CRs or classmates. Always show who can read a reply before posting.
2. For a public parent, a reply may remain public or become private. For a private parent, the reply audience, including its author, must be a subset of the parent's effective audience. Enforce this on the server. For example, if a private parent is visible to Ana, Ben and Chen, Ben may reply just to Ana and Ben. Chen can see the parent but cannot see that reply. Removing classroom membership removes access.
3. Preserve old teacher-only threads with an explicit, verified migration of recipients. Filter notifications, search, assistant retrieval, previews, reply counts and cached responses by the same rule. Teacher ownership of the assignment does not implicitly add them to a private exchange addressed to others.

**Pass when** a public → private → narrower-private thread renders correctly for each participant. A private → public reply or an added outsider is rejected, and excluded members receive no notification or snippet.

**E13 implementation note (`feature/E13-threaded-discussions`, Status: In review).** Extended `Comment` with `parent_comment_id`, `classroom_id`, and `comment_recipients`, added `CommentVisibility.PRIVATE` and `PrivateVisibility`, and supplied `backend/migrations/V013__threaded_comment_recipients.sql` to explicitly migrate legacy `TEACHER_ONLY` recipients (legacy `/api/v1/assignments/{id}/comments` remains backward-compatible). Implemented `ClassroomDiscussionService` and `ClassroomDiscussionController` (`/api/v1/classrooms/{roomId}/assignments/{id}/discussion/recipients`, `/comments`, `/comments/{commentId}`) enforcing subset narrowing (`public → private → narrower-private`, rejecting `private → public`, outsiders, unincluded assignment teachers, and invisible parents), membership revocation enforcement, and filtered `visibleCommentCount` / `visibleReplyCount` / `?q=` search (with `DocumentCollector` verified to exclude comments). Added nested frontend discussion UI in `frontend/js/app.js` featuring audience selector, multi-member checkboxes, one-click "Private to assignment teacher", and live "Who can read this" preview before posting. Verified with 7 unit tests (`ClassroomDiscussionServiceTest`) and 5 integration tests (`ClassroomDiscussionControllerIT`) in the 157-test `mvn -B -o clean verify` suite.

### 6. Finish E4 — Classroom chat and notifications

1. Inventory the existing E4 feature branch before merging. Reuse its message history and WebSocket work. Bind each message, presence update and subscription to an authorized classroom; replace the original global class topic. All sections share the room.
2. Finish chat UI, persistent history and reconnect behavior. Deliver notices, assignment/form publications and confirmed routine changes through a durable notification record written with the business change. Deduplicate deliveries and filter private notifications using E13.

**Pass when** two users in different sections exchange messages live, a third user in another classroom sees none, and reconnecting recovers missed messages and notifications without duplicates.

### 7. E14 — AI-assisted classroom changes

1. Reuse E5 parsing, command previews and confirmation states. Resolve all people, dates and targets within the active classroom and the caller's permissions. Produce a proposed command using the same services as manual edits.
2. Teacher example: “Set the form URL to X, assignment URL to Y and deadline to Friday at 5.” Identify the teacher's own items, clarify ambiguous titles or dates, then preview each target, old/new link and deadline with time zone. Apply the batch only after the teacher confirms.
3. CR example: “Cancel Sadia ma'am's Thursday class.” Match the teacher, section, slot and actual calendar date. If there are two matches, ask which; if there are none, report that. For rescheduling, collect the new time and check conflicts. Preview one occurrence versus the recurring timetable, then confirm, apply and notify the relevant classroom audience.
4. Bind confirmation to the requesting user, room, exact preview and target versions. Re-preview after a conflicting edit. Support cancel, retry without double application, and undo/redo through E10. Produce notifications only after a successful commit.

**Pass when** preview and cancellation make no changes, an ambiguous request asks for clarification, and confirming twice yields one change and one notification. The assistant must respect the same teacher-ownership and private-thread rules as the UI.

**E14 implementation note (`feature/E14-ai-classroom-changes`, Status: In review).** Added `backend/migrations/V014__classroom_assistant_and_notifications.sql` extending `assistant_actions` (`classroom_id`, `preview_hash`, `version_snapshot_json`, `operation_id`, `revision`) and creating `classroom_notifications` (`dedupe_key` unique). Implemented `ClassroomIntentParser`, `ClassroomAssistantService`, `ClassroomAssistantController` (`/api/v1/classrooms/{roomId}/assistant/**`), and `ClassroomNotificationService`/`ClassroomNotificationController` (`/api/v1/classrooms/{roomId}/notifications`). Teacher batch updates mutate via `ClassroomCourseworkService` + `ClassroomAuthorshipGuard` with timezone-formatted deadline previews; CR cancel/reschedule distinguishes `SINGLE_OCCURRENCE` (`RoutineException`) from `RECURRING_TIMETABLE` (`SectionRoutineService` + E10 `RoutineHistory`), checks overlaps, flags cross-section teacher conflicts, binds confirmations to creator/`roomId`/`previewHash`/version snapshots (`409` + `/repreview` on concurrent edits), deduplicates retries and post-commit notifications, and supports undo/redo. Verified with 6 unit tests (`ClassroomIntentParserTest`) and 4 integration tests (`ClassroomAssistantControllerIT`) in the 167-test `mvn -B -o clean verify` suite.

### 8. E15 — Google Drive per classroom

1. Add **Settings → Storage → Connect Google Drive** for an authorized classroom CR. Put application OAuth configuration in backend environment settings, with dummy names in the example env file. The CR authorizes Drive in the app and selects or creates the classroom folder. Store its folder ID, connection owner and encrypted refresh credential against that classroom.
2. Implement Drive behind the current upload storage interface. Upload from the app into the correct folder and record the provider file ID, classroom, uploader and parent item. Apply existing validation plus classroom and author permissions. Authorize downloads through ClassSync; separately account for any sharing the Drive owner grants directly in Google.
3. Handle failed uploads, retries, expired authorization, CR handover and reconnect. Changing the default folder affects future uploads; retain existing file references. Undo detaches an app attachment and explains any effect on the actual Drive file.

**Pass when** uploads from two classrooms land in their respective folders; a cross-room download is denied; reconnect restores access without duplicating files. Use Google's per-file scope where supported by the chosen picker flow. [Google Drive authorization guide](https://developers.google.com/workspace/drive/api/guides/api-specific-auth)

### 9. E16 — Migration rehearsal, two-classroom demo and release

Run the full journey on staging with two classrooms, two sections, two teachers, two CRs and students with different memberships. Exercise invite redemption, routine copy and undo, teacher ownership, tag filters, linked posts, private reply subsets, cross-section chat, both AI previews and folder-specific uploads. Repeat critical actions after refresh, concurrent edits, lost membership and interrupted requests. Run existing unit/integration tests, new permission and migration tests, browser journeys, and the E6 deployment checks before release.

**Pass when** existing data survives a rehearsed migration and rollback, the two-room demo passes, and the team records the tested commit, live URLs and remaining limitations in the existing project tracker.

## First implementation slice

**E9 compatibility decision.** Legacy coursework and file references retain their existing IDs. The original tables and historical URLs serve one designated classroom, guarded by approved membership plus compatible global authorities. New rooms use nested endpoints and expose only modules implemented for that room. This supersedes the earlier release-gate note about unprotected legacy content. The PostgreSQL backfill is `backend/migrations/V009__legacy_classroom.sql`. It atomically creates the legacy room, General section and reviewed memberships; it does not rewrite coursework. Rehearse with a database copy and check old links, author IDs, row counts and membership before deployment. Production roster selection remains an operator decision.

### Diagram coverage audit across E1–E16

| Diagram requirement | Epic coverage and release check |
|---|---|
| Student viewer, CR editor, teacher workspace | E1 identity and E9 room membership. A pending applicant can see request status only. Test each role from the browser and API; room roles never grant platform privileges. |
| Latest routine, notices and CR publishing | E2, E10–E12. A student sees the latest approved routine for the selected section after CR edit, undo or redo. |
| Assignments and forms with completion details | E3 and E12. Preserve each student's pending/completed assignments, submitted forms and existing timestamps through migration. Demo marking and reopening an item, with results isolated across accounts and rooms. |
| Teacher and CR post links/documents; subject-wise organization | E3, E12 and E15. Exercise both author roles with links and attachments, and filter and sort by subject. A CR cannot edit teacher-owned content. |
| Public and teacher-only comments | E3 and E13. Keep a one-click private-to-assignment-teacher option alongside custom recipients. Test with the author, teacher and a different teacher. |
| Group chat | E4. Verify two live clients, persistent history and reconnect in one classroom. |
| Prompt-driven RAG, clarification, confirmation | E5 and E14. Exercise both CR and teacher prompts: ambiguous input asks a question; an exact preview awaits confirmation; cancellation leaves data intact. |
| Hosted service | E6 deploys; E7 covers optional monitoring; E8 documents the demo; E16 verifies the released frontend and API together. |
| Installable PWA, offline cache and reconnect sync | Partial foundation in the manifest, service worker and API queue. E9/E16 must test installation, offline relaunch and last-synced classroom reads. Scope cached data and queued writes to the signed-in person and room, discard on logout, recheck privileges on replay and show stale/conflict status. Test changing accounts while offline and reconnecting without duplicate writes. |
| Polling system | E12 classroom polls. A CR or teacher posts a question with choices and selects both settings below. Approved classroom students vote once. The author can close voting. |

**E12 poll settings.** Show both settings before a student votes and lock them when the poll is published.

- **Voter identity:** Anonymous or Named. Anonymous polls expose only aggregate results, including to the creator. Track voting eligibility separately from anonymous choices to prevent repeat votes. In named polls the creator can see who selected each choice; students see totals.
- **When students see totals:** After they vote or Only after the poll closes. With the first option, show live totals to a student after their vote is accepted. With the second, withhold counts and percentages until closure, including in API responses. Once closed, show final totals to eligible students, including those who abstained.
- **Acceptance:** Exercise all four combinations with the creator, a voter and a student who abstains. Verify anonymity, result timing, duplicate-vote prevention, rejection of votes after closure and isolation between classrooms.

### E9 starting point

**Local acceptance evidence (2026-12-05).** Clean Maven verification passed. On a disposable PostgreSQL 16 instance the application seeded existing coursework. V009 imported two specified accounts into the General section, preserved the three assignments, and an imported student could open the historical notice at its original ID with its author. In separate Edge contexts a CR created two classrooms; a student requested the first, saw pending status without an Open button, opened the room after CR approval, and could not see the second room. The test used local frontend assets and a loopback API. Integration tests also cover direct requests, duplicate joins, section isolation and single-use invitations.

**Production handoff.** The script requires a reviewed roster and an enabled creator. In one psql session create a temporary table `e9_roster(email text primary key, role text not null)`, populate it with the approved accounts and compatible roles, set `creator_email` to a roster CR or teacher, then run `\i backend/migrations/V009__legacy_classroom.sql`. Snapshot the database and verify the restore on a separate instance before the maintenance window. Apply the E9 schema first. Compare content counts, authors, old links and role-based access on the restored copy. Roll back a failed rollout using the matched pre-release application and backup. No production migration or deploy was performed in local verification.

Start on a feature branch from reconciled develop. Inventory legacy records and classroom-blind endpoints; agree the legacy membership mapping. Deliver sign-in → create classroom → create section → join a second account by key → verify access as a member and denial as a nonmember. Finish E9, including teacher invitations and role delegation, before releasing multi-classroom content. Track each phase as implemented, tested and merged separately.
