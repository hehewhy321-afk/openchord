/* OpenChord v1.10.7 Showcase Runtime — Audify-Matched Motion & Interactions */

(function () {
  "use strict";

  const DATA = window.OPENCHORD_DATA;
  if (!DATA) return;

  const state = {
    trackIndex: 0,
    isPlaying: true,
    elapsed: DATA.tracks[0].startAt,
    useLayerA: true,
    lyricMode: "karaoke",
    demoLyricIdx: 0,
    eqBands: DATA.eqPresets.bass.slice(),
    driftMs: 0,
    driftRate: 1,
    activeCrate: 0
  };

  function $(id) { return document.getElementById(id); }

  function formatTime(sec) {
    const s = Math.max(0, Math.floor(sec));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return m + ":" + (r < 10 ? "0" + r : r);
  }

  function currentTrack() {
    return DATA.tracks[state.trackIndex] || DATA.tracks[0];
  }

  /* ── Cover Theme & Hero Phone ─────────────────────────────── */
  function coverBackground(pal) {
    return `radial-gradient(circle at 25% 25%, ${pal[1]} 0%, transparent 55%), radial-gradient(circle at 80% 75%, ${pal[2]} 0%, ${pal[0]} 75%), linear-gradient(135deg, ${pal[3]}, ${pal[0]})`;
  }

  function applyTint(track, swapText) {
    document.documentElement.style.setProperty("--tint", track.tint);
    if ($("metaThemeColor")) $("metaThemeColor").setAttribute("content", track.tint);
    if ($("heroColorCode")) $("heroColorCode").textContent = track.tint;

    const layerA = $("coverLayerA");
    const layerB = $("coverLayerB");
    if (layerA && layerB) {
      const target = state.useLayerA ? layerB : layerA;
      const prev = state.useLayerA ? layerA : layerB;
      target.style.background = coverBackground(track.palette);
      target.style.opacity = "1";
      prev.style.opacity = "0";
      state.useLayerA = !state.useLayerA;
    }

    const names = $("heroNames");
    const updateMeta = () => {
      if ($("heroTrackName")) $("heroTrackName").textContent = track.title;
      if ($("heroArtistName")) $("heroArtistName").textContent = `${track.artist} · ${track.album}`;
      if ($("heroSourcePill")) $("heroSourcePill").textContent = track.source;
      if ($("heroQualityPill")) $("heroQualityPill").textContent = track.format;
      if ($("heroTotal")) $("heroTotal").textContent = formatTime(track.duration);
    };

    if (swapText && names) {
      names.classList.add("swap");
      setTimeout(() => {
        updateMeta();
        names.classList.remove("swap");
      }, 150);
    } else {
      updateMeta();
    }

    renderHeroTimeAndWave();
  }

  function buildWaveform() {
    const wave = $("heroWave");
    if (!wave) return;
    const count = Math.max(24, Math.floor((wave.clientWidth || 900) / 7));
    const bars = [];
    for (let i = 0; i < count; i++) {
      const h = 24 + Math.round(Math.abs(Math.sin(i * 0.42) * 0.65 + Math.cos(i * 0.19) * 0.35) * 76);
      bars.push(`<i style="height:${h}%"></i>`);
    }
    wave.innerHTML = bars.join("");
    wave.addEventListener("click", (e) => {
      const rect = wave.getBoundingClientRect();
      const frac = Math.min(1, Math.max(0, (e.clientX - rect.left) / Math.max(1, rect.width)));
      state.elapsed = Math.round(frac * currentTrack().duration);
      renderHeroTimeAndWave();
    });
  }

  function renderHeroTimeAndWave() {
    const track = currentTrack();
    const frac = Math.min(1, Math.max(0, state.elapsed / track.duration));
    if ($("heroElapsed")) $("heroElapsed").textContent = formatTime(state.elapsed);
    if ($("heroProgressBar")) $("heroProgressBar").style.width = (frac * 100) + "%";

    const wave = $("heroWave");
    if (wave) {
      const bars = wave.children;
      const litCount = Math.round(frac * bars.length);
      for (let i = 0; i < bars.length; i++) {
        bars[i].classList.toggle("lit", i <= litCount);
      }
    }

    const lyricEl = $("heroMiniLyric");
    if (lyricEl) {
      const words = track.lyric.split(" ");
      const litWords = Math.max(1, Math.min(words.length, Math.floor((state.elapsed * 2.2) % (words.length + 2))));
      lyricEl.innerHTML = words.map((w, idx) => `<span class="w ${idx < litWords ? "lit" : ""}">${w}</span>`).join(" ");
    }

    if ($("heroPlayPath")) {
      $("heroPlayPath").setAttribute("d", state.isPlaying
        ? "M6 19h4V5H6v14zm8-14v14h4V5h-4z"
        : "M8 5v14l11-7z");
    }
  }

  /* ── Hero Phone Mouse Tilt + Scroll Parallax ───────────────── */
  function initPhonePhysics() {
    const phone = $("heroPhone");
    const hero = $("hero");
    if (!phone || !hero) return;

    let targetX = 0, targetY = 0, curX = 0, curY = 0;

    hero.addEventListener("mousemove", (e) => {
      const rect = hero.getBoundingClientRect();
      const nx = (e.clientX - rect.left) / Math.max(1, rect.width) - 0.5;
      const ny = (e.clientY - rect.top) / Math.max(1, rect.height) - 0.5;
      targetY = nx * 12;
      targetX = -ny * 10;
    });

    hero.addEventListener("mouseleave", () => {
      targetX = 0;
      targetY = 0;
    });

    function tickPhysics() {
      curX += (targetX - curX) * 0.08;
      curY += (targetY - curY) * 0.08;
      const heroRect = hero.getBoundingClientRect();
      const p = Math.min(1, Math.max(0, -heroRect.top / Math.max(1, heroRect.height)));
      const scrollYOffset = -56 * p;
      const scrollRot = -1.5 + 3.5 * p;
      phone.style.transform = `translateY(${scrollYOffset.toFixed(1)}px) rotate(${scrollRot.toFixed(2)}deg) rotateX(${curX.toFixed(2)}deg) rotateY(${curY.toFixed(2)}deg)`;
      requestAnimationFrame(tickPhysics);
    }
    requestAnimationFrame(tickPhysics);
  }

  /* ── Interactive Feature Demos (#live) ────────────────────── */
  function renderLyricsDemo() {
    const box = $("lyricsLines");
    if (!box) return;
    box.className = "lyr-lines " + state.lyricMode;
    box.innerHTML = DATA.demoLyrics.map((line, i) => `
      <div class="lyr-line ${i === state.demoLyricIdx ? "on" : ""}" data-lidx="${i}">
        ${line.words.map((w, wi) => `<span class="w ${i === state.demoLyricIdx && wi < 4 ? "lit" : ""}">${w}</span>`).join("")}
      </div>
    `).join("");

    box.querySelectorAll("[data-lidx]").forEach(row => {
      row.addEventListener("click", () => {
        state.demoLyricIdx = Number(row.dataset.lidx);
        renderLyricsDemo();
      });
    });
  }

  function renderLocalSources(srcId) {
    const container = $("sourceList");
    if (!container) return;
    const group = DATA.localSources.find(s => s.id === srcId) || DATA.localSources[0];
    container.innerHTML = group.items.map(item => `
      <div class="track">
        <div>
          <strong>${item.title}</strong>
          <span>${item.sub}</span>
        </div>
        <span class="hi mono">${item.badge}</span>
      </div>
    `).join("");
  }

  function runQualityCycle() {
    const bad = $("qualBadBar");
    const ok = $("qualOkBar");
    const rebuf = $("qualRebuf");
    if (!bad || !ok) return;
    const start = performance.now();
    const duration = 6500;

    function step(now) {
      const t = ((now - start) % duration) / duration;
      const badPct = t < 0.46 ? t * 100 : (t < 0.62 ? 46 : Math.min(100, (t - 0.16) * 119));
      const okPct = Math.min(100, t * 115);
      bad.style.width = badPct + "%";
      ok.style.width = okPct + "%";
      if (rebuf) rebuf.style.opacity = (t >= 0.44 && t <= 0.64) ? "1" : "0.28";
      if (now - start < duration * 3) requestAnimationFrame(step);
    }
    requestAnimationFrame(step);
  }

  function renderEqBands() {
    const el = $("eqBands");
    if (!el) return;
    el.innerHTML = DATA.eqFreqs.map((freq, idx) => {
      const db = state.eqBands[idx] || 0;
      const pct = Math.min(92, Math.max(8, ((db + 12) / 24) * 100));
      return `
        <div class="band" data-band="${idx}">
          <div class="rail-col">
            <div class="spec" style="height:${pct}%"></div>
            <div class="knob" style="bottom:${pct}%"></div>
          </div>
          <span class="mono">${freq}</span>
        </div>`;
    }).join("");

    el.querySelectorAll(".band").forEach(band => {
      const idx = Number(band.dataset.band);
      const updateFromPointer = (clientY) => {
        const rail = band.querySelector(".rail-col");
        const rect = rail.getBoundingClientRect();
        const frac = 1 - Math.min(1, Math.max(0, (clientY - rect.top) / Math.max(1, rect.height)));
        state.eqBands[idx] = Math.round((frac * 24 - 12) * 2) / 2;
        const pct = Math.min(92, Math.max(8, frac * 100));
        rail.querySelector(".spec").style.height = pct + "%";
        rail.querySelector(".knob").style.bottom = pct + "%";
      };

      band.addEventListener("pointerdown", (e) => {
        band.setPointerCapture(e.pointerId);
        updateFromPointer(e.clientY);
        const onMove = (ev) => updateFromPointer(ev.clientY);
        const onUp = () => {
          band.removeEventListener("pointermove", onMove);
          band.removeEventListener("pointerup", onUp);
        };
        band.addEventListener("pointermove", onMove);
        band.addEventListener("pointerup", onUp);
      });
    });
  }

  function drawCrossfadeCurve(sec) {
    const canvas = $("xfCanvas");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);

    const tint = getComputedStyle(document.documentElement).getPropertyValue("--tint").trim() || "#E5483A";

    ctx.lineWidth = 2.5;
    ctx.strokeStyle = "rgba(255,255,255,0.45)";
    ctx.beginPath();
    for (let x = 0; x <= w; x++) {
      const t = x / w;
      const y = h - 8 - Math.cos(t * Math.PI * 0.5) * (h - 18);
      if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
    }
    ctx.stroke();

    ctx.strokeStyle = tint;
    ctx.beginPath();
    for (let x = 0; x <= w; x++) {
      const t = x / w;
      const y = h - 8 - Math.sin(t * Math.PI * 0.5) * (h - 18);
      if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
    }
    ctx.stroke();

    if ($("xfVal")) $("xfVal").textContent = Number(sec).toFixed(1) + " s";
  }

  function initButtonDesigns() {
    const pills = $("btnDesignPills");
    const demo = $("btnDemo");
    const hint = $("btnDesignHint");
    if (!pills || !demo) return;

    pills.innerHTML = DATA.buttonDesigns.map(b => `
      <button class="pill ${b.id === "squircle" ? "on" : ""}" data-bstyle="${b.id}">${b.label}</button>
    `).join("");

    pills.querySelectorAll("[data-bstyle]").forEach(btn => {
      btn.addEventListener("click", () => {
        const id = btn.dataset.bstyle;
        pills.querySelectorAll(".pill").forEach(p => p.classList.toggle("on", p === btn));
        demo.className = "btn-demo " + id;
        if (hint) hint.textContent = `${btn.textContent} · Customise Studio`;
      });
    });

    [$("demoPrevBtn"), $("demoNextBtn")].forEach(skip => {
      if (!skip) return;
      skip.addEventListener("click", () => {
        skip.style.transform = skip === $("demoPrevBtn") ? "translateX(-6px) rotate(-18deg)" : "translateX(6px) rotate(18deg)";
        setTimeout(() => { skip.style.transform = ""; }, 260);
      });
    });
  }

  /* ── Section 4: Sticky 300svh Cover Crate ─────────────────── */
  function buildColourCrate() {
    const stepsEl = $("crateSteps");
    const stackEl = $("crateStack");
    if (!stepsEl || !stackEl) return;

    stepsEl.innerHTML = DATA.tracks.map((t, i) => `
      <li class="crate-step ${i === 0 ? "active" : ""}" data-cidx="${i}">
        <span class="crate-swatch" style="background:${t.tint}"></span>
        <strong>${t.title}</strong>
        <code>${t.tint}</code>
      </li>
    `).join("");

    stackEl.innerHTML = DATA.tracks.map((t, i) => `
      <div class="crate-card" data-card="${i}" style="background:${coverBackground(t.palette)};z-index:${DATA.tracks.length - i}">
        <h3>${t.title}</h3>
        <span>${t.artist} · ${t.format}</span>
      </div>
    `).join("");

    stepsEl.querySelectorAll("[data-cidx]").forEach(step => {
      step.addEventListener("click", () => {
        const idx = Number(step.dataset.cidx);
        state.trackIndex = idx;
        state.elapsed = currentTrack().startAt;
        applyTint(currentTrack(), true);
        updateCrateCards(idx);
      });
    });
  }

  function updateCrateCards(activeFloat) {
    const crate = $("colour");
    const steps = document.querySelectorAll(".crate-step");
    const cards = document.querySelectorAll(".crate-card");
    if (!cards.length) return;

    const activeIdx = Math.min(DATA.tracks.length - 1, Math.max(0, Math.round(activeFloat)));
    if (crate) crate.style.setProperty("--wash", DATA.tracks[activeIdx].tint);
    steps.forEach((s, i) => s.classList.toggle("active", i === activeIdx));

    cards.forEach((card, i) => {
      const diff = i - activeFloat;
      if (diff < 0) {
        const out = Math.min(1, -diff);
        const eased = 1 - Math.pow(1 - out, 3);
        card.style.transform = `translateX(${-118 * eased}%) translateY(${6 * eased}%) rotate(${-16 * eased}deg)`;
        card.style.opacity = String(Math.max(0, 1 - eased));
      } else {
        const k = Math.min(3, diff);
        const rot = (i % 2 === 0 ? 1 : -1) * k * 3.5;
        card.style.transform = `scale(${1 - k * 0.075}) translateY(${-k * 6}%) rotate(${rot}deg)`;
        card.style.opacity = "1";
      }
    });
  }

  /* ── Section 5: Screens Rail + Perspectives ───────────────── */
  function buildScreensRail() {
    const rail = $("screensRail");
    if (!rail) return;
    rail.innerHTML = DATA.screens.map(s => `
      <figure class="screen-card">
        <img src="${s.src}" alt="${s.title}" loading="lazy" />
        <figcaption class="screen-meta">
          <strong>${s.title}</strong>
          <span>${s.sub}</span>
        </figcaption>
      </figure>
    `).join("");
    sizeScreensPin();
  }

  function sizeScreensPin() {
    const pin = $("screensPin");
    const rail = $("screensRail");
    if (!pin || !rail) return;
    if (window.innerWidth <= 900) {
      pin.style.height = "";
      rail.style.transform = "";
      Array.from(rail.children).forEach(c => { c.style.transform = ""; });
      return;
    }
    const maxScrollX = Math.max(0, rail.scrollWidth - window.innerWidth + 112);
    pin.style.height = (maxScrollX + window.innerHeight) + "px";
  }

  function updateScrollChoreography() {
    const nav = $("nav");
    const hero = $("hero");
    const readline = $("readline");
    const scrollY = window.scrollY;
    const maxScroll = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);

    if (nav && hero) {
      const heroBottom = hero.offsetTop + hero.offsetHeight;
      nav.classList.toggle("raised", scrollY > 4 && scrollY < heroBottom - 70);
      nav.classList.toggle("solid", scrollY >= heroBottom - 70);
    }

    if (readline) {
      readline.style.transform = `scaleX(${Math.min(1, scrollY / maxScroll)})`;
    }

    // Crate scroll-driven wash
    const crate = $("colour");
    if (crate && window.innerWidth > 900) {
      const rect = crate.getBoundingClientRect();
      const span = Math.max(1, crate.offsetHeight - window.innerHeight);
      const frac = Math.min(1, Math.max(0, -rect.top / span));
      updateCrateCards(frac * (DATA.tracks.length - 1));
    }

    // Horizontal pinned screen rail with 3D perspective
    const pin = $("screensPin");
    const rail = $("screensRail");
    if (pin && rail && window.innerWidth > 900) {
      const rect = pin.getBoundingClientRect();
      const span = Math.max(1, pin.offsetHeight - window.innerHeight);
      const frac = Math.min(1, Math.max(0, (64 - rect.top) / span));
      const maxX = Math.max(0, rail.scrollWidth - window.innerWidth + 112);
      const tx = -frac * maxX;
      rail.style.transform = `translate3d(${tx.toFixed(1)}px, 0, 0)`;

      const cx = window.innerWidth * 0.5;
      Array.from(rail.children).forEach(card => {
        const cr = card.getBoundingClientRect();
        const cardCenter = cr.left + cr.width * 0.5;
        const n = Math.max(-1, Math.min(1, (cardCenter - cx) / (window.innerWidth * 0.5)));
        const rotY = n * -14;
        const lift = Math.abs(n) * 22;
        const sc = 1 - Math.abs(n) * 0.055;
        card.style.transform = `perspective(1000px) rotateY(${rotY.toFixed(2)}deg) translateY(${lift.toFixed(1)}px) scale(${sc.toFixed(3)})`;
      });
    }

    // Outro per-letter scroll rise
    const outro = $("outro");
    const word = $("outroWord");
    if (outro && word) {
      const r = outro.getBoundingClientRect();
      const p = Math.min(1, Math.max(0, (window.innerHeight - r.top) / (window.innerHeight * 0.72)));
      Array.from(word.children).forEach((span, idx) => {
        const lp = Math.min(1, Math.max(0, (p - idx * 0.055) / 0.55));
        const ease = 1 - Math.pow(1 - lp, 3);
        span.style.transform = `translateY(${(1 - ease) * 90}%) rotate(${(1 - ease) * 6}deg)`;
      });
    }

    // Highlight active section in nav
    document.querySelectorAll(".nav-links a[href^='#']").forEach(link => {
      const target = document.querySelector(link.getAttribute("href"));
      if (!target) return;
      const rect = target.getBoundingClientRect();
      const active = rect.top <= 160 && rect.bottom > 160;
      if (active) link.setAttribute("aria-current", "location");
      else link.removeAttribute("aria-current");
    });
  }

  /* ── Section 6, 7, 8, 11 Builders ─────────────────────────── */
  function buildPlatforms(assetsMap, tag) {
    const grid = $("platformsGrid");
    if (!grid) return;
    const base = `https://github.com/${DATA.repo}/releases/download/${tag || DATA.version}/`;
    grid.innerHTML = DATA.platforms.map((p, idx) => {
      const href = (assetsMap && assetsMap[p.file]) || (base + p.file);
      return `
        <article class="platform">
          <div>
            <div class="platform-head">
              <div class="p-ico mono">0${idx + 1}</div>
              <span class="platform-badge mono">${p.badge}</span>
            </div>
            <h3 style="margin:14px 0 8px">${p.name}</h3>
            <p>${p.desc}</p>
          </div>
          <div style="display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:12px">
            <a href="${href}" class="btn btn-small btn-tint" download>${p.cta}</a>
            <span class="mono" style="font-size:12px;color:var(--muted)">${p.meta}</span>
          </div>
        </article>`;
    }).join("");
  }

  function buildHeatmap() {
    const grid = $("calGrid");
    if (!grid) return;
    const cols = [];
    for (let w = 0; w < 53; w++) {
      let cells = "";
      for (let d = 0; d < 7; d++) {
        const seed = ((w * 37 + d * 19 + 11) % 23);
        const lvl = seed > 18 ? 4 : seed > 14 ? 3 : seed > 9 ? 2 : seed > 5 ? 1 : 0;
        cells += `<i data-l="${lvl}"></i>`;
      }
      cols.push(`<div class="cal-col">${cells}</div>`);
    }
    grid.innerHTML = cols.join("");
  }

  function renderReleases(items) {
    const list = $("releasesList");
    if (!list) return;
    list.innerHTML = items.map(r => `
      <div class="rel">
        <div class="ver">
          <span class="mono">${r.tag}</span>
          ${r.latest ? '<span class="new mono">Latest</span>' : ""}
        </div>
        <div>
          <strong>${r.name}</strong>
          <p>${r.notes}</p>
        </div>
        <a href="${r.url}" target="_blank" rel="noopener noreferrer" class="btn btn-small btn-soft">Notes →</a>
      </div>
    `).join("");
  }

  function splitOutroWord() {
    const word = $("outroWord");
    if (!word) return;
    const text = word.textContent.trim();
    word.innerHTML = text.split("").map(ch => `<span>${ch}</span>`).join("");
  }

  async function hydrateGitHub() {
    try {
      const repoRes = await fetch(`https://api.github.com/repos/${DATA.repo}`);
      if (repoRes.ok) {
        const repo = await repoRes.json();
        if ($("navStarCount") && typeof repo.stargazers_count === "number") {
          $("navStarCount").textContent = repo.stargazers_count.toLocaleString();
        }
        if ($("calCount") && typeof repo.stargazers_count === "number") {
          $("calCount").textContent = repo.stargazers_count.toLocaleString() + " ★";
        }
      }

      const relRes = await fetch(`https://api.github.com/repos/${DATA.repo}/releases?per_page=6`);
      if (relRes.ok) {
        const rels = await relRes.json();
        if (Array.isArray(rels) && rels.length) {
          const latest = rels[0];
          const assetMap = {};
          (latest.assets || []).forEach(a => { assetMap[a.name] = a.browser_download_url; });
          if ($("heroVerBadge")) $("heroVerBadge").textContent = latest.tag_name;
          buildPlatforms(assetMap, latest.tag_name);
          renderReleases(rels.map((r, i) => ({
            tag: r.tag_name,
            name: r.name || r.tag_name,
            notes: (r.body || "View release changelog on GitHub.").replace(/[#*`]/g, "").slice(0, 150) + "…",
            url: r.html_url,
            latest: i === 0
          })));
          if ($("relIntro")) $("relIntro").textContent = `${rels.length} recent builds straight from GitHub Releases.`;
        }
      }
    } catch (_) {
      /* Fallback already rendered cleanly */
    }
  }

  /* ── Events & Loops ───────────────────────────────────────── */
  function bindEvents() {
    const toggle = $("navToggle");
    const mobileNav = $("mobileNav");
    if (toggle && mobileNav) {
      toggle.addEventListener("click", () => {
        const open = !mobileNav.hidden;
        mobileNav.hidden = open;
        toggle.setAttribute("aria-expanded", String(!open));
      });
      mobileNav.querySelectorAll("a").forEach(a => {
        a.addEventListener("click", () => {
          mobileNav.hidden = true;
          toggle.setAttribute("aria-expanded", "false");
        });
      });
    }

    if ($("heroPrev")) {
      $("heroPrev").addEventListener("click", () => {
        state.trackIndex = (state.trackIndex + DATA.tracks.length - 1) % DATA.tracks.length;
        state.elapsed = currentTrack().startAt;
        applyTint(currentTrack(), true);
        updateCrateCards(state.trackIndex);
      });
    }
    if ($("heroNext")) {
      $("heroNext").addEventListener("click", () => {
        state.trackIndex = (state.trackIndex + 1) % DATA.tracks.length;
        state.elapsed = currentTrack().startAt;
        applyTint(currentTrack(), true);
        updateCrateCards(state.trackIndex);
      });
    }
    if ($("heroPlay")) {
      $("heroPlay").addEventListener("click", () => {
        state.isPlaying = !state.isPlaying;
        renderHeroTimeAndWave();
      });
    }

    document.querySelectorAll("#lyricModePills [data-mode]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.lyricMode = btn.dataset.mode;
        document.querySelectorAll("#lyricModePills .pill").forEach(p => p.classList.toggle("on", p === btn));
        renderLyricsDemo();
      });
    });

    document.querySelectorAll("#sourcePills [data-src]").forEach(btn => {
      btn.addEventListener("click", () => {
        document.querySelectorAll("#sourcePills .pill").forEach(p => p.classList.toggle("on", p === btn));
        renderLocalSources(btn.dataset.src);
      });
    });

    if ($("qualAgainBtn")) $("qualAgainBtn").addEventListener("click", runQualityCycle);

    if ($("knockDriftBtn")) {
      $("knockDriftBtn").addEventListener("click", () => {
        state.driftMs = 300;
        const dot = $("driftDot");
        const readout = $("driftReadout");
        const step = () => {
          state.driftMs *= 0.90;
          if (Math.abs(state.driftMs) < 12) state.driftMs = 0;
          if (dot) dot.style.left = (50 + (state.driftMs / 300) * 38) + "%";
          if (readout) readout.textContent = state.driftMs === 0 ? "Drift: +0 ms · Locked" : `Drift: +${Math.round(state.driftMs)} ms · Catching up`;
          if (state.driftMs > 0) requestAnimationFrame(step);
        };
        requestAnimationFrame(step);
      });
    }

    document.querySelectorAll("#eqPresetPills [data-eq]").forEach(btn => {
      btn.addEventListener("click", () => {
        const key = btn.dataset.eq;
        if (DATA.eqPresets[key]) {
          state.eqBands = DATA.eqPresets[key].slice();
          document.querySelectorAll("#eqPresetPills .pill").forEach(p => p.classList.toggle("on", p === btn));
          renderEqBands();
        }
      });
    });

    if ($("xfSlider")) {
      $("xfSlider").addEventListener("input", (e) => drawCrossfadeCurve(e.target.value));
    }

    window.addEventListener("scroll", updateScrollChoreography, { passive: true });
    window.addEventListener("resize", () => {
      sizeScreensPin();
      updateScrollChoreography();
    });

    setInterval(() => {
      if (!state.isPlaying) return;
      state.elapsed += 1;
      if (state.elapsed >= currentTrack().duration) {
        state.trackIndex = (state.trackIndex + 1) % DATA.tracks.length;
        state.elapsed = currentTrack().startAt;
        applyTint(currentTrack(), true);
      } else {
        renderHeroTimeAndWave();
      }
    }, 1000);
  }

  function init() {
    buildWaveform();
    applyTint(currentTrack(), false);
    initPhonePhysics();
    renderLyricsDemo();
    renderLocalSources("monochrome");
    runQualityCycle();
    renderEqBands();
    drawCrossfadeCurve(6);
    initButtonDesigns();
    buildColourCrate();
    updateCrateCards(0);
    buildScreensRail();
    buildPlatforms(null, DATA.version);
    buildHeatmap();
    renderReleases(DATA.fallbackReleases);
    splitOutroWord();
    updateScrollChoreography();
    bindEvents();
    hydrateGitHub();
  }

  init();
})();
