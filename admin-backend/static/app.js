const state = {
  token: localStorage.getItem("brajdham_admin_token") || "",
  refreshToken: localStorage.getItem("brajdham_admin_refresh_token") || "",
  recoveryToken: "",
  admin: null,
  permissions: {},
  section: "dashboard",
  search: "",
  users: [],
  courses: [],
  scriptures: [],
  homeConfig: { sections: [], banners: [], daily_message: "" },
  events: [],
  settings: {},
};

const $ = (sel) => document.querySelector(sel);

function showToast(msg) {
  const el = $("#toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(el._timer);
  el._timer = setTimeout(() => el.classList.add("hidden"), 3200);
}

function can(module, action) {
  const list = state.permissions[module] || [];
  return list.includes(action);
}

function escapeHtml(str) {
  return String(str ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

async function tryRefreshSession() {
  if (!state.refreshToken) return false;
  try {
    const res = await fetch("/api/admin/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refresh_token: state.refreshToken }),
    });
    if (!res.ok) return false;
    const data = await res.json();
    state.token = data.token;
    state.refreshToken = data.refresh_token || state.refreshToken;
    state.admin = data.admin;
    state.permissions = data.permissions;
    localStorage.setItem("brajdham_admin_token", state.token);
    localStorage.setItem("brajdham_admin_refresh_token", state.refreshToken);
    return true;
  } catch {
    return false;
  }
}

async function api(path, options = {}, _retried = false) {
  const headers = { ...(options.headers || {}) };
  if (state.token) headers["Authorization"] = `Bearer ${state.token}`;
  if (options.body && !(options.body instanceof FormData)) {
    headers["Content-Type"] = "application/json";
  }
  const res = await fetch(path, { ...options, headers });
  if (res.status === 401 && !options._skipAuthRefresh && !_retried) {
    const refreshed = await tryRefreshSession();
    if (refreshed) {
      return api(path, options, true);
    }
    logoutLocal();
    throw new Error("Session expired. Please sign in again.");
  }
  if (res.status === 401) {
    if (!options._skipAuthRefresh) logoutLocal();
    const err = await res.json().catch(() => ({ detail: "Unauthorized" }));
    throw new Error(err.detail || "Session expired. Please sign in again.");
  }
  if (!res.ok) {
    const rawText = await res.text().catch(() => "");
    let detail = "";
    try {
      const parsed = JSON.parse(rawText);
      detail = parsed.detail || parsed.message || "";
    } catch {
      detail = rawText.slice(0, 220).trim();
    }
    throw new Error(detail || res.statusText || `HTTP ${res.status} error`);
  }
  const contentType = res.headers.get("content-type") || "";
  if (contentType.includes("application/json")) return res.json();
  return res;
}

function openModal(title, html) {
  $("#modal-title").textContent = title;
  $("#modal-body").innerHTML = html;
  $("#modal-backdrop").classList.remove("hidden");
  wirePasswordToggles($("#modal-body"));
}
function closeModal() {
  $("#modal-backdrop").classList.add("hidden");
}

function logoutLocal() {
  state.token = "";
  state.refreshToken = "";
  state.admin = null;
  localStorage.removeItem("brajdham_admin_token");
  localStorage.removeItem("brajdham_admin_refresh_token");
  $("#profile-dropdown")?.classList.add("hidden");
  $("#app-shell").classList.add("hidden");
  $("#login-view").classList.remove("hidden");
}

function showAuthPanel(panel) {
  $("#login-form").classList.toggle("hidden", panel !== "login");
  $("#forgot-form").classList.toggle("hidden", panel !== "forgot");
  $("#reset-form").classList.toggle("hidden", panel !== "reset");
}

function wirePasswordToggles(root = document) {
  root.querySelectorAll("[data-toggle-pass]").forEach((btn) => {
    if (btn._wired) return;
    btn._wired = true;
    btn.addEventListener("click", () => {
      const target = document.getElementById(btn.dataset.togglePass);
      if (!target) return;
      const isPass = target.type === "password";
      target.type = isPass ? "text" : "password";
      btn.textContent = isPass ? "Hide" : "Show";
    });
  });
}

function updateAdminHeader() {
  if (!state.admin) return;
  $("#admin-name-label").textContent = state.admin.full_name;
  $("#admin-role-badge").textContent = state.admin.role;
  const avatarEl = $("#admin-avatar");
  if (state.admin.avatar_url) {
    avatarEl.innerHTML = `<img src="${escapeHtml(state.admin.avatar_url)}" alt="${escapeHtml(state.admin.full_name)}" />`;
  } else {
    const initials = (state.admin.full_name || "A")
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map((p) => p[0].toUpperCase())
      .join("");
    avatarEl.textContent = initials || "A";
  }
  const manageBtn = document.querySelector('[data-profile-action="manage-admins"]');
  if (manageBtn) {
    manageBtn.classList.toggle("hidden", !can("security", "view"));
  }
}

// ---------- Boot & Auth ----------
async function init() {
  const savedTheme = localStorage.getItem("brajdham_theme") || "light";
  document.documentElement.setAttribute("data-theme", savedTheme);

  $("#theme-toggle-btn").addEventListener("click", () => {
    const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
    document.documentElement.setAttribute("data-theme", next);
    localStorage.setItem("brajdham_theme", next);
  });

  $("#sidebar-collapse-btn").addEventListener("click", () => $("#sidebar").classList.toggle("collapsed"));
  $("#mobile-menu-btn").addEventListener("click", () => $("#sidebar").classList.toggle("open"));
  $("#modal-close-btn").addEventListener("click", closeModal);
  $("#modal-backdrop").addEventListener("click", (e) => { if (e.target.id === "modal-backdrop") closeModal(); });
  wirePasswordToggles(document);

  // Profile Dropdown
  $("#profile-menu-btn").addEventListener("click", (e) => {
    e.stopPropagation();
    const dd = $("#profile-dropdown");
    const willOpen = dd.classList.contains("hidden");
    dd.classList.toggle("hidden", !willOpen);
    $("#profile-menu-btn").setAttribute("aria-expanded", String(willOpen));
  });
  document.addEventListener("click", () => {
    $("#profile-dropdown")?.classList.add("hidden");
    $("#profile-menu-btn")?.setAttribute("aria-expanded", "false");
  });
  document.querySelectorAll("[data-profile-action]").forEach((btn) => {
    btn.addEventListener("click", () => {
      $("#profile-dropdown").classList.add("hidden");
      const action = btn.dataset.profileAction;
      if (action === "my-profile") openMyProfileModal();
      else if (action === "edit-profile") openEditProfileModal();
      else if (action === "change-password") openChangePasswordModal();
      else if (action === "manage-admins") openManageAdminsModal();
      else if (action === "logout") doLogout();
    });
  });

  // Auth navigation
  $("#show-forgot-btn").addEventListener("click", () => {
    $("#forgot-error").classList.add("hidden");
    $("#forgot-message").classList.add("hidden");
    showAuthPanel("forgot");
  });
  $("#back-to-login-btn").addEventListener("click", () => showAuthPanel("login"));
  $("#reset-back-login-btn").addEventListener("click", () => showAuthPanel("login"));

  $("#login-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#login-error");
    const btn = $("#login-btn");
    errEl.classList.add("hidden");
    btn.disabled = true;
    btn.textContent = "Signing in...";
    try {
      const data = await api("/api/admin/login", {
        method: "POST",
        _skipAuthRefresh: true,
        body: JSON.stringify({
          email: $("#login-email").value.trim(),
          password: $("#login-password").value,
        }),
      });
      state.token = data.token;
      state.refreshToken = data.refresh_token || "";
      state.admin = data.admin;
      state.permissions = data.permissions;
      localStorage.setItem("brajdham_admin_token", data.token);
      if (state.refreshToken) {
        localStorage.setItem("brajdham_admin_refresh_token", state.refreshToken);
      }
      enterApp();
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = "Sign In to Admin Console";
    }
  });

  $("#forgot-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#forgot-error");
    const msgEl = $("#forgot-message");
    const btn = $("#forgot-btn");
    errEl.classList.add("hidden");
    msgEl.classList.add("hidden");
    btn.disabled = true;
    btn.textContent = "Sending link...";
    try {
      const res = await api("/api/admin/forgot-password", {
        method: "POST",
        _skipAuthRefresh: true,
        body: JSON.stringify({
          email: $("#forgot-email").value.trim(),
          redirect_to: window.location.origin + "/admin",
        }),
      });
      msgEl.textContent = res.message;
      msgEl.classList.remove("hidden");
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = "Send Password Link";
    }
  });

  $("#reset-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#reset-error");
    const okEl = $("#reset-success");
    const btn = $("#reset-btn");
    errEl.classList.add("hidden");
    okEl.classList.add("hidden");
    const p1 = $("#reset-password").value;
    const p2 = $("#reset-password-confirm").value;
    if (p1.length < 8) {
      errEl.textContent = "Password must be at least 8 characters.";
      errEl.classList.remove("hidden");
      return;
    }
    if (p1 !== p2) {
      errEl.textContent = "Passwords do not match.";
      errEl.classList.remove("hidden");
      return;
    }
    btn.disabled = true;
    btn.textContent = "Saving password...";
    try {
      const res = await api("/api/admin/reset-password", {
        method: "POST",
        _skipAuthRefresh: true,
        body: JSON.stringify({
          access_token: state.recoveryToken,
          new_password: p1,
        }),
      });
      okEl.textContent = res.message;
      okEl.classList.remove("hidden");
      history.replaceState(null, "", window.location.pathname);
      setTimeout(() => showAuthPanel("login"), 1600);
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = "Save New Password";
    }
  });

  async function doLogout() {
    await api("/api/admin/logout", { method: "POST", _skipAuthRefresh: true }).catch(() => {});
    logoutLocal();
  }
  $("#logout-btn").addEventListener("click", doLogout);

  document.querySelectorAll(".nav-item[data-section]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.section = btn.dataset.section;
      document.querySelectorAll(".nav-item").forEach((n) => n.classList.remove("active"));
      btn.classList.add("active");
      $("#sidebar").classList.remove("open");
      renderSection();
    });
  });

  $("#global-search").addEventListener("input", (e) => {
    state.search = e.target.value.trim().toLowerCase();
    renderSection();
  });

  // Check if opened via Supabase email recovery / invitation link
  const hashParams = new URLSearchParams(window.location.hash.replace(/^#/, ""));
  const queryParams = new URLSearchParams(window.location.search);
  const urlError = hashParams.get("error_description") || queryParams.get("error_description");
  if (urlError) {
    $("#login-error").textContent = urlError.replaceAll("+", " ");
    $("#login-error").classList.remove("hidden");
  }
  const hashToken = hashParams.get("access_token");
  const hashType = hashParams.get("type");
  if (hashToken && (hashType === "recovery" || hashType === "invite" || hashType === "magiclink")) {
    state.recoveryToken = hashToken;
    showAuthPanel("reset");
    return;
  }
  if (queryParams.get("code")) {
    $("#login-error").textContent = "Please request a new 'Forgot / Set Password?' link so we can open the password setup form directly.";
    $("#login-error").classList.remove("hidden");
  }

  if (state.token) {
    try {
      const me = await api("/api/admin/me");
      state.admin = me.admin;
      state.permissions = me.permissions;
      enterApp();
    } catch {
      logoutLocal();
    }
  }
}

function enterApp() {
  $("#login-view").classList.add("hidden");
  $("#app-shell").classList.remove("hidden");
  updateAdminHeader();
  renderSection();
}

async function renderSection() {
  const area = $("#content-area");
  area.innerHTML = `<div class="card loading-state"><span class="spinner"></span><span>Loading ${escapeHtml(state.section)}...</span></div>`;
  try {
    if (state.section === "dashboard") await renderDashboard();
    else if (state.section === "users") await renderUsers();
    else if (state.section === "courses") await renderCourses();
    else if (state.section === "scriptures") await renderScriptures();
    else if (state.section === "home") await renderHomeManagement();
    else if (state.section === "events") await renderEvents();
    else if (state.section === "sadhana") await renderSadhanaCardsAdmin();
    else if (state.section === "leaderboard") await renderLeaderboardAdmin();
    else if (state.section === "settings") await renderSettings();
    else if (state.section === "security") await renderSecurity();
  } catch (err) {
    area.innerHTML = `<div class="error-banner">${escapeHtml(err.message)}</div>`;
  }
}

// ---------- Profile & Admin Account Modals ----------
function openMyProfileModal() {
  const a = state.admin || {};
  openModal("My Administrator Profile", `
    <div class="stack">
      <div class="row">
        <span class="avatar-circle" style="width:52px;height:52px;font-size:1.1rem">${escapeHtml((a.full_name || "A").slice(0, 2).toUpperCase())}</span>
        <div>
          <strong style="font-size:1.05rem">${escapeHtml(a.full_name)}</strong>
          <div style="color:var(--muted);font-size:0.86rem">${escapeHtml(a.email)}</div>
        </div>
      </div>
      <div class="between" style="padding:10px 0;border-top:1px solid var(--border);border-bottom:1px solid var(--border)">
        <span>Assigned Role</span>
        <span class="badge saffron">${escapeHtml(a.role)}</span>
      </div>
      <div class="row">
        <button class="btn btn-primary btn-sm" onclick="openEditProfileModal()">Edit Profile</button>
        <button class="btn btn-outline btn-sm" onclick="openChangePasswordModal()">Change Password</button>
      </div>
    </div>
  `);
}
window.openMyProfileModal = openMyProfileModal;

function openEditProfileModal() {
  const a = state.admin || {};
  openModal("Edit Administrator Profile", `
    <form id="edit-profile-form" class="stack">
      <label><span>Full Name</span><input name="full_name" value="${escapeHtml(a.full_name)}" required /></label>
      <label><span>Profile Picture URL (Optional)</span><input name="avatar_url" value="${escapeHtml(a.avatar_url || "")}" placeholder="https://..." /></label>
      <button type="submit" class="btn btn-primary">Save Profile</button>
    </form>
  `);
  $("#edit-profile-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    const res = await api("/api/admin/profile", {
      method: "PUT",
      body: JSON.stringify({
        full_name: fd.get("full_name"),
        avatar_url: fd.get("avatar_url"),
      }),
    });
    state.admin = res.admin;
    updateAdminHeader();
    closeModal();
    showToast("Profile updated");
    if (state.section === "dashboard") renderDashboard();
  });
}
window.openEditProfileModal = openEditProfileModal;

function openChangePasswordModal() {
  openModal("Change Password", `
    <form id="change-pass-form" class="stack">
      <label>
        <span>Current Password</span>
        <div class="input-with-action">
          <input type="password" id="cp-old" name="old_password" required />
          <button type="button" class="input-action-btn" data-toggle-pass="cp-old">Show</button>
        </div>
      </label>
      <label>
        <span>New Password</span>
        <div class="input-with-action">
          <input type="password" id="cp-new" name="new_password" minlength="8" placeholder="Minimum 8 characters" required />
          <button type="button" class="input-action-btn" data-toggle-pass="cp-new">Show</button>
        </div>
      </label>
      <label>
        <span>Confirm New Password</span>
        <div class="input-with-action">
          <input type="password" id="cp-confirm" name="confirm_password" minlength="8" required />
          <button type="button" class="input-action-btn" data-toggle-pass="cp-confirm">Show</button>
        </div>
      </label>
      <div id="cp-error" class="error-banner hidden"></div>
      <button type="submit" class="btn btn-primary">Update Password</button>
    </form>
  `);
  $("#change-pass-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#cp-error");
    errEl.classList.add("hidden");
    const fd = new FormData(e.target);
    try {
      await api("/api/admin/change-password", {
        method: "POST",
        body: JSON.stringify(Object.fromEntries(fd.entries())),
      });
      closeModal();
      showToast("Password changed successfully");
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    }
  });
}
window.openChangePasswordModal = openChangePasswordModal;

async function openManageAdminsModal() {
  openModal("Manage Administrator Accounts", `<div class="loading-state"><span class="spinner"></span><span>Loading administrators...</span></div>`);
  try {
    const [admins, rolesData] = await Promise.all([
      api("/api/admin/admins"),
      api("/api/admin/roles"),
    ]);
    const roles = rolesData.roles || [];
    const canCreate = can("security", "create");
    const canEdit = can("security", "edit");
    const canDelete = can("security", "delete");
    $("#modal-body").innerHTML = `
      <div class="stack">
        ${canCreate ? `
          <form id="create-admin-form" class="card stack" style="padding:14px">
            <strong>Add Administrator (Password Setup Link Sent via Email)</strong>
            <div class="grid-2">
              <label><span>Full Name</span><input name="full_name" required placeholder="Devotee Name" /></label>
              <label><span>Email Address</span><input type="email" name="email" required placeholder="admin@example.com" /></label>
            </div>
            <div class="row">
              <label style="flex:1"><span>Role</span>
                <select name="role">${roles.map((r) => `<option value="${escapeHtml(r)}">${escapeHtml(r)}</option>`).join("")}</select>
              </label>
              <button type="submit" class="btn btn-primary btn-sm" style="margin-top:20px">Invite Admin</button>
            </div>
          </form>
        ` : ""}
        <div class="table-wrap">
          <table>
            <thead><tr><th>Name &amp; Email</th><th>Role</th><th>Status</th><th>Actions</th></tr></thead>
            <tbody>
              ${admins.map((a) => `
                <tr>
                  <td><strong>${escapeHtml(a.full_name)}</strong><br><small style="color:var(--muted)">${escapeHtml(a.email)}</small></td>
                  <td>
                    ${canEdit && String(a.id) !== String(state.admin.id) ? `
                      <select onchange="updateAdminAccount('${escapeHtml(a.id)}', { role: this.value })">
                        ${roles.map((r) => `<option ${r === a.role ? "selected" : ""}>${escapeHtml(r)}</option>`).join("")}
                      </select>
                    ` : `<span class="badge saffron">${escapeHtml(a.role)}</span>`}
                  </td>
                  <td><span class="badge ${a.is_active ? "success" : "danger"}">${a.is_active ? "Active" : "Suspended"}</span></td>
                  <td class="row">
                    ${canEdit && String(a.id) !== String(state.admin.id) ? `
                      <button class="btn btn-outline btn-sm" onclick="updateAdminAccount('${escapeHtml(a.id)}', { is_active: ${!a.is_active} })">${a.is_active ? "Suspend" : "Activate"}</button>
                    ` : ""}
                    ${canDelete && String(a.id) !== String(state.admin.id) ? `
                      <button class="btn btn-danger btn-sm" onclick="deleteAdminAccount('${escapeHtml(a.id)}')">Delete</button>
                    ` : ""}
                  </td>
                </tr>
              `).join("")}
            </tbody>
          </table>
        </div>
      </div>
    `;
    const form = $("#create-admin-form");
    if (form) {
      form.addEventListener("submit", async (e) => {
        e.preventDefault();
        const fd = new FormData(e.target);
        try {
          await api("/api/admin/admins", {
            method: "POST",
            body: JSON.stringify({
              ...Object.fromEntries(fd.entries()),
              redirect_to: window.location.origin + "/admin",
            }),
          });
          showToast("Admin created & password setup link sent");
          openManageAdminsModal();
        } catch (err) {
          showToast(err.message);
        }
      });
    }
  } catch (err) {
    $("#modal-body").innerHTML = `<div class="error-banner">${escapeHtml(err.message)}</div>`;
  }
}
window.openManageAdminsModal = openManageAdminsModal;

window.updateAdminAccount = async (id, payload) => {
  try {
    await api(`/api/admin/admins/${id}`, { method: "PATCH", body: JSON.stringify(payload) });
    showToast("Administrator updated");
    openManageAdminsModal();
  } catch (err) {
    showToast(err.message);
  }
};

window.deleteAdminAccount = async (id) => {
  if (!confirm("Delete this administrator account?")) return;
  try {
    await api(`/api/admin/admins/${id}`, { method: "DELETE" });
    showToast("Administrator deleted");
    openManageAdminsModal();
  } catch (err) {
    showToast(err.message);
  }
};

// ---------- 1. Dashboard ----------
async function renderDashboard() {
  const data = await api("/api/admin/dashboard");
  const k = data.kpis;
  const growth = data.user_growth || [];
  const maxGrowth = Math.max(1, ...growth.map((g) => g.count || 0));
  $("#content-area").innerHTML = `
    <div class="welcome-banner">
      <div>
        <h2>Welcome, ${escapeHtml(state.admin?.full_name || "Administrator")}</h2>
        <p>Hare Krishna! Real-time Brajdham Bhakti Centre overview (${escapeHtml(state.admin?.role || "")})</p>
      </div>
      <div class="row">
        <a href="/" target="_blank" rel="noopener" class="btn btn-outline btn-sm" style="text-decoration:none">View Live Site ↗</a>
        <button class="btn btn-primary btn-sm" onclick="switchSection('users')">+ Manage Devotees</button>
        <button class="btn btn-secondary btn-sm" onclick="switchSection('courses')">+ Add Course</button>
        <button class="btn btn-outline btn-sm" onclick="switchSection('events')">+ Create Event</button>
      </div>
    </div>
    <div class="kpi-grid">
      <div class="card kpi-card"><small>Total Registered Users</small><div class="kpi-val">${k.total_users}</div></div>
      <div class="card kpi-card"><small>Active / Inactive Users</small><div class="kpi-val">${k.active_users} / ${k.inactive_users}</div></div>
      <div class="card kpi-card"><small>New Registrations (7d)</small><div class="kpi-val">${k.new_registrations_7d}</div></div>
      <div class="card kpi-card"><small>Courses &amp; Lessons</small><div class="kpi-val">${k.total_courses} / ${k.total_lessons}</div></div>
      <div class="card kpi-card"><small>Enrolments / Completions</small><div class="kpi-val">${k.course_enrolments} / ${k.course_completions}</div></div>
      <div class="card kpi-card"><small>Spiritual Books</small><div class="kpi-val">${k.total_books ?? 0}</div></div>
      <div class="card kpi-card"><small>Published Upcoming Events</small><div class="kpi-val">${k.upcoming_events}</div></div>
    </div>
    <div class="grid-2">
      <div class="card">
        <h3>User Growth (Last 7 Days)</h3>
        ${growth.length === 0 ? "<p>No growth data yet.</p>" : `
          <div class="growth-bars">
            ${growth.map((g) => `
              <div class="growth-col" title="${escapeHtml(g.date)}: ${g.count}">
                <small>${g.count}</small>
                <div class="growth-bar" style="height:${Math.max(8, Math.round((g.count / maxGrowth) * 86))}px"></div>
                <small>${escapeHtml(g.date.slice(5))}</small>
              </div>
            `).join("")}
          </div>
        `}
        <h4 style="margin:18px 0 8px">Spiritual Journey Distribution</h4>
        ${data.journey_breakdown.map((j) => `
          <div class="between" style="padding:7px 0;border-bottom:1px solid var(--border)">
            <span>${escapeHtml(j.spiritual_journey || "Unspecified")}</span>
            <span class="badge saffron">${j.count}</span>
          </div>
        `).join("")}
      </div>
      <div class="card">
        <h3>Recent Administrative Activities</h3>
        ${data.recent_activities.length === 0 ? "<p>No recent activity.</p>" : data.recent_activities.map((a) => `
          <div style="padding:8px 0;border-bottom:1px solid var(--border);font-size:0.85rem">
            <strong>${escapeHtml(a.action)}</strong> ${escapeHtml(a.entity_type)} — ${escapeHtml(a.details)}
            <div style="color:var(--muted);font-size:0.75rem">${escapeHtml(a.admin_email)} • ${escapeHtml(a.created_at)}</div>
          </div>
        `).join("")}
      </div>
    </div>
  `;
}

window.switchSection = (sec) => {
  state.section = sec;
  document.querySelectorAll(".nav-item").forEach((n) => n.classList.toggle("active", n.dataset.section === sec));
  renderSection();
};

// ---------- 2. Users ----------
async function renderUsers() {
  state.users = await api("/api/admin/users");
  const filtered = state.users.filter(u =>
    !state.search || [u.id, u.full_name, u.email, u.mobile_number, u.spiritual_name, u.city].join(" ").toLowerCase().includes(state.search)
  );
  $("#content-area").innerHTML = `
    <div class="between">
      <h2>User Management (${filtered.length})</h2>
      <div class="row">
        ${can("users", "export") ? `<button class="btn btn-outline btn-sm" onclick="downloadUsersCsv()">Export CSV</button>` : ""}
        ${can("users", "create") ? `<button class="btn btn-primary btn-sm" onclick="openUserModal()">+ Add Devotee</button>` : ""}
      </div>
    </div>
    <div class="card table-wrap">
      <table>
        <thead>
          <tr><th>User ID</th><th>Name &amp; Email</th><th>Mobile</th><th>City</th><th>Journey</th><th>Japa</th><th>Status</th><th>Actions</th></tr>
        </thead>
        <tbody>
          ${filtered.map(u => {
            const uid = String(u.id || "");
            const shortId = uid.length > 10 ? uid.slice(0, 8) + "…" : uid;
            return `
            <tr>
              <td>
                <code style="font-size:0.76rem;background:var(--surface-alt);padding:3px 6px;border-radius:6px" title="${escapeHtml(uid)}">${escapeHtml(shortId)}</code>
                <button class="btn btn-ghost btn-sm" style="padding:2px 6px;font-size:0.72rem" onclick="copyText('${escapeHtml(uid)}')">Copy</button>
              </td>
              <td><strong>${escapeHtml(u.full_name)}</strong>${u.email ? `<br><small style="color:var(--muted)">${escapeHtml(u.email)}</small>` : ""}${u.spiritual_name ? `<br><small style="color:var(--primary)">${escapeHtml(u.spiritual_name)}</small>` : ""}</td>
              <td>${escapeHtml(u.mobile_number)}</td>
              <td>${escapeHtml(u.city || "-")}</td>
              <td>${escapeHtml(u.spiritual_journey)}</td>
              <td>${escapeHtml(u.daily_japa_rounds)}</td>
              <td><span class="badge ${u.status === "active" ? "success" : "danger"}">${escapeHtml(u.status)}</span></td>
              <td class="row">
                <button class="btn btn-secondary btn-sm" onclick="openUserDetailsModal('${escapeHtml(uid)}')">Details</button>
                ${can("users", "edit") ? `<button class="btn btn-outline btn-sm" onclick="openUserModal('${escapeHtml(uid)}')">Edit</button>` : ""}
                ${can("users", "edit") ? `<button class="btn btn-ghost btn-sm" onclick="toggleUserStatus('${escapeHtml(uid)}', '${u.status === "active" ? "suspended" : "active"}')">${u.status === "active" ? "Suspend" : "Activate"}</button>` : ""}
                ${can("users", "delete") ? `<button class="btn btn-danger btn-sm" onclick="deleteUser('${escapeHtml(uid)}')">Delete</button>` : ""}
              </td>
            </tr>
          `}).join("")}
        </tbody>
      </table>
    </div>
  `;
}

window.copyText = (txt) => {
  navigator.clipboard?.writeText(txt).then(() => showToast("Copied User ID!")).catch(() => showToast(txt));
};

window.openUserDetailsModal = async (userId) => {
  const u = state.users.find(x => String(x.id) === String(userId)) || {};
  openModal(`Devotee Details: ${u.full_name || userId}`, `<div class="loading-state"><span class="spinner"></span><span>Loading details &amp; sadhana cards...</span></div>`);
  let cards = [];
  let cardsError = "";
  try {
    cards = await api(`/api/admin/sadhana-cards?user_id=${encodeURIComponent(userId)}`);
  } catch (err) {
    cardsError = err.message || "Could not load progress cards.";
  }
  $("#modal-body").innerHTML = `
    <div class="stack">
      <div class="card" style="padding:14px">
        <div class="between">
          <strong>User ID (UUID)</strong>
          <button class="btn btn-ghost btn-sm" onclick="copyText('${escapeHtml(u.id || userId)}')">Copy ID</button>
        </div>
        <code style="word-break:break-all;font-size:0.82rem;color:var(--primary)">${escapeHtml(u.id || userId)}</code>
      </div>
      <div class="grid-2" style="gap:10px;font-size:0.88rem">
        <div><strong>Full Name:</strong> ${escapeHtml(u.full_name || "-")}</div>
        <div><strong>Email:</strong> ${escapeHtml(u.email || "-")}</div>
        <div><strong>Mobile:</strong> ${escapeHtml(u.mobile_number || "-")}</div>
        <div><strong>City / State:</strong> ${escapeHtml(u.city || "-")} ${u.state ? `, ${escapeHtml(u.state)}` : ""}</div>
        <div><strong>Spiritual Name:</strong> ${escapeHtml(u.spiritual_name || "-")}</div>
        <div><strong>Journey:</strong> ${escapeHtml(u.spiritual_journey || "-")}</div>
        <div><strong>Daily Japa:</strong> ${escapeHtml(u.daily_japa_rounds || "-")}</div>
        <div><strong>Mentor:</strong> ${escapeHtml(u.mentor_name || "-")}</div>
        <div><strong>Language:</strong> ${escapeHtml(u.preferred_language || "-")}</div>
        <div><strong>Status:</strong> <span class="badge ${u.status === "active" ? "success" : "danger"}">${escapeHtml(u.status || "active")}</span></div>
      </div>
      <div style="border-top:1px solid var(--border);padding-top:12px">
        <strong>Sadhana Progress Cards (${cards.length} days submitted)</strong>
        ${cardsError ? `<div class="error-banner" style="margin-top:8px">${escapeHtml(cardsError)}</div>` : cards.length === 0 ? `<p style="color:var(--muted);font-size:0.85rem">No progress cards submitted yet.</p>` : `
          <div class="table-wrap" style="margin-top:8px">
            <table>
              <thead><tr><th>Date</th><th>Score</th><th>Actions</th></tr></thead>
              <tbody>
                ${cards.map(c => `
                  <tr>
                    <td>${escapeHtml(c.entry_date)}</td>
                    <td><span class="badge success">${c.total_score} / 65</span></td>
                    <td class="row">
                      <button class="btn btn-outline btn-sm" onclick="openSadhanaEditModal(${c.id})">Edit</button>
                      <button class="btn btn-danger btn-sm" onclick="deleteSadhanaCard(${c.id})">Delete</button>
                    </td>
                  </tr>
                `).join("")}
              </tbody>
            </table>
          </div>
        `}
      </div>
    </div>
  `;
};

const SPC_ADMIN_FIELDS = [
  ["get_up", "Get up (0-5)"],
  ["prev_sleep", "Prev Sleep (0-5)"],
  ["day_sleep", "Day Sleep (0-5)"],
  ["taking_bath", "Taking Bath (0 or 5)"],
  ["japa_attendance", "Japa Attendance (0 or 5)"],
  ["rounds_by_730", "Rounds by 7:30am (0-5)"],
  ["total_rounds", "Total Rounds (0-5)"],
  ["completion_16_time", "16 Rounds Time (0-5)"],
  ["book_reading", "Book Reading (0-5)"],
  ["lecture_hearing", "Lecture Hearing (0-5)"],
  ["self_study", "Self Study/Job (0-5)"],
  ["same_day_filled", "Same Day Filled (0 or 5)"],
  ["ramayan_9pm", "9PM Ramayan (0 or 5)"],
];

async function renderSadhanaCardsAdmin() {
  state.sadhanaCards = await api("/api/admin/sadhana-cards");
  const filtered = state.sadhanaCards.filter(c =>
    !state.search || [c.user_id, c.devotee_name, c.devotee_mobile, c.entry_date].join(" ").toLowerCase().includes(state.search)
  );
  $("#content-area").innerHTML = `
    <div class="between">
      <div><h2>Daily Sadhana Progress Cards (${filtered.length})</h2><small style="color:var(--muted)">View, edit, or delete submitted devotee progress cards</small></div>
    </div>
    <div class="card table-wrap">
      <table>
        <thead><tr><th>Date</th><th>Devotee</th><th>User ID</th><th>Score</th><th>Actions</th></tr></thead>
        <tbody>
          ${filtered.length === 0 ? `<tr><td colspan="5" style="text-align:center;color:var(--muted)">No progress cards submitted yet.</td></tr>` : filtered.map(c => `
            <tr>
              <td><strong>${escapeHtml(c.entry_date)}</strong></td>
              <td>${escapeHtml(c.devotee_name || "Devotee")}${c.devotee_mobile ? `<br><small style="color:var(--muted)">${escapeHtml(c.devotee_mobile)}</small>` : ""}</td>
              <td><code style="font-size:0.74rem">${escapeHtml(String(c.user_id || "").slice(0, 8))}…</code></td>
              <td><span class="badge success">${c.total_score} / 65</span></td>
              <td class="row">
                <button class="btn btn-outline btn-sm" onclick="openSadhanaEditModal(${c.id})">Edit Scores</button>
                <button class="btn btn-danger btn-sm" onclick="deleteSadhanaCard(${c.id})">Delete</button>
              </td>
            </tr>
          `).join("")}
        </tbody>
      </table>
    </div>
  `;
}

window.openSadhanaEditModal = (cardId) => {
  const c = (state.sadhanaCards || []).find(x => String(x.id) === String(cardId));
  if (!c) {
    renderSadhanaCardsAdmin();
    return;
  }
  openModal(`Edit Sadhana Card: ${c.entry_date}`, `
    <form id="edit-spc-form" class="stack">
      <div class="grid-2">
        ${SPC_ADMIN_FIELDS.map(([key, label]) => `
          <label><span>${label}</span><input type="number" name="${key}" value="${c[key] ?? 0}" min="0" max="5" required /></label>
        `).join("")}
      </div>
      <input type="hidden" name="entry_date" value="${escapeHtml(c.entry_date)}" />
      <button type="submit" class="btn btn-primary">Save Updated Scores</button>
    </form>
  `);
  $("#edit-spc-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    const payload = {};
    for (const [k, v] of fd.entries()) payload[k] = k === "entry_date" ? v : Number(v);
    try {
      await api(`/api/admin/sadhana-cards/${cardId}`, { method: "PUT", body: JSON.stringify(payload) });
      closeModal();
      showToast("Sadhana progress card updated!");
      if (state.section === "sadhana") renderSadhanaCardsAdmin();
    } catch (err) {
      showToast(err.message);
    }
  });
};

window.deleteSadhanaCard = async (cardId) => {
  if (!confirm("Delete this progress card? (This lets the devotee re-submit for this date.)")) return;
  await api(`/api/admin/sadhana-cards/${cardId}`, { method: "DELETE" });
  closeModal();
  showToast("Progress card deleted");
  if (state.section === "sadhana") renderSadhanaCardsAdmin();
};

async function renderLeaderboardAdmin() {
  const data = await api("/api/admin/leaderboard?year=2026");
  state.leaderboardAdmin = data.entries || [];
  const filtered = state.leaderboardAdmin.filter(e =>
    !state.search || String(e.devotee_name || "").toLowerCase().includes(state.search)
  );
  $("#content-area").innerHTML = `
    <div class="between">
      <div><h2>2026 Leaderboard Management (${filtered.length})</h2><small style="color:var(--muted)">Add, update, or remove devotee annual scores</small></div>
      <button class="btn btn-primary btn-sm" onclick="openLeaderboardModal()">+ Add Entry</button>
    </div>
    <div class="card table-wrap">
      <table>
        <thead><tr><th>Rank</th><th>Devotee Name</th><th>Total Score</th><th>Annual %</th><th>Recorded Days</th><th>Actions</th></tr></thead>
        <tbody>
          ${filtered.map(e => `
            <tr>
              <td><strong>#${e.rank}</strong></td>
              <td>${escapeHtml(e.devotee_name)}</td>
              <td>${e.total_score}</td>
              <td>${Number(e.annual_percentage || 0).toFixed(2)}%</td>
              <td>${e.recorded_days} / ${e.total_days}</td>
              <td class="row">
                <button class="btn btn-outline btn-sm" onclick="openLeaderboardModal(${e.id})">Edit</button>
                <button class="btn btn-danger btn-sm" onclick="deleteLeaderboardEntry(${e.id})">Delete</button>
              </td>
            </tr>
          `).join("")}
        </tbody>
      </table>
    </div>
  `;
}

window.openLeaderboardModal = (id = null) => {
  const e = id ? ((state.leaderboardAdmin || []).find(x => String(x.id) === String(id)) || {}) : {};
  openModal(id ? "Edit Leaderboard Entry" : "Add Leaderboard Entry", `
    <form id="lb-admin-form" class="stack">
      <label><span>Devotee Name *</span><input name="devotee_name" value="${escapeHtml(e.devotee_name || "")}" required /></label>
      <div class="grid-2">
        <label><span>Total Score *</span><input type="number" name="total_score" value="${e.total_score ?? 0}" required /></label>
        <label><span>Recorded Days *</span><input type="number" name="recorded_days" value="${e.recorded_days ?? 0}" required /></label>
      </div>
      <div class="grid-2">
        <label><span>Year</span><input type="number" name="year" value="${e.year ?? 2026}" required /></label>
        <label><span>Total Days</span><input type="number" name="total_days" value="${e.total_days ?? 365}" required /></label>
      </div>
      <label><span>Avatar URL (Optional)</span><input name="avatar_url" value="${escapeHtml(e.avatar_url || "")}" placeholder="/static/avatars/..." /></label>
      <button type="submit" class="btn btn-primary">${id ? "Update Entry" : "Add Entry"}</button>
    </form>
  `);
  $("#lb-admin-form").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const fd = new FormData(ev.target);
    const payload = {
      year: Number(fd.get("year") || 2026),
      devotee_name: fd.get("devotee_name"),
      total_score: Number(fd.get("total_score") || 0),
      recorded_days: Number(fd.get("recorded_days") || 0),
      total_days: Number(fd.get("total_days") || 365),
      avatar_url: fd.get("avatar_url") || "",
    };
    if (id) await api(`/api/admin/leaderboard/${id}`, { method: "PUT", body: JSON.stringify(payload) });
    else await api("/api/admin/leaderboard", { method: "POST", body: JSON.stringify(payload) });
    closeModal();
    showToast("Leaderboard updated!");
    renderLeaderboardAdmin();
  });
};

window.deleteLeaderboardEntry = async (id) => {
  if (!confirm("Delete this leaderboard entry?")) return;
  await api(`/api/admin/leaderboard/${id}`, { method: "DELETE" });
  showToast("Entry deleted");
  renderLeaderboardAdmin();
};

window.downloadUsersCsv = async () => {
  const res = await api("/api/admin/users/export/csv");
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url; a.download = "brajdham_devotees.csv"; a.click();
  URL.revokeObjectURL(url);
  showToast("Exported devotees CSV");
};

window.openUserModal = (id = null) => {
  const u = id ? (state.users.find(x => String(x.id) === String(id)) || {}) : {};
  openModal(id ? "Edit Devotee" : "Add Devotee", `
    <form id="user-form" class="stack">
      <label><span>Full Name *</span><input id="u-name" value="${u.full_name || ""}" required /></label>
      <label><span>Mobile Number *</span><input id="u-mobile" value="${u.mobile_number || ""}" required /></label>
      <label><span>Spiritual Name</span><input id="u-spiritual" value="${u.spiritual_name || ""}" /></label>
      <label><span>City</span><input id="u-city" value="${u.city || ""}" /></label>
      <label><span>Spiritual Journey</span>
        <select id="u-journey">
          ${["New to spirituality","Interested in Krishna consciousness","Practising devotee","Initiated devotee"].map(j => `<option ${u.spiritual_journey === j ? "selected" : ""}>${j}</option>`).join("")}
        </select>
      </label>
      <label><span>Daily Japa Rounds</span><input id="u-japa" value="${u.daily_japa_rounds || "4 rounds"}" /></label>
      <label><span>Assigned Spiritual Mentor</span><input id="u-mentor" value="${u.mentor_name || ""}" /></label>
      <button type="submit" class="btn btn-primary">${id ? "Save Changes" : "Create Devotee"}</button>
    </form>
  `);
  $("#user-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const payload = {
      full_name: $("#u-name").value,
      mobile_number: $("#u-mobile").value,
      spiritual_name: $("#u-spiritual").value,
      city: $("#u-city").value,
      spiritual_journey: $("#u-journey").value,
      daily_japa_rounds: $("#u-japa").value,
      preferred_language: u.preferred_language || "English",
      status: u.status || "active",
      mentor_name: $("#u-mentor").value,
      sadhana_consent: true,
    };
    await api(id ? `/api/admin/users/${id}` : "/api/admin/users", {
      method: id ? "PUT" : "POST",
      body: JSON.stringify(payload),
    });
    closeModal();
    showToast(id ? "Devotee updated" : "Devotee added");
    renderUsers();
  });
};

window.toggleUserStatus = async (id, status) => {
  await api(`/api/admin/users/${id}/status`, { method: "PATCH", body: JSON.stringify({ status }) });
  showToast(`User status updated to ${status}`);
  renderUsers();
};

window.deleteUser = async (id) => {
  if (!confirm("Delete this devotee account permanently?")) return;
  await api(`/api/admin/users/${id}`, { method: "DELETE" });
  showToast("Devotee deleted");
  renderUsers();
};

// ---------- 3. Courses ----------
async function renderCourses() {
  state.courses = await api("/api/admin/courses");
  const filtered = state.courses.filter(c => !state.search || c.title.toLowerCase().includes(state.search));
  $("#content-area").innerHTML = `
    <div class="between">
      <h2>Course Management (${filtered.length})</h2>
      ${can("courses", "create") ? `<button class="btn btn-primary btn-sm" onclick="openCourseModal()">+ Create Course</button>` : ""}
    </div>
    ${filtered.map(c => `
      <div class="card">
        <div class="between">
          <div>
            <h3 style="margin:0">${c.title}</h3>
            <small style="color:var(--muted)">${c.category} • ${c.level} • ${c.access_type} • ${c.enrolments_count} enrolments</small>
          </div>
          <div class="row">
            <span class="badge ${c.status === "Published" ? "success" : "saffron"}">${c.status}</span>
            ${can("courses", "edit") ? `<button class="btn btn-outline btn-sm" onclick="openLessonModal(${c.id})">+ Add Lesson</button>` : ""}
            ${can("courses", "delete") ? `<button class="btn btn-danger btn-sm" onclick="deleteCourse(${c.id})">Delete</button>` : ""}
          </div>
        </div>
        <p style="font-size:0.88rem;color:var(--muted)">${c.description}</p>
        <div class="lesson-list" data-course-id="${c.id}">
          ${c.lessons.map(l => `
            <div class="drag-item" draggable="true" data-lesson-id="${l.id}">
              <div><strong>☰ ${l.title}</strong> <small class="badge">${l.media_type} • ${l.duration_minutes}m</small></div>
              ${can("courses", "delete") ? `<button class="btn btn-ghost btn-sm" onclick="deleteLesson(${l.id})">Remove</button>` : ""}
            </div>
          `).join("")}
        </div>
      </div>
    `).join("")}
  `;
  enableDragList(".lesson-list", async (container) => {
    const courseId = container.dataset.courseId;
    const orderedIds = [...container.querySelectorAll(".drag-item")].map(el => Number(el.dataset.lessonId));
    await api(`/api/admin/courses/${courseId}/lessons/reorder`, {
      method: "PATCH",
      body: JSON.stringify({ ordered_ids: orderedIds }),
    });
    showToast("Lesson order saved");
  });
}

window.openCourseModal = () => {
  openModal("Create Course", `
    <form id="course-form" class="stack">
      <label><span>Course Title *</span><input id="c-title" required /></label>
      <label><span>Category *</span><input id="c-cat" value="Bhagavad Gita" required /></label>
      <label><span>Level</span><select id="c-level"><option>Beginner</option><option>Intermediate</option><option>Advanced</option></select></label>
      <label><span>Access Type</span><select id="c-access"><option>Free</option><option>Enrolment</option><option>Restricted</option></select></label>
      <label><span>Status</span><select id="c-status"><option>Published</option><option>Draft</option><option>Scheduled</option></select></label>
      <label><span>Description</span><textarea id="c-desc" rows="3"></textarea></label>
      <button type="submit" class="btn btn-primary">Create Course</button>
    </form>
  `);
  $("#course-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    await api("/api/admin/courses", {
      method: "POST",
      body: JSON.stringify({
        title: $("#c-title").value, category: $("#c-cat").value, level: $("#c-level").value,
        access_type: $("#c-access").value, status: $("#c-status").value, description: $("#c-desc").value,
      }),
    });
    closeModal(); showToast("Course created"); renderCourses();
  });
};

window.openLessonModal = (courseId) => {
  openModal("Add Lesson", `
    <form id="lesson-form" class="stack">
      <label><span>Lesson Title *</span><input id="l-title" required /></label>
      <label><span>Media Type</span><select id="l-type"><option>Video</option><option>Audio</option><option>PDF</option><option>Image</option></select></label>
      <label><span>Media / YouTube URL</span><input id="l-url" placeholder="https://..." /></label>
      <label><span>Duration (minutes)</span><input type="number" id="l-dur" value="20" /></label>
      <label><span>Description</span><textarea id="l-desc" rows="2"></textarea></label>
      <button type="submit" class="btn btn-primary">Add Lesson</button>
    </form>
  `);
  $("#lesson-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    await api(`/api/admin/courses/${courseId}/lessons`, {
      method: "POST",
      body: JSON.stringify({
        title: $("#l-title").value, media_type: $("#l-type").value, media_url: $("#l-url").value,
        duration_minutes: Number($("#l-dur").value || 15), description: $("#l-desc").value,
      }),
    });
    closeModal(); showToast("Lesson added"); renderCourses();
  });
};

window.deleteCourse = async (id) => {
  if (!confirm("Delete this course and all its lessons?")) return;
  await api(`/api/admin/courses/${id}`, { method: "DELETE" });
  showToast("Course deleted"); renderCourses();
};
window.deleteLesson = async (id) => {
  await api(`/api/admin/lessons/${id}`, { method: "DELETE" });
  showToast("Lesson removed"); renderCourses();
};

// ---------- 4. Scriptures ----------
async function renderScriptures() {
  state.scriptures = await api("/api/admin/scriptures");
  const filtered = state.scriptures.filter(s => !state.search || [s.reference, s.translation].join(" ").toLowerCase().includes(state.search));
  $("#content-area").innerHTML = `
    <div class="between">
      <h2>Scripture Management (${filtered.length})</h2>
      ${can("scriptures", "create") ? `<button class="btn btn-primary btn-sm" onclick="openScriptureModal()">+ Add Verse</button>` : ""}
    </div>
    ${filtered.map(s => `
      <div class="card">
        <div class="between">
          <div>
            <strong>${s.reference}</strong> <span class="badge">${s.scripture_type} • ${s.language}</span>
            ${s.is_verse_of_the_day ? `<span class="badge success">Verse of the Day</span>` : ""}
          </div>
          <div class="row">
            ${!s.is_verse_of_the_day && can("scriptures", "publish") ? `<button class="btn btn-secondary btn-sm" onclick="setVerseOfDay(${s.id})">Set Verse of Day</button>` : ""}
            ${can("scriptures", "delete") ? `<button class="btn btn-danger btn-sm" onclick="deleteScripture(${s.id})">Delete</button>` : ""}
          </div>
        </div>
        <p style="color:var(--primary);font-weight:600;white-space:pre-line">${s.sanskrit}</p>
        <p style="font-style:italic;color:var(--muted);font-size:0.86rem;white-space:pre-line">${s.transliteration}</p>
        <p><strong>Translation:</strong> ${s.translation}</p>
        <p style="font-size:0.85rem;color:var(--muted)"><strong>Purport:</strong> ${s.purport}</p>
      </div>
    `).join("")}
  `;
}

window.openScriptureModal = () => {
  openModal("Add Scripture Verse", `
    <form id="scr-form" class="stack">
      <label><span>Scripture</span><select id="s-type"><option>Bhagavad Gita</option><option>Srimad Bhagavatam</option></select></label>
      <label><span>Reference *</span><input id="s-ref" placeholder="Bhagavad Gita 2.13" required /></label>
      <label><span>Language</span><select id="s-lang"><option>English</option><option>Hindi</option><option>Bengali</option></select></label>
      <label><span>Sanskrit Text *</span><textarea id="s-san" rows="2" required></textarea></label>
      <label><span>Transliteration *</span><textarea id="s-trn" rows="2" required></textarea></label>
      <label><span>Translation *</span><textarea id="s-eng" rows="2" required></textarea></label>
      <label><span>Purport *</span><textarea id="s-pur" rows="3" required></textarea></label>
      <button type="submit" class="btn btn-primary">Save Verse</button>
    </form>
  `);
  $("#scr-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    await api("/api/admin/scriptures", {
      method: "POST",
      body: JSON.stringify({
        scripture_type: $("#s-type").value, reference: $("#s-ref").value, language: $("#s-lang").value,
        sanskrit: $("#s-san").value, transliteration: $("#s-trn").value,
        translation: $("#s-eng").value, purport: $("#s-pur").value,
      }),
    });
    closeModal(); showToast("Verse saved"); renderScriptures();
  });
};

window.setVerseOfDay = async (id) => {
  await api(`/api/admin/scriptures/${id}/set-verse-of-day`, { method: "POST" });
  showToast("Verse of the Day updated for mobile app"); renderScriptures();
};
window.deleteScripture = async (id) => {
  if (!confirm("Delete this verse?")) return;
  await api(`/api/admin/scriptures/${id}`, { method: "DELETE" });
  showToast("Verse deleted"); renderScriptures();
};

// ---------- 5. Home Page Management ----------
async function renderHomeManagement() {
  state.homeConfig = await api("/api/admin/home-config");
  $("#content-area").innerHTML = `
    <div class="between">
      <h2>Home Page Management</h2>
      <button class="btn btn-primary btn-sm" onclick="saveHomeLayout()">Publish Home Changes</button>
    </div>
    <div class="grid-2">
      <div class="card stack">
        <h3>Daily Spiritual Message</h3>
        <textarea id="home-daily-msg" rows="3">${state.homeConfig.daily_message || ""}</textarea>
        <h3>Sections Order & Visibility (Drag to Reorder)</h3>
        <div id="home-sections-list">
          ${state.homeConfig.sections.map(s => `
            <div class="drag-item" draggable="true" data-section-id="${s.id}">
              <span>☰ <strong>${s.title}</strong></span>
              <label class="row" style="width:auto;margin:0">
                <input type="checkbox" class="sec-visible" style="width:auto" ${s.is_visible ? "checked" : ""} /> Visible
              </label>
            </div>
          `).join("")}
        </div>
      </div>
      <div class="card stack">
        <div class="between">
          <h3>Darshan & Banner Sliders</h3>
          <button class="btn btn-outline btn-sm" onclick="openBannerModal()">+ Add Banner</button>
        </div>
        ${state.homeConfig.banners.map(b => `
          <div class="between" style="padding:10px;border:1px solid var(--border);border-radius:10px">
            <div><strong>${b.title}</strong><br><small style="color:var(--muted)">${b.subtitle} • ${b.arati_time}</small></div>
            <button class="btn btn-danger btn-sm" onclick="deleteBanner(${b.id})">Delete</button>
          </div>
        `).join("")}
      </div>
    </div>
  `;
  enableDragList("#home-sections-list", () => {});
}

window.saveHomeLayout = async () => {
  const items = [...document.querySelectorAll("#home-sections-list .drag-item")].map((el, idx) => ({
    id: Number(el.dataset.sectionId),
    is_visible: el.querySelector(".sec-visible").checked,
    position: idx,
  }));
  await api("/api/admin/home-sections/reorder", {
    method: "PATCH",
    body: JSON.stringify({ sections: items, daily_message: $("#home-daily-msg").value }),
  });
  showToast("Home Page configuration published to mobile app");
};

window.openBannerModal = () => {
  openModal("Add Home Banner", `
    <form id="banner-form" class="stack">
      <label><span>Title *</span><input id="b-title" required /></label>
      <label><span>Subtitle *</span><input id="b-sub" required /></label>
      <label><span>Arati / Schedule Label</span><input id="b-time" placeholder="7:15 AM • Today" /></label>
      <button type="submit" class="btn btn-primary">Add Banner</button>
    </form>
  `);
  $("#banner-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    await api("/api/admin/home-banners", {
      method: "POST",
      body: JSON.stringify({ title: $("#b-title").value, subtitle: $("#b-sub").value, arati_time: $("#b-time").value }),
    });
    closeModal(); showToast("Banner added"); renderHomeManagement();
  });
};

window.deleteBanner = async (id) => {
  await api(`/api/admin/home-banners/${id}`, { method: "DELETE" });
  showToast("Banner removed"); renderHomeManagement();
};

// ---------- 6. Events ----------
async function renderEvents() {
  state.events = await api("/api/admin/events");
  $("#content-area").innerHTML = `
    <div class="between">
      <h2>Event & Festival Management (${state.events.length})</h2>
      ${can("events", "create") ? `<button class="btn btn-primary btn-sm" onclick="openEventModal()">+ Create Event</button>` : ""}
    </div>
    ${state.events.map(ev => `
      <div class="card">
        <div class="between">
          <div>
            <strong>${ev.title}</strong> <span class="badge saffron">${ev.event_type}</span>
            <div style="font-size:0.85rem;color:var(--muted)">${ev.event_date} • ${ev.event_time} • ${ev.location}</div>
          </div>
          <div class="row">
            <span class="badge">${ev.participants_count} registered</span>
            <button class="btn btn-outline btn-sm" onclick="viewEventParticipants(${ev.id}, '${ev.title.replace(/'/g, "")}')">Participants</button>
            <button class="btn btn-secondary btn-sm" onclick="viewEventQr(${ev.id}, '${ev.title.replace(/'/g, "")}')">QR Code</button>
            ${can("events", "delete") ? `<button class="btn btn-danger btn-sm" onclick="deleteEvent(${ev.id})">Delete</button>` : ""}
          </div>
        </div>
        <p style="font-size:0.86rem;margin-bottom:0">${ev.description}</p>
      </div>
    `).join("")}
  `;
}

window.openEventModal = () => {
  openModal("Create Event / Ekadashi", `
    <form id="ev-form" class="stack">
      <label><span>Title *</span><input id="e-title" required /></label>
      <label><span>Type</span><select id="e-type"><option>Program</option><option>Festival</option><option>Ekadashi</option></select></label>
      <label><span>Date *</span><input type="date" id="e-date" required /></label>
      <label><span>Time *</span><input id="e-time" value="6:00 PM" required /></label>
      <label><span>Location *</span><input id="e-loc" value="Main Temple Hall, Brajdham Bhakti Centre" required /></label>
      <label><span>Description *</span><textarea id="e-desc" rows="3" required></textarea></label>
      <button type="submit" class="btn btn-primary">Publish Event</button>
    </form>
  `);
  $("#ev-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    await api("/api/admin/events", {
      method: "POST",
      body: JSON.stringify({
        title: $("#e-title").value, event_type: $("#e-type").value, event_date: $("#e-date").value,
        event_time: $("#e-time").value, location: $("#e-loc").value, description: $("#e-desc").value,
      }),
    });
    closeModal(); showToast("Event published"); renderEvents();
  });
};

window.viewEventParticipants = async (eventId, title) => {
  const list = await api(`/api/admin/events/${eventId}/participants`);
  openModal(`Participants — ${title}`, `
    <div class="stack">
      ${can("events", "export") ? `<button class="btn btn-outline btn-sm" onclick="exportEventCsv(${eventId})">Export CSV</button>` : ""}
      ${list.length === 0 ? "<p>No participants yet.</p>" : list.map(p => `
        <div class="between" style="padding:8px 0;border-bottom:1px solid var(--border)">
          <div><strong>${p.devotee_name}</strong><br><small>${p.mobile_number}</small></div>
          <label class="row" style="width:auto"><input type="checkbox" style="width:auto" ${p.attended ? "checked" : ""} onchange="toggleAttended(${p.id}, this.checked)" /> Attended</label>
        </div>
      `).join("")}
    </div>
  `);
};

window.toggleAttended = async (regId, attended) => {
  await api(`/api/admin/events/registrations/${regId}/attendance`, { method: "PATCH", body: JSON.stringify({ attended }) });
  showToast("Attendance updated");
};

window.exportEventCsv = async (eventId) => {
  const res = await api(`/api/admin/events/${eventId}/participants/csv`);
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url; a.download = `event_${eventId}_participants.csv`; a.click();
  URL.revokeObjectURL(url);
};

window.viewEventQr = async (eventId, title) => {
  const res = await api(`/api/admin/events/${eventId}/qr`);
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  openModal(`Event Check-in QR — ${title}`, `<div style="text-align:center"><img src="${url}" style="max-width:240px;border-radius:12px" /></div>`);
};

window.deleteEvent = async (id) => {
  if (!confirm("Delete this event?")) return;
  await api(`/api/admin/events/${id}`, { method: "DELETE" });
  showToast("Event deleted"); renderEvents();
};

// ---------- 7. Settings ----------
async function renderSettings() {
  state.settings = await api("/api/admin/settings");
  const s = state.settings;
  $("#content-area").innerHTML = `
    <h2>Application Settings</h2>
    <form id="settings-form" class="card stack">
      <div class="grid-2">
        <label><span>App Name</span><input id="st-name" value="${s.app_name || ""}" /></label>
        <label><span>App Version</span><input id="st-ver" value="${s.app_version || "1.0.0"}" /></label>
        <label><span>Primary Theme Color</span><input id="st-color" value="${s.primary_color || "#C75B12"}" /></label>
        <label><span>Contact Email</span><input id="st-email" value="${s.contact_email || ""}" /></label>
        <label><span>Contact Phone</span><input id="st-phone" value="${s.contact_phone || ""}" /></label>
        <label><span>Maintenance Mode</span><select id="st-maint"><option value="false" ${s.maintenance_mode === "false" ? "selected" : ""}>Disabled</option><option value="true" ${s.maintenance_mode === "true" ? "selected" : ""}>Enabled</option></select></label>
      </div>
      <label><span>Supported Languages (comma-separated)</span><input id="st-langs" value="${s.supported_languages || ""}" /></label>
      <label><span>Privacy Policy</span><textarea id="st-priv" rows="2">${s.privacy_policy || ""}</textarea></label>
      <label><span>Terms & Conditions</span><textarea id="st-terms" rows="2">${s.terms_conditions || ""}</textarea></label>
      <button type="submit" class="btn btn-primary">Save Settings</button>
    </form>
  `;
  $("#settings-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    await api("/api/admin/settings", {
      method: "PUT",
      body: JSON.stringify({
        settings: {
          app_name: $("#st-name").value,
          app_version: $("#st-ver").value,
          primary_color: $("#st-color").value,
          contact_email: $("#st-email").value,
          contact_phone: $("#st-phone").value,
          maintenance_mode: $("#st-maint").value,
          supported_languages: $("#st-langs").value,
          privacy_policy: $("#st-priv").value,
          terms_conditions: $("#st-terms").value,
        },
      }),
    });
    showToast("Application settings saved");
  });
}

// ---------- 8. RBAC & Audit Logs ----------
async function renderSecurity() {
  const rolesData = await api("/api/admin/roles");
  let logs = [];
  if (can("security", "view")) {
    logs = await api("/api/admin/audit-logs");
  }
  $("#content-area").innerHTML = `
    <h2>RBAC Roles & Audit Logs</h2>
    <div class="card table-wrap">
      <h3>Role Permissions Matrix</h3>
      <table>
        <thead><tr><th>Role</th><th>Modules & Allowed Actions</th></tr></thead>
        <tbody>
          ${rolesData.roles.map(r => `
            <tr>
              <td><strong>${r}</strong></td>
              <td>${Object.entries(rolesData.permissions[r] || {}).map(([m, acts]) => `<span class="badge" style="margin:2px">${m}: ${acts.join(", ")}</span>`).join("")}</td>
            </tr>
          `).join("")}
        </tbody>
      </table>
    </div>
    <div class="card table-wrap">
      <h3>Audit Logs</h3>
      <table>
        <thead><tr><th>Time</th><th>Admin</th><th>Role</th><th>Action</th><th>Entity</th><th>Details</th></tr></thead>
        <tbody>
          ${logs.map(l => `<tr><td>${l.created_at}</td><td>${l.admin_email}</td><td>${l.role}</td><td><span class="badge saffron">${l.action}</span></td><td>${l.entity_type}</td><td>${l.details}</td></tr>`).join("")}
        </tbody>
      </table>
    </div>
  `;
}

// ---------- Drag-and-Drop Helper ----------
function enableDragList(selector, onDropComplete) {
  document.querySelectorAll(selector).forEach((container) => {
    let dragged = null;
    container.addEventListener("dragstart", (e) => {
      dragged = e.target.closest(".drag-item");
      if (dragged) dragged.classList.add("dragging");
    });
    container.addEventListener("dragend", () => {
      if (dragged) dragged.classList.remove("dragging");
      dragged = null;
      onDropComplete(container);
    });
    container.addEventListener("dragover", (e) => {
      e.preventDefault();
      const target = e.target.closest(".drag-item");
      if (!dragged || !target || target === dragged) return;
      const rect = target.getBoundingClientRect();
      const after = e.clientY > rect.top + rect.height / 2;
      container.insertBefore(dragged, after ? target.nextSibling : target);
    });
  });
}

init();
