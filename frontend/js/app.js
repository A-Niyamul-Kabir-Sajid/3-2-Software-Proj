(() => {
  const $ = (s, r = document) => r.querySelector(s);
  const D = window.DB;
  const ROLE_ORDER = ['ADMIN', 'CR', 'TEACHER', 'STUDENT'];
  const DAY_ORDER = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];
  const DAY_SHORT = {
    SUNDAY: 'Sun', MONDAY: 'Mon', TUESDAY: 'Tue', WEDNESDAY: 'Wed',
    THURSDAY: 'Thu', FRIDAY: 'Fri', SATURDAY: 'Sat'
  };

  const primaryRole = u => (u && ROLE_ORDER.find(r => (u.roles || []).includes(r))) || 'STUDENT';
  const hasRole = r => !!((Api.user() && Api.user().roles) || []).includes(r);
  const isCr = () => hasRole('CR');
  const isStudentOnly = () => !hasRole('TEACHER') && !hasRole('CR') && !hasRole('ADMIN');
  const canManageSubjects = () => hasRole('CR') || hasRole('ADMIN');
  const canPostContent = () => hasRole('CR') || hasRole('TEACHER');
  const canModifyItem = item => {
    const u = Api.user();
    return !!u && (hasRole('ADMIN') || (item.author && item.author.id === u.id));
  };
  const isAuthor = item => {
    const u = Api.user();
    return !!u && item.author && item.author.id === u.id;
  };

  const defaultStatusTab = () => (isStudentOnly() ? 'pending' : 'all');

  const state = {
    role: primaryRole(Api.user()),
    edit: false,
    editSlotId: null,
    editNoticeId: null,
    editFormId: null,
    noticeQuery: '',
    asgSubjectId: '',
    asgStatus: defaultStatusTab(),
    asgSort: 'due',
    formStatus: defaultStatusTab(),
    routine: null,
    subjects: [],
    noticesPage: null,
    assignmentsPage: null,
    formsPage: null,
    pendingAsgCount: null,
    openFormCount: null,
    openCommentsId: null,
    commentsByAsg: {},
    assistantMessages: [],
    assistantLoading: false,
    assistantError: '',
    assistantClarification: null,
    loading: false,
    error: '',
    statusMsg: '',
    authMode: 'login'
  };

  const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
  const fmtErr = ex => (ex && ex.fieldErrors && ex.fieldErrors.length)
    ? ex.fieldErrors.map(fe => `${fe.field}: ${fe.message}`).join(' · ')
    : ((ex && ex.message) || 'Something went wrong');

  const safeUrl = u => {
    if (!u) return null;
    try {
      const parsed = new URL(String(u).trim());
      return (parsed.protocol === 'http:' || parsed.protocol === 'https:') ? parsed.href : null;
    } catch { return null; }
  };

  const toIsoInstant = localVal => {
    if (!localVal) return null;
    const d = new Date(localVal);
    return Number.isNaN(d.getTime()) ? null : d.toISOString();
  };

  const toLocalInput = isoVal => {
    if (!isoVal) return '';
    const d = new Date(isoVal);
    if (Number.isNaN(d.getTime())) return '';
    const pad = n => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
  };

  const fmtDateTime = isoVal => isoVal ? new Date(isoVal).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' }) : 'No deadline';

  const msg = m => `<div class="msg ${m.me ? 'me' : ''} ${m.ai ? 'ai' : ''}"><small>${esc(m.u)}</small>${esc(m.t)}</div>`;
  const assistantPreview = value => {
    if (!value) return '<span class="sub">No previous value</span>';
    if (Array.isArray(value)) {
      return value.map(item => assistantPreview(item)).join('<hr style="border:none;border-top:1px dashed var(--line);margin:6px 0">');
    }
    return `<dl class="assistant-diff">${Object.entries(value)
      .filter(([, item]) => item !== null && item !== undefined)
      .map(([key, item]) => `<div><dt>${esc(key.replace(/([A-Z])/g, ' $1'))}</dt><dd>${esc(item)}</dd></div>`)
      .join('')}</dl>`;
  };
  const assistantMessage = item => {
    if (item.me) return `<div class="msg me"><small>You</small>${esc(item.text)}</div>`;
    const sources = (item.sources || []).map(source => {
      const target = source.type === 'NOTICE' ? '#notices'
        : source.type === 'ASSIGNMENT' ? '#assignments' : '#routine';
      return `<a class="assistant-source" href="${target}">${esc(source.type)} · ${esc(source.title)}</a>`;
    }).join('');
    const action = item.action;
    let actionCard = '';
    if (action) {
      const controls = action.status === 'PENDING'
        ? `<div class="row"><button class="btn sm" data-assistant-confirm="${action.id}">Confirm</button><button class="btn sm ghost" data-assistant-cancel="${action.id}">Cancel</button></div>`
        : action.status === 'APPLIED'
          ? `<div class="row"><button class="btn sm ghost" data-assistant-undo="${action.id}">Undo</button></div>`
          : '';
      actionCard = `<div class="assistant-preview"><strong>${esc(action.summary)}</strong>
        <div class="assistant-diff-grid"><section><small>Before</small>${assistantPreview(action.before)}</section>
        <section><small>After</small>${assistantPreview(action.after)}</section></div>${controls}</div>`;
    }
    return `<div class="msg ai"><small>Assistant</small><div class="answer-text">${formatAssistantAnswer(item.text)}</div>
      ${sources ? `<div class="assistant-sources">${sources}</div>` : ''}${actionCard}</div>`;
  };
  const clarifiedPrompt = (context, answer) => {
    const trimmed = answer.trim();
    if (/^\s*(add|create|post|publish|make|new|announce|schedule|insert|set|update|extend|postpone|edit|modify|cancel|reschedule|move|shift|change|what|when|where|why|how|who|which|can|could|would|is|are|do|does|did|show|list|tell)\b/i.test(trimmed)) {
      return trimmed;
    }
    if (/^https?:\/\/\S+$/i.test(trimmed) && /url|link/i.test(context.question)) {
      return `${context.prompt} url ${trimmed}`;
    }
    if (/^\d{1,2}(?::\d{2})?\s*(?:am|pm)?(?:\s*-\s*\d{1,2}(?::\d{2})?\s*(?:am|pm)?)?$/i.test(trimmed)) {
      const needsCurrentTime = /which .*slot|couldn't find that start time|current (?:start )?time/i.test(context.question);
      return `${context.prompt} ${needsCurrentTime ? 'from' : 'to'} ${trimmed}`;
    }
    if (/what should the notice say|notice title and body/i.test(context.question)) {
      return `Post notice: ${trimmed}`;
    }
    if (/at least two poll options/i.test(context.question) && !/^options\b/i.test(trimmed)) {
      return `${context.prompt} options: ${trimmed}`;
    }
    if (/deadline date and time/i.test(context.question) && !/^(?:deadline|due)\b/i.test(trimmed)) {
      return `${context.prompt} deadline ${trimmed}`;
    }
    if (/which room/i.test(context.question) && !/^(?:room|rm)\b/i.test(trimmed)) {
      return `${context.prompt} room ${trimmed}`;
    }
    return `${context.prompt} ${trimmed}`;
  };

  const noticeCard = (n, showActions = false) => {
    const date = (n.createdAt || '').slice(0, 10);
    const authorName = n.author ? n.author.name : 'Unknown';
    return `<div class="card">
      <div class="notice-head">
        <h3>${esc(n.title)}</h3>
        ${n.pinned ? '<span class="tag on" style="margin:0">Pinned</span>' : ''}
      </div>
      <p>${esc(n.body || '')}</p>
      <div class="meta">
        <span>${esc(authorName)}${date ? ' · ' + esc(date) : ''}</span>
        ${showActions && canModifyItem(n)
          ? `<span class="row" style="margin:0"><button class="btn sm ghost" data-edit-notice="${n.id}">Edit</button><button class="btn sm danger" data-del-notice="${n.id}">Delete</button></span>`
          : ''}
      </div>
    </div>`;
  };

  const titles = { classrooms: 'My classrooms', home: 'Home', routine: 'Routine', notices: 'Notices', assignments: 'Assignments', forms: 'Forms', chat: 'Chat', assistant: 'AI Assistant' };

  function flattenRoutineSlots(routine) {
    if (!routine || !Array.isArray(routine.days)) return [];
    const list = [];
    routine.days.forEach(d => (d.slots || []).forEach(s => list.push({ ...s, day: d.day })));
    return list;
  }

  function findSlotById(id) {
    return flattenRoutineSlots(state.routine).find(s => String(s.id) === String(id)) || null;
  }

  function findDiscussionNode(nodes, targetId) {
    for (const node of nodes || []) {
      if (String(node.id) === String(targetId)) return node;
      const found = findDiscussionNode(node.replies, targetId);
      if (found) return found;
    }
    return null;
  }

  function renderRoomDiscussionNode(workspace, assignmentId, node) {
    const meId = String(Api.user()?.id || '');
    const isPrivate = node.visibility !== 'PUBLIC';
    const audienceLabel = isPrivate
      ? `🔒 Private · Visible to: ${(node.recipients || []).map(r => esc(r.name)).join(', ')}`
      : 'Public to classroom';
    const replyBadge = node.visibleReplyCount > 0
      ? `<span class="tag">${node.visibleReplyCount} ${node.visibleReplyCount === 1 ? 'reply' : 'replies'}</span>`
      : '';
    const canDelete = node.author && String(node.author.id) === meId;
    const repliesHtml = (node.replies || []).length
      ? `<div style="margin-left:16px;border-left:2px solid var(--line);padding-left:10px;margin-top:6px">
          ${node.replies.map(r => renderRoomDiscussionNode(workspace, assignmentId, r)).join('')}
        </div>`
      : '';
    return `<div style="margin-top:8px">
      <div class="comment ${isPrivate ? 'priv-room' : ''}">
        <div class="row-wrap" style="justify-content:space-between;align-items:center">
          <span><b>${esc(node.author ? node.author.name : 'Member')}</b> <span class="tag">${esc(node.author ? node.author.role : '')}</span></span>
          <span class="sub">${audienceLabel} ${replyBadge}</span>
        </div>
        <p style="margin-top:4px">${esc(node.text)}</p>
        <div class="row-wrap" style="margin-top:4px">
          <button class="btn xs ghost" type="button" data-room-reply-asg="${assignmentId}" data-room-reply-parent="${node.id}">Reply</button>
          ${canDelete ? `<button class="btn xs danger" type="button" data-room-del-comment="${node.id}" data-room-del-asg="${assignmentId}">Delete</button>` : ''}
        </div>
      </div>
      ${repliesHtml}
    </div>`;
  }

  function renderRoomDiscussion(workspace, assignmentId) {
    const thread = workspace.discussions && workspace.discussions[assignmentId];
    const recipients = (workspace.discussionRecipients && workspace.discussionRecipients[assignmentId]) || [];
    if (!thread) {
      return '<p class="sub" style="margin-top:8px">Loading discussion…</p>';
    }
    const replyTarget = workspace.replyTarget && String(workspace.replyTarget.assignmentId) === String(assignmentId)
      ? workspace.replyTarget
      : null;
    const parentIsPrivate = Boolean(replyTarget && replyTarget.visibility !== 'PUBLIC');
    const visByAsg = workspace.discVis || {};
    const vis = parentIsPrivate ? 'PRIVATE' : (visByAsg[assignmentId] || 'PUBLIC');

    const parentAudienceSet = parentIsPrivate ? new Set((replyTarget.recipientIds || []).map(String)) : null;
    const selectable = recipients.filter(p => !p.self && (!parentAudienceSet || parentAudienceSet.has(String(p.id))));
    const teacherOption = selectable.find(p => p.assignmentAuthor);

    const nodesHtml = (thread.comments || []).length
      ? thread.comments.map(c => renderRoomDiscussionNode(workspace, assignmentId, c)).join('')
      : '<p class="sub" style="margin-top:8px">No discussion comments yet.</p>';

    const initialAudience = vis === 'PUBLIC'
      ? 'Who can read this: Everyone in this classroom'
      : 'Who can read this: Select at least one member below (plus you)';

    return `<div style="margin-top:12px;padding-top:10px;border-top:1px solid var(--line)">
      <div class="row-wrap" style="justify-content:space-between;align-items:center">
        <b>Discussion (${thread.totalVisibleCount || 0})</b>
        <form class="row-wrap" data-room-disc-search-form="${assignmentId}">
          <input name="q" placeholder="Filter comments…" value="${esc((workspace.discSearch && workspace.discSearch[assignmentId]) || '')}" style="max-width:170px">
          <button class="btn xs ghost" type="submit">Search</button>
        </form>
      </div>
      ${nodesHtml}
      <form class="stack" data-room-disc-form="${assignmentId}" style="margin-top:10px;padding-top:8px;border-top:1px dashed var(--line)">
        ${replyTarget ? `<div class="row-wrap" style="justify-content:space-between;align-items:center">
          <span class="sub">Replying to <b>${esc(replyTarget.authorName)}</b> (${esc(replyTarget.visibility)})</span>
          <button class="btn xs ghost" type="button" data-room-cancel-reply="${assignmentId}">Cancel reply</button>
        </div>` : ''}
        <div class="row-wrap" style="align-items:center">
          ${parentIsPrivate
            ? '<input type="hidden" name="visibility" value="PRIVATE"><span class="tag">Private reply (must stay within parent audience)</span>'
            : `<label>Audience <select name="visibility" data-room-disc-vis="${assignmentId}">
                <option value="PUBLIC" ${vis === 'PUBLIC' ? 'selected' : ''}>Public to classroom</option>
                <option value="PRIVATE" ${vis === 'PRIVATE' ? 'selected' : ''}>Private (selected members)</option>
              </select></label>`}
          ${vis !== 'PUBLIC' && teacherOption
            ? `<button class="btn xs ghost" type="button" data-room-priv-teacher="${assignmentId}" data-teacher-id="${teacherOption.id}" data-teacher-name="${esc(teacherOption.name)}">Private to assignment teacher</button>`
            : ''}
        </div>
        ${vis !== 'PUBLIC' ? `<div class="row-wrap" data-room-recip-box="${assignmentId}">
          ${selectable.map(p => `<label style="font-size:.85rem">
            <input type="checkbox" name="recipientIds" value="${p.id}" data-recip-name="${esc(p.name)}" data-room-recip-chk="${assignmentId}">
            ${esc(p.name)} (${esc(p.role)}${p.assignmentAuthor ? ' · author' : ''})
          </label>`).join('') || '<span class="sub">No eligible recipients available.</span>'}
        </div>` : ''}
        <div class="sub" data-room-audience-preview="${assignmentId}">${initialAudience}</div>
        <div class="row-wrap">
          <input name="text" placeholder="Write a comment or private reply…" maxlength="1000" required>
          <button class="btn sm" type="submit">Post</button>
        </div>
      </form>
    </div>`;
  }

  function renderPollBlock(poll, room) {
    const isStaff = ['CR', 'TEACHER'].includes(room.role);
    const isAuthor = String(poll.author.id) === String(Api.user()?.id);
    const canManage = isAuthor;
    const modeLabel = `${poll.identityMode === 'ANONYMOUS' ? 'Anonymous voting' : 'Named voting'} · ${poll.resultVisibility === 'AFTER_VOTE' ? 'Totals visible after vote' : 'Totals visible only after poll closes'}`;
    return `<article class="card" style="margin-top:10px">
      <div class="row-wrap" style="justify-content:space-between">
        <h3>${esc(poll.question)}</h3>
        <span class="tag">${esc(poll.status)}</span>
      </div>
      <p class="sub">${esc(poll.tagDisplay)} · ${esc(modeLabel)}</p>
      <div class="stack" style="margin-top:8px">
        ${(poll.options || []).map(opt => {
          const stats = poll.resultsVisible
            ? ` — <b>${opt.voteCount}</b> (${opt.percentage}%)`
            : ' — <i>Results hidden</i>';
          const voters = opt.voters && opt.voters.length
            ? `<div class="sub">Selected by: ${opt.voters.map(v => esc(v.name)).join(', ')}</div>`
            : '';
          return `<div class="row-wrap" style="justify-content:space-between;align-items:center">
            <span>${esc(opt.label)}${stats}${voters}</span>
            ${room.role === 'STUDENT' && poll.status === 'OPEN' && !poll.hasVoted
              ? `<button class="btn sm" type="button" data-room-vote="${poll.id}" data-opt="${opt.id}">Vote</button>` : ''}
          </div>`;
        }).join('')}
      </div>
      <div class="meta" style="margin-top:8px">
        <span>by ${esc(poll.author.name)}</span>
        <span>${poll.resultsVisible ? `${poll.totalVotes} total vote(s)` : (poll.hasVoted ? 'Vote recorded' : 'Not voted yet')}</span>
      </div>
      ${isStaff && canManage && poll.status === 'OPEN' ? `<div class="card-actions"><button class="btn sm ghost" type="button" data-room-close-poll="${poll.id}">Close poll</button></div>` : ''}
    </article>`;
  }

  function renderNotionTagPicker(name, label, options, emptyHint) {
    const checkboxes = options.map(([id, text], idx) =>
      `<input type="checkbox" name="${name}" value="${id}" data-label="${esc(text)}" data-color="c${idx % 6}" hidden>`
    ).join('');
    const optionRows = options.map(([id, text, detail], idx) => {
      const searchVal = `${text} ${detail || ''}`.toLowerCase();
      return `<button type="button" class="notion-ms-opt" data-ms-val="${id}" data-ms-search="${esc(searchVal)}" role="option" aria-selected="false">
        <span class="notion-ms-left"><span class="notion-grip" aria-hidden="true">⋮⋮</span><span class="notion-pill c${idx % 6}">${esc(text)}</span>${detail ? `<span class="notion-ms-detail">${esc(detail)}</span>` : ''}</span>
        <span class="notion-ms-check" aria-hidden="true"></span>
      </button>`;
    }).join('');
    return `<div class="notion-ms" data-ms-name="${name}">
      <span class="notion-ms-label">${esc(label)}</span>
      ${checkboxes}
      <div class="notion-ms-control">
        <span class="notion-ms-pills"></span>
        <input type="text" class="notion-ms-input" placeholder="${esc(emptyHint || 'Select options…')}" autocomplete="off" aria-label="Filter ${esc(label)}">
      </div>
      <div class="notion-ms-menu" hidden role="listbox" aria-multiselectable="true">
        <div class="notion-ms-hint">${name === 'sectionIds' ? 'Select one or more sections (empty = All sections)' : 'Select one or more options'}</div>
        ${optionRows || '<div class="notion-ms-hint">No options available yet</div>'}
        <div class="notion-ms-hint notion-ms-nomatch" hidden>No matching options</div>
      </div>
    </div>`;
  }

  function renderFeedFilterBar(workspace) {
    const { sections } = workspace;
    const meta = workspace.routineMeta || { sections: sections || [], subjects: [] };
    const secFilterOpts = `<option value="">All sections</option>` + (sections || []).map(s => `<option value="${s.id}" ${String(s.id) === String(workspace.feedSectionId || '') ? 'selected' : ''}>${esc(s.name)}</option>`).join('');
    const subjFilterOpts = `<option value="">All subjects</option><option value="__NONE__" ${workspace.feedNoSubject ? 'selected' : ''}>No subject</option>` + (meta.subjects || []).map(s => `<option value="${s.id}" ${String(s.id) === String(workspace.feedSubjectId || '') ? 'selected' : ''}>${esc(s.code)} — ${esc(s.title)}</option>`).join('');
    return `<form id="roomFeedFilterForm" class="row-wrap" style="margin-top:8px;align-items:end">
      <label>Section <select id="roomFeedSection">${secFilterOpts}</select></label>
      <label>Subject <select id="roomFeedSubject">${subjFilterOpts}</select></label>
      <input id="roomFeedQuery" placeholder="Filter items…" value="${esc(workspace.feedQuery || '')}">
      <button class="btn sm" type="submit">Filter</button>
    </form>`;
  }

  function sortCourseworkItems(items, sortMode) {
    const list = [...(items || [])];
    if (sortMode === 'newest') {
      return list.sort((a, b) => {
        const ta = a.createdAt ? Date.parse(a.createdAt) : 0;
        const tb = b.createdAt ? Date.parse(b.createdAt) : 0;
        return (tb - ta) || ((b.id || 0) - (a.id || 0));
      });
    }
    return list.sort((a, b) => {
      const da = a.dueAt ? Date.parse(a.dueAt) : Number.POSITIVE_INFINITY;
      const db = b.dueAt ? Date.parse(b.dueAt) : Number.POSITIVE_INFINITY;
      if (da !== db) return da - db;
      return (b.id || 0) - (a.id || 0);
    });
  }

  function renderFeedItemCard(item, room, workspace) {
    if (item.type === 'POLL' && item.poll) return renderPollBlock(item.poll, room);
    const canMarkComplete = ['STUDENT', 'CR'].includes(room.role);
    const safeLink = item.link ? safeUrl(item.link) : '';
    const isTrackable = item.type === 'ASSIGNMENT' || item.type === 'FORM';
    const isDone = Boolean(isTrackable && item.completedOrSubmittedByMe);
    const isOverdue = Boolean(isTrackable && item.dueAt && !isDone && Date.parse(item.dueAt) < Date.now());
    const dueLabel = item.type === 'FORM' ? 'Deadline' : 'Due';
    const refsHtml = (item.references || []).map(r => r.accessible
      ? `<span class="tag on">${esc(r.targetType)}: ${esc(r.targetTitle)}</span>`
      : `<span class="tag">${esc(r.targetType)}: ${esc(r.unavailableReason || 'Archived or unavailable')}</span>`).join(' ');
    return `<article class="card ${isDone ? 'done' : ''}" style="margin-top:10px">
      <div class="row-wrap" style="justify-content:space-between">
        <h3>[${esc(item.type)}] ${esc(item.title)}</h3>
        <div class="row-wrap" style="gap:6px">
          ${isOverdue ? '<span class="tag" style="margin:0;border-color:#ff5a1f;color:#ffb020">Overdue</span>' : ''}
          ${isDone ? '<span class="tag on" style="margin:0">Completed</span>' : ''}
          <span class="tag" style="margin:0">${esc(item.status)}</span>
        </div>
      </div>
      <p class="sub">${esc(item.tagDisplay)} · by ${esc(item.author.name)}${isTrackable ? ` · ${dueLabel}: ${esc(fmtDateTime(item.dueAt))}` : ''}</p>
      ${item.summary ? `<p style="margin-top:6px">${esc(item.summary)}</p>` : ''}
      <div class="row-wrap" style="margin-top:6px">
        ${safeLink ? `<a class="btn sm ghost" href="${esc(safeLink)}" target="_blank" rel="noopener noreferrer">Open link</a>` : ''}
        ${item.attachment ? `<button class="btn sm ghost" type="button" data-dl-url="${esc(item.attachment.url)}" data-dl-name="${esc(item.attachment.name)}">📎 ${esc(item.attachment.name)}</button>` : ''}
        ${refsHtml}
      </div>
      <div class="card-actions">
        ${canMarkComplete && item.type === 'ASSIGNMENT' && item.status === 'PUBLISHED'
          ? `<button class="btn sm ${item.completedOrSubmittedByMe ? 'ghost' : ''}" type="button" data-room-asg-done="${item.id}" data-done="${item.completedOrSubmittedByMe ? '1' : '0'}">${item.completedOrSubmittedByMe ? 'Undo complete' : 'Mark complete'}</button>` : ''}
        ${canMarkComplete && item.type === 'FORM'
          ? `<button class="btn sm ${item.completedOrSubmittedByMe ? 'ghost' : ''}" type="button" data-room-form-done="${item.id}" data-done="${item.completedOrSubmittedByMe ? '1' : '0'}">${item.completedOrSubmittedByMe ? 'Undo complete' : 'Mark complete'}</button>` : ''}
        ${item.type === 'ASSIGNMENT'
          ? `<button class="btn sm ghost" type="button" data-room-toggle-disc="${item.id}">${String(workspace.openDiscussionId) === String(item.id) ? 'Hide discussion' : `Discussion (${item.visibleCommentCount || 0})`}</button>` : ''}
      </div>
      ${item.type === 'ASSIGNMENT' && String(workspace.openDiscussionId) === String(item.id)
        ? renderRoomDiscussion(workspace, item.id) : ''}
    </article>`;
  }

  function renderWorkspaceNoticesTab(workspace) {
    const { room, sections, selectedSection } = workspace;
    const isStaff = ['CR', 'TEACHER'].includes(room.role);
    const meId = String(Api.user()?.id || '');
    const meta = workspace.routineMeta || { sections: sections || [], subjects: [] };
    const options = sections.map(s => `<option value="${s.id}" ${s.id === selectedSection ? 'selected' : ''}>${esc(s.name)}</option>`).join('');
    const tagSecChecks = renderNotionTagPicker('sectionIds', 'Sections', (sections || []).map(s => [s.id, s.name]), 'All sections (search or select…)');
    const tagSubjChecks = renderNotionTagPicker('subjectIds', 'Subjects', (meta.subjects || []).map(s => [s.id, s.code, s.title]), 'Select subjects…');
    return `<div class="grid" style="margin-top:12px">
      <div class="card">
        <h2>Classroom notices</h2>
        <form id="searchRoomNotices" class="row"><input aria-label="Search notices" name="q" placeholder="Search notices…" value="${esc(workspace.query || '')}"><button class="btn sm ghost" type="submit">Search</button></form>
        <div class="stack" style="margin-top:12px">
          ${(workspace.notices || []).map(n => {
            const ownNotice = n.author && String(n.author.id) === meId;
            return `<article style="padding:10px 0;border-bottom:1px solid var(--line)">
              <div class="row-wrap" style="justify-content:space-between;align-items:center">
                <h3 style="margin:0">${esc(n.title)}</h3>
                ${n.pinned ? '<span class="tag on" style="margin:0">Pinned</span>' : ''}
              </div>
              ${n.tagDisplay || n.author ? `<p class="sub" style="margin:4px 0">${n.tagDisplay ? esc(n.tagDisplay) + ' · ' : ''}${n.author ? 'by ' + esc(n.author.name) : ''}</p>` : ''}
              <p>${esc(n.body)}</p>
              ${ownNotice ? `<div class="row-wrap" style="margin-top:6px">
                <button class="btn xs ghost" type="button" data-room-arch-notice="${n.id}">Archive</button>
                <button class="btn xs danger" type="button" data-room-del-notice="${n.id}">Delete</button>
              </div>` : ''}
            </article>`;
          }).join('') || '<p class="sub" style="margin:0">No notices found.</p>'}
        </div>
        ${isStaff ? `<form id="publishRoomNotice" class="stack" style="margin-top:14px;padding-top:12px;border-top:1px solid var(--line)">
          <h3 style="margin:0">Post notice</h3>
          <input name="title" placeholder="Notice title" aria-label="Notice title" required maxlength="150">
          <textarea name="body" placeholder="Notice text" aria-label="Notice text" rows="2" maxlength="5000"></textarea>
          ${tagSecChecks}
          ${tagSubjChecks}
          <label class="chk"><input type="checkbox" name="pinned"> Pin notice to top</label>
          <button class="btn sm" type="submit">Publish notice</button>
        </form>` : ''}
      </div>
      <div class="card stack">
        <h2>Sections &amp; access</h2>
        <form id="selectSection" class="stack">
          <label>My section <select name="section" required style="margin-top:6px"><option value="">Choose a section</option>${options}</select></label>
          <button class="btn sm" type="submit">Save section</button>
        </form>
        ${room.role === 'CR' || room.teacherCreator ? `<form id="addSection" class="row">
          <input name="name" placeholder="New section name" aria-label="New section name" maxlength="100" required>
          <button class="btn sm" type="submit">Add section</button>
        </form>` : ''}
        ${room.role === 'CR' ? `<div class="stack" style="padding-top:10px;border-top:1px solid var(--line)">
          <h3 style="margin:0">Invitations</h3>
          <p>Student key: <code>${esc(room.studentKey)}</code></p>
          <div class="row-wrap">
            <button class="btn sm ghost" type="button" id="rotateKey">Replace student key</button>
            <button class="btn sm" type="button" id="issueInvite">Create teacher link (24 hours)</button>
            <button class="btn sm danger" type="button" id="revokeInvite">Revoke teacher link</button>
          </div>
          ${state.invitation ? `<label>Single-use teacher link <input readonly value="${esc(state.invitation)}" style="margin-top:6px"></label>` : ''}
        </div>` : ''}
      </div>
    </div>`;
  }

  function renderWorkspaceAssignmentsTab(workspace) {
    const { room, sections } = workspace;
    const isStaff = ['CR', 'TEACHER'].includes(room.role);
    const canMarkComplete = ['STUDENT', 'CR'].includes(room.role);
    const meta = workspace.routineMeta || { sections: sections || [], subjects: [] };
    const allAssignments = (workspace.feed || []).filter(item => item.type === 'ASSIGNMENT');
    const compFilter = workspace.asgCompletionFilter || 'all';
    const sortMode = workspace.asgSort || 'deadline';
    const pendingCount = allAssignments.filter(i => !i.completedOrSubmittedByMe).length;
    const doneCount = allAssignments.filter(i => i.completedOrSubmittedByMe).length;
    const filteredAssignments = allAssignments.filter(item => {
      if (compFilter === 'pending') return !item.completedOrSubmittedByMe;
      if (compFilter === 'completed') return Boolean(item.completedOrSubmittedByMe);
      return true;
    });
    const assignments = sortCourseworkItems(filteredAssignments, sortMode);
    const teaching = workspace.teaching;
    const tagSecChecks = renderNotionTagPicker('sectionIds', 'Sections', (sections || []).map(s => [s.id, s.name]), 'All sections (search or select…)');
    const tagSubjChecks = renderNotionTagPicker('subjectIds', 'Subjects', (meta.subjects || []).map(s => [s.id, s.code, s.title]), 'Select subjects…');

    const statusSortBar = `<div class="row-wrap" style="justify-content:space-between;align-items:center;margin-top:10px">
      ${canMarkComplete ? `<div class="row-wrap">
        <button class="btn sm ${compFilter === 'all' ? '' : 'ghost'}" type="button" data-room-asg-filter="all">All (${allAssignments.length})</button>
        <button class="btn sm ${compFilter === 'pending' ? '' : 'ghost'}" type="button" data-room-asg-filter="pending">Not completed (${pendingCount})</button>
        <button class="btn sm ${compFilter === 'completed' ? '' : 'ghost'}" type="button" data-room-asg-filter="completed">Completed (${doneCount})</button>
      </div>` : '<span></span>'}
      <label class="row-wrap" style="gap:6px;font-size:.84rem">Sort
        <select id="roomAsgSort" style="width:auto;padding:6px 12px">
          <option value="deadline" ${sortMode === 'deadline' ? 'selected' : ''}>Deadline (soonest)</option>
          <option value="newest" ${sortMode === 'newest' ? 'selected' : ''}>Newest first</option>
        </select>
      </label>
    </div>`;

    const myAssignmentsHtml = isStaff && teaching ? `<div class="card" style="margin-top:16px">
      <h3>My assignments (${teaching.assignments.length})</h3>
      ${teaching.assignments.map(a => `<div class="slot-item" style="margin-top:6px">
        <b>${esc(a.title)}</b> (${esc(a.status)}) · ${a.completedCount} done<br>
        <span class="sub">${esc(a.tagDisplay)} · Due: ${esc(fmtDateTime(a.dueAt))}</span>
        <div class="row-wrap" style="margin-top:4px">
          ${a.status === 'DRAFT' ? `<button class="btn sm" type="button" data-room-pub-asg="${a.id}">Publish</button>` : ''}
          ${a.status === 'PUBLISHED' ? `<button class="btn sm ghost" type="button" data-room-close-asg="${a.id}">Close</button>` : ''}
          ${a.status !== 'ARCHIVED' ? `<button class="btn sm ghost" type="button" data-room-arch-asg="${a.id}">Archive</button>` : ''}
          ${a.attachment && a.status !== 'ARCHIVED' ? `<button class="btn sm ghost" type="button" data-room-detach-asg="${a.id}">Detach attachment</button>` : ''}
          <button class="btn sm ghost" type="button" data-room-subs="${a.id}">Submissions</button>
          <button class="btn sm danger" type="button" data-room-del-asg="${a.id}">Delete</button>
        </div>
      </div>`).join('') || '<p class="sub">None yet.</p>'}
      ${workspace.detachNotice ? `<div class="card" style="margin-top:8px;padding:8px">
        <p class="sub" style="margin:0">${esc(workspace.detachNotice.explanation)}</p>
        <button class="btn sm ghost" type="button" style="margin-top:6px" data-room-reattach-asg="${workspace.detachNotice.assignmentId}" data-att-id="${workspace.detachNotice.attachmentId}">Undo detach</button>
      </div>` : ''}
    </div>` : '';

    return `<section style="margin-top:12px">
      <h2>Classroom assignments</h2>
      ${renderFeedFilterBar(workspace)}
      ${statusSortBar}
      <div class="grid" style="margin-top:14px">
        <div>
          ${assignments.map(item => renderFeedItemCard(item, room, workspace)).join('') || '<p class="card sub">No assignments matching the filter.</p>'}
          ${myAssignmentsHtml}
        </div>
        ${isStaff ? `<form class="card stack" id="roomAsgForm" style="align-self:start">
          <h3 style="margin:0">Create tagged assignment</h3>
          <input name="title" placeholder="Title" required maxlength="150">
          <textarea name="description" placeholder="Instructions (optional)" rows="2"></textarea>
          <input name="link" placeholder="External link (optional, https://…)">
          <label>Due date <input name="dueAt" type="datetime-local" style="margin-top:4px"></label>
          <label>Attachment (optional) <input name="file" type="file" style="margin-top:4px"></label>
          ${tagSecChecks}
          ${tagSubjChecks}
          <label class="chk"><input type="checkbox" name="publishNow" checked> Publish immediately to students</label>
          <button class="btn sm" type="submit">Create assignment</button>
        </form>` : ''}
      </div>
    </section>`;
  }

  function renderWorkspaceFormsTab(workspace) {
    const { room, sections } = workspace;
    const isStaff = ['CR', 'TEACHER'].includes(room.role);
    const canMarkComplete = ['STUDENT', 'CR'].includes(room.role);
    const meta = workspace.routineMeta || { sections: sections || [], subjects: [] };
    const allForms = (workspace.feed || []).filter(item => item.type === 'FORM');
    const feedPolls = (workspace.feed || []).filter(item => item.type === 'POLL');
    const compFilter = workspace.formCompletionFilter || 'all';
    const sortMode = workspace.formSort || 'deadline';
    const pendingCount = allForms.filter(i => !i.completedOrSubmittedByMe).length;
    const doneCount = allForms.filter(i => i.completedOrSubmittedByMe).length;
    const filteredForms = allForms.filter(item => {
      if (compFilter === 'pending') return !item.completedOrSubmittedByMe;
      if (compFilter === 'completed') return Boolean(item.completedOrSubmittedByMe);
      return true;
    });
    const sortedForms = sortCourseworkItems(filteredForms, sortMode);
    const polls = workspace.polls || [];
    const teaching = workspace.teaching;
    const tagSecChecks = renderNotionTagPicker('sectionIds', 'Sections', (sections || []).map(s => [s.id, s.name]), 'All sections (search or select…)');
    const tagSubjChecks = renderNotionTagPicker('subjectIds', 'Subjects', (meta.subjects || []).map(s => [s.id, s.code, s.title]), 'Select subjects…');

    const statusSortBar = `<div class="row-wrap" style="justify-content:space-between;align-items:center;margin-top:10px">
      ${canMarkComplete ? `<div class="row-wrap">
        <button class="btn sm ${compFilter === 'all' ? '' : 'ghost'}" type="button" data-room-form-filter="all">All forms (${allForms.length})</button>
        <button class="btn sm ${compFilter === 'pending' ? '' : 'ghost'}" type="button" data-room-form-filter="pending">Not completed (${pendingCount})</button>
        <button class="btn sm ${compFilter === 'completed' ? '' : 'ghost'}" type="button" data-room-form-filter="completed">Completed (${doneCount})</button>
      </div>` : '<span></span>'}
      <label class="row-wrap" style="gap:6px;font-size:.84rem">Sort forms
        <select id="roomFormSort" style="width:auto;padding:6px 12px">
          <option value="deadline" ${sortMode === 'deadline' ? 'selected' : ''}>Deadline (soonest)</option>
          <option value="newest" ${sortMode === 'newest' ? 'selected' : ''}>Newest first</option>
        </select>
      </label>
    </div>`;

    const myFormsHtml = isStaff && teaching ? `<div class="card" style="margin-top:16px">
      <h3>My forms (${teaching.forms.length}) &amp; polls (${teaching.polls.length})</h3>
      ${teaching.forms.map(f => `<div class="slot-item" style="margin-top:6px">
        <b>${esc(f.title)}</b> (${f.submittedCount} submitted) · Deadline: ${esc(fmtDateTime(f.deadline))}
        <div class="row-wrap" style="margin-top:4px">
          ${!f.archived ? `<button class="btn sm ghost" type="button" data-room-arch-form="${f.id}">Archive</button>` : ''}
          <button class="btn sm danger" type="button" data-room-del-form="${f.id}">Delete</button>
        </div>
      </div>`).join('') || '<p class="sub">No forms yet.</p>'}
      ${teaching.polls.map(p => `<div class="slot-item" style="margin-top:6px">
        <b>${esc(p.question)}</b> (${esc(p.status)})
        <div class="row-wrap" style="margin-top:4px">
          ${p.status === 'OPEN' ? `<button class="btn sm ghost" type="button" data-room-close-poll="${p.id}">Close</button>` : ''}
          ${p.status !== 'ARCHIVED' ? `<button class="btn sm ghost" type="button" data-room-arch-poll="${p.id}">Archive</button>` : ''}
        </div>
      </div>`).join('')}
    </div>` : '';

    return `<section style="margin-top:12px">
      <h2>Forms &amp; classroom polls</h2>
      ${renderFeedFilterBar(workspace)}
      ${statusSortBar}
      <div style="margin-top:12px">
        ${sortedForms.map(item => renderFeedItemCard(item, room, workspace)).join('') || '<p class="card sub">No forms matching the filter.</p>'}
        ${compFilter === 'all' && feedPolls.length ? `<h3 style="margin-top:16px">Polls</h3>${feedPolls.map(item => renderFeedItemCard(item, room, workspace)).join('')}` : ''}
        ${compFilter === 'all' && polls.length && !feedPolls.length ? `<h3 style="margin-top:16px">Polls</h3>${polls.map(p => renderPollBlock(p, room)).join('')}` : ''}
      </div>
      ${isStaff ? `<div class="grid" style="margin-top:16px">
        <form class="card stack" id="roomFormCreateForm">
          <h3 style="margin:0">Publish tagged form</h3>
          <input name="title" placeholder="Form title" required maxlength="150">
          <input name="url" placeholder="https://forms.gle/..." required>
          <textarea name="description" placeholder="Description (optional)" rows="2"></textarea>
          <label>Deadline <input name="deadline" type="datetime-local" style="margin-top:4px"></label>
          ${tagSecChecks}
          ${tagSubjChecks}
          <button class="btn sm" type="submit">Publish form</button>
        </form>
        <form class="card stack" id="roomPollForm">
          <h3 style="margin:0">Create classroom poll</h3>
          <input name="question" placeholder="Poll question" required maxlength="300">
          <textarea name="optionsText" placeholder="Options (one per line, min 2)" rows="3" required></textarea>
          <label>Voter identity <select name="identityMode" style="margin-top:4px"><option value="ANONYMOUS">Anonymous</option><option value="NAMED">Named (visible to creator)</option></select></label>
          <label>Student totals <select name="resultVisibility" style="margin-top:4px"><option value="AFTER_VOTE">Visible after voting</option><option value="AFTER_CLOSE">Visible only after poll closes</option></select></label>
          ${tagSecChecks}
          ${tagSubjChecks}
          <button class="btn sm" type="submit">Publish poll</button>
        </form>
      </div>` : ''}
      ${myFormsHtml}
    </section>`;
  }

  function renderWorkspaceRoutine(workspace) {
    const { room, sections, selectedSection } = workspace;
    const isRoomCr = room.role === 'CR';
    const routine = workspace.routine;
    const meta = workspace.routineMeta || { sections: sections || [], subjects: [], teachers: [] };
    const activeSecId = workspace.routineSectionId || (routine && routine.sectionId) || selectedSection || (sections[0] && sections[0].id) || '';
    const sectionTabs = (sections || []).map(s => {
      const active = String(s.id) === String(activeSecId);
      return `<button type="button" role="tab" id="routine-tab-${s.id}" aria-controls="routine-panel" aria-selected="${active}" class="routine-tab ${active ? 'on' : ''}" data-routine-section="${s.id}">${esc(s.name)}</button>`;
    }).join('');

    const editingSlot = workspace.editSlotId && routine
      ? (routine.days || []).flatMap(d => d.slots || []).find(s => String(s.id) === String(workspace.editSlotId))
      : null;
    const excSlot = workspace.exceptionSlotId && routine
      ? (routine.days || []).flatMap(d => d.slots || []).find(s => String(s.id) === String(workspace.exceptionSlotId))
      : null;

    const subjOptions = (meta.subjects || []).map(s =>
      `<option value="${s.id}" ${editingSlot && editingSlot.subject && String(editingSlot.subject.id) === String(s.id) ? 'selected' : ''}>${esc(s.code)} — ${esc(s.title)}</option>`
    ).join('');
    const teacherOptions = `<option value="">Unassigned</option>` + (meta.teachers || []).map(t =>
      `<option value="${t.id}" ${editingSlot && editingSlot.teacher && String(editingSlot.teacher.id) === String(t.id) ? 'selected' : ''}>${esc(t.name)}</option>`
    ).join('');
    const excTeacherOptions = `<option value="">Unassigned</option>` + (meta.teachers || []).map(t =>
      `<option value="${t.id}" ${excSlot && excSlot.teacher && String(excSlot.teacher.id) === String(t.id) ? 'selected' : ''}>${esc(t.name)}</option>`
    ).join('');

    const conflicts = (routine && routine.teacherConflicts) || [];
    const conflictBanner = conflicts.length
      ? `<div class="card" role="status" style="margin-top:10px"><b>Teacher conflict flag (${conflicts.length}):</b> ${conflicts.map(c =>
          `${esc(c.teacherName)} (${esc(c.day)} ${esc(c.start)}–${esc(c.end)}) also in ${esc(c.conflictingSectionName)} (${esc(c.subjectCode)})`).join(' · ')}</div>`
      : '';

    const rawDays = routine?.days || [];
    const dayMap = Object.fromEntries(rawDays.map(d => [d.day, d]));
    const weekDays = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY'];
    ['FRIDAY', 'SATURDAY'].forEach(d => { if (dayMap[d] && (dayMap[d].slots || []).length) weekDays.push(d); });
    const weekStartDate = routine && routine.weekStart ? new Date(routine.weekStart + 'T00:00:00') : null;
    const days = weekDays.map((dayName, idx) => {
      if (dayMap[dayName]) return dayMap[dayName];
      let dateStr = null;
      if (weekStartDate && !Number.isNaN(weekStartDate.getTime())) {
        const dt = new Date(weekStartDate);
        dt.setDate(dt.getDate() + idx);
        dateStr = dt.toISOString().slice(0, 10);
      }
      return { day: dayName, date: dateStr, slots: [] };
    });
    const allSlots = days.flatMap(d => d.slots || []);
    const times = [...new Set(allSlots.map(s => s.start))].sort();
    const periodHeader = startTime => {
      const ends = allSlots.filter(s => s.start === startTime).map(s => s.end).filter(Boolean).sort();
      if (!ends.length) return esc(startTime);
      const shortestEnd = ends[0];
      return `${esc(startTime)}–${esc(shortestEnd)}`;
    };
    const slotCell = s => {
      const exBadge = s.cancelled ? ' <span class="tag">CANCELLED</span>'
        : (s.exception ? ' <span class="tag on">RESCHEDULED</span>' : '');
      const rowConflicts = (s.teacherConflicts || []).length
        ? `<p class="err">Teacher clash with ${s.teacherConflicts.map(c => esc(c.conflictingSectionName) + ' ' + esc(c.start) + '–' + esc(c.end)).join(', ')}</p>` : '';
      return `<div class="slot-item ${s.cancelled ? 'slot-cancelled' : ''}">
        <span class="slot-code">${esc(s.subject.code)}</span>${exBadge}
        <div class="slot-meta">${esc(s.start)}–${esc(s.end)} · Rm ${esc(s.room)}${s.teacher ? '<br>' + esc(s.teacher.name) : ''}</div>
        ${s.exception && s.exception.note ? `<div class="sub" style="margin:4px 0 0">${esc(s.exception.note)}</div>` : ''}
        ${rowConflicts}
        ${isRoomCr ? `<details><summary>Manage slot</summary><div class="row-wrap" style="margin-top:6px">
          <button class="btn xs ghost" type="button" data-sec-edit-slot="${s.id}">Edit</button>
          <button class="btn xs ghost" type="button" data-sec-exc-slot="${s.id}">Exception</button>
          ${s.exception ? `<button class="btn xs ghost" type="button" data-sec-del-exc="${s.exception.id}">Clear</button>` : ''}
          <button class="btn xs danger" type="button" data-sec-del-slot="${s.id}">Delete</button>
        </div></details>` : ''}
      </div>`;
    };
    const dayCells = slots => {
      const cells = [];
      for (let column = 0; column < times.length;) {
        const starting = slots.filter(slot => slot.start === times[column]);
        let span = 1;
        while (starting.length && column + span < times.length &&
               starting.every(slot => slot.end > times[column + span]) &&
               !slots.some(slot => slot.start === times[column + span])) span++;
        cells.push(`<td colspan="${span}" class="${starting.length ? '' : 'empty-slot'}">${starting.map(slotCell).join('')}</td>`);
        column += span;
      }
      return cells.join('');
    };
    const daysHtml = times.length ? `<div class="routine-scroll" id="routine-panel" role="tabpanel" aria-labelledby="routine-tab-${esc(activeSecId)}"><table class="room-grid">
      <caption>${esc(routine.sectionName)} weekly timetable (${times.length} periods)</caption><thead><tr><th scope="col">Day \\ Period</th>
      ${times.map(t => `<th scope="col">${periodHeader(t)}</th>`).join('')}</tr></thead><tbody>
      ${days.map(day => `<tr><th scope="row">${esc(DAY_SHORT[day.day] || day.day)}${day.date ? '<br><small class="sub">' + esc(day.date) + '</small>' : ''}</th>
        ${dayCells(day.slots || [])}</tr>`).join('')}
      </tbody></table></div>` : `<div id="routine-panel" role="tabpanel" aria-labelledby="routine-tab-${esc(activeSecId)}"><p class="sub" style="margin-top:12px">No slots scheduled for this section yet.</p></div>`;

    const copyPreview = workspace.copyPreview;

    return `<section style="margin-top:12px">
      <h2>Section routine${routine ? ` — ${esc(routine.sectionName)}` : ''}</h2>
      <div class="row-wrap" style="justify-content:space-between;align-items:end;margin-top:8px">
        <div class="routine-tabs" role="tablist" aria-label="Section routine tabs">${sectionTabs}</div>
        <div class="row-wrap" style="align-items:end">
          <label>Week of <input id="roomRoutineWeek" type="date" value="${esc(workspace.routineWeekOf || '')}"></label>
          <button class="btn sm ghost" type="button" id="roomRoutineTemplate" ${workspace.routineWeekOf ? '' : 'disabled aria-disabled="true" title="Already showing recurring view"'}>Recurring view</button>
          ${isRoomCr ? '<button class="btn sm ghost" type="button" id="roomRoutineHistory">Action history</button>' : ''}
        </div>
      </div>
      ${workspace.routineMsg ? `<p class="ok-msg" style="margin-top:8px">${esc(workspace.routineMsg)}</p>` : ''}
      ${conflictBanner}
      ${daysHtml}
      ${isRoomCr ? `
        <div class="grid" style="margin-top:16px">
          <form class="card" id="roomSubjectForm">
            <h3>Add subject</h3>
            <input name="code" placeholder="Code (e.g. CSE 3220)" required maxlength="20">
            <input name="title" placeholder="Subject title" required maxlength="120" style="margin-top:6px">
            <button class="btn sm" style="margin-top:8px">Add subject</button>
          </form>
          <form class="card" id="roomSlotForm">
            <h3>${editingSlot ? 'Edit recurring slot' : 'Add recurring slot'}</h3>
            <select name="day" aria-label="Day">${DAY_ORDER.map(d => `<option value="${d}" ${editingSlot && editingSlot.day === d ? 'selected' : ''}>${DAY_SHORT[d]}</option>`).join('')}</select>
            <div class="row-wrap" style="margin-top:6px">
              <input name="startTime" type="time" required value="${editingSlot ? esc(editingSlot.start) : '09:00'}">
              <input name="endTime" type="time" required value="${editingSlot ? esc(editingSlot.end) : '10:00'}">
            </div>
            <input name="room" placeholder="Room" required maxlength="30" value="${editingSlot ? esc(editingSlot.room) : ''}" style="margin-top:6px">
            <select name="subjectId" required style="margin-top:6px">${subjOptions || '<option value="">Add a subject first</option>'}</select>
            <select name="teacherId" style="margin-top:6px">${teacherOptions}</select>
            <div class="row-wrap" style="margin-top:8px">
              <button class="btn sm">${editingSlot ? 'Save slot' : 'Add slot'}</button>
              ${editingSlot ? '<button class="btn sm ghost" type="button" id="cancelSecSlotEdit">Cancel</button>' : ''}
            </div>
          </form>
        </div>
        ${excSlot ? `<form class="card" id="roomExceptionForm" style="margin-top:12px">
          <h3>Dated exception — ${esc(excSlot.subject.code)} (${esc(excSlot.day)})</h3>
          <input name="date" type="date" required value="${esc(excSlot.date || workspace.routineWeekOf || '')}">
          <select name="type" style="margin-top:6px"><option value="CANCELLED">Cancel only this date</option><option value="RESCHEDULED">Reschedule this date</option></select>
          <div class="row-wrap" style="margin-top:6px">
            <input name="startTime" type="time" value="${esc(excSlot.start)}">
            <input name="endTime" type="time" value="${esc(excSlot.end)}">
            <input name="room" placeholder="Room" value="${esc(excSlot.room)}" maxlength="30">
          </div>
          <select name="teacherId" style="margin-top:6px">${excTeacherOptions}</select>
          <input name="note" placeholder="Optional note" maxlength="250" style="margin-top:6px">
          <div class="row-wrap" style="margin-top:8px">
            <button class="btn sm">Save exception</button>
            <button class="btn sm ghost" type="button" id="cancelSecExc">Cancel</button>
          </div>
        </form>` : ''}
        <form class="card" id="roomCopyForm" style="margin-top:12px">
          <h3>Copy routine</h3>
          <div class="row-wrap">
            <label>From <select name="sourceSectionId" id="copySourceSel">${(sections || []).map(s => `<option value="${s.id}" ${String(s.id) === String(workspace.copySourceId || activeSecId) ? 'selected' : ''}>${esc(s.name)}</option>`).join('')}</select></label>
            <label>To <select name="targetSectionId" id="copyTargetSel">${(sections || []).map(s => `<option value="${s.id}" ${String(s.id) === String(workspace.copyTargetId || (sections[1] ? sections[1].id : '')) ? 'selected' : ''}>${esc(s.name)}</option>`).join('')}</select></label>
            <label>Scope <select name="scope" id="copyScopeSel">
              <option value="WEEK">Whole week</option>
              <option value="DAY">One day</option>
              <option value="SLOTS">Selected slots</option>
            </select></label>
            <label>Day <select name="day">${DAY_ORDER.map(d => `<option value="${d}">${DAY_SHORT[d]}</option>`).join('')}</select></label>
          </div>
          <div class="row-wrap" style="margin-top:8px">${(routine && (routine.days || []).flatMap(d => d.slots || []) || []).map(s =>
            `<label style="font-size:.85rem"><input type="checkbox" name="slotIds" value="${s.id}"> ${esc(DAY_SHORT[s.day] || s.day)} ${esc(s.start)} ${esc(s.subject.code)}</label>`).join('')}</div>
          <div class="row-wrap" style="margin-top:8px">
            <button class="btn sm ghost" type="button" id="previewCopyBtn">Preview copy</button>
            <button class="btn sm" type="submit">Copy routine</button>
          </div>
          ${copyPreview ? `<div style="margin-top:10px">
            <p><b>Preview (${esc(copyPreview.sourceSectionName)} → ${esc(copyPreview.targetSectionName)}):</b> Adding ${copyPreview.toAdd.length} slot(s), replacing ${copyPreview.toReplace.length} slot(s).</p>
            ${copyPreview.teacherConflicts.length ? `<p class="err">Teacher conflicts: ${copyPreview.teacherConflicts.map(c => esc(c.teacherName) + ' vs ' + esc(c.conflictingSectionName) + ' ' + esc(c.day) + ' ' + esc(c.start)).join('; ')}</p>` : ''}
            ${copyPreview.requiresReplaceConfirmation ? `<label><input type="checkbox" id="confirmReplaceChk"> Confirm replacing ${copyPreview.toReplace.length} overlapping slot(s) in ${esc(copyPreview.targetSectionName)}</label>` : ''}
          </div>` : ''}
        </form>
      ` : ''}
    </section>`;
  }

  function formatAssistantAnswer(text) {
    const blocks = [];
    let listTag = null;
    let items = [];
    let tableRows = [];
    let inCode = false;
    let codeLines = [];
    const flushList = () => {
      if (items.length && listTag) blocks.push(`<${listTag}>${items.join('')}</${listTag}>`);
      listTag = null;
      items = [];
    };
    const flushTable = () => {
      if (!tableRows.length) return;
      const splitRow = r => r.replace(/^\||\|$/g, '').split('|').map(c => c.trim());
      const isSep = r => /^\s*\|?(\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$/.test(r);
      const hasHeader = tableRows.length >= 2 && isSep(tableRows[1]);
      if (hasHeader) {
        const heads = splitRow(tableRows[0]).map(c => `<th>${formatInline(c)}</th>`).join('');
        const body = tableRows.slice(2).map(r => `<tr>${splitRow(r).map(c => `<td>${formatInline(c)}</td>`).join('')}</tr>`).join('');
        blocks.push(`<div class="ans-table-wrap"><table class="ans-table"><thead><tr>${heads}</tr></thead><tbody>${body}</tbody></table></div>`);
      } else {
        tableRows.forEach(r => blocks.push('<p>' + formatInline(r) + '</p>'));
      }
      tableRows = [];
    };
    const formatInline = s => {
      const links = [];
      let html = esc(s)
        .replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, (_, label, url) => {
          const clean = safeUrl(url);
          if (!clean) return label;
          const idx = links.length;
          links.push(`<a href="${esc(clean)}" target="_blank" rel="noopener noreferrer">${label}</a>`);
          return `\u0000L${idx}\u0000`;
        })
        .replace(/`([^`]+)`/g, '<code>$1</code>')
        .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
        .replace(/(^|[^*])\*([^*\n]+)\*(?!\*)/g, '$1<em>$2</em>')
        .replace(/(https?:\/\/[^\s<]+)/g, url => {
          const clean = safeUrl(url.replace(/[.,;!?)]+$/, ''));
          const trail = url.slice(url.replace(/[.,;!?)]+$/, '').length);
          return clean ? `<a href="${esc(clean)}" target="_blank" rel="noopener noreferrer">${url.slice(0, url.length - trail.length)}</a>${trail}` : url;
        });
      return html.replace(/\u0000L(\d+)\u0000/g, (_, idx) => links[Number(idx)] || '');
    };
    for (const rawLine of String(text ?? '').split(/\r?\n/)) {
      const trimmed = rawLine.trim();
      if (/^```/.test(trimmed)) {
        flushList();
        flushTable();
        if (inCode) {
          blocks.push(`<pre class="ans-code"><code>${esc(codeLines.join('\n'))}</code></pre>`);
          codeLines = [];
          inCode = false;
        } else {
          inCode = true;
        }
        continue;
      }
      if (inCode) {
        codeLines.push(rawLine);
        continue;
      }
      if (/^\|.+\|$/.test(trimmed)) {
        flushList();
        tableRows.push(trimmed);
        continue;
      }
      flushTable();
      if (/^[-*]\s+/.test(trimmed)) {
        if (listTag !== 'ul') { flushList(); listTag = 'ul'; }
        items.push('<li>' + formatInline(trimmed.replace(/^[-*]\s+/, '')) + '</li>');
      } else if (/^\d+\.\s+/.test(trimmed)) {
        if (listTag !== 'ol') { flushList(); listTag = 'ol'; }
        items.push('<li>' + formatInline(trimmed.replace(/^\d+\.\s+/, '')) + '</li>');
      } else {
        flushList();
        if (/^-{3,}$/.test(trimmed)) {
          blocks.push('<hr class="ans-hr">');
        } else if (trimmed) {
          blocks.push(/^#{1,6}\s+/.test(trimmed)
            ? '<p class="ans-head"><strong>' + formatInline(trimmed.replace(/^#{1,6}\s+/, '')) + '</strong></p>'
            : '<p>' + formatInline(trimmed) + '</p>');
        }
      }
    }
    if (inCode && codeLines.length) blocks.push(`<pre class="ans-code"><code>${esc(codeLines.join('\n'))}</code></pre>`);
    flushList();
    flushTable();
    return blocks.join('');
  }

  function renderRoomAssistantMessage(item) {
    if (item.me) return `<div class="msg me"><small>You</small>${esc(item.text)}</div>`;
    const sources = (item.sources || []).map(source =>
      `<span class="assistant-source">${esc(source.type)} · ${esc(source.title)}</span>`
    ).join('');
    const action = item.action;
    let actionCard = '';
    if (action) {
      const id = action.actionId;
      let controls = '';
      if (action.status === 'PENDING') {
        controls = `<div class="row-wrap" style="margin-top:8px">
          <button class="btn sm" type="button" data-room-ast-confirm="${id}">Confirm</button>
          <button class="btn sm ghost" type="button" data-room-ast-cancel="${id}">Cancel</button>
          <button class="btn sm ${action.needsRepreview ? '' : 'ghost'}" type="button" data-room-ast-repreview="${id}">Re-preview</button>
        </div>`;
      } else if (action.status === 'APPLIED') {
        controls = `<div class="row-wrap" style="margin-top:8px">
          <button class="btn sm ghost" type="button" data-room-ast-undo="${id}">Undo</button>
        </div>`;
      } else if (action.status === 'UNDONE') {
        controls = `<div class="row-wrap" style="margin-top:8px">
          <button class="btn sm ghost" type="button" data-room-ast-redo="${id}">Redo</button>
        </div>`;
      }
      const warningsHtml = (action.warnings || []).length
        ? `<p class="err" style="margin-top:6px">${action.warnings.map(w => esc(w)).join('<br>')}</p>` : '';
      const statusBadge = `<span class="tag ast-status ast-status-${esc(String(action.status || 'PENDING').toLowerCase())}">${esc(action.status || 'PENDING')}</span>`;
      const isCreate = action.before === null || action.before === undefined;
      const diffHtml = isCreate
        ? `<div class="assistant-diff-grid single"><section><small>Proposed new item</small>${assistantPreview(action.after)}</section></div>`
        : `<div class="assistant-diff-grid">
            <section><small>Before</small>${assistantPreview(action.before)}</section>
            <section><small>After</small>${assistantPreview(action.after)}</section>
          </div>`;
      actionCard = `<div class="assistant-preview">
        <div class="row-wrap" style="justify-content:space-between;align-items:center;gap:6px">
          <strong>${esc(action.summary)}</strong>
          <div class="row-wrap" style="gap:6px;align-items:center">
            ${statusBadge}
            <span class="tag">${esc(action.scope)} · ${esc(action.timeZone || 'Asia/Dhaka')}</span>
          </div>
        </div>
        ${action.audienceSummary ? `<p class="sub" style="margin:4px 0">Audience: ${esc(action.audienceSummary)}</p>` : ''}
        ${warningsHtml}
        ${diffHtml}
        ${controls}
      </div>`;
    }
    return `<div class="msg ai"><small>Classroom assistant</small><div class="answer-text">${formatAssistantAnswer(item.text)}</div>
      ${sources ? `<div class="assistant-sources">${sources}</div>` : ''}${actionCard}</div>`;
  }

  function renderWorkspaceAssistant(workspace) {
    const { room } = workspace;
    const msgs = workspace.assistantMessages || [];
    const hint = room.role === 'CR'
      ? 'Ask about this classroom, or run confirmed actions like "Post notice: ...", "Add assignment: ...", "Add form: ...", "Create poll: ...", "Add class ...", "Cancel ...", or "Reschedule ...".'
      : room.role === 'TEACHER'
        ? 'Ask about this classroom, or run confirmed actions like "Post notice: ...", "Add assignment: ...", "Add form: ...", "Create poll: ...", or "Update assignment deadline to Friday at 5pm".'
        : 'Ask a question about this classroom\'s notices, assignments, forms, polls, or routine (e.g. "routine sunday" then "Section B").';
    const suggestions = room.role === 'CR'
      ? [
          { tag: 'Routine Q&A', prompt: 'routine sunday', send: true },
          { tag: 'Add Notice', prompt: 'Post pinned notice for Section 1: Lab Room Change: Lab starts at 10:00 in B-306' },
          { tag: 'Update Notice', prompt: "Update notice 'Lab Room Change': Lab moved to Room B-308" },
          { tag: 'Pin Notice', prompt: 'Pin notice Lab Room Change' },
          { tag: 'Add Assignment', prompt: 'Add assignment: Socket Lab 4 due Friday at 5pm link https://demo.classsync.kuet.edu/lab4 for Section A' },
          { tag: 'Update Deadline', prompt: 'Extend Socket Lab assignment deadline to Friday at 6pm' },
          { tag: 'Add Form', prompt: 'Add form: Viva Slot Form url https://forms.demo.classsync.kuet.edu/viva deadline Friday at 5pm' },
          { tag: 'Add Poll', prompt: 'Create anonymous poll: Best makeup slot? options: Sunday 2pm, Monday 3pm' },
          { tag: 'Add Routine Slot', prompt: 'Add class CSE 3209 in Section 1 on Thursday 14:00-15:00 room B-306' },
          { tag: 'Cancel Class', prompt: "Cancel tomorrow's CSE 3209 class in Section A" },
          { tag: 'Move / Reschedule', prompt: "Move Thursday's CSE 3209 class in Section A to room 405" }
        ]
      : room.role === 'TEACHER'
        ? [
            { tag: 'Routine Q&A', prompt: 'routine today', send: true },
            { tag: 'Add Notice', prompt: 'Post pinned notice for Section 1: Lab Room Change: Lab starts at 10:00 in B-306' },
            { tag: 'Update Notice', prompt: "Update notice 'Lab Room Change': Lab moved to Room B-308" },
            { tag: 'Pin Notice', prompt: 'Pin notice Lab Room Change' },
            { tag: 'Add Assignment', prompt: 'Add assignment: Socket Lab 4 due Friday at 5pm link https://demo.classsync.kuet.edu/lab4 for Section A' },
            { tag: 'Update Deadline', prompt: 'Extend Socket Lab assignment deadline to Friday at 6pm' },
            { tag: 'Add Form', prompt: 'Add form: Viva Slot Form url https://forms.demo.classsync.kuet.edu/viva deadline Friday at 5pm' },
            { tag: 'Add Poll', prompt: 'Create anonymous poll: Best makeup slot? options: Sunday 2pm, Monday 3pm' }
          ]
        : [
            { tag: 'Routine Q&A', prompt: 'routine sunday', send: true },
            { tag: 'Follow-up Section', prompt: 'Section B', send: true },
            { tag: 'Assignments', prompt: 'What assignments do we have?', send: true },
            { tag: 'Open Forms', prompt: 'What forms are open?', send: true },
            { tag: 'Recent Notices', prompt: 'What are the latest notices?', send: true }
          ];
    const suggestionsOpen = Boolean(workspace.assistantSuggestionsOpen);
    const suggestionsHtml = `<div class="assistant-suggestions-wrap">
      <button class="btn xs ghost assistant-suggestions-toggle" type="button" id="toggleRoomAssistantSuggestions" aria-expanded="${suggestionsOpen ? 'true' : 'false'}">
        ${suggestionsOpen ? 'Hide prompt suggestions ▴' : `Prompt suggestions (${suggestions.length}) ▾`}
      </button>
      ${suggestionsOpen ? `<div class="assistant-suggestions-list" role="list">${suggestions.map(item => `
        <button class="assistant-suggestion-item" type="button" role="listitem" data-ast-prompt="${esc(item.prompt)}" ${item.send ? 'data-ast-send="1"' : 'data-ast-fill="1"'}>
          <span class="assistant-suggestion-tag">${esc(item.tag)}</span>
          <span class="assistant-suggestion-text">${esc(item.prompt)}</span>
        </button>`).join('')}
      </div>` : ''}
    </div>`;
    const messagesHtml = msgs.length
      ? msgs.map(renderRoomAssistantMessage).join('')
      : `<div class="msg ai"><small>Classroom assistant</small>${esc(hint)}</div>`;

    return `<section class="card" style="margin-top:16px">
      <div class="row-wrap" style="justify-content:space-between;align-items:center">
        <h2 style="margin:0">Classroom AI assistant</h2>
        ${msgs.length ? '<button class="btn xs ghost" type="button" id="clearRoomAssistant">Clear chat</button>' : ''}
      </div>
      <p class="sub" style="margin-top:6px">Classroom-scoped Q&A, follow-up context, and confirmed actions (add/update notice, assignment, form, poll, routine slot, or cancel/reschedule). Nothing mutates or notifies until you confirm.</p>
      <div class="card chat" id="roomAssistantMsgs" aria-live="polite" style="margin-top:8px">${messagesHtml}</div>
      ${suggestionsHtml}
      ${workspace.assistantError ? `<p class="err" role="alert" style="margin-top:8px">${esc(workspace.assistantError)}</p>` : ''}
      <form class="row" id="roomAssistantForm" style="margin-top:8px">
        <input id="roomAssistantInput" placeholder="Ask or instruct in ${esc(room.name)}…" autocomplete="off" ${workspace.assistantLoading ? 'disabled' : ''}>
        <button class="btn" type="submit" ${workspace.assistantLoading ? 'disabled' : ''}>${workspace.assistantLoading ? 'Working…' : 'Send'}</button>
      </form>
    </section>`;
  }

  function renderWorkspaceNotifications(workspace) {
    const notifications = workspace.notifications || [];
    return `<section class="card" style="margin-top:16px">
      <div class="row-wrap" style="justify-content:space-between;align-items:center">
        <h2 style="margin:0">Classroom notifications</h2>
        <button class="btn sm ghost" type="button" id="refreshRoomNotifications">Refresh</button>
      </div>
      <p class="sub" style="margin-top:6px">Live room announcements, routine changes, coursework updates, and private replies visible to you.</p>
      <div id="roomNotificationList" style="margin-top:8px">${notifications.length
        ? notifications.map(n => `<article style="padding:10px 0;border-bottom:1px solid var(--line)">
            <div class="row-wrap" style="justify-content:space-between;gap:6px">
              <b>${esc(n.title)}</b>
              <span class="sub">${esc(n.eventType)}${n.sectionName ? ' · ' + esc(n.sectionName) : ''} · ${esc(fmtDateTime(n.createdAt))}</span>
            </div>
            <p style="margin:4px 0 0">${esc(n.message)}</p>
          </article>`).join('')
        : '<p class="sub">No classroom notifications yet.</p>'}</div>
    </section>`;
  }

  function renderWorkspaceDriveStorage(workspace) {
    const { room } = workspace;
    const isCr = room.role === 'CR';
    const drive = workspace.driveStatus || { status: 'DISCONNECTED', oauthConfigured: false, grantedScope: 'https://www.googleapis.com/auth/drive.file', sharingBoundaryNotice: '' };
    const files = workspace.files || [];
    const folders = workspace.driveFolders || [];

    const folderSelector = isCr && drive.status === 'CONNECTED'
      ? `<div class="row-wrap" style="margin-top:8px">
          <button class="btn sm ghost" type="button" id="driveLoadFolders">Load Drive folders</button>
          ${folders.length ? `<form id="driveSelectFolderForm" class="row-wrap">
            <select name="folderId">${folders.map(f => `<option value="${esc(f.id)}" ${f.id === drive.folderId ? 'selected' : ''}>${esc(f.name)}</option>`).join('')}</select>
            <button class="btn sm" type="submit">Use selected folder</button>
          </form>` : ''}
          <form id="driveCreateFolderForm" class="row-wrap">
            <input name="name" placeholder="New classroom folder name" maxlength="120" required>
            <button class="btn sm" type="submit">Create folder</button>
          </form>
        </div>
        <p class="sub" style="margin-top:4px">Changing the default folder affects future uploads only; existing classroom file references remain intact.</p>`
      : '';

    const callbackUrl = drive.redirectUri || (location.origin + '/drive-callback.html');
    let originMismatch = false;
    let callbackOrigin = '';
    try {
      callbackOrigin = new URL(callbackUrl).origin;
      originMismatch = drive.oauthConfigured && callbackOrigin !== location.origin;
    } catch { /* ignore malformed URL */ }
    const crControls = isCr
      ? `<div class="row-wrap" style="margin-top:10px">
          ${drive.status === 'DISCONNECTED'
            ? `<button class="btn sm" type="button" data-drive-auth="CONNECT" ${drive.oauthConfigured ? '' : 'disabled'}>Connect Google Drive</button>`
            : ''}
          ${drive.status === 'EXPIRED' || drive.status === 'CONNECTED'
            ? `<button class="btn sm ghost" type="button" data-drive-auth="RECONNECT" ${drive.oauthConfigured ? '' : 'disabled'}>Reconnect Google Drive</button>`
            : ''}
          ${drive.status === 'HANDOVER_REQUIRED' || drive.status === 'CONNECTED'
            ? `<button class="btn sm ghost" type="button" data-drive-auth="HANDOVER" ${drive.oauthConfigured ? '' : 'disabled'}>CR handover</button>`
            : ''}
          ${drive.status !== 'DISCONNECTED'
            ? '<button class="btn sm danger" type="button" id="driveDisconnectBtn">Disconnect</button>'
            : ''}
        </div>
        ${!drive.oauthConfigured ? `<div class="drive-callout">
          <p><strong>Google Drive OAuth is not configured on the backend server yet.</strong></p>
          <p>Set real <code>GOOGLE_DRIVE_CLIENT_ID</code>, <code>GOOGLE_DRIVE_CLIENT_SECRET</code>, <code>GOOGLE_DRIVE_REDIRECT_URI</code> (recommended: <code>${esc(location.origin + '/drive-callback.html')}</code>), and <code>DRIVE_TOKEN_ENCRYPTION_KEY</code> in the backend environment, then restart the server.</p>
          <p class="sub" style="margin:0">In the meantime, classroom file uploads automatically use local storage.</p>
        </div>` : ''}
        ${originMismatch ? `<div class="drive-callout">
          <p><strong>Origin mismatch detected for Google Drive callback.</strong></p>
          <p>Backend redirect URI is <code>${esc(callbackUrl)}</code>, but you are viewing <code>${esc(location.origin)}</code>. Open ClassSync at <a href="${esc(callbackOrigin)}/#classrooms">${esc(callbackOrigin)}</a> or update <code>GOOGLE_DRIVE_REDIRECT_URI</code> so the OAuth callback shares your login session.</p>
        </div>` : ''}
        ${workspace.driveError ? `<p class="err" style="margin-top:8px" role="alert">${esc(workspace.driveError)}</p>` : ''}
        ${folderSelector}`
      : '';

    const isStaff = ['CR', 'TEACHER'].includes(room.role);
    const uploadBox = isStaff ? `<form id="roomDirectFileForm" class="row-wrap" style="margin-top:14px;padding-top:12px;border-top:1px solid var(--line)">
      <input name="file" type="file" required aria-label="Upload classroom file">
      <button class="btn sm" type="submit">Upload file</button>
    </form>` : '';

    const fileRows = files.map(f => `<article style="padding:8px 0;border-bottom:1px solid var(--line)">
      <div class="row-wrap" style="justify-content:space-between;align-items:center">
        <div>
          <b>${esc(f.name)}</b> <span class="tag">${esc(f.storageType)}</span>
          <span class="sub">by ${esc(f.uploadedByName)}${room.role !== 'STUDENT' && f.providerFolderId ? ' · Folder ' + esc(f.providerFolderId) : ''}${f.parentItemType ? ' · Linked to ' + esc(f.parentItemType) + ' #' + esc(f.parentItemId) : ''}</span>
        </div>
        <button class="btn sm ghost" type="button" data-dl-url="${esc(f.downloadUrl)}" data-dl-name="${esc(f.name)}">Download</button>
      </div>
    </article>`).join('');

    return `<section class="card" style="margin-top:16px">
      ${room.role !== 'STUDENT' ? `<h2>Settings · Storage · Google Drive</h2>
      <p><b>Status:</b> <span class="tag">${esc(drive.status)}</span>
        ${drive.ownerName ? ` · Owner: ${esc(drive.ownerName)}` : ''}
        ${drive.connectedAccountEmail ? ` (${esc(drive.connectedAccountEmail)})` : ''}</p>
      <p><b>Default folder:</b> ${drive.folderId ? `${esc(drive.folderName || 'Selected')} (<code>${esc(drive.folderId)}</code>)` : 'Not selected yet'}</p>
      <p class="sub">Scope: <code>${esc(drive.grantedScope || 'https://www.googleapis.com/auth/drive.file')}</code> · Callback URI: <code>${esc(callbackUrl)}</code></p>
      ${drive.lastError ? `<p class="err">${esc(drive.lastError)}</p>` : ''}
      ${drive.sharingBoundaryNotice ? `<p class="sub">${esc(drive.sharingBoundaryNotice)}</p>` : ''}
      ${crControls}` : ''}
      <h3 style="margin-top:14px">Classroom files (${files.length})</h3>
      ${uploadBox}
      ${fileRows || '<p class="sub" style="margin-top:8px">No files uploaded in this classroom yet.</p>'}
    </section>`;
  }

  function renderWorkspaceChat(workspace) {
    const { room } = workspace;
    const meId = Api.user()?.id;
    const online = workspace.chatOnline || [];
    const messages = workspace.chatMessages || [];
    const onlineText = online.length ? online.map(u => esc(u.name)).join(', ') : 'No one online yet';
    const rows = messages.length
      ? messages.map(m => {
          const isMe = m.sender && String(m.sender.id) === String(meId);
          const canDel = !m.deleted && (isMe || room.role === 'CR');
          return `<div class="msg ${isMe ? 'me' : ''}">
            <small>${esc(m.sender ? m.sender.name : 'Member')} · ${esc(fmtDateTime(m.sentAt))}</small>
            <div>${m.deleted ? '<i>Message deleted</i>' : esc(m.content)}</div>
            ${canDel ? `<button class="btn xs ghost" type="button" data-room-chat-del="${m.id}" style="margin-top:4px">Delete</button>` : ''}
          </div>`;
        }).join('')
      : '<p class="sub">No messages in this classroom yet. All sections share this chat.</p>';

    return `<section class="card" style="margin-top:16px">
      <div class="row-wrap" style="justify-content:space-between;align-items:center">
        <h2>Classroom group chat</h2>
        <span class="sub" id="roomOnline">Online (${online.length}): ${onlineText}</span>
      </div>
      <div class="card chat" id="roomChatMsgs" aria-live="polite" style="margin-top:8px">${rows}</div>
      <form class="row" id="roomChatForm" style="margin-top:8px">
        <input id="roomChatInput" placeholder="Message ${esc(room.name)} (all sections)…" maxlength="2000" autocomplete="off" required>
        <button class="btn" type="submit">Send</button>
      </form>
    </section>`;
  }

  function renderRoutineEditor() {
    const editing = state.editSlotId ? findSlotById(state.editSlotId) : null;
    const subjects = state.subjects || [];
    const selectedSubjectId = editing ? editing.subject.id : (subjects[0] ? subjects[0].id : '');
    const selectedSubject = subjects.find(s => String(s.id) === String(selectedSubjectId));
    const teachers = selectedSubject ? (selectedSubject.teachers || []) : [];

    const subjectOptions = subjects.length
      ? subjects.map(s => `<option value="${s.id}" ${String(s.id) === String(selectedSubjectId) ? 'selected' : ''}>${esc(s.code)} — ${esc(s.title)}</option>`).join('')
      : '<option value="">No subjects yet (add one below)</option>';

    const teacherOptions = '<option value="">Unassigned</option>' + teachers.map(t =>
      `<option value="${t.id}" ${editing && editing.teacher && editing.teacher.id === t.id ? 'selected' : ''}>${esc(t.name)}</option>`
    ).join('');

    return `<div class="card stack" style="margin-top:16px">
      <h3>${editing ? 'Edit routine slot' : 'Add routine slot'}</h3>
      <form id="slotForm" class="stack">
        <div class="row-wrap">
          <div class="field-col">
            <label for="slotDay">Day</label>
            <select id="slotDay" name="day" class="in" required>
              ${DAY_ORDER.map(d => `<option value="${d}" ${(editing ? editing.day : 'SUNDAY') === d ? 'selected' : ''}>${DAY_SHORT[d]} (${d})</option>`).join('')}
            </select>
          </div>
          <div class="field-col">
            <label for="slotStart">Start</label>
            <input id="slotStart" name="startTime" type="time" value="${esc(editing ? editing.start : '08:00')}" required>
          </div>
          <div class="field-col">
            <label for="slotEnd">End</label>
            <input id="slotEnd" name="endTime" type="time" value="${esc(editing ? editing.end : '08:50')}" required>
          </div>
          <div class="field-col">
            <label for="slotRoom">Room</label>
            <input id="slotRoom" name="room" placeholder="e.g. 301" maxlength="30" value="${esc(editing ? editing.room : '')}" required>
          </div>
        </div>
        <div class="row-wrap">
          <div class="field-col">
            <label for="slotSubject">Subject</label>
            <select id="slotSubject" name="subjectId" class="in" required>${subjectOptions}</select>
          </div>
          <div class="field-col">
            <label for="slotTeacher">Teacher (optional)</label>
            <select id="slotTeacher" name="teacherId" class="in">${teacherOptions}</select>
          </div>
        </div>
        <div class="row-wrap">
          <button class="btn" type="submit" ${subjects.length ? '' : 'disabled'}>${editing ? 'Save slot' : 'Add slot'}</button>
          ${editing ? '<button class="btn ghost" type="button" id="cancelSlotEdit">Cancel edit</button>' : ''}
        </div>
      </form>
      ${canManageSubjects() ? `
        <hr style="border:0;border-top:1px solid var(--line);margin:6px 0">
        <h3 style="margin-bottom:0">Subjects (${subjects.length})</h3>
        <form id="subjectForm" class="row-wrap">
          <input name="code" placeholder="Code (e.g. CSE 3201)" maxlength="20" required style="max-width:190px">
          <input name="title" placeholder="Subject title" maxlength="120" required>
          <button class="btn sm" type="submit">Add subject</button>
        </form>
        ${subjects.length ? `<div class="row-wrap">${subjects.map(s => `<span class="tag">${esc(s.code)} · ${esc(s.title)} <button type="button" data-del-subject="${s.id}" aria-label="Delete ${esc(s.code)}" style="background:none;border:0;color:inherit;cursor:pointer;padding:0 0 0 4px">✕</button></span>`).join('')}</div>` : ''}
      ` : ''}
    </div>`;
  }

  function renderAssignmentComments(assignmentId) {
    const list = state.commentsByAsg[assignmentId];
    const itemsHtml = list === undefined
      ? '<p class="sub" style="margin:8px 0">Loading comments…</p>'
      : (list.length
        ? list.map(c => `<div class="comment-row">
            <div class="comment ${c.visibility === 'TEACHER_ONLY' ? 'priv' : ''}">
              <strong>${esc(c.author ? c.author.name : 'User')}:</strong> ${esc(c.text)}
            </div>
            ${canModifyItem(c) ? `<button class="btn xs danger" type="button" data-del-comment="${c.id}" data-asg-id="${assignmentId}">✕</button>` : ''}
          </div>`).join('')
        : '<p style="font-size:.8rem;color:var(--mut);margin-top:8px">No comments yet.</p>');

    return `<div style="margin-top:12px;padding-top:10px;border-top:1px solid var(--line)">
      ${itemsHtml}
      <form class="comment-form" data-comment-form="${assignmentId}">
        <input name="text" placeholder="Write a comment…" maxlength="1000" required>
        <div class="comment-form-bar">
          <select class="in" name="visibility">
            <option value="PUBLIC">Public</option>
            <option value="TEACHER_ONLY">Teacher only (private)</option>
          </select>
          <button class="btn sm" type="submit">Post</button>
        </div>
      </form>
    </div>`;
  }

  function renderAssignmentCard(a) {
    const statusClass = a.status === 'DRAFT' ? 'badge-draft' : (a.status === 'CLOSED' ? 'badge-closed' : 'on');
    const safeLink = safeUrl(a.link);
    const commentsOpen = String(state.openCommentsId) === String(a.id);

    return `<div class="card ${a.completedByMe ? 'done' : ''}">
      <div class="notice-head">
        <h3>${esc(a.title)}</h3>
        <span class="tag ${statusClass}" style="margin:0">${esc(a.status)}</span>
      </div>
      <div class="row-wrap" style="margin-top:4px">
        <span class="tag on" style="margin:0">${esc(a.subject ? a.subject.code : '')}</span>
        <span style="font-size:.78rem;color:var(--mut)">by ${esc(a.author ? a.author.name : 'Unknown')}</span>
      </div>
      ${a.description ? `<p style="margin-top:10px">${esc(a.description)}</p>` : ''}
      <div class="row-wrap" style="margin-top:8px">
        ${safeLink ? `<a class="btn sm ghost" href="${esc(safeLink)}" target="_blank" rel="noopener noreferrer">Open link</a>` : ''}
        ${a.attachment ? `<button class="btn sm ghost" type="button" data-dl-url="${esc(a.attachment.url)}" data-dl-name="${esc(a.attachment.name)}">📎 ${esc(a.attachment.name)}</button>` : ''}
      </div>
      <div class="meta">
        <span>Due ${esc(fmtDateTime(a.dueAt))} · ${a.completedCount} done</span>
      </div>
      <div class="card-actions">
        <button class="btn sm ghost" type="button" data-toggle-comments="${a.id}">${commentsOpen ? 'Hide comments' : 'Comments'}</button>
        ${(isStudentOnly() || isCr()) ? `<button class="btn sm ${a.completedByMe ? 'ghost' : ''}" type="button" data-complete-asg="${a.id}" data-done="${a.completedByMe ? '1' : '0'}" ${a.status === 'CLOSED' && !a.completedByMe ? 'disabled' : ''}>${a.completedByMe ? 'Undo complete' : 'Mark complete'}</button>` : ''}
        ${isAuthor(a) && a.status === 'DRAFT' ? `<button class="btn sm" type="button" data-publish-asg="${a.id}">Publish</button>` : ''}
        ${isAuthor(a) && a.status === 'PUBLISHED' ? `<button class="btn sm ghost" type="button" data-close-asg="${a.id}">Close</button>` : ''}
        ${canModifyItem(a) ? `<button class="btn sm danger" type="button" data-del-asg="${a.id}">Delete</button>` : ''}
      </div>
      ${commentsOpen ? renderAssignmentComments(a.id) : ''}
    </div>`;
  }

  function renderFormCard(f) {
    const safeLink = safeUrl(f.url);
    return `<div class="card ${f.submittedByMe ? 'done' : ''}">
      <h3>${esc(f.title)}</h3>
      ${f.description ? `<p style="margin-top:6px">${esc(f.description)}</p>` : ''}
      <div class="meta">
        <span>Deadline: ${esc(fmtDateTime(f.deadline))}</span>
        <span>${f.submittedCount} submitted</span>
      </div>
      <div class="card-actions">
        ${safeLink ? `<a class="btn sm" href="${esc(safeLink)}" target="_blank" rel="noopener noreferrer">Open form</a>` : ''}
        ${(isStudentOnly() || isCr()) ? `<button class="btn sm ghost" type="button" data-submit-form="${f.id}" data-submitted="${f.submittedByMe ? '1' : '0'}">${f.submittedByMe ? 'Undo complete' : 'Mark complete'}</button>` : ''}
        ${canModifyItem(f) ? `<button class="btn sm ghost" type="button" data-edit-form="${f.id}">Edit</button><button class="btn sm danger" type="button" data-del-form="${f.id}">Delete</button>` : ''}
      </div>
    </div>`;
  }

  const views = {
    classrooms() {
      const workspace = state.workspace;
      if (workspace) {
        const { room } = workspace;
        const activeTab = workspace.activeTab || 'notices';
        const feed = workspace.feed || [];
        const asgCount = feed.filter(i => i.type === 'ASSIGNMENT').length;
        const formCount = feed.filter(i => i.type === 'FORM' || i.type === 'POLL').length;
        const notifCount = (workspace.notifications || []).length;
        const fileCount = (workspace.files || []).length;
        const tabs = [
          ['notices', 'Notices & Overview', (workspace.notices || []).length],
          ['assignments', 'Assignments', asgCount],
          ['forms', 'Forms & Polls', formCount],
          ['routine', 'Routine', workspace.routine ? workspace.routine.totalSlots : null],
          ['chat', 'Chat', (workspace.chatMessages || []).length],
          ['notifications', 'Notifications', notifCount],
          ['assistant', 'AI Assistant', null],
          ['files', 'Files & Drive', fileCount]
        ];
        const tabBar = `<nav class="room-tabs" role="tablist" aria-label="Classroom workspace tabs">
          ${tabs.map(([id, label, count]) => `<button type="button" role="tab" aria-selected="${activeTab === id}" class="room-tab ${activeTab === id ? 'on' : ''}" data-room-tab="${id}">${esc(label)}${count !== null && count !== undefined ? `<span class="tab-count">${count}</span>` : ''}</button>`).join('')}
        </nav>`;
        let tabBody = '';
        if (activeTab === 'notices') tabBody = renderWorkspaceNoticesTab(workspace);
        else if (activeTab === 'assignments') tabBody = renderWorkspaceAssignmentsTab(workspace);
        else if (activeTab === 'forms') tabBody = renderWorkspaceFormsTab(workspace);
        else if (activeTab === 'routine') tabBody = renderWorkspaceRoutine(workspace);
        else if (activeTab === 'chat') tabBody = renderWorkspaceChat(workspace);
        else if (activeTab === 'notifications') tabBody = renderWorkspaceNotifications(workspace);
        else if (activeTab === 'assistant') tabBody = renderWorkspaceAssistant(workspace);
        else tabBody = renderWorkspaceDriveStorage(workspace);

        return `<div class="row-wrap" style="justify-content:space-between;align-items:center;margin-bottom:14px">
            <div class="row-wrap" style="align-items:center">
              <button class="btn ghost sm" type="button" id="switchRoom">← Switch classroom</button>
              <span class="tag on" style="margin:0">${esc(room.role)}</span>
            </div>
            <button class="btn sm danger" type="button" id="leaveCurrentRoom">Leave classroom</button>
          </div>
          <h1>${esc(room.name)}</h1>
          ${tabBar}
          <p class="err" id="roomInlineErr" role="alert" ${state.error ? '' : 'hidden'}>${esc(state.error)}</p>
          ${state.statusMsg ? `<p class="ok-msg" role="status">${esc(state.statusMsg)}</p>` : ''}
          ${tabBody}`;
      }
      const rooms = (state.classrooms || []).map(room => {
        const requests = (room.requests || []).map(u => `<div class="row-wrap" style="justify-content:space-between;padding:6px 0;border-bottom:1px solid var(--line)">
          <span style="font-size:.86rem">${esc(u.name)} <span style="color:var(--mut)">(${esc(u.email)})</span></span>
          <button class="btn sm" type="button" data-approve="${u.id}" data-room="${room.id}">Accept</button>
        </div>`).join('');
        return `<article class="card stack">
          <div class="notice-head">
            <h2 style="margin:0">${esc(room.name)}</h2>
            <span class="tag ${room.approved ? 'on' : ''}" style="margin:0">${room.approved ? esc(room.role) : 'Waiting for CR approval'}</span>
          </div>
          <div class="row-wrap" style="margin-top:0">
            ${room.approved ? `<button class="btn sm" type="button" data-open-room="${room.id}">Open classroom</button>` : ''}
            <button class="btn sm ${room.approved ? 'danger' : 'ghost'}" type="button"
              data-leave-room="${room.id}" data-leave-name="${esc(room.name)}"
              data-leave-role="${esc(room.role)}" data-leave-tc="${room.teacherCreator ? '1' : '0'}"
              data-leave-pending="${room.approved ? '0' : '1'}">${room.approved ? 'Leave classroom' : 'Withdraw request'}</button>
          </div>
          ${room.studentKey ? `<p style="margin:0">Student join key: <code>${esc(room.studentKey)}</code></p>
            <form data-appoint="${room.id}" class="row" style="margin-top:0">
              <input name="email" type="email" aria-label="Member email" placeholder="Member email" required>
              <button class="btn sm ghost" type="submit">Appoint CR</button>
            </form>` : ''}
          ${room.role === 'CR' ? `<div style="padding-top:8px;border-top:1px solid var(--line)">
            <h3 style="margin-bottom:4px">Join requests</h3>
            ${requests || '<p style="margin:0">No pending requests</p>'}
          </div>` : ''}
        </article>`;
      }).join('');
      return `<h1>My classrooms</h1>
        ${state.error ? `<p class="err" role="alert">${esc(state.error)}</p>` : ''}
        ${state.statusMsg ? `<p class="ok-msg" role="status">${esc(state.statusMsg)}</p>` : ''}
        ${new URL(location.href).searchParams.has('teacherInvite') ? '<p><button class="btn" type="button" id="acceptTeacher">Accept teacher invitation</button></p>' : ''}
        <div class="grid" style="margin-top:16px">
          <form class="card stack" id="createRoom">
            <h2 style="margin:0">Create classroom</h2>
            <input name="name" aria-label="Classroom name" placeholder="Classroom name (e.g. KUET CSE 3-2)" maxlength="100" required>
            <div class="row" style="margin-top:0">
              <select class="in" name="role" aria-label="Creator role"><option value="CR">As CR</option><option value="TEACHER">As teacher</option></select>
              <button class="btn sm" type="submit">Create</button>
            </div>
          </form>
          <form class="card stack" id="joinRoom">
            <h2 style="margin:0">Join as student</h2>
            <input name="key" aria-label="Classroom key" placeholder="Paste classroom join key" required>
            <div><button class="btn sm" type="submit">Request to join</button></div>
          </form>
        </div>
        <div class="row-wrap" style="justify-content:space-between;align-items:center;margin-top:24px">
          <h2 style="margin:0">Your classrooms (${(state.classrooms || []).length})</h2>
          <button class="btn ghost sm" type="button" id="refreshRooms">Refresh memberships</button>
        </div>
        <div class="grid" style="margin-top:12px">
          ${rooms || '<p class="card sub">No classroom memberships yet. Create a classroom or request to join one with a student key.</p>'}
        </div>`;
    },
    auth() {
      const reg = state.authMode === 'register';
      return `<div class="auth-wrap"><h1>${reg ? 'Create your <em>account</em>' : 'Welcome <em>back</em>'}</h1>
      <p class="sub">${reg ? 'Students and CRs can register here. Teachers are added by the admin.' : 'Log in to see your routine, notices and assignments.'}</p>
      <form id="authForm" class="card auth" novalidate>
        ${reg ? '<input name="name" placeholder="Full name" autocomplete="name" required maxlength="100">' : ''}
        <label>Email<input name="email" type="email" autocomplete="email" required></label>
        <label>Password${reg ? ' (8+ chars, letters and digits)' : ''}<input name="password" type="password" autocomplete="${reg ? 'new-password' : 'current-password'}" required></label>
        ${reg ? '<select name="role" aria-label="Role"><option value="STUDENT">Student</option><option value="CR">CR</option></select>' : ''}
        <p class="err" id="authErr" role="alert"></p>
        <button class="btn" type="submit">${reg ? 'Register' : 'Log in'}</button>
        <button class="btn ghost" type="button" id="authSwitch">${reg ? 'I already have an account' : 'Create an account'}</button>
      </form></div>`;
    },
    home() {
      const notices = (state.noticesPage && state.noticesPage.content) || [];
      const noticeCount = state.noticesPage ? state.noticesPage.totalElements : notices.length;
      return `<h1>Your class,<br><em>in sync.</em></h1>
      <p class="sub">Routine, notices, assignments and forms in one installable app that works offline.</p>
      <div class="hero-grid">
        <div class="card"><div class="stat">${state.pendingAsgCount ?? '—'}</div><p>Pending assignments</p></div>
        <div class="card"><div class="stat">${state.openFormCount ?? '—'}</div><p>Open forms</p></div>
        <div class="card"><div class="stat">${noticeCount}</div><p>Notices</p></div>
        <div class="card"><div class="stat">${state.subjects.length}</div><p>Subjects</p></div>
      </div>
      <h2>Latest notices</h2>
      ${state.loading ? '<p class="sub">Loading…</p>' : `<div class="grid">${notices.slice(0, 4).map(n => noticeCard(n, false)).join('') || '<p class="sub">No notices yet.</p>'}</div>`}`;
    },
    routine() {
      const ed = state.edit && isCr();
      const routine = state.routine || { days: [], totalSlots: 0 };
      const byDay = Object.fromEntries((routine.days || []).map(d => [d.day, d.slots || []]));

      const activeDays = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY'];
      ['FRIDAY', 'SATURDAY'].forEach(d => { if ((byDay[d] || []).length) activeDays.push(d); });

      const timeKeys = Array.from(new Set(
        flattenRoutineSlots(routine).map(s => `${s.start}–${s.end}`)
      )).sort();

      const rows = timeKeys.map(range => `<tr><th>${esc(range)}</th>${activeDays.map(day => {
        const matches = (byDay[day] || []).filter(s => `${s.start}–${s.end}` === range);
        if (!matches.length) return '<td></td>';
        return `<td>${matches.map(s => `<div class="slot-item">
          <b>${esc(s.subject.code)}</b>
          <span>${esc(s.subject.title)}</span><br>
          <span>Rm ${esc(s.room)}${s.teacher ? ' · ' + esc(s.teacher.name) : ''}</span>
          ${ed ? `<div class="slot-actions">
            <button class="btn sm ghost" type="button" data-edit-slot="${s.id}">Edit</button>
            <button class="btn sm danger" type="button" data-del-slot="${s.id}">Delete</button>
          </div>` : ''}
        </div>`).join('')}</td>`;
      }).join('')}</tr>`).join('');

      return `<h1>Class <em>routine</em></h1>
      <p class="sub">Weekly schedule (${routine.totalSlots} slots). ${isCr() ? 'CR can edit slots or undo the last change.' : 'View only.'}</p>
      ${isCr() ? `<div class="row-wrap">
        <button class="btn" type="button" id="toggleEdit">${ed ? 'Close editor' : 'Routine editor'}</button>
        <button class="btn ghost" type="button" id="undoRoutine">Action history</button>
      </div>` : ''}
      ${state.error ? `<p class="err" style="margin-top:10px" role="alert">${esc(state.error)}</p>` : ''}
      ${state.statusMsg ? `<p class="ok-msg" style="margin-top:10px">${esc(state.statusMsg)}</p>` : ''}
      ${ed ? renderRoutineEditor() : ''}
      <div style="overflow:auto;margin-top:16px">
        ${state.loading && !state.routine
          ? '<p class="sub">Loading routine…</p>'
          : (timeKeys.length
            ? `<table><tr><th>Time</th>${activeDays.map(d => `<th>${DAY_SHORT[d]}</th>`).join('')}</tr>${rows}</table>`
            : '<div class="card"><p>No routine slots scheduled yet.</p></div>')}
      </div>`;
    },
    notices() {
      const notices = (state.noticesPage && state.noticesPage.content) || [];
      const editing = state.editNoticeId ? notices.find(n => String(n.id) === String(state.editNoticeId)) : null;

      return `<h1>Notice <em>board</em></h1>
      <p class="sub">Official notices published by CR and teachers.</p>
      <form id="noticeSearchForm" class="row-wrap" style="margin-bottom:16px">
        <input id="noticeQuery" name="q" placeholder="Search notices by title or body…" value="${esc(state.noticeQuery)}" style="max-width:420px">
        <button class="btn sm" type="submit">Search</button>
        ${state.noticeQuery ? '<button class="btn sm ghost" type="button" id="clearNoticeQuery">Clear</button>' : ''}
      </form>
      ${(canPostContent() || editing) ? `<form id="noticeForm" class="card stack" style="margin-bottom:18px">
        <h3>${editing ? 'Edit notice' : 'Publish a notice'}</h3>
        <input id="nt" name="title" placeholder="Notice title" maxlength="150" value="${esc(editing ? editing.title : '')}" required>
        <textarea id="nb" name="body" rows="3" placeholder="Notice details (optional)" maxlength="5000">${esc(editing ? (editing.body || '') : '')}</textarea>
        <div class="row-wrap" style="justify-content:space-between">
          <label class="chk"><input type="checkbox" id="np" name="pinned" ${editing && editing.pinned ? 'checked' : ''}> Pin this notice to top</label>
          <div class="row-wrap">
            ${editing ? '<button class="btn ghost sm" type="button" id="cancelNoticeEdit">Cancel</button>' : ''}
            <button class="btn" type="submit">${editing ? 'Save notice' : 'Publish'}</button>
          </div>
        </div>
      </form>` : ''}
      ${state.error ? `<p class="err" role="alert">${esc(state.error)}</p>` : ''}
      ${state.statusMsg ? `<p class="ok-msg">${esc(state.statusMsg)}</p>` : ''}
      ${state.loading && !state.noticesPage
        ? '<p class="sub">Loading notices…</p>'
        : `<div class="grid" style="margin-top:18px">${notices.map(n => noticeCard(n, true)).join('') || '<p class="sub">No notices found.</p>'}</div>`}`;
    },
    assignments() {
      const subjects = state.subjects || [];
      const list = (state.assignmentsPage && state.assignmentsPage.content) || [];
      const subjectChips = `<span class="tag ${!state.asgSubjectId ? 'on' : ''}" data-asg-subj="">All</span>` +
        subjects.map(s => `<span class="tag ${String(state.asgSubjectId) === String(s.id) ? 'on' : ''}" data-asg-subj="${s.id}">${esc(s.code)}</span>`).join('');

      const statusTabs = ['pending', 'completed', 'all'].map(st =>
        `<button class="btn sm ${state.asgStatus === st ? '' : 'ghost'}" type="button" data-asg-status="${st}">${st[0].toUpperCase() + st.slice(1)}</button>`
      ).join('');

      return `<h1>Assign<em>ments</em></h1>
      <p class="sub">Tagged by subject with file attachments, completion tracking and comments.</p>
      ${canPostContent() ? `<form id="asgForm" class="card stack" style="margin-bottom:18px">
        <h3>New assignment (${esc(state.role)})</h3>
        <div class="row-wrap">
          <div class="field-col">
            <label for="asgTitle">Title</label>
            <input id="asgTitle" name="title" placeholder="Assignment title" maxlength="150" required>
          </div>
          <div class="field-col">
            <label for="asgSubject">Subject</label>
            <select id="asgSubject" name="subjectId" class="in" required>
              ${subjects.length ? subjects.map(s => `<option value="${s.id}">${esc(s.code)} — ${esc(s.title)}</option>`).join('') : '<option value="">Create a subject in Routine first</option>'}
            </select>
          </div>
          <div class="field-col">
            <label for="asgDue">Due date</label>
            <input id="asgDue" name="dueAt" type="datetime-local">
          </div>
        </div>
        <textarea name="description" rows="2" placeholder="Instructions (optional)" maxlength="5000"></textarea>
        <div class="row-wrap">
          <input name="link" type="url" placeholder="External link (optional, https://...)" maxlength="500">
          <input id="asgFile" name="file" type="file" accept=".pdf,.docx,.pptx,.png,.jpg,.jpeg,.zip">
        </div>
        <div class="row-wrap">
          <button class="btn" type="submit" ${subjects.length ? '' : 'disabled'}>Create draft</button>
        </div>
      </form>` : ''}
      ${state.error ? `<p class="err" role="alert">${esc(state.error)}</p>` : ''}
      ${state.statusMsg ? `<p class="ok-msg">${esc(state.statusMsg)}</p>` : ''}
      <div class="row-wrap" style="justify-content:space-between;margin-bottom:10px">
        <div class="row-wrap">${statusTabs}</div>
        <div class="row-wrap">
          <label for="asgSort" style="font-size:.82rem;color:var(--mut)">Sort:</label>
          <select id="asgSort" class="pill">
            <option value="due" ${state.asgSort === 'due' ? 'selected' : ''}>Due date</option>
            <option value="newest" ${state.asgSort === 'newest' ? 'selected' : ''}>Newest</option>
            <option value="subject" ${state.asgSort === 'subject' ? 'selected' : ''}>Subject</option>
          </select>
        </div>
      </div>
      <div style="margin-bottom:18px">${subjectChips}</div>
      ${state.loading && !state.assignmentsPage
        ? '<p class="sub">Loading assignments…</p>'
        : `<div class="grid">${list.map(renderAssignmentCard).join('') || '<p class="sub">No assignments match this filter.</p>'}</div>`}`;
    },
    forms() {
      const forms = (state.formsPage && state.formsPage.content) || [];
      const editing = state.editFormId ? forms.find(f => String(f.id) === String(state.editFormId)) : null;
      const statusTabs = ['pending', 'completed', 'all'].map(st =>
        `<button class="btn sm ${state.formStatus === st ? '' : 'ghost'}" type="button" data-form-status="${st}">${st[0].toUpperCase() + st.slice(1)}</button>`
      ).join('');

      return `<h1>Forms</h1>
      <p class="sub">Fill-ups and registrations posted by CR and teachers.</p>
      ${(canPostContent() || editing) ? `<form id="classFormForm" class="card stack" style="margin-bottom:18px">
        <h3>${editing ? 'Edit form' : 'New form'}</h3>
        <div class="row-wrap">
          <div class="field-col">
            <label for="formTitle">Title</label>
            <input id="formTitle" name="title" placeholder="Form title" maxlength="150" value="${esc(editing ? editing.title : '')}" required>
          </div>
          <div class="field-col">
            <label for="formUrl">Form URL</label>
            <input id="formUrl" name="url" type="url" placeholder="https://forms.gle/..." maxlength="500" value="${esc(editing ? editing.url : '')}" required>
          </div>
          <div class="field-col">
            <label for="formDeadline">Deadline</label>
            <input id="formDeadline" name="deadline" type="datetime-local" value="${esc(editing ? toLocalInput(editing.deadline) : '')}">
          </div>
        </div>
        <textarea name="description" rows="2" placeholder="Description (optional)" maxlength="5000">${esc(editing ? (editing.description || '') : '')}</textarea>
        <div class="row-wrap">
          ${editing ? '<button class="btn ghost sm" type="button" id="cancelFormEdit">Cancel</button>' : ''}
          <button class="btn" type="submit">${editing ? 'Save form' : 'Create form'}</button>
        </div>
      </form>` : ''}
      ${state.error ? `<p class="err" role="alert">${esc(state.error)}</p>` : ''}
      ${state.statusMsg ? `<p class="ok-msg">${esc(state.statusMsg)}</p>` : ''}
      <div class="row-wrap" style="margin-bottom:16px">${statusTabs}</div>
      ${state.loading && !state.formsPage
        ? '<p class="sub">Loading forms…</p>'
        : `<div class="grid">${forms.map(renderFormCard).join('') || '<p class="sub">No forms found.</p>'}</div>`}`;
    },
    chat() {
      return `<h1>Group <em>chat</em></h1><p class="sub">Real-time class room (mock data for now).</p>
      <div class="card chat" id="msgs">${D.chat.map(msg).join('')}</div>
      <div class="row"><input id="ci" placeholder="Message class…"><button class="btn" id="send">Send</button></div>`;
    },
    assistant() {
      const messages = state.assistantMessages.length
        ? state.assistantMessages.map(assistantMessage).join('')
        : '<div class="msg ai"><small>Assistant</small>Ask about class information, or request a routine or notice change.</div>';
      return `<h1>AI <em>assistant</em></h1><p class="sub">Ask a question or request a change. Changes are only applied after confirmation.</p>
      <div class="card chat" id="msgs" aria-live="polite">${messages}</div>
      ${state.assistantError ? `<p class="err" role="alert">${esc(state.assistantError)}</p>` : ''}
      <form class="row" id="assistantForm"><input id="ci" placeholder="Ask or instruct…" autocomplete="off" ${state.assistantLoading ? 'disabled' : ''}>
      <button class="btn" type="submit" ${state.assistantLoading ? 'disabled' : ''}>${state.assistantLoading ? 'Working…' : 'Send'}</button></form>`;
    }
  };

  function renderSession() {
    const u = Api.user();
    $('#who').hidden = $('#logout').hidden = !u;
    if (u) $('#who').textContent = `${u.name} · ${state.role}`;
  }

  let activePage = null;

  function currentPage() {
    const page = location.hash.slice(1) || 'classrooms';
    return state.workspace?.room.legacy && Object.hasOwn(titles, page) ? page : 'classrooms';
  }

  async function fetchHomeData() {
    const [noticesRes, subjectsRes, asgRes, formRes] = await Promise.allSettled([
      Api.get('/notices?page=0&size=4'),
      Api.get('/subjects'),
      Api.get('/assignments?status=pending&page=0&size=1'),
      Api.get('/forms?status=pending&page=0&size=1')
    ]);
    if (noticesRes.status === 'fulfilled') state.noticesPage = noticesRes.value;
    if (subjectsRes.status === 'fulfilled') state.subjects = subjectsRes.value || [];
    if (asgRes.status === 'fulfilled' && asgRes.value) state.pendingAsgCount = asgRes.value.totalElements;
    if (formRes.status === 'fulfilled' && formRes.value) state.openFormCount = formRes.value.totalElements;
  }

  async function fetchRoutineData() {
    const [routineRes, subjectsRes] = await Promise.allSettled([
      Api.get('/routine'),
      Api.get('/subjects')
    ]);
    if (routineRes.status === 'fulfilled') state.routine = routineRes.value;
    else state.error = fmtErr(routineRes.reason);
    if (subjectsRes.status === 'fulfilled') state.subjects = subjectsRes.value || [];
  }

  async function fetchNoticesData() {
    const q = state.noticeQuery ? `&q=${encodeURIComponent(state.noticeQuery)}` : '';
    try {
      state.noticesPage = await Api.get(`/notices?page=0&size=20${q}`);
    } catch (ex) {
      state.error = fmtErr(ex);
    }
  }

  async function fetchAssignmentsData() {
    const params = new URLSearchParams({ page: '0', size: '50', sort: state.asgSort });
    if (state.asgSubjectId) params.set('subjectId', state.asgSubjectId);
    if (state.asgStatus && state.asgStatus !== 'all') params.set('status', state.asgStatus);

    const [asgRes, subjectsRes] = await Promise.allSettled([
      Api.get(`/assignments?${params.toString()}`),
      Api.get('/subjects')
    ]);
    if (asgRes.status === 'fulfilled') state.assignmentsPage = asgRes.value;
    else state.error = fmtErr(asgRes.reason);
    if (subjectsRes.status === 'fulfilled') state.subjects = subjectsRes.value || [];
  }

  async function fetchComments(assignmentId) {
    try {
      state.commentsByAsg[assignmentId] = await Api.get(`/assignments/${assignmentId}/comments`);
    } catch (ex) {
      state.error = fmtErr(ex);
    }
  }

  async function fetchFormsData() {
    const params = new URLSearchParams({ page: '0', size: '50' });
    if (state.formStatus && state.formStatus !== 'all') params.set('status', state.formStatus);
    try {
      state.formsPage = await Api.get(`/forms?${params.toString()}`);
    } catch (ex) {
      state.error = fmtErr(ex);
    }
  }

  async function openRoomWorkspace(roomId, initialTab = 'notices') {
    const path = '/classrooms/' + roomId;
    const workspace = await Api.get(path);
    workspace.notices = (await Api.get(path + '/notices')).content;
    const secParam = workspace.selectedSection ? `?sectionId=${workspace.selectedSection}` : '';
    const isStaff = ['CR', 'TEACHER'].includes(workspace.room.role);
    const e12Reqs = [
      Api.get(path + '/routine' + secParam),
      Api.get(path + '/routine/meta'),
      Api.get(path + '/feed'),
      Api.get(path + '/polls'),
      Api.get(path + '/notifications'),
      isStaff ? Api.get(path + '/storage/google-drive').catch(() => null) : Promise.resolve(null),
      Api.get(path + '/files'),
      Api.get(path + '/chat/messages?size=50'),
      Api.get(path + '/chat/online')
    ];
    if (isStaff) e12Reqs.push(Api.get(path + '/teaching'));
    const [routineRes, metaRes, feedRes, pollRes, notifRes, driveRes, filesRes, chatRes, onlineRes, teachRes] = await Promise.all(e12Reqs);
    workspace.activeTab = initialTab || 'notices';
    workspace.routine = routineRes;
    workspace.routineMeta = metaRes;
    workspace.feed = feedRes;
    workspace.polls = pollRes;
    workspace.notifications = notifRes || [];
    workspace.driveStatus = driveRes || null;
    workspace.driveError = '';
    workspace.files = filesRes || [];
    workspace.chatMessages = (chatRes || []).slice().reverse();
    workspace.chatOnline = (onlineRes && onlineRes.online) || [];
    workspace.driveFolders = [];
    workspace.detachNotice = null;
    workspace.pendingUploadKey = null;
    workspace.teaching = teachRes || null;
    workspace.assistantMessages = [];
    workspace.assistantLoading = false;
    workspace.assistantError = '';
    workspace.assistantClarification = null;
    workspace.routineSectionId = workspace.routine?.sectionId || workspace.selectedSection || null;
    state.workspace = workspace;
    state.error = '';
    if (window.ChatSocket) window.ChatSocket.openRoom(workspace.room.id);
  }

  async function loadPage(v) {
    state.loading = true;
    state.error = '';
    draw(v);
    if (v === 'classrooms') {
      const account = Api.user()?.id;
      try {
        const rooms = await Api.get('/classrooms');
        await Promise.all(rooms.filter(r => r.role === 'CR').map(async r => {
          r.requests = await Api.get(`/classrooms/${r.id}/requests`);
        }));
        if (Api.user()?.id === account) {
          state.classrooms = rooms;
          const reopenRaw = sessionStorage.getItem('classsync.reopenRoom') || localStorage.getItem('classsync.reopenRoom');
          if (reopenRaw) {
            sessionStorage.removeItem('classsync.reopenRoom');
            try { localStorage.removeItem('classsync.reopenRoom'); } catch { /* ignore */ }
            try {
              const reopen = JSON.parse(reopenRaw);
              if (reopen && reopen.roomId && rooms.some(r => String(r.id) === String(reopen.roomId) && r.approved)) {
                await openRoomWorkspace(reopen.roomId, reopen.tab || 'files');
              }
            } catch { /* ignore malformed reopen state */ }
          }
        }
      } catch (ex) { state.error = fmtErr(ex); }
    } else if (v === 'home') await fetchHomeData();
    else if (v === 'routine') await fetchRoutineData();
    else if (v === 'notices') await fetchNoticesData();
    else if (v === 'assignments') await fetchAssignmentsData();
    else if (v === 'forms') await fetchFormsData();
    state.loading = false;
    if (currentPage() === v && Api.isLoggedIn()) draw(v);
  }

  function draw(v) {
    renderSession();
    const navigation = state.workspace?.room.legacy ? Object.keys(titles) : ['classrooms'];
    $('#nav').innerHTML = navigation.map(k => `<a href="#${k}" class="${k === v ? 'on' : ''}">${titles[k]}</a>`).join('');
    $('#view').innerHTML = views[v]();
    bind(v);
    const m = $('#msgs'); if (m) m.scrollTop = m.scrollHeight;
  }

  function render() {
    renderSession();
    if (!Api.isLoggedIn()) {
      state.classrooms = [];
      state.workspace = null;
      state.invitation = null;
      activePage = null;
      $('#nav').innerHTML = '';
      $('#view').innerHTML = views.auth();
      bindAuth();
      return;
    }
    state.role = primaryRole(Api.user());
    const v = currentPage();
    if (v !== activePage) {
      activePage = v;
      state.error = '';
      state.statusMsg = '';
      loadPage(v);
    } else {
      draw(v);
    }
  }

  function bindRoutine(on) {
    on('#toggleEdit', () => {
      state.edit = !state.edit;
      state.editSlotId = null;
      state.error = '';
      state.statusMsg = '';
      draw('routine');
    });

    on('#undoRoutine', async () => {
      state.error = '';
      state.statusMsg = '';
      try {
        const changes = await Api.get('/routine/history');
        const panel = document.createElement('dialog');
        const describe = s => s ? `${s.day} ${s.startTime}–${s.endTime}, room ${s.room}, subject #${s.subjectId}, teacher ${s.teacherId ?? 'unassigned'}` : 'No slot';
        const groups = new Map();
        for (const change of changes) {
          if (!groups.has(change.operationId)) groups.set(change.operationId, []);
          groups.get(change.operationId).push(change);
        }
        panel.innerHTML = '<h2>Your routine changes</h2>' + ([...groups.values()].map(group => {
          const c = group[0];
          return `<article>${group.map(row => `<p>Slot #${row.slotId}: ${esc(describe(row.before))} → ${esc(describe(row.after))}</p>`).join('')}
          ${c.state === 'SUPERSEDED' ? 'Replaced by a new edit' : `<button class="btn sm" type="button" data-change="${c.id}">${c.state === 'UNDONE' ? 'Redo' : 'Undo'}</button>`}</article>`
        }).join('') || '<p>No changes yet.</p>') + '<form method="dialog"><button class="btn sm ghost">Close</button></form>';
        document.body.append(panel);
        panel.onclose = () => panel.remove();
        panel.querySelectorAll('[data-change]').forEach(button => {
          button.onclick = async () => {
            button.disabled = true;
            const c = changes.find(item => String(item.id) === button.dataset.change);
            try {
              state.routine = await Api.post(`/routine/history/${c.id}/${c.state === 'UNDONE' ? 'redo' : 'undo'}`, { revision: c.revision }, { queueable: false });
            } catch (ex) { state.error = fmtErr(ex); }
            panel.close();
            draw('routine');
          };
        });
        panel.showModal();
        return;
      } catch (ex) {
        state.error = fmtErr(ex);
      }
      draw('routine');
    });

    const subjectSel = $('#slotSubject');
    const teacherSel = $('#slotTeacher');
    if (subjectSel && teacherSel) {
      subjectSel.onchange = () => {
        const subj = (state.subjects || []).find(s => String(s.id) === subjectSel.value);
        const ts = subj ? (subj.teachers || []) : [];
        teacherSel.innerHTML = '<option value="">Unassigned</option>' +
          ts.map(t => `<option value="${t.id}">${esc(t.name)}</option>`).join('');
      };
    }

    on('#cancelSlotEdit', () => {
      state.editSlotId = null;
      state.error = '';
      draw('routine');
    });

    const slotForm = $('#slotForm');
    if (slotForm) {
      slotForm.onsubmit = async e => {
        e.preventDefault();
        state.error = '';
        state.statusMsg = '';
        const f = Object.fromEntries(new FormData(slotForm));
        const body = {
          day: f.day,
          startTime: f.startTime,
          endTime: f.endTime,
          room: f.room.trim(),
          subjectId: Number(f.subjectId),
          teacherId: f.teacherId ? Number(f.teacherId) : null
        };
        try {
          const res = state.editSlotId
            ? await Api.put(`/routine/slots/${state.editSlotId}`, body)
            : await Api.post('/routine/slots', body);
          if (res && res.queued) {
            state.statusMsg = 'Slot change queued offline — will sync when online.';
          } else {
            state.statusMsg = state.editSlotId ? 'Slot updated.' : 'Slot added.';
            state.editSlotId = null;
            await fetchRoutineData();
          }
        } catch (ex) {
          state.error = fmtErr(ex);
        }
        draw('routine');
      };
    }

    document.querySelectorAll('[data-edit-slot]').forEach(btn => {
      btn.onclick = () => {
        state.editSlotId = btn.dataset.editSlot;
        state.error = '';
        state.statusMsg = '';
        draw('routine');
      };
    });

    document.querySelectorAll('[data-del-slot]').forEach(btn => {
      btn.onclick = async () => {
        state.error = '';
        state.statusMsg = '';
        try {
          const res = await Api.del(`/routine/slots/${btn.dataset.delSlot}`);
          if (res && res.queued) state.statusMsg = 'Slot deletion queued offline.';
          else {
            if (String(state.editSlotId) === btn.dataset.delSlot) state.editSlotId = null;
            state.statusMsg = 'Slot deleted.';
            await fetchRoutineData();
          }
        } catch (ex) {
          state.error = fmtErr(ex);
        }
        draw('routine');
      };
    });

    const subjectForm = $('#subjectForm');
    if (subjectForm) {
      subjectForm.onsubmit = async e => {
        e.preventDefault();
        state.error = '';
        state.statusMsg = '';
        const f = Object.fromEntries(new FormData(subjectForm));
        try {
          const res = await Api.post('/subjects', { code: f.code.trim(), title: f.title.trim(), teacherIds: [] });
          if (res && res.queued) state.statusMsg = 'Subject queued offline.';
          else {
            state.statusMsg = `Subject ${res.code} added.`;
            await fetchRoutineData();
          }
        } catch (ex) {
          state.error = fmtErr(ex);
        }
        draw('routine');
      };
    }

    document.querySelectorAll('[data-del-subject]').forEach(btn => {
      btn.onclick = async () => {
        state.error = '';
        state.statusMsg = '';
        try {
          const res = await Api.del(`/subjects/${btn.dataset.delSubject}`);
          if (res && res.queued) state.statusMsg = 'Subject deletion queued offline.';
          else {
            state.statusMsg = 'Subject deleted.';
            await fetchRoutineData();
          }
        } catch (ex) {
          state.error = fmtErr(ex);
        }
        draw('routine');
      };
    });
  }

  function bindNotices(on) {
    const searchForm = $('#noticeSearchForm');
    if (searchForm) {
      searchForm.onsubmit = async e => {
        e.preventDefault();
        state.noticeQuery = ($('#noticeQuery').value || '').trim();
        state.error = '';
        state.statusMsg = '';
        await fetchNoticesData();
        draw('notices');
      };
    }

    on('#clearNoticeQuery', async () => {
      state.noticeQuery = '';
      state.error = '';
      state.statusMsg = '';
      await fetchNoticesData();
      draw('notices');
    });

    on('#cancelNoticeEdit', () => {
      state.editNoticeId = null;
      state.error = '';
      draw('notices');
    });

    const noticeForm = $('#noticeForm');
    if (noticeForm) {
      noticeForm.onsubmit = async e => {
        e.preventDefault();
        state.error = '';
        state.statusMsg = '';
        const body = {
          title: ($('#nt').value || '').trim(),
          body: ($('#nb').value || '').trim(),
          pinned: $('#np').checked
        };
        if (!body.title) {
          state.error = 'Notice title is required';
          draw('notices');
          return;
        }
        try {
          const res = state.editNoticeId
            ? await Api.put(`/notices/${state.editNoticeId}`, body)
            : await Api.post('/notices', body);
          if (res && res.queued) {
            state.statusMsg = 'Notice saved offline — will sync when online.';
          } else {
            state.statusMsg = state.editNoticeId ? 'Notice updated.' : 'Notice published.';
            state.editNoticeId = null;
            await fetchNoticesData();
          }
        } catch (ex) {
          state.error = fmtErr(ex);
        }
        draw('notices');
      };
    }

    document.querySelectorAll('[data-edit-notice]').forEach(btn => {
      btn.onclick = () => {
        state.editNoticeId = btn.dataset.editNotice;
        state.error = '';
        state.statusMsg = '';
        draw('notices');
      };
    });

    document.querySelectorAll('[data-del-notice]').forEach(btn => {
      btn.onclick = async () => {
        state.error = '';
        state.statusMsg = '';
        try {
          const res = await Api.del(`/notices/${btn.dataset.delNotice}`);
          if (res && res.queued) state.statusMsg = 'Notice deletion queued offline.';
          else {
            if (String(state.editNoticeId) === btn.dataset.delNotice) state.editNoticeId = null;
            state.statusMsg = 'Notice deleted.';
            await fetchNoticesData();
          }
        } catch (ex) {
          state.error = fmtErr(ex);
        }
        draw('notices');
      };
    });
  }

  function bindAssignments() {
    document.querySelectorAll('[data-asg-subj]').forEach(el => {
      el.onclick = async () => {
        state.asgSubjectId = el.dataset.asgSubj || '';
        state.error = '';
        await fetchAssignmentsData();
        draw('assignments');
      };
    });

    document.querySelectorAll('[data-asg-status]').forEach(btn => {
      btn.onclick = async () => {
        state.asgStatus = btn.dataset.asgStatus;
        state.error = '';
        await fetchAssignmentsData();
        draw('assignments');
      };
    });

    const sortSel = $('#asgSort');
    if (sortSel) {
      sortSel.onchange = async () => {
        state.asgSort = sortSel.value;
        state.error = '';
        await fetchAssignmentsData();
        draw('assignments');
      };
    }

    const asgForm = $('#asgForm');
    if (asgForm) {
      asgForm.onsubmit = async e => {
        e.preventDefault();
        state.error = '';
        state.statusMsg = '';
        const fd = new FormData(asgForm);
        const fileInput = $('#asgFile');
        const btn = asgForm.querySelector('[type=submit]');
        btn.disabled = true;
        try {
          let attachmentId = null;
          if (fileInput && fileInput.files && fileInput.files[0]) {
            const uploadFd = new FormData();
            uploadFd.append('file', fileInput.files[0]);
            const uploaded = await Api.upload('/files', uploadFd);
            attachmentId = uploaded.id;
          }
          const body = {
            title: String(fd.get('title') || '').trim(),
            description: String(fd.get('description') || '').trim() || null,
            subjectId: Number(fd.get('subjectId')),
            dueAt: toIsoInstant(fd.get('dueAt')),
            link: String(fd.get('link') || '').trim() || null,
            attachmentId
          };
          const res = await Api.post('/assignments', body);
          if (res && res.queued) {
            state.statusMsg = 'Assignment queued offline — will sync when online.';
          } else {
            state.statusMsg = 'Draft assignment created. Click Publish to share with students.';
            await fetchAssignmentsData();
          }
        } catch (ex) {
          state.error = fmtErr(ex);
        } finally { btn.disabled = false; }
        draw('assignments');
      };
    }

    document.querySelectorAll('[data-publish-asg]').forEach(btn => {
      btn.onclick = async () => {
        state.error = ''; state.statusMsg = '';
        try {
          await Api.post(`/assignments/${btn.dataset.publishAsg}/publish`);
          state.statusMsg = 'Assignment published.';
          await fetchAssignmentsData();
        } catch (ex) { state.error = fmtErr(ex); }
        draw('assignments');
      };
    });

    document.querySelectorAll('[data-close-asg]').forEach(btn => {
      btn.onclick = async () => {
        state.error = ''; state.statusMsg = '';
        try {
          await Api.post(`/assignments/${btn.dataset.closeAsg}/close`);
          state.statusMsg = 'Assignment closed.';
          await fetchAssignmentsData();
        } catch (ex) { state.error = fmtErr(ex); }
        draw('assignments');
      };
    });

    document.querySelectorAll('[data-del-asg]').forEach(btn => {
      btn.onclick = async () => {
        state.error = ''; state.statusMsg = '';
        try {
          const id = btn.dataset.delAsg;
          const res = await Api.del(`/assignments/${id}`);
          if (res && res.queued) state.statusMsg = 'Deletion queued offline.';
          else {
            if (String(state.openCommentsId) === id) state.openCommentsId = null;
            state.statusMsg = 'Assignment deleted.';
            await fetchAssignmentsData();
          }
        } catch (ex) { state.error = fmtErr(ex); }
        draw('assignments');
      };
    });

    document.querySelectorAll('[data-complete-asg]').forEach(btn => {
      btn.onclick = async () => {
        state.error = ''; state.statusMsg = '';
        const id = btn.dataset.completeAsg;
        const done = btn.dataset.done === '1';
        try {
          const res = done
            ? await Api.del(`/assignments/${id}/complete`)
            : await Api.post(`/assignments/${id}/complete`);
          if (res && res.queued) state.statusMsg = 'Completion change queued offline.';
          else {
            state.statusMsg = done ? 'Marked pending.' : 'Marked complete.';
            await fetchAssignmentsData();
          }
        } catch (ex) { state.error = fmtErr(ex); }
        draw('assignments');
      };
    });

    document.querySelectorAll('[data-dl-url]').forEach(btn => {
      btn.onclick = async () => {
        state.error = '';
        try {
          await Api.download(btn.dataset.dlUrl, btn.dataset.dlName);
        } catch (ex) {
          state.error = fmtErr(ex);
          draw('assignments');
        }
      };
    });

    document.querySelectorAll('[data-toggle-comments]').forEach(btn => {
      btn.onclick = async () => {
        const id = btn.dataset.toggleComments;
        if (String(state.openCommentsId) === id) {
          state.openCommentsId = null;
          draw('assignments');
          return;
        }
        state.openCommentsId = id;
        draw('assignments');
        await fetchComments(id);
        if (currentPage() === 'assignments' && String(state.openCommentsId) === id) draw('assignments');
      };
    });

    document.querySelectorAll('[data-comment-form]').forEach(form => {
      form.onsubmit = async e => {
        e.preventDefault();
        state.error = '';
        const id = form.dataset.commentForm;
        const fd = new FormData(form);
        const text = String(fd.get('text') || '').trim();
        if (!text) return;
        try {
          const res = await Api.post(`/assignments/${id}/comments`, {
            text,
            visibility: fd.get('visibility') || 'PUBLIC'
          });
          if (res && res.queued) state.statusMsg = 'Comment queued offline.';
          else await fetchComments(id);
        } catch (ex) { state.error = fmtErr(ex); }
        draw('assignments');
      };
    });

    document.querySelectorAll('[data-del-comment]').forEach(btn => {
      btn.onclick = async () => {
        state.error = '';
        const asgId = btn.dataset.asgId;
        try {
          await Api.del(`/comments/${btn.dataset.delComment}`);
          await fetchComments(asgId);
        } catch (ex) { state.error = fmtErr(ex); }
        draw('assignments');
      };
    });
  }

  function bindForms(on) {
    document.querySelectorAll('[data-form-status]').forEach(btn => {
      btn.onclick = async () => {
        state.formStatus = btn.dataset.formStatus;
        state.error = '';
        await fetchFormsData();
        draw('forms');
      };
    });

    on('#cancelFormEdit', () => {
      state.editFormId = null;
      state.error = '';
      draw('forms');
    });

    const formEl = $('#classFormForm');
    if (formEl) {
      formEl.onsubmit = async e => {
        e.preventDefault();
        state.error = ''; state.statusMsg = '';
        const fd = new FormData(formEl);
        const body = {
          title: String(fd.get('title') || '').trim(),
          description: String(fd.get('description') || '').trim() || null,
          url: String(fd.get('url') || '').trim(),
          deadline: toIsoInstant(fd.get('deadline'))
        };
        try {
          const res = state.editFormId
            ? await Api.put(`/forms/${state.editFormId}`, body)
            : await Api.post('/forms', body);
          if (res && res.queued) state.statusMsg = 'Form saved offline.';
          else {
            state.statusMsg = state.editFormId ? 'Form updated.' : 'Form created.';
            state.editFormId = null;
            await fetchFormsData();
          }
        } catch (ex) { state.error = fmtErr(ex); }
        draw('forms');
      };
    }

    document.querySelectorAll('[data-submit-form]').forEach(btn => {
      btn.onclick = async () => {
        state.error = ''; state.statusMsg = '';
        const id = btn.dataset.submitForm;
        const submitted = btn.dataset.submitted === '1';
        try {
          const res = submitted
            ? await Api.del(`/forms/${id}/submit`)
            : await Api.post(`/forms/${id}/submit`);
          if (res && res.queued) state.statusMsg = 'Form status queued offline.';
          else {
            state.statusMsg = submitted ? 'Marked pending.' : 'Marked submitted.';
            await fetchFormsData();
          }
        } catch (ex) { state.error = fmtErr(ex); }
        draw('forms');
      };
    });

    document.querySelectorAll('[data-edit-form]').forEach(btn => {
      btn.onclick = () => {
        state.editFormId = btn.dataset.editForm;
        state.error = ''; state.statusMsg = '';
        draw('forms');
      };
    });

    document.querySelectorAll('[data-del-form]').forEach(btn => {
      btn.onclick = async () => {
        state.error = ''; state.statusMsg = '';
        const id = btn.dataset.delForm;
        try {
          const res = await Api.del(`/forms/${id}`);
          if (res && res.queued) state.statusMsg = 'Deletion queued offline.';
          else {
            if (String(state.editFormId) === id) state.editFormId = null;
            state.statusMsg = 'Form deleted.';
            await fetchFormsData();
          }
        } catch (ex) { state.error = fmtErr(ex); }
        draw('forms');
      };
    });
  }

  function bind(v) {
    if (v === 'classrooms') {
      const roomAction = async action => {
        const account = Api.user()?.id;
        state.error = '';
        const errBox = $('#roomInlineErr');
        if (errBox) { errBox.textContent = ''; errBox.hidden = true; }
        try { await action(); }
        catch (ex) {
          state.error = fmtErr(ex);
          if (errBox) { errBox.textContent = state.error; errBox.hidden = false; }
          showToast('Classroom update failed', state.error);
          return;
        }
        if (Api.isLoggedIn() && Api.user()?.id === account && currentPage() === v) draw(v);
        else { state.workspace = null; state.invitation = null; }
      };
      const post = (path, body) => Api.post(path, body, { queueable: false });
      if (state.workspace) {
        const path = '/classrooms/' + state.workspace.room.id;
        const workspace = state.workspace;
        document.querySelectorAll('[data-room-tab]').forEach(btn => {
          btn.onclick = () => {
            workspace.activeTab = btn.dataset.roomTab;
            state.error = '';
            state.statusMsg = '';
            draw(v);
          };
        });
        if (!window.__notionMsGlobalBound) {
          window.__notionMsGlobalBound = true;
          document.addEventListener('click', e => {
            document.querySelectorAll('.notion-ms.open').forEach(ms => {
              if (!ms.contains(e.target)) {
                ms.classList.remove('open');
                const m = ms.querySelector('.notion-ms-menu');
                if (m) m.hidden = true;
              }
            });
          });
        }
        document.querySelectorAll('.notion-ms').forEach(picker => {
          const checkboxes = [...picker.querySelectorAll('input[type="checkbox"][name]')];
          const control = picker.querySelector('.notion-ms-control');
          const pillsBox = picker.querySelector('.notion-ms-pills');
          const searchInput = picker.querySelector('.notion-ms-input');
          const menu = picker.querySelector('.notion-ms-menu');
          const noMatchHint = picker.querySelector('.notion-ms-nomatch');
          const optButtons = [...picker.querySelectorAll('.notion-ms-opt')];
          const isSectionPicker = picker.dataset.msName === 'sectionIds';
          let activeIdx = -1;

          const visibleOptions = () => optButtons.filter(btn => !btn.hidden);
          const highlightActive = () => {
            const visible = visibleOptions();
            if (activeIdx >= visible.length) activeIdx = visible.length - 1;
            optButtons.forEach(btn => btn.classList.remove('active'));
            if (activeIdx >= 0 && visible[activeIdx]) {
              visible[activeIdx].classList.add('active');
              visible[activeIdx].scrollIntoView({ block: 'nearest' });
            }
          };

          const filterOptions = () => {
            const q = searchInput.value.toLowerCase().trim();
            let shown = 0;
            optButtons.forEach(btn => {
              const hay = btn.dataset.msSearch || btn.textContent.toLowerCase();
              const hide = Boolean(q && !hay.includes(q));
              btn.hidden = hide;
              if (!hide) shown++;
            });
            if (noMatchHint) noMatchHint.hidden = !(q && shown === 0);
            activeIdx = shown > 0 ? 0 : -1;
            highlightActive();
          };

          const setOpen = open => {
            if (open) {
              document.querySelectorAll('.notion-ms.open').forEach(other => {
                if (other !== picker) {
                  other.classList.remove('open');
                  const om = other.querySelector('.notion-ms-menu');
                  if (om) om.hidden = true;
                }
              });
              filterOptions();
            } else {
              activeIdx = -1;
              highlightActive();
            }
            picker.classList.toggle('open', open);
            menu.hidden = !open;
          };

          const sync = () => {
            pillsBox.replaceChildren();
            const checked = checkboxes.filter(cb => cb.checked);
            if (!checked.length && isSectionPicker) {
              const allTag = document.createElement('span');
              allTag.className = 'notion-ms-empty';
              allTag.textContent = 'All sections';
              pillsBox.append(allTag);
            }
            checked.forEach(cb => {
              const pill = document.createElement('span');
              pill.className = `notion-pill ${cb.dataset.color || 'c0'}`;
              pill.append(document.createTextNode(cb.dataset.label || cb.value));
              const rm = document.createElement('button');
              rm.type = 'button';
              rm.setAttribute('aria-label', `Remove ${cb.dataset.label || cb.value}`);
              rm.textContent = '×';
              rm.onclick = e => { e.stopPropagation(); cb.checked = false; sync(); };
              pill.append(rm);
              pillsBox.append(pill);
            });
            optButtons.forEach(btn => {
              const cb = checkboxes.find(c => c.value === btn.dataset.msVal);
              const sel = Boolean(cb && cb.checked);
              btn.classList.toggle('sel', sel);
              btn.setAttribute('aria-selected', sel ? 'true' : 'false');
              const chkEl = btn.querySelector('.notion-ms-check');
              if (chkEl) chkEl.textContent = sel ? '✓' : '';
            });
          };

          control.onclick = () => { setOpen(true); searchInput.focus(); };
          searchInput.onfocus = () => setOpen(true);
          searchInput.oninput = () => { setOpen(true); filterOptions(); };
          searchInput.onkeydown = e => {
            if (e.key === 'Escape') { setOpen(false); return; }
            if (e.key === 'ArrowDown') {
              e.preventDefault();
              if (menu.hidden) setOpen(true);
              const visible = visibleOptions();
              if (visible.length) { activeIdx = (activeIdx + 1) % visible.length; highlightActive(); }
              return;
            }
            if (e.key === 'ArrowUp') {
              e.preventDefault();
              if (menu.hidden) setOpen(true);
              const visible = visibleOptions();
              if (visible.length) { activeIdx = (activeIdx - 1 + visible.length) % visible.length; highlightActive(); }
              return;
            }
            if (e.key === 'Backspace' && !searchInput.value) {
              const checked = checkboxes.filter(cb => cb.checked);
              if (checked.length) { checked[checked.length - 1].checked = false; sync(); }
              return;
            }
            if (e.key === 'Enter') {
              e.preventDefault();
              const visible = visibleOptions();
              const target = (activeIdx >= 0 && visible[activeIdx]) ? visible[activeIdx] : visible[0];
              if (target) target.click();
            }
          };
          optButtons.forEach(btn => {
            btn.onclick = e => {
              e.stopPropagation();
              const cb = checkboxes.find(c => c.value === btn.dataset.msVal);
              if (cb) { cb.checked = !cb.checked; sync(); }
              if (searchInput.value) { searchInput.value = ''; filterOptions(); }
              searchInput.focus();
            };
          });
          const parentForm = picker.closest('form');
          if (parentForm) {
            parentForm.addEventListener('reset', () => setTimeout(() => {
              searchInput.value = '';
              filterOptions();
              sync();
            }, 0));
          }
          sync();
        });
        const refreshNotices = async query => {
          const result = await Api.get(path + '/notices?q=' + encodeURIComponent(query));
          workspace.notices = result.content;
          workspace.query = query;
        };
        const refreshE12 = async () => {
          const qp = new URLSearchParams();
          if (workspace.feedSectionId) qp.set('sectionId', String(workspace.feedSectionId));
          if (workspace.feedNoSubject) qp.set('noSubject', 'true');
          else if (workspace.feedSubjectId) qp.set('subjectId', String(workspace.feedSubjectId));
          if (workspace.feedQuery) qp.set('q', workspace.feedQuery);
          const qs = qp.toString();
          const reqs = [
            Api.get(path + '/feed' + (qs ? '?' + qs : '')),
            Api.get(path + '/polls' + (qs ? '?' + qs : ''))
          ];
          if (['CR', 'TEACHER'].includes(workspace.room.role)) {
            reqs.push(Api.get(path + '/teaching'));
          }
          const [feedRes, pollRes, teachRes] = await Promise.all(reqs);
          workspace.feed = feedRes;
          workspace.polls = pollRes;
          if (teachRes) workspace.teaching = teachRes;
        };
        const refreshSectionRoutine = async () => {
          const qp = new URLSearchParams();
          if (workspace.routineSectionId) qp.set('sectionId', String(workspace.routineSectionId));
          if (workspace.routineWeekOf) qp.set('weekOf', workspace.routineWeekOf);
          const qs = qp.toString();
          const requestedSection = workspace.routineSectionId;
          const week = workspace.routineWeekOf;
          const [rRes, mRes] = await Promise.all([
            Api.get(path + '/routine' + (qs ? '?' + qs : '')),
            Api.get(path + '/routine/meta')
          ]);
          if (workspace.routineSectionId !== requestedSection || workspace.routineWeekOf !== week) return;
          workspace.routine = rRes;
          workspace.routineMeta = mRes;
          if (!workspace.routineSectionId && rRes) workspace.routineSectionId = rRes.sectionId;
        };
        const refreshNotifications = async () => {
          workspace.notifications = await Api.get(path + '/notifications');
        };
        if ($('#searchRoomNotices')) $('#searchRoomNotices').onsubmit = e => {
          e.preventDefault(); roomAction(() => refreshNotices(new FormData(e.target).get('q')));
        };
        if ($('#publishRoomNotice')) $('#publishRoomNotice').onsubmit = e => {
          e.preventDefault();
          const form = e.target;
          const fd = new FormData(form);
          const body = {
            title: String(fd.get('title') || '').trim(),
            body: String(fd.get('body') || '').trim(),
            pinned: Boolean(fd.get('pinned')),
            sectionIds: fd.getAll('sectionIds').map(Number),
            subjectIds: fd.getAll('subjectIds').map(Number)
          };
          roomAction(async () => {
            await post(path + '/notices', body);
            form.reset();
            showToast('Notice published', '');
            await Promise.all([refreshNotices(''), refreshE12()]);
          });
        };
        document.querySelectorAll('[data-room-arch-notice]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await post(`${path}/notices/${btn.dataset.roomArchNotice}/archive`);
            await Promise.all([refreshNotices(workspace.query || ''), refreshE12()]);
          });
        });
        document.querySelectorAll('[data-room-del-notice]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await Api.del(`${path}/notices/${btn.dataset.roomDelNotice}`, { queueable: false });
            await Promise.all([refreshNotices(workspace.query || ''), refreshE12()]);
          });
        });
        const update = async (suffix, body) => {
          await post(path + suffix, body);
          Object.assign(workspace, await Api.get(path));
          await refreshSectionRoutine();
          state.error = '';
        };
        $('#switchRoom').onclick = () => {
          if (window.ChatSocket) window.ChatSocket.closeRoom();
          state.workspace = null; state.invitation = null; loadPage(v);
        };
        if ($('#leaveCurrentRoom')) $('#leaveCurrentRoom').onclick = () => openLeaveDialog({
          roomId: workspace.room.id,
          roomName: workspace.room.name,
          role: workspace.room.role,
          teacherCreator: Boolean(workspace.room.teacherCreator),
          pending: false
        });
        if ($('#selectSection')) $('#selectSection').onsubmit = e => {
          e.preventDefault();
          workspace.routineSectionId = Number(e.target.section.value) || null;
          roomAction(() => update('/sections/' + e.target.section.value + '/select'));
        };
        if ($('#addSection')) $('#addSection').onsubmit = e => {
          e.preventDefault(); roomAction(() => update('/sections', Object.fromEntries(new FormData(e.target))));
        };
        if ($('#issueInvite')) {
          $('#issueInvite').onclick = () => roomAction(async () => {
            const invite = await post(path + '/teacher-invite');
            const url = new URL(location.href);
            url.searchParams.set('teacherInvite', invite.token);
            url.hash = 'classrooms';
            state.invitation = url.href;
          });
          $('#revokeInvite').onclick = () => roomAction(async () => { await update('/teacher-invite/revoke'); state.invitation = null; });
          $('#rotateKey').onclick = () => roomAction(() => update('/student-key/rotate'));
        }
        if ($('#roomFeedFilterForm')) $('#roomFeedFilterForm').onsubmit = e => {
          e.preventDefault();
          workspace.feedSectionId = $('#roomFeedSection').value ? Number($('#roomFeedSection').value) : null;
          const subjVal = $('#roomFeedSubject').value;
          workspace.feedNoSubject = subjVal === '__NONE__';
          workspace.feedSubjectId = subjVal && subjVal !== '__NONE__' ? Number(subjVal) : null;
          workspace.feedQuery = ($('#roomFeedQuery').value || '').trim();
          roomAction(refreshE12);
        };
        document.querySelectorAll('[data-room-asg-filter]').forEach(btn => {
          btn.onclick = () => { workspace.asgCompletionFilter = btn.dataset.roomAsgFilter; draw(v); };
        });
        if ($('#roomAsgSort')) $('#roomAsgSort').onchange = e => {
          workspace.asgSort = e.target.value;
          draw(v);
        };
        document.querySelectorAll('[data-room-form-filter]').forEach(btn => {
          btn.onclick = () => { workspace.formCompletionFilter = btn.dataset.roomFormFilter; draw(v); };
        });
        if ($('#roomFormSort')) $('#roomFormSort').onchange = e => {
          workspace.formSort = e.target.value;
          draw(v);
        };
        if ($('#roomAsgForm')) $('#roomAsgForm').onsubmit = e => {
          e.preventDefault();
          const form = e.target;
          const fd = new FormData(form);
          const publishNow = Boolean(fd.get('publishNow'));
          const fileInput = form.querySelector('input[type="file"]');
          roomAction(async () => {
            let attachmentId = null;
            if (fileInput && fileInput.files && fileInput.files[0]) {
              if (!workspace.pendingUploadKey) {
                workspace.pendingUploadKey = (typeof crypto !== 'undefined' && crypto.randomUUID)
                  ? crypto.randomUUID()
                  : String(Date.now());
              }
              const up = new FormData();
              up.append('file', fileInput.files[0]);
              const uploaded = await Api.upload(path + '/files', up, { headers: { 'Idempotency-Key': workspace.pendingUploadKey } });
              attachmentId = uploaded.id;
            }
            const body = {
              title: String(fd.get('title') || '').trim(),
              description: String(fd.get('description') || '').trim() || null,
              link: String(fd.get('link') || '').trim() || null,
              dueAt: toIsoInstant(fd.get('dueAt')),
              attachmentId,
              sectionIds: fd.getAll('sectionIds').map(Number),
              subjectIds: fd.getAll('subjectIds').map(Number)
            };
            const created = await post(path + '/assignments', body);
            if (publishNow && created && created.id) {
              await post(path + '/assignments/' + created.id + '/publish');
            }
            workspace.pendingUploadKey = null;
            workspace.files = await Api.get(path + '/files');
            form.reset();
            showToast(publishNow ? 'Assignment published' : 'Draft assignment saved', '');
            await refreshE12();
          });
        };
        if ($('#roomFormCreateForm')) $('#roomFormCreateForm').onsubmit = e => {
          e.preventDefault();
          const form = e.target;
          const fd = new FormData(form);
          roomAction(async () => {
            await post(path + '/forms', {
              title: String(fd.get('title') || '').trim(),
              url: String(fd.get('url') || '').trim(),
              description: String(fd.get('description') || '').trim() || null,
              deadline: toIsoInstant(fd.get('deadline')),
              sectionIds: fd.getAll('sectionIds').map(Number),
              subjectIds: fd.getAll('subjectIds').map(Number)
            });
            form.reset();
            showToast('Form published', '');
            await refreshE12();
          });
        };
        if ($('#roomPollForm')) $('#roomPollForm').onsubmit = e => {
          e.preventDefault();
          const form = e.target;
          const fd = new FormData(form);
          const options = String(fd.get('optionsText') || '').split(/\r?\n/).map(s => s.trim()).filter(Boolean);
          roomAction(async () => {
            await post(path + '/polls', {
              question: String(fd.get('question') || '').trim(),
              options,
              identityMode: fd.get('identityMode'),
              resultVisibility: fd.get('resultVisibility'),
              sectionIds: fd.getAll('sectionIds').map(Number),
              subjectIds: fd.getAll('subjectIds').map(Number)
            });
            form.reset();
            showToast('Poll published', '');
            await refreshE12();
          });
        };
        document.querySelectorAll('[data-room-asg-done]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            const id = btn.dataset.roomAsgDone;
            if (btn.dataset.done === '1') await Api.del(`${path}/assignments/${id}/complete`, { queueable: false });
            else await post(`${path}/assignments/${id}/complete`);
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-form-done]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            const id = btn.dataset.roomFormDone;
            if (btn.dataset.done === '1') await Api.del(`${path}/forms/${id}/submit`, { queueable: false });
            else await post(`${path}/forms/${id}/submit`);
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-pub-asg]').forEach(btn => {
          btn.onclick = () => roomAction(async () => { await post(`${path}/assignments/${btn.dataset.roomPubAsg}/publish`); await refreshE12(); });
        });
        document.querySelectorAll('[data-room-close-asg]').forEach(btn => {
          btn.onclick = () => roomAction(async () => { await post(`${path}/assignments/${btn.dataset.roomCloseAsg}/close`); await refreshE12(); });
        });
        document.querySelectorAll('[data-room-arch-asg]').forEach(btn => {
          btn.onclick = () => roomAction(async () => { await post(`${path}/assignments/${btn.dataset.roomArchAsg}/archive`); await refreshE12(); });
        });
        document.querySelectorAll('[data-room-del-asg]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await Api.del(`${path}/assignments/${btn.dataset.roomDelAsg}`, { queueable: false });
            showToast('Assignment deleted', '');
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-detach-asg]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            workspace.detachNotice = await post(`${path}/assignments/${btn.dataset.roomDetachAsg}/attachment/detach`);
            workspace.files = await Api.get(path + '/files');
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-reattach-asg]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await post(`${path}/assignments/${btn.dataset.roomReattachAsg}/attachment/reattach/${btn.dataset.attId}`);
            workspace.detachNotice = null;
            workspace.files = await Api.get(path + '/files');
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-arch-form]').forEach(btn => {
          btn.onclick = () => roomAction(async () => { await post(`${path}/forms/${btn.dataset.roomArchForm}/archive`); await refreshE12(); });
        });
        document.querySelectorAll('[data-room-del-form]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await Api.del(`${path}/forms/${btn.dataset.roomDelForm}`, { queueable: false });
            showToast('Form deleted', '');
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-subs]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            const subs = await Api.get(`${path}/assignments/${btn.dataset.roomSubs}/submissions`);
            alert(subs.length ? subs.map(s => `${s.student.name} (${s.completedAt})`).join('\n') : 'No submissions yet.');
          });
        });
        document.querySelectorAll('[data-room-vote]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await post(`${path}/polls/${btn.dataset.roomVote}/vote`, { optionId: Number(btn.dataset.opt) });
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-close-poll]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await post(`${path}/polls/${btn.dataset.roomClosePoll}/close`);
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-room-arch-poll]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await post(`${path}/polls/${btn.dataset.roomArchPoll}/archive`);
            await refreshE12();
          });
        });
        document.querySelectorAll('[data-dl-url]').forEach(btn => {
          btn.onclick = () => roomAction(() => Api.download(btn.dataset.dlUrl, btn.dataset.dlName));
        });
        const loadDiscussion = async (asgId, q) => {
          workspace.discussions = workspace.discussions || {};
          workspace.discussionRecipients = workspace.discussionRecipients || {};
          const qp = q ? `?q=${encodeURIComponent(q)}` : '';
          const [thread, recips] = await Promise.all([
            Api.get(`${path}/assignments/${asgId}/comments${qp}`),
            Api.get(`${path}/assignments/${asgId}/discussion/recipients`)
          ]);
          workspace.discussions[asgId] = thread;
          workspace.discussionRecipients[asgId] = recips;
        };
        const refreshPreview = asgId => {
          const preview = document.querySelector(`[data-room-audience-preview="${asgId}"]`);
          const form = document.querySelector(`[data-room-disc-form="${asgId}"]`);
          if (!preview || !form) return;
          const visInput = form.querySelector('[name="visibility"]');
          if (!visInput || visInput.value === 'PUBLIC') {
            preview.textContent = 'Who can read this: Everyone in this classroom';
            return;
          }
          const names = [...form.querySelectorAll('[name="recipientIds"]:checked')].map(el => el.dataset.recipName);
          const myName = Api.user()?.name || 'You';
          preview.textContent = names.length
            ? `Who can read this: ${[myName, ...names].join(', ')}`
            : 'Who can read this: Select at least one member below (plus you)';
        };
        document.querySelectorAll('[data-room-toggle-disc]').forEach(btn => {
          btn.onclick = () => {
            const asgId = btn.dataset.roomToggleDisc;
            if (String(workspace.openDiscussionId) === String(asgId)) {
              workspace.openDiscussionId = null;
              workspace.replyTarget = null;
              draw(v);
              return;
            }
            workspace.openDiscussionId = asgId;
            workspace.replyTarget = null;
            const q = (workspace.discSearch && workspace.discSearch[asgId]) || '';
            roomAction(() => loadDiscussion(asgId, q));
          };
        });
        document.querySelectorAll('[data-room-disc-search-form]').forEach(form => {
          form.onsubmit = e => {
            e.preventDefault();
            const asgId = form.dataset.roomDiscSearchForm;
            const q = String(new FormData(form).get('q') || '').trim();
            workspace.discSearch = workspace.discSearch || {};
            workspace.discSearch[asgId] = q;
            roomAction(() => loadDiscussion(asgId, q));
          };
        });
        document.querySelectorAll('[data-room-reply-asg]').forEach(btn => {
          btn.onclick = () => {
            const asgId = btn.dataset.roomReplyAsg;
            const parentId = btn.dataset.roomReplyParent;
            const thread = workspace.discussions && workspace.discussions[asgId];
            const node = thread ? findDiscussionNode(thread.comments, parentId) : null;
            if (!node) return;
            workspace.replyTarget = {
              assignmentId: asgId,
              parentId: node.id,
              authorName: node.author ? node.author.name : 'Member',
              visibility: node.visibility,
              recipientIds: (node.recipients || []).map(r => r.id)
            };
            draw(v);
          };
        });
        document.querySelectorAll('[data-room-cancel-reply]').forEach(btn => {
          btn.onclick = () => { workspace.replyTarget = null; draw(v); };
        });
        document.querySelectorAll('[data-room-disc-vis]').forEach(sel => {
          sel.onchange = () => {
            workspace.discVis = workspace.discVis || {};
            workspace.discVis[sel.dataset.roomDiscVis] = sel.value;
            draw(v);
          };
        });
        document.querySelectorAll('[data-room-recip-chk]').forEach(chk => {
          chk.onchange = () => refreshPreview(chk.dataset.roomRecipChk);
        });
        document.querySelectorAll('[data-room-priv-teacher]').forEach(btn => {
          btn.onclick = () => {
            const asgId = btn.dataset.roomPrivTeacher;
            const form = document.querySelector(`[data-room-disc-form="${asgId}"]`);
            if (!form) return;
            form.querySelectorAll('[name="recipientIds"]').forEach(el => {
              el.checked = String(el.value) === String(btn.dataset.teacherId);
            });
            refreshPreview(asgId);
          };
        });
        document.querySelectorAll('[data-room-disc-form]').forEach(form => {
          form.onsubmit = e => {
            e.preventDefault();
            const asgId = form.dataset.roomDiscForm;
            const fd = new FormData(form);
            const visibility = fd.get('visibility') || 'PUBLIC';
            const recipientIds = visibility === 'PUBLIC' ? [] : fd.getAll('recipientIds').map(Number);
            const parentId = workspace.replyTarget && String(workspace.replyTarget.assignmentId) === String(asgId)
              ? Number(workspace.replyTarget.parentId)
              : null;
            const q = (workspace.discSearch && workspace.discSearch[asgId]) || '';
            roomAction(async () => {
              await post(`${path}/assignments/${asgId}/comments`, {
                parentId,
                text: String(fd.get('text') || '').trim(),
                visibility,
                recipientIds
              });
              workspace.replyTarget = null;
              await Promise.all([loadDiscussion(asgId, q), refreshE12()]);
            });
          };
        });
        document.querySelectorAll('[data-room-del-comment]').forEach(btn => {
          btn.onclick = () => {
            const asgId = btn.dataset.roomDelAsg;
            const q = (workspace.discSearch && workspace.discSearch[asgId]) || '';
            roomAction(async () => {
              await Api.del(`${path}/comments/${btn.dataset.roomDelComment}`, { queueable: false });
              await Promise.all([loadDiscussion(asgId, q), refreshE12()]);
            });
          };
        });
        document.querySelectorAll('[data-routine-section]').forEach(btn => btn.onclick = () => {
          workspace.routineSectionId = Number(btn.dataset.routineSection);
          workspace.editSlotId = null;
          workspace.exceptionSlotId = null;
          workspace.copyPreview = null;
          workspace.routineMsg = '';
          roomAction(refreshSectionRoutine);
        });
        if ($('#roomRoutineWeek')) $('#roomRoutineWeek').onchange = e => {
          workspace.routineWeekOf = e.target.value || null;
          roomAction(refreshSectionRoutine);
        };
        if ($('#roomRoutineTemplate')) $('#roomRoutineTemplate').onclick = () => {
          if (!workspace.routineWeekOf) return;
          workspace.routineWeekOf = null;
          roomAction(refreshSectionRoutine);
        };
        if ($('#roomSubjectForm')) $('#roomSubjectForm').onsubmit = e => {
          e.preventDefault();
          const fd = Object.fromEntries(new FormData(e.target));
          roomAction(async () => {
            await post(path + '/routine/subjects', { code: fd.code.trim(), title: fd.title.trim(), teacherIds: [] });
            workspace.routineMsg = 'Subject added.';
            await refreshSectionRoutine();
          });
        };
        if ($('#roomSlotForm')) $('#roomSlotForm').onsubmit = e => {
          e.preventDefault();
          const fd = Object.fromEntries(new FormData(e.target));
          const body = {
            sectionId: Number(workspace.routineSectionId || workspace.routine?.sectionId),
            day: fd.day,
            startTime: fd.startTime,
            endTime: fd.endTime,
            room: fd.room.trim(),
            subjectId: Number(fd.subjectId),
            teacherId: fd.teacherId ? Number(fd.teacherId) : null
          };
          roomAction(async () => {
            if (workspace.editSlotId) {
              await Api.put(path + '/routine/slots/' + workspace.editSlotId, body, { queueable: false });
              workspace.routineMsg = 'Slot updated.';
              workspace.editSlotId = null;
            } else {
              await post(path + '/routine/slots', body);
              workspace.routineMsg = 'Slot added.';
            }
            workspace.copyPreview = null;
            await refreshSectionRoutine();
          });
        };
        if ($('#cancelSecSlotEdit')) $('#cancelSecSlotEdit').onclick = () => { workspace.editSlotId = null; draw(v); };
        document.querySelectorAll('[data-sec-edit-slot]').forEach(btn => {
          btn.onclick = () => { workspace.editSlotId = btn.dataset.secEditSlot; workspace.exceptionSlotId = null; draw(v); };
        });
        document.querySelectorAll('[data-sec-exc-slot]').forEach(btn => {
          btn.onclick = () => { workspace.exceptionSlotId = btn.dataset.secExcSlot; workspace.editSlotId = null; draw(v); };
        });
        document.querySelectorAll('[data-sec-del-slot]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await Api.del(path + '/routine/slots/' + btn.dataset.secDelSlot, { queueable: false });
            workspace.routineMsg = 'Slot deleted.';
            await refreshSectionRoutine();
          });
        });
        document.querySelectorAll('[data-sec-del-exc]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            await Api.del(path + '/routine/exceptions/' + btn.dataset.secDelExc, { queueable: false });
            workspace.routineMsg = 'Dated exception removed.';
            await refreshSectionRoutine();
          });
        });
        if ($('#cancelSecExc')) $('#cancelSecExc').onclick = () => { workspace.exceptionSlotId = null; draw(v); };
        if ($('#roomExceptionForm')) $('#roomExceptionForm').onsubmit = e => {
          e.preventDefault();
          const fd = Object.fromEntries(new FormData(e.target));
          const body = {
            date: fd.date,
            type: fd.type,
            startTime: fd.startTime || null,
            endTime: fd.endTime || null,
            room: fd.room ? fd.room.trim() : null,
            teacherId: fd.teacherId ? Number(fd.teacherId) : null,
            note: fd.note ? fd.note.trim() : null
          };
          roomAction(async () => {
            await post(path + '/routine/slots/' + workspace.exceptionSlotId + '/exceptions', body);
            workspace.routineMsg = 'Dated exception saved.';
            workspace.exceptionSlotId = null;
            await refreshSectionRoutine();
          });
        };
        const buildCopyBody = () => {
          const form = $('#roomCopyForm');
          const fd = new FormData(form);
          const slotIds = fd.getAll('slotIds').map(Number);
          return {
            sourceSectionId: Number(fd.get('sourceSectionId')),
            targetSectionId: Number(fd.get('targetSectionId')),
            scope: fd.get('scope'),
            day: fd.get('day') || null,
            slotIds,
            replaceConflicting: Boolean($('#confirmReplaceChk')?.checked)
          };
        };
        if ($('#previewCopyBtn')) $('#previewCopyBtn').onclick = () => {
          const body = buildCopyBody();
          workspace.copySourceId = body.sourceSectionId;
          workspace.copyTargetId = body.targetSectionId;
          roomAction(async () => {
            workspace.copyPreview = await post(path + '/routine/copy/preview', body);
            state.error = '';
          });
        };
        if ($('#roomCopyForm')) $('#roomCopyForm').onsubmit = e => {
          e.preventDefault();
          const body = buildCopyBody();
          workspace.copySourceId = body.sourceSectionId;
          workspace.copyTargetId = body.targetSectionId;
          roomAction(async () => {
            const updated = await post(path + '/routine/copy', body);
            workspace.routineSectionId = body.targetSectionId;
            workspace.routine = updated;
            workspace.copyPreview = null;
            workspace.routineMsg = 'Routine copied.';
            state.error = '';
          });
        };
        if ($('#roomRoutineHistory')) $('#roomRoutineHistory').onclick = async () => {
          try {
            const changes = await Api.get(path + '/routine/history');
            const panel = document.createElement('dialog');
            const groups = new Map();
            for (const c of changes) {
              if (!groups.has(c.operationId)) groups.set(c.operationId, []);
              groups.get(c.operationId).push(c);
            }
            panel.innerHTML = '<h2>Section routine history</h2>' + ([...groups.values()].map(group => {
              const c = group[0];
              return `<article>${group.map(row => `<p>${esc(row.summary || ('Slot #' + row.slotId))}</p>`).join('')}
                ${c.state === 'SUPERSEDED' ? 'Superseded' : `<button class="btn sm" type="button" data-sec-chg="${c.id}">${c.state === 'UNDONE' ? 'Redo' : 'Undo'}</button>`}</article>`;
            }).join('') || '<p>No changes yet.</p>') + '<form method="dialog"><button class="btn sm ghost">Close</button></form>';
            document.body.append(panel);
            panel.onclose = () => panel.remove();
            panel.querySelectorAll('[data-sec-chg]').forEach(btn => {
              btn.onclick = async () => {
                btn.disabled = true;
                const c = changes.find(item => String(item.id) === btn.dataset.secChg);
                const qp = workspace.routineSectionId ? `?sectionId=${workspace.routineSectionId}` : '';
                try {
                  workspace.routine = await post(`${path}/routine/history/${c.id}/${c.state === 'UNDONE' ? 'redo' : 'undo'}${qp}`, { revision: c.revision });
                  workspace.routineMsg = c.state === 'UNDONE' ? 'Change redone.' : 'Change undone.';
                } catch (ex) { state.error = fmtErr(ex); }
                panel.close();
                draw(v);
              };
            });
            panel.showModal();
          } catch (ex) {
            state.error = fmtErr(ex);
            draw(v);
          }
        };
        if ($('#refreshRoomNotifications')) $('#refreshRoomNotifications').onclick = () => roomAction(refreshNotifications);
        if ($('#roomChatForm')) $('#roomChatForm').onsubmit = e => {
          e.preventDefault();
          const input = $('#roomChatInput');
          const content = (input?.value || '').trim();
          if (!content) return;
          const clientMessageId = (typeof crypto !== 'undefined' && crypto.randomUUID)
            ? crypto.randomUUID()
            : `${Date.now()}-${Math.random()}`;
          if (input) input.value = '';
          const sentLive = window.ChatSocket && window.ChatSocket.sendToRoom(workspace.room.id, content, clientMessageId);
          if (!sentLive) {
            roomAction(async () => {
              const saved = await post(`${path}/chat/messages`, { content, clientMessageId });
              workspace.chatMessages = workspace.chatMessages || [];
              if (!workspace.chatMessages.some(m => String(m.id) === String(saved.id))) {
                workspace.chatMessages.push(saved);
              }
            });
          }
        };
        if ($('#roomChatMsgs')) $('#roomChatMsgs').onclick = event => {
          const btn = event.target.closest('[data-room-chat-del]');
          if (btn) roomAction(async () => {
            await Api.del(`${path}/chat/messages/${btn.dataset.roomChatDel}`, { queueable: false });
            workspace.chatMessages = workspace.chatMessages.filter(m => String(m.id) !== btn.dataset.roomChatDel);
          });
        };
        const refreshDrive = async () => {
          const isStaff = ['CR', 'TEACHER'].includes(workspace.room.role);
          const [dRes, fRes] = await Promise.all([
            isStaff ? Api.get(path + '/storage/google-drive').catch(() => null) : Promise.resolve(null),
            Api.get(path + '/files')
          ]);
          workspace.driveStatus = dRes;
          workspace.files = fRes || [];
        };
        document.querySelectorAll('[data-drive-auth]').forEach(btn => {
          btn.onclick = () => roomAction(async () => {
            workspace.driveError = '';
            try {
              const flow = await post(path + '/storage/google-drive/authorize', { mode: btn.dataset.driveAuth });
              const pendingJson = JSON.stringify({ roomId: workspace.room.id, state: flow.state });
              sessionStorage.setItem('classsync.drive.pending', pendingJson);
              try { localStorage.setItem('classsync.drive.pending', pendingJson); } catch { /* ignore */ }
              location.assign(flow.authorizationUrl);
            } catch (ex) {
              workspace.driveError = fmtErr(ex);
              throw ex;
            }
          });
        });
        if ($('#driveLoadFolders')) $('#driveLoadFolders').onclick = () => roomAction(async () => {
          workspace.driveFolders = await Api.get(path + '/storage/google-drive/folders');
        });
        if ($('#driveSelectFolderForm')) $('#driveSelectFolderForm').onsubmit = e => {
          e.preventDefault();
          const fd = Object.fromEntries(new FormData(e.target));
          roomAction(async () => {
            workspace.driveStatus = await Api.put(path + '/storage/google-drive/folder', { folderId: fd.folderId }, { queueable: false });
          });
        };
        if ($('#driveCreateFolderForm')) $('#driveCreateFolderForm').onsubmit = e => {
          e.preventDefault();
          const fd = Object.fromEntries(new FormData(e.target));
          roomAction(async () => {
            workspace.driveStatus = await post(path + '/storage/google-drive/folders', { name: fd.name });
            workspace.driveFolders = await Api.get(path + '/storage/google-drive/folders');
          });
        };
        if ($('#driveDisconnectBtn')) $('#driveDisconnectBtn').onclick = () => roomAction(async () => {
          workspace.driveStatus = await post(path + '/storage/google-drive/disconnect', {});
          workspace.driveFolders = [];
          await refreshDrive();
        });
        if ($('#roomDirectFileForm')) $('#roomDirectFileForm').onsubmit = e => {
          e.preventDefault();
          const form = e.target;
          const fileInput = form.querySelector('input[type="file"]');
          if (!fileInput || !fileInput.files || !fileInput.files[0]) return;
          roomAction(async () => {
            const up = new FormData();
            up.append('file', fileInput.files[0]);
            const key = (typeof crypto !== 'undefined' && crypto.randomUUID) ? crypto.randomUUID() : String(Date.now());
            await Api.upload(path + '/files', up, { headers: { 'Idempotency-Key': key } });
            form.reset();
            showToast('File uploaded', '');
            await refreshDrive();
          });
        };
        if ($('#clearRoomAssistant')) $('#clearRoomAssistant').onclick = () => {
          workspace.assistantMessages = [];
          workspace.assistantClarification = null;
          workspace.assistantError = '';
          draw(v);
        };
        if ($('#toggleRoomAssistantSuggestions')) $('#toggleRoomAssistantSuggestions').onclick = () => {
          workspace.assistantSuggestionsOpen = !workspace.assistantSuggestionsOpen;
          draw(v);
        };
        document.querySelectorAll('[data-ast-prompt]').forEach(chip => {
          chip.onclick = () => {
            if (workspace.assistantLoading) return;
            const chosenPrompt = chip.dataset.astPrompt || '';
            const shouldSend = chip.dataset.astSend === '1';
            workspace.assistantSuggestionsOpen = false;
            draw(v);
            const input = $('#roomAssistantInput');
            if (!input) return;
            input.value = chosenPrompt;
            if (shouldSend) {
              $('#roomAssistantForm')?.requestSubmit();
            } else {
              input.focus();
              input.setSelectionRange(input.value.length, input.value.length);
            }
          };
        });
        const astBox = $('#roomAssistantMsgs');
        if (astBox && (workspace.assistantMessages || []).length) {
          astBox.scrollTop = astBox.scrollHeight;
        }
        if ($('#roomAssistantForm')) $('#roomAssistantForm').onsubmit = async e => {
          e.preventDefault();
          const input = $('#roomAssistantInput');
          const answer = (input?.value || '').trim();
          if (!answer || workspace.assistantLoading) return;
          const prompt = workspace.assistantClarification
            ? clarifiedPrompt(workspace.assistantClarification, answer)
            : answer;
          workspace.assistantMessages = workspace.assistantMessages || [];
          const history = workspace.assistantMessages.slice(-10).map(m => ({
            role: m.me ? 'user' : 'assistant',
            content: String(m.text || '')
          }));
          workspace.assistantMessages.push({ me: true, text: answer });
          workspace.assistantLoading = true;
          workspace.assistantError = '';
          draw(v);
          try {
            const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Dhaka';
            const reply = await post(path + '/assistant/ask', { prompt, timeZone, history });
            workspace.assistantMessages.push({
              me: false,
              text: reply.message,
              sources: reply.sources || [],
              action: reply.action ? { ...reply.action } : null
            });
            workspace.assistantClarification = reply.type === 'CLARIFY'
              ? { prompt, question: reply.message }
              : null;
          } catch (ex) {
            workspace.assistantError = fmtErr(ex);
          } finally {
            workspace.assistantLoading = false;
            draw(v);
          }
        };
        if ($('#roomAssistantMsgs')) $('#roomAssistantMsgs').addEventListener('click', async event => {
          const btn = event.target.closest('[data-room-ast-confirm], [data-room-ast-cancel], [data-room-ast-repreview], [data-room-ast-undo], [data-room-ast-redo]');
          if (!btn || workspace.assistantLoading) return;
          const actionId = btn.dataset.roomAstConfirm || btn.dataset.roomAstCancel || btn.dataset.roomAstRepreview
            || btn.dataset.roomAstUndo || btn.dataset.roomAstRedo;
          const msgItem = (workspace.assistantMessages || []).find(m => m.action && String(m.action.actionId) === String(actionId));
          if (!msgItem) return;
          workspace.assistantLoading = true;
          workspace.assistantError = '';
          draw(v);
          try {
            if (btn.dataset.roomAstRepreview) {
              const refreshed = await post(`${path}/assistant/actions/${actionId}/repreview`, {});
              msgItem.action = { ...refreshed, needsRepreview: false };
              msgItem.text = 'Preview refreshed. Review before confirming.';
            } else {
              const op = btn.dataset.roomAstConfirm ? 'confirm'
                : btn.dataset.roomAstCancel ? 'cancel'
                  : btn.dataset.roomAstUndo ? 'undo' : 'redo';
              const body = op === 'confirm' ? { previewHash: msgItem.action.previewHash } : undefined;
              const res = await post(`${path}/assistant/actions/${actionId}/${op}`, body);
              msgItem.action.status = res.status;
              msgItem.action.revision = res.revision;
              msgItem.action.needsRepreview = false;
              msgItem.text = res.message || msgItem.text;
              if (op !== 'cancel') {
                await Promise.all([refreshE12(), refreshSectionRoutine(), refreshNotifications()]);
              }
            }
          } catch (ex) {
            if (ex && ex.status === 409 && msgItem.action && msgItem.action.status === 'PENDING') {
              msgItem.action.needsRepreview = true;
            }
            workspace.assistantError = fmtErr(ex);
          } finally {
            workspace.assistantLoading = false;
            draw(v);
          }
        });
        return;
      }
      document.querySelectorAll('[data-open-room]').forEach(btn => {
        btn.onclick = () => roomAction(() => openRoomWorkspace(btn.dataset.openRoom));
      });
      if ($('#acceptTeacher')) $('#acceptTeacher').onclick = () => roomAction(async () => {
        const url = new URL(location.href);
        await post('/classrooms/teacher-invite/redeem', { key: url.searchParams.get('teacherInvite') });
        url.searchParams.delete('teacherInvite');
        history.replaceState(null, '', url);
        await loadPage(v);
      });
      const submit = async (path, body, okMsg = '') => {
        state.error = '';
        state.statusMsg = '';
        try {
          await Api.post(path, body, { queueable: false });
          if (okMsg) state.statusMsg = okMsg;
          if (currentPage() === v) await loadPage(v);
        } catch (ex) { state.error = fmtErr(ex); if (currentPage() === v) draw(v); }
      };
      $('#refreshRooms').onclick = () => { state.error = ''; state.statusMsg = ''; loadPage(v); };
      $('#createRoom').onsubmit = e => { e.preventDefault(); submit('/classrooms', Object.fromEntries(new FormData(e.target)), 'Classroom created.'); };
      $('#joinRoom').onsubmit = e => { e.preventDefault(); submit('/classrooms/join', Object.fromEntries(new FormData(e.target)), 'Join request sent to the CR.'); };
      document.querySelectorAll('[data-approve]').forEach(btn => {
        btn.onclick = () => submit(`/classrooms/${btn.dataset.room}/requests/${btn.dataset.approve}/approve`, undefined, 'Student membership approved.');
      });
      document.querySelectorAll('[data-appoint]').forEach(form => {
        form.onsubmit = e => { e.preventDefault(); submit(`/classrooms/${form.dataset.appoint}/representatives`, Object.fromEntries(new FormData(form)), 'CR role granted.'); };
      });
      document.querySelectorAll('[data-leave-room]').forEach(btn => {
        btn.onclick = () => openLeaveDialog({
          roomId: btn.dataset.leaveRoom,
          roomName: btn.dataset.leaveName,
          role: btn.dataset.leaveRole,
          teacherCreator: btn.dataset.leaveTc === '1',
          pending: btn.dataset.leavePending === '1'
        });
      });
    }
    const openLeaveDialog = ({ roomId, roomName, role, teacherCreator, pending }) => {
      const needsHandoverOption = !pending && (role === 'CR' || teacherCreator);
      const policyText = pending
        ? `Withdraw your pending join request for ${roomName}. You can request again later with the student join key.`
        : role === 'CR'
          ? `Leaving ${roomName} immediately revokes your classroom access. If you are the only CR and other members remain, appoint a successor CR below. If you own Google Drive storage, Drive will switch to CR handover required.`
          : role === 'TEACHER'
            ? `Leaving ${roomName} revokes your classroom access while preserving your published assignments, forms, and routine slots.${teacherCreator ? ' Because you created this classroom, appoint a CR if you are the sole manager.' : ''}`
            : `Leaving ${roomName} removes your classroom membership immediately. Rejoining later requires a student join key and CR approval.`;
      const panel = document.createElement('dialog');
      panel.id = 'leaveRoomDialog';
      panel.innerHTML = `<form method="dialog" class="stack" id="leaveRoomForm">
        <h2 style="margin:0">${pending ? 'Withdraw join request' : 'Leave classroom'} — ${esc(roomName)}</h2>
        <p style="margin:0">${esc(policyText)}</p>
        ${needsHandoverOption ? `<label>Successor CR email (required if only CR)
          <input name="successorEmail" type="email" placeholder="Approved student email to promote to CR" style="margin-top:6px">
        </label>` : ''}
        <p class="err" id="leaveRoomErr" role="alert" style="margin:0"></p>
        <div class="row-wrap" style="justify-content:flex-end">
          <button class="btn sm ghost" type="button" id="leaveRoomCancel">Cancel</button>
          <button class="btn sm danger" type="submit" id="leaveRoomConfirm">${pending ? 'Withdraw request' : 'Confirm leave'}</button>
        </div>
      </form>`;
      document.body.append(panel);
      panel.onclose = () => panel.remove();
      panel.querySelector('#leaveRoomCancel').onclick = () => panel.close();
      const form = panel.querySelector('#leaveRoomForm');
      form.onsubmit = async e => {
        e.preventDefault();
        const errEl = panel.querySelector('#leaveRoomErr');
        const btn = panel.querySelector('#leaveRoomConfirm');
        errEl.textContent = '';
        btn.disabled = true;
        try {
          const rawEmail = String(new FormData(form).get('successorEmail') || '').trim();
          const body = rawEmail ? { successorEmail: rawEmail } : {};
          const res = await Api.post(`/classrooms/${roomId}/leave`, body, { queueable: false });
          panel.close();
          if (window.ChatSocket) window.ChatSocket.closeRoom();
          state.workspace = null;
          state.invitation = null;
          state.error = '';
          state.statusMsg = (res && res.message) || `Left ${roomName}.`;
          if (currentPage() === 'classrooms') await loadPage('classrooms');
          else draw(currentPage());
        } catch (ex) {
          errEl.textContent = fmtErr(ex);
          btn.disabled = false;
        }
      };
      panel.showModal();
    };
    const on = (sel, fn) => { const e = $(sel); if (e) e.addEventListener('click', fn); };
    if (v === 'routine') bindRoutine(on);
    if (v === 'notices') bindNotices(on);
    if (v === 'assignments') bindAssignments();
    if (v === 'forms') bindForms(on);
    if (v === 'chat') {
      const send = () => { const i = $('#ci'); if (!i.value.trim()) return; D.chat.push({ u: 'You', t: i.value, me: true }); draw('chat'); };
      on('#send', send); $('#ci').onkeydown = e => e.key === 'Enter' && send();
    }
    if (v === 'assistant') bindAssistant();
  }

  function bindAuth() {
    const form = $('#authForm'), err = $('#authErr');
    $('#authSwitch').onclick = () => { state.authMode = state.authMode === 'login' ? 'register' : 'login'; render(); };
    form.onsubmit = async e => {
      e.preventDefault();
      const f = Object.fromEntries(new FormData(form));
      const btn = form.querySelector('[type=submit]');
      err.textContent = ''; btn.disabled = true;
      try {
        if (state.authMode === 'register') await Api.register(f.name, f.email, f.password, f.role);
        const user = await Api.login(f.email, f.password);
        state.role = primaryRole(user);
        state.asgStatus = defaultStatusTab();
        state.formStatus = defaultStatusTab();
        state.authMode = 'login';
        location.hash = '#classrooms'; render();
      } catch (ex) {
        err.textContent = fmtErr(ex);
      } finally { btn.disabled = false; }
    };
  }

  function bindAssistant() {
    const form = $('#assistantForm');
    form.onsubmit = async event => {
      event.preventDefault();
      const input = $('#ci'), answer = input.value.trim();
      if (!answer || state.assistantLoading) return;
      const prompt = state.assistantClarification
        ? clarifiedPrompt(state.assistantClarification, answer)
        : answer;
      state.assistantMessages.push({ sender: 'You', text: answer, me: true });
      state.assistantLoading = true;
      state.assistantError = '';
      draw('assistant');
      try {
        const reply = await Api.post('/assistant/ask', { prompt }, { queueable: false });
        if (!reply || reply.queued) throw new Error('The assistant request could not be sent.');
        state.assistantMessages.push({
          sender: 'Assistant',
          text: reply.message,
          sources: reply.sources || [],
          action: reply.action ? { ...reply.action, status: 'PENDING' } : null
        });
        state.assistantClarification = reply.type === 'CLARIFY'
          ? { prompt, question: reply.message }
          : null;
      } catch (ex) {
        state.assistantError = fmtErr(ex);
      } finally {
        state.assistantLoading = false;
        draw('assistant');
      }
    };
    $('#msgs').addEventListener('click', async event => {
      const button = event.target.closest('[data-assistant-confirm], [data-assistant-cancel], [data-assistant-undo]');
      if (!button || state.assistantLoading) return;
      const id = button.dataset.assistantConfirm || button.dataset.assistantCancel || button.dataset.assistantUndo;
      const operation = button.dataset.assistantConfirm ? 'confirm'
        : button.dataset.assistantCancel ? 'cancel' : 'undo';
      const action = state.assistantMessages.find(message => message.action && String(message.action.id) === id)?.action;
      if (!action) return;
      state.assistantLoading = true;
      state.assistantError = '';
      draw('assistant');
      try {
        const result = await Api.post(`/assistant/actions/${id}/${operation}`, undefined, { queueable: false });
        action.status = result.status;
        const textByStatus = { APPLIED: 'Change applied.', CANCELLED: 'Change cancelled.', UNDONE: 'Change undone.' };
        const message = state.assistantMessages.find(item => item.action === action);
        if (message) message.text = textByStatus[result.status] || message.text;
      } catch (ex) {
        state.assistantError = fmtErr(ex);
      } finally {
        state.assistantLoading = false;
        draw('assistant');
      }
    });
  }

  let toastTimer = null;
  function showToast(title, body) {
    const el = $('#toast');
    if (!el) return;
    el.innerHTML = `<strong>${esc(title)}</strong>${body ? `<div class="sub">${esc(body)}</div>` : ''}`;
    el.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { el.hidden = true; }, 4500);
  }

  function refreshLivePanels(ws) {
    if (state.workspace !== ws || currentPage() !== 'classrooms') return;
    const content = document.createElement('template');
    content.innerHTML = renderWorkspaceChat(ws) + renderWorkspaceNotifications(ws);
    for (const id of ['#roomChatMsgs', '#roomOnline', '#roomNotificationList']) {
      const panel = $(id);
      if (panel) panel.replaceChildren(...content.content.querySelector(id).childNodes);
    }
    const notifBadge = $('[data-room-tab="notifications"] .tab-count');
    if (notifBadge) notifBadge.textContent = String((ws.notifications || []).length);
    const chatBadge = $('[data-room-tab="chat"] .tab-count');
    if (chatBadge) chatBadge.textContent = String((ws.chatMessages || []).length);
  }

  addEventListener('chat:message', e => {
    const msg = e.detail;
    const ws = state.workspace;
    if (!ws || !msg || String(msg.classroomId) !== String(ws.room.id)) return;
    ws.chatMessages = ws.chatMessages || [];
    if (msg.deleted) {
      ws.chatMessages = ws.chatMessages.filter(m => String(m.id) !== String(msg.id));
    } else if (!ws.chatMessages.some(m => String(m.id) === String(msg.id))) {
      ws.chatMessages.push(msg);
    }
    refreshLivePanels(ws);
  });

  addEventListener('chat:presence', e => {
    const detail = e.detail;
    const ws = state.workspace;
    if (!ws || !detail || String(detail.roomId) !== String(ws.room.id)) return;
    ws.chatOnline = detail.online || [];
    refreshLivePanels(ws);
  });

  addEventListener('chat:notification', e => {
    const note = e.detail;
    if (!note) return;
    showToast(note.title || 'Update', note.message || '');
    const ws = state.workspace;
    if (ws && String(note.classroomId) === String(ws.room.id)) {
      ws.notifications = ws.notifications || [];
      if (!ws.notifications.some(n => String(n.id) === String(note.id))) {
        ws.notifications.unshift(note);
      }
      refreshLivePanels(ws);
    }
  });

  addEventListener('chat:reconnected', async e => {
    const ws = state.workspace;
    if (!ws || !e.detail || String(e.detail.roomId) !== String(ws.room.id)) return;
    const path = '/classrooms/' + ws.room.id;
    const lastMsgId = (ws.chatMessages || []).reduce((max, m) => Math.max(max, Number(m.id) || 0), 0);
    const lastNotifId = (ws.notifications || []).reduce((max, n) => Math.max(max, Number(n.id) || 0), 0);
    try {
      const [missedMsgs, missedNotifs, onlineRes] = await Promise.all([
        Api.get(`${path}/chat/messages?afterId=${lastMsgId}&size=100`),
        Api.get(`${path}/notifications?afterId=${lastNotifId}`),
        Api.get(`${path}/chat/online`)
      ]);
      ws.chatMessages = ws.chatMessages || [];
      (missedMsgs || []).forEach(m => {
        if (!ws.chatMessages.some(existing => String(existing.id) === String(m.id))) ws.chatMessages.push(m);
      });
      ws.notifications = ws.notifications || [];
      (missedNotifs || []).forEach(n => {
        if (!ws.notifications.some(existing => String(existing.id) === String(n.id))) ws.notifications.unshift(n);
      });
      ws.chatOnline = (onlineRes && onlineRes.online) || ws.chatOnline || [];
      refreshLivePanels(ws);
    } catch { /* ignore transient catch-up failure */ }
  });

  $('#logout').onclick = async () => {
    if (window.ChatSocket) await window.ChatSocket.stop();
    await Api.logout();
    state.edit = false; state.editSlotId = null; state.editNoticeId = null; state.editFormId = null;
    state.routine = null; state.subjects = []; state.noticesPage = null;
    state.assignmentsPage = null; state.formsPage = null;
    state.openCommentsId = null; state.commentsByAsg = {};
    state.workspace = null; state.invitation = null;
    state.pendingAsgCount = null; state.openFormCount = null;
    state.assistantMessages = []; state.assistantError = '';
    state.assistantClarification = null;
    render();
  };
  addEventListener('api:unauthorized', () => {
    if (window.ChatSocket) window.ChatSocket.stop();
    state.edit = false; render();
  });
  addEventListener('api:synced', () => {
    const v = currentPage();
    if (Api.isLoggedIn() && ['home', 'routine', 'notices', 'assignments', 'forms'].includes(v)) loadPage(v);
  });
  addEventListener('hashchange', render);
  const net = () => { const n = $('#net'); n.textContent = navigator.onLine ? 'Online' : 'Offline'; n.className = 'pill ' + (navigator.onLine ? 'ok' : 'off'); };
  addEventListener('online', net); addEventListener('offline', net); net();
  let dp; addEventListener('beforeinstallprompt', e => { e.preventDefault(); dp = e; $('#install').hidden = false; });
  $('#install').onclick = async () => { dp.prompt(); await dp.userChoice; $('#install').hidden = true; };
  if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});
  render();
})();
