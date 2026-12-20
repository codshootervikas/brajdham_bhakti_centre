const state = {
  token: localStorage.getItem("brajdham_admin_token") || "",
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
  el._timer = setTimeout(() => el.classList.add("hidden"), 3000);
}

function can(module, action) {
  const list = state.permissions[module] || [];
  return list.includes(action);
}

async function api(path, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (state.token) headers["Authorization"] = `Bearer ${state.token}`;
  if (options.body && !(options.body instanceof FormData)) {
    headers["Content-Type"] = "application/json";
  }
  const res = await fetch(path, { ...options, headers });
  if (res.status === 401) {
    logoutLocal();
    throw new Error("Session expired. Please sign in again.");
  }
  if (!res.ok) {
    const err = await res.json().catch(() => ({ detail: res.statusText }));
    throw new Error(err.detail || "Request failed");
  }
  const contentType = res.headers.get("content-type") || "";
  if (contentType.includes("application/json")) return res.json();
  return res;
}

function openModal(title, html) {
  $("#modal-title").textContent = title;
  $("#modal-body").innerHTML = html;
  $("#modal-backdrop").classList.remove("hidden");
}
function closeModal() {
  $("#modal-backdrop").classList.add("hidden");
}

function logoutLocal() {
  state.token = "";
  localStorage.removeItem("brajdham_admin_token");
  $("#app-shell").classList.add("hidden");
  $("#login-view").classList.remove("hidden");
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

  document.querySelectorAll(".chip[data-email]").forEach((btn) => {
    btn.addEventListener("click", () => {
      $("#login-email").value = btn.dataset.email;
      $("#login-password").value = btn.dataset.pass;
    });
  });

  $("#login-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    $("#login-error").classList.add("hidden");
    try {
      const data = await api("/api/admin/login", {
        method: "POST",
        body: JSON.stringify({
          email: $("#login-email").value,
          password: $("#login-password").value,
        }),
      });
      state.token = data.token;
      state.admin = data.admin;
      state.permissions = data.permissions;
      localStorage.setItem("brajdham_admin_token", data.token);
      enterApp();
    } catch (err) {
      $("#login-error").textContent = err.message;
      $("#login-error").classList.remove("hidden");
    }
  });

  $("#logout-btn").addEventListener("click", async () => {
    await api("/api/admin/logout", { method: "POST" }).catch(() => {});
    logoutLocal();
  });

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
  $("#admin-name-label").textContent = state.admin.full_name;
  $("#admin-role-badge").textContent = state.admin.role;
  renderSection();
}

async function renderSection() {
  const area = $("#content-area");
  area.innerHTML = `<div class="card">Loading ${state.section}...</div>`;
  try {
    if (state.section === "dashboard") await renderDashboard();
    else if (state.section === "users") await renderUsers();
    else if (state.section === "courses") await renderCourses();
    else if (state.section === "scriptures") await renderScriptures();
    else if (state.section === "home") await renderHomeManagement();
    else if (state.section === "events") await renderEvents();
    else if (state.section === "settings") await renderSettings();
    else if (state.section === "security") await renderSecurity();
  } catch (err) {
    area.innerHTML = `<div class="error-banner">${err.message}</div>`;
  }
}

// ---------- 1. Dashboard ----------
async function renderDashboard() {
  const data = await api("/api/admin/dashboard");
  const k = data.kpis;
  $("#content-area").innerHTML = `
    <div class="between">
      <div><h2>Admin Dashboard</h2><small style="color:var(--muted)">Real-time Brajdham Bhakti Centre Overview</small></div>
      <div class="row">
        <button class="btn btn-primary btn-sm" onclick="switchSection('users')">+ Manage Devotees</button>
        <button class="btn btn-secondary btn-sm" onclick="switchSection('courses')">+ Add Course</button>
        <button class="btn btn-outline btn-sm" onclick="switchSection('events')">+ Create Event</button>
      </div>
    </div>
    <div class="kpi-grid">
      <div class="card kpi-card"><small>Total Registered Users</small><div class="kpi-val">${k.total_users}</div></div>
      <div class="card kpi-card"><small>Active / Inactive Users</small><div class="kpi-val">${k.active_users} / ${k.inactive_users}</div></div>
      <div class="card kpi-card"><small>Total Courses & Lessons</small><div class="kpi-val">${k.total_courses} / ${k.total_lessons}</div></div>
      <div class="card kpi-card"><small>Enrolments / Completions</small><div class="kpi-val">${k.course_enrolments} / ${k.course_completions}</div></div>
      <div class="card kpi-card"><small>Published Upcoming Events</small><div class="kpi-val">${k.upcoming_events}</div></div>
    </div>
    <div class="grid-2">
      <div class="card">
        <h3>Spiritual Journey Distribution</h3>
        ${data.journey_breakdown.map(j => `
          <div class="between" style="padding:8px 0;border-bottom:1px solid var(--border)">
            <span>${j.spiritual_journey || "Unspecified"}</span>
            <span class="badge saffron">${j.count}</span>
          </div>
        `).join("")}
      </div>
      <div class="card">
        <h3>Recent Administrative Activities</h3>
        ${data.recent_activities.length === 0 ? "<p>No recent activity.</p>" : data.recent_activities.map(a => `
          <div style="padding:8px 0;border-bottom:1px solid var(--border);font-size:0.85rem">
            <strong>${a.action}</strong> ${a.entity_type} — ${a.details}
            <div style="color:var(--muted);font-size:0.75rem">${a.admin_email} • ${a.created_at}</div>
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
    !state.search || [u.full_name, u.mobile_number, u.spiritual_name, u.city].join(" ").toLowerCase().includes(state.search)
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
          <tr><th>Name</th><th>Mobile</th><th>City</th><th>Journey</th><th>Japa</th><th>Mentor</th><th>Status</th><th>Actions</th></tr>
        </thead>
        <tbody>
          ${filtered.map(u => `
            <tr>
              <td><strong>${u.full_name}</strong>${u.spiritual_name ? `<br><small style="color:var(--muted)">${u.spiritual_name}</small>` : ""}</td>
              <td>${u.mobile_number}</td>
              <td>${u.city || "-"}</td>
              <td>${u.spiritual_journey}</td>
              <td>${u.daily_japa_rounds}</td>
              <td>${u.mentor_name || "-"}</td>
              <td><span class="badge ${u.status === "active" ? "success" : "danger"}">${u.status}</span></td>
              <td class="row">
                ${can("users", "edit") ? `<button class="btn btn-outline btn-sm" onclick="openUserModal('${u.id}')">Edit</button>` : ""}
                ${can("users", "edit") ? `<button class="btn btn-ghost btn-sm" onclick="toggleUserStatus('${u.id}', '${u.status === "active" ? "suspended" : "active"}')">${u.status === "active" ? "Suspend" : "Activate"}</button>` : ""}
                ${can("users", "delete") ? `<button class="btn btn-danger btn-sm" onclick="deleteUser('${u.id}')">Delete</button>` : ""}
              </td>
            </tr>
          `).join("")}
        </tbody>
      </table>
    </div>
  `;
}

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
