/* OpenChord Official Website — Interactive Engine */

(function () {
  "use strict";

  const DATA = window.OPENCHORD_DATA;
  if (!DATA) return;

  const state = {
    trackIndex: 0,
    isPlaying: true,
    elapsed: 72,
    activeDeck: "vinyl",
    liked: true,
    progressStyle: "classic",
    showcaseMode: "desktop",
    desktopShot: "home",
    deckFilter: "all",
    activeSkin: null,
    downloadFilter: "all",
    detectedOs: "windows",
    dsp: new Set(["usb", "autoeq", "stage", "eq10"]),
    floatingLyricsOn: true,
    vinylAngle: 0,
    reelAngle: 0,
    phase: 0,
    fftLevels: new Array(44).fill(0.25),
    liveReleaseAssets: {}
  };

  const DESKTOP_SHOTS = {
    home: {
      src: "./assets/desktop-home.png",
      title: "OpenChord Desktop · Home & Discovery",
      alt: "OpenChord Desktop Home and Discovery interface"
    },
    player: {
      src: "./assets/desktop-player.png",
      title: "OpenChord Desktop · Hardware & Modern Now Playing",
      alt: "OpenChord Desktop Now Playing hardware deck view"
    },
    audiolab: {
      src: "./assets/desktop-audiolab.png",
      title: "OpenChord Desktop · Mochy Audio Lab EQ & DSP",
      alt: "OpenChord Desktop Audio Lab equalizer and DSP studio"
    },
    banner: {
      src: "./assets/banner-desktop.png",
      title: "OpenChord Desktop · Full Studio Showcase",
      alt: "OpenChord Desktop multi-view showcase banner"
    }
  };

  // DOM helpers
  const $ = (sel) => document.querySelector(sel);
  const $$ = (sel) => Array.from(document.querySelectorAll(sel));

  function formatTime(sec) {
    const s = Math.max(0, Math.floor(sec));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return `${String(m).padStart(2, "0")}:${String(r).padStart(2, "0")}`;
  }

  function currentTrack() {
    return DATA.tracks[state.trackIndex];
  }

  // 1. OS Detection
  function detectOS() {
    const ua = (navigator.userAgent || "").toLowerCase();
    const plat = (navigator.platform || "").toLowerCase();
    if (ua.includes("android")) return "android";
    if (ua.includes("linux") && !ua.includes("android")) return "linux";
    if (plat.includes("win") || ua.includes("windows")) return "windows";
    return "windows";
  }

  function applyDetectedOsUi() {
    state.detectedOs = detectOS();
    const labelMap = {
      windows: { cta: "Download for Windows", nav: "Windows .exe", note: "Detected OS: Windows x64 — highlighting Setup & Portable builds" },
      linux: { cta: "Download for Linux", nav: "Linux AppImage", note: "Detected OS: Linux x86_64 — highlighting AppImage & .deb builds" },
      android: { cta: "Download for Android", nav: "Android APK", note: "Detected OS: Android — highlighting arm64-v8a & Universal APKs" }
    };
    const info = labelMap[state.detectedOs] || labelMap.windows;
    const heroCta = $("#heroCtaText");
    const navDl = $(".nav-dl-label");
    const osNote = $("#osDetectNote");
    if (heroCta) heroCta.textContent = info.cta;
    if (navDl) navDl.textContent = info.nav;
    if (osNote) osNote.textContent = info.note;
  }

  // 2. Adaptive Cover-Driven Global Theme
  function applyTrackTheme(index) {
    state.trackIndex = (index + DATA.tracks.length) % DATA.tracks.length;
    const track = currentTrack();
    state.elapsed = Math.min(state.elapsed, track.duration - 5);
    if (state.elapsed < 10) state.elapsed = Math.floor(track.duration * 0.25);

    const root = document.documentElement;
    root.style.setProperty("--accent", track.accent);
    root.style.setProperty("--accent-2", track.accent2);
    root.style.setProperty("--accent-soft", track.accentSoft);
    root.style.setProperty("--glow", track.glow);

    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) metaTheme.setAttribute("content", "#080809");

    $("#activeThemeMeta").textContent = `${track.themeLabel} · ${track.accent}`;
    $("#simQualityBadge").textContent = `${track.format} · ${track.sampleRate}`;
    $("#simTrackTitle").textContent = track.title;
    $("#simTrackArtist").textContent = `${track.artist} · ${track.provider}`;
    $("#simDuration").textContent = formatTime(track.duration);
    $("#vinylLabelTitle").textContent = track.title;
    $("#cassetteTrackLabel").textContent = `TAPE I · CHROME · ${track.title.toUpperCase()}`;
    $("#classicTitle").textContent = track.title;
    $("#classicArtist").textContent = track.album;
    $("#fpTitle").textContent = track.title;
    $("#fpSub").textContent = `${track.artist} · ${track.sampleRate}`;

    $$("#heroTrackPills .track-pill").forEach((pill, idx) => {
      pill.classList.toggle("active", idx === state.trackIndex);
      pill.setAttribute("aria-selected", idx === state.trackIndex ? "true" : "false");
    });

    renderLyricsLists();
    updateTimeReadouts();
  }

  function renderTrackPills() {
    const container = $("#heroTrackPills");
    container.innerHTML = DATA.tracks
      .map(
        (t, idx) => `
      <button class="track-pill ${idx === 0 ? "active" : ""}" data-track-idx="${idx}" role="tab" aria-selected="${idx === 0}">
        <span class="track-swatch" style="background: linear-gradient(135deg, ${t.accent}, ${t.accent2});"></span>
        <span class="track-pill-text">
          <strong>${idx + 1}. ${t.themeLabel}</strong>
          <span>${t.title} · ${t.artist}</span>
        </span>
      </button>`
      )
      .join("");

    container.addEventListener("click", (e) => {
      const btn = e.target.closest(".track-pill");
      if (!btn) return;
      applyTrackTheme(Number(btn.dataset.trackIdx));
    });
  }

  // 3. Hero Mini-Decks + Lyrics Sync
  function setActiveDeck(deckId) {
    state.activeDeck = deckId;
    $$("#heroDeckTabs .sim-tab").forEach((tab) => {
      const active = tab.dataset.deck === deckId;
      tab.classList.toggle("active", active);
      tab.setAttribute("aria-selected", active ? "true" : "false");
    });
    $$(".deck-view").forEach((view) => {
      view.classList.toggle("active", view.id === `deckView-${deckId}`);
    });
  }

  function getActiveLyricIndex() {
    const lines = currentTrack().lyrics;
    let activeIdx = 0;
    for (let i = 0; i < lines.length; i++) {
      if (state.elapsed >= lines[i].time) activeIdx = i;
    }
    return activeIdx;
  }

  function renderLyricsLists() {
    const track = currentTrack();
    const activeIdx = getActiveLyricIndex();
    const renderInto = (el) => {
      if (!el) return;
      el.innerHTML = track.lyrics
        .map((line, i) => {
          const wordsHtml = line.words
            .map((w, wi) => `<span class="${i === activeIdx && wi <= Math.floor((state.elapsed - line.time) / 2.2) ? "word-lit" : ""}">${w}</span>`)
            .join(" ");
          return `<button type="button" class="lyric-line-btn ${i === activeIdx ? "active" : ""}" data-seek="${line.time}">${wordsHtml}</button>`;
        })
        .join("");
    };

    renderInto($("#heroLyricsLines"));
    renderInto($("#bentoLyricsList"));

    const activeLine = track.lyrics[activeIdx];
    const floatingEl = $("#floatingActiveLine");
    if (floatingEl && activeLine) {
      floatingEl.textContent = activeLine.words.join(" ");
    }
  }

  function updateLyricsHighlightOnly() {
    const track = currentTrack();
    const activeIdx = getActiveLyricIndex();
    const line = track.lyrics[activeIdx];
    const updateList = (el) => {
      if (!el) return;
      const btns = el.querySelectorAll(".lyric-line-btn");
      btns.forEach((btn, i) => {
        btn.classList.toggle("active", i === activeIdx);
        if (i === activeIdx && line) {
          const litCount = Math.max(1, Math.floor((state.elapsed - line.time) / 2.2) + 1);
          const spans = btn.querySelectorAll("span");
          spans.forEach((sp, wi) => sp.classList.toggle("word-lit", wi < litCount));
        }
      });
    };
    updateList($("#heroLyricsLines"));
    updateList($("#bentoLyricsList"));
    if (line && $("#floatingActiveLine")) {
      $("#floatingActiveLine").textContent = line.words.join(" ");
    }
  }

  function updateTimeReadouts() {
    const track = currentTrack();
    const ratio = Math.min(1, Math.max(0, state.elapsed / track.duration));
    $("#simElapsed").textContent = formatTime(state.elapsed);
    $("#walkmanClock").textContent = formatTime(state.elapsed);
    $("#heroScrubber").value = Math.round(ratio * 1000);
    $("#progressStageTime").textContent = `${Math.round(ratio * 100)}% · ${formatTime(state.elapsed)}`;

    // Tonearm sweeps smoothly across vinyl record radius (6deg -> 30deg)
    const armAngle = state.isPlaying ? 8 + ratio * 22 : -4;
    $("#tonearmAssembly").style.transform = `rotate(${armAngle.toFixed(2)}deg)`;
  }

  function togglePlayback(forceState) {
    state.isPlaying = typeof forceState === "boolean" ? forceState : !state.isPlaying;
    $("#heroPlayBtn").classList.toggle("playing", state.isPlaying);
    $("#fpPlayBtn").textContent = state.isPlaying ? "❚❚" : "▶";
  }

  function toggleLike() {
    state.liked = !state.liked;
    [$("#heroLikeBtn"), $("#fpLikeBtn")].forEach((btn) => {
      if (!btn) return;
      btn.classList.toggle("liked", state.liked);
      btn.classList.toggle("active", state.liked);
      btn.setAttribute("aria-pressed", state.liked ? "true" : "false");
      btn.classList.add("pop");
      setTimeout(() => btn.classList.remove("pop"), 220);
    });
  }

  // 4. Showcase & 8 Progress Bar Styles Canvas
  function renderProgressStyleButtons() {
    const grid = $("#progressStylePills");
    grid.innerHTML = DATA.progressStyles
      .map(
        (ps) => `
      <button type="button" class="progress-style-btn ${ps.id === state.progressStyle ? "active" : ""}" data-pstyle="${ps.id}">
        <strong>${ps.name}</strong>
        <span>${ps.desc}</span>
      </button>`
      )
      .join("");

    grid.addEventListener("click", (e) => {
      const btn = e.target.closest(".progress-style-btn");
      if (!btn) return;
      state.progressStyle = btn.dataset.pstyle;
      const obj = DATA.progressStyles.find((x) => x.id === state.progressStyle);
      if (obj) $("#activeProgressStyleName").textContent = `${obj.name} · ${obj.desc}`;
      $$("#progressStylePills .progress-style-btn").forEach((b) =>
        b.classList.toggle("active", b.dataset.pstyle === state.progressStyle)
      );
    });
  }

  function getCssVar(name) {
    return getComputedStyle(document.documentElement).getPropertyValue(name).trim() || "#F4A91E";
  }

  function drawProgressCanvas() {
    const canvas = $("#progressStyleCanvas");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    const w = canvas.width;
    const h = canvas.height;
    const pad = 22;
    const trackW = w - pad * 2;
    const cy = h / 2;
    const ratio = Math.min(1, Math.max(0, state.elapsed / currentTrack().duration));
    const fillX = pad + trackW * ratio;
    const accent = getCssVar("--accent");
    const accent2 = getCssVar("--accent-2");
    const accentSoft = getCssVar("--accent-soft");
    const amp = state.isPlaying ? 1 : 0.15;

    ctx.clearRect(0, 0, w, h);

    const grad = ctx.createLinearGradient(pad, 0, w - pad, 0);
    grad.addColorStop(0, accent);
    grad.addColorStop(1, accent2);

    const style = state.progressStyle;

    if (style === "classic") {
      ctx.lineCap = "round";
      ctx.lineWidth = 6;
      ctx.strokeStyle = "rgba(255,255,255,0.12)";
      ctx.beginPath();
      ctx.moveTo(pad, cy);
      ctx.lineTo(w - pad, cy);
      ctx.stroke();

      ctx.strokeStyle = grad;
      ctx.beginPath();
      ctx.moveTo(pad, cy);
      ctx.lineTo(fillX, cy);
      ctx.stroke();

      ctx.fillStyle = "#ffffff";
      ctx.beginPath();
      ctx.arc(fillX, cy, 8, 0, Math.PI * 2);
      ctx.fill();
    } else if (style === "wavy") {
      ctx.lineCap = "round";
      ctx.lineWidth = 5;
      ctx.strokeStyle = "rgba(255,255,255,0.12)";
      ctx.beginPath();
      ctx.moveTo(fillX, cy);
      ctx.lineTo(w - pad, cy);
      ctx.stroke();

      ctx.strokeStyle = grad;
      ctx.beginPath();
      for (let x = pad; x <= fillX; x += 3) {
        const y = cy + Math.sin((x - pad) * 0.065 - state.phase * 4.5) * 7 * amp;
        if (x === pad) ctx.moveTo(x, y);
        else ctx.lineTo(x, y);
      }
      ctx.stroke();

      ctx.fillStyle = accentSoft;
      ctx.beginPath();
      ctx.arc(fillX, cy, 7.5, 0, Math.PI * 2);
      ctx.fill();
    } else if (style === "equalizer_bars") {
      const bars = 56;
      const step = trackW / bars;
      for (let i = 0; i < bars; i++) {
        const bx = pad + i * step;
        const active = bx <= fillX;
        const n = 0.35 + 0.65 * Math.abs(Math.sin(i * 0.55 + state.phase * 3.8 * amp));
        const bh = active ? 8 + n * 24 : 8 + (i % 3) * 3;
        ctx.fillStyle = active ? grad : "rgba(255,255,255,0.12)";
        ctx.beginPath();
        ctx.roundRect(bx, cy - bh / 2, step * 0.58, bh, 3);
        ctx.fill();
      }
    } else if (style === "neon_glow") {
      ctx.lineCap = "round";
      ctx.lineWidth = 5;
      ctx.strokeStyle = "rgba(255,255,255,0.1)";
      ctx.beginPath();
      ctx.moveTo(pad, cy);
      ctx.lineTo(w - pad, cy);
      ctx.stroke();

      ctx.save();
      ctx.shadowColor = accent;
      ctx.shadowBlur = 18;
      ctx.strokeStyle = grad;
      ctx.lineWidth = 6;
      ctx.beginPath();
      ctx.moveTo(pad, cy);
      ctx.lineTo(fillX, cy);
      ctx.stroke();
      ctx.fillStyle = "#ffffff";
      ctx.beginPath();
      ctx.arc(fillX, cy, 9, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    } else if (style === "segmented_pills") {
      const segs = 28;
      const step = trackW / segs;
      for (let i = 0; i < segs; i++) {
        const sx = pad + i * step;
        const active = sx + step * 0.5 <= fillX;
        const isPlayhead = Math.abs(sx - fillX) < step;
        const hBar = isPlayhead ? 16 : active ? 10 : 7;
        ctx.fillStyle = active ? grad : "rgba(255,255,255,0.12)";
        ctx.beginPath();
        ctx.roundRect(sx, cy - hBar / 2, step * 0.72, hBar, 5);
        ctx.fill();
      }
    } else if (style === "dot_matrix") {
      const cols = 48;
      const step = trackW / cols;
      for (let i = 0; i < cols; i++) {
        const dx = pad + i * step + step * 0.3;
        const active = dx <= fillX;
        for (let row = -1; row <= 1; row++) {
          const dy = cy + row * 9;
          const pulse = active && Math.abs(dx - fillX) < 18 ? 3.5 : 2.3;
          ctx.fillStyle = active ? (row === 0 ? accent : accentSoft) : "rgba(255,255,255,0.13)";
          ctx.beginPath();
          ctx.arc(dx, dy, pulse, 0, Math.PI * 2);
          ctx.fill();
        }
      }
    } else if (style === "dual_ribbon") {
      ctx.lineWidth = 4;
      ctx.strokeStyle = "rgba(255,255,255,0.1)";
      ctx.beginPath();
      ctx.moveTo(pad, cy - 4);
      ctx.lineTo(w - pad, cy - 4);
      ctx.moveTo(pad, cy + 4);
      ctx.lineTo(w - pad, cy + 4);
      ctx.stroke();

      ctx.strokeStyle = accent;
      ctx.beginPath();
      ctx.moveTo(pad, cy - 4);
      ctx.lineTo(fillX, cy - 4);
      ctx.stroke();

      ctx.strokeStyle = accent2;
      ctx.beginPath();
      ctx.moveTo(pad, cy + 4);
      ctx.lineTo(fillX, cy + 4);
      ctx.stroke();

      ctx.fillStyle = "#ffffff";
      ctx.fillRect(fillX - 2, cy - 13, 4, 26);
    } else if (style === "stepped_vu") {
      const blocks = 36;
      const step = trackW / blocks;
      for (let i = 0; i < blocks; i++) {
        const bx = pad + i * step;
        const active = bx <= fillX;
        const isPeak = i > blocks * 0.78;
        ctx.fillStyle = active ? (isPeak ? accent2 : accent) : "rgba(255,255,255,0.1)";
        ctx.fillRect(bx, cy - 8, step * 0.7, 16);
      }
      ctx.fillStyle = "#ffffff";
      ctx.save();
      ctx.translate(fillX, cy);
      ctx.rotate(Math.PI / 4);
      ctx.fillRect(-7, -7, 14, 14);
      ctx.restore();
    }
  }

  // 5. 16 Player Layouts Gallery + .deckskin.json Swatches
  function renderDeckArtSvg(layout, skin) {
    const colors = layout.category === "hardware" && skin ? skin : layout.defaultColors;
    const bg = colors.pageBg;
    const panel = colors.panelBg;
    const acc = colors.accent;

    const artMap = {
      classic_walkman: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="18" y="8" width="184" height="104" rx="14" fill="${bg}" stroke="rgba(255,255,255,0.22)" stroke-width="2"/>
          <rect x="28" y="18" width="52" height="22" rx="4" fill="${panel}" opacity="0.9"/>
          <rect x="90" y="18" width="102" height="22" rx="4" fill="#efe0bb"/>
          <line x1="115" y1="38" x2="122" y2="21" stroke="#c62828" stroke-width="2"/>
          <line x1="164" y1="38" x2="171" y2="21" stroke="#c62828" stroke-width="2"/>
          <rect x="28" y="48" width="164" height="44" rx="8" fill="#14171f"/>
          <circle cx="72" cy="70" r="13" fill="#e5e7eb" stroke="#374151" stroke-width="3"/>
          <circle cx="148" cy="70" r="13" fill="#e5e7eb" stroke="#374151" stroke-width="3"/>
          <rect x="96" y="62" width="28" height="16" rx="3" fill="${acc}"/>
        </svg>`,
      soundman_iii: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="64" y="6" width="92" height="108" rx="14" fill="${bg}" stroke="rgba(255,255,255,0.22)" stroke-width="2"/>
          <rect x="74" y="16" width="50" height="88" rx="8" fill="${panel}" stroke="rgba(255,255,255,0.16)"/>
          <circle cx="99" cy="44" r="11" fill="#181a20" stroke="${acc}" stroke-width="3"/>
          <circle cx="99" cy="78" r="11" fill="#181a20" stroke="${acc}" stroke-width="3"/>
          <rect x="132" y="20" width="14" height="16" rx="3" fill="${acc}"/>
          <rect x="132" y="42" width="14" height="16" rx="3" fill="#e5e7eb"/>
          <rect x="132" y="64" width="14" height="36" rx="7" fill="#181a20"/>
        </svg>`,
      compact_deck: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="40" y="8" width="140" height="104" rx="22" fill="${bg}" stroke="rgba(255,255,255,0.22)" stroke-width="2"/>
          <circle cx="110" cy="56" r="38" fill="${panel}" stroke="rgba(255,255,255,0.2)"/>
          <circle cx="110" cy="56" r="30" fill="none" stroke="${acc}" stroke-width="3" stroke-dasharray="18 8"/>
          <circle cx="110" cy="56" r="10" fill="#0d0f14" stroke="#e5e7eb" stroke-width="2"/>
          <rect x="70" y="96" width="80" height="10" rx="4" fill="#111318"/>
          <rect x="78" y="98" width="24" height="6" rx="2" fill="${acc}"/>
        </svg>`,
      vinyl_deck: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="24" y="8" width="172" height="104" rx="12" fill="${bg}" stroke="rgba(255,255,255,0.22)" stroke-width="2"/>
          <circle cx="94" cy="60" r="42" fill="#111317" stroke="#2d313a" stroke-width="2"/>
          <circle cx="94" cy="60" r="28" fill="none" stroke="rgba(255,255,255,0.12)" stroke-width="1"/>
          <circle cx="94" cy="60" r="15" fill="${acc}"/>
          <circle cx="94" cy="60" r="3.5" fill="#111317"/>
          <circle cx="164" cy="26" r="9" fill="#d1d5db"/>
          <line x1="164" y1="26" x2="132" y2="78" stroke="#9ca3af" stroke-width="3" stroke-linecap="round"/>
          <rect x="126" y="74" width="10" height="14" rx="2" fill="${acc}"/>
        </svg>`,
      floppy_deck: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="26" y="8" width="168" height="104" rx="12" fill="${bg}" stroke="rgba(255,255,255,0.2)" stroke-width="2"/>
          <rect x="38" y="18" width="144" height="54" rx="6" fill="#091009" stroke="${acc}" stroke-width="1.5"/>
          <text x="48" y="36" fill="${acc}" font-family="monospace" font-size="11">A:\\&gt; PLAY.FLAC</text>
          <rect x="48" y="46" width="96" height="8" rx="2" fill="${acc}" opacity="0.8"/>
          <rect x="48" y="82" width="124" height="14" rx="4" fill="#121418"/>
          <rect x="150" y="86" width="10" height="6" rx="2" fill="${acc}"/>
        </svg>`,
      reel_deck: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="22" y="8" width="176" height="104" rx="12" fill="${bg}" stroke="rgba(255,255,255,0.2)" stroke-width="2"/>
          <circle cx="72" cy="46" r="28" fill="#d1d5db" stroke="#374151" stroke-width="3"/>
          <circle cx="148" cy="46" r="28" fill="#d1d5db" stroke="#374151" stroke-width="3"/>
          <circle cx="72" cy="46" r="7" fill="#181a20"/>
          <circle cx="148" cy="46" r="7" fill="#181a20"/>
          <rect x="92" y="78" width="36" height="22" rx="4" fill="${panel}" stroke="${acc}"/>
          <rect x="34" y="84" width="42" height="14" rx="3" fill="#efe0bb"/>
          <rect x="144" y="84" width="42" height="14" rx="3" fill="#efe0bb"/>
        </svg>`,
      boombox: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <path d="M68 18 L68 8 L152 8 L152 18" fill="none" stroke="#9ca3af" stroke-width="4" stroke-linecap="round"/>
          <rect x="14" y="20" width="192" height="90" rx="14" fill="${bg}" stroke="rgba(255,255,255,0.22)" stroke-width="2"/>
          <circle cx="52" cy="66" r="26" fill="#14161b" stroke="${acc}" stroke-width="2"/>
          <circle cx="52" cy="66" r="10" fill="#2d313a"/>
          <circle cx="168" cy="66" r="26" fill="#14161b" stroke="${acc}" stroke-width="2"/>
          <circle cx="168" cy="66" r="10" fill="#2d313a"/>
          <rect x="86" y="40" width="48" height="36" rx="6" fill="#121418"/>
          <rect x="90" y="84" width="40" height="12" rx="4" fill="${acc}"/>
        </svg>`,
      hifi_rack: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="18" y="16" width="184" height="88" rx="10" fill="${bg}" stroke="rgba(255,255,255,0.2)" stroke-width="2"/>
          <rect x="28" y="28" width="124" height="34" rx="5" fill="#091318" stroke="${acc}" stroke-opacity="0.5"/>
          <rect x="36" y="42" width="10" height="14" fill="${acc}"/>
          <rect x="50" y="36" width="10" height="20" fill="${acc}"/>
          <rect x="64" y="46" width="10" height="10" fill="${acc}"/>
          <rect x="78" y="34" width="10" height="22" fill="${acc}"/>
          <rect x="92" y="40" width="10" height="16" fill="${acc}"/>
          <circle cx="176" cy="46" r="14" fill="${panel}" stroke="${acc}" stroke-width="2"/>
          <rect x="28" y="72" width="164" height="16" rx="4" fill="${panel}"/>
        </svg>`,
      deck_shell: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="16" y="10" width="188" height="100" rx="10" fill="${bg}" stroke="${acc}" stroke-width="1.5"/>
          <rect x="24" y="18" width="60" height="84" rx="5" fill="${panel}" stroke="${acc}" stroke-opacity="0.4"/>
          <rect x="90" y="18" width="54" height="84" rx="5" fill="${panel}" stroke="${acc}" stroke-opacity="0.4"/>
          <rect x="150" y="18" width="46" height="84" rx="5" fill="${panel}" stroke="${acc}" stroke-opacity="0.4"/>
          <circle cx="54" cy="48" r="16" fill="${acc}" opacity="0.85"/>
          <rect x="98" y="30" width="38" height="6" rx="2" fill="${acc}"/>
          <rect x="98" y="44" width="28" height="6" rx="2" fill="${acc}" opacity="0.6"/>
        </svg>`,
      turntable: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="16" y="8" width="188" height="104" rx="16" fill="${bg}" stroke="rgba(255,255,255,0.12)"/>
          <circle cx="88" cy="60" r="42" fill="#0e1015" stroke="${acc}" stroke-width="1.5"/>
          <circle cx="88" cy="60" r="14" fill="${acc}"/>
          <line x1="158" y1="24" x2="124" y2="76" stroke="#e5e7eb" stroke-width="3" stroke-linecap="round"/>
          <rect x="148" y="84" width="42" height="16" rx="8" fill="${acc}"/>
        </svg>`,
      poster: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="16" y="8" width="188" height="104" rx="16" fill="${bg}"/>
          <circle cx="110" cy="52" r="34" fill="${panel}" stroke="${acc}" stroke-width="4" stroke-dasharray="160 60"/>
          <circle cx="110" cy="52" r="20" fill="${acc}" opacity="0.85"/>
          <rect x="54" y="96" width="112" height="6" rx="3" fill="${acc}"/>
        </svg>`,
      timeline: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="16" y="8" width="188" height="104" rx="16" fill="${bg}"/>
          <text x="28" y="54" fill="${acc}" font-family="sans-serif" font-weight="700" font-size="30">01:42</text>
          <text x="28" y="82" fill="rgba(255,255,255,0.45)" font-family="sans-serif" font-size="11">TIMELINE · AGSL FLUID</text>
          <rect x="140" y="24" width="48" height="72" rx="10" fill="${panel}" stroke="${acc}" stroke-opacity="0.5"/>
        </svg>`,
      lyrics_stage: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="16" y="8" width="188" height="104" rx="16" fill="${bg}"/>
          <rect x="32" y="26" width="110" height="10" rx="5" fill="rgba(255,255,255,0.22)"/>
          <rect x="32" y="48" width="154" height="14" rx="7" fill="${acc}"/>
          <rect x="32" y="74" width="128" height="10" rx="5" fill="rgba(255,255,255,0.22)"/>
        </svg>`,
      bedside_clock: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="16" y="8" width="188" height="104" rx="16" fill="#040405" stroke="rgba(255,255,255,0.12)"/>
          <text x="44" y="72" fill="${acc}" font-family="monospace" font-weight="700" font-size="38">23:45</text>
          <text x="72" y="94" fill="rgba(255,255,255,0.45)" font-family="monospace" font-size="10">OLED BURN-IN SAFE</text>
        </svg>`,
      bedside_tiles: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="16" y="8" width="188" height="104" rx="16" fill="${bg}"/>
          <rect x="26" y="18" width="84" height="84" rx="10" fill="${panel}" stroke="${acc}"/>
          <rect x="118" y="18" width="76" height="38" rx="10" fill="${panel}"/>
          <rect x="118" y="64" width="76" height="38" rx="10" fill="${acc}" opacity="0.25"/>
        </svg>`,
      ipod_classic: `
        <svg viewBox="0 0 220 120" aria-hidden="true">
          <rect x="74" y="6" width="72" height="108" rx="12" fill="#d4d7de" stroke="#6b7280" stroke-width="2"/>
          <rect x="82" y="14" width="56" height="38" rx="4" fill="#182230"/>
          <rect x="92" y="22" width="20" height="22" rx="2" fill="${acc}"/>
          <circle cx="110" cy="82" r="22" fill="#ffffff" stroke="#9ca3af" stroke-width="1.5"/>
          <circle cx="110" cy="82" r="8" fill="#d4d7de"/>
        </svg>`
    };

    return {
      bg,
      svg: artMap[layout.id] || artMap.classic_walkman
    };
  }

  function renderLayoutsGrid() {
    const grid = $("#layoutsGrid");
    const filtered = DATA.layouts.filter((l) => state.deckFilter === "all" || l.category === state.deckFilter);
    grid.innerHTML = filtered
      .map((l) => {
        const art = renderDeckArtSvg(l, state.activeSkin);
        return `
        <article class="layout-card">
          <div class="layout-art" style="background: radial-gradient(circle at 50% 35%, color-mix(in srgb, ${art.bg} 70%, #0b0c10), #090a0d);">
            ${art.svg}
          </div>
          <div class="layout-body">
            <span class="layout-badge mono">${l.badge}</span>
            <h3>${l.name}</h3>
            <p>${l.desc}</p>
          </div>
        </article>`;
      })
      .join("");
  }

  function renderDeckskinSwatches() {
    const wrap = $("#deckskinSwatches");
    wrap.innerHTML = DATA.deckskins
      .map(
        (s) => `
      <button type="button" class="swatch-chip ${state.activeSkin && state.activeSkin.id === s.id ? "active" : ""}" data-skin-id="${s.id}" title="${s.id}.deckskin.json">
        <span class="swatch-dot" style="background:${s.pageBg};"><i style="background:${s.accent};"></i></span>
        <span>${s.name}</span>
      </button>`
      )
      .join("");

    wrap.addEventListener("click", (e) => {
      const btn = e.target.closest(".swatch-chip");
      if (!btn) return;
      const skin = DATA.deckskins.find((s) => s.id === btn.dataset.skinId);
      state.activeSkin = skin || null;
      $("#activeSkinId").textContent = skin ? `${skin.id}.deckskin.json (${skin.name})` : "default (per-deck factory)";
      $("#resetSkinBtn").hidden = !skin;
      $$("#deckskinSwatches .swatch-chip").forEach((c) =>
        c.classList.toggle("active", skin && c.dataset.skinId === skin.id)
      );
      renderLayoutsGrid();
    });

    $("#resetSkinBtn").addEventListener("click", () => {
      state.activeSkin = null;
      $("#activeSkinId").textContent = "default (per-deck factory)";
      $("#resetSkinBtn").hidden = true;
      $$("#deckskinSwatches .swatch-chip").forEach((c) => c.classList.remove("active"));
      renderLayoutsGrid();
    });

    const drawer = $("#all42Drawer");
    drawer.innerHTML = DATA.all42ColorwayNames
      .map((id) => `<span class="all42-id">${id}.deckskin.json</span>`)
      .join("");

    $("#toggleAll42Btn").addEventListener("click", () => {
      drawer.hidden = !drawer.hidden;
      $("#toggleAll42Btn").textContent = drawer.hidden ? "Inspect all 42 colorway IDs" : "Hide 42 colorway IDs";
    });
  }

  // 6. Audio Lab Live Canvas FFT
  function drawFftCanvas() {
    const canvas = $("#fftCanvas");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    const w = canvas.width;
    const h = canvas.height;
    const accent = getCssVar("--accent");
    const accent2 = getCssVar("--accent-2");

    ctx.clearRect(0, 0, w, h);

    // Subtle dB grid lines
    ctx.strokeStyle = "rgba(255,255,255,0.06)";
    ctx.lineWidth = 1;
    for (let y = 26; y < h; y += 34) {
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(w, y);
      ctx.stroke();
    }

    const bars = state.fftLevels.length;
    const gap = 4;
    const bw = (w - gap * (bars - 1)) / bars;
    const bassBoost = state.dsp.has("eq10") ? 1.25 : 0.92;
    const spatial = state.dsp.has("stage") || state.dsp.has("8d") ? 1.15 : 1.0;
    const activeFactor = state.isPlaying ? 1.0 : 0.16;

    const grad = ctx.createLinearGradient(0, h, 0, 12);
    grad.addColorStop(0, accent2);
    grad.addColorStop(1, accent);

    for (let i = 0; i < bars; i++) {
      const freqShape = (i < 12 ? bassBoost : 1.0) * (i > 24 ? spatial : 1.0);
      const target =
        activeFactor *
        Math.min(
          0.95,
          (0.24 +
            0.36 * Math.abs(Math.sin(state.phase * 3.1 + i * 0.34)) +
            0.25 * Math.abs(Math.cos(state.phase * 5.2 - i * 0.21))) *
            freqShape *
            (1 - i / (bars * 1.65))
        );
      state.fftLevels[i] += (target - state.fftLevels[i]) * 0.22;

      const bh = Math.max(6, state.fftLevels[i] * (h - 18));
      const x = i * (bw + gap);
      const y = h - bh;

      ctx.fillStyle = grad;
      ctx.beginPath();
      ctx.roundRect(x, y, bw, bh, 3);
      ctx.fill();
    }
  }

  // 7. Downloads Hub + Live GitHub API
  function renderDownloads() {
    const grid = $("#downloadsGrid");
    const items = DATA.downloads.filter((d) => {
      if (state.downloadFilter === "all") return true;
      if (state.downloadFilter === "tv-wear") return d.os === "tv" || d.os === "wear";
      return d.os === state.downloadFilter;
    });

    grid.innerHTML = items
      .map((d) => {
        const isDetected = d.os === state.detectedOs;
        const liveAsset = state.liveReleaseAssets[d.filename];
        const href = liveAsset ? liveAsset.browser_download_url : `${DATA.releaseBaseUrl}${d.filename}`;
        const sizeMb = liveAsset ? `${(liveAsset.size / (1024 * 1024)).toFixed(1)} MB` : "GitHub Release";
        const dlCount = liveAsset && typeof liveAsset.download_count === "number" ? ` · ${liveAsset.download_count.toLocaleString()} pulls` : "";
        return `
        <article class="dl-card ${isDetected ? "recommended-os" : ""}">
          <div>
            <div class="dl-badges">
              ${isDetected ? `<span class="dl-badge detected mono">Auto-detected</span>` : ""}
              <span class="dl-badge mono">${d.badge}</span>
            </div>
            <h3>${d.platformLabel}</h3>
            <code class="dl-filename">${d.filename}</code>
            <p class="dl-notes">${d.notes}</p>
          </div>
          <div class="dl-card-foot">
            <span class="dl-meta mono">${sizeMb}${dlCount}</span>
            <a href="${href}" target="_blank" rel="noopener noreferrer" class="btn btn-accent btn-sm">Download</a>
          </div>
        </article>`;
      })
      .join("");
  }

  async function fetchLiveGitHubData() {
    try {
      const repoRes = await fetch(`https://api.github.com/repos/${DATA.repo}`);
      if (repoRes.ok) {
        const repoJson = await repoRes.json();
        if (typeof repoJson.stargazers_count === "number") {
          $("#githubStarCount").textContent = repoJson.stargazers_count.toLocaleString();
        }
      }
    } catch (_) {
      // Offline / rate-limit graceful fallback
    }

    try {
      const relRes = await fetch(`https://api.github.com/repos/${DATA.repo}/releases`);
      if (relRes.ok) {
        const releases = await relRes.json();
        if (Array.isArray(releases) && releases.length > 0) {
          const latest = releases[0];
          if (latest.tag_name) $("#liveReleaseTag").textContent = latest.tag_name;
          if (latest.name) $("#liveReleaseTitle").textContent = `Latest Official Release · ${latest.name}`;
          if (Array.isArray(latest.assets)) {
            latest.assets.forEach((a) => {
              if (a.name) state.liveReleaseAssets[a.name] = a;
            });
            renderDownloads();
          }
        }
      }
    } catch (_) {
      // Keep v1.10.7 fallback links
    }
  }

  // 8. Wire Events & Animation Loop
  function initInteractions() {
    // Mobile nav drawer
    const menuBtn = $("#mobileMenuBtn");
    const drawer = $("#mobileDrawer");
    menuBtn.addEventListener("click", () => {
      const open = drawer.hidden;
      drawer.hidden = !open;
      menuBtn.setAttribute("aria-expanded", String(open));
    });
    drawer.addEventListener("click", (e) => {
      if (e.target.tagName === "A") drawer.hidden = true;
    });

    // Scroll progress bar
    window.addEventListener(
      "scroll",
      () => {
        const docH = document.documentElement.scrollHeight - window.innerHeight;
        const pct = docH > 0 ? (window.scrollY / docH) * 100 : 0;
        $("#scrollProgress").style.width = `${Math.min(100, Math.max(0, pct))}%`;
      },
      { passive: true }
    );

    // Hero Deck tabs & transport
    $("#heroDeckTabs").addEventListener("click", (e) => {
      const tab = e.target.closest(".sim-tab");
      if (tab) setActiveDeck(tab.dataset.deck);
    });

    $("#heroPlayBtn").addEventListener("click", () => togglePlayback());
    $("#fpPlayBtn").addEventListener("click", () => togglePlayback());
    $("#heroPrevBtn").addEventListener("click", () => applyTrackTheme(state.trackIndex - 1));
    $("#heroNextBtn").addEventListener("click", () => applyTrackTheme(state.trackIndex + 1));
    $("#heroLikeBtn").addEventListener("click", toggleLike);
    $("#fpLikeBtn").addEventListener("click", toggleLike);

    // Walkman mechanical keys
    $("#deckView-walkman").addEventListener("click", (e) => {
      const key = e.target.closest(".mech-key");
      if (!key) return;
      if (key.dataset.action === "toggle") togglePlayback();
      if (key.dataset.action === "prev") applyTrackTheme(state.trackIndex - 1);
      if (key.dataset.action === "next") applyTrackTheme(state.trackIndex + 1);
    });

    // Hero scrubber
    $("#heroScrubber").addEventListener("input", (e) => {
      state.elapsed = (Number(e.target.value) / 1000) * currentTrack().duration;
      updateTimeReadouts();
      updateLyricsHighlightOnly();
    });

    // Progress canvas seek
    const progCanvas = $("#progressStyleCanvas");
    const seekCanvas = (clientX) => {
      const rect = progCanvas.getBoundingClientRect();
      const pad = 22 * (rect.width / progCanvas.width);
      const ratio = Math.min(1, Math.max(0, (clientX - rect.left - pad) / (rect.width - pad * 2)));
      state.elapsed = ratio * currentTrack().duration;
      updateTimeReadouts();
      updateLyricsHighlightOnly();
    };
    let draggingCanvas = false;
    progCanvas.addEventListener("pointerdown", (e) => {
      draggingCanvas = true;
      seekCanvas(e.clientX);
    });
    window.addEventListener("pointermove", (e) => {
      if (draggingCanvas) seekCanvas(e.clientX);
    });
    window.addEventListener("pointerup", () => {
      draggingCanvas = false;
    });

    // Lyrics click-to-seek (both hero and bento)
    [$("#heroLyricsLines"), $("#bentoLyricsList")].forEach((list) => {
      if (!list) return;
      list.addEventListener("click", (e) => {
        const btn = e.target.closest(".lyric-line-btn");
        if (!btn) return;
        state.elapsed = Number(btn.dataset.seek);
        togglePlayback(true);
        updateTimeReadouts();
        updateLyricsHighlightOnly();
      });
    });

    // Showcase platform & screenshot tabs
    $("#platformModeTabs").addEventListener("click", (e) => {
      const btn = e.target.closest(".seg-tab");
      if (!btn) return;
      state.showcaseMode = btn.dataset.mode;
      $$("#platformModeTabs .seg-tab").forEach((b) => {
        b.classList.toggle("active", b === btn);
        b.setAttribute("aria-selected", b === btn ? "true" : "false");
      });
      const stage = $("#showcaseStage");
      stage.classList.remove("mode-desktop", "mode-mobile", "mode-both");
      stage.classList.add(`mode-${state.showcaseMode}`);
    });

    $("#desktopViewTabs").addEventListener("click", (e) => {
      const btn = e.target.closest(".seg-tab");
      if (!btn) return;
      const shot = DESKTOP_SHOTS[btn.dataset.shot];
      if (!shot) return;
      $$("#desktopViewTabs .seg-tab").forEach((b) => {
        b.classList.toggle("active", b === btn);
        b.setAttribute("aria-selected", b === btn ? "true" : "false");
      });
      const img = $("#desktopShowcaseImg");
      img.src = shot.src;
      img.alt = shot.alt;
      $("#desktopFrameTitle").textContent = shot.title;
      if (state.showcaseMode === "mobile") {
        $("#platformModeTabs .seg-tab[data-mode='desktop']").click();
      }
    });

    // 16 Layouts filter
    $("#deckFilterTabs").addEventListener("click", (e) => {
      const btn = e.target.closest(".seg-tab");
      if (!btn) return;
      state.deckFilter = btn.dataset.filter;
      $$("#deckFilterTabs .seg-tab").forEach((b) => {
        b.classList.toggle("active", b === btn);
        b.setAttribute("aria-selected", b === btn ? "true" : "false");
      });
      renderLayoutsGrid();
    });

    // Audio Lab DSP toggles
    $("#dspToggles").addEventListener("click", (e) => {
      const chip = e.target.closest(".dsp-chip");
      if (!chip) return;
      const key = chip.dataset.dsp;
      if (state.dsp.has(key)) state.dsp.delete(key);
      else state.dsp.add(key);
      chip.classList.toggle("active", state.dsp.has(key));

      const usb = state.dsp.has("usb");
      $("#dacStatusPill").textContent = usb
        ? `USB EXCL · ${currentTrack().sampleRate.replace(" ", "")}`
        : "SYSTEM MIXER · 48kHz";
      $("#fftModeSummary").textContent = `${state.dsp.size} DSP active · ${usb ? "Bit-perfect USB pass-through" : "Software mixer active"}`;
    });

    // Floating Lyrics toggle
    $("#toggleFloatingDemo").addEventListener("click", () => {
      state.floatingLyricsOn = !state.floatingLyricsOn;
      $("#toggleFloatingDemo").textContent = `Floating Pill: ${state.floatingLyricsOn ? "ON" : "OFF"}`;
      $("#floatingLyricsPill").classList.toggle("hidden-pill", !state.floatingLyricsOn);
    });

    // Health ping simulation
    $("#runHealthCheckBtn").addEventListener("click", () => {
      const badges = $$("#sourceModulesList .health-badge");
      badges.forEach((b, i) => {
        b.textContent = "Checking...";
        setTimeout(() => {
          b.textContent = i === 3 ? "Ready" : `${18 + Math.floor(Math.random() * 26)}ms · OK`;
        }, 250 + i * 110);
      });
    });

    // Song recognition sonar
    $("#sonarIdentifyBtn").addEventListener("click", () => {
      const btn = $("#sonarIdentifyBtn");
      const res = $("#sonarResultText");
      btn.classList.add("scanning");
      res.textContent = "Listening for acoustic fingerprint...";
      setTimeout(() => {
        btn.classList.remove("scanning");
        const t = currentTrack();
        res.textContent = `Match: ${t.title} — ${t.artist} (99% confidence)`;
      }, 1350);
    });

    // Download OS filter tabs
    $("#downloadOsTabs").addEventListener("click", (e) => {
      const btn = e.target.closest(".seg-tab");
      if (!btn) return;
      state.downloadFilter = btn.dataset.os;
      $$("#downloadOsTabs .seg-tab").forEach((b) => {
        b.classList.toggle("active", b === btn);
        b.setAttribute("aria-selected", b === btn ? "true" : "false");
      });
      renderDownloads();
    });
  }

  let lastFrameTime = performance.now();
  function tick(now) {
    const dt = Math.min(0.1, (now - lastFrameTime) / 1000);
    lastFrameTime = now;
    state.phase += dt;

    if (state.isPlaying) {
      state.elapsed += dt;
      if (state.elapsed >= currentTrack().duration) {
        applyTrackTheme(state.trackIndex + 1);
        state.elapsed = 0;
      }
      state.vinylAngle = (state.vinylAngle + dt * 62) % 360;
      state.reelAngle = (state.reelAngle + dt * 115) % 360;
      $("#vinylPlatter").style.transform = `rotate(${state.vinylAngle.toFixed(1)}deg)`;
      $("#tapeReelL").style.transform = `rotate(${state.reelAngle.toFixed(1)}deg)`;
      $("#tapeReelR").style.transform = `rotate(${state.reelAngle.toFixed(1)}deg)`;
      $("#fpDisc").style.transform = `rotate(${state.vinylAngle.toFixed(1)}deg)`;

      const vuL = -16 + Math.sin(state.phase * 7.2) * 18 + Math.cos(state.phase * 11) * 7;
      const vuR = -14 + Math.cos(state.phase * 6.5) * 18 + Math.sin(state.phase * 9.5) * 7;
      $("#vuNeedleL").style.transform = `rotate(${vuL.toFixed(1)}deg)`;
      $("#vuNeedleR").style.transform = `rotate(${vuR.toFixed(1)}deg)`;

      updateTimeReadouts();
      updateLyricsHighlightOnly();
    } else {
      $("#vuNeedleL").style.transform = "rotate(-30deg)";
      $("#vuNeedleR").style.transform = "rotate(-30deg)";
    }

    drawProgressCanvas();
    drawFftCanvas();
    requestAnimationFrame(tick);
  }

  // Boot
  applyDetectedOsUi();
  renderTrackPills();
  renderProgressStyleButtons();
  renderDeckskinSwatches();
  renderLayoutsGrid();
  renderDownloads();
  applyTrackTheme(0);
  togglePlayback(true);
  initInteractions();
  fetchLiveGitHubData();
  requestAnimationFrame(tick);
})();
