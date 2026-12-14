/* OpenChord v1.10.7 Showcase Data — Cover-Driven Adaptive Theme System */

window.OPENCHORD_DATA = {
  repo: "hehewhy321-afk/openchord",
  version: "v1.10.7",
  siteUrl: "https://hehewhy321-afk.github.io/openchord/",
  releaseBase: "https://github.com/hehewhy321-afk/openchord/releases/download/v1.10.7/",

  tracks: [
    {
      id: "blinding-lights",
      title: "Blinding Lights",
      artist: "The Weeknd",
      album: "After Hours · Hi-Res 24-bit",
      duration: 200,
      startAt: 64,
      tint: "#E5483A",
      palette: ["#1F0908", "#E5483A", "#FF8A65", "#5C120E"],
      lyric: "I said, ooh, I'm blinded by the lights",
      format: "FLAC 24-bit / 96 kHz",
      source: "Monochrome"
    },
    {
      id: "levitating",
      title: "Levitating",
      artist: "Dua Lipa",
      album: "Future Nostalgia · Master",
      duration: 203,
      startAt: 41,
      tint: "#E46AA2",
      palette: ["#220A17", "#E46AA2", "#F472B6", "#6B1942"],
      lyric: "You want me, I want you, baby, my sugarboo",
      format: "ALAC 24-bit / 96 kHz",
      source: "Apple Music"
    },
    {
      id: "as-it-was",
      title: "As It Was",
      artist: "Harry Styles",
      album: "Harry's House · Studio",
      duration: 167,
      startAt: 22,
      tint: "#5B86D6",
      palette: ["#091326", "#5B86D6", "#38BDF8", "#1B3B73"],
      lyric: "You know it's not the same as it was",
      format: "FLAC 24-bit / 48 kHz",
      source: "YouTube Music"
    },
    {
      id: "do-i-wanna-know",
      title: "Do I Wanna Know?",
      artist: "Arctic Monkeys",
      album: "AM · Mono Reference",
      duration: 272,
      startAt: 95,
      tint: "#B7C1CC",
      palette: ["#101216", "#B7C1CC", "#64748B", "#262B34"],
      lyric: "Crawling back to you, ever thought of calling?",
      format: "Opus 160 kbps",
      source: "YouTube Music"
    }
  ],

  demoLyrics: [
    { start: 0.0, text: "Turn the lights down low inside my room", words: ["Turn", "the", "lights", "down", "low", "inside", "my", "room"] },
    { start: 3.1, text: "Floating glass lyrics drift smoothly, word by word", words: ["Floating", "glass", "lyrics", "drift", "smoothly,", "word", "by", "word"] },
    { start: 6.5, text: "Double tap any cover to lock into pure focus", words: ["Double", "tap", "any", "cover", "to", "lock", "into", "pure", "focus"] },
    { start: 9.8, text: "Ten providers synced right down to the millisecond", words: ["Ten", "providers", "synced", "right", "down", "to", "the", "millisecond"] }
  ],

  localSources: [
    {
      id: "monochrome",
      name: "Monochrome FLAC",
      tag: "24-bit Lossless",
      items: [
        { title: "After Hours (Hi-Res)", sub: "24-bit / 96 kHz · FLAC · 62.4 MB", badge: "Lossless" },
        { title: "Random Access Memories", sub: "24-bit / 88.2 kHz · FLAC · Relay US-1", badge: "24-bit" },
        { title: "Hurry Up, We're Dreaming", sub: "16-bit / 44.1 kHz · FLAC · Healthy", badge: "Stream" }
      ]
    },
    {
      id: "apple",
      name: "Apple Music",
      tag: "HLS / ALAC",
      items: [
        { title: "Future Nostalgia", sub: "ALAC 24-bit · Storefront US", badge: "ALAC" },
        { title: "Blonde (Mastered)", sub: "AAC-LC / Lossless Tier", badge: "Ready" },
        { title: "Currents", sub: "Seamless gapless preload", badge: "Active" }
      ]
    },
    {
      id: "local",
      name: "Local & WebDAV / SMB",
      tag: "On-Device + NAS",
      items: [
        { title: "/Music/FLAC Vault", sub: "412 tracks · Embedded art & LRC", badge: "Scanned" },
        { title: "nas.local/lossless (SMB)", sub: "Loopback proxy · Instant seek", badge: "Mounted" },
        { title: "cloud.dav/hi-res (WebDAV)", sub: "Basic auth · Cached offline", badge: "Online" }
      ]
    }
  ],

  eqPresets: {
    flat: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
    bass: [5.5, 4.5, 3.0, 1.0, 0, -0.5, 0.5, 1.5, 2.0, 1.5],
    clarity: [-1.0, -0.5, 0, 1.0, 2.0, 3.0, 4.0, 4.5, 3.5, 2.5],
    vocal: [-2.0, -1.5, -0.5, 1.5, 3.5, 4.5, 3.5, 1.5, 0.5, 0]
  },

  eqFreqs: ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"],

  buttonDesigns: [
    { id: "morph", label: "Classic", radius: "26px", playScale: 1, style: "solid" },
    { id: "disc", label: "Vinyl", radius: "50%", playScale: 1.04, style: "disc" },
    { id: "squircle", label: "Squircle", radius: "22px", playScale: 1.02, style: "solid" },
    { id: "glass", label: "Glass", radius: "999px", playScale: 1, style: "glass" },
    { id: "walkman", label: "Walkman", radius: "14px", playScale: 1, style: "retro" }
  ],

  screens: [
    {
      title: "Mobile Trio · Lyrics, Home & VinylDeck",
      sub: "Android Compose · Banner Showcase",
      src: "./assets/banner.jpg",
      portrait: false
    },
    {
      title: "Desktop Home & Discovery",
      sub: "Windows & Linux · Search, Shelves & Wavy Seekbar",
      src: "./assets/desktop-home.png",
      portrait: false
    },
    {
      title: "VinylDeck Tactile Turntable",
      sub: "OpenDeck · Articulated Tonearm & Groove Sync",
      src: "./assets/desktop-player.png",
      portrait: false
    },
    {
      title: "Mochy Audio Lab · Parametric EQ",
      sub: "10-Band & Parametric EQ + AutoEQ Headphone Targets",
      src: "./assets/desktop-audiolab.png",
      portrait: false
    },
    {
      title: "OpenChord Desktop Suite",
      sub: "Windows Installer + Linux AppImage",
      src: "./assets/banner-desktop.png",
      portrait: false
    }
  ],

  platforms: [
    {
      id: "android",
      name: "Android",
      badge: "v1.10.7 · APK",
      desc: "Flagship mobile client with native C++ Oboe USB exclusive DAC, Mochy Customise Studio, 16 decks, Floating Lyrics, and Shazam song recognition.",
      cta: "Download APK (arm64-v8a)",
      file: "OpenChord-v1.10.7_arm64-v8a.apk",
      meta: "Universal & armeabi-v7a also attached"
    },
    {
      id: "tv",
      name: "Android TV & Google TV",
      badge: "v1.10.7 · Leanback",
      desc: "Ten-foot living room Leanback interface with full D-pad navigation, word-synced stage lyrics, and remote playback handoff.",
      cta: "Download TV APK",
      file: "OpenChordTV-v1.10.7.apk",
      meta: "OpenChordTV-v1.10.7.apk"
    },
    {
      id: "desktop",
      name: "Windows & Linux Desktop",
      badge: "v1.10.7 · mpv + EQ",
      desc: "Native Compose Desktop with bundled mpv IPC, 10-band Audio Lab lavfi DSP, SMTC/MPRIS2 media keys, Floating Lyrics, and Discord RPC.",
      cta: "Download Windows .exe",
      file: "OpenChord-v1.10.7-windows-x64-setup.exe",
      meta: "Portable .zip, Linux AppImage & .deb available"
    },
    {
      id: "wear",
      name: "Wear OS",
      badge: "v1.10.7 · Watch",
      desc: "Standalone & phone-synced watch companion to control your queue, likes, and playback straight from your wrist.",
      cta: "Download Wear APK",
      file: "OpenChordWear-v1.10.7.apk",
      meta: "Also bundled inside Phone app Settings"
    }
  ],

  fallbackReleases: [
    {
      tag: "v1.10.7",
      date: "Latest Release",
      name: "Home 3D Song Deck, One-Time Banner & Shazam Recognition",
      notes: "Direct song switching in Android Home 3D stack, one-time sign-in banner, Metrolist-style Song & Voice Recognition, and desktop stability fixes.",
      url: "https://github.com/hehewhy321-afk/openchord/releases/tag/v1.10.7",
      latest: true
    },
    {
      tag: "v1.10.6",
      date: "Feature Release",
      name: "Mochy Audio Lab, JS & Source Modules & Floating Lyrics",
      notes: "Added full Audio Lab DSP studio, Monochrome / Apple Music / JioSaavn source modules, Desktop & Android Floating Lyrics, and 16 redesigned player decks.",
      url: "https://github.com/hehewhy321-afk/openchord/releases/tag/v1.10.6",
      latest: false
    },
    {
      tag: "v1.10.5",
      date: "Desktop Release",
      name: "Streamlined Windows & Linux Packaging",
      notes: "Streamlined release artifacts (.exe Setup, Portable .zip, Linux AppImage & .deb, Phone/TV/Wear APKs), redesigned Settings, and instant startup.",
      url: "https://github.com/hehewhy321-afk/openchord/releases/tag/v1.10.5",
      latest: false
    }
  ]
};
