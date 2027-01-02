const state = {
  view: "home",
  subId: null,
  historyStack: [],
  sync: null,
  bannerIdx: 0,
  bannerTimer: null,
  scriptureFilter: "All",
  scriptureSearch: "",
  authTab: "login",
  recoveryToken: "",
  recoveryError: "",
  userToken: localStorage.getItem("brajdham_user_token") || "",
  userRefreshToken: localStorage.getItem("brajdham_user_refresh_token") || "",
  userProfile: null,
  japa: JSON.parse(localStorage.getItem("brajdham_japa_state") || '{"beads":0,"rounds":0,"total":0}'),
};

const $ = (sel) => document.querySelector(sel);

function esc(str) {
  return String(str ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function toast(msg) {
  const el = $("#site-toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(el._t);
  el._t = setTimeout(() => el.classList.add("hidden"), 3000);
}

function showLoader(msg = "Please wait...") {
  const top = $("#bd-top-progress");
  const ov = $("#bd-loading-overlay");
  const label = $("#bd-loading-msg");
  if (label) label.textContent = msg;
  top?.classList.remove("hidden");
  ov?.classList.remove("hidden");
}

function hideLoader() {
  $("#bd-top-progress")?.classList.add("hidden");
  $("#bd-loading-overlay")?.classList.add("hidden");
}

function openModal(title, html) {
  $("#site-modal-title").textContent = title;
  $("#site-modal-body").innerHTML = html;
  $("#site-modal-backdrop").classList.remove("hidden");
}
function closeModal() {
  $("#site-modal-backdrop").classList.add("hidden");
}

function saveJapa() {
  localStorage.setItem("brajdham_japa_state", JSON.stringify(state.japa));
}

function wirePasswordToggles(root = document) {
  root.querySelectorAll("[data-toggle-pass]").forEach((btn) => {
    if (btn._wired) return;
    btn._wired = true;
    btn.addEventListener("click", () => {
      const inp = document.getElementById(btn.dataset.togglePass);
      if (!inp) return;
      const show = inp.type === "password";
      inp.type = show ? "text" : "password";
      btn.textContent = show ? "Hide" : "Show";
    });
  });
}

async function apiJson(path, options = {}, _retried = false) {
  const headers = { ...(options.headers || {}) };
  if (state.userToken && !options._noAuth) {
    headers["Authorization"] = `Bearer ${state.userToken}`;
  }
  if (options.body && !(options.body instanceof FormData)) {
    headers["Content-Type"] = "application/json";
  }
  const res = await fetch(path, { ...options, headers });
  if (res.status === 401 && !options._noAuth && !_retried && state.userRefreshToken) {
    const refreshed = await tryRefreshUserSession();
    if (refreshed) return apiJson(path, options, true);
  }
  if (!res.ok) {
    const raw = await res.text().catch(() => "");
    let detail = "";
    try {
      const j = JSON.parse(raw);
      detail = j.detail || j.message || "";
    } catch {
      detail = raw.slice(0, 180).trim();
    }
    throw new Error(detail || `Request failed (${res.status})`);
  }
  return res.json();
}

async function tryRefreshUserSession() {
  try {
    const res = await fetch("/api/web/auth/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refresh_token: state.userRefreshToken }),
    });
    if (!res.ok) {
      logoutUserLocal();
      return false;
    }
    const data = await res.json();
    state.userToken = data.access_token;
    state.userRefreshToken = data.refresh_token || state.userRefreshToken;
    state.userProfile = data.profile;
    localStorage.setItem("brajdham_user_token", state.userToken);
    localStorage.setItem("brajdham_user_refresh_token", state.userRefreshToken);
    updateAuthHeader();
    return true;
  } catch {
    return false;
  }
}

function logoutUserLocal() {
  state.userToken = "";
  state.userRefreshToken = "";
  state.userProfile = null;
  localStorage.removeItem("brajdham_user_token");
  localStorage.removeItem("brajdham_user_refresh_token");
  updateAuthHeader();
}

function updateAuthHeader() {
  const btn = $("#auth-header-btn");
  const mbLabel = $("#mb-account-label");
  const headerLogout = $("#header-logout-btn");
  if (state.userProfile) {
    const firstName = (state.userProfile.full_name || "Devotee").split(/\s+/)[0];
    if (btn) btn.textContent = firstName;
    if (mbLabel) mbLabel.textContent = firstName;
    headerLogout?.classList.remove("hidden");
  } else {
    if (btn) btn.textContent = "Sign In";
    if (mbLabel) mbLabel.textContent = "Profile";
    headerLogout?.classList.add("hidden");
  }
}

function applySettings() {
  const s = state.sync?.app_settings || {};
  const appName = s.app_name || "Brajdham Bhakti Centre";
  document.title = `${appName} — Hare Krishna`;
  $("#site-brand-name").textContent = appName;
  $("#footer-brand-name").textContent = appName;
  if (s.daily_message) $("#footer-daily-msg").textContent = s.daily_message;
  if (s.contact_email) $("#footer-email").textContent = s.contact_email;
  if (s.contact_phone) $("#footer-phone").textContent = s.contact_phone;
  if (s.temple_address) $("#footer-address").textContent = s.temple_address;
  if (s.morning_arati) $("#footer-morning-arati").textContent = s.morning_arati;
  if (s.evening_arati) $("#footer-evening-arati").textContent = s.evening_arati;

  const chip = $("#sync-status-chip");
  const txt = $("#sync-status-text");
  if (chip && txt) {
    const isLive = state.sync?.source === "supabase";
    chip.classList.toggle("live", isLive);
    txt.textContent = isLive ? "Live • Supabase" : "Preview Mode";
  }
}

async function fetchLiveData(showFeedback = false) {
  if (showFeedback) showLoader("Refreshing content...");
  try {
    const [syncData, lbData] = await Promise.all([
      apiJson("/api/mobile/sync", { _noAuth: true }),
      apiJson("/api/leaderboard?year=2026", { _noAuth: true }).catch(() => ({ entries: [] })),
    ]);
    state.sync = syncData;
    state.leaderboard = lbData.entries || syncData.leaderboard || [];
    applySettings();
    if (showFeedback) toast("Content refreshed from backend");
  } catch (err) {
    toast("Could not refresh content: " + err.message);
  } finally {
    if (showFeedback) hideLoader();
  }
}

function setActiveNav(view) {
  let key = view;
  if (["explore", "courses", "course-detail", "education", "scripture-reader"].includes(view)) key = "explore";
  else if (["sadhana", "japa"].includes(view)) key = "sadhana";
  else if (["profile", "account"].includes(view)) key = "profile";
  document.querySelectorAll("[data-nav]").forEach((el) => {
    el.classList.toggle("active", el.dataset.nav === key);
  });
}

function navigate(view, subId = null, push = true) {
  clearInterval(state.bannerTimer);
  if (push) {
    state.historyStack.push({ view: state.view, subId: state.subId });
    const hash = subId !== null ? `#${view}/${subId}` : `#${view}`;
    history.pushState({ view, subId }, "", hash);
  }
  state.view = view;
  state.subId = subId;
  setActiveNav(view);
  renderCurrentView();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function goBack() {
  if (state.historyStack.length > 0) {
    history.back();
  } else {
    navigate("home", null, false);
  }
}
window.siteNavigate = navigate;
window.siteGoBack = goBack;

function backBar(label = "Back") {
  return `
    <div class="back-bar">
      <button class="back-btn" type="button" onclick="siteGoBack()">
        <svg viewBox="0 0 24 24" class="svg-icon" style="width:16px;height:16px"><path d="M19 12H5M12 19l-7-7 7-7" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>
        <span>${esc(label)}</span>
      </button>
      <button class="btn btn-ghost btn-sm" type="button" onclick="siteRefreshContent()">Refresh Content</button>
    </div>
  `;
}

window.siteRefreshContent = async () => {
  await fetchLiveData(true);
  renderCurrentView();
};

window.siteHomeLogout = () => {
  openModal(
    "Logout Confirmation",
    `
      <div class="stack" style="text-align:center;padding:6px 0">
        <p style="margin:0;color:var(--muted);font-size:0.94rem">Are you sure you want to logout from your Brajdham account?</p>
        <div class="row" style="justify-content:center;margin-top:8px">
          <button type="button" class="btn btn-primary" onclick="confirmSiteLogout()">Yes, Logout</button>
          <button type="button" class="btn btn-outline" onclick="document.getElementById('site-modal-backdrop').classList.add('hidden')">Cancel</button>
        </div>
      </div>
    `
  );
};

window.confirmSiteLogout = () => {
  closeModal();
  logoutUserLocal();
  toast("Signed out successfully");
  navigate("home");
};

function renderCurrentView() {
  const main = $("#app-main");
  if (!state.sync) {
    main.innerHTML = `<div class="container loading-wrap"><div class="spinner"></div><p>Loading spiritual portal...</p></div>`;
    return;
  }
  if (state.view === "home") renderHome();
  else if (state.view === "explore") renderExplore();
  else if (state.view === "leaderboard") renderLeaderboard();
  else if (state.view === "courses") renderCourses();
  else if (state.view === "course-detail") renderCourseDetail(state.subId);
  else if (state.view === "education") renderEducation();
  else if (state.view === "events") renderEvents();
  else if (state.view === "sadhana" || state.view === "japa") renderJapa();
  else if (state.view === "profile" || state.view === "account") renderAccount();
  else renderHome();
}

// ---------- Home View ----------
function renderHome() {
  const d = state.sync;
  const s = d.app_settings || {};
  const banners = (d.banners && d.banners.length > 0)
    ? d.banners
    : [{
        title: "Welcome to Brajdham Bhakti Centre",
        subtitle: "Daily Darshan, Bhagavad-gita wisdom, kirtan, courses, and devotional community.",
        arati_time: s.morning_arati ? `Morning Arati: ${s.morning_arati}` : "Mangala Arati: 4:30 AM",
        image_url: "/static/darshan.jpg",
        action_target: "COURSES",
      }];
  if (state.bannerIdx >= banners.length) state.bannerIdx = 0;
  const votd = d.verse_of_the_day;
  const courses = (d.courses || []).slice(0, 3);
  const events = (d.events || []).slice(0, 3);
  const announcements = (d.announcements || []).slice(0, 4);
  const name = state.userProfile?.spiritual_name || state.userProfile?.full_name;

  $("#app-main").innerHTML = `
    <div class="container">
      <div class="welcome-strip">
        <div>
          <h2 class="serif">${name ? `Hare Krishna, ${esc(name)}` : "Hare Krishna! Welcome to Brajdham"}</h2>
          <p>${esc(s.daily_message || "Immerse yourself in Daily Darshan, Bhagavad Gita wisdom, and joyful bhakti.")}</p>
        </div>
        <div class="row">
          <button class="btn btn-outline btn-sm" onclick="siteRefreshContent()">↻ Refresh</button>
        </div>
      </div>

      <!-- Hero Darshan Carousel -->
      <section class="hero-carousel" id="hero-carousel">
        <img id="hero-img" src="${esc(banners[state.bannerIdx].image_url || "/static/darshan.jpg")}" onerror="this.src='/static/darshan.jpg'" alt="Sri Sri Radha Krishna Darshan" class="hero-bg" />
        <div class="hero-overlay">
          <span class="hero-pill" id="hero-pill">${esc(banners[state.bannerIdx].arati_time || "Daily Temple Darshan")}</span>
          <h1 id="hero-title">${esc(banners[state.bannerIdx].title)}</h1>
          <p id="hero-sub">${esc(banners[state.bannerIdx].subtitle)}</p>
          <div class="row" style="margin-top:6px">
            <button class="btn btn-primary" onclick="siteNavigate('courses')">Explore Courses</button>
            <button class="btn btn-outline" style="color:#fff;border-color:rgba(255,255,255,0.45)" onclick="siteNavigate('japa')">Start Japa Counter</button>
          </div>
        </div>
        ${banners.length > 1 ? `
          <div class="hero-controls">
            ${banners.map((_, idx) => `<button class="hero-dot ${idx === state.bannerIdx ? "active" : ""}" aria-label="Banner ${idx + 1}" onclick="setBanner(${idx})"></button>`).join("")}
          </div>
        ` : ""}
      </section>

      <!-- Verse of the Day -->
      ${votd ? `
        <section class="section-block">
          <div class="section-head">
            <div>
              <h2>Verse of the Day</h2>
              <p>Updated live from the Admin Dashboard</p>
            </div>
            <div class="row">
              <button class="btn btn-outline btn-sm" onclick="copyVerse()">Copy Verse</button>
              <button class="btn btn-ghost btn-sm" onclick="siteNavigate('education')">All Scriptures →</button>
            </div>
          </div>
          <div class="verse-card">
            <span class="badge gold">${esc(votd.scripture_type || "Bhagavad Gita")} • ${esc(votd.reference || "")}</span>
            <div class="verse-sanskrit">${esc(votd.sanskrit || "")}</div>
            <p class="verse-translit">${esc(votd.transliteration || "")}</p>
            <p class="verse-translation">${esc(votd.translation || "")}</p>
            ${votd.purport ? `<p class="verse-purport"><strong>Purport:</strong> ${esc(votd.purport)}</p>` : ""}
          </div>
        </section>
      ` : ""}

      <!-- Quick Access Spiritual Features (matches all 9 Android app features) -->
      <section class="section-block">
        <div class="section-head">
          <div>
            <h2>Quick Access</h2>
            <p>Same 9 spiritual features as the Brajdham Android App</p>
          </div>
        </div>
        <div class="quick-grid">
          <button class="quick-tile" onclick="openScriptureFilter('Bhagavad Gita')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z" fill="none" stroke="currentColor" stroke-width="1.8"/></svg></span>
            <strong>Bhagavad Gita</strong><small>Verses &amp; purport</small>
          </button>
          <button class="quick-tile" onclick="openScriptureFilter('Srimad Bhagavatam')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M14 2v6h6M8 13h8M8 17h6" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg></span>
            <strong>Srimad Bhagavatam</strong><small>Sacred teachings</small>
          </button>
          <button class="quick-tile" onclick="siteNavigate('sadhana')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><circle cx="12" cy="12" r="8" fill="none" stroke="currentColor" stroke-width="1.8" stroke-dasharray="3 3"/><circle cx="12" cy="12" r="3" fill="none" stroke="currentColor" stroke-width="1.8"/></svg></span>
            <strong>Japa Counter</strong><small>${state.japa.rounds} rounds today</small>
          </button>
          <button class="quick-tile" onclick="siteNavigate('courses')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><path d="M22 10L12 5 2 10l10 5 10-5z" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M6 12v5c0 1.66 2.69 3 6 3s6-1.34 6-3v-5" fill="none" stroke="currentColor" stroke-width="1.8"/></svg></span>
            <strong>Spiritual Courses</strong><small>${(d.courses || []).length} courses</small>
          </button>
          <button class="quick-tile" onclick="siteNavigate('events')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><rect x="3" y="4" width="18" height="18" rx="2" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M16 2v4M8 2v4M3 10h18" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg></span>
            <strong>Vaishnava Calendar</strong><small>${(d.events || []).length} events</small>
          </button>
          <button class="quick-tile" onclick="siteNavigate('explore')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><polygon points="5 3 19 12 5 21 5 3" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg></span>
            <strong>Kirtan &amp; Bhajans</strong><small>Audio &amp; devotional</small>
          </button>
          <button class="quick-tile" onclick="siteNavigate('explore')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><rect x="2" y="7" width="20" height="14" rx="2" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M10 11l5 3-5 3v-6z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg></span>
            <strong>Spiritual Lectures</strong><small>Classes &amp; discourses</small>
          </button>
          <button class="quick-tile" onclick="window.scrollTo({top:0,behavior:'smooth'})">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><circle cx="12" cy="12" r="9" fill="none" stroke="currentColor" stroke-width="1.8"/><circle cx="12" cy="12" r="3" fill="currentColor"/></svg></span>
            <strong>Live Darshan</strong><small>Daily temple view</small>
          </button>
          <button class="quick-tile" onclick="siteNavigate('events')">
            <span class="tile-icon"><svg viewBox="0 0 24 24" class="svg-icon"><path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg></span>
            <strong>Temple Seva</strong><small>Join seva &amp; events</small>
          </button>
        </div>
      </section>

      <!-- Daily Sadhana Progress Tracker (matches Android app HomeScreen) -->
      <section class="section-block">
        <div class="card">
          <div class="between">
            <div>
              <span class="badge gold">Daily Sadhana Tracker</span>
              <h3 style="margin:6px 0 2px;font-size:1.4rem">Japa Rounds Today: <span id="home-rounds-count">${state.japa.rounds}</span> / 16</h3>
              <p style="margin:0;color:var(--muted);font-size:0.86rem">Keep your daily chanting steady on both App and Website.</p>
            </div>
            <div class="row">
              <button class="btn btn-outline btn-sm" onclick="addHomeJapaRound()">+1 Round</button>
              <button class="btn btn-primary btn-sm" onclick="siteNavigate('sadhana')">Japa Counter</button>
            </div>
          </div>
          <div class="sadhana-progress-track">
            <div id="home-sadhana-bar" class="sadhana-progress-fill" style="width:${Math.min(100, Math.round((state.japa.rounds / 16) * 100))}%"></div>
          </div>
        </div>
      </section>

      <!-- 2026 Top 5 Annual Ranking Preview -->
      ${(state.leaderboard || []).length > 0 ? `
        <section class="section-block">
          <div class="lb-shell">
            <div class="lb-banner">
              <div class="lb-eyebrow">Brajdham Bhakti Centre</div>
              <h2 class="serif">2026 Top 5 Annual Ranking</h2>
              <p>Progress Card • ${(state.leaderboard || []).length} members • January–December 2026</p>
            </div>
            <div class="lb-body">
              <div class="lb-top5">
                ${state.leaderboard.slice(0, 5).map(lbPodiumCardHtml).join("")}
              </div>
              <div style="text-align:center">
                <button class="btn btn-primary" onclick="siteNavigate('leaderboard')">View Full ${(state.leaderboard || []).length}-Member Leaderboard →</button>
              </div>
            </div>
          </div>
        </section>
      ` : ""}

      <!-- Featured Courses -->
      <section class="section-block">
        <div class="section-head">
          <div><h2>Featured Courses</h2><p>Structured spiritual education for every stage</p></div>
          <button class="btn btn-outline btn-sm" onclick="siteNavigate('courses')">View All →</button>
        </div>
        ${courses.length === 0 ? `<div class="card"><p style="margin:0;color:var(--muted)">No published courses yet. Add courses from the Admin Console.</p></div>` : `
          <div class="grid-3">
            ${courses.map(courseCardHtml).join("")}
          </div>
        `}
      </section>

      <!-- Upcoming Events & Ekadashi -->
      <section class="section-block">
        <div class="section-head">
          <div><h2>Upcoming Events &amp; Ekadashi</h2><p>Join temple programs, festivals, and kirtan gatherings</p></div>
          <button class="btn btn-outline btn-sm" onclick="siteNavigate('events')">View All →</button>
        </div>
        ${events.length === 0 ? `<div class="card"><p style="margin:0;color:var(--muted)">No upcoming events published yet.</p></div>` : `
          <div class="grid-3">
            ${events.map(eventCardHtml).join("")}
          </div>
        `}
      </section>

      <!-- Announcements -->
      ${announcements.length > 0 ? `
        <section class="section-block">
          <div class="section-head"><div><h2>Latest Announcements</h2><p>Updates directly from the temple administration</p></div></div>
          <div class="grid-2">
            ${announcements.map((a) => `
              <div class="card">
                <div class="between" style="margin-bottom:6px">
                  <span class="badge blue">${esc(a.tag || "Notice")}</span>
                  <small style="color:var(--muted)">${esc(a.schedule || "")}</small>
                </div>
                <h3 style="margin:4px 0 6px">${esc(a.title)}</h3>
                <p style="margin:0;font-size:0.88rem;color:var(--muted)">${esc(a.description || "")}</p>
              </div>
            `).join("")}
          </div>
        </section>
      ` : ""}
    </div>
  `;

  if (banners.length > 1) {
    state.bannerTimer = setInterval(() => {
      state.bannerIdx = (state.bannerIdx + 1) % banners.length;
      updateBannerDom(banners[state.bannerIdx], state.bannerIdx);
    }, 5500);
  }
}

function updateBannerDom(b, idx) {
  const img = $("#hero-img");
  if (!img) return;
  img.src = b.image_url || "/static/darshan.jpg";
  $("#hero-pill").textContent = b.arati_time || "Daily Temple Darshan";
  $("#hero-title").textContent = b.title;
  $("#hero-sub").textContent = b.subtitle;
  document.querySelectorAll(".hero-dot").forEach((dot, i) => dot.classList.toggle("active", i === idx));
}

window.setBanner = (idx) => {
  const banners = state.sync?.banners || [];
  if (!banners[idx]) return;
  state.bannerIdx = idx;
  updateBannerDom(banners[idx], idx);
};

window.copyVerse = () => {
  const v = state.sync?.verse_of_the_day;
  if (!v) return;
  const text = `${v.scripture_type} ${v.reference}\n${v.sanskrit}\n${v.translation}`;
  navigator.clipboard?.writeText(text).then(() => toast("Verse copied to clipboard")).catch(() => toast("Verse ready to share"));
};

window.openScriptureFilter = (filter) => {
  state.scriptureFilter = filter;
  navigate("education");
};

function courseCardHtml(c) {
  const lessonCount = (c.lessons || []).length;
  return `
    <div class="card card-hover course-card" onclick="siteNavigate('course-detail', ${c.id})">
      <div class="row">
        <span class="badge">${esc(c.level || "Beginner")}</span>
        <span class="badge gold">${esc(c.access_type || "Free")}</span>
      </div>
      <h3>${esc(c.title)}</h3>
      <p>${esc(c.description || "Structured lessons with study notes and guidance.")}</p>
      <div class="between">
        <small style="color:var(--muted);font-weight:600">${lessonCount} ${lessonCount === 1 ? "Lesson" : "Lessons"}</small>
        <span style="color:var(--primary);font-weight:700;font-size:0.84rem">Open Course →</span>
      </div>
    </div>
  `;
}

function eventCardHtml(e) {
  return `
    <div class="card event-card">
      <div class="between">
        <span class="badge ${e.event_type === "Ekadashi" ? "gold" : "blue"}">${esc(e.event_type || "Program")}</span>
        <small style="color:var(--muted);font-weight:600">${esc(e.event_date || "")}</small>
      </div>
      <h3>${esc(e.title)}</h3>
      <div class="meta-line">${esc(e.event_time || "")} • ${esc(e.location || "Temple Hall")}</div>
      <p>${esc(e.description || "")}</p>
      ${e.registration_enabled ? `<button class="btn btn-primary btn-sm" onclick="openEventRegModal(${e.id}, '${esc(e.title).replaceAll("'", "\\'")}')">Register Now</button>` : `<span class="badge">Open Entry</span>`}
    </div>
  `;
}

window.addHomeJapaRound = () => {
  state.japa.rounds += 1;
  saveJapa();
  const c = $("#home-rounds-count");
  const b = $("#home-sadhana-bar");
  if (c) c.textContent = state.japa.rounds;
  if (b) b.style.width = `${Math.min(100, Math.round((state.japa.rounds / 16) * 100))}%`;
  toast(`Added 1 Japa round (${state.japa.rounds}/16)`);
};

const EXPLORE_ITEMS = [
  {
    title: "Bhagavad Gita",
    subtitle: "As It Is • 18 Chapters",
    badge: "Scripture",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><circle cx="12" cy="12" r="9" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M12 16v-4M12 8h.01" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>`,
    action: "openScriptureFilter('Bhagavad Gita')",
  },
  {
    title: "Srimad Bhagavatam",
    subtitle: "12 Cantos of Wisdom",
    badge: "Scripture",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2" fill="currentColor"/></svg>`,
    action: "openScriptureFilter('Srimad Bhagavatam')",
  },
  {
    title: "Japa Counter",
    subtitle: "Track 108 Beads & Rounds",
    badge: "Sadhana",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><path d="M21 12a9 9 0 1 1-2.64-6.36L21 8" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/><path d="M21 3v5h-5" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>`,
    action: "siteNavigate('sadhana')",
  },
  {
    title: "Kirtan & Bhajans",
    subtitle: "Sacred Melodies & Mantras",
    badge: "Audio",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><polygon points="7 4 20 12 7 20 7 4" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg>`,
    action: "siteNavigate('courses')",
  },
  {
    title: "Spiritual Lectures",
    subtitle: "Daily Pravachan & Classes",
    badge: "Talks",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><polygon points="7 4 20 12 7 20 7 4" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg>`,
    action: "siteNavigate('courses')",
  },
  {
    title: "Vaishnava Calendar",
    subtitle: "Ekadashi & Festival Dates",
    badge: "Calendar",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><rect x="3" y="4" width="18" height="18" rx="2" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M16 2v4M8 2v4M3 10h18" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>`,
    action: "siteNavigate('events')",
  },
  {
    title: "Live Darshan",
    subtitle: "Temple Altar & Arati Timings",
    badge: "Live",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z" fill="none" stroke="currentColor" stroke-width="1.8"/></svg>`,
    action: "siteNavigate('home')",
  },
  {
    title: "Temple Seva",
    subtitle: "Volunteer & Support Temple",
    badge: "Seva",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z" fill="none" stroke="currentColor" stroke-width="1.8"/></svg>`,
    action: "siteNavigate('events')",
  },
  {
    title: "Spiritual Courses",
    subtitle: "Structured Learning & Lessons",
    badge: "Courses",
    icon: `<svg viewBox="0 0 24 24" class="svg-icon"><path d="M22 10L12 5 2 10l10 5 10-5z" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M6 12v5c0 1.66 2.69 3 6 3s6-1.34 6-3v-5" fill="none" stroke="currentColor" stroke-width="1.8"/></svg>`,
    action: "siteNavigate('courses')",
  },
];

function renderExplore() {
  const courses = state.sync?.courses || [];
  const books = state.sync?.books || [];
  const q = (state.exploreSearch || "").toLowerCase();
  const filteredItems = EXPLORE_ITEMS.filter(
    (it) => !q || [it.title, it.subtitle, it.badge].join(" ").toLowerCase().includes(q)
  );
  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}
      <div class="section-head">
        <div>
          <h2>Explore Bhakti</h2>
          <p>Scriptures, kirtans, sadhana tools, and temple seva</p>
        </div>
      </div>

      <div class="explore-search">
        <svg viewBox="0 0 24 24" class="svg-icon" style="color:var(--muted)"><circle cx="11" cy="11" r="7" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M20 20l-3.5-3.5" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
        <input type="search" id="explore-search-input" value="${esc(state.exploreSearch || "")}" placeholder="Search scriptures, kirtans, calendar..." />
      </div>

      <div class="stack" style="margin-bottom:28px">
        ${filteredItems.map((it) => `
          <button type="button" class="explore-row" onclick="${it.action}">
            <div class="explore-row-left">
              <span class="explore-icon-circle">${it.icon}</span>
              <span class="explore-row-text">
                <strong>${esc(it.title)}</strong>
                <small>${esc(it.subtitle)}</small>
              </span>
            </div>
            <div class="explore-row-right">
              <span class="explore-pill">${esc(it.badge)}</span>
              <svg viewBox="0 0 24 24" class="svg-icon" style="width:18px;height:18px;color:var(--muted)"><path d="M9 18l6-6-6-6" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>
            </div>
          </button>
        `).join("")}
      </div>

      ${courses.length > 0 ? `
        <div class="section-head">
          <div><h3 style="margin:0;font-size:1.4rem">Published Spiritual Courses</h3></div>
          <button class="btn btn-outline btn-sm" onclick="siteNavigate('courses')">All Courses →</button>
        </div>
        <div class="grid-3" style="margin-bottom:28px">${courses.map(courseCardHtml).join("")}</div>
      ` : ""}

      ${books.length > 0 ? `
        <div class="section-head"><div><h3 style="margin:0;font-size:1.4rem">Digital Library</h3></div></div>
        <div class="grid-3">
          ${books.map((b) => `
            <div class="card">
              <span class="badge blue">${esc(b.category || "Book")}</span>
              <h3 style="margin:8px 0 4px">${esc(b.title)}</h3>
              <p style="font-size:0.86rem;color:var(--muted)">${esc(b.description || "")}</p>
              ${b.file_url ? `<a href="${esc(b.file_url)}" target="_blank" rel="noopener" class="btn btn-outline btn-sm">Open Book</a>` : ""}
            </div>
          `).join("")}
        </div>
      ` : ""}
    </div>
  `;

  $("#explore-search-input")?.addEventListener("input", (e) => {
    state.exploreSearch = e.target.value;
    renderExplore();
  });
}

function lbInitials(name) {
  const cleaned = String(name || "D").replace(/^HG\s+/i, "").trim();
  const parts = cleaned.split(/\s+/).filter(Boolean);
  return parts.length >= 2 ? (parts[0][0] + parts[1][0]).toUpperCase() : (cleaned[0] || "D").toUpperCase();
}

const LB_AVATAR_MAP = {
  "hg radha mohan prabhu": "/static/avatars/radha_mohan.jpg",
  "hg mohini radha mataji": "/static/avatars/mohini_radha.jpg",
  "hg hemangi priya mataji": "/static/avatars/hemangi_priya.jpg",
  "hg prema vinodini mataji": "/static/avatars/prema_vinodini.jpg",
};

function lbAvatarUrl(entry) {
  if (entry.avatar_url) return entry.avatar_url;
  return LB_AVATAR_MAP[String(entry.devotee_name || "").trim().toLowerCase()] || "";
}

function lbPodiumCardHtml(e) {
  const rClass = e.rank <= 5 ? `r${e.rank}` : "";
  const pct = Number(e.annual_percentage || 0).toFixed(2);
  const barWidth = Math.max(2, Math.min(100, Number(e.annual_percentage || 0)));
  const avatar = lbAvatarUrl(e);
  return `
    <div class="lb-podium-card ${rClass}">
      <div class="lb-rank-badge ${rClass}">#${e.rank}</div>
      <div class="lb-avatar">${avatar ? `<img src="${esc(avatar)}" alt="${esc(e.devotee_name)}" />` : esc(lbInitials(e.devotee_name))}</div>
      <div class="lb-podium-main">
        <div class="lb-podium-top">
          <strong>${esc(e.devotee_name)}</strong>
          <span class="lb-pct">${pct}%</span>
        </div>
        <div class="lb-bar-track"><div class="lb-bar-fill ${rClass}" style="width:${barWidth}%"></div></div>
        <div class="between" style="font-size:0.8rem">
          <span><strong>Total score:</strong> ${Number(e.total_score || 0).toLocaleString("en-IN")}</span>
          <span class="lb-days-pill">${e.recorded_days} / ${e.total_days} recorded days</span>
        </div>
      </div>
    </div>
  `;
}

function renderLeaderboard() {
  const all = state.leaderboard || [];
  const q = (state.lbSearch || "").toLowerCase();
  const filtered = all.filter((e) => !q || String(e.devotee_name || "").toLowerCase().includes(q));
  const top5 = all.slice(0, 5);

  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}
      <div class="lb-shell">
        <div class="lb-banner">
          <div class="lb-eyebrow">Brajdham Bhakti Centre</div>
          <h2 class="serif">2026 Annual Ranking</h2>
          <p>Progress Card • ${all.length} members • January–December 2026</p>
        </div>
        <div class="lb-body">
          ${top5.length > 0 ? `
            <h3 class="serif" style="margin:0 0 12px;font-size:1.5rem">Top 5 Annual Ranking</h3>
            <div class="lb-top5">
              ${top5.map(lbPodiumCardHtml).join("")}
            </div>
          ` : ""}

          <div class="between" style="margin:8px 0 12px">
            <h3 class="serif" style="margin:0;font-size:1.5rem">All Members (${filtered.length})</h3>
            <input type="search" id="lb-search-input" style="max-width:280px" value="${esc(state.lbSearch || "")}" placeholder="Search devotee name..." />
          </div>

          <div class="lb-table-wrap">
            <table class="lb-table">
              <thead>
                <tr>
                  <th>Rank</th>
                  <th>Name</th>
                  <th style="min-width:170px">Annual Performance</th>
                  <th>Annual %</th>
                  <th>Total Score</th>
                  <th>Recorded Days</th>
                </tr>
              </thead>
              <tbody>
                ${filtered.length === 0 ? `<tr><td colspan="6" style="color:var(--muted);text-align:center;padding:24px">No matching devotees found.</td></tr>` : filtered.map((e) => {
                  const rowClass = e.rank <= 3 ? `top${e.rank}` : "";
                  const rClass = e.rank <= 3 ? `r${e.rank}` : "";
                  const pct = Number(e.annual_percentage || 0).toFixed(2);
                  const barWidth = Math.max(2, Math.min(100, Number(e.annual_percentage || 0)));
                  return `
                    <tr class="${rowClass}">
                      <td><span class="lb-rank-badge ${rClass}" style="min-width:30px;height:26px;font-size:0.78rem">${e.rank}</span></td>
                      <td><strong>${esc(e.devotee_name)}</strong></td>
                      <td><div class="lb-bar-track" style="margin:0"><div class="lb-bar-fill ${rClass}" style="width:${barWidth}%"></div></div></td>
                      <td><strong>${pct}%</strong></td>
                      <td>${Number(e.total_score || 0).toLocaleString("en-IN")}</td>
                      <td><span class="lb-days-pill soft">${e.recorded_days} / ${e.total_days}</span></td>
                    </tr>
                  `;
                }).join("")}
              </tbody>
            </table>
          </div>
        </div>
        <div class="lb-footer">
          <strong>Annual % = Total Score ÷ 365 days</strong>
          <div>Unrecorded days count as zero. Latest duplicate entry retained; 6 invalid-year entries excluded.</div>
          <div>Source: brajdham.iskconaligarh.com/p/2026-annual-report.html</div>
        </div>
      </div>
    </div>
  `;

  $("#lb-search-input")?.addEventListener("input", (e) => {
    state.lbSearch = e.target.value;
    renderLeaderboard();
  });
}

// ---------- Courses Views ----------
function renderCourses() {
  const courses = state.sync?.courses || [];
  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}
      <div class="section-head">
        <div><h2>Spiritual Courses</h2><p>Guided education published from the Brajdham Admin Console</p></div>
      </div>
      ${courses.length === 0 ? `<div class="card"><p style="margin:0;color:var(--muted)">No courses published yet.</p></div>` : `
        <div class="grid-3">${courses.map(courseCardHtml).join("")}</div>
      `}
    </div>
  `;
}

function renderCourseDetail(courseId) {
  const c = (state.sync?.courses || []).find((x) => String(x.id) === String(courseId));
  if (!c) {
    renderCourses();
    return;
  }
  const lessons = c.lessons || [];
  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Courses")}
      <div class="card" style="margin-bottom:20px">
        <div class="row" style="margin-bottom:10px">
          <span class="badge">${esc(c.level || "Beginner")}</span>
          <span class="badge gold">${esc(c.access_type || "Free")}</span>
          <span class="badge success">${lessons.length} Lessons</span>
        </div>
        <h2 class="serif" style="margin:0 0 8px;font-size:2.1rem">${esc(c.title)}</h2>
        <p style="margin:0;color:var(--muted)">${esc(c.description || "")}</p>
      </div>
      <h3 style="margin:0 0 12px">Course Curriculum</h3>
      ${lessons.length === 0 ? `<div class="card"><p style="margin:0;color:var(--muted)">Lessons will appear here as soon as they are added in the Admin Console.</p></div>` : `
        <div class="stack">
          ${lessons.map((l, i) => `
            <div class="card">
              <div class="between">
                <div>
                  <span class="badge blue">Lesson ${i + 1} • ${esc(l.media_type || "Lesson")}</span>
                  <h3 style="margin:6px 0 4px">${esc(l.title)}</h3>
                  <p style="margin:0;color:var(--muted);font-size:0.88rem">${esc(l.description || "")}</p>
                </div>
                <div class="row">
                  <small style="color:var(--muted)">${l.duration_minutes || 15} min</small>
                  ${l.media_url ? `<a href="${esc(l.media_url)}" target="_blank" rel="noopener" class="btn btn-primary btn-sm">Open Media</a>` : ""}
                  ${l.study_material_url ? `<a href="${esc(l.study_material_url)}" target="_blank" rel="noopener" class="btn btn-outline btn-sm">Study PDF</a>` : ""}
                </div>
              </div>
            </div>
          `).join("")}
        </div>
      `}
    </div>
  `;
}

// ---------- Education & Scriptures View ----------
function renderEducation() {
  const scriptures = state.sync?.scriptures || [];
  const books = state.sync?.books || [];
  const filtered = scriptures.filter((s) => {
    const matchType = state.scriptureFilter === "All" || s.scripture_type === state.scriptureFilter;
    const q = state.scriptureSearch.toLowerCase();
    const matchQ = !q || [s.reference, s.translation, s.purport, s.sanskrit, s.transliteration].join(" ").toLowerCase().includes(q);
    return matchType && matchQ;
  });

  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}
      <div class="section-head">
        <div><h2>Education &amp; Scriptures</h2><p>Bhagavad Gita, Srimad Bhagavatam &amp; Digital Library</p></div>
      </div>

      <div class="card" style="margin-bottom:20px">
        <div class="between">
          <div class="row">
            ${["All", "Bhagavad Gita", "Srimad Bhagavatam"].map((t) => `
              <button class="btn btn-sm ${state.scriptureFilter === t ? "btn-primary" : "btn-outline"}" onclick="setScriptureFilter('${t}')">${t}</button>
            `).join("")}
          </div>
          <input type="search" id="scripture-search" style="max-width:300px" value="${esc(state.scriptureSearch)}" placeholder="Search verses or translation..." />
        </div>
      </div>

      <div class="stack" style="margin-bottom:32px">
        ${filtered.length === 0 ? `<div class="card"><p style="margin:0;color:var(--muted)">No matching verses found.</p></div>` : filtered.map((v) => `
          <div class="verse-card">
            <div class="between">
              <span class="badge gold">${esc(v.scripture_type)} • ${esc(v.reference)}</span>
              ${v.is_verse_of_the_day ? `<span class="badge success">Verse of the Day</span>` : ""}
            </div>
            <div class="verse-sanskrit">${esc(v.sanskrit || "")}</div>
            <p class="verse-translit">${esc(v.transliteration || "")}</p>
            <p class="verse-translation">${esc(v.translation || "")}</p>
            ${v.purport ? `<p class="verse-purport"><strong>Purport:</strong> ${esc(v.purport)}</p>` : ""}
          </div>
        `).join("")}
      </div>

      ${books.length > 0 ? `
        <div class="section-head"><div><h2>Digital Library</h2><p>Authorized spiritual books &amp; study materials</p></div></div>
        <div class="grid-3">
          ${books.map((b) => `
            <div class="card">
              <span class="badge blue">${esc(b.category || "Book")}</span>
              <h3 style="margin:8px 0 4px">${esc(b.title)}</h3>
              <small style="color:var(--muted)">${esc(b.author || "")}</small>
              <p style="font-size:0.86rem;color:var(--muted)">${esc(b.description || "")}</p>
              ${b.file_url ? `<a href="${esc(b.file_url)}" target="_blank" rel="noopener" class="btn btn-outline btn-sm">Read / Download</a>` : ""}
            </div>
          `).join("")}
        </div>
      ` : ""}
    </div>
  `;

  $("#scripture-search")?.addEventListener("input", (e) => {
    state.scriptureSearch = e.target.value;
    renderEducation();
  });
}

window.setScriptureFilter = (f) => {
  state.scriptureFilter = f;
  renderEducation();
};

// ---------- Events View & Registration ----------
function renderEvents() {
  const events = state.sync?.events || [];
  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}
      <div class="section-head">
        <div><h2>Events &amp; Ekadashi Calendar</h2><p>Register for upcoming temple festivals, kirtans &amp; Ekadashi vrat reminders</p></div>
      </div>
      ${events.length === 0 ? `<div class="card"><p style="margin:0;color:var(--muted)">No events published yet.</p></div>` : `
        <div class="grid-3">${events.map(eventCardHtml).join("")}</div>
      `}
    </div>
  `;
}

window.openEventRegModal = (eventId, title) => {
  const p = state.userProfile || {};
  openModal(`Register: ${title}`, `
    <form id="event-reg-form" class="stack">
      <label><span>Full Name *</span><input name="devotee_name" value="${esc(p.full_name || "")}" required /></label>
      <label><span>Mobile Number *</span><input name="mobile_number" value="${esc(p.mobile_number || "")}" required placeholder="10-digit mobile number" /></label>
      <div id="event-reg-err" class="banner-error hidden"></div>
      <button type="submit" class="btn btn-primary">Confirm Registration</button>
    </form>
  `);
  $("#event-reg-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#event-reg-err");
    errEl.classList.add("hidden");
    const fd = new FormData(e.target);
    try {
      await apiJson(`/api/web/events/${eventId}/register`, {
        method: "POST",
        _noAuth: true,
        body: JSON.stringify(Object.fromEntries(fd.entries())),
      });
      closeModal();
      toast("Hare Krishna! You are registered for this event.");
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    }
  });
};

// ---------- Interactive Japa Counter + Daily Sadhana Progress Card ----------
const SPC_QUESTIONS = [
  { key: "get_up", title: "1. Get up *", rubric: "By 4:30am - 5; 4:31–4:45am - 4; 4:46–5am - 3; 5:01–5:15am - 2; 5:16–5:30am - 1; After 5:31am - 0", opts: [0, 1, 2, 3, 4, 5] },
  { key: "prev_sleep", title: "2. Previous Night Sleep time *", rubric: "By 10pm - 5; 10:01–10:15pm - 4; 10:16–10:30pm - 3; 10:31–10:45pm - 2; 10:46–11pm - 1; After 11:01pm - 0", opts: [0, 1, 2, 3, 4, 5] },
  { key: "day_sleep", title: "3. Day Sleeping time *", rubric: "Below 45mins - 5; 46–60mins - 4; 61–75mins - 3; 76–90mins - 2; 91–105mins - 1; More than 106mins - 0", opts: [0, 1, 2, 3, 4, 5] },
  { key: "taking_bath", title: "4. Taking Bath *", rubric: "If Yes - 5; If No - 0", opts: [5, 0] },
  { key: "japa_attendance", title: "5. Japa Attendance *", rubric: "At least 1 round in morning Telegram Video call or Morning Program at Brajdham Centre = 5, else 0. Note: Only Japa Mala (beads) rounds count.", opts: [5, 0] },
  { key: "rounds_by_730", title: "6. Rounds Chanted by 7:30am *", rubric: "16+ = 5; 12–15 = 4; 8–11 = 3; 4–7 = 2; 1–3 = 1; No rounds = 0. Note: Only Japa Mala (beads) rounds count.", opts: [0, 1, 2, 3, 4, 5] },
  { key: "total_rounds", title: "7. Total Rounds chanted in the day *", rubric: "16+ = 5; 12–15 = 4; 8–11 = 3; 4–7 = 2; 1–3 = 1; No rounds = 0. Note: Only Japa Mala (beads) rounds count.", opts: [0, 1, 2, 3, 4, 5] },
  { key: "completion_16_time", title: "8. 16 rounds Completion time *", rubric: "7:30am - 5; By 9am - 4; By 12pm - 3; By 3pm - 2; By 6pm - 1; After 6pm / not 16 rounds - 0.", opts: [0, 1, 2, 3, 4, 5] },
  { key: "book_reading", title: "9. Prabhupad Book Reading *", rubric: "More than 31mins - 5; 21–30mins - 4; 16–20mins - 3; 11–15mins - 2; 5–10mins - 1; Less than 5mins - 0", opts: [0, 1, 2, 3, 4, 5] },
  { key: "lecture_hearing", title: "10. Lecture Hearing *", rubric: "More than 31mins - 5; 21–30mins - 4; 16–20mins - 3; 11–15mins - 2; 5–10mins - 1; Less than 5mins - 0", opts: [0, 1, 2, 3, 4, 5] },
  { key: "self_study", title: "11. Self Study / Job Hours *", rubric: "More than 5hrs - 5; 4–5hrs - 4; 3–4hrs - 3; 2–3hrs - 2; 1–2hrs - 1; Less than 1hr - 0", opts: [0, 1, 2, 3, 4, 5] },
  { key: "same_day_filled", title: "12. Progress Card filled on same day *", rubric: "Yes - 5; No - 0", opts: [5, 0] },
  { key: "ramayan_9pm", title: "13. Attended 9PM Ramayan Discussion (15+ min) *", rubric: "Yes - 5; No - 0", opts: [5, 0] },
];

function spcTodayStr() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

function spcStoreKey() {
  return `brajdham_spc_${state.userProfile?.id || "guest"}`;
}

function spcLoadLocal() {
  try { return JSON.parse(localStorage.getItem(spcStoreKey()) || "{}"); } catch { return {}; }
}

function spcSaveLocal(map) {
  localStorage.setItem(spcStoreKey(), JSON.stringify(map));
}

function spcBlankForm(dateStr) {
  const f = { entry_date: dateStr };
  SPC_QUESTIONS.forEach((q) => { f[q.key] = null; });
  return f;
}

function spcAnsweredCount(f) {
  return SPC_QUESTIONS.filter((q) => f[q.key] !== null && f[q.key] !== undefined).length;
}

function spcCalcTotal(f) {
  return SPC_QUESTIONS.reduce((sum, q) => sum + (f[q.key] !== null && f[q.key] !== undefined ? Number(f[q.key]) : 0), 0);
}

async function renderJapa() {
  const todayStr = spcTodayStr();
  if (!state.spc) {
    const now = new Date();
    state.spc = {
      year: now.getFullYear(),
      month: now.getMonth(),
      selectedDate: todayStr,
      entries: spcLoadLocal(),
      loadedRemote: false,
    };
  }
  if (!state.spc.loadedRemote && state.userToken) {
    state.spc.loadedRemote = true;
    try {
      const remote = await apiJson("/api/sadhana/progress");
      const fresh = {};
      (remote.entries || []).forEach((e) => {
        if (e.entry_date) fresh[e.entry_date] = e;
      });
      state.spc.entries = fresh;
      spcSaveLocal(fresh);
    } catch (err) {
      toast(err.message || "Could not load progress cards from server.");
    }
  }

  const spc = state.spc;
  const entries = spc.entries;
  const allDates = Object.keys(entries).sort().reverse();
  const totalScoreAll = allDates.reduce((s, d) => s + Number(entries[d].total_score ?? spcCalcTotal(entries[d])), 0);
  const avgScore = allDates.length ? (totalScoreAll / allDates.length).toFixed(1) : "0.0";

  const daysInMonth = new Date(spc.year, spc.month + 1, 0).getDate();
  const firstDow = new Date(spc.year, spc.month, 1).getDay();
  const monthName = new Date(spc.year, spc.month, 1).toLocaleString("en-US", { month: "short", year: "numeric" });
  const monthPrefix = `${spc.year}-${String(spc.month + 1).padStart(2, "0")}-`;
  const missingDates = [];
  const calCells = [];
  for (let i = 0; i < firstDow; i++) calCells.push(`<span class="spc-day empty"></span>`);
  for (let d = 1; d <= daysInMonth; d++) {
    const ds = `${monthPrefix}${String(d).padStart(2, "0")}`;
    const isFilled = Boolean(entries[ds]);
    const isSel = ds === spc.selectedDate;
    const isPast = ds <= todayStr;
    if (isPast && !isFilled) missingDates.push(ds);
    const cls = ["spc-day", isFilled ? "filled" : isPast ? "missing" : "", isSel ? "selected" : ""].join(" ");
    calCells.push(`<button type="button" class="${cls}" onclick="spcSelectDate('${ds}')">${d}</button>`);
  }

  if (!spc.form || spc.form.entry_date !== spc.selectedDate) {
    spc.form = entries[spc.selectedDate]
      ? { ...entries[spc.selectedDate] }
      : spcBlankForm(spc.selectedDate);
  }
  const f = spc.form;
  const isLocked = Boolean(entries[spc.selectedDate]);
  const formTotal = isLocked ? Number(entries[spc.selectedDate].total_score ?? spcCalcTotal(entries[spc.selectedDate])) : spcCalcTotal(f);
  const answeredCount = isLocked ? SPC_QUESTIONS.length : spcAnsweredCount(f);

  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}

      <!-- Daily Sadhana Progress Card FIRST (13 Questions = 65 Marks) -->
      <div class="spc-wrap" style="margin-top:0">
        <div class="spc-summary">
          <div class="between">
            <div>
              <div style="font-size:0.75rem;color:#f0c975;font-weight:800;letter-spacing:0.1em">DAILY SADHANA PROGRESS CARD</div>
              <h2 class="serif" style="margin:2px 0 0;color:#fff;font-size:1.7rem">Hare Krishna, ${esc(state.userProfile?.full_name || "Devotee")}</h2>
            </div>
            <button class="btn btn-outline btn-sm" style="color:#fff;border-color:rgba(255,255,255,0.4)" onclick="siteNavigate('leaderboard')">2026 Leaderboard →</button>
          </div>
          <div class="spc-stats">
            <div><strong style="color:#4ade80">${allDates.length} days</strong><small>Filled</small></div>
            <div><strong style="color:#f87171">${missingDates.length} days</strong><small>Missed (${esc(monthName)})</small></div>
            <div><strong style="color:#f0c975">${totalScoreAll}</strong><small>Total Score</small></div>
            <div><strong>${avgScore} / 65</strong><small>Avg / Day</small></div>
          </div>
        </div>

        <div class="card">
          <div class="between">
            <button type="button" class="btn btn-outline btn-sm" onclick="spcShiftMonth(-1)">← Prev</button>
            <strong>${esc(monthName)}</strong>
            <button type="button" class="btn btn-outline btn-sm" onclick="spcShiftMonth(1)">Next →</button>
          </div>
          <div class="spc-cal-grid">${calCells.join("")}</div>
          ${missingDates.length > 0 ? `
            <div style="margin-top:12px">
              <small style="color:#b91c1c;font-weight:700">Missing days (tap to fill):</small>
              <div class="spc-missing-chips">
                ${missingDates.slice(0, 12).map((ds) => `<button type="button" class="spc-chip" onclick="spcSelectDate('${ds}')">${ds.slice(5)}</button>`).join("")}
              </div>
            </div>
          ` : ""}
        </div>

        <div class="card">
          <div class="between">
            <div>
              <h3 style="margin:0;font-size:1.35rem">Date: ${esc(spc.selectedDate)}</h3>
              <small style="color:${isLocked ? "#106a4a" : "var(--muted)"};font-weight:${isLocked ? "700" : "400"}">
                ${isLocked ? "Already Submitted & Locked — cannot be repeated" : `${answeredCount} / ${SPC_QUESTIONS.length} questions answered`}
              </small>
            </div>
            <span class="badge ${isLocked ? "success" : "gold"}" style="font-size:0.95rem;padding:6px 14px" id="spc-live-total">${formTotal} / 65</span>
          </div>
        </div>

        ${!state.userToken || !state.userProfile ? `
          <div class="card" style="text-align:center;padding:30px 20px;border:1.5px solid var(--gold)">
            <div style="font-size:2rem;margin-bottom:8px">🔒</div>
            <h3 style="margin:0 0 6px;font-size:1.35rem">Login Required to Fill Progress Card</h3>
            <p style="margin:0 0 18px;color:var(--muted);font-size:0.9rem">
              Only registered &amp; logged-in devotees can submit their Daily Sadhana Progress Card so it saves under your name in the Admin Panel.
            </p>
            <div class="row" style="justify-content:center">
              <button type="button" class="btn btn-primary" onclick="state.authTab='login';siteNavigate('profile')">Sign In</button>
              <button type="button" class="btn btn-outline" onclick="state.authTab='register';siteNavigate('profile')">Register First</button>
            </div>
          </div>
        ` : isLocked ? `
          <div class="card" style="border:1.5px solid #106a4a;background:rgba(16,106,74,0.08)">
            <div style="text-align:center;padding:8px 0 14px">
              <div style="font-size:1.8rem">✅</div>
              <h3 style="margin:4px 0;color:#106a4a">Progress Card Submitted!</h3>
              <p style="margin:0;font-size:0.86rem;color:var(--muted)">This date's entry is locked and cannot be submitted again. Select another missing date from the calendar above.</p>
            </div>
            <div class="stack" style="gap:6px">
              ${SPC_QUESTIONS.map((q) => `
                <div class="between" style="padding:7px 0;border-bottom:1px solid var(--border);font-size:0.88rem">
                  <span>${esc(q.title.replace(" *", ""))}</span>
                  <strong>${entries[spc.selectedDate][q.key] ?? 0} / 5</strong>
                </div>
              `).join("")}
            </div>
          </div>
        ` : `
          ${SPC_QUESTIONS.map((q) => `
            <div class="card">
              <strong>${esc(q.title)}</strong>
              <p style="margin:4px 0 0;font-size:0.82rem;color:var(--muted)">${esc(q.rubric)}</p>
              <div class="spc-q-row">
                ${q.opts.map((val) => `
                  <button type="button" class="spc-score-btn ${f[q.key] === val ? "active" : ""}" onclick="spcSetScore('${q.key}', ${val})">${val}</button>
                `).join("")}
              </div>
            </div>
          `).join("")}

          <button type="button" class="btn btn-primary btn-lg" onclick="spcSaveCard()">Save Progress Card (${formTotal} / 65)</button>
        `}

        ${allDates.length > 0 ? `
          <div class="card">
            <h3 style="margin:0 0 10px">Your Filled History (${allDates.length} days)</h3>
            <div class="stack">
              ${allDates.map((ds) => {
                const e = entries[ds];
                const sc = e.total_score ?? spcCalcTotal(e);
                return `
                  <div class="between" style="padding:8px 0;border-bottom:1px solid var(--border);cursor:pointer" onclick="spcSelectDate('${ds}')">
                    <div>
                      <strong>${esc(ds)}</strong><br>
                      <small style="color:var(--muted)">GetUp:${e.get_up} • Rounds:${e.total_rounds} • Book:${e.book_reading} • Lecture:${e.lecture_hearing}</small>
                    </div>
                    <span class="lb-days-pill">${sc} / 65</span>
                  </div>
                `;
              }).join("")}
            </div>
          </div>
        ` : ""}
      </div>

      <!-- Chanting / 108-Bead Japa Counter BELOW Progress Card -->
      <div class="japa-stage" style="margin-top:28px">
        <span class="badge gold">Daily Sadhana • Maha-Mantra</span>
        <p class="mantra-text">Hare Krishna Hare Krishna • Krishna Krishna Hare Hare<br/>Hare Rama Hare Rama • Rama Rama Hare Hare</p>
        <button id="japa-bead-btn" class="bead-button" type="button">
          <span id="japa-bead-num">${state.japa.beads}</span>
          <small>/ 108 Beads</small>
        </button>
        <div class="row" style="justify-content:center;margin-bottom:18px">
          <span class="badge success" style="font-size:0.88rem;padding:6px 14px">Rounds Today: <strong id="japa-rounds-num">${state.japa.rounds}</strong></span>
          <span class="badge blue" style="font-size:0.88rem;padding:6px 14px">Total Beads: <strong id="japa-total-num">${state.japa.total}</strong></span>
        </div>
        <div class="row" style="justify-content:center">
          <button class="btn btn-outline btn-sm" id="japa-reset-bead">Reset Round</button>
          <button class="btn btn-ghost btn-sm" id="japa-reset-all">Reset All</button>
        </div>
      </div>
    </div>
  `;

  $("#japa-bead-btn").addEventListener("click", () => {
    state.japa.beads += 1;
    state.japa.total += 1;
    if (state.japa.beads >= 108) {
      state.japa.beads = 0;
      state.japa.rounds += 1;
      toast(`Jaya! Round ${state.japa.rounds} completed!`);
    }
    saveJapa();
    $("#japa-bead-num").textContent = state.japa.beads;
    $("#japa-rounds-num").textContent = state.japa.rounds;
    $("#japa-total-num").textContent = state.japa.total;
  });
  $("#japa-reset-bead").addEventListener("click", () => {
    state.japa.beads = 0;
    saveJapa();
    $("#japa-bead-num").textContent = 0;
  });
  $("#japa-reset-all").addEventListener("click", () => {
    if (!confirm("Reset all Japa counts?")) return;
    state.japa = { beads: 0, rounds: 0, total: 0 };
    saveJapa();
    renderJapa();
  });
}

window.spcSelectDate = (ds) => {
  state.spc.selectedDate = ds;
  state.spc.form = state.spc.entries[ds] ? { ...state.spc.entries[ds] } : spcBlankForm(ds);
  renderJapa();
};

window.spcShiftMonth = (delta) => {
  const d = new Date(state.spc.year, state.spc.month + delta, 1);
  state.spc.year = d.getFullYear();
  state.spc.month = d.getMonth();
  renderJapa();
};

window.spcSetScore = (key, val) => {
  state.spc.form[key] = val;
  renderJapa();
};

window.spcSaveCard = async () => {
  if (!state.userToken || !state.userProfile) {
    toast("Please sign in or register first to submit your Progress Card.");
    navigate("profile");
    return;
  }
  const ds = state.spc.selectedDate;
  if (state.spc.entries[ds]) {
    toast(`Already submitted for ${ds}. Duplicate entry not allowed.`);
    return;
  }
  const missingQ = SPC_QUESTIONS.filter((q) => state.spc.form[q.key] === null || state.spc.form[q.key] === undefined);
  if (missingQ.length > 0) {
    toast(`Please answer all 13 questions (${missingQ.length} remaining).`);
    return;
  }
  const f = { ...state.spc.form, entry_date: ds };
  f.total_score = spcCalcTotal(f);
  const pct = ((f.total_score / 65) * 100).toFixed(1);

  showLoader("Saving Progress Card...");
  try {
    await apiJson("/api/sadhana/progress", { method: "POST", body: JSON.stringify(f) });
    hideLoader();
  } catch (err) {
    hideLoader();
    toast(err.message || "Could not save progress card.");
    return;
  }
  state.spc.entries[ds] = f;
  spcSaveLocal(state.spc.entries);
  renderJapa();

  openModal(
    "Hare Krishna! Progress Card Submitted",
    `
      <div style="text-align:center;padding:8px 0">
        <div style="font-size:2.8rem;margin-bottom:6px">🙏</div>
        <div style="font-size:0.86rem;color:var(--muted);margin-bottom:10px">Date: <strong>${esc(ds)}</strong></div>
        <div style="display:inline-block;background:linear-gradient(135deg,#132a42,#1c3d5e);color:#fff;padding:16px 32px;border-radius:18px;border:2px solid #c8942c;margin-bottom:14px">
          <div style="font-size:0.75rem;color:#f0c975;font-weight:800;letter-spacing:0.1em">TODAY'S SCORE</div>
          <div style="font-size:2.1rem;font-weight:800">${f.total_score} / 65</div>
          <div style="font-size:0.85rem;color:#7ae5aa;font-weight:700">${pct}% Complete</div>
        </div>
        <p style="margin:0 0 16px;font-size:0.88rem;color:var(--muted)">
          Your Sadhana Progress Card has been saved and locked for this date. Keep chanting Hare Krishna and stay steady!
        </p>
        <button type="button" class="btn btn-primary" onclick="document.getElementById('site-modal-backdrop').classList.add('hidden')">Jaya! Done</button>
      </div>
    `
  );
};

// ---------- User Account / Auth (No SMS Verification) ----------
function renderAccount() {
  if (state.recoveryToken) {
    renderResetPasswordForm();
    return;
  }
  if (state.userProfile) {
    renderUserProfileView();
    return;
  }
  const isLive = state.sync?.source === "supabase";
  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}
      <div class="card auth-card">
        <div style="text-align:center;margin-bottom:16px">
          <img src="/static/logo.png" alt="Brajdham Bhakti Centre" style="height:44px;width:auto;max-width:210px;object-fit:contain;margin-bottom:10px" />
          <h2 class="serif" style="margin:0;font-size:1.9rem">Hare Krishna</h2>
          <p style="margin:2px 0 0;color:var(--muted);font-size:0.88rem">Welcome to Brajdham Bhakti Centre</p>
        </div>
        ${!isLive ? `<div class="banner-note" style="margin-bottom:14px">Running in <strong>Preview Mode</strong>. Connect Supabase on Vercel to enable real user registration, login, and email password reset.</div>` : ""}
        <div class="tab-row">
          <button class="tab-btn ${state.authTab === "login" ? "active" : ""}" onclick="setAuthTab('login')">Sign In</button>
          <button class="tab-btn ${state.authTab === "register" ? "active" : ""}" onclick="setAuthTab('register')">Register</button>
          <button class="tab-btn ${state.authTab === "forgot" ? "active" : ""}" onclick="setAuthTab('forgot')">Reset Password</button>
        </div>
        <div id="auth-panel-body"></div>
      </div>
    </div>
  `;

  if (state.authTab === "login") renderLoginPanel();
  else if (state.authTab === "register") renderRegisterPanel();
  else renderForgotPanel();
}

window.setAuthTab = (tab) => {
  state.authTab = tab;
  renderAccount();
};

function renderLoginPanel() {
  $("#auth-panel-body").innerHTML = `
    <form id="web-login-form" class="stack" autocomplete="off">
      <label>
        <span>Email Address or Mobile Number *</span>
        <div class="input-with-action">
          <input id="wl-identifier" name="identifier" value="" autocomplete="off" autocorrect="off" autocapitalize="none" spellcheck="false" required placeholder="you@gmail.com or 10-digit mobile" />
          <button type="button" class="input-action-btn" onclick="document.getElementById('wl-identifier').value='';document.getElementById('wl-identifier').focus();">Clear</button>
        </div>
      </label>
      <label>
        <span>Password *</span>
        <div class="input-with-action">
          <input type="password" id="wl-pass" name="password" value="" autocomplete="new-password" required placeholder="Enter your password" />
          <button type="button" class="input-action-btn" data-toggle-pass="wl-pass">Show</button>
        </div>
      </label>
      <div id="wl-error" class="banner-error hidden"></div>
      <button type="submit" class="btn btn-primary btn-lg">Sign In</button>
      <div class="between">
        <button type="button" class="btn btn-ghost btn-sm" onclick="setAuthTab('forgot')">Forgot Password?</button>
        <button type="button" class="btn btn-outline btn-sm" onclick="setAuthTab('register')">New user? Register First</button>
      </div>
    </form>
  `;
  wirePasswordToggles($("#auth-panel-body"));
  $("#web-login-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#wl-error");
    errEl.classList.add("hidden");
    const fd = new FormData(e.target);
    try {
      const data = await apiJson("/api/web/auth/login", {
        method: "POST",
        _noAuth: true,
        body: JSON.stringify(Object.fromEntries(fd.entries())),
      });
      state.userToken = data.access_token;
      state.userRefreshToken = data.refresh_token || "";
      state.userProfile = data.profile;
      localStorage.setItem("brajdham_user_token", state.userToken);
      if (state.userRefreshToken) localStorage.setItem("brajdham_user_refresh_token", state.userRefreshToken);
      updateAuthHeader();
      toast(`Hare Krishna, ${state.userProfile.full_name}!`);
      navigate("home");
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    }
  });
}

function renderRegisterPanel() {
  $("#auth-panel-body").innerHTML = `
    <form id="web-reg-form" class="stack">
      <label><span>Full Name *</span><input name="full_name" required placeholder="Your full name" /></label>
      <label><span>Email Address *</span><input type="email" name="email" required placeholder="you@example.com" /></label>
      <label><span>Mobile Number *</span><input name="mobile_number" required placeholder="10-digit mobile number" /></label>
      <div class="grid-2">
        <label><span>City</span><input name="city" placeholder="Vrindavan" /></label>
        <label><span>Spiritual Name (Optional)</span><input name="spiritual_name" placeholder="Optional" /></label>
      </div>
      <div class="grid-2">
        <label><span>Spiritual Journey</span>
          <select name="spiritual_journey">
            <option>New to spirituality</option>
            <option>Interested in Krishna consciousness</option>
            <option>Practising devotee</option>
            <option>Initiated devotee</option>
          </select>
        </label>
        <label><span>Daily Japa Rounds</span>
          <select name="daily_japa_rounds">
            <option>1 – 2 rounds</option>
            <option selected>4 rounds</option>
            <option>8 rounds</option>
            <option>16 rounds</option>
          </select>
        </label>
      </div>
      <label><span>Preferred Language</span>
        <select name="preferred_language">
          <option>English</option>
          <option>Hindi (हिन्दी)</option>
          <option>Gujarati (ગુજરાતી)</option>
          <option>Bengali (বাংলা)</option>
        </select>
      </label>
      <div class="grid-2">
        <label>
          <span>Create Password *</span>
          <div class="input-with-action">
            <input type="password" id="wr-pass" name="password" minlength="8" required placeholder="Min 8 characters" />
            <button type="button" class="input-action-btn" data-toggle-pass="wr-pass">Show</button>
          </div>
        </label>
        <label>
          <span>Confirm Password *</span>
          <div class="input-with-action">
            <input type="password" id="wr-confirm" name="confirm_password" minlength="8" required placeholder="Re-enter password" />
            <button type="button" class="input-action-btn" data-toggle-pass="wr-confirm">Show</button>
          </div>
        </label>
      </div>
      <div id="wr-error" class="banner-error hidden"></div>
      <button type="submit" class="btn btn-primary btn-lg">Complete Registration</button>
    </form>
  `;
  wirePasswordToggles($("#auth-panel-body"));
  $("#web-reg-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#wr-error");
    errEl.classList.add("hidden");
    const fd = new FormData(e.target);
    const body = Object.fromEntries(fd.entries());
    if (body.password !== body.confirm_password) {
      errEl.textContent = "Passwords do not match.";
      errEl.classList.remove("hidden");
      return;
    }
    try {
      const data = await apiJson("/api/web/auth/register", {
        method: "POST",
        _noAuth: true,
        body: JSON.stringify(body),
      });
      state.userToken = data.access_token || "";
      state.userRefreshToken = data.refresh_token || "";
      state.userProfile = data.profile;
      if (state.userToken) localStorage.setItem("brajdham_user_token", state.userToken);
      if (state.userRefreshToken) localStorage.setItem("brajdham_user_refresh_token", state.userRefreshToken);
      updateAuthHeader();
      toast("Hare Krishna! Registration complete.");
      navigate("home");
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    }
  });
}

function renderForgotPanel() {
  const recErr = state.recoveryError || "";
  $("#auth-panel-body").innerHTML = `
    <form id="web-forgot-form" class="stack">
      <p style="margin:0;color:var(--muted);font-size:0.88rem">Enter your registered email address and we will send a secure password reset link to your inbox.</p>
      <label><span>Registered Email Address *</span><input type="email" name="email" required placeholder="you@example.com" /></label>
      <div id="wf-error" class="banner-error ${recErr ? "" : "hidden"}">${escapeHtml(recErr)}</div>
      <div id="wf-ok" class="banner-info hidden"></div>
      <button type="submit" class="btn btn-primary btn-lg">Send Password Reset Link</button>
    </form>
  `;
  state.recoveryError = "";
  $("#web-forgot-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#wf-error");
    const okEl = $("#wf-ok");
    errEl.classList.add("hidden");
    okEl.classList.add("hidden");
    const fd = new FormData(e.target);
    try {
      const res = await apiJson("/api/web/auth/forgot-password", {
        method: "POST",
        _noAuth: true,
        body: JSON.stringify({ email: fd.get("email"), redirect_to: window.location.origin + "/" }),
      });
      okEl.textContent = res.message;
      okEl.classList.remove("hidden");
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    }
  });
}

function renderResetPasswordForm() {
  $("#app-main").innerHTML = `
    <div class="container">
      <div class="card auth-card">
        <h2 class="serif" style="margin:0 0 6px;font-size:1.9rem">Create New Password</h2>
        <p style="margin:0 0 16px;color:var(--muted);font-size:0.88rem">Set a strong password (minimum 8 characters) for your Brajdham account.</p>
        <form id="web-reset-form" class="stack">
          <label>
            <span>New Password</span>
            <div class="input-with-action">
              <input type="password" id="wres-pass" minlength="8" required />
              <button type="button" class="input-action-btn" data-toggle-pass="wres-pass">Show</button>
            </div>
          </label>
          <label>
            <span>Confirm New Password</span>
            <div class="input-with-action">
              <input type="password" id="wres-confirm" minlength="8" required />
              <button type="button" class="input-action-btn" data-toggle-pass="wres-confirm">Show</button>
            </div>
          </label>
          <div id="wres-error" class="banner-error hidden"></div>
          <div id="wres-ok" class="banner-info hidden"></div>
          <button type="submit" class="btn btn-primary btn-lg">Save New Password</button>
        </form>
      </div>
    </div>
  `;
  wirePasswordToggles($("#app-main"));
  $("#web-reset-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errEl = $("#wres-error");
    const okEl = $("#wres-ok");
    errEl.classList.add("hidden");
    okEl.classList.add("hidden");
    const p1 = $("#wres-pass").value;
    const p2 = $("#wres-confirm").value;
    if (p1 !== p2) {
      errEl.textContent = "Passwords do not match.";
      errEl.classList.remove("hidden");
      return;
    }
    try {
      const res = await apiJson("/api/web/auth/reset-password", {
        method: "POST",
        _noAuth: true,
        body: JSON.stringify({ access_token: state.recoveryToken, new_password: p1 }),
      });
      okEl.textContent = res.message;
      okEl.classList.remove("hidden");
      state.recoveryToken = "";
      history.replaceState(null, "", window.location.pathname);
      setTimeout(() => { state.authTab = "login"; renderAccount(); }, 1600);
    } catch (err) {
      errEl.textContent = err.message;
      errEl.classList.remove("hidden");
    }
  });
}

function renderUserProfileView() {
  const p = state.userProfile || {};
  $("#app-main").innerHTML = `
    <div class="container">
      ${backBar("Back to Home")}
      <div class="card auth-card">
        <div class="between" style="margin-bottom:16px">
          <div>
            <h2 class="serif" style="margin:0;font-size:1.9rem">${esc(p.full_name || "Devotee")}</h2>
            <p style="margin:2px 0 0;color:var(--muted);font-size:0.86rem">${esc(p.email || "")}</p>
          </div>
          <span class="badge success">${esc(p.status || "active")}</span>
        </div>
        <form id="web-prof-form" class="stack">
          <label><span>Full Name</span><input name="full_name" value="${esc(p.full_name || "")}" required /></label>
          <div class="grid-2">
            <label><span>Mobile Number</span><input name="mobile_number" value="${esc(p.mobile_number || "")}" /></label>
            <label><span>City</span><input name="city" value="${esc(p.city || "")}" /></label>
          </div>
          <label><span>Spiritual Name</span><input name="spiritual_name" value="${esc(p.spiritual_name || "")}" /></label>
          <div class="grid-2">
            <label><span>Spiritual Journey</span><input name="spiritual_journey" value="${esc(p.spiritual_journey || "New to spirituality")}" /></label>
            <label><span>Daily Japa Rounds</span><input name="daily_japa_rounds" value="${esc(p.daily_japa_rounds || "4 rounds")}" /></label>
          </div>
          <label><span>Preferred Language</span><input name="preferred_language" value="${esc(p.preferred_language || "English")}" /></label>
          <div class="row">
            <button type="submit" class="btn btn-primary">Save Changes</button>
            <button type="button" class="btn btn-outline" id="web-logout-btn">Sign Out</button>
          </div>
          <div style="border-top:1px solid var(--border);margin-top:14px;padding-top:12px">
            <button type="button" class="btn btn-outline btn-sm" id="web-delete-acc-btn" style="color:var(--danger);border-color:rgba(185,28,28,0.4)">Delete Account</button>
          </div>
        </form>
      </div>
    </div>
  `;
  $("#web-prof-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    try {
      const res = await apiJson("/api/web/auth/profile", {
        method: "PUT",
        body: JSON.stringify(Object.fromEntries(fd.entries())),
      });
      state.userProfile = res.profile;
      updateAuthHeader();
      toast("Profile updated successfully");
    } catch (err) {
      toast(err.message);
    }
  });
  $("#web-logout-btn").addEventListener("click", () => window.siteHomeLogout());
  $("#web-delete-acc-btn").addEventListener("click", () => {
    openModal(
      "Are you sure you want to delete your account?",
      `
        <form id="web-del-form" class="stack">
          <p style="margin:0;color:var(--muted);font-size:0.88rem">
            This action is permanent and cannot be undone. Enter your account password to confirm deletion.
          </p>
          <label>
            <span>Account Password *</span>
            <div class="input-with-action">
              <input type="password" id="wdel-pass" required placeholder="Enter your account password" />
              <button type="button" class="input-action-btn" data-toggle-pass="wdel-pass">Show</button>
            </div>
          </label>
          <div id="wdel-error" class="banner-error hidden"></div>
          <div class="row">
            <button type="submit" class="btn btn-primary" style="background:var(--danger)">Delete Permanently</button>
            <button type="button" class="btn btn-outline" onclick="document.getElementById('site-modal-backdrop').classList.add('hidden')">Cancel</button>
          </div>
        </form>
      `
    );
    wirePasswordToggles($("#site-modal-body"));
    $("#web-del-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const errEl = $("#wdel-error");
      errEl.classList.add("hidden");
      const pw = $("#wdel-pass").value;
      if (!pw) {
        errEl.textContent = "Account password is required to delete.";
        errEl.classList.remove("hidden");
        return;
      }
      showLoader("Deleting your account permanently...");
      try {
        await apiJson("/api/web/auth/delete-account", {
          method: "POST",
          body: JSON.stringify({ password: pw }),
        });
        hideLoader();
        closeModal();
        logoutUserLocal();
        toast("Your account has been permanently deleted.");
        navigate("home");
      } catch (err) {
        hideLoader();
        errEl.textContent = err.message;
        errEl.classList.remove("hidden");
      }
    });
  });
}

// ---------- Boot ----------
async function boot() {
  const savedTheme = localStorage.getItem("brajdham_site_theme") || "light";
  document.documentElement.setAttribute("data-theme", savedTheme);

  $("#theme-toggle").addEventListener("click", () => {
    const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
    document.documentElement.setAttribute("data-theme", next);
    localStorage.setItem("brajdham_site_theme", next);
  });

  $("#site-modal-close").addEventListener("click", closeModal);
  $("#header-logout-btn")?.addEventListener("click", () => window.siteHomeLogout());
  $("#site-modal-backdrop").addEventListener("click", (e) => {
    if (e.target.id === "site-modal-backdrop") closeModal();
  });

  document.querySelectorAll("[data-nav]").forEach((el) => {
    el.addEventListener("click", (e) => {
      e.preventDefault();
      navigate(el.dataset.nav);
    });
  });

  window.addEventListener("popstate", (e) => {
    clearInterval(state.bannerTimer);
    if (e.state && e.state.view) {
      state.view = e.state.view;
      state.subId = e.state.subId || null;
    } else {
      const parts = window.location.hash.replace(/^#/, "").split("/");
      state.view = parts[0] || "home";
      state.subId = parts[1] || null;
    }
    state.historyStack.pop();
    setActiveNav(state.view);
    renderCurrentView();
  });

  // Restore session if token exists
  if (state.userToken) {
    try {
      const me = await apiJson("/api/web/auth/me");
      state.userProfile = me.profile;
      updateAuthHeader();
    } catch {
      logoutUserLocal();
    }
  }

  await fetchLiveData(false);

  // Check if opened via Supabase email password reset link
  const hashParams = new URLSearchParams(window.location.hash.replace(/^#/, ""));
  const hashToken = hashParams.get("access_token");
  const hashType = hashParams.get("type");
  if (hashToken && (hashType === "recovery" || hashType === "invite" || hashType === "magiclink")) {
    state.recoveryToken = hashToken;
    state.recoveryError = "";
    state.view = "account";
    setActiveNav("account");
    renderCurrentView();
    return;
  }

  // Handle expired or already-used Supabase recovery links clearly
  const hashError = hashParams.get("error") || hashParams.get("error_code");
  if (hashError) {
    const desc = (hashParams.get("error_description") || "").replace(/\+/g, " ");
    state.recoveryError =
      hashParams.get("error_code") === "otp_expired" || /expired|invalid/i.test(desc)
        ? "This password reset link has already been used or has expired. Please request a new reset link below."
        : (desc || "Password reset link is invalid or expired. Please request a new one below.");
    state.authTab = "forgot";
    state.view = "account";
    history.replaceState({ view: "account", subId: null }, "", "#account");
    setActiveNav("account");
    renderCurrentView();
    return;
  }

  const parts = window.location.hash.replace(/^#/, "").split("/");
  const validViews = ["home", "explore", "leaderboard", "courses", "course-detail", "education", "events", "sadhana", "japa", "profile", "account"];
  if (parts[0] && validViews.includes(parts[0])) {
    state.view = parts[0];
    state.subId = parts[1] || null;
  }
  history.replaceState({ view: state.view, subId: state.subId }, "", window.location.hash || "#home");
  setActiveNav(state.view);
  renderCurrentView();
}

boot();
