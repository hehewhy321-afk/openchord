/* OpenChord Official Website Runtime — App-First Interactive Edition */

(function () {
  "use strict";

  const DATA = window.OPENCHORD_DATA;
  if (!DATA) return;

  const state = {
    trackIndex: 0,
    isPlaying: true,
    progressSec: 41,
    activeDeck: "lyrics_stage",
    progressStyle: "wavy",
    layoutFilter: "all",
    activeSkin: DATA.deckskins[0],
    platformMode: "mobile",
    desktopView: "home",
    floatingEnabled: true,
    liked: true,
    dsp: {
      usb: true,
      autoeq: true,
      eq: true,
      "8d": false,
      stage: true,
      reverb: false,
      loudness: false
    }
  };

  const navDescriptions = {
    home: "Home · Fanned 3D Song Deck, Quick Picks & Pull-to-Refresh shelves.",
    explore: "Explore · Charts, Moods & Genres, New Releases & Editorial picks.",
    library: "Library · Liked Songs, Playlists, Offline FLAC Downloads & Local folders.",
    audiolab: "Audio Lab · 10-band & Parametric AutoEQ, 13-effect Mixer, 8D & USB DAC."
  };

  const desktopViews = {
    home: { src: "./assets/desktop-home.png", caption: "OpenChord Desktop · Home & Discovery" },
    player: { src: "./assets/desktop-player.png", caption: "OpenChord Desktop · VinylDeck Now Playing" },
    audiolab: { src: "./assets/desktop-audiolab.png", caption: "OpenChord Desktop · Audio Lab EQ" },
    banner: { src: "./assets/banner-desktop.png", caption: "OpenChord Desktop · Windows & Linux Suite" }
  };

  function $(id) { return document.getElementById(id); }

  function formatTime(sec) {
    const s = Math.max(0, Math.floor(sec));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return m + ":" + (r < 10 ? "0" + r : r);
  }

  function applyTrackTheme(track) {
    const root = document.documentElement.style;
    root.setProperty("--accent", track.accent);
    root.setProperty("--accent-2", track.accent2);
    root.setProperty("--accent-soft", track.accentSoft);
    root.setProperty("--glow", track.glow);
    root.setProperty("--glow-soft", track.glowSoft);
  }

  function currentTrack() {
    return DATA.tracks[state.trackIndex] || DATA.tracks[0];
  }

  function getActiveLyricIndex(track) {
    let idx = 0;
    for (let i = 0; i < track.lyrics.length; i++) {
      if (state.progressSec >= track.lyrics[i].time) idx = i;
    }
    return idx;
  }

  function renderTrackPills() {
    const el = $("trackPills");
    if (!el) return;
    el.innerHTML = DATA.tracks.map((t, idx) => `
      <button class="track-pill ${idx === state.trackIndex ? "is-active" : ""}" data-track="${idx}">
        <span class="track-dot" style="background:${t.accent}"></span>
        <span>${t.title}</span>
      </button>
    `).join("");

    el.querySelectorAll("[data-track]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.trackIndex = Number(btn.dataset.track);
        state.progressSec = Math.min(41, currentTrack().duration - 10);
        syncAll();
      });
    });
  }

  function renderPhoneViewport() {
    const container = $("phoneContent");
    if (!container) return;
    const track = currentTrack();
    const activeIdx = getActiveLyricIndex(track);

    if (state.activeDeck === "lyrics_stage") {
      const visible = track.lyrics.slice(Math.max(0, activeIdx - 1), activeIdx + 4);
      container.innerHTML = `
        <div class="phone-lyrics-stage">
          <div class="phone-lyrics-header mono">
            <span>Synced Lyrics · ${track.provider}</span>
            <span>${track.format}</span>
          </div>
          ${visible.map((line) => {
            const origIdx = track.lyrics.indexOf(line);
            const isActive = origIdx === activeIdx;
            return `<div class="phone-lyric-line ${isActive ? "is-active" : ""}" data-seek="${line.time}">${line.words.map((w, wi) => `<span class="word ${isActive && wi < 3 ? "is-lit" : ""}">${w}</span>`).join(" ")}</div>`;
          }).join("")}
        </div>`;
      container.querySelectorAll("[data-seek]").forEach(row => {
        row.addEventListener("click", () => {
          state.progressSec = Number(row.dataset.seek);
          syncTimeAndLyrics();
        });
      });
    } else if (state.activeDeck === "home_stack") {
      const prev = DATA.tracks[(state.trackIndex + DATA.tracks.length - 1) % DATA.tracks.length];
      const next = DATA.tracks[(state.trackIndex + 1) % DATA.tracks.length];
      container.innerHTML = `
        <div class="phone-stack-stage">
          <div class="fan-stack">
            <div class="fan-card c-left"><span>${prev.title}</span></div>
            <div class="fan-card c-right"><span>${next.title}</span></div>
            <div class="fan-card c-center"><span>${track.title}</span></div>
          </div>
          <div class="stack-caption">
            <strong>Home 3D Song Stack</strong>
            <span>Direct track picks · Instant gesture swap</span>
          </div>
        </div>`;
    } else if (state.activeDeck === "vinyl_deck") {
      const angle = state.isPlaying ? -2 + ((state.progressSec / track.duration) * 16) : -22;
      container.innerHTML = `
        <div class="phone-vinyl-stage">
          <div class="vinyl-platter-wrap">
            <div class="vinyl-disc ${state.isPlaying ? "" : "is-paused"}">
              <div class="vinyl-label"><div class="vinyl-spindle"></div></div>
            </div>
            <div class="tonearm" style="transform:rotate(${angle}deg)">
              <div class="tonearm-pivot"></div>
              <div class="tonearm-rod"></div>
              <div class="tonearm-head"></div>
            </div>
          </div>
          <span class="mono muted" style="font-size:0.72rem">OPENDECK · 33⅓ RPM · GROOVE SYNC</span>
        </div>`;
    } else {
      container.innerHTML = `
        <div class="phone-walkman-stage ${state.isPlaying ? "" : "is-paused"}">
          <div class="walkman-top">
            <div class="vu-meters">
              <div class="vu-box"><div class="vu-needle"></div></div>
              <div class="vu-box"><div class="vu-needle"></div></div>
            </div>
            <div class="dseg-timer mono">-${formatTime(track.duration - state.progressSec)}</div>
          </div>
          <div class="cassette-window">
            <div class="spool"></div>
            <div class="spool"></div>
          </div>
          <span class="mono muted" style="font-size:0.68rem;text-align:center">CLASSIC WALKMAN · ${track.sampleRate}</span>
        </div>`;
    }
  }

  function renderProgressMarkup(styleId) {
    if (styleId === "wavy") {
      return `<div class="pb-wrap"><svg viewBox="0 0 220 20" width="100%" height="20" preserveAspectRatio="none"><path d="M0,10 Q15,2 30,10 T60,10 T90,10 T120,10" fill="none" stroke="var(--accent)" stroke-width="3" stroke-linecap="round"/><line x1="120" y1="10" x2="220" y2="10" stroke="rgba(255,255,255,0.16)" stroke-width="3" stroke-linecap="round"/><circle cx="120" cy="10" r="4.5" fill="#ffffff"/></svg></div>`;
    }
    if (styleId === "equalizer_bars") {
      const heights = [38, 62, 85, 55, 92, 70, 48, 88, 64, 96, 52, 74, 42, 68, 50, 35];
      return `<div class="pb-wrap"><div class="pb-eq">${heights.map((h, i) => `<span class="${i < 10 ? "on" : ""}" style="height:${Math.round((h / 100) * 18)}px"></span>`).join("")}</div></div>`;
    }
    if (styleId === "neon_glow") {
      return `<div class="pb-wrap"><div class="pb-neon"><div class="pb-neon-fill"></div></div></div>`;
    }
    if (styleId === "segmented_pills") {
      return `<div class="pb-wrap"><div class="pb-segments">${Array.from({ length: 12 }, (_, i) => `<span class="${i < 7 ? "on" : i === 7 ? "head" : ""}"></span>`).join("")}</div></div>`;
    }
    if (styleId === "dot_matrix") {
      return `<div class="pb-wrap"><div class="pb-dots">${Array.from({ length: 16 }, (_, i) => `<span class="${i < 9 ? "on" : i === 9 ? "head" : ""}"></span>`).join("")}</div></div>`;
    }
    if (styleId === "dual_ribbon") {
      return `<div class="pb-wrap"><div class="pb-dual"><div class="pb-dual-fill"></div><div class="pb-dual-needle"></div></div></div>`;
    }
    if (styleId === "stepped_vu") {
      return `<div class="pb-wrap"><div class="pb-vu">${Array.from({ length: 14 }, (_, i) => `<span class="${i < 7 ? "on" : i < 9 ? "hot" : ""}"></span>`).join("")}</div></div>`;
    }
    return `<div class="pb-wrap"><div class="pb-classic"><div class="pb-classic-fill"></div></div></div>`;
  }

  function renderProgressStyles() {
    const grid = $("progressStylesGrid");
    const preview = $("studioProgressCanvas");
    const nameEl = $("studioStyleName");
    const activeStyle = DATA.progressStyles.find(s => s.id === state.progressStyle) || DATA.progressStyles[1];

    if (nameEl) nameEl.textContent = activeStyle.name;
    if (preview) preview.innerHTML = renderProgressMarkup(activeStyle.id);

    if (grid) {
      grid.innerHTML = DATA.progressStyles.map(s => `
        <button class="pstyle-card ${s.id === state.progressStyle ? "is-active" : ""}" data-pstyle="${s.id}">
          <div class="pstyle-title">
            <span>${s.name}</span>
            <span class="mono muted" style="font-size:0.7rem">${s.id === state.progressStyle ? "ACTIVE" : "PREVIEW"}</span>
          </div>
          ${renderProgressMarkup(s.id)}
          <p>${s.desc}</p>
        </button>
      `).join("");

      grid.querySelectorAll("[data-pstyle]").forEach(btn => {
        btn.addEventListener("click", () => {
          state.progressStyle = btn.dataset.pstyle;
          renderProgressStyles();
        });
      });
    }
  }

  function renderLayoutsAndSwatches() {
    const swatchEl = $("swatchList");
    const skinLabel = $("activeSkinId");
    const grid = $("layoutsGrid");

    if (skinLabel) skinLabel.textContent = state.activeSkin.id;
    if (swatchEl) {
      swatchEl.innerHTML = DATA.deckskins.map(skin => `
        <button class="swatch-btn ${skin.id === state.activeSkin.id ? "is-active" : ""}"
          data-skin="${skin.id}"
          title="${skin.name} (${skin.id})"
          aria-label="Apply ${skin.name} colorway"
          style="background:linear-gradient(135deg, ${skin.panelBg} 50%, ${skin.accent} 50%)"></button>
      `).join("");

      swatchEl.querySelectorAll("[data-skin]").forEach(btn => {
        btn.addEventListener("click", () => {
          const found = DATA.deckskins.find(s => s.id === btn.dataset.skin);
          if (found) {
            state.activeSkin = found;
            renderLayoutsAndSwatches();
          }
        });
      });
    }

    if (grid) {
      const items = DATA.layouts.filter(l => state.layoutFilter === "all" || l.category === state.layoutFilter);
      grid.innerHTML = items.map(layout => {
        const useSkin = layout.category === "hardware" && state.activeSkin.id !== "walkman_classic";
        const bg = useSkin ? state.activeSkin.pageBg : layout.defaultColors.pageBg;
        const panel = useSkin ? state.activeSkin.panelBg : layout.defaultColors.panelBg;
        const acc = useSkin ? state.activeSkin.accent : layout.defaultColors.accent;
        const visual = layout.category === "hardware"
          ? `<div class="mini-ring" style="--card-accent:${acc}"></div>`
          : `<div class="mini-bars" style="--card-accent:${acc}"><span style="height:14px"></span><span style="height:28px"></span><span style="height:20px"></span><span style="height:34px"></span><span style="height:16px"></span></div>`;

        return `
          <article class="layout-card">
            <div class="layout-preview" style="background:linear-gradient(145deg, ${bg}, ${panel})">
              <div class="mini-device-shell">${visual}</div>
            </div>
            <div class="layout-body">
              <span class="layout-badge mono">${layout.badge}</span>
              <h3>${layout.name}</h3>
              <p>${layout.desc}</p>
            </div>
          </article>`;
      }).join("");
    }
  }

  function renderBentoLyrics() {
    const stage = $("bentoLyricsStage");
    if (!stage) return;
    const track = currentTrack();
    const activeIdx = getActiveLyricIndex(track);
    const activeLine = track.lyrics[activeIdx]?.words.join(" ") || track.title;

    if ($("fpActiveLine")) $("fpActiveLine").textContent = activeLine;

    stage.innerHTML = track.lyrics.slice(0, 5).map((line, i) => `
      <button class="bento-lyric-row ${i === activeIdx ? "is-active" : ""}" data-bento-seek="${line.time}">
        ${line.words.join(" ")}
      </button>
    `).join("");

    stage.querySelectorAll("[data-bento-seek]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.progressSec = Number(btn.dataset.bentoSeek);
        syncTimeAndLyrics();
      });
    });
  }

  function syncTimeAndLyrics() {
    const track = currentTrack();
    const pct = Math.min(100, Math.max(0, (state.progressSec / track.duration) * 100));
    if ($("heroTimeCurrent")) $("heroTimeCurrent").textContent = formatTime(state.progressSec);
    if ($("heroTimeTotal")) $("heroTimeTotal").textContent = formatTime(track.duration);
    if ($("heroScrubberFill")) $("heroScrubberFill").style.width = pct + "%";
    renderPhoneViewport();
    renderBentoLyrics();
  }

  function syncAll() {
    const track = currentTrack();
    applyTrackTheme(track);
    if ($("heroTrackTitle")) $("heroTrackTitle").textContent = track.title;
    if ($("heroTrackArtist")) $("heroTrackArtist").textContent = `${track.artist} · ${track.sampleRate}`;
    if ($("studioSongTitle")) $("studioSongTitle").textContent = `${track.title} — ${track.artist}`;
    if ($("studioFormatInfo")) $("studioFormatInfo").textContent = `${track.sampleRate} ${track.format} · ${track.provider}`;
    if ($("heroPlayIcon")) {
      $("heroPlayIcon").innerHTML = state.isPlaying
        ? '<path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/>'
        : '<path d="M8 5v14l11-7z"/>';
    }
    if ($("studioPlayToggle")) $("studioPlayToggle").textContent = state.isPlaying ? "Pause" : "Play";

    renderTrackPills();
    syncTimeAndLyrics();
  }

  function updateDspSummary() {
    const activeCount = Object.values(state.dsp).filter(Boolean).length;
    const usbOn = state.dsp.usb;
    if ($("usbStatusBadge")) $("usbStatusBadge").textContent = usbOn ? "USB EXCL" : "SYSTEM MIXER";
    if ($("dspSummary")) {
      $("dspSummary").textContent = usbOn
        ? `${activeCount} DSP active · Flat-phase USB pass-through`
        : `${activeCount} DSP active · Software mixer active`;
    }
  }

  function renderDownloads(releaseAssetsMap, tagVersion) {
    const grid = $("downloadsGrid");
    if (!grid) return;
    const base = `https://github.com/${DATA.repo}/releases/download/${tagVersion || DATA.version}/`;
    const list = DATA.downloads.filter(d => d.id !== "android-arm64" && d.id !== "android-universal" && d.id !== "android-armv7");

    grid.innerHTML = list.map(item => {
      const url = (releaseAssetsMap && releaseAssetsMap[item.filename]) || (base + item.filename);
      return `
        <article class="dl-card">
          <div>
            <span class="dl-badge mono">${item.badge}</span>
            <h3>${item.platformLabel}</h3>
            <p>${item.notes}</p>
          </div>
          <div class="dl-file mono">${item.filename}</div>
          <a href="${url}" class="btn btn-white btn-sm" download>Download</a>
        </article>`;
    }).join("");
  }

  function updateShowcase() {
    const mobileFrame = $("mobileShowcaseFrame");
    const desktopFrame = $("desktopShowcaseFrame");
    const stage = $("showcaseStage");
    const tabs = $("desktopViewTabs");
    const img = $("desktopShowcaseImg");
    const cap = $("desktopCaption");

    if (!stage || !mobileFrame || !desktopFrame) return;

    const showMobile = state.platformMode === "mobile" || state.platformMode === "both";
    const showDesktop = state.platformMode === "desktop" || state.platformMode === "both";
    mobileFrame.hidden = !showMobile;
    desktopFrame.hidden = !showDesktop;
    stage.classList.toggle("is-split", state.platformMode === "both");
    if (tabs) tabs.hidden = !showDesktop;

    const v = desktopViews[state.desktopView] || desktopViews.home;
    if (showDesktop && img) img.src = v.src;
    if (cap) cap.textContent = v.caption;
  }

  function startFftAnimation() {
    const canvas = $("fftCanvas");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    let t = 0;

    function draw() {
      const w = canvas.width;
      const h = canvas.height;
      ctx.clearRect(0, 0, w, h);

      const accent = getComputedStyle(document.documentElement).getPropertyValue("--accent").trim() || "#E5483A";
      const accent2 = getComputedStyle(document.documentElement).getPropertyValue("--accent-2").trim() || "#FF7A59";
      const bars = 36;
      const barW = (w - 20) / bars;
      const activeFactor = state.isPlaying ? 1 : 0.16;

      for (let i = 0; i < bars; i++) {
        const wave = Math.abs(Math.sin(t + i * 0.34) * 0.65 + Math.cos(t * 0.7 - i * 0.18) * 0.35);
        const bh = Math.max(4, wave * (h - 24) * activeFactor);
        const grad = ctx.createLinearGradient(0, h - bh, 0, h);
        grad.addColorStop(0, accent2);
        grad.addColorStop(1, accent);
        ctx.fillStyle = grad;
        ctx.fillRect(10 + i * barW, h - bh - 4, Math.max(3, barW - 4), bh);
      }

      t += state.isPlaying ? 0.065 : 0.015;
      requestAnimationFrame(draw);
    }

    draw();
  }

  async function hydrateGitHubData() {
    try {
      const repoRes = await fetch(`https://api.github.com/repos/${DATA.repo}`);
      if (repoRes.ok) {
        const repo = await repoRes.json();
        if ($("ghStarCount") && typeof repo.stargazers_count === "number") {
          $("ghStarCount").textContent = repo.stargazers_count.toLocaleString();
        }
      }
      const relRes = await fetch(`https://api.github.com/repos/${DATA.repo}/releases/latest`);
      if (relRes.ok) {
        const rel = await relRes.json();
        if (rel && rel.tag_name) {
          const map = {};
          (rel.assets || []).forEach(a => { map[a.name] = a.browser_download_url; });
          if ($("liveReleaseBadge")) {
            $("liveReleaseBadge").innerHTML = `<span class="dot ok"></span><span>Latest: ${rel.tag_name}</span>`;
          }
          renderDownloads(map, rel.tag_name);
        }
      }
    } catch (_) {
      /* Offline fallback already rendered */
    }
  }

  function bindEvents() {
    const mobileBtn = $("mobileMenuBtn");
    const drawer = $("mobileDrawer");
    if (mobileBtn && drawer) {
      mobileBtn.addEventListener("click", () => {
        const open = !drawer.hidden;
        drawer.hidden = open;
        mobileBtn.setAttribute("aria-expanded", String(!open));
      });
      drawer.querySelectorAll("a").forEach(a => {
        a.addEventListener("click", () => {
          drawer.hidden = true;
          mobileBtn.setAttribute("aria-expanded", "false");
        });
      });
    }

    window.addEventListener("scroll", () => {
      const doc = document.documentElement;
      const max = Math.max(1, doc.scrollHeight - window.innerHeight);
      const pct = Math.min(100, (window.scrollY / max) * 100);
      if ($("scrollProgress")) $("scrollProgress").style.width = pct + "%";
    }, { passive: true });

    if ($("heroPlayBtn")) {
      $("heroPlayBtn").addEventListener("click", () => {
        state.isPlaying = !state.isPlaying;
        syncAll();
      });
    }
    if ($("studioPlayToggle")) {
      $("studioPlayToggle").addEventListener("click", () => {
        state.isPlaying = !state.isPlaying;
        syncAll();
      });
    }
    if ($("heroPrevBtn")) {
      $("heroPrevBtn").addEventListener("click", () => {
        state.trackIndex = (state.trackIndex + DATA.tracks.length - 1) % DATA.tracks.length;
        state.progressSec = 24;
        syncAll();
      });
    }
    if ($("heroNextBtn")) {
      $("heroNextBtn").addEventListener("click", () => {
        state.trackIndex = (state.trackIndex + 1) % DATA.tracks.length;
        state.progressSec = 24;
        syncAll();
      });
    }
    if ($("heroScrubber")) {
      $("heroScrubber").addEventListener("click", (e) => {
        const rect = e.currentTarget.getBoundingClientRect();
        const frac = Math.min(1, Math.max(0, (e.clientX - rect.left) / Math.max(1, rect.width)));
        state.progressSec = Math.round(frac * currentTrack().duration);
        syncTimeAndLyrics();
      });
    }
    if ($("heroLikeBtn")) {
      $("heroLikeBtn").addEventListener("click", () => {
        state.liked = !state.liked;
        $("heroLikeBtn").textContent = state.liked ? "♥" : "♡";
      });
    }

    document.querySelectorAll("#heroDeckTabs [data-deck]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.activeDeck = btn.dataset.deck;
        document.querySelectorAll("#heroDeckTabs [data-deck]").forEach(b => b.classList.toggle("is-active", b === btn));
        renderPhoneViewport();
      });
    });

    document.querySelectorAll("#mochyNavBar [data-nav]").forEach(btn => {
      btn.addEventListener("click", () => {
        document.querySelectorAll("#mochyNavBar [data-nav]").forEach(b => b.classList.toggle("is-active", b === btn));
        if ($("mochyNavCaption")) $("mochyNavCaption").textContent = navDescriptions[btn.dataset.nav] || "";
      });
    });

    document.querySelectorAll("#layoutFilters [data-filter]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.layoutFilter = btn.dataset.filter;
        document.querySelectorAll("#layoutFilters [data-filter]").forEach(b => b.classList.toggle("is-active", b === btn));
        renderLayoutsAndSwatches();
      });
    });

    if ($("toggleFloatingDemo")) {
      $("toggleFloatingDemo").addEventListener("click", () => {
        state.floatingEnabled = !state.floatingEnabled;
        $("toggleFloatingDemo").textContent = state.floatingEnabled ? "Overlay Active" : "Overlay Paused";
        if ($("floatingPillPreview")) $("floatingPillPreview").classList.toggle("is-dim", !state.floatingEnabled);
      });
    }

    document.querySelectorAll("#dspChips [data-dsp]").forEach(chip => {
      chip.addEventListener("click", () => {
        const key = chip.dataset.dsp;
        state.dsp[key] = !state.dsp[key];
        chip.classList.toggle("is-on", state.dsp[key]);
        updateDspSummary();
      });
    });

    document.querySelectorAll("#platformSwitch [data-platform]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.platformMode = btn.dataset.platform;
        document.querySelectorAll("#platformSwitch [data-platform]").forEach(b => b.classList.toggle("is-active", b === btn));
        updateShowcase();
      });
    });

    document.querySelectorAll("#desktopViewTabs [data-view]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.desktopView = btn.dataset.view;
        document.querySelectorAll("#desktopViewTabs [data-view]").forEach(b => b.classList.toggle("is-active", b === btn));
        updateShowcase();
      });
    });

    setInterval(() => {
      if (!state.isPlaying) return;
      state.progressSec += 1;
      if (state.progressSec >= currentTrack().duration) {
        state.progressSec = 0;
        state.trackIndex = (state.trackIndex + 1) % DATA.tracks.length;
        syncAll();
      } else {
        syncTimeAndLyrics();
      }
    }, 1000);
  }

  function init() {
    syncAll();
    renderProgressStyles();
    renderLayoutsAndSwatches();
    renderDownloads(null, DATA.version);
    updateDspSummary();
    updateShowcase();
    bindEvents();
    startFftAnimation();
    hydrateGitHubData();
  }

  init();
})();
