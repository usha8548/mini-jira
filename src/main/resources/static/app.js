const STATUSES = ["BACKLOG", "TODO", "IN_PROGRESS", "IN_REVIEW", "DONE"];
const PAGE_LIMIT = 20;
let pendingInviteToken = new URLSearchParams(window.location.search).get("invite");

const state = {
    token: localStorage.getItem("minijira_token"),
    user: JSON.parse(localStorage.getItem("minijira_user") || "null"),
    orgs: [],
    projects: [],
    members: [],
    selectedOrgId: null,
    selectedProjectId: null,
    issues: [],
    nextCursor: null,
    hasMore: false,
    activeIssue: null,
    filters: {
        q: "",
        status: "",
        priority: "",
        assigneeId: ""
    }
};

const el = {
    authView: document.getElementById("auth-view"),
    appView: document.getElementById("app-view"),
    loginForm: document.getElementById("login-form"),
    loginEmail: document.getElementById("login-email"),
    loginPassword: document.getElementById("login-password"),
    showRegisterBtn: document.getElementById("show-register-btn"),
    showLoginBtn: document.getElementById("show-login-btn"),
    registerForm: document.getElementById("register-form"),
    registerName: document.getElementById("register-name"),
    registerEmail: document.getElementById("register-email"),
    registerPassword: document.getElementById("register-password"),
    logoutBtn: document.getElementById("logout-btn"),
    userPill: document.getElementById("user-pill"),
    orgSelect: document.getElementById("org-select"),
    newOrgBtn: document.getElementById("new-org-btn"),
    orgRoleBadge: document.getElementById("org-role-badge"),
    orgModalBackdrop: document.getElementById("org-modal-backdrop"),
    orgForm: document.getElementById("create-org-form"),
    orgName: document.getElementById("org-name"),
    closeOrgModal: document.getElementById("close-org-modal"),
    cancelOrgModal: document.getElementById("cancel-org-modal"),
    submitOrgBtn: document.getElementById("submit-org-btn"),
    projectSelect: document.getElementById("project-select"),
    newProjectBtn: document.getElementById("new-project-btn"),
    editProjectBtn: document.getElementById("edit-project-btn"),
    projectBackdrop: document.getElementById("project-modal-backdrop"),
    projectForm: document.getElementById("create-project-form"),
    projectModalTitle: document.getElementById("project-modal-title"),
    projectName: document.getElementById("project-name"),
    projectKey: document.getElementById("project-key"),
    projectDescription: document.getElementById("project-description"),
    submitProjectBtn: document.getElementById("submit-project-btn"),
    closeProjectModal: document.getElementById("close-project-modal"),
    cancelProjectModal: document.getElementById("cancel-project-modal"),
    deleteProjectBtn: document.getElementById("delete-project-btn"),
    manageMembersBtn: document.getElementById("manage-members-btn"),
    membersBackdrop: document.getElementById("members-modal-backdrop"),
    closeMembersModal: document.getElementById("close-members-modal"),
    addMemberForm: document.getElementById("add-member-form"),
    memberEmail: document.getElementById("member-email"),
    memberRole: document.getElementById("member-role"),
    membersList: document.getElementById("members-list"),
    inviteLinkPanel: document.getElementById("invite-link-panel"),
    inviteLinkInput: document.getElementById("invite-link-input"),
    copyInviteLinkBtn: document.getElementById("copy-invite-link-btn"),
    deleteIssueBtn: document.getElementById("delete-issue-btn"),
    filterQ: document.getElementById("filter-q"),
    filterStatus: document.getElementById("filter-status"),
    filterPriority: document.getElementById("filter-priority"),
    filterAssignee: document.getElementById("filter-assignee"),
    clearFiltersBtn: document.getElementById("clear-filters-btn"),
    newIssueBtn: document.getElementById("new-issue-btn"),
    kanbanBoard: document.getElementById("kanban-board"),
    issueCountLabel: document.getElementById("issue-count-label"),
    loadMoreBtn: document.getElementById("load-more-btn"),
    createBackdrop: document.getElementById("create-modal-backdrop"),
    createForm: document.getElementById("create-issue-form"),
    createTitle: document.getElementById("create-title"),
    createDescription: document.getElementById("create-description"),
    createStatus: document.getElementById("create-status"),
    createPriority: document.getElementById("create-priority"),
    createAssignee: document.getElementById("create-assignee"),
    closeCreateModal: document.getElementById("close-create-modal"),
    cancelCreateModal: document.getElementById("cancel-create-modal"),
    drawerBackdrop: document.getElementById("drawer-backdrop"),
    issueDrawer: document.getElementById("issue-drawer"),
    closeDrawerBtn: document.getElementById("close-drawer-btn"),
    drawerIssueKey: document.getElementById("drawer-issue-key"),
    drawerIssueMeta: document.getElementById("drawer-issue-meta"),
    editForm: document.getElementById("edit-issue-form"),
    editTitle: document.getElementById("edit-title"),
    editDescription: document.getElementById("edit-description"),
    editStatus: document.getElementById("edit-status"),
    editPriority: document.getElementById("edit-priority"),
    editAssignee: document.getElementById("edit-assignee"),
    activityList: document.getElementById("activity-list"),
    toastContainer: document.getElementById("toast-container")
};

function showToast(message, type = "info") {
    const toast = document.createElement("div");
    toast.className = `toast ${type}`;
    toast.textContent = message;
    el.toastContainer.appendChild(toast);
    setTimeout(() => toast.remove(), 4500);
}

function clearAuth(reasonMessage) {
    state.token = null;
    state.user = null;
    state.orgs = [];
    state.projects = [];
    state.members = [];
    state.issues = [];
    state.selectedOrgId = null;
    state.selectedProjectId = null;
    localStorage.removeItem("minijira_token");
    localStorage.removeItem("minijira_user");
    closeDrawer();
    closeCreateModal();
    closeOrgModal();
    renderAuthState();
    if (reasonMessage) {
        showToast(reasonMessage, "warning");
    }
}

async function apiFetch(url, options = {}) {
    const headers = new Headers(options.headers || {});
    if (state.token) {
        headers.set("Authorization", `Bearer ${state.token}`);
    }
    if (options.body && !headers.has("Content-Type")) {
        headers.set("Content-Type", "application/json");
    }

    const response = await fetch(url, { ...options, headers });
    if (response.status === 204) {
        return null;
    }

    const rawText = await response.text();
    let payload = null;
    if (rawText) {
        try {
            payload = JSON.parse(rawText);
        } catch {
            payload = null;
        }
    }

    if (!response.ok) {
        const message = (payload && payload.message) ? payload.message : `Request failed (${response.status})`;
        if (response.status === 401) {
            if (!url.startsWith("/api/auth/")) {
                clearAuth("401 Unauthorized: please sign in again.");
            } else {
                showToast(message, "error");
            }
        } else if (response.status === 403) {
            showToast(`403 Forbidden: ${message}`, "error");
        } else if (response.status === 409) {
            showToast(`409 Conflict: ${message}`, "warning");
        } else {
            showToast(message, "error");
        }
        const err = new Error(message);
        err.status = response.status;
        throw err;
    }

    return payload;
}

function renderAuthState() {
    if (state.token && state.user) {
        el.authView.classList.add("hidden");
        el.appView.classList.remove("hidden");
        el.userPill.textContent = `${state.user.fullName} (${state.user.email})`;
    } else {
        el.appView.classList.add("hidden");
        el.authView.classList.remove("hidden");
    }
}

async function bootstrapWorkspace() {
    renderAuthState();
    if (!state.token) {
        return;
    }

    try {
        if (pendingInviteToken) await acceptPendingInvitation();
        state.orgs = await apiFetch("/api/orgs");
        renderOrgSelect();
        if (state.orgs.length > 0) {
            state.selectedOrgId = state.orgs[0].id;
            el.orgSelect.value = String(state.selectedOrgId);
            await onOrganizationChanged();
        } else {
            state.selectedOrgId = null;
            state.selectedProjectId = null;
            state.projects = [];
            state.members = [];
            state.issues = [];
            state.orgRoleBadge.textContent = "";
            renderProjectSelect();
            updateManagementControls();
            renderBoard();
        }
    } catch {
        // Handled by apiFetch
    }
}

function renderOrgSelect() {
    el.orgSelect.innerHTML = "";
    state.orgs.forEach((org) => {
        const opt = document.createElement("option");
        opt.value = String(org.id);
        opt.textContent = org.name;
        el.orgSelect.appendChild(opt);
    });
}

function updateRoleBadge() {
    const activeOrg = state.orgs.find((o) => o.id === state.selectedOrgId);
    el.orgRoleBadge.textContent = activeOrg ? activeOrg.role : "";
}

function activeOrgRole() {
    return state.orgs.find((o) => o.id === state.selectedOrgId)?.role || "VIEWER";
}

function updateManagementControls() {
    const role = activeOrgRole();
    const canAdmin = role === "OWNER" || role === "ADMIN";
    el.newProjectBtn.classList.toggle("hidden", !canAdmin);
    el.editProjectBtn.classList.toggle("hidden", !canAdmin || !state.selectedProjectId);
    el.manageMembersBtn.classList.toggle("hidden", !state.selectedOrgId);
    el.newIssueBtn.disabled = !state.selectedProjectId || role === "VIEWER";
    el.newIssueBtn.classList.toggle("hidden", !state.selectedProjectId || role === "VIEWER");
}

async function onOrganizationChanged() {
    updateRoleBadge();
    state.selectedProjectId = null;
    const [projects, members] = await Promise.all([
        apiFetch(`/api/orgs/${state.selectedOrgId}/projects`),
        apiFetch(`/api/orgs/${state.selectedOrgId}/members`)
    ]);
    state.projects = projects || [];
    state.members = members || [];

    renderProjectSelect();
    renderMemberSelects();
    updateManagementControls();

    if (state.projects.length > 0) {
        state.selectedProjectId = state.projects[0].id;
        el.projectSelect.value = String(state.selectedProjectId);
        await loadIssues(true);
    } else {
        state.selectedProjectId = null;
        state.issues = [];
        state.nextCursor = null;
        state.hasMore = false;
        renderBoard();
    }
    updateManagementControls();
}

function renderProjectSelect() {
    el.projectSelect.innerHTML = "";
    if (state.projects.length === 0) {
        const empty = document.createElement("option");
        empty.value = "";
        empty.textContent = "No projects yet";
        el.projectSelect.appendChild(empty);
    }
    state.projects.forEach((proj) => {
        const opt = document.createElement("option");
        opt.value = String(proj.id);
        opt.textContent = `${proj.keyCode} — ${proj.name}`;
        el.projectSelect.appendChild(opt);
    });
}

function renderMemberSelects() {
    const fillSelect = (selectEl, defaultLabel) => {
        const current = selectEl.value;
        selectEl.innerHTML = "";
        const emptyOpt = document.createElement("option");
        emptyOpt.value = "";
        emptyOpt.textContent = defaultLabel;
        selectEl.appendChild(emptyOpt);

        state.members.forEach((m) => {
            const opt = document.createElement("option");
            opt.value = String(m.userId);
            opt.textContent = `${m.fullName} (${m.role})`;
            selectEl.appendChild(opt);
        });
        if ([...selectEl.options].some((o) => o.value === current)) {
            selectEl.value = current;
        }
    };

    fillSelect(el.filterAssignee, "All assignees");
    fillSelect(el.createAssignee, "Unassigned");
    fillSelect(el.editAssignee, "Unassigned");
}

function memberNameById(userId) {
    if (!userId) {
        return "Unassigned";
    }
    const found = state.members.find((m) => m.userId === userId);
    return found ? found.fullName : `User #${userId}`;
}

function activeProjectKey() {
    const proj = state.projects.find((p) => p.id === state.selectedProjectId);
    return proj ? proj.keyCode : "ISSUE";
}

async function loadIssues(reset = true) {
    if (!state.selectedOrgId || !state.selectedProjectId) {
        return;
    }

    const params = new URLSearchParams();
    params.set("limit", String(PAGE_LIMIT));
    if (state.filters.status) params.set("status", state.filters.status);
    if (state.filters.priority) params.set("priority", state.filters.priority);
    if (state.filters.assigneeId) params.set("assigneeId", state.filters.assigneeId);
    if (state.filters.q.trim()) params.set("q", state.filters.q.trim());
    if (!reset && state.nextCursor) params.set("cursor", state.nextCursor);

    const page = await apiFetch(
        `/api/orgs/${state.selectedOrgId}/projects/${state.selectedProjectId}/issues?${params.toString()}`
    );

    if (reset) {
        state.issues = page.items || [];
    } else {
        const existingIds = new Set(state.issues.map((i) => i.id));
        (page.items || []).forEach((item) => {
            if (!existingIds.has(item.id)) {
                state.issues.push(item);
            }
        });
    }
    state.nextCursor = page.nextCursor;
    state.hasMore = Boolean(page.hasMore);
    renderBoard();
}

function renderBoard() {
    el.kanbanBoard.innerHTML = "";
    if (!state.selectedProjectId) {
        const empty = document.createElement("div");
        empty.className = "empty-state";
        empty.textContent = "No project selected. Create a project to start tracking work.";
        el.kanbanBoard.appendChild(empty);
        el.issueCountLabel.textContent = "No project selected";
        el.loadMoreBtn.classList.add("hidden");
        return;
    }
    const keyPrefix = activeProjectKey();

    STATUSES.forEach((status) => {
        const colIssues = state.issues.filter((issue) => issue.status === status);
        const col = document.createElement("section");
        col.className = "kanban-column";
        col.dataset.status = status;

        col.addEventListener("dragover", (event) => {
            event.preventDefault();
            col.classList.add("drag-over");
        });
        col.addEventListener("dragleave", () => {
            col.classList.remove("drag-over");
        });
        col.addEventListener("drop", async (event) => {
            event.preventDefault();
            col.classList.remove("drag-over");
            const issueId = Number(event.dataTransfer.getData("text/plain"));
            if (!issueId) return;
            await handleQuickStatusDrop(issueId, status);
        });

        const header = document.createElement("div");
        header.className = "column-header";
        const titleSpan = document.createElement("span");
        titleSpan.className = "column-title";
        titleSpan.textContent = status.replace("_", " ");
        const countSpan = document.createElement("span");
        countSpan.className = "column-count";
        countSpan.textContent = String(colIssues.length);
        header.append(titleSpan, countSpan);

        const cardsWrap = document.createElement("div");
        cardsWrap.className = "column-cards";

        colIssues.forEach((issue) => {
            const card = document.createElement("article");
            card.className = "issue-card";
            card.draggable = activeOrgRole() !== "VIEWER";
            if (card.draggable) {
                card.addEventListener("dragstart", (event) => {
                    event.dataTransfer.setData("text/plain", String(issue.id));
                });
            }
            card.addEventListener("click", () => openDrawer(issue.id));

            const top = document.createElement("div");
            top.className = "issue-card-top";
            const key = document.createElement("span");
            key.className = "issue-key";
            key.textContent = `${keyPrefix}-${issue.issueNumber}`;
            const priority = document.createElement("span");
            priority.className = `priority-badge priority-${issue.priority}`;
            priority.textContent = issue.priority;
            top.append(key, priority);

            const title = document.createElement("div");
            title.className = "issue-title";
            title.textContent = issue.title;

            const footer = document.createElement("div");
            footer.className = "issue-footer";
            const assignee = document.createElement("span");
            assignee.textContent = memberNameById(issue.assigneeId);
            const version = document.createElement("span");
            version.textContent = `v${issue.version}`;
            footer.append(assignee, version);

            card.append(top, title, footer);
            cardsWrap.appendChild(card);
        });

        col.append(header, cardsWrap);
        el.kanbanBoard.appendChild(col);
    });

    el.issueCountLabel.textContent = `Showing ${state.issues.length} issue${state.issues.length === 1 ? "" : "s"}`;
    el.loadMoreBtn.classList.toggle("hidden", !state.hasMore);
}

async function handleQuickStatusDrop(issueId, targetStatus) {
    const issue = state.issues.find((i) => i.id === issueId);
    if (!issue || issue.status === targetStatus) {
        return;
    }
    try {
        const updated = await apiFetch(
            `/api/orgs/${state.selectedOrgId}/projects/${state.selectedProjectId}/issues/${issueId}/status`,
            {
                method: "PATCH",
                body: JSON.stringify({ status: targetStatus, version: issue.version })
            }
        );
        replaceIssueInState(updated);
        renderBoard();
        showToast(`Moved ${activeProjectKey()}-${updated.issueNumber} to ${updated.status}`, "success");
    } catch {
        // Error toast already shown by apiFetch (403/409)
    }
}

function replaceIssueInState(updated) {
    const idx = state.issues.findIndex((i) => i.id === updated.id);
    if (idx >= 0) {
        state.issues[idx] = updated;
    }
    if (state.activeIssue && state.activeIssue.id === updated.id) {
        state.activeIssue = updated;
    }
}

async function openDrawer(issueId) {
    const issue = state.issues.find((i) => i.id === issueId);
    if (!issue) return;

    state.activeIssue = issue;
    el.drawerIssueKey.textContent = `${activeProjectKey()}-${issue.issueNumber}`;
    el.drawerIssueMeta.textContent = `Reporter: ${memberNameById(issue.reporterId)} · v${issue.version}`;
    el.editTitle.value = issue.title;
    el.editDescription.value = issue.description || "";
    el.editStatus.value = issue.status;
    el.editPriority.value = issue.priority;
    el.editAssignee.value = issue.assigneeId ? String(issue.assigneeId) : "";
    const canEdit = activeOrgRole() !== "VIEWER";
    [el.editTitle, el.editDescription, el.editStatus, el.editPriority, el.editAssignee]
        .forEach((field) => { field.disabled = !canEdit; });
    el.editForm.querySelector("button[type=submit]").classList.toggle("hidden", !canEdit);
    el.deleteIssueBtn.classList.toggle("hidden", !["OWNER", "ADMIN"].includes(activeOrgRole()));

    el.drawerBackdrop.classList.remove("hidden");
    el.issueDrawer.classList.remove("hidden");
    await loadActivity(issue.id);
}

function closeDrawer() {
    state.activeIssue = null;
    el.drawerBackdrop.classList.add("hidden");
    el.issueDrawer.classList.add("hidden");
}

async function loadActivity(issueId) {
    el.activityList.innerHTML = `<li class="activity-item muted">Loading activity...</li>`;
    try {
        const entries = await apiFetch(
            `/api/orgs/${state.selectedOrgId}/projects/${state.selectedProjectId}/issues/${issueId}/activity`
        );
        el.activityList.innerHTML = "";
        if (!entries || entries.length === 0) {
            el.activityList.innerHTML = `<li class="activity-item muted">No activity recorded yet.</li>`;
            return;
        }
        entries.forEach((entry) => {
            const li = document.createElement("li");
            li.className = "activity-item";
            const actor = memberNameById(entry.actorId);
            const change = entry.oldValue
                ? `${entry.oldValue} → ${entry.newValue || "Unassigned"}`
                : (entry.newValue || "");
            const summary = document.createElement("div");
            summary.textContent = `${actor} · ${entry.actionType}${change ? `: ${change}` : ""}`;
            const time = document.createElement("div");
            time.className = "activity-time";
            time.textContent = new Date(entry.createdAt).toLocaleString();
            li.append(summary, time);
            el.activityList.appendChild(li);
        });
    } catch {
        el.activityList.innerHTML = `<li class="activity-item muted">Unable to load activity.</li>`;
    }
}

function openOrgModal() {
    el.orgForm.reset();
    el.orgModalBackdrop.classList.remove("hidden");
    el.orgName.focus();
}

function closeOrgModal() {
    el.orgModalBackdrop.classList.add("hidden");
}

async function createOrganization(event) {
    event.preventDefault();
    const name = el.orgName.value.trim();
    if (!name) return;

    el.submitOrgBtn.disabled = true;
    el.submitOrgBtn.textContent = "Creating...";
    try {
        const created = await apiFetch("/api/orgs", {
            method: "POST",
            body: JSON.stringify({ name })
        });
        state.orgs = await apiFetch("/api/orgs");
        renderOrgSelect();
        state.selectedOrgId = created.id;
        el.orgSelect.value = String(created.id);
        closeOrgModal();
        await onOrganizationChanged();
        showToast(`Organization "${created.name}" created. You are the OWNER.`, "success");
    } catch {
        // Error toast already shown by apiFetch.
    } finally {
        el.submitOrgBtn.disabled = false;
        el.submitOrgBtn.textContent = "Create organization";
    }
}

function openProjectModal(project = null) {
    if (!state.selectedOrgId) return;
    el.projectForm.reset();
    const editing = Boolean(project);
    el.projectModalTitle.textContent = editing ? "Edit Project" : "Create Project";
    el.submitProjectBtn.textContent = editing ? "Save project" : "Create project";
    el.projectKey.disabled = editing;
    el.deleteProjectBtn.classList.toggle("hidden", !editing);
    el.projectName.value = project?.name || "";
    el.projectKey.value = project?.keyCode || "";
    el.projectDescription.value = project?.description || "";
    el.projectForm.dataset.projectId = editing ? String(project.id) : "";
    el.projectBackdrop.classList.remove("hidden");
    el.projectName.focus();
}

function closeProjectModal() {
    el.projectBackdrop.classList.add("hidden");
    delete el.projectForm.dataset.projectId;
}

async function submitProject(event) {
    event.preventDefault();
    const projectId = el.projectForm.dataset.projectId;
    const editing = Boolean(projectId);
    const payload = {
        name: el.projectName.value.trim(),
        description: el.projectDescription.value.trim()
    };
    if (!editing) payload.keyCode = el.projectKey.value.trim().toUpperCase();
    el.submitProjectBtn.disabled = true;
    try {
        const path = `/api/orgs/${state.selectedOrgId}/projects${editing ? `/${projectId}` : ""}`;
        const saved = await apiFetch(path, { method: editing ? "PATCH" : "POST", body: JSON.stringify(payload) });
        state.projects = await apiFetch(`/api/orgs/${state.selectedOrgId}/projects`);
        renderProjectSelect();
        state.selectedProjectId = editing ? Number(projectId) : saved.id;
        el.projectSelect.value = String(state.selectedProjectId);
        updateManagementControls();
        closeProjectModal();
        await loadIssues(true);
        showToast(editing ? "Project updated" : `Project ${saved.keyCode} created`, "success");
    } catch {
        // Error toast already shown.
    } finally {
        el.submitProjectBtn.disabled = false;
    }
}

async function deleteActiveProject() {
    const project = state.projects.find((p) => p.id === state.selectedProjectId);
    if (!project || !window.confirm(`Delete project ${project.keyCode} — ${project.name} and all its issues? This cannot be undone.`)) return;
    try {
        await apiFetch(`/api/orgs/${state.selectedOrgId}/projects/${project.id}`, { method: "DELETE" });
        state.projects = await apiFetch(`/api/orgs/${state.selectedOrgId}/projects`);
        state.selectedProjectId = state.projects[0]?.id || null;
        renderProjectSelect();
        if (state.selectedProjectId) el.projectSelect.value = String(state.selectedProjectId);
        updateManagementControls();
        closeProjectModal();
        if (state.selectedProjectId) await loadIssues(true);
        else { state.issues = []; renderBoard(); }
        showToast("Project deleted", "success");
    } catch {
        // Error toast already shown.
    }
}

function openMembersModal() {
    if (!state.selectedOrgId) return;
    el.inviteLinkPanel.classList.add("hidden");
    renderMembersList();
    el.membersBackdrop.classList.remove("hidden");
}

function closeMembersModal() { el.membersBackdrop.classList.add("hidden"); }

function renderMembersList() {
    const canManage = activeOrgRole() === "OWNER";
    el.addMemberForm.classList.toggle("hidden", !canManage);
    el.membersList.innerHTML = "";
    state.members.forEach((member) => {
        const row = document.createElement("div");
        row.className = "member-row";
        const identity = document.createElement("div");
        const name = document.createElement("span");
        name.className = "member-name";
        name.textContent = member.fullName;
        const email = document.createElement("span");
        email.className = "member-email";
        email.textContent = member.email;
        identity.append(name, email);
        const role = document.createElement("select");
        (member.role === "OWNER" ? ["OWNER"] : ["ADMIN", "MEMBER", "VIEWER"]).forEach((value) => {
            const option = document.createElement("option");
            option.value = value; option.textContent = value; role.appendChild(option);
        });
        role.value = member.role;
        role.disabled = !canManage || member.role === "OWNER";
        role.addEventListener("change", async () => {
            try {
                const updated = await apiFetch(`/api/orgs/${state.selectedOrgId}/members/${member.userId}`, {
                    method: "PATCH", body: JSON.stringify({ role: role.value })
                });
                const index = state.members.findIndex((m) => m.userId === updated.userId);
                if (index >= 0) state.members[index] = updated;
                renderMemberSelects(); renderMembersList();
                showToast(`${member.fullName}'s role updated`, "success");
            } catch { renderMembersList(); }
        });
        row.append(identity, role);
        if (canManage && member.role !== "OWNER") {
            const remove = document.createElement("button");
            remove.type = "button"; remove.className = "btn btn-danger"; remove.textContent = "Remove";
            remove.addEventListener("click", async () => {
                if (!window.confirm(`Remove ${member.fullName} from this organization?`)) return;
                try {
                    await apiFetch(`/api/orgs/${state.selectedOrgId}/members/${member.userId}`, { method: "DELETE" });
                    state.members = state.members.filter((m) => m.userId !== member.userId);
                    renderMemberSelects(); renderMembersList();
                    showToast("Member removed", "success");
                } catch { /* toast shown */ }
            });
            row.appendChild(remove);
        }
        el.membersList.appendChild(row);
    });
    if (state.members.length === 0) el.membersList.textContent = "No members found.";
}

async function addOrganizationMember(event) {
    event.preventDefault();
    el.inviteLinkPanel.classList.add("hidden");
    try {
        const invitation = await apiFetch(`/api/orgs/${state.selectedOrgId}/invitations`, {
            method: "POST",
            body: JSON.stringify({ email: el.memberEmail.value.trim(), role: el.memberRole.value })
        });
        const inviteUrl = `${window.location.origin}/?invite=${encodeURIComponent(invitation.token)}`;
        el.inviteLinkInput.value = inviteUrl;
        el.inviteLinkPanel.classList.remove("hidden");
        el.addMemberForm.reset();
        el.memberRole.value = "MEMBER";
        showToast(`Invitation created for ${invitation.email}`, "success");
    } catch { /* toast shown */ }
}

async function acceptPendingInvitation() {
    const token = pendingInviteToken;
    try {
        const member = await apiFetch("/api/org-invitations/accept", {
            method: "POST", body: JSON.stringify({ token })
        });
        pendingInviteToken = null;
        window.history.replaceState({}, document.title, window.location.pathname);
        showToast(`You joined the organization as ${member.role}`, "success");
    } catch {
        // Keep the invite token in the URL so the user can switch to the invited account and retry.
    }
}


function openCreateModal() {
    el.createForm.reset();
    el.createPriority.value = "MEDIUM";
    el.createStatus.value = "BACKLOG";
    el.createBackdrop.classList.remove("hidden");
    el.createTitle.focus();
}

function closeCreateModal() {
    el.createBackdrop.classList.add("hidden");
}

function showRegistration() {
    el.loginForm.classList.add("hidden");
    el.showRegisterBtn.classList.add("hidden");
    document.querySelector(".demo-hints").classList.add("hidden");
    el.registerForm.classList.remove("hidden");
    el.registerName.focus();
}

function showLogin() {
    el.registerForm.classList.add("hidden");
    el.loginForm.classList.remove("hidden");
    el.showRegisterBtn.classList.remove("hidden");
    document.querySelector(".demo-hints").classList.remove("hidden");
}

// Event Listeners
el.showRegisterBtn.addEventListener("click", showRegistration);
el.showLoginBtn.addEventListener("click", showLogin);
el.registerForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    try {
        const data = await apiFetch("/api/auth/register", {
            method: "POST",
            body: JSON.stringify({
                fullName: el.registerName.value.trim(),
                email: el.registerEmail.value.trim(),
                password: el.registerPassword.value
            })
        });
        state.token = data.accessToken;
        state.user = data.user;
        localStorage.setItem("minijira_token", data.accessToken);
        localStorage.setItem("minijira_user", JSON.stringify(data.user));
        showToast("Account created", "success");
        await bootstrapWorkspace();
    } catch { /* error toast shown */ }
});

el.loginForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    try {
        const data = await apiFetch("/api/auth/login", {
            method: "POST",
            body: JSON.stringify({
                email: el.loginEmail.value.trim(),
                password: el.loginPassword.value
            })
        });
        state.token = data.accessToken;
        state.user = data.user;
        localStorage.setItem("minijira_token", data.accessToken);
        localStorage.setItem("minijira_user", JSON.stringify(data.user));
        showToast(`Signed in as ${data.user.fullName}`, "success");
        await el.deleteIssueBtn.addEventListener("click", async () => {
    const issue = state.activeIssue;
    if (!issue || !window.confirm(`Delete ${activeProjectKey()}-${issue.issueNumber}? This cannot be undone.`)) return;
    try {
        await apiFetch(`/api/orgs/${state.selectedOrgId}/projects/${state.selectedProjectId}/issues/${issue.id}`, { method: "DELETE" });
        closeDrawer();
        showToast("Issue deleted", "success");
        await loadIssues(true);
    } catch { /* toast shown */ }
});

bootstrapWorkspace();
    } catch {
        // Error toast already shown
    }
});

document.querySelectorAll("[data-demo-email]").forEach((btn) => {
    btn.addEventListener("click", () => {
        el.loginEmail.value = btn.dataset.demoEmail;
        el.loginPassword.value = "Password123!";
    });
});

el.logoutBtn.addEventListener("click", () => clearAuth("Signed out."));
el.newOrgBtn.addEventListener("click", openOrgModal);
el.closeOrgModal.addEventListener("click", closeOrgModal);
el.cancelOrgModal.addEventListener("click", closeOrgModal);
el.orgModalBackdrop.addEventListener("click", (event) => {
    if (event.target === el.orgModalBackdrop) closeOrgModal();
});
el.orgForm.addEventListener("submit", createOrganization);

el.newProjectBtn.addEventListener("click", () => openProjectModal());
el.editProjectBtn.addEventListener("click", () => {
    const project = state.projects.find((p) => p.id === state.selectedProjectId);
    if (project) openProjectModal(project);
});
el.closeProjectModal.addEventListener("click", closeProjectModal);
el.cancelProjectModal.addEventListener("click", closeProjectModal);
el.projectBackdrop.addEventListener("click", (event) => { if (event.target === el.projectBackdrop) closeProjectModal(); });
el.projectForm.addEventListener("submit", submitProject);
el.deleteProjectBtn.addEventListener("click", deleteActiveProject);
el.manageMembersBtn.addEventListener("click", openMembersModal);
el.closeMembersModal.addEventListener("click", closeMembersModal);
el.membersBackdrop.addEventListener("click", (event) => { if (event.target === el.membersBackdrop) closeMembersModal(); });
el.addMemberForm.addEventListener("submit", addOrganizationMember);
el.copyInviteLinkBtn.addEventListener("click", async () => {
    try {
        await navigator.clipboard.writeText(el.inviteLinkInput.value);
        showToast("Invitation link copied", "success");
    } catch {
        el.inviteLinkInput.focus();
        el.inviteLinkInput.select();
        showToast("Select and copy the invitation link", "info");
    }
});

el.orgSelect.addEventListener("change", async () => {
    state.selectedOrgId = Number(el.orgSelect.value);
    closeDrawer();
    await onOrganizationChanged();
});

el.projectSelect.addEventListener("change", async () => {
    state.selectedProjectId = Number(el.projectSelect.value) || null;
    closeDrawer();
    updateManagementControls();
    await loadIssues(true);
    if (!state.selectedProjectId) renderBoard();
});

let searchTimer = null;
el.filterQ.addEventListener("input", () => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => {
        state.filters.q = el.filterQ.value;
        loadIssues(true);
    }, 250);
});

el.filterStatus.addEventListener("change", () => {
    state.filters.status = el.filterStatus.value;
    loadIssues(true);
});

el.filterPriority.addEventListener("change", () => {
    state.filters.priority = el.filterPriority.value;
    loadIssues(true);
});

el.filterAssignee.addEventListener("change", () => {
    state.filters.assigneeId = el.filterAssignee.value;
    loadIssues(true);
});

el.clearFiltersBtn.addEventListener("click", () => {
    state.filters = { q: "", status: "", priority: "", assigneeId: "" };
    el.filterQ.value = "";
    el.filterStatus.value = "";
    el.filterPriority.value = "";
    el.filterAssignee.value = "";
    loadIssues(true);
});

el.loadMoreBtn.addEventListener("click", () => loadIssues(false));

el.newIssueBtn.addEventListener("click", openCreateModal);
el.closeCreateModal.addEventListener("click", closeCreateModal);
el.cancelCreateModal.addEventListener("click", closeCreateModal);

el.createForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!state.selectedOrgId || !state.selectedProjectId) return;
    try {
        const assigneeVal = el.createAssignee.value;
        await apiFetch(
            `/api/orgs/${state.selectedOrgId}/projects/${state.selectedProjectId}/issues`,
            {
                method: "POST",
                body: JSON.stringify({
                    title: el.createTitle.value.trim(),
                    description: el.createDescription.value.trim() || null,
                    status: el.createStatus.value,
                    priority: el.createPriority.value,
                    assigneeId: assigneeVal ? Number(assigneeVal) : null
                })
            }
        );
        closeCreateModal();
        showToast("Issue created", "success");
        await loadIssues(true);
    } catch {
        // Error toast already shown
    }
});

el.closeDrawerBtn.addEventListener("click", closeDrawer);
el.drawerBackdrop.addEventListener("click", closeDrawer);

el.editForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!state.activeIssue) return;
    const issue = state.activeIssue;
    const assigneeVal = el.editAssignee.value;
    const unassign = !assigneeVal && issue.assigneeId !== null;

    try {
        const updated = await apiFetch(
            `/api/orgs/${state.selectedOrgId}/projects/${state.selectedProjectId}/issues/${issue.id}`,
            {
                method: "PATCH",
                body: JSON.stringify({
                    title: el.editTitle.value.trim(),
                    description: el.editDescription.value,
                    status: el.editStatus.value,
                    priority: el.editPriority.value,
                    assigneeId: assigneeVal ? Number(assigneeVal) : null,
                    unassign,
                    version: issue.version
                })
            }
        );
        replaceIssueInState(updated);
        el.drawerIssueMeta.textContent = `Reporter: ${memberNameById(updated.reporterId)} · v${updated.version}`;
        renderBoard();
        await loadActivity(updated.id);
        showToast("Issue updated", "success");
    } catch {
        // Error toast already shown
    }
});

el.deleteIssueBtn.addEventListener("click", async () => {
    const issue = state.activeIssue;
    if (!issue || !window.confirm(`Delete ${activeProjectKey()}-${issue.issueNumber}? This cannot be undone.`)) return;
    try {
        await apiFetch(`/api/orgs/${state.selectedOrgId}/projects/${state.selectedProjectId}/issues/${issue.id}`, { method: "DELETE" });
        closeDrawer();
        showToast("Issue deleted", "success");
        await loadIssues(true);
    } catch { /* toast shown */ }
});

bootstrapWorkspace();
