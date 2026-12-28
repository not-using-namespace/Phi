(() => {
  'use strict';

  const root = document.getElementById('appRoot');
  const topbar = document.getElementById('topbar');
  const mainNav = document.getElementById('mainNav');
  const omniForm = document.getElementById('omniSearchForm');
  const omniInput = document.getElementById('omniSearchInput');
  const searchScope = document.getElementById('searchScope');
  const mobileNav = document.getElementById('mobileBottomNav');
  const settingsDialog = document.getElementById('settingsDialog');
  const settingsModalBody = document.getElementById('settingsModalBody');
  const searchWrap = document.getElementById('searchWrap');
  const searchSuggestions = document.getElementById('searchSuggestions');
  const readerChaptersDialog = document.getElementById('readerChaptersDialog');
  const readerChaptersBody = document.getElementById('readerChaptersBody');
  const readerSettingsDialog = document.getElementById('readerSettingsDialog');
  const readerSettingsBody = document.getElementById('readerSettingsBody');
  const mangaDownloadDialog = document.getElementById('mangaDownloadDialog');
  const mangaDownloadBody = document.getElementById('mangaDownloadBody');

  function loadReaderPrefs() {
    const defaults = {
      direction: 'auto', // auto | ltr | rtl | strip
      stripGap: 0,
      widthPx: 820,
      autoScrollMode: 'continuous',
      autoScrollSpeed: 150,
      progressPos: 'left',
      preloadMode: 'some',
      hideMode: 'double',
      greyscale: false,
      dimPercent: 0,
    };
    try {
      return { ...defaults, ...JSON.parse(localStorage.getItem('psi_reader_prefs') || '{}') };
    } catch (_) {
      return defaults;
    }
  }

  const PHI_THEMES = [
    {
      id: 'yotsuba',
      name: 'Yotsuba',
      dark: { bg: '#14100d', card: '#281f1a', bar: '#c8b2a2', pill: '#4a362a', s1: '#f6d167', s2: '#f29f8f', dot: '#f47200' },
      light: { bg: '#fff8ee', card: '#f4e1cc', bar: '#664c3a', pill: '#dec2a2', s1: '#d95b00', s2: '#4d7c2b', dot: '#d95b00' },
    },
    {
      id: 'tokyo-night',
      name: 'Tokyo Night',
      dark: { bg: '#16161e', card: '#24283b', bar: '#9aa5ce', pill: '#343b58', s1: '#bb9af7', s2: '#7dcfff', dot: '#7aa2f7' },
      light: { bg: '#e6e7ed', card: '#d5d6db', bar: '#50587a', pill: '#c0c2cc', s1: '#5a4a78', s2: '#0f4b6e', dot: '#34548a' },
    },
    {
      id: 'monochrome',
      name: 'Monochrome',
      dark: { bg: '#000000', card: '#181818', bar: '#d4d4d4', pill: '#2e2e2e', s1: '#7a7a7a', s2: '#ffffff', dot: '#ffffff' },
      light: { bg: '#ffffff', card: '#e8e8e8', bar: '#222222', pill: '#cfcfcf', s1: '#737373', s2: '#000000', dot: '#000000' },
    },
    {
      id: 'lavender',
      name: 'Lavender',
      dark: { bg: '#110e1c', card: '#251e3a', bar: '#beb0e6', pill: '#3a2f5c', s1: '#7b46af', s2: '#cbb2ff', dot: '#a177ff' },
      light: { bg: '#f6f3ff', card: '#e0d7f7', bar: '#58467a', pill: '#cbbce9', s1: '#7b46af', s2: '#a177ff', dot: '#7b46af' },
    },
    {
      id: 'midnight-dusk',
      name: 'Midnight Dusk',
      dark: { bg: '#16151d', card: '#2a2736', bar: '#c2b6ca', pill: '#3d384d', s1: '#2ed965', s2: '#f02475', dot: '#f02475' },
      light: { bg: '#fff5f8', card: '#f2d9e3', bar: '#664958', pill: '#e3becd', s1: '#2c7a26', s2: '#bb0054', dot: '#bb0054' },
    },
    {
      id: 'nord',
      name: 'Nord',
      dark: { bg: '#242933', card: '#3b4252', bar: '#c2cad8', pill: '#4c566a', s1: '#81a1c1', s2: '#88c0d0', dot: '#88c0d0' },
      light: { bg: '#eceff4', card: '#d8dee9', bar: '#4c566a', pill: '#c0c9da', s1: '#5e81ac', s2: '#88c0d0', dot: '#5e81ac' },
    },
    {
      id: 'strawberry',
      name: 'Strawberry Daiquiri',
      dark: { bg: '#1b1316', card: '#34242a', bar: '#d6b6be', pill: '#4c353e', s1: '#f4c26b', s2: '#ff6e8c', dot: '#ff6e8c' },
      light: { bg: '#fff5f7', card: '#f4d8df', bar: '#6c4751', pill: '#e7bfc9', s1: '#d99a26', s2: '#b61e40', dot: '#b61e40' },
    },
    {
      id: 'tako',
      name: 'Tako',
      dark: { bg: '#1b1b26', card: '#2f2f43', bar: '#c4bed6', pill: '#44445e', s1: '#8e84d6', s2: '#f3b375', dot: '#f3b375' },
      light: { bg: '#f7f5f9', card: '#e3dde9', bar: '#584e69', pill: '#cfc6da', s1: '#66577e', s2: '#f3b375', dot: '#66577e' },
    },
    {
      id: 'teal-turquoise',
      name: 'Teal & Turquoise',
      dark: { bg: '#0c1718', card: '#1b3133', bar: '#a6cfc9', pill: '#29484b', s1: '#bf2828', s2: '#40e0d0', dot: '#40e0d0' },
      light: { bg: '#effbfa', card: '#cdebe8', bar: '#39615e', pill: '#add8d4', s1: '#bf2828', s2: '#008080', dot: '#008080' },
    },
    {
      id: 'tidal-wave',
      name: 'Tidal Wave',
      dark: { bg: '#071726', card: '#12314d', bar: '#a6cde6', pill: '#1e4a70', s1: '#4ade80', s2: '#38a5ff', dot: '#38a5ff' },
      light: { bg: '#f0f7ff', card: '#cde2f5', bar: '#395c75', pill: '#afcce8', s1: '#1c8549', s2: '#0066a8', dot: '#0066a8' },
    },
    {
      id: 'yin-yang',
      name: 'Yin & Yang',
      dark: { bg: '#101012', card: '#232327', bar: '#b3b3bd', pill: '#34343a', s1: '#050506', s2: '#ffffff', dot: '#ffffff' },
      light: { bg: '#fdfdfd', card: '#e6e6ea', bar: '#3f3f46', pill: '#d1d1d6', s1: '#ffffff', s2: '#111113', dot: '#111113' },
    },
    {
      id: 'monokai',
      name: 'Monokai',
      dark: { bg: '#1e1f1c', card: '#35362e', bar: '#c2c2b6', pill: '#494a3f', s1: '#a6e22e', s2: '#f92672', dot: '#f92672' },
      light: { bg: '#fafafa', card: '#e3e3d8', bar: '#575447', pill: '#cfcfbe', s1: '#5a8a00', s2: '#d61f61', dot: '#d61f61' },
    },
    {
      id: 'manga-ink',
      name: 'Manga Ink',
      dark: { bg: '#111111', card: '#1c1c1c', bar: '#b3b3b3', pill: '#333333', s1: '#eab308', s2: '#ffffff', dot: '#eab308' },
      light: { bg: '#f6f4ee', card: '#e2dfd4', bar: '#404040', pill: '#c9c4b6', s1: '#111111', s2: '#eab308', dot: '#111111' },
    },
    {
      id: 'oled-crimson',
      name: 'OLED Crimson',
      dark: { bg: '#000000', card: '#121216', bar: '#9a9aa4', pill: '#25252b', s1: '#dc2626', s2: '#f87171', dot: '#dc2626' },
      light: { bg: '#faf8f5', card: '#e8e3dc', bar: '#52525b', pill: '#cfc8be', s1: '#b91c1c', s2: '#3f3f46', dot: '#b91c1c' },
    },
    {
      id: 'indigo-night',
      name: 'Indigo Night',
      dark: { bg: '#14122b', card: '#211e42', bar: '#c2bde8', pill: '#342f61', s1: '#9e96f5', s2: '#ffb83d', dot: '#ffb83d' },
      light: { bg: '#f4f3ff', card: '#dcd9f5', bar: '#464270', pill: '#c0bce8', s1: '#3c3591', s2: '#9a6000', dot: '#9a6000' },
    },
    {
      id: 'sakura-day',
      name: 'Sakura Day',
      dark: { bg: '#1e1017', card: '#361e2b', bar: '#d6b2c2', pill: '#4e2b3f', s1: '#f8bbd0', s2: '#f06292', dot: '#f06292' },
      light: { bg: '#fff5f8', card: '#f7e4ea', bar: '#694456', pill: '#e6c5d0', s1: '#f48fb1', s2: '#c2185b', dot: '#c2185b' },
    },
    {
      id: 'deep-sea',
      name: 'Deep Sea',
      dark: { bg: '#06222b', card: '#0d3440', bar: '#9fd0d6', pill: '#194d5e', s1: '#7ce8ff', s2: '#35d0ba', dot: '#35d0ba' },
      light: { bg: '#edfcfc', card: '#c8ebea', bar: '#2d5f69', pill: '#a6d6d5', s1: '#0b6482', s2: '#0d7a6c', dot: '#0d7a6c' },
    },
    {
      id: 'manga-print',
      name: 'Manga Print',
      dark: { bg: '#111111', card: '#242424', bar: '#b8b8b8', pill: '#383838', s1: '#f7f7f7', s2: '#d7261e', dot: '#d7261e' },
      light: { bg: '#ffffff', card: '#f0f0f0', bar: '#444444', pill: '#d4d4d4', s1: '#111111', s2: '#d7261e', dot: '#d7261e' },
    },
    {
      id: 'twilight-plum',
      name: 'Twilight Plum',
      dark: { bg: '#24102f', card: '#371a47', bar: '#d6b6e3', pill: '#4e2763', s1: '#c4a7ff', s2: '#ff7ac6', dot: '#ff7ac6' },
      light: { bg: '#fcf4ff', card: '#ebd4f5', bar: '#613f73', pill: '#d6b7e6', s1: '#5f2e91', s2: '#a61a6e', dot: '#a61a6e' },
    },
    {
      id: 'forest-spirit',
      name: 'Forest Spirit',
      dark: { bg: '#10211a', card: '#1a3328', bar: '#b6d1ad', pill: '#294d3d', s1: '#7fd4c0', s2: '#a8d86e', dot: '#a8d86e' },
      light: { bg: '#f3f8f0', card: '#d7e6cf', bar: '#3c5947', pill: '#b8d1ab', s1: '#1f6b5c', s2: '#41701f', dot: '#41701f' },
    },
    {
      id: 'cel-sky',
      name: 'Cel Sky',
      dark: { bg: '#0c1729', card: '#1a2f52', bar: '#a6c1e8', pill: '#274373', s1: '#7dd3fc', s2: '#60a5fa', dot: '#60a5fa' },
      light: { bg: '#eaf4ff', card: '#d7e8fb', bar: '#3d5880', pill: '#b6d1f0', s1: '#0b6e99', s2: '#1d5fd1', dot: '#1d5fd1' },
    },
    {
      id: 'oled-blue',
      name: 'OLED Blue',
      dark: { bg: '#000000', card: '#141414', bar: '#a6a6a6', pill: '#292929', s1: '#7fd4ff', s2: '#8ab4ff', dot: '#8ab4ff' },
      light: { bg: '#f7f9fc', card: '#e0e6f0', bar: '#4b5563', pill: '#c3cde0', s1: '#0b6482', s2: '#1a73e8', dot: '#1a73e8' },
    },
    {
      id: 'retro-vhs',
      name: 'Retro VHS',
      dark: { bg: '#1d1b2f', card: '#2d2a47', bar: '#cfc4a9', pill: '#423d66', s1: '#67e8f9', s2: '#ff6b4a', dot: '#ff6b4a' },
      light: { bg: '#fff9eb', card: '#eae0c9', bar: '#524b63', pill: '#d1c4a7', s1: '#0b6e7d', s2: '#c74022', dot: '#c74022' },
    },
    {
      id: 'paper-mint',
      name: 'Paper Mint',
      dark: { bg: '#0c1c18', card: '#18362f', bar: '#a2d1c1', pill: '#254f45', s1: '#67e8f9', s2: '#34d399', dot: '#34d399' },
      light: { bg: '#f3faf7', card: '#deefe8', bar: '#3d6359', pill: '#bddcd0', s1: '#0b6482', s2: '#08735c', dot: '#08735c' },
    },
  ];

  function loadInitialThemeState() {
    let themeName = localStorage.getItem('phi_theme_name') || '';
    let themeMode = localStorage.getItem('phi_theme_mode') || '';
    let fluidAnim = localStorage.getItem('phi_fluid_anim') === 'true';

    const devDef = window.__PHI_THEME_DEFAULT__;
    if (devDef && typeof devDef === 'object' && devDef.ts) {
      const lastAppliedTs = Number(localStorage.getItem('phi_theme_default_ts') || '0');
      if (Number(devDef.ts) > lastAppliedTs) {
        if (devDef.name && PHI_THEMES.some((t) => t.id === devDef.name)) themeName = devDef.name;
        if (['system', 'light', 'dark'].includes(devDef.mode)) themeMode = devDef.mode;
        if (typeof devDef.anim === 'boolean') fluidAnim = devDef.anim;
        try { localStorage.setItem('phi_theme_default_ts', String(devDef.ts)); } catch (_) { }
      }
    }

    if (!themeName || !themeMode) {
      const legacy = localStorage.getItem('psi_theme') || '';
      if (legacy === 'yotsuba-light') {
        themeName = themeName || 'yotsuba';
        themeMode = themeMode || 'light';
      } else if (legacy === 'yotsuba-dark') {
        themeName = themeName || 'yotsuba';
        themeMode = themeMode || 'dark';
      }
    }
    if (!PHI_THEMES.some((t) => t.id === themeName)) themeName = 'yotsuba';
    if (!['system', 'light', 'dark'].includes(themeMode)) themeMode = 'dark';
    return { themeName, themeMode, fluidAnim };
  }

  const initTheme = loadInitialThemeState();

  const state = {
    route: 'home',
    mangaSource: 'weebcentral',
    theme: initTheme.themeName + '-' + initTheme.themeMode,
    themeName: initTheme.themeName,
    themeMode: initTheme.themeMode,
    fluidAnim: initTheme.fluidAnim,
    system: null,
    library: { continueItems: [], bookmarks: [], trackedItems: {}, aniHstsCount: 0 },
    trackers: null,
    libraryFilter: 'all',
    librarySyncOpen: false,
    mediaMode: (() => {
      try {
        const saved = localStorage.getItem('phi_media_mode') || 'anime';
        return ['anime', 'manga', 'manhwa', 'novels'].includes(saved) ? saved : 'anime';
      } catch (_) {
        return 'anime';
      }
    })(),
    novelSource: 'anilist',
    novelSort: 'TRENDING_DESC',
    novelQuery: '',
    novelDetail: null,
    novelDownloads: [],
    novelChapterLimit: 120,
    novelReader: {
      loadSeq: 0,
      chapterId: '',
      chapterIndex: 0,
      title: '',
      html: '',
      plainText: '',
      hudVisible: true,
      settingsOpen: false,
      ttsPlaying: false,
      ttsRate: 1.0,
      prefs: (() => {
        try {
          return {
            fontSize: 18,
            lineHeight: 1.75,
            fontFamily: 'serif',
            widthPx: 680,
            theme: 'oled',
            align: 'left',
            ...JSON.parse(localStorage.getItem('phi_novel_prefs') || '{}'),
          };
        } catch (_) {
          return { fontSize: 18, lineHeight: 1.75, fontFamily: 'serif', widthPx: 680, theme: 'oled', align: 'left' };
        }
      })(),
    },
    schedule: {
      weekOffset: 0,
      selectedDayKey: '',
      query: '',
      weekCache: new Map(),
      clockTimer: null,
    },
    homeData: null,
    homeRefreshing: false,
    recs: { anime: null, comics: null },
    filterMeta: null,
    mangaGapMeta: null,
    comicFilters: {
      open: false,
      q: '',
      type: 'manhwa',
      types: [],
      sort: 'followedCount',
      contentRating: 'safe_suggestive',
      genres: [],
      excludeGenres: [],
      demographic: '',
      status: '',
      chaptersMin: '',
      chaptersMax: '',
      yearFrom: '',
      yearTo: '',
      author: '',
      artist: '',
    },
    animeFilters: {
      open: false,
      q: '',
      genres: [],
      excludeGenres: [],
      excludeLists: [],
      season: '',
      year: '',
      type: '',
      status: '',
      language: '',
      rating: '',
      source: '',
      epRange: '',
      sort: 'TRENDING_DESC',
    },
    routeSeq: 0,
    hls: null,
    detailChapterLimit: 120,
    watch: {
      loadSeq: 0,
      detail: null,
      miruroId: '',
      anilistId: 0,
      title: '',
      searchIndex: 1,
      episodes: [],
      epRangeIdx: 0,
      currentEp: '1',
      mode: 'sub',
      subType: (typeof localStorage !== 'undefined' && localStorage.getItem('phi_sub_type')) || 'auto',
      quality: 'best',
      streamData: null,
      selectedStreamIdx: 0,
      preloadedEpCache: {},
      loadingTimer: null,
      loadingStartedAt: 0,
      loadingPct: 0,
      loadingLabel: '',
      theater: false,
      autoNext: (typeof localStorage === 'undefined' || localStorage.getItem('phi_auto_next') !== '0'),
      videoFit: (typeof localStorage !== 'undefined' && ['contain', 'cover', 'fill', 'zoom'].includes(localStorage.getItem('phi_video_fit'))) ? localStorage.getItem('phi_video_fit') : 'contain',
      playbackSpeed: (() => {
        try {
          const v = Number(localStorage.getItem('phi_video_speed') || 1);
          return Number.isFinite(v) && v >= 0.5 && v <= 2 ? v : 1;
        } catch (_) { return 1; }
      })(),
      volume: (() => {
        try {
          const raw = localStorage.getItem('phi_video_vol');
          const v = raw === null ? 1 : Number(raw);
          return Number.isFinite(v) && v >= 0 && v <= 1 ? v : 1;
        } catch (_) { return 1; }
      })(),
      muted: (typeof localStorage !== 'undefined' && localStorage.getItem('phi_video_muted') === '1'),
      subSize: (typeof localStorage !== 'undefined' && ['sm', 'md', 'lg'].includes(localStorage.getItem('phi_sub_size'))) ? localStorage.getItem('phi_sub_size') : 'md',
      subDelay: 0,
      subCues: [],
      subLoadSeq: 0,
      subLastIdx: -1,
      upNextDismissedForEp: '',
      upNextTimer: null,
      upNextCountdown: 0,
      hudToastTimer: null,
      resumeTime: 0,
      duration: 0,
      lastSavedAt: 0,
      lastSavedTime: -1,
    },
    mangaDetail: null,
    mangaChapters: [],
    mangaScanlators: [],
    comicDownloads: null,
    offlineExpandedKeys: new Set(),
    dlPollTimer: null,
    dlLastSig: '',
    netCompatCacheGen: 0,
    detailGroupFilter: '',
    reader: {
      loadSeq: 0,
      chapterId: '',
      chapterIndex: 0,
      pages: [],
      pageIndex: 0,
      mode: 'strip', // strip | single | double
      rtl: true,
      widthPx: 820,
      dataSaver: false,
      hudVisible: true,
      lockGroup: true,
      lockedGroupId: '',
      lockedGroupName: '',
      modalSearch: '',
      modalGroupFilter: '',
      modalSort: 'chapter',
      modalAsc: false,
      modalPage: 1,
      autoPlaying: false,
      autoRaf: null,
      autoStepTimer: null,
      lastTick: 0,
      resumePageIndex: null,
      resumeScrollRatio: null,
      resumeScrollY: null,
      restorePending: false,
      lastSavedAt: 0,
      lastSavedScrollY: -1,
      lastSavedPage: -1,
      prefetchChapterId: '',
      prefetchedPages: null,
      prefs: loadReaderPrefs(),
    },
  };

  function esc(v) {
    return String(v ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function toast(msg) {
    const stack = document.getElementById('toastStack');
    const el = document.createElement('div');
    el.className = 'toast';
    el.textContent = msg;
    stack.appendChild(el);
    setTimeout(() => el.remove(), 3400);
  }

  async function api(url, opts = {}) {
    const res = await fetch(url, opts);
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    return data;
  }

  function stopAutoScroll() {
    if (state.reader.autoRaf) {
      cancelAnimationFrame(state.reader.autoRaf);
      state.reader.autoRaf = null;
    }
    if (state.reader.autoStepTimer) {
      clearInterval(state.reader.autoStepTimer);
      state.reader.autoStepTimer = null;
    }
    state.reader.autoPlaying = false;
  }

  function stopScheduleClock() {
    if (state.schedule?.clockTimer) {
      clearInterval(state.schedule.clockTimer);
      state.schedule.clockTimer = null;
    }
  }

  function stopSpotlightTimer() {
    if (state.spotlightTimer) {
      clearInterval(state.spotlightTimer);
      state.spotlightTimer = null;
    }
  }

  function phiCoverFallbackUrl(kind, malId, anilistId, title) {
    const k = String(kind || 'anime').toLowerCase();
    const normKind = (k.includes('manga') || k.includes('manhwa') || k.includes('manhua') || k.includes('novel')) ? 'manga' : 'anime';
    const enc = (v) => encodeURIComponent(String(v || '')).replace(/'/g, '%27');
    return `/api/anime/cover?kind=${enc(normKind)}&malId=${enc(malId)}&anilistId=${enc(anilistId)}&title=${enc(title)}`;
  }

  function phiCoverSrc(rawUrl, kind, malId, anilistId, title) {
    const u = String(rawUrl || '').trim();
    const hasMeta = Boolean(malId || anilistId || title);
    if (!u) return hasMeta ? phiCoverFallbackUrl(kind, malId, anilistId, title) : '/phi-card-placeholder.svg';
    if (state.__anilistCdnBlocked && /anilist\.co/i.test(u) && hasMeta) {
      return phiCoverFallbackUrl(kind, malId, anilistId, title);
    }
    return u;
  }

  function phiImgErrAttr(kind, malId, anilistId, title) {
    const fb = phiCoverFallbackUrl(kind, malId, anilistId, title);
    return `window.__phiCoverFallback(this,'${esc(fb)}')`;
  }

  window.__phiCoverFallback = (img, fbUrl) => {
    if (!img) return;
    if (/anilist\.co/i.test(img.getAttribute('src') || '')) {
      state.__anilistCdnBlocked = true;
    }
    if (!img.dataset.phiFbTried && fbUrl && img.getAttribute('src') !== fbUrl) {
      img.dataset.phiFbTried = '1';
      img.src = fbUrl;
      return;
    }
    img.onerror = null;
    img.src = '/phi-card-placeholder.svg';
  };

  function exitPwFullscreen() {
    const shell = document.getElementById('playerShell');
    document.body.classList.remove('is-pw-fullscreen');
    shell?.classList.remove('is-pw-fullscreen');
    if (document.fullscreenElement || document.webkitFullscreenElement) {
      try {
        if (document.exitFullscreen) document.exitFullscreen().catch?.(() => { });
        else if (document.webkitExitFullscreen) document.webkitExitFullscreen();
      } catch (_) { }
    }
    try { window.PsiAndroid?.setFullscreenMode?.(false); } catch (_) { }
    try { screen.orientation?.unlock?.(); } catch (_) { }
    const fsBtn = document.getElementById('pwFsBtn');
    if (fsBtn) {
      fsBtn.innerHTML = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 9V5a1 1 0 0 1 1-1h4M20 9V5a1 1 0 0 0-1-1h-4M4 15v4a1 1 0 0 0 1 1h4M20 15v4a1 1 0 0 1-1 1h-4"/></svg>';
      fsBtn.setAttribute('aria-label', 'Enter fullscreen');
    }
  }

  function clearVideoSubtitles(video) {
    state.watch.subLoadSeq = (state.watch.subLoadSeq || 0) + 1;
    state.watch.subCues = [];
    const ov = document.getElementById('pwSubtitleOverlay');
    const bub = document.getElementById('pwSubtitleBubble');
    if (bub) bub.innerHTML = '';
    if (ov) ov.hidden = true;
    if (!video) return;
    try {
      if (video.textTracks) {
        for (let i = 0; i < video.textTracks.length; i++) {
          const tr = video.textTracks[i];
          if (!tr) continue;
          tr.mode = 'disabled';
          if (tr.cues) {
            for (let c = tr.cues.length - 1; c >= 0; c--) {
              try { tr.removeCue(tr.cues[c]); } catch (_) { }
            }
          }
        }
      }
      video.querySelectorAll('track').forEach((t) => {
        try { if (t.track) t.track.mode = 'disabled'; } catch (_) { }
        t.remove();
      });
    } catch (_) { }
  }

  function clearUpNextState() {
    if (state.watch.upNextTimer) {
      clearInterval(state.watch.upNextTimer);
      state.watch.upNextTimer = null;
    }
    state.watch.upNextCountdown = 0;
    const card = document.getElementById('pwUpNextCard');
    if (card) card.hidden = true;
  }

  const VIDEO_FIT_MODES = [
    { id: 'contain', label: 'Fit' },
    { id: 'cover', label: 'Crop' },
    { id: 'fill', label: 'Stretch' },
    { id: 'zoom', label: 'Zoom' },
  ];

  function getVideoFitLabel(id) {
    return (VIDEO_FIT_MODES.find((m) => m.id === id) || VIDEO_FIT_MODES[0]).label;
  }

  function showPwHudToast(msg) {
    const el = document.getElementById('pwHudToast');
    if (!el || !msg) return;
    el.textContent = msg;
    el.hidden = false;
    el.classList.remove('is-show');
    void el.offsetWidth;
    el.classList.add('is-show');
    if (state.watch.hudToastTimer) clearTimeout(state.watch.hudToastTimer);
    state.watch.hudToastTimer = setTimeout(() => {
      el.classList.remove('is-show');
      el.hidden = true;
    }, 1150);
  }

  function applyVideoFit(modeId, announce = false) {
    const valid = VIDEO_FIT_MODES.some((m) => m.id === modeId) ? modeId : 'contain';
    state.watch.videoFit = valid;
    try { localStorage.setItem('phi_video_fit', valid); } catch (_) { }
    const shell = document.getElementById('playerShell');
    if (shell) shell.setAttribute('data-fit', valid);
    const label = getVideoFitLabel(valid);
    const btn = document.getElementById('pwFitBtn');
    if (btn) {
      const lblEl = btn.querySelector('.pw-fit-lbl');
      if (lblEl) lblEl.textContent = label;
      btn.setAttribute('title', `Screen size: ${label} (Z)`);
      btn.classList.toggle('is-active', valid !== 'contain');
    }
    document.querySelectorAll('[data-pw-fit]').forEach((chip) => {
      chip.classList.toggle('active', chip.getAttribute('data-pw-fit') === valid);
    });
    if (announce) showPwHudToast(`Screen: ${label}`);
  }

  function cycleVideoFit() {
    const curIdx = VIDEO_FIT_MODES.findIndex((m) => m.id === state.watch.videoFit);
    const next = VIDEO_FIT_MODES[(curIdx + 1) % VIDEO_FIT_MODES.length];
    applyVideoFit(next.id, true);
  }

  function togglePwFullscreen() {
    const shell = document.getElementById('playerShell');
    if (!shell) return;
    const currentlyFs = shell.classList.contains('is-pw-fullscreen')
      || document.fullscreenElement === shell
      || document.webkitFullscreenElement === shell;
    if (currentlyFs) {
      exitPwFullscreen();
      return;
    }
    document.body.classList.add('is-pw-fullscreen');
    shell.classList.add('is-pw-fullscreen');
    const fsBtn = document.getElementById('pwFsBtn');
    if (fsBtn) {
      fsBtn.innerHTML = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 4v4a1 1 0 0 1-1 1H4M15 4v4a1 1 0 0 0 1 1h4M9 20v-4a1 1 0 0 0-1-1H4M15 20v-4a1 1 0 0 1 1-1h4"/></svg>';
      fsBtn.setAttribute('aria-label', 'Exit fullscreen');
    }
    updateTrackCueLinesForHud();
    if (window.PsiAndroid && typeof window.PsiAndroid.setFullscreenMode === 'function') {
      try { window.PsiAndroid.setFullscreenMode(true); } catch (_) { }
    } else {
      try {
        if (shell.requestFullscreen) shell.requestFullscreen().catch?.(() => { });
        else if (shell.webkitRequestFullscreen) shell.webkitRequestFullscreen();
        try { screen.orientation?.lock?.('landscape')?.catch?.(() => { }); } catch (_) { }
      } catch (_) { }
    }
  }

  function destroyPlayer(keepImmersive = false) {
    if (state.hls) {
      try { state.hls.destroy(); } catch (_) { }
      state.hls = null;
    }
    const video = document.getElementById('animeVideo');
    if (video) {
      clearVideoSubtitles(video);
      try {
        video.onplaying = null;
        video.oncanplay = null;
        video.oncanplaythrough = null;
        video.onloadeddata = null;
        video.onwaiting = null;
        video.onprogress = null;
        video.onerror = null;
        video.onended = null;
        if (!keepImmersive) {
          video.pause();
          video.removeAttribute('src');
          video.load();
        } else {
          video.pause();
        }
      } catch (_) { }
    }
    if (state.watch.hudTimer) {
      clearTimeout(state.watch.hudTimer);
      state.watch.hudTimer = null;
    }
    clearUpNextState();
    if (state.watch.loadingTimer) {
      clearInterval(state.watch.loadingTimer);
      state.watch.loadingTimer = null;
    }
    if (state.watch.waitTimer) {
      clearTimeout(state.watch.waitTimer);
      state.watch.waitTimer = null;
    }
    const bufPill = document.getElementById('pwBufferPill');
    if (bufPill) bufPill.hidden = true;
    state.watch.fallbackLocked = false;
    stopAutoScroll();
    stopScheduleClock();
    stopSpotlightTimer();
    if (!keepImmersive) {
      stopNovelTts();
      exitPwFullscreen();
      document.body.classList.remove('reader-immersive');
      document.body.classList.remove('watch-immersive');
      document.body.classList.remove('novel-immersive');
    }
  }

  const PHI_MEDIA_MODES = {
    anime: { label: 'Anime', icon: '/icons/anime.svg', color: '#ffb53d' },
    manga: { label: 'Manga', icon: '/icons/manga.svg', color: '#ff6b6b' },
    manhwa: { label: 'Manhwa', icon: '/icons/manhwa.svg', color: '#38d5ee' },
    novels: { label: 'Novel', icon: '/icons/lightnovel.svg', color: '#a594ff' },
  };
  const PHI_MODE_PLACEHOLDER = { label: 'Explore', icon: '/icons/phi-search.svg', animatedIcon: '/icons/phi-glass-animated.svg', color: '#d61f2c' };

  function syncMediaModeIcon(isArcOpen = false) {
    const btn = document.getElementById('mediaModeBtn');
    const icon = document.getElementById('mediaModeBtnIcon');
    const lbl = document.getElementById('mediaModeBtnLabel');
    if (!icon || !btn) return;
    if (isArcOpen) {
      icon.src = PHI_MODE_PLACEHOLDER.animatedIcon;
      if (lbl) lbl.textContent = PHI_MODE_PLACEHOLDER.label;
      return;
    }
    const activeMode = btn.dataset.activeMode || '';
    const cfg = (activeMode && PHI_MEDIA_MODES[activeMode]) ? PHI_MEDIA_MODES[activeMode] : PHI_MODE_PLACEHOLDER;
    icon.src = cfg.icon;
    if (lbl) lbl.textContent = cfg.label;
  }

  function syncMediaModeButton(modeKey, isActiveMode = false) {
    const validKey = PHI_MEDIA_MODES[modeKey] ? modeKey : (state.mediaMode || '');
    if (isActiveMode && validKey) state.mediaMode = validKey;
    const cfg = (isActiveMode && validKey) ? PHI_MEDIA_MODES[validKey] : PHI_MODE_PLACEHOLDER;
    const btn = document.getElementById('mediaModeBtn');
    const icon = document.getElementById('mediaModeBtnIcon');
    const lbl = document.getElementById('mediaModeBtnLabel');
    const isArcOpen = !!(btn && btn.classList.contains('is-arc-open'));
    if (btn) {
      btn.dataset.activeMode = isActiveMode ? validKey : '';
      btn.style.setProperty('--mode-accent', cfg.color);
      btn.classList.toggle('is-placeholder', !isActiveMode);
    }
    if (icon) icon.src = isArcOpen ? PHI_MODE_PLACEHOLDER.animatedIcon : cfg.icon;
    if (lbl) lbl.textContent = isArcOpen ? PHI_MODE_PLACEHOLDER.label : cfg.label;
    document.querySelectorAll('[data-pick-mode]').forEach((el) => {
      el.classList.toggle('is-selected', isActiveMode && el.getAttribute('data-pick-mode') === validKey);
    });
  }

  function closeMediaModeArc() {
    const arc = document.getElementById('mediaModeArc');
    const backdrop = document.getElementById('mediaModeBackdrop');
    const btn = document.getElementById('mediaModeBtn');
    const nav = document.getElementById('mobileBottomNav');
    if (arc) {
      arc.classList.remove('is-open');
      arc.hidden = true;
    }
    if (backdrop) backdrop.hidden = true;
    if (nav) nav.classList.remove('is-explore-focus');
    if (btn) {
      btn.setAttribute('aria-expanded', 'false');
      btn.classList.remove('is-arc-open');
    }
    syncMediaModeIcon(false);
  }

  function toggleMediaModeArc() {
    const arc = document.getElementById('mediaModeArc');
    const backdrop = document.getElementById('mediaModeBackdrop');
    const btn = document.getElementById('mediaModeBtn');
    const nav = document.getElementById('mobileBottomNav');
    if (!arc || !backdrop) return;
    const willOpen = arc.hidden;
    closeCollectionMenu();
    if (!willOpen) {
      closeMediaModeArc();
      return;
    }
    const isModeRoute = state.route === 'anime' || state.route === 'manga' || state.route === 'manhwa' || state.route === 'novels' || state.route === 'novel-detail' || state.route === 'novel-reader';
    if (nav) nav.classList.add('is-explore-focus');
    if (btn) {
      btn.setAttribute('aria-expanded', 'true');
      btn.classList.add('is-arc-open');
    }
    syncMediaModeButton(isModeRoute ? (state.route.startsWith('novel') ? 'novels' : state.route) : '', isModeRoute);
    backdrop.hidden = false;
    arc.hidden = false;
    syncMediaModeIcon(true);
    requestAnimationFrame(() => arc.classList.add('is-open'));
  }

  function setNavActive(routeName) {
    const isCollection = routeName === 'library' || routeName === 'downloaded';
    const isNovels = routeName === 'novels' || routeName === 'novel-detail' || routeName === 'novel-reader';
    const isModeRoute = routeName === 'anime' || routeName === 'manga' || routeName === 'manhwa' || isNovels;
    if (isModeRoute) {
      const nextMode = isNovels ? 'novels' : routeName;
      try { localStorage.setItem('phi_media_mode', nextMode); } catch (_) { }
      syncMediaModeButton(nextMode, true);
    } else {
      syncMediaModeButton('', false);
    }
    const isOfflineRoute = routeName === 'downloaded';
    const collIconSvg = isOfflineRoute
      ? '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>'
      : '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z"/></svg>';
    const collLabel = isOfflineRoute ? 'Offline' : 'Library';
    mainNav?.querySelectorAll('.nav-pill').forEach((btn) => {
      if (btn.dataset.collectionTrigger) {
        btn.classList.toggle('active', isCollection);
        const span = btn.querySelector('span');
        if (span) span.textContent = collLabel;
      } else if (btn.dataset.route === 'novels') btn.classList.toggle('active', isNovels);
      else btn.classList.toggle('active', btn.dataset.route === routeName);
    });
    mobileNav?.querySelectorAll('.mb-nav-btn').forEach((btn) => {
      if (btn.dataset.collectionTrigger) {
        btn.classList.toggle('active', isCollection);
        btn.innerHTML = `${collIconSvg}<span>${collLabel}</span>`;
        btn.setAttribute('aria-label', isOfflineRoute ? 'Offline (tap for Library)' : 'Library and Offline');
      } else if (btn.dataset.modeTrigger) btn.classList.toggle('active', isModeRoute);
      else btn.classList.toggle('active', btn.dataset.route === routeName);
    });
  }

  function closeCollectionMenu() {
    const menu = document.getElementById('collectionMenu');
    const backdrop = document.getElementById('collectionMenuBackdrop');
    if (menu) menu.hidden = true;
    if (backdrop) backdrop.hidden = true;
    document.querySelectorAll('[data-collection-trigger]').forEach((b) => b.setAttribute('aria-expanded', 'false'));
  }

  function toggleCollectionMenu(triggerEl) {
    const menu = document.getElementById('collectionMenu');
    const backdrop = document.getElementById('collectionMenuBackdrop');
    if (!menu || !backdrop) return;
    const willOpen = menu.hidden;
    closeMediaModeArc();
    closeCollectionMenu();
    if (!willOpen) return;
    const isDesktop = triggerEl?.dataset?.collectionTrigger === 'desktop';
    menu.classList.toggle('is-desktop', isDesktop);
    menu.hidden = false;
    backdrop.hidden = false;
    triggerEl?.setAttribute('aria-expanded', 'true');
  }

  function updateEngineBadge() {
    const dot = document.getElementById('engineDot');
    const txt = document.getElementById('engineBadgeText');
    const btn = document.getElementById('openSettingsBtn');
    const nc = state.system?.netCompat;
    const gwActive = Boolean(nc?.gatewayActive);
    if (txt) txt.textContent = 'Settings';
    if (btn) {
      btn.title = gwActive
        ? `Phi Settings · Approved Gateway Active (${nc.gatewayLabel || 'Gateway'})`
        : 'Phi Settings';
    }
    if (!dot || !state.system) return;
    dot.style.background = gwActive ? '#f59e0b' : '#10b981';
  }

  async function refreshSystemAndLibrary() {
    const [sys, lib, trk] = await Promise.all([
      api('/api/system/status'),
      api('/api/library'),
      api('/api/trackers/status').catch(() => null),
    ]);
    state.system = sys;
    state.library = lib;
    if (trk) state.trackers = trk;
    state.watch.quality = sys.config?.defaultQuality || 'best';
    state.watch.mode = sys.config?.defaultAudio || 'sub';
    state.reader.dataSaver = Boolean(sys.config?.dataSaver);
    updateEngineBadge();
  }

  function isBookmarked(key) {
    return (state.library.bookmarks || []).some((b) => b.key === key);
  }

  async function toggleBookmarkItem(item) {
    const res = await api('/api/library/bookmark', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(item),
    });
    state.library = res.library;
    toast(res.bookmarked ? `Saved "${item.title}" to Library` : `Removed "${item.title}" from Library`);
  }

  async function recordProgress(entry) {
    try {
      state.library = await api('/api/library/progress', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(entry),
      });
    } catch (_) { }
  }

  function formatClock(secs) {
    const s = Math.max(0, Math.floor(Number(secs) || 0));
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    const r = s % 60;
    return h > 0
      ? `${h}:${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`
      : `${m}:${String(r).padStart(2, '0')}`;
  }

  function inferComicSource(comicId = '', chapterId = '') {
    const id = String(chapterId || comicId || '');
    if (id.startsWith('at:')) return 'atsu';
    if (id.startsWith('mg:')) return 'mgeko';
    if (id.startsWith('wc:')) return 'weebcentral';
    if (id.startsWith('mp:')) return 'mangapill';
    if (id) return 'mangadex';
    return '';
  }

  function getReaderScrollRatio() {
    const maxScroll = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
    return Math.min(1, Math.max(0, (window.scrollY || 0) / maxScroll));
  }

  function buildCurrentProgressPayload(forceZero = false) {
    if (state.route === 'watch' && state.watch.miruroId) {
      const w = state.watch;
      const video = document.getElementById('animeVideo');
      const videoReady = Boolean(video && (video.readyState >= 1 || video.duration > 0 || video.currentTime > 0));
      const pendingResume = Number(w.resumeTime || 0);
      const t = forceZero
        ? 0
        : (pendingResume > 2
          ? Math.max(Number(videoReady ? (video.currentTime || 0) : 0), pendingResume)
          : (videoReady ? Number(video.currentTime || 0) : 0));
      const dur = Number(video?.duration || w.duration || 0);
      const cleanT = Math.max(0, Math.floor(Number.isFinite(t) ? t : 0));
      const cleanDur = Math.max(0, Math.floor(Number.isFinite(dur) ? dur : 0));
      const activeServer = w.preferredServer || shortServerName(w.streamData?.streams?.[w.selectedStreamIdx]?.server || '');
      return {
        key: `anime:${w.anilistId || w.miruroId}`,
        mediaType: 'anime',
        miruroId: w.miruroId,
        anilistId: String(w.anilistId || ''),
        title: w.title,
        searchIndex: w.searchIndex || 1,
        coverUrl: w.detail?.coverUrl || '',
        bannerUrl: w.detail?.bannerUrl || '',
        episodeCount: w.episodes.length,
        episode: String(w.currentEp || '1'),
        mode: w.mode,
        quality: w.quality,
        streamServer: activeServer,
        playbackTime: cleanT,
        duration: cleanDur,
        progressValue: String(w.currentEp || '1'),
        progressLabel: `EP ${w.currentEp || '1'}${cleanT > 2 ? ` · ${formatClock(cleanT)}` : ''}`,
      };
    }

    if (state.route === 'reader' && state.mangaDetail && state.reader.chapterId) {
      const d = state.mangaDetail;
      const r = state.reader;
      const ch = state.mangaChapters[r.chapterIndex];
      if (!ch) return null;
      const chNum = ch.chapter || String(r.chapterIndex + 1);
      const isStrip = r.mode === 'strip';
      const rawRatio = forceZero
        ? 0
        : (isStrip ? (r.restorePending && r.resumeScrollRatio != null ? Number(r.resumeScrollRatio) : getReaderScrollRatio()) : 0);
      const rawScrollY = forceZero
        ? 0
        : (isStrip ? (r.restorePending && r.resumeScrollY != null ? Number(r.resumeScrollY) : Math.max(0, Math.round(window.scrollY || 0))) : 0);
      const pageIdx = forceZero ? 0 : Math.max(0, Number(r.pageIndex || 0));
      const posBadge = isStrip
        ? (rawRatio > 0.03 ? `${Math.round(rawRatio * 100)}%` : '')
        : (r.pages.length > 0 && pageIdx > 0 ? `p.${pageIdx + 1}` : '');
      const grpCounts = {};
      state.mangaChapters.forEach((c) => {
        const g = c.scanId || c.group || 'default';
        grpCounts[g] = (grpCounts[g] || 0) + 1;
      });
      const maxGrpCh = Math.max(0, ...Object.values(grpCounts));
      const detailTotalCh = Math.max(
        Number(d.chapterCount || 0) || 0,
        Number.parseFloat(String(d.lastChapter || '0')) || 0,
        maxGrpCh
      );
      return {
        key: `${d.mediaType || 'manhwa'}:${d.mangadexId}`,
        mediaType: d.mediaType || 'manhwa',
        mangadexId: d.mangadexId,
        anilistId: d.anilistId || '',
        title: d.title,
        coverUrl: d.coverUrl || '',
        bannerUrl: d.bannerUrl || '',
        chapterCount: detailTotalCh > 0 ? Math.round(detailTotalCh) : 0,
        lastChapter: detailTotalCh > 0 ? String(Math.round(detailTotalCh)) : String(d.lastChapter || ''),
        source: d.source || inferComicSource(d.mangadexId, ch.id),
        chapterId: ch.id,
        chapter: chNum,
        chapterTitle: ch.title || '',
        scanId: ch.scanId || '',
        group: ch.group || '',
        lockGroup: Boolean(r.lockGroup),
        readerMode: r.mode,
        pageIndex: pageIdx,
        pageCount: r.pages.length || 0,
        scrollY: rawScrollY,
        scrollRatio: Number(rawRatio.toFixed(4)),
        progressValue: chNum,
        progressLabel: `Ch.${chNum}${ch.group ? ` · ${ch.group}` : ''}${posBadge ? ` · ${posBadge}` : ''}`,
      };
    }

    if (state.route === 'novel-reader' && state.novelDetail && state.novelReader.chapterId) {
      const d = state.novelDetail;
      const chapters = d.chapters || [];
      const idx = Math.max(0, Number(state.novelReader.chapterIndex || 0));
      const ch = chapters[idx];
      if (!ch) return null;
      const maxS = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      const rawRatio = forceZero ? 0 : Math.min(1, Math.max(0, (window.scrollY || 0) / maxS));
      const chNum = ch.chapter || String(idx + 1);
      const pctBadge = rawRatio > 0.03 ? ` · ${Math.round(rawRatio * 100)}%` : '';
      return {
        key: `novel:${d.id}`,
        mediaType: 'novel',
        mangadexId: d.id,
        anilistId: String(d.anilistId || ''),
        source: d.source || '',
        title: d.title,
        coverUrl: d.coverUrl || '',
        chapterCount: chapters.length,
        lastChapter: String(chapters.length),
        chapterId: ch.id,
        chapter: String(chNum),
        chapterTitle: state.novelReader.title || ch.title || `Chapter ${idx + 1}`,
        scrollY: forceZero ? 0 : Math.max(0, Math.round(window.scrollY || 0)),
        scrollRatio: Number(rawRatio.toFixed(4)),
        progressValue: String(chNum),
        progressLabel: `Ch.${chNum}${pctBadge}`,
      };
    }
    return null;
  }

  let readerSaveTimer = null;
  function flushActiveProgress(useBeacon = false, forceZero = false) {
    const payload = buildCurrentProgressPayload(forceZero);
    if (!payload) return Promise.resolve();

    // Update local cache immediately so Continue cards stay in sync offline or before round-trip
    const cur = state.library.continueItems || [];
    const nextItem = { ...payload, updatedAt: Date.now() };
    state.library = {
      ...state.library,
      continueItems: [nextItem, ...cur.filter((x) => x.key !== payload.key)].slice(0, 60),
    };

    if (useBeacon) {
      const json = JSON.stringify(payload);
      let sent = false;
      try {
        if (navigator.sendBeacon) {
          sent = navigator.sendBeacon('/api/library/progress', new Blob([json], { type: 'application/json' }));
        }
      } catch (_) { }
      if (!sent) {
        fetch('/api/library/progress', {
          method: 'POST',
          keepalive: true,
          headers: { 'Content-Type': 'application/json' },
          body: json,
        }).catch(() => { });
      }
      return Promise.resolve();
    }
    return recordProgress(payload);
  }

  // ---------- Card Renderers ----------
  function renderMediaCard(item, kindOverride = '', opts = {}) {
    const kind = kindOverride || item.mediaType || (item.miruroId || item.episodes !== undefined || item.episodeCount !== undefined ? 'anime' : 'manga');
    const isAnime = kind === 'anime';
    const isContinue = Boolean(opts.isContinue || opts.removableList === 'continue');
    const badgeClass = isAnime ? 'badge-anime' : (kind === 'manhwa' ? 'badge-manhwa' : '');
    const label = kind.toUpperCase();
    const score = item.averageScore ? `★ ${(item.averageScore / 10).toFixed(1)}` : (item.seasonYear ? `${item.seasonYear}` : '');
    const subLeft = isAnime
      ? (item.episodeCount ? `${item.episodeCount} eps` : (item.format || 'TV'))
      : (item.lastChapter ? `Ch. ${item.lastChapter}` : (item.status || 'Series'));

    const epNum = item.episode || (isAnime ? (item.progressValue || '') : '');
    const chNum = item.chapter || (!isAnime ? (item.progressValue || '') : '');
    const playbackTime = Number(item.playbackTime || 0);
    const duration = Number(item.duration || 0);
    const pageIndex = Number(item.pageIndex || 0);
    const pageCount = Number(item.pageCount || 0);
    const scrollRatio = Number(item.scrollRatio || 0);
    const scrollY = Number(item.scrollY || 0);

    let progressPct = 0;
    if (isContinue) {
      if (isAnime && playbackTime > 2 && duration > 10) {
        progressPct = Math.min(100, Math.max(4, Math.round((playbackTime / duration) * 100)));
      } else if (!isAnime) {
        if (scrollRatio > 0.02) {
          progressPct = Math.min(100, Math.max(4, Math.round(scrollRatio * 100)));
        } else if (pageCount > 1 && pageIndex > 0) {
          progressPct = Math.min(100, Math.max(4, Math.round(((pageIndex + 1) / pageCount) * 100)));
        }
      }
    }

    let badgeLabel = item.progressLabel || '';
    if (isContinue && !badgeLabel) {
      if (isAnime && epNum) {
        badgeLabel = `EP ${epNum}${playbackTime > 2 ? ` · ${formatClock(playbackTime)}` : ''}`;
      } else if (!isAnime && chNum) {
        badgeLabel = `Ch.${chNum}${item.group ? ` · ${item.group}` : ''}`;
      }
    }

    const payload = encodeURIComponent(JSON.stringify({
      kind,
      miruroId: item.miruroId || '',
      anilistId: item.anilistId || 0,
      mangadexId: item.mangadexId || '',
      title: item.title || '',
      searchIndex: item.searchIndex || 1,
      coverUrl: item.coverUrl || '',
      episode: epNum,
      playbackTime,
      duration,
      mode: item.mode || '',
      quality: item.quality || '',
      streamServer: item.streamServer || '',
      source: item.source || '',
      chapterId: item.chapterId || '',
      chapter: chNum,
      scanId: item.scanId || '',
      group: item.group || '',
      lockGroup: item.lockGroup !== false,
      pageIndex,
      pageCount,
      scrollY,
      scrollRatio,
      readerMode: item.readerMode || '',
      progressLabel: badgeLabel,
      progressValue: item.progressValue || '',
      isContinue,
    }));

    if (isContinue) {
      let thumbImg = item.bannerUrl || '';
      let matchedCatalog = null;
      if (isAnime && state.homeData) {
        const animePools = [
          ...(state.homeData.trendingAnime || []),
          ...(state.homeData.topAnime || []),
          ...(state.homeData.popularAnime || []),
          ...(state.homeData.recentlyUpdatedAnime || []),
        ];
        matchedCatalog = animePools.find((a) =>
          (item.anilistId && String(a.anilistId) === String(item.anilistId))
          || (item.title && a.title && String(a.title).toLowerCase() === String(item.title).toLowerCase())
        );
      } else if (!isAnime) {
        const comicPool = [...(state.homeData?.topManhwa || []), ...(state.homeData?.topManga || [])];
        matchedCatalog = comicPool.find((m) =>
          (item.mangadexId && m.mangadexId === item.mangadexId)
          || (item.title && m.title && String(m.title).toLowerCase() === String(item.title).toLowerCase())
        );
      }
      if (!thumbImg && matchedCatalog?.bannerUrl) thumbImg = matchedCatalog.bannerUrl;
      if (!thumbImg) thumbImg = item.coverUrl || matchedCatalog?.coverUrl || '';

      let leftPill = '';
      let rightPill = '';
      let rightIsPlain = false;
      let barPct = progressPct;

      if (isAnime) {
        const totalEps = Number(item.episodeCount || matchedCatalog?.episodeCount || 0);
        leftPill = epNum ? (totalEps > 0 ? `EP ${epNum}/${totalEps}` : `EP ${epNum}`) : 'EP 1';
        const padClock = (secs) => {
          const s = Math.max(0, Math.floor(Number(secs) || 0));
          const h = Math.floor(s / 3600);
          const m = Math.floor((s % 3600) / 60);
          const r = s % 60;
          return h > 0
            ? `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`
            : `${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`;
        };
        const curStr = playbackTime > 0 ? padClock(playbackTime) : '';
        const durStr = duration > 0 ? padClock(duration) : '';
        if (curStr || durStr) {
          rightPill = `<strong>${esc(curStr || '00:00')}</strong>${durStr ? `/${esc(durStr)}` : ''}`;
        }
      } else {
        const curChVal = Number.parseFloat(String(chNum || '0')) || 0;
        const rawTotCh = Number(item.chapterCount || 0)
          || Number.parseFloat(String(item.lastChapter || '0'))
          || Number(matchedCatalog?.chapterCount || 0)
          || Number.parseFloat(String(matchedCatalog?.lastChapter || '0'))
          || 0;
        const totalCh = rawTotCh > 0 ? Math.max(Math.round(rawTotCh), Math.ceil(curChVal)) : 0;
        const chDisp = chNum ? String(chNum) : '1';
        leftPill = totalCh > 0 ? `CH ${chDisp}/${totalCh}` : `CH ${chDisp}`;
        if (curChVal > 0 && totalCh > 0) {
          barPct = Math.min(100, Math.max(3, Math.round((curChVal / totalCh) * 100)));
          rightPill = `<strong>${barPct}%</strong>`;
        } else if (scrollRatio > 0.02) {
          barPct = Math.min(100, Math.max(3, Math.round(scrollRatio * 100)));
          rightPill = `<strong>${barPct}%</strong>`;
        } else if (pageCount > 1 && pageIndex > 0) {
          barPct = Math.min(100, Math.max(3, Math.round(((pageIndex + 1) / pageCount) * 100)));
          rightPill = `<strong>Pg ${pageIndex + 1}</strong>/${pageCount}`;
        } else {
          rightPill = esc(label);
          rightIsPlain = true;
        }
      }

      const resolvedMalId = Number(item.malId || matchedCatalog?.malId || 0);
      const cwFbKind = isAnime ? 'anime' : 'manga';
      const initialCwSrc = phiCoverSrc(thumbImg, cwFbKind, resolvedMalId, item.anilistId || '', item.title || '');
      const cwOnError = phiImgErrAttr(cwFbKind, resolvedMalId, item.anilistId || '', item.title || '');
      const wrapCls = isAnime ? 'cw-anime-wrap' : 'cw-anime-wrap cw-comic-wrap';
      const cwCard = `
        <button class="cw-anime-card ${isAnime ? '' : 'cw-comic-card'}" type="button" data-open-media="${payload}">
          <div class="cw-anime-thumb">
            <img src="${esc(initialCwSrc)}" alt="${esc(item.title)}" loading="lazy" decoding="async" onerror="${cwOnError}">
            <span class="cw-play-overlay" aria-hidden="true">
              <span class="cw-play-circle">${isAnime ? PHI_PLAY_SVG : PHI_BOOK_SVG}</span>
            </span>
            <span class="cw-ep-pill">${esc(leftPill)}</span>
            ${rightPill ? `<span class="cw-time-pill ${rightIsPlain ? 'is-plain' : ''}">${rightPill}</span>` : ''}
          </div>
          <div class="cw-progress-track"><span class="cw-progress-fill" style="width:${barPct}%"></span></div>
          <div class="cw-anime-title" title="${esc(item.title)}">${esc(item.title)}</div>
        </button>
      `;
      if (opts.removableList && item.key) {
        return `
          <div class="media-card-wrap ${wrapCls}">
            ${cwCard}
            <button class="card-remove-btn cw-remove-btn" type="button"
              data-lib-remove="${esc(item.key)}"
              data-lib-list="${esc(opts.removableList)}"
              data-lib-title="${esc(item.title || 'item')}"
              title="Remove from Library"
              aria-label="Remove ${esc(item.title || 'item')} from Library">${PHI_CLOSE_SVG}</button>
          </div>
        `;
      }
      return cwCard;
    }

    const cardFbKind = isAnime ? 'anime' : 'manga';
    const cardInitialSrc = phiCoverSrc(item.coverUrl, cardFbKind, item.malId || '', item.anilistId || '', item.title || '');
    const cardOnError = phiImgErrAttr(cardFbKind, item.malId || '', item.anilistId || '', item.title || '');
    const cardHtml = `
      <button class="media-card" type="button" data-open-media="${payload}">
        <div class="media-thumb">
          <img src="${esc(cardInitialSrc)}" alt="${esc(item.title)}" loading="lazy" decoding="async" onerror="${cardOnError}">
          <span class="badge-tl ${badgeClass}">${esc(label)}</span>
          ${score ? `<span class="badge-tr">${esc(score)}</span>` : ''}
          ${badgeLabel ? `<span class="badge-bl">${esc(badgeLabel)}</span>` : ''}
          <div class="media-info">
            <div class="media-title">${esc(item.title)}</div>
            <div class="media-sub">
              <span>${esc(subLeft)}</span>
              <span>${esc(item.status || '')}</span>
            </div>
          </div>
        </div>
        ${progressPct > 0 ? `<div class="card-progress"><div class="card-progress-fill" style="width:${progressPct}%"></div></div>` : ''}
      </button>
    `;

    if (opts.removableList && item.key) {
      return `
        <div class="media-card-wrap">
          ${cardHtml}
          <button class="card-remove-btn" type="button"
            data-lib-remove="${esc(item.key)}"
            data-lib-list="${esc(opts.removableList)}"
            data-lib-title="${esc(item.title || 'item')}"
            title="Remove from Library"
            aria-label="Remove ${esc(item.title || 'item')} from Library">✕</button>
        </div>
      `;
    }
    return cardHtml;
  }

  function bindMediaCardClicks(container) {
    container.querySelectorAll('[data-open-media]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const meta = JSON.parse(decodeURIComponent(btn.dataset.openMedia));
        if (meta.kind === 'anime') {
          safeRun(() => openAnimeWatch({ ...meta, resume: Boolean(meta.isContinue) }));
        } else if (meta.kind === 'novel') {
          safeRun(() => openNovelDetail({
            id: meta.mangadexId || meta.novelId || (meta.anilistId ? `al:${meta.anilistId}` : ''),
            anilistId: meta.anilistId || 0,
            source: meta.source || '',
            title: meta.title || '',
            coverUrl: meta.coverUrl || '',
            resumeChapterId: meta.isContinue ? (meta.chapterId || '') : '',
            resumeScrollRatio: meta.isContinue ? Number(meta.scrollRatio || 0) : 0,
          }));
        } else if (meta.isContinue && (meta.chapterId || meta.chapter || meta.progressValue)) {
          safeRun(() => resumeMangaProgress(meta));
        } else {
          safeRun(() => openMangaDetail(meta.mangadexId, meta));
        }
      });
    });
  }

  // ---------- Home / Discover ----------
  async function renderHome(forceRefresh = false) {
    state.route = 'home';
    setNavActive('home');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();

    if (!state.homeData || forceRefresh) {
      root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading trending anime, manhwa &amp; manga...</p></div>`;
      try {
        state.homeData = await api(forceRefresh ? '/api/home?refresh=1' : '/api/home');
        state.library = state.homeData.library || state.library;
      } catch (err) {
        state.homeData = { trendingAnime: [], topManhwa: [], topManga: [], schedule: [], offline: true };
      }
    }

    if (state.homeData?.offline || isDeviceOffline()) {
      renderOfflineActivity(state.route || 'home', {
        title: isDeviceOffline() ? "You're Offline" : 'Connection Lost',
        detail: isDeviceOffline() ? '' : 'No connection to the server was reached.',
        onRetry: () => renderHome(true),
      });
      return;
    }

    const anime = state.homeData.trendingAnime || [];
    const manhwa = state.homeData.topManhwa || [];
    const manga = state.homeData.topManga || [];
    const schedule = state.homeData.schedule || [];
    const continueItems = state.library.continueItems || [];
    const isOffline = Boolean(state.homeData.offline);

    // Build sliding 10-title spotlight interleaving Anime, Manhwa & Manga
    const normSpotTitle = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9]+/g, '');
    const seenSpot = new Set();
    const recAnime = state.recs?.anime?.items || [];
    const recComics = state.recs?.comics?.items || [];
    const recManhwa = recComics.filter((m) => (m.mediaType || '').toLowerCase() === 'manhwa');
    const recManga = recComics.filter((m) => (m.mediaType || '').toLowerCase() === 'manga');
    const toSlide = (item, kind) => ({ ...item, __spotKind: kind });
    const animePool = [...recAnime.slice(0, 2), ...anime].map((x) => toSlide(x, 'anime'));
    const manhwaPool = [...recManhwa.slice(0, 2), ...manhwa].map((x) => toSlide(x, 'manhwa'));
    const mangaPool = [...recManga.slice(0, 2), ...manga].map((x) => toSlide(x, 'manga'));
    const spotlightSlides = [];
    const pools = [animePool, manhwaPool, mangaPool];
    const cursors = [0, 0, 0];
    while (spotlightSlides.length < 10) {
      let added = false;
      for (let p = 0; p < pools.length && spotlightSlides.length < 10; p++) {
        while (cursors[p] < pools[p].length) {
          const cand = pools[p][cursors[p]++];
          const key = normSpotTitle(cand?.title);
          if (!cand?.title || !key || seenSpot.has(key)) continue;
          seenSpot.add(key);
          spotlightSlides.push(cand);
          added = true;
          break;
        }
      }
      if (!added) break;
    }

    const hasAnyCatalog = Boolean(spotlightSlides.length || anime.length || manhwa.length || manga.length);

    root.innerHTML = `
      ${isOffline ? `
      <div class="offline-banner">
        <div>
          <strong>Connection restricted or unavailable on this network</strong>
          <span>${hasAnyCatalog ? 'Your library, downloaded content, and cached catalog remain accessible.' : 'Your library and downloaded content remain accessible. Check connectivity or open FortiGuard diagnostics.'}</span>
        </div>
        <div class="btn-row">
          <button class="btn btn-sm btn-primary" id="retryHomeBtn" type="button">↻ Retry</button>
          <button class="btn btn-sm" id="offlineGoDlBtn" type="button">Offline</button>
          <button class="btn btn-sm" id="offlineOpenFgBtn" type="button">FortiGuard</button>
        </div>
      </div>` : ''}
      ${!hasAnyCatalog ? `
      <div class="empty-state" style="margin-bottom:20px">
        <h3 style="margin-top:0">Ready when you are</h3>
        <p>No internet connection was reached yet. Tap <strong>Retry</strong> once data/Wi-Fi is active, or open your downloaded episodes and saved library.</p>
        <div class="btn-row" style="justify-content:center;margin-top:12px">
          <button class="btn btn-primary" id="emptyRetryHomeBtn" type="button">↻ Retry Connection</button>
          <button class="btn" type="button" data-nav="downloaded">Offline Downloads</button>
        </div>
      </div>` : ''}
      ${spotlightSlides.length ? `
      <div class="phi-spotlight-wrap" id="spotlightCarousel">
        <div class="phi-spotlight-track" id="spotlightTrack">
          ${spotlightSlides.map((s, idx) => {
      const isAnimeSlide = s.__spotKind === 'anime';
      const typeBadge = s.__spotKind.toUpperCase();
      const metaParts = [typeBadge];
      if (isAnimeSlide) {
        if (s.format) metaParts.push(s.format);
        if (s.seasonYear) metaParts.push(String(s.seasonYear));
        if (s.episodeCount) metaParts.push(`${s.episodeCount} Episodes`);
      } else {
        if (s.seasonYear) metaParts.push(String(s.seasonYear));
        const chCnt = s.chapterCount || (s.lastChapter && s.lastChapter !== '0' ? s.lastChapter : '');
        if (chCnt) metaParts.push(`Ch. ${chCnt}`);
      }
      if (s.averageScore) metaParts.push(`★ ${(s.averageScore / 10).toFixed(1)}`);
      const bgImg = s.bannerUrl || s.coverUrl || '';
      const rawSpotTitle = String(s.title || '').trim();
      const spotWords = rawSpotTitle.split(/\s+/);
      const cleanJoin = (arr) => arr.join(' ').replace(/[\s~:\-,;(\[]+$/, '').trim();
      const shortSpotTitle = rawSpotTitle.length > 34 && spotWords.length > 4
        ? `${cleanJoin(spotWords.slice(0, 4))}...`
        : (rawSpotTitle.length > 38 ? `${rawSpotTitle.slice(0, 35).replace(/[\s~:\-,;(\[]+$/, '').trim()}...` : rawSpotTitle);
      const sNorm = normSpotTitle(rawSpotTitle);
      const contMatch = continueItems.find((c) => {
        if (isAnimeSlide && (c.mediaType || '').toLowerCase() === 'anime') {
          return (s.anilistId && String(c.anilistId) === String(s.anilistId)) || (sNorm && normSpotTitle(c.title) === sNorm);
        }
        if (!isAnimeSlide && (c.mediaType || '').toLowerCase() !== 'anime') {
          return (s.mangadexId && c.mangadexId === s.mangadexId) || (sNorm && normSpotTitle(c.title) === sNorm);
        }
        return false;
      });
      const primaryLabel = isAnimeSlide
        ? (contMatch ? 'Continue Watching' : 'Watch Episode 1')
        : (contMatch ? 'Continue Reading' : 'Read Chapter 1');
      const spotKind = isAnimeSlide ? 'anime' : 'manga';
      const spotBgSrc = phiCoverSrc(bgImg, spotKind, s.malId || '', s.anilistId || '', s.title || '');
      const spotPosterSrc = phiCoverSrc(s.coverUrl, spotKind, s.malId || '', s.anilistId || '', s.title || '');
      const spotErr = phiImgErrAttr(spotKind, s.malId || '', s.anilistId || '', s.title || '');
      return `
              <section class="hero" data-spot-idx="${idx}">
                <img class="hero-backdrop" src="${esc(spotBgSrc)}" alt="" ${idx > 0 ? 'loading="lazy" decoding="async"' : 'decoding="async"'} onerror="${spotErr}">
                <div class="hero-scrim"></div>
                <div class="hero-content">
                  <h1 title="${esc(rawSpotTitle)}">${esc(shortSpotTitle)}</h1>
                  <div class="hero-meta">${metaParts.map((m, mi) => `<span>${mi > 0 ? '• ' : ''}${esc(m)}</span>`).join(' ')}</div>
                  ${s.description ? `<p class="hero-desc">${esc(s.description)}</p>` : ''}
                  <div class="btn-row">
                    <button class="btn btn-primary" type="button" data-spot-primary="${idx}">${isAnimeSlide ? PHI_PLAY_SVG : PHI_BOOK_SVG}<span>${primaryLabel}</span></button>
                  </div>
                </div>
                <div class="hero-poster"><img src="${esc(spotPosterSrc)}" alt="${esc(s.title)}" ${idx > 0 ? 'loading="lazy" decoding="async"' : 'decoding="async"'} onerror="${spotErr}"></div>
              </section>
            `;
    }).join('')}
        </div>
        ${spotlightSlides.length > 1 ? `
          <button class="phi-spot-arrow prev" id="spotPrevBtn" type="button" aria-label="Previous spotlight">${PHI_CHEV_L_SVG}</button>
          <button class="phi-spot-arrow next" id="spotNextBtn" type="button" aria-label="Next spotlight">${PHI_CHEV_R_SVG}</button>
          <div class="phi-spot-dots" id="spotDots" role="tablist" aria-label="Spotlight slides">
            ${spotlightSlides.map((_, idx) => `<button class="phi-spot-dot ${idx === 0 ? 'active' : ''}" type="button" data-spot-dot="${idx}" aria-label="Slide ${idx + 1}" aria-selected="${idx === 0 ? 'true' : 'false'}"></button>`).join('')}
          </div>
        ` : ''}
      </div>` : ''}

      ${continueItems.length ? `
      <section class="section-block">
        <div class="section-header">
          <h2>Continue Watching &amp; Reading</h2>
          <button class="btn btn-sm" type="button" data-nav="library">Manage Library</button>
        </div>
        <div class="rail rail-continue">
          ${continueItems.map((c) => renderMediaCard(c, c.mediaType, { isContinue: true, removableList: 'continue' })).join('')}
        </div>
      </section>` : ''}

      <section class="section-block">
        <div class="section-header">
          <h2>Trending Anime <span class="eyebrow">HD Streaming</span></h2>
          <button class="btn btn-sm" type="button" data-nav="anime">Browse Anime →</button>
        </div>
        <div class="rail">${anime.map((a) => renderMediaCard(a, 'anime')).join('')}</div>
      </section>

      <div id="recHomeAnimeMount"></div>

      <section class="section-block">
        <div class="section-header">
          <h2>Top Manhwa <span class="eyebrow" style="color:var(--emerald)">Long-Strip Webtoon</span></h2>
          <button class="btn btn-sm" type="button" data-nav="manhwa">Browse Manhwa →</button>
        </div>
        <div class="rail">${manhwa.map((m) => renderMediaCard(m, 'manhwa')).join('')}</div>
      </section>

      <div id="recHomeComicsMount"></div>

      <section class="section-block">
        <div class="section-header">
          <h2>Top Manga <span class="eyebrow">Japanese Comics</span></h2>
          <button class="btn btn-sm" type="button" data-nav="manga">Browse Manga →</button>
        </div>
        <div class="rail">${manga.map((m) => renderMediaCard(m, 'manga')).join('')}</div>
      </section>

      ${schedule.length ? `
      <section class="section-block">
        <div class="section-header">
          <h2>Upcoming Episode Countdowns <span class="eyebrow">Release Radar</span></h2>
          <button class="btn btn-sm" type="button" data-nav="schedule">Full Schedule →</button>
        </div>
        <div class="schedule-grid">
          ${schedule.slice(0, 6).map(renderScheduleCard).join('')}
        </div>
      </section>` : ''}
    `;

    bindMediaCardClicks(root);
    bindScheduleCardClicks(root);
    root.querySelectorAll('[data-nav]').forEach((b) => {
      b.addEventListener('click', () => navigate(b.dataset.nav));
    });
    // Bind sliding 10-title spotlight carousel
    stopSpotlightTimer();
    const spotTrack = document.getElementById('spotlightTrack');
    const spotWrap = document.getElementById('spotlightCarousel');
    if (spotTrack && spotlightSlides.length) {
      let curSpot = 0;
      let spotPaused = false;
      let spotRaf = 0;
      const dots = Array.from(spotWrap.querySelectorAll('[data-spot-dot]'));
      const setDot = (idx) => {
        curSpot = idx;
        dots.forEach((d, i) => {
          const act = i === idx;
          d.classList.toggle('active', act);
          d.setAttribute('aria-selected', act ? 'true' : 'false');
        });
      };
      const goToSpot = (idx) => {
        const next = ((idx % spotlightSlides.length) + spotlightSlides.length) % spotlightSlides.length;
        const w = spotTrack.clientWidth || 1;
        spotTrack.scrollTo({ left: next * w, behavior: 'smooth' });
        setDot(next);
      };
      spotTrack.addEventListener('scroll', () => {
        if (spotRaf) return;
        spotRaf = requestAnimationFrame(() => {
          spotRaf = 0;
          const w = spotTrack.clientWidth || 1;
          const idx = Math.max(0, Math.min(spotlightSlides.length - 1, Math.round(spotTrack.scrollLeft / w)));
          if (idx !== curSpot) setDot(idx);
        });
      }, { passive: true });
      spotWrap.querySelectorAll('[data-spot-dot]').forEach((d) => {
        d.addEventListener('click', () => goToSpot(Number(d.dataset.spotDot || 0)));
      });
      document.getElementById('spotPrevBtn')?.addEventListener('click', () => goToSpot(curSpot - 1));
      document.getElementById('spotNextBtn')?.addEventListener('click', () => goToSpot(curSpot + 1));
      spotWrap.querySelectorAll('section.hero[data-spot-idx]').forEach((slideEl) => {
        let downX = 0;
        let downY = 0;
        slideEl.addEventListener('pointerdown', (e) => {
          downX = e.clientX;
          downY = e.clientY;
        });
        slideEl.addEventListener('click', (e) => {
          if (e.target.closest('button') || e.target.closest('a') || e.target.closest('[data-spot-dot]')) return;
          if (Math.hypot(e.clientX - downX, e.clientY - downY) > 12) return;
          const s = spotlightSlides[Number(slideEl.dataset.spotIdx)];
          if (!s) return;
          const isAnimeSlide = s.__spotKind === 'anime';
          if (isAnimeSlide) {
            safeRun(() => openAnimeWatch({
              kind: 'anime',
              anilistId: s.anilistId,
              miruroId: s.miruroId || '',
              title: s.title,
              coverUrl: s.coverUrl,
              episode: '1',
              resume: false,
              scrollToDescription: true,
            }));
          } else if (s.mangadexId) {
            safeRun(() => openMangaDetail(s.mangadexId, { kind: s.__spotKind, title: s.title }));
          } else {
            safeRun(() => runOmniSearch(s.title, s.__spotKind));
          }
        });
      });
      spotWrap.querySelectorAll('[data-spot-primary]').forEach((b) => {
        b.addEventListener('click', (e) => {
          e.stopPropagation();
          const s = spotlightSlides[Number(b.dataset.spotPrimary)];
          if (!s) return;
          const isAnimeSlide = s.__spotKind === 'anime';
          const sNorm = normSpotTitle(s.title);
          const contMatch = continueItems.find((c) => {
            if (isAnimeSlide && (c.mediaType || '').toLowerCase() === 'anime') {
              return (s.anilistId && String(c.anilistId) === String(s.anilistId)) || (sNorm && normSpotTitle(c.title) === sNorm);
            }
            if (!isAnimeSlide && (c.mediaType || '').toLowerCase() !== 'anime') {
              return (s.mangadexId && c.mangadexId === s.mangadexId) || (sNorm && normSpotTitle(c.title) === sNorm);
            }
            return false;
          });
          if (isAnimeSlide) {
            safeRun(() => openAnimeWatch({
              kind: 'anime',
              anilistId: contMatch?.anilistId || s.anilistId,
              miruroId: contMatch?.miruroId || '',
              title: s.title,
              coverUrl: s.coverUrl,
              episode: contMatch?.episode || '1',
              resume: Boolean(contMatch),
            }));
          } else if (contMatch && (contMatch.chapterId || contMatch.chapter || contMatch.progressValue)) {
            safeRun(() => resumeMangaProgress(contMatch));
          } else if (s.mangadexId) {
            safeRun(() => openMangaDetail(s.mangadexId, { kind: s.__spotKind, title: s.title }));
          } else {
            safeRun(() => runOmniSearch(s.title, s.__spotKind));
          }
        });
      });
      spotWrap.addEventListener('pointerenter', () => { spotPaused = true; });
      spotWrap.addEventListener('pointerleave', () => { spotPaused = false; });
      spotWrap.addEventListener('touchstart', () => { spotPaused = true; }, { passive: true });
      spotWrap.addEventListener('touchend', () => { setTimeout(() => { spotPaused = false; }, 4000); }, { passive: true });
      if (spotlightSlides.length > 1) {
        state.spotlightTimer = setInterval(() => {
          if (state.route !== 'home' || document.hidden || spotPaused || !document.getElementById('spotlightTrack')) return;
          goToSpot(curSpot + 1);
        }, 6500);
      }
    }
    document.getElementById('retryHomeBtn')?.addEventListener('click', () => safeRun(() => renderHome(true)));
    document.getElementById('emptyRetryHomeBtn')?.addEventListener('click', () => safeRun(() => renderHome(true)));
    document.getElementById('offlineGoDlBtn')?.addEventListener('click', () => navigate('downloaded'));
    document.getElementById('offlineOpenFgBtn')?.addEventListener('click', () => openFortiGuardModal());

    if (state.homeData?.stale && !forceRefresh && !state.homeRefreshing) {
      state.homeRefreshing = true;
      setTimeout(async () => {
        try {
          const fresh = await api('/api/home?refresh=1');
          if (fresh && !fresh.offline) {
            state.homeData = fresh;
            if (fresh.library) state.library = fresh.library;
            if (state.route === 'home') renderHome(false);
          }
        } catch (_) {
        } finally {
          state.homeRefreshing = false;
        }
      }, 900);
    }

    // Quietly prewarm current week schedule cache so Schedule tab opens instantly
    const mon = getMondayStart(new Date());
    const wStart = Math.floor(mon.getTime() / 1000) - 3600;
    const wEnd = Math.floor(mon.getTime() / 1000) + 7 * 86400 + 3600;
    const wKey = `${wStart}|${wEnd}`;
    if (!state.schedule.weekCache.has(wKey)) {
      setTimeout(() => {
        if (state.schedule.weekCache.has(wKey)) return;
        api(`/api/schedule/week?start=${wStart}&end=${wEnd}`)
          .then((res) => { if (res?.items) state.schedule.weekCache.set(wKey, res.items); })
          .catch(() => { });
      }, 1500);
    }

    // Load personalized recommendation shelves asynchronously (non-blocking)
    mountRecommendationPane('recHomeAnimeMount', 'anime', { title: 'Recommended Anime for you' });
    mountRecommendationPane('recHomeComicsMount', 'comics', { title: 'Recommended Comics for you' });
  }

  // ---------- Filter Metadata, Multi-Select & Recommendations ----------
  async function ensureFilterMetadata() {
    if (state.filterMeta) return state.filterMeta;
    try {
      state.filterMeta = await api('/api/manga/filters');
    } catch (_) {
      state.filterMeta = {
        comicGenres: ['Action', 'Adventure', 'Comedy', 'Drama', 'Fantasy', 'Historical', 'Horror', 'Isekai', 'Mystery', 'Psychological', 'Romance', 'Sci-Fi', 'Slice of Life', 'Sports', 'Thriller'],
        comicThemes: ['Demons', 'Harem', 'Magic', 'Martial Arts', 'Reincarnation', 'Reverse Harem', 'School Life', 'Supernatural', 'Survival', 'Time Travel', 'Vampires', 'Video Games', 'Villainess'],
        animeGenres: ['Action', 'Adventure', 'Comedy', 'Drama', 'Ecchi', 'Fantasy', 'Horror', 'Mahou Shoujo', 'Mecha', 'Music', 'Mystery', 'Psychological', 'Romance', 'Sci-Fi', 'Slice of Life', 'Sports', 'Supernatural', 'Thriller'],
        animeThemes: ['Academy', 'Demons', 'Harem', 'Historical', 'Isekai', 'Magic', 'Martial Arts', 'Military', 'Reincarnation', 'Reverse Harem', 'School Life', 'Super Power', 'Survival', 'Time Travel', 'Vampires', 'Video Games'],
        demographics: ['shounen', 'seinen', 'shoujo', 'josei'],
      };
    }
    return state.filterMeta;
  }

  function invalidateRecs(kind = 'all') {
    if (!state.recs) state.recs = { anime: null, comics: null };
    if (kind === 'all' || kind === 'anime') state.recs.anime = null;
    if (kind === 'all' || kind === 'comics') state.recs.comics = null;
  }

  function formatRecAgo(ms) {
    const t = Number(ms) || 0;
    if (t <= 0) return '';
    const diff = Math.max(0, Date.now() - t);
    const days = Math.floor(diff / 86400000);
    if (days >= 365) return `${Math.floor(days / 365)}y ago`;
    if (days >= 30) return `${Math.floor(days / 30)}mo ago`;
    if (days >= 1) return `${days}d ago`;
    const hrs = Math.floor(diff / 3600000);
    if (hrs >= 1) return `${hrs}h ago`;
    return 'today';
  }

  function buildMultiSelectHtml(id, placeholder, groups, selectedArr = []) {
    const selSet = new Set(selectedArr);
    const label = selectedArr.length === 0
      ? placeholder
      : (selectedArr.length === 1 ? selectedArr[0] : `${selectedArr.length} selected`);
    const body = groups.map((g) => `
      ${g.label ? `<div class="phi-ms-group-lbl">${esc(g.label)}</div>` : ''}
      ${(g.options || []).map((opt) => {
      const val = typeof opt === 'string' ? opt : opt.value;
      const txt = typeof opt === 'string' ? opt : opt.label;
      return `<label class="phi-ms-opt" data-ms-text="${esc(String(txt).toLowerCase())}">
          <input type="checkbox" value="${esc(val)}" ${selSet.has(val) ? 'checked' : ''}>
          <span>${esc(txt)}</span>
        </label>`;
    }).join('')}
    `).join('');
    return `
      <div class="phi-ms" id="${esc(id)}">
        <button class="phi-ms-trigger" type="button" aria-expanded="false">
          <span>${esc(label)}</span>
          ${PHI_CHEV_SVG}
        </button>
        <div class="phi-ms-panel">
          <input class="phi-ms-search" type="search" placeholder="Filter options...">
          <div class="phi-ms-list">${body}</div>
        </div>
      </div>
    `;
  }

  function bindMultiSelect(id, placeholder, onChange) {
    const wrap = document.getElementById(id);
    if (!wrap) return;
    const trig = wrap.querySelector('.phi-ms-trigger');
    const lblSpan = trig?.querySelector('span');
    const search = wrap.querySelector('.phi-ms-search');
    const opts = Array.from(wrap.querySelectorAll('.phi-ms-opt'));

    const getVals = () => Array.from(wrap.querySelectorAll('input[type="checkbox"]:checked')).map((el) => el.value);
    const syncLabel = (vals) => {
      if (!lblSpan) return;
      lblSpan.textContent = vals.length === 0 ? placeholder : (vals.length === 1 ? vals[0] : `${vals.length} selected`);
    };

    trig?.addEventListener('click', (e) => {
      e.stopPropagation();
      const willOpen = !wrap.classList.contains('open');
      document.querySelectorAll('.phi-ms.open').forEach((other) => {
        if (other !== wrap) other.classList.remove('open');
      });
      wrap.classList.toggle('open', willOpen);
      trig.setAttribute('aria-expanded', willOpen ? 'true' : 'false');
      if (willOpen && search) {
        search.value = '';
        opts.forEach((o) => { o.style.display = ''; });
        setTimeout(() => search.focus(), 40);
      }
    });
    wrap.addEventListener('click', (e) => e.stopPropagation());
    search?.addEventListener('input', () => {
      const q = search.value.trim().toLowerCase();
      opts.forEach((o) => {
        const hay = o.dataset.msText || '';
        o.style.display = !q || hay.includes(q) ? '' : 'none';
      });
    });
    wrap.querySelectorAll('input[type="checkbox"]').forEach((chk) => {
      chk.addEventListener('change', () => {
        const vals = getVals();
        syncLabel(vals);
        if (typeof onChange === 'function') onChange(vals);
      });
    });
  }

  document.addEventListener('click', () => {
    document.querySelectorAll('.phi-ms.open').forEach((el) => el.classList.remove('open'));
    document.querySelectorAll('.phi-rec-menu.open').forEach((el) => el.classList.remove('open'));
  });

  async function mountRecommendationPane(mountId, kind = 'comics', opts = {}) {
    const host = document.getElementById(mountId);
    if (!host) return;
    const isAnime = kind === 'anime';
    const heading = opts.title || (isAnime ? 'Recommended Anime for you' : 'Recommended for you');
    const cached = state.recs?.[kind];

    const renderData = (payload) => {
      if (!document.getElementById(mountId)) return;
      const items = payload?.items || [];
      if (!items.length) {
        host.innerHTML = '';
        return;
      }
      const sub = payload.coldStart
        ? 'Starter picks — read or watch titles to personalize'
        : `Personalized from your ${isAnime ? 'watch' : 'reading'} history`;
      const exclChecked = payload.excludeRead !== false;
      host.innerHTML = `
        <section class="phi-rec-section">
          <div class="phi-rec-head">
            <div class="phi-rec-title-wrap">
              <h3>${esc(heading)}</h3>
              <small>${esc(sub)}</small>
            </div>
            <div class="phi-rec-ctrl">
              <button class="phi-rec-icon-btn" type="button" data-rec-scroll="-1" aria-label="Scroll left">${PHI_CHEV_L_SVG}</button>
              <button class="phi-rec-icon-btn" type="button" data-rec-scroll="1" aria-label="Scroll right">${PHI_CHEV_R_SVG}</button>
              <button class="phi-rec-icon-btn" type="button" data-rec-menu-btn aria-label="Recommendation options">${PHI_MORE_SVG}</button>
              <div class="phi-rec-menu" role="menu">
                <button type="button" data-rec-act="refresh">${PHI_SYNC_SVG}<span>Refresh recommendations</span></button>
                <button type="button" data-rec-act="toggle_exclude">${exclChecked ? '✓ ' : ''}Hide already ${isAnime ? 'watched' : 'read'}</button>
                <button type="button" data-rec-act="reset">${PHI_RESET_SVG}<span>Reset dismissed titles</span></button>
                <button type="button" data-rec-act="filters">${PHI_FILTER_SVG}<span>Open advanced filters</span></button>
              </div>
            </div>
          </div>
          <div class="phi-rec-rail">
            ${items.map((it, idx) => {
        const scoreTxt = it.averageScore ? `★ ${(it.averageScore / 10).toFixed(1)}` : '';
        const meta = isAnime
          ? [it.episodeCount ? `Ep ${it.episodeCount}` : (it.format || 'TV'), scoreTxt].filter(Boolean).join(' · ')
          : [it.chapterCount ? `Ch.${it.chapterCount}` : '', formatRecAgo(it.updatedAt)].filter(Boolean).join(' · ');
        return `
                <article class="phi-rec-card" data-rec-open="${idx}">
                  <div class="phi-rec-poster">
                    <img src="${esc(phiCoverSrc(it.coverUrl, isAnime ? 'anime' : 'manga', it.malId || '', it.anilistId || '', it.title || ''))}" alt="${esc(it.title)}" loading="lazy" decoding="async" onerror="${phiImgErrAttr(isAnime ? 'anime' : 'manga', it.malId || '', it.anilistId || '', it.title || '')}">
                    <button class="phi-rec-dismiss" type="button" data-rec-dismiss="${idx}" title="Not interested" aria-label="Dismiss ${esc(it.title)}">${PHI_CLOSE_SVG}</button>
                  </div>
                  ${meta ? `<div class="phi-rec-meta">${esc(meta)}</div>` : ''}
                  <div class="phi-rec-card-title">${esc(it.title)}</div>
                </article>
              `;
      }).join('')}
          </div>
        </section>
      `;

      const rail = host.querySelector('.phi-rec-rail');
      host.querySelectorAll('[data-rec-scroll]').forEach((b) => {
        b.addEventListener('click', () => {
          const dir = Number(b.dataset.recScroll || 1);
          rail?.scrollBy({ left: dir * 320, behavior: 'smooth' });
        });
      });
      const menuBtn = host.querySelector('[data-rec-menu-btn]');
      const menuEl = host.querySelector('.phi-rec-menu');
      menuBtn?.addEventListener('click', (e) => {
        e.stopPropagation();
        document.querySelectorAll('.phi-rec-menu.open').forEach((m) => { if (m !== menuEl) m.classList.remove('open'); });
        menuEl?.classList.toggle('open');
      });
      menuEl?.addEventListener('click', (e) => e.stopPropagation());
      host.querySelectorAll('[data-rec-act]').forEach((b) => {
        b.addEventListener('click', async () => {
          menuEl?.classList.remove('open');
          const act = b.dataset.recAct;
          if (act === 'filters') {
            if (isAnime) { state.animeFilters.open = true; safeRun(() => renderAnimeCatalog(state.animeFilters.sort, 1)); }
            else { state.comicFilters.open = true; safeRun(() => renderMangaCatalog(state.comicFilters.type || 'manhwa', state.comicFilters.sort, 1, state.comicFilters.q, state.mangaSource)); }
            return;
          }
          if (act === 'refresh') {
            invalidateRecs(kind);
            const fresh = await api(`/api/recommendations?kind=${kind}&limit=15&refresh=1`).catch(() => null);
            if (fresh) { state.recs[kind] = fresh; renderData(fresh); }
            return;
          }
          await api('/api/recommendations/feedback', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ kind, action: act }),
          }).catch(() => { });
          invalidateRecs(kind);
          const fresh = await api(`/api/recommendations?kind=${kind}&limit=15&refresh=1`).catch(() => null);
          if (fresh) { state.recs[kind] = fresh; renderData(fresh); }
        });
      });
      host.querySelectorAll('[data-rec-dismiss]').forEach((btn) => {
        btn.addEventListener('click', async (e) => {
          e.stopPropagation();
          const it = items[Number(btn.dataset.recDismiss)];
          if (!it) return;
          btn.closest('.phi-rec-card')?.remove();
          await api('/api/recommendations/feedback', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              kind,
              action: 'dismiss',
              key: it.mangadexId || (it.anilistId ? `al:${it.anilistId}` : ''),
              title: it.title || '',
              anilistId: Number(it.anilistId || 0),
            }),
          }).catch(() => { });
          invalidateRecs(kind);
        });
      });
      host.querySelectorAll('[data-rec-open]').forEach((card) => {
        card.addEventListener('click', () => {
          const it = items[Number(card.dataset.recOpen)];
          if (!it) return;
          if (isAnime) {
            safeRun(() => openAnimeWatch({ kind: 'anime', anilistId: Number(it.anilistId || 0), title: it.title, coverUrl: it.coverUrl || '' }));
          } else if (it.mangadexId) {
            safeRun(() => openMangaDetail(it.mangadexId, { kind: it.mediaType || 'manhwa', title: it.title }));
          } else {
            safeRun(() => runOmniSearch(it.title, 'manhwa'));
          }
        });
      });
    };

    if (cached && cached.items?.length) {
      renderData(cached);
      return;
    }

    host.innerHTML = `<section class="phi-rec-section"><div class="phi-rec-head"><div class="phi-rec-title-wrap"><h3>${esc(heading)}</h3></div></div><div class="phi-rec-rail"><div class="phi-rec-skel"></div><div class="phi-rec-skel"></div><div class="phi-rec-skel"></div></div></section>`;
    try {
      const data = await api(`/api/recommendations?kind=${kind}&limit=15`);
      state.recs[kind] = data;
      renderData(data);
    } catch (_) {
      host.innerHTML = '';
    }
  }

  function pickPreferredSubtitleIndex(subs = []) {
    if (!Array.isArray(subs) || !subs.length) return -1;
    const rank = (s) => {
      const lang = String(s?.language || '').trim().toLowerCase();
      const label = String(s?.label || '').trim().toLowerCase();
      const eng = lang === 'en' || lang.startsWith('en-') || lang.startsWith('en_') || lang === 'eng' || lang === 'english' || label.includes('english') || label === 'en';
      const signs = /sign|song|forced|sfx/.test(label);
      if (eng && !signs) return 0;
      if (eng) return 1;
      if (s?.isDefault) return 2;
      return 3;
    };
    let bestIdx = 0;
    let bestRank = rank(subs[0]);
    for (let i = 1; i < subs.length; i++) {
      const r = rank(subs[i]);
      if (r < bestRank) {
        bestRank = r;
        bestIdx = i;
      }
    }
    return bestIdx;
  }

  // ---------- Catalog / Browse ----------
  async function renderAnimeCatalog(sort = state.animeFilters.sort || 'TRENDING_DESC', page = 1) {
    state.route = 'anime';
    setNavActive('anime');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    const af = state.animeFilters;
    af.sort = sort || 'TRENDING_DESC';
    const meta = await ensureFilterMetadata();
    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading anime catalog...</p></div>`;

    const qs = new URLSearchParams();
    qs.set('page', String(page));
    qs.set('limit', '24');
    qs.set('sort', af.sort);
    if (af.q) qs.set('q', af.q);
    if (af.genres.length) qs.set('genre', af.genres.join(','));
    if (af.excludeGenres.length) qs.set('excludeGenre', af.excludeGenres.join(','));
    if (af.excludeLists.length) qs.set('excludeList', af.excludeLists.join(','));
    if (af.season) qs.set('season', af.season);
    if (af.year) qs.set('year', af.year);
    if (af.type) qs.set('type', af.type);
    if (af.status) qs.set('status', af.status);
    if (af.language) qs.set('language', af.language);
    if (af.rating) qs.set('rating', af.rating);
    if (af.source) qs.set('source', af.source);
    if (af.epRange) qs.set('epRange', af.epRange);

    const hasNarrowFilter = Boolean(af.q || af.genres.length || af.excludeGenres.length || af.excludeLists.length || af.season || af.year || af.type || af.status || af.language || af.rating || af.source || af.epRange);
    const data = await api(`/api/anime/browse?${qs.toString()}`);
    const items = data.items || [];
    const activeCount = [af.q, af.genres.length, af.excludeGenres.length, af.excludeLists.length, af.season, af.year, af.type, af.status, af.language, af.rating, af.source, af.epRange].filter(Boolean).length;
    const exclSelected = [...af.excludeLists.map((x) => `list:${x}`), ...af.excludeGenres.map((x) => `genre:${x}`)];
    const curYr = new Date().getFullYear() + 1;
    const years = Array.from({ length: 45 }, (_, i) => curYr - i);

    root.innerHTML = `
      <div class="filter-bar">
        <div>
          <h2 style="margin:0;font-family:var(--font-display)">Stream &amp; Download Anime</h2>
        </div>
        <div class="chip-group">
          ${[
        ['TRENDING_DESC', 'Trending'],
        ['POPULARITY_DESC', 'Most Popular'],
        ['SCORE_DESC', 'Top Rated'],
      ].map(([k, lbl]) => `<button class="chip ${af.sort === k ? 'active' : ''}" data-sort="${k}" type="button">${lbl}</button>`).join('')}
        </div>
      </div>

      <section class="phi-adv-shell">
        <div class="phi-adv-top-row">
          <input class="phi-adv-search-input" id="animeAdvSearch" type="search" value="${esc(af.q)}" placeholder="Search anime titles...">
          <button class="phi-adv-toggle-btn ${af.open ? 'active' : ''}" id="animeAdvToggle" type="button">
            ${PHI_FILTER_SVG}<span>Browse &amp; Filter</span>
            ${activeCount ? `<span class="phi-adv-count-badge">${activeCount}</span>` : ''}
          </button>
        </div>
        ${af.open ? `
        <div class="phi-adv-grid">
          <div class="phi-adv-field">
            <label>Genre / Theme</label>
            ${buildMultiSelectHtml('animeGenreMs', 'Any genre/theme', [
        { label: 'Genres', options: meta.animeGenres || [] },
        { label: 'Themes', options: [...(meta.animeThemes || []), 'Mixed Gender Harem'] },
      ], af.genres)}
          </div>
          <div class="phi-adv-field">
            <label>Season</label>
            <select id="afSeason">
              <option value="">All</option>
              ${['WINTER', 'SPRING', 'SUMMER', 'FALL'].map((s) => `<option value="${s}" ${af.season === s ? 'selected' : ''}>${s[0] + s.slice(1).toLowerCase()}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Year</label>
            <select id="afYear">
              <option value="">All</option>
              ${years.map((y) => `<option value="${y}" ${String(af.year) === String(y) ? 'selected' : ''}>${y}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Type</label>
            <select id="afType">
              <option value="">All</option>
              ${[['TV', 'TV'], ['TV_SHORT', 'TV Short'], ['MOVIE', 'Movie'], ['OVA', 'OVA'], ['ONA', 'ONA'], ['SPECIAL', 'Special']].map(([v, l]) => `<option value="${v}" ${af.type === v ? 'selected' : ''}>${l}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Status</label>
            <select id="afStatus">
              <option value="">All</option>
              ${[['RELEASING', 'Airing'], ['FINISHED', 'Finished'], ['NOT_YET_RELEASED', 'Upcoming'], ['HIATUS', 'Hiatus'], ['CANCELLED', 'Cancelled']].map(([v, l]) => `<option value="${v}" ${af.status === v ? 'selected' : ''}>${l}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Language</label>
            <select id="afLang">
              <option value="">All</option>
              <option value="sub" ${af.language === 'sub' ? 'selected' : ''}>Sub</option>
              <option value="dub" ${af.language === 'dub' ? 'selected' : ''}>Dub</option>
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Rating</label>
            <select id="afRating">
              <option value="">Any</option>
              ${['9.0+', '8.0+', '7.0+', '6.0+'].map((r) => `<option value="${r}" ${af.rating === r ? 'selected' : ''}>${r}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Source</label>
            <select id="afSource">
              <option value="">Any</option>
              ${[['ORIGINAL', 'Original'], ['MANGA', 'Manga'], ['LIGHT_NOVEL', 'Light Novel'], ['WEB_NOVEL', 'Web Novel'], ['VISUAL_NOVEL', 'Visual Novel'], ['VIDEO_GAME', 'Video Game']].map(([v, l]) => `<option value="${v}" ${af.source === v ? 'selected' : ''}>${l}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Episodes</label>
            <select id="afEpRange">
              <option value="">Any</option>
              ${[['1', '1 ep'], ['1-12', '1–12 eps'], ['13-26', '13–26 eps'], ['27-50', '27–50 eps'], ['51+', '51+ eps']].map(([v, l]) => `<option value="${v}" ${af.epRange === v ? 'selected' : ''}>${l}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Sort</label>
            <select id="afSort">
              ${[['TRENDING_DESC', 'Trending'], ['POPULARITY_DESC', 'Popularity'], ['SCORE_DESC', 'Highest Rated'], ['START_DATE_DESC', 'Newest'], ['UPDATED_AT_DESC', 'Recently Updated'], ['FAVOURITES_DESC', 'Most Favorited'], ['TITLE_ROMAJI', 'Title A–Z']].map(([v, l]) => `<option value="${v}" ${af.sort === v ? 'selected' : ''}>${l}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Exclude</label>
            ${buildMultiSelectHtml('animeExcludeMs', 'Exclude...', [
        {
          label: 'My Library Lists', options: [
            { value: 'list:completed', label: 'Completed' },
            { value: 'list:watching', label: 'Watching' },
            { value: 'list:planning', label: 'Plan to Watch' },
            { value: 'list:on_hold', label: 'On Hold' },
            { value: 'list:dropped', label: 'Dropped' },
            { value: 'list:bookmarked', label: 'Bookmarked' },
          ]
        },
        { label: 'Exclude Genres / Themes', options: [...(meta.animeGenres || []), ...(meta.animeThemes || [])].map((g) => ({ value: `genre:${g}`, label: g })) },
      ], exclSelected)}
          </div>
        </div>
        <div class="phi-adv-actions">
          <button class="btn btn-sm btn-primary" id="afApplyBtn" type="button">${PHI_FILTER_SVG}<span>Filter</span></button>
          <button class="btn btn-sm" id="afLuckyBtn" type="button">${PHI_SPARK_SVG}<span>I'm Feeling Lucky</span></button>
          <button class="btn btn-sm" id="afResetBtn" type="button">${PHI_RESET_SVG}<span>Reset</span></button>
          ${data.languageNote ? `<p class="phi-filter-note">${esc(data.languageNote)}</p>` : ''}
        </div>` : ''}
      </section>

      ${!hasNarrowFilter ? `<div id="recAnimeTabMount"></div>` : ''}

      <div class="grid-catalog">${items.map((a) => renderMediaCard(a, 'anime')).join('')}</div>
      <div class="btn-row" style="justify-content:center;margin-top:24px;">
        ${page > 1 ? `<button class="btn" id="prevPageBtn" type="button">← Previous</button>` : ''}
        ${data.hasNextPage !== false ? `<button class="btn" id="nextPageBtn" type="button">Next Page →</button>` : ''}
      </div>
    `;
    bindMediaCardClicks(root);
    root.querySelectorAll('[data-sort]').forEach((b) => b.addEventListener('click', () => safeRun(() => renderAnimeCatalog(b.dataset.sort, 1))));
    document.getElementById('prevPageBtn')?.addEventListener('click', () => safeRun(() => renderAnimeCatalog(af.sort, page - 1)));
    document.getElementById('nextPageBtn')?.addEventListener('click', () => safeRun(() => renderAnimeCatalog(af.sort, page + 1)));
    document.getElementById('animeAdvToggle')?.addEventListener('click', () => {
      af.open = !af.open;
      safeRun(() => renderAnimeCatalog(af.sort, page));
    });
    const applyAnime = () => {
      af.q = (document.getElementById('animeAdvSearch')?.value || '').trim();
      if (af.open) {
        af.season = document.getElementById('afSeason')?.value || '';
        af.year = document.getElementById('afYear')?.value || '';
        af.type = document.getElementById('afType')?.value || '';
        af.status = document.getElementById('afStatus')?.value || '';
        af.language = document.getElementById('afLang')?.value || '';
        af.rating = document.getElementById('afRating')?.value || '';
        af.source = document.getElementById('afSource')?.value || '';
        af.epRange = document.getElementById('afEpRange')?.value || '';
        af.sort = document.getElementById('afSort')?.value || 'TRENDING_DESC';
      }
      safeRun(() => renderAnimeCatalog(af.sort, 1));
    };
    document.getElementById('animeAdvSearch')?.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') { e.preventDefault(); applyAnime(); }
    });
    document.getElementById('afApplyBtn')?.addEventListener('click', applyAnime);
    document.getElementById('afResetBtn')?.addEventListener('click', () => {
      state.animeFilters = { open: true, q: '', genres: [], excludeGenres: [], excludeLists: [], season: '', year: '', type: '', status: '', language: '', rating: '', source: '', epRange: '', sort: 'TRENDING_DESC' };
      safeRun(() => renderAnimeCatalog('TRENDING_DESC', 1));
    });
    document.getElementById('afLuckyBtn')?.addEventListener('click', async () => {
      try {
        const res = await api(`/api/anime/lucky?${qs.toString()}`);
        if (res?.item?.anilistId) openAnimeWatch({ kind: 'anime', anilistId: res.item.anilistId, title: res.item.title, coverUrl: res.item.coverUrl });
        else toast('No matching anime found for lucky pick');
      } catch (err) { toast(err.message); }
    });
    bindMultiSelect('animeGenreMs', 'Any genre/theme', (vals) => { af.genres = vals; });
    bindMultiSelect('animeExcludeMs', 'Exclude...', (vals) => {
      af.excludeLists = vals.filter((v) => v.startsWith('list:')).map((v) => v.slice(5));
      af.excludeGenres = vals.filter((v) => v.startsWith('genre:')).map((v) => v.slice(6));
    });
    if (!hasNarrowFilter) mountRecommendationPane('recAnimeTabMount', 'anime', { title: 'Recommended Anime for you' });
  }

  async function renderMangaCatalog(type = 'manhwa', sort = 'followedCount', page = 1, query = '', source = state.mangaSource) {
    state.route = type === 'manga' ? 'manga' : 'manhwa';
    state.mangaSource = source || 'weebcentral';
    setNavActive(state.route);
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    const cf = state.comicFilters;
    cf.type = type || cf.type || 'manhwa';
    cf.sort = sort || cf.sort || 'followedCount';
    if (query !== undefined && query !== null) cf.q = query;
    const meta = await ensureFilterMetadata();
    const sourceLabels = {
      atsu: 'Server 1',
      weebcentral: 'Server 2',
      mangapill: 'Server 3',
      mangadex: 'Server 4',
      mgeko: 'Server 5',
    };
    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading ${esc(type)} catalog from ${esc(sourceLabels[state.mangaSource] || state.mangaSource)}...</p></div>`;

    const qs = new URLSearchParams();
    qs.set('source', state.mangaSource);
    const effType = cf.types.length ? cf.types.join(',') : cf.type;
    qs.set('type', effType);
    qs.set('sort', cf.sort);
    qs.set('page', String(page));
    qs.set('limit', '24');
    if (cf.q) qs.set('q', cf.q);
    if (cf.contentRating) qs.set('contentRating', cf.contentRating);
    if (cf.genres.length) qs.set('genres', cf.genres.join(','));
    if (cf.excludeGenres.length) qs.set('excludeGenres', cf.excludeGenres.join(','));
    if (cf.demographic) qs.set('demographic', cf.demographic);
    if (cf.status) qs.set('status', cf.status);
    if (cf.chaptersMin) qs.set('chaptersMin', cf.chaptersMin);
    if (cf.chaptersMax) qs.set('chaptersMax', cf.chaptersMax);
    if (cf.yearFrom) qs.set('yearFrom', cf.yearFrom);
    if (cf.yearTo) qs.set('yearTo', cf.yearTo);
    if (cf.author) qs.set('author', cf.author);
    if (cf.artist) qs.set('artist', cf.artist);

    const data = await api(`/api/manga/browse?${qs.toString()}`);
    const items = data.items || [];
    const labelMap = { manhwa: 'Manhwa', manga: 'Manga', manhua: 'Manhua', all: 'All Comics' };
    const activeCount = [cf.q, cf.types.length, cf.genres.length, cf.excludeGenres.length, cf.demographic, cf.status, cf.chaptersMin, cf.chaptersMax, cf.yearFrom, cf.yearTo, cf.author, cf.artist, cf.contentRating !== 'safe_suggestive'].filter(Boolean).length;
    const routedNote = data.routedForFilter
      ? `Showing authentic ${esc(data.routedForFilter)}-filtered results via ${esc(sourceLabels[data.effectiveSource] || data.effectiveSource)}.`
      : '';
    const hasNarrowFilter = Boolean(cf.q || cf.genres.length || cf.excludeGenres.length || cf.demographic || cf.status || cf.chaptersMin || cf.chaptersMax || cf.yearFrom || cf.yearTo || cf.author || cf.artist);

    root.innerHTML = `
      <div class="phi-catalog-toolbar">
        <div class="chip-group">
          ${['manhwa', 'manga', 'manhua'].map((t) => `<button class="chip ${cf.type === t && !cf.types.length ? 'active' : ''}" data-mtype="${t}" type="button">${labelMap[t]}</button>`).join('')}
        </div>
        <div class="chip-group">
          ${[
        ['weebcentral', 'Server 1 (Clean)'],
        ['mgeko', 'Server 2'],
        ['mangapill', 'Server 3'],
        ['mangadex', 'Server 4'],
        ['atsu', 'Server 5 (Atsu)'],
      ].map(([src, lbl]) => `<button class="chip ${state.mangaSource === src ? 'active' : ''}" data-msource="${src}" type="button">${lbl}</button>`).join('')}
        </div>
      </div>

      <section class="phi-adv-shell">
        <div class="phi-adv-top-row">
          <input class="phi-adv-search-input" id="comicAdvSearch" type="search" value="${esc(cf.q)}" placeholder="Search ${esc(labelMap[cf.type] || 'comics')}...">
          <button class="phi-adv-toggle-btn ${cf.open ? 'active' : ''}" id="comicAdvToggle" type="button">
            ${PHI_FILTER_SVG}<span>ADVANCED FILTERS</span>
            ${activeCount ? `<span class="phi-adv-count-badge">${activeCount}</span>` : ''}
          </button>
        </div>
        ${cf.open ? `
        <div class="phi-adv-grid">
          <div class="phi-adv-field">
            <label>Sort By</label>
            <select id="cfSort">
              ${[['followedCount', 'Most Popular'], ['latestUploadedChapter', 'Latest Updates'], ['trending', 'Trending'], ['rating', 'Highest Rated'], ['newest', 'Newest'], ['chapters', 'Most Chapters']].map(([v, l]) => `<option value="${v}" ${cf.sort === v ? 'selected' : ''}>${l}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Content Rating</label>
            <select id="cfContent">
              <option value="safe_suggestive" ${cf.contentRating === 'safe_suggestive' ? 'selected' : ''}>Safe + 1 (Suggestive)</option>
              <option value="safe" ${cf.contentRating === 'safe' ? 'selected' : ''}>Safe Only</option>
              <option value="suggestive" ${cf.contentRating === 'suggestive' ? 'selected' : ''}>Suggestive</option>
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Types</label>
            ${buildMultiSelectHtml('comicTypesMs', 'Default tab type', [
        {
          label: 'Format', options: [
            { value: 'manhwa', label: 'Manhwa (Korean)' },
            { value: 'manga', label: 'Manga (Japanese)' },
            { value: 'manhua', label: 'Manhua (Chinese)' },
          ]
        },
      ], cf.types)}
          </div>
          <div class="phi-adv-field">
            <label>Genres / Themes</label>
            ${buildMultiSelectHtml('comicGenreMs', 'Any genre/theme', [
        { label: 'Genres', options: meta.comicGenres || [] },
        { label: 'Themes', options: meta.comicThemes || [] },
      ], cf.genres)}
          </div>
          <div class="phi-adv-field">
            <label>Exclude Genres</label>
            ${buildMultiSelectHtml('comicExclMs', 'Exclude...', [
        { label: 'Genres & Themes', options: [...(meta.comicGenres || []), ...(meta.comicThemes || [])] },
      ], cf.excludeGenres)}
          </div>
          <div class="phi-adv-field">
            <label>Demographic</label>
            <select id="cfDemo">
              <option value="">Any</option>
              ${['shounen', 'seinen', 'shoujo', 'josei'].map((d) => `<option value="${d}" ${cf.demographic === d ? 'selected' : ''}>${d[0].toUpperCase() + d.slice(1)}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Release Status</label>
            <select id="cfStatus">
              <option value="">Any</option>
              ${[['ongoing', 'Ongoing'], ['completed', 'Completed'], ['hiatus', 'Hiatus'], ['cancelled', 'Cancelled']].map(([v, l]) => `<option value="${v}" ${cf.status === v ? 'selected' : ''}>${l}</option>`).join('')}
            </select>
          </div>
          <div class="phi-adv-field">
            <label>Chapters (Min–Max)</label>
            <div class="phi-adv-pair">
              <input id="cfChMin" type="number" min="0" placeholder="Min" value="${esc(cf.chaptersMin)}">
              <input id="cfChMax" type="number" min="0" placeholder="Max" value="${esc(cf.chaptersMax)}">
            </div>
          </div>
          <div class="phi-adv-field">
            <label>Release Year (From–To)</label>
            <div class="phi-adv-pair">
              <input id="cfYrFrom" type="number" min="1950" max="2030" placeholder="From" value="${esc(cf.yearFrom)}">
              <input id="cfYrTo" type="number" min="1950" max="2030" placeholder="To" value="${esc(cf.yearTo)}">
            </div>
          </div>
          <div class="phi-adv-field">
            <label>Author</label>
            <input id="cfAuthor" type="text" placeholder="e.g. Fujimoto" value="${esc(cf.author)}">
          </div>
          <div class="phi-adv-field">
            <label>Artist</label>
            <input id="cfArtist" type="text" placeholder="Artist name" value="${esc(cf.artist)}">
          </div>
        </div>
        <div class="phi-adv-actions">
          <button class="btn btn-sm btn-primary" id="cfApplyBtn" type="button">${PHI_FILTER_SVG}<span>Apply Filters</span></button>
          <button class="btn btn-sm" id="cfLuckyBtn" type="button">${PHI_SPARK_SVG}<span>I'm Feeling Lucky</span></button>
          <button class="btn btn-sm" id="cfResetBtn" type="button">${PHI_RESET_SVG}<span>Reset Filters</span></button>
          ${routedNote ? `<p class="phi-filter-note">${routedNote}</p>` : ''}
        </div>` : (routedNote ? `<p class="phi-filter-note">${routedNote}</p>` : '')}
      </section>

      ${!hasNarrowFilter ? `<div id="recComicTabMount"></div>` : ''}

      ${items.length
        ? `<div class="grid-catalog">${items.map((m) => renderMediaCard(m, m.mediaType || cf.type)).join('')}</div>`
        : `<div class="empty-state">No ${esc(cf.type)} titles matched on ${esc(sourceLabels[state.mangaSource])}. Try adjusting filters or switching source above.</div>`}
      <div class="btn-row" style="justify-content:center;margin-top:24px;">
        ${page > 1 ? `<button class="btn" id="mPrevBtn" type="button">← Previous</button>` : ''}
        ${data.hasNextPage !== false ? `<button class="btn" id="mNextBtn" type="button">Next Page →</button>` : ''}
      </div>
    `;
    bindMediaCardClicks(root);
    root.querySelectorAll('[data-mtype]').forEach((b) => b.addEventListener('click', () => {
      cf.types = [];
      safeRun(() => renderMangaCatalog(b.dataset.mtype, cf.sort, 1, cf.q, state.mangaSource));
    }));
    root.querySelectorAll('[data-msource]').forEach((b) => b.addEventListener('click', () => safeRun(() => renderMangaCatalog(cf.type, cf.sort, 1, cf.q, b.dataset.msource))));
    document.getElementById('mPrevBtn')?.addEventListener('click', () => safeRun(() => renderMangaCatalog(cf.type, cf.sort, page - 1, cf.q, state.mangaSource)));
    document.getElementById('mNextBtn')?.addEventListener('click', () => safeRun(() => renderMangaCatalog(cf.type, cf.sort, page + 1, cf.q, state.mangaSource)));
    document.getElementById('comicAdvToggle')?.addEventListener('click', () => {
      cf.open = !cf.open;
      safeRun(() => renderMangaCatalog(cf.type, cf.sort, page, cf.q, state.mangaSource));
    });
    const applyComic = () => {
      cf.q = (document.getElementById('comicAdvSearch')?.value || '').trim();
      if (cf.open) {
        cf.sort = document.getElementById('cfSort')?.value || 'followedCount';
        cf.contentRating = document.getElementById('cfContent')?.value || 'safe_suggestive';
        cf.demographic = document.getElementById('cfDemo')?.value || '';
        cf.status = document.getElementById('cfStatus')?.value || '';
        cf.chaptersMin = (document.getElementById('cfChMin')?.value || '').trim();
        cf.chaptersMax = (document.getElementById('cfChMax')?.value || '').trim();
        cf.yearFrom = (document.getElementById('cfYrFrom')?.value || '').trim();
        cf.yearTo = (document.getElementById('cfYrTo')?.value || '').trim();
        cf.author = (document.getElementById('cfAuthor')?.value || '').trim();
        cf.artist = (document.getElementById('cfArtist')?.value || '').trim();
      }
      safeRun(() => renderMangaCatalog(cf.type, cf.sort, 1, cf.q, state.mangaSource));
    };
    document.getElementById('comicAdvSearch')?.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') { e.preventDefault(); applyComic(); }
    });
    document.getElementById('cfApplyBtn')?.addEventListener('click', applyComic);
    document.getElementById('cfResetBtn')?.addEventListener('click', () => {
      state.comicFilters = { open: true, q: '', type: cf.type, types: [], sort: 'followedCount', contentRating: 'safe_suggestive', genres: [], excludeGenres: [], demographic: '', status: '', chaptersMin: '', chaptersMax: '', yearFrom: '', yearTo: '', author: '', artist: '' };
      safeRun(() => renderMangaCatalog(cf.type, 'followedCount', 1, '', state.mangaSource));
    });
    document.getElementById('cfLuckyBtn')?.addEventListener('click', async () => {
      try {
        const res = await api(`/api/manga/lucky?${qs.toString()}`);
        if (res?.item?.mangadexId) openMangaDetail(res.item.mangadexId, { kind: res.item.mediaType || cf.type, title: res.item.title });
        else toast('No matching comic found for lucky pick');
      } catch (err) { toast(err.message); }
    });
    bindMultiSelect('comicTypesMs', 'Default tab type', (vals) => { cf.types = vals; });
    bindMultiSelect('comicGenreMs', 'Any genre/theme', (vals) => { cf.genres = vals; });
    bindMultiSelect('comicExclMs', 'Exclude...', (vals) => { cf.excludeGenres = vals; });
    if (!hasNarrowFilter) mountRecommendationPane('recComicTabMount', 'comics', { title: 'Recommended for you' });
  }

  // ---------- Unified Search ----------
  async function runOmniSearch(query, scope = 'all', sourceOverride = state.mangaSource) {
    const q = (query || '').trim();
    if (scope === 'novel') {
      state.novelQuery = q;
      if (state.novelSource === 'local') state.novelSource = 'anilist';
      navigate('novels');
      return;
    }
    if (!q) {
      toast('Enter a title to search');
      omniInput.focus();
      return;
    }
    const mySeq = ++state.routeSeq;
    state.mangaSource = sourceOverride || 'weebcentral';
    omniInput.value = q;
    searchScope.value = scope;
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    setNavActive(scope === 'anime' || scope === 'manga' || scope === 'manhwa' ? scope : '');
    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Searching "${esc(q)}"...</p></div>`;

    const wantAnime = scope === 'all' || scope === 'anime';
    const wantComics = scope !== 'anime';
    const comicType = scope === 'all' ? 'all' : scope;

    const [animeRes, comicRes] = await Promise.all([
      wantAnime ? api(`/api/anime/search?q=${encodeURIComponent(q)}`).catch(() => ({ items: [] })) : Promise.resolve({ items: [] }),
      wantComics ? api(`/api/manga/browse?source=${encodeURIComponent(state.mangaSource)}&type=${encodeURIComponent(comicType)}&q=${encodeURIComponent(q)}&limit=24`).catch(() => ({ items: [] })) : Promise.resolve({ items: [] }),
    ]);
    if (mySeq !== state.routeSeq) return;

    const comicItems = comicRes.items || [];
    const manhwaItems = comicItems.filter((i) => (i.mediaType || '').toLowerCase() === 'manhwa');
    const mangaItems = comicItems.filter((i) => (i.mediaType || '').toLowerCase() === 'manga');
    const manhuaItems = comicItems.filter((i) => (i.mediaType || '').toLowerCase() === 'manhua');

    root.innerHTML = `
      <div class="filter-bar">
        <div>
          <span class="eyebrow">Unified Search</span>
          <h2 style="margin:4px 0 0;font-family:var(--font-display)">Results for "${esc(q)}"</h2>
        </div>
        <div class="btn-row">
          <button class="btn btn-sm" id="omniJumpAnimeFilters" type="button">${PHI_FILTER_SVG}<span>Anime Filters</span></button>
          <button class="btn btn-sm" id="omniJumpComicFilters" type="button">${PHI_FILTER_SVG}<span>Comic Filters</span></button>
        </div>
        ${wantComics ? `
        <div class="chip-group">
          ${[
          ['weebcentral', 'Server 1 (Clean)'],
          ['mgeko', 'Server 2'],
          ['mangapill', 'Server 3'],
          ['mangadex', 'Server 4'],
          ['atsu', 'Server 5 (Atsu)'],
        ].map(([src, lbl]) => `<button class="chip ${state.mangaSource === src ? 'active' : ''}" data-search-src="${src}" type="button">${lbl}</button>`).join('')}
        </div>` : ''}
      </div>

      ${wantAnime ? `
      <section class="section-block">
        <div class="section-header">
          <h2>Anime (${(animeRes.items || []).length})</h2>
        </div>
        ${(animeRes.items || []).length
          ? `<div class="grid-catalog">${animeRes.items.map((a) => renderMediaCard(a, 'anime')).join('')}</div>`
          : `<div class="empty-state">No matching anime found.</div>`}
      </section>` : ''}

      ${wantComics ? (
        scope === 'all' ? `
          <section class="section-block">
            <div class="section-header"><h2>Manhwa (${manhwaItems.length})</h2></div>
            ${manhwaItems.length
            ? `<div class="grid-catalog">${manhwaItems.map((m) => renderMediaCard(m, 'manhwa')).join('')}</div>`
            : `<div class="empty-state">No manhwa results on ${esc(state.mangaSource)}.</div>`}
          </section>
          <section class="section-block">
            <div class="section-header"><h2>Manga (${mangaItems.length})</h2></div>
            ${mangaItems.length
            ? `<div class="grid-catalog">${mangaItems.map((m) => renderMediaCard(m, 'manga')).join('')}</div>`
            : `<div class="empty-state">No manga results on ${esc(state.mangaSource)}.</div>`}
          </section>
          ${manhuaItems.length ? `
          <section class="section-block">
            <div class="section-header"><h2>Manhua (${manhuaItems.length})</h2></div>
            <div class="grid-catalog">${manhuaItems.map((m) => renderMediaCard(m, 'manhua')).join('')}</div>
          </section>` : ''}
        ` : `
          <section class="section-block">
            <div class="section-header"><h2>${esc(comicType.toUpperCase())} (${comicItems.length})</h2></div>
            ${comicItems.length
          ? `<div class="grid-catalog">${comicItems.map((m) => renderMediaCard(m, m.mediaType || comicType)).join('')}</div>`
          : `<div class="empty-state">No ${esc(comicType)} results on ${esc(state.mangaSource)}. Try switching source above.</div>`}
          </section>
        `
      ) : ''}
    `;
    bindMediaCardClicks(root);
    root.querySelectorAll('[data-search-src]').forEach((btn) => {
      btn.addEventListener('click', () => safeRun(() => runOmniSearch(q, scope, btn.dataset.searchSrc)));
    });
    document.getElementById('omniJumpAnimeFilters')?.addEventListener('click', () => {
      state.animeFilters.open = true;
      state.animeFilters.q = q;
      safeRun(() => renderAnimeCatalog(state.animeFilters.sort, 1));
    });
    document.getElementById('omniJumpComicFilters')?.addEventListener('click', () => {
      state.comicFilters.open = true;
      state.comicFilters.q = q;
      safeRun(() => renderMangaCatalog(scope === 'manga' ? 'manga' : 'manhwa', state.comicFilters.sort, 1, q, state.mangaSource));
    });
  }

  // ---------- Anime Watch Room ----------
  async function openAnimeWatch(meta) {
    if (state.route === 'watch' || state.route === 'reader') {
      flushActiveProgress(true);
    }
    const myRouteSeq = ++state.routeSeq;
    const myWatchSeq = ++state.watch.loadSeq;
    if (state.route && state.route !== 'watch' && state.route !== 'reader') {
      state.prevRoute = state.route;
    }
    state.route = 'watch';
    setNavActive('anime');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading episodes for "${esc(meta.title)}"...</p></div>`;

    const params = new URLSearchParams();
    if (meta.miruroId) params.set('id', meta.miruroId);
    if (meta.anilistId) params.set('anilistId', String(meta.anilistId));
    if (meta.title) params.set('title', meta.title);

    const wantedEpHint = meta.episode ? String(meta.episode).trim() : '';
    const prefMode = (meta.resume && meta.mode) ? meta.mode : (state.system?.config?.defaultAudio || state.watch.mode || 'sub');
    const prefQuality = (meta.resume && meta.quality) ? meta.quality : (state.system?.config?.defaultQuality || state.watch.quality || 'best');
    params.set('ep', wantedEpHint || '1');
    params.set('mode', prefMode);

    let preloadedStream = null;
    let detail;
    if (meta.miruroId) {
      const preEp = wantedEpHint || '1';
      const qs = new URLSearchParams({
        id: meta.miruroId,
        ep: preEp,
        mode: prefMode,
        quality: prefQuality,
        title: meta.title || '',
        nth: String(meta.searchIndex || 1),
      });
      const [detRes, strRes] = await Promise.allSettled([
        api(`/api/anime/detail?${params.toString()}`),
        api(`/api/anime/stream?${qs.toString()}`),
      ]);
      if (myRouteSeq !== state.routeSeq) return;
      if (detRes.status !== 'fulfilled') throw detRes.reason;
      detail = detRes.value;
      if (strRes.status === 'fulfilled') {
        preloadedStream = { ep: preEp, mode: prefMode, data: strRes.value };
      }
    } else {
      detail = await api(`/api/anime/detail?${params.toString()}`);
      if (myRouteSeq !== state.routeSeq) return;
    }

    const eps = detail.episodes || [];
    let matchedEp = '';
    if (wantedEpHint) {
      if (eps.includes(wantedEpHint)) {
        matchedEp = wantedEpHint;
      } else {
        const wantedNum = Number(wantedEpHint);
        if (!Number.isNaN(wantedNum)) {
          matchedEp = eps.find((e) => Number(e) === wantedNum) || '';
        }
      }
    }
    const targetEp = matchedEp || eps[0] || '1';
    const resumeTime = meta.resume && matchedEp ? Number(meta.playbackTime || 0) : 0;
    const effectiveMode = (!detail.hasDub && prefMode === 'dub') ? 'sub' : prefMode;

    state.watch = {
      ...state.watch,
      detail,
      miruroId: detail.miruroId || meta.miruroId || '',
      anilistId: Number(detail.anilistId || meta.anilistId || 0),
      title: detail.title || meta.title || 'Anime',
      searchIndex: meta.searchIndex || detail.searchIndex || 1,
      episodes: eps,
      currentEp: targetEp,
      epRangeIdx: Math.max(0, Math.floor(Math.max(0, eps.indexOf(targetEp)) / 50)),
      mode: effectiveMode,
      quality: prefQuality,
      preferredServer: (meta.resume && meta.streamServer) ? meta.streamServer : '',
      streamData: null,
      selectedStreamIdx: 0,
      triedServers: new Set(),
      resumeTime,
      duration: Number(meta.duration || 0),
      lastSavedAt: 0,
      lastSavedTime: -1,
    };

    renderWatchSkeleton();
    if (meta.scrollToDescription) {
      requestAnimationFrame(() => {
        setTimeout(() => {
          const det = document.querySelector('.pw-detail-panel');
          if (det) det.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }, 80);
      });
    }
    if (state.watch.miruroId && eps.length) {
      const preData = (preloadedStream && preloadedStream.ep === targetEp) ? preloadedStream.data : null;
      await loadAnimeEpisode(targetEp, { resumeTime, preloadedData: preData });
    } else if (detail.noAnimeAdaptation) {
      setPlayerOverlay(`"${state.watch.title}" is a Manga/Manhwa with no anime adaptation.`);
    } else {
      setPlayerOverlay(`No playable streams found for "${state.watch.title}"${detail.status ? ` (Status: ${detail.status})` : ''}.`);
    }
  }

  function setPwDownloadBtnHtml(iconSvg, label) {
    const btn = document.getElementById('downloadEpBtn');
    if (!btn) return;
    if (btn.classList.contains('pw-action-btn')) {
      btn.innerHTML = `<span class="pw-action-icon">${iconSvg}</span><span class="pw-action-label">${esc(label)}</span>`;
    } else {
      btn.innerHTML = `${iconSvg}<span>${esc(label)}</span>`;
    }
  }

  function formatPwMetaText() {
    const w = state.watch;
    const selStream = w.streamData?.streams?.[w.selectedStreamIdx];
    let modeLabel = w.mode === 'dub' ? 'dubbed' : 'subtitled';
    if (w.mode !== 'dub' && selStream) {
      modeLabel = selStream.isSoftSub ? 'soft sub' : 'hard sub';
    } else if (w.mode !== 'dub' && w.subType === 'soft') {
      modeLabel = 'soft sub';
    } else if (w.mode !== 'dub' && w.subType === 'hard') {
      modeLabel = 'hard sub';
    }
    const qLabel = selStream?.quality
      ? String(selStream.quality).toLowerCase()
      : (w.quality && w.quality !== 'best' ? String(w.quality).toLowerCase() : 'auto HD');
    return `Episode ${w.currentEp}, ${modeLabel}, ${qLabel}`;
  }

  function isAutoStreamQuality(q, s = null) {
    if (s && typeof s.isAuto === 'boolean') return s.isAuto;
    return /^auto\b|^best$/i.test(String(q || '').trim());
  }

  function qualityNumericValue(q) {
    const m = String(q || '').match(/(\d{3,4})\s*p?/i);
    return m ? Number(m[1]) : 0;
  }

  function pickPreferredFixedEntry(entries) {
    if (!entries || !entries.length) return null;
    const fixed = entries.filter((x) => !isAutoStreamQuality(x.s?.quality, x.s));
    const pool = fixed.length ? fixed : entries;
    for (const target of [720, 480, 1080, 360]) {
      const hit = pool.find((x) => qualityNumericValue(x.s?.quality) === target);
      if (hit) return hit;
    }
    return pool[0];
  }

  function getStreamServerKey(s) {
    const prov = String(s?.provider || '').trim().toLowerCase();
    const srv = shortServerName(s?.server || '').trim().toLowerCase();
    const ver = state.watch.mode === 'dub' ? 'dub' : (s?.isSoftSub ? 'soft' : 'hard');
    return `${prov}|${srv}|${ver}`;
  }

  function pickStreamIdxForSubType(streams, subType, preferredServer = '', fallbackUrl = '') {
    if (!streams || !streams.length) return 0;
    const isSubMode = state.watch.mode !== 'dub';
    let pool = streams.map((s, idx) => ({ s, idx }));
    if (isSubMode && subType === 'soft') {
      const softOnly = pool.filter((x) => Boolean(x.s.isSoftSub));
      if (softOnly.length) pool = softOnly;
    } else if (isSubMode && subType === 'hard') {
      const hardOnly = pool.filter((x) => !x.s.isSoftSub);
      if (hardOnly.length) pool = hardOnly;
    }
    // Always avoid auto adaptive streams by default so subtitles and fixed quality load cleanly
    const fixedPool = pool.filter((x) => !isAutoStreamQuality(x.s.quality, x.s));
    const pickPool = fixedPool.length ? fixedPool : pool;
    if (preferredServer) {
      const prefLower = String(preferredServer || '').trim().toLowerCase();
      const onSrv = pickPool.filter((x) => {
        const fullKey = getStreamServerKey(x.s);
        return fullKey === prefLower || shortServerName(x.s.server).toLowerCase() === prefLower;
      });
      if (onSrv.length) {
        return pickPreferredFixedEntry(onSrv).idx;
      }
    }
    if (fallbackUrl) {
      const hit = pickPool.find((x) => x.s.proxyUrl === fallbackUrl);
      if (hit) return hit.idx;
    }
    return pickPreferredFixedEntry(pickPool).idx;
  }

  const GREEK_SERVERS = ['α', 'β', 'γ', 'δ', 'ε', 'ζ', 'η', 'θ', 'ι', 'κ', 'λ', 'μ', 'ν', 'ξ', 'ο', 'π'];

  function getServerSymbolMap(streams) {
    const map = new Map();
    const list = [];
    const byKey = new Map();
    (streams || []).forEach((s, idx) => {
      const key = getStreamServerKey(s);
      if (!key) return;
      if (!byKey.has(key)) {
        const symIdx = list.length;
        const sym = GREEK_SERVERS[symIdx] || `${GREEK_SERVERS[symIdx % GREEK_SERVERS.length]}${Math.floor(symIdx / GREEK_SERVERS.length) + 1}`;
        const info = { key, symbol: sym, hasSoft: false, hasHard: false, fixedQuals: [], autoItems: [], entries: [] };
        map.set(key, sym);
        // Also allow fallback lookup by bare server name when unique
        const bare = shortServerName(s?.server || '');
        if (bare && !map.has(bare)) map.set(bare, sym);
        byKey.set(key, info);
        list.push(info);
      }
      const info = byKey.get(key);
      info.entries.push({ s, idx });
      if (s?.isSoftSub) info.hasSoft = true;
      else info.hasHard = true;
      if (isAutoStreamQuality(s?.quality, s)) {
        info.autoItems.push({ s, idx });
      } else {
        const ql = formatQualityOnly(s?.quality);
        if (ql && !info.fixedQuals.includes(ql)) info.fixedQuals.push(ql);
      }
    });
    list.forEach((info) => {
      info.fixedQuals.sort((a, b) => qualityNumericValue(b) - qualityNumericValue(a));
    });
    return { map, list };
  }

  function serverSubBadgeText(sv) {
    if (state.watch.mode === 'dub') return 'Dub';
    if (sv.hasSoft && sv.hasHard) return 'Soft & Hard Sub';
    if (sv.hasSoft) return 'Soft Sub';
    return 'Hard Sub';
  }

  function formatQualityOnly(q) {
    const raw = String(q || '').trim();
    if (!raw || /^default$/i.test(raw)) return 'Standard';
    if (/^best$/i.test(raw)) return 'Auto';
    return raw.replace(/\s*\(([^)]+)\)\s*/g, ' $1').trim();
  }

  function populateServerAndQualitySelects(streams, selectedIdx) {
    const srvSel = document.getElementById('streamServerSelect');
    const qSel = document.getElementById('streamQualitySelect');
    const autoRow = document.getElementById('pwAutoRow');
    const autoSel = document.getElementById('autoQualitySelect');
    const autoVal = document.getElementById('pwAutoVal');
    const srvCards = document.getElementById('pwServerListWrap');
    const list = streams || [];
    if (!list.length) return;
    const active = list[selectedIdx] || list[0];
    const activeKey = getStreamServerKey(active);
    const activeIsAuto = isAutoStreamQuality(active?.quality, active);
    const { map, list: serverList } = getServerSymbolMap(list);
    const activeInfo = serverList.find((sv) => sv.key === activeKey) || serverList[0];

    if (srvSel) {
      srvSel.disabled = false;
      srvSel.innerHTML = serverList.map((sv) => {
        const qText = sv.fixedQuals.length ? sv.fixedQuals.join(', ') : (sv.autoItems.length ? 'Auto' : '—');
        return `<option value="${esc(sv.key)}" ${sv.key === activeKey ? 'selected' : ''}>${esc(sv.symbol)} · ${esc(serverSubBadgeText(sv))} · ${esc(qText)}</option>`;
      }).join('');
      srvSel.value = activeKey;
    }

    if (srvCards) {
      srvCards.innerHTML = serverList.map((sv) => {
        const isActSrv = sv.key === activeKey;
        const subCls = state.watch.mode === 'dub'
          ? 'is-dub'
          : (sv.hasSoft && sv.hasHard ? 'is-both' : (sv.hasSoft ? 'is-soft' : 'is-hard'));
        const fixedSorted = sv.entries
          .filter((x) => !isAutoStreamQuality(x.s?.quality, x.s))
          .sort((a, b) => qualityNumericValue(b.s?.quality) - qualityNumericValue(a.s?.quality));
        const pillsHtml = fixedSorted.map((x) => {
          const ql = formatQualityOnly(x.s?.quality);
          const tag = (sv.hasSoft && sv.hasHard && state.watch.mode !== 'dub')
            ? ` ${x.s?.isSoftSub ? 'Soft' : 'Hard'}`
            : '';
          return `<button type="button" class="pw-srv-qchip ${x.idx === selectedIdx ? 'active' : ''}" data-pick-stream-idx="${x.idx}">${esc(ql + tag)}</button>`;
        }).join('') || (sv.autoItems.length
          ? `<button type="button" class="pw-srv-qchip ${sv.autoItems[0].idx === selectedIdx ? 'active' : ''}" data-pick-stream-idx="${sv.autoItems[0].idx}">Auto</button>`
          : '');
        return `
          <div class="pw-srv-card ${isActSrv ? 'active' : ''}" data-pick-server="${esc(sv.key)}">
            <div class="pw-srv-head">
              <span class="pw-srv-sym">${esc(sv.symbol)}</span>
              <span class="pw-srv-sub ${subCls}">${esc(serverSubBadgeText(sv))}</span>
            </div>
            <div class="pw-srv-qlist">${pillsHtml}</div>
          </div>`;
      }).join('');
      srvCards.querySelectorAll('[data-pick-server]').forEach((card) => {
        card.addEventListener('click', () => {
          const srvKey = card.getAttribute('data-pick-server');
          const info = serverList.find((sv) => sv.key === srvKey);
          if (!info || !info.entries.length || srvKey === activeKey) return;
          const pick = pickPreferredFixedEntry(info.entries);
          if (!pick) return;
          const chosen = list[pick.idx];
          const subSel = document.getElementById('subtitleSelect');
          if (subSel && state.watch.mode !== 'dub') {
            if (!chosen.isSoftSub) subSel.value = '-1';
            else if (subSel.value === '-1') {
              const prefIdx = pickPreferredSubtitleIndex(state.watch.streamData?.subtitles || []);
              if (prefIdx >= 0) subSel.value = String(prefIdx);
            }
          }
          state.watch.selectedStreamIdx = pick.idx;
          state.watch.preferredServer = srvKey;
          if (state.watch.mode !== 'dub') {
            state.watch.subType = chosen.isSoftSub ? 'soft' : 'hard';
          }
          populateServerAndQualitySelects(list, pick.idx);
          playSelectedStreamIndex(pick.idx);
          syncPwSelectorLabels();
        });
      });
      srvCards.querySelectorAll('[data-pick-stream-idx]').forEach((btn) => {
        btn.addEventListener('click', (ev) => {
          ev.stopPropagation();
          const idx = Number(btn.getAttribute('data-pick-stream-idx'));
          if (Number.isNaN(idx) || !list[idx]) return;
          const chosen = list[idx];
          const subSel = document.getElementById('subtitleSelect');
          if (subSel && state.watch.mode !== 'dub') {
            if (!chosen.isSoftSub) {
              subSel.value = '-1';
            } else if (subSel.value === '-1') {
              const prefIdx = pickPreferredSubtitleIndex(state.watch.streamData?.subtitles || []);
              if (prefIdx >= 0) subSel.value = String(prefIdx);
            }
          }
          state.watch.selectedStreamIdx = idx;
          state.watch.preferredServer = getStreamServerKey(chosen);
          if (state.watch.mode !== 'dub') {
            state.watch.subType = chosen.isSoftSub ? 'soft' : 'hard';
          }
          populateServerAndQualitySelects(list, idx);
          playSelectedStreamIndex(idx);
          syncPwSelectorLabels();
        });
      });
    }

    const onServerFixed = activeInfo.entries
      .filter((x) => !isAutoStreamQuality(x.s?.quality, x.s))
      .sort((a, b) => qualityNumericValue(b.s?.quality) - qualityNumericValue(a.s?.quality));
    const onServerAuto = activeInfo.autoItems;
    const qRow = document.getElementById('pwQualityRow');

    if (qSel) {
      if (onServerFixed.length > 1) {
        qSel.disabled = false;
        if (qRow) qRow.classList.remove('is-disabled');
      } else {
        qSel.disabled = true;
        if (qRow) qRow.classList.add('is-disabled');
      }
      if (onServerFixed.length) {
        qSel.innerHTML = onServerFixed.map((x) => {
          const subTag = (activeInfo.hasSoft && activeInfo.hasHard && state.watch.mode !== 'dub')
            ? ` · ${x.s?.isSoftSub ? 'Soft' : 'Hard'}`
            : '';
          return `<option value="${x.idx}" ${x.idx === selectedIdx ? 'selected' : ''}>${esc(formatQualityOnly(x.s?.quality) + subTag)}</option>`;
        }).join('');
        if (!activeIsAuto) qSel.value = String(selectedIdx);
      } else {
        qSel.innerHTML = '<option value="-1">No fixed qualities</option>';
      }
    }

    if (autoRow && autoSel) {
      if (onServerAuto.length) {
        autoRow.style.display = '';
        autoSel.disabled = false;
        autoSel.innerHTML = `<option value="off" ${!activeIsAuto ? 'selected' : ''}>Off (use selected quality)</option>` +
          onServerAuto.map((x) => `<option value="${x.idx}" ${x.idx === selectedIdx ? 'selected' : ''}>${esc(formatQualityOnly(x.s?.quality))}</option>`).join('');
        autoSel.value = activeIsAuto ? String(selectedIdx) : 'off';
        if (autoVal) autoVal.textContent = activeIsAuto ? formatQualityOnly(active?.quality) : 'Off';
      } else {
        autoRow.style.display = 'none';
        autoSel.disabled = true;
      }
    }

    const serverVal = document.getElementById('pwServerVal');
    const qualVal = document.getElementById('pwQualityVal');
    if (serverVal) serverVal.textContent = `${map.get(activeKey) || 'α'} · ${serverSubBadgeText(activeInfo)}`;
    if (qualVal) qualVal.textContent = activeIsAuto ? 'Adaptive' : formatQualityOnly(active?.quality);
    syncPwPopoverState();
  }

  function syncPwSelectorLabels() {
    const audioSel = document.getElementById('audioModeSelect');
    const subTypeRow = document.getElementById('pwSubTypeRow');
    const subTypeSel = document.getElementById('subTypeSelect');
    const subRow = document.getElementById('pwSubtitlesRow');
    const subSel = document.getElementById('subtitleSelect');
    const audioVal = document.getElementById('pwAudioVal');
    const subTypeVal = document.getElementById('pwSubTypeVal');
    const serverVal = document.getElementById('pwServerVal');
    const qualVal = document.getElementById('pwQualityVal');
    const subVal = document.getElementById('pwSubVal');
    const metaEl = document.getElementById('pwMetaLine');
    const streams = state.watch.streamData?.streams || [];
    const selStream = streams[Number(state.watch.selectedStreamIdx || 0)];
    const isHardSubActive = state.watch.mode !== 'dub' && Boolean(
      selStream ? !selStream.isSoftSub : state.watch.subType === 'hard'
    );
    const { map: srvSymMap, list: srvInfoList } = getServerSymbolMap(streams);
    const activeSrvKey = selStream ? getStreamServerKey(selStream) : '';
    const activeSrvInfo = activeSrvKey ? srvInfoList.find((sv) => sv.key === activeSrvKey) : null;
    const isSingleSubTypeServer = Boolean(
      state.watch.mode !== 'dub' && activeSrvInfo && (activeSrvInfo.hasSoft !== activeSrvInfo.hasHard)
    );

    if (audioVal && audioSel) {
      const opt = audioSel.options[audioSel.selectedIndex];
      audioVal.textContent = opt ? opt.textContent : (state.watch.mode === 'dub' ? 'Dubbed' : 'Subtitled');
    }
    if (subTypeRow) {
      subTypeRow.style.display = state.watch.mode === 'dub' ? 'none' : '';
      subTypeRow.classList.toggle('is-disabled', isSingleSubTypeServer);
    }
    if (subTypeSel) {
      if (isSingleSubTypeServer) {
        const lockedVal = activeSrvInfo.hasSoft ? 'soft' : 'hard';
        state.watch.subType = lockedVal;
        subTypeSel.value = lockedVal;
        subTypeSel.disabled = true;
      } else {
        subTypeSel.disabled = false;
        subTypeSel.value = state.watch.subType || 'auto';
      }
    }
    if (subTypeVal) {
      if (isSingleSubTypeServer) {
        subTypeVal.textContent = activeSrvInfo.hasSoft ? 'Soft Sub' : 'Hard Sub';
      } else {
        const pref = state.watch.subType || 'auto';
        if (pref === 'soft') subTypeVal.textContent = 'Soft Sub';
        else if (pref === 'hard') subTypeVal.textContent = 'Hard Sub';
        else if (selStream) subTypeVal.textContent = `Auto (${selStream.isSoftSub ? 'Soft' : 'Hard'})`;
        else subTypeVal.textContent = 'Auto';
      }
    }
    if (selStream && streams.length) {
      if (serverVal) serverVal.textContent = `${srvSymMap.get(activeSrvKey) || 'α'}${activeSrvInfo ? ` · ${serverSubBadgeText(activeSrvInfo)}` : ''}`;
      if (qualVal) qualVal.textContent = isAutoStreamQuality(selStream.quality, selStream) ? 'Adaptive' : formatQualityOnly(selStream.quality);
      const qRow = document.getElementById('pwQualityRow');
      const qSel = document.getElementById('streamQualitySelect');
      if (activeSrvInfo) {
        const fixedCnt = activeSrvInfo.entries.filter((x) => !isAutoStreamQuality(x.s?.quality, x.s)).length;
        if (qRow) qRow.classList.toggle('is-disabled', fixedCnt <= 1);
        if (qSel) qSel.disabled = fixedCnt <= 1;
      }
      const autoVal = document.getElementById('pwAutoVal');
      if (autoVal) autoVal.textContent = isAutoStreamQuality(selStream.quality, selStream) ? formatQualityOnly(selStream.quality) : 'Off';
    } else {
      if (serverVal) serverVal.textContent = '—';
      if (qualVal) qualVal.textContent = 'Loading...';
    }
    if (subSel) {
      subSel.disabled = isHardSubActive;
    }
    if (subRow) {
      subRow.classList.toggle('is-disabled', isHardSubActive);
    }
    if (subVal && subSel) {
      const opt = subSel.options[subSel.selectedIndex];
      const raw = opt ? opt.textContent.trim() : 'Off';
      const cleaned = raw.replace(/^Subtitles:\s*/i, '') || 'Off';
      if (isHardSubActive) {
        const subs = state.watch.streamData?.subtitles || [];
        const prefIdx = pickPreferredSubtitleIndex(subs);
        const prefLang = prefIdx >= 0 ? shortSubLabel(subs[prefIdx]?.label || subs[prefIdx]?.language || '') : '';
        subVal.textContent = prefLang || 'English';
      } else {
        subVal.textContent = cleaned;
      }
    }
    if (metaEl) {
      metaEl.textContent = formatPwMetaText();
    }
    syncPwPopoverState();
  }

  function updatePreloadBadge(text = '') {
    const badge = document.getElementById('pwPreloadBadge');
    if (!badge) return;
    if (!text) {
      badge.hidden = true;
      badge.textContent = '';
    } else {
      badge.hidden = false;
      badge.textContent = text;
    }
  }

  function startLoadingCounter(label = '') {
    if (state.watch.loadingTimer) {
      clearInterval(state.watch.loadingTimer);
      state.watch.loadingTimer = null;
    }
    const ov = document.getElementById('playerOverlay');
    const shell = document.getElementById('playerShell');
    if (shell) shell.classList.add('is-loading');
    const bufPill = document.getElementById('pwBufferPill');
    if (bufPill) bufPill.hidden = true;
    if (ov) {
      ov.style.display = 'flex';
      if (!ov.querySelector('.pw-buf-ring')) {
        ov.innerHTML = '<div class="pw-buf-ring pw-buf-ring-lg" role="status" aria-label="Loading"></div>';
      }
    }
  }

  function updateLoadingCounter() {
    // Kept as a no-op so normal CSS spinner runs smoothly without DOM restarts
  }

  function stopLoadingCounter() {
    if (state.watch.loadingTimer) {
      clearInterval(state.watch.loadingTimer);
      state.watch.loadingTimer = null;
    }
    document.getElementById('playerShell')?.classList.remove('is-loading');
    const ov = document.getElementById('playerOverlay');
    if (ov && ov.querySelector('.pw-buf-ring')) {
      ov.style.display = 'none';
    }
    const bufPill = document.getElementById('pwBufferPill');
    if (bufPill) bufPill.hidden = true;
  }

  function updateTrackCueLinesForHud() {
    const shell = document.getElementById('playerShell');
    const ov = document.getElementById('pwSubtitleOverlay');
    if (!shell) return;
    const hudOpen = shell.classList.contains('has-hud-open') && !shell.classList.contains('hud-hidden');
    const inFs = document.body.classList.contains('is-pw-fullscreen') || shell.classList.contains('is-pw-fullscreen');
    if (ov) {
      ov.classList.toggle('is-hud-up', hudOpen);
      ov.classList.toggle('is-fs', inFs);
      ov.setAttribute('data-sub-size', state.watch.subSize || 'md');
    }
  }

  function setBufferSpinner(visible = false) {
    const pill = document.getElementById('pwBufferPill');
    if (!pill) return;
    const ov = document.getElementById('playerOverlay');
    if (!visible || (ov && ov.style.display !== 'none')) {
      pill.hidden = true;
      return;
    }
    pill.hidden = false;
  }

  function calcVideoBufferPct(video) {
    if (!video || !video.buffered || !video.buffered.length) return 0;
    const cur = Number(video.currentTime || 0);
    let end = 0;
    for (let i = 0; i < video.buffered.length; i++) {
      if (video.buffered.start(i) <= cur + 1.5 && video.buffered.end(i) > end) {
        end = video.buffered.end(i);
      }
    }
    const ahead = Math.max(0, end - cur);
    return Math.min(100, Math.round((ahead / 10) * 100));
  }

  function setVideoSpeed(rate, announce = false) {
    const speeds = [0.5, 0.75, 1, 1.25, 1.5, 2];
    const r = Number(rate);
    const chosen = speeds.includes(r) ? r : 1;
    state.watch.playbackSpeed = chosen;
    try { localStorage.setItem('phi_video_speed', String(chosen)); } catch (_) { }
    const video = document.getElementById('animeVideo');
    if (video) {
      try { video.playbackRate = chosen; } catch (_) { }
    }
    const btn = document.getElementById('pwSpeedBtn');
    if (btn) btn.textContent = chosen === 1 ? '1×' : `${chosen}×`;
    const popSel = document.getElementById('pwPopSpeedSel');
    if (popSel) popSel.value = String(chosen);
    const topBadge = document.getElementById('pwSpeedBadgeTop');
    if (topBadge) {
      topBadge.textContent = `${chosen}×`;
      topBadge.hidden = chosen === 1;
    }
    if (announce) showPwHudToast(`Speed: ${chosen}×`);
  }

  function setVideoVolume(vol, muted, announce = false) {
    const v = Math.min(1, Math.max(0, Number.isFinite(Number(vol)) ? Number(vol) : 1));
    const m = Boolean(muted) || v === 0;
    state.watch.volume = v;
    state.watch.muted = m;
    try {
      localStorage.setItem('phi_video_vol', String(v));
      localStorage.setItem('phi_video_muted', m ? '1' : '0');
    } catch (_) { }
    const video = document.getElementById('animeVideo');
    if (video) {
      try {
        video.volume = v > 0 ? v : 1;
        video.muted = m;
      } catch (_) { }
    }
    const slider = document.getElementById('pwVolSlider');
    if (slider) slider.value = String(Math.round((m ? 0 : v) * 100));
    const muteBtn = document.getElementById('pwMuteBtn');
    if (muteBtn) {
      muteBtn.innerHTML = m
        ? '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><line x1="23" y1="9" x2="17" y2="15"/><line x1="17" y1="9" x2="23" y2="15"/></svg>'
        : (v < 0.5
          ? '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.54 8.46a5 5 0 0 1 0 7.07"/></svg>'
          : '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.54 8.46a5 5 0 0 1 0 7.07"/><path d="M19.07 4.93a10 10 0 0 1 0 14.14"/></svg>');
      muteBtn.setAttribute('aria-label', m ? 'Unmute' : 'Mute');
    }
    if (announce) showPwHudToast(m ? 'Muted' : `Volume: ${Math.round(v * 100)}%`);
  }

  function applySubSize(sizeId) {
    const valid = ['sm', 'md', 'lg'].includes(sizeId) ? sizeId : 'md';
    state.watch.subSize = valid;
    try { localStorage.setItem('phi_sub_size', valid); } catch (_) { }
    const ov = document.getElementById('pwSubtitleOverlay');
    if (ov) ov.setAttribute('data-sub-size', valid);
    document.querySelectorAll('[data-pw-sub-size]').forEach((chip) => {
      chip.classList.toggle('active', chip.getAttribute('data-pw-sub-size') === valid);
    });
  }

  function syncPwPopoverState() {
    const w = state.watch;
    const epIdx = w.episodes.indexOf(w.currentEp);
    const hasPrev = epIdx > 0;
    const hasNext = epIdx >= 0 && epIdx < w.episodes.length - 1;
    const prevEp = hasPrev ? w.episodes[epIdx - 1] : '';
    const nextEp = hasNext ? w.episodes[epIdx + 1] : '';

    const hudPrev = document.getElementById('pwHudPrevBtn');
    const hudNext = document.getElementById('pwHudNextBtn');
    const botNext = document.getElementById('pwBottomNextBtn');
    if (hudPrev) {
      hudPrev.disabled = !hasPrev;
      hudPrev.title = hasPrev ? `Previous episode: EP ${prevEp} (P)` : 'First episode';
    }
    if (hudNext) {
      hudNext.disabled = !hasNext;
      hudNext.title = hasNext ? `Next episode: EP ${nextEp} (N)` : 'Last available episode';
    }
    if (botNext) {
      botNext.disabled = !hasNext;
      botNext.title = hasNext ? `Next episode: EP ${nextEp} (N)` : 'Last available episode';
    }

    const hudTitle = document.getElementById('pwHudTitle');
    const hudMeta = document.getElementById('pwHudMeta');
    if (hudTitle) hudTitle.textContent = w.title || '';
    if (hudMeta) {
      const total = w.episodes.length || 0;
      const streams = w.streamData?.streams || [];
      const curStream = streams[w.selectedStreamIdx];
      const qTxt = curStream ? (isAutoStreamQuality(curStream.quality, curStream) ? 'Auto' : formatQualityOnly(curStream.quality)) : '';
      const modeTxt = w.mode === 'dub' ? 'Dub' : (curStream ? (curStream.isSoftSub ? 'Soft Sub' : 'Hard Sub') : 'Sub');
      hudMeta.textContent = `EP ${w.currentEp}${total ? ` / ${total}` : ''} · ${modeTxt}${qTxt ? ` · ${qTxt}` : ''}`;
    }

    const streams = w.streamData?.streams || [];
    const curStream = streams[w.selectedStreamIdx];
    const popSrvBtn = document.getElementById('pwServerBtn');
    const popSrvBtnLbl = document.getElementById('pwServerBtnLbl');
    const srvMenu = document.getElementById('pwServerMenu');
    const srvMenuBody = document.getElementById('pwServerMenuBody');
    const { map: srvMap, list: srvList } = getServerSymbolMap(streams);
    const activeSrvKey = curStream ? getStreamServerKey(curStream) : '';
    const activeSym = activeSrvKey ? (srvMap.get(activeSrvKey) || 'α') : 'α';

    if (popSrvBtnLbl) popSrvBtnLbl.textContent = streams.length ? activeSym : '—';
    if (popSrvBtn) {
      popSrvBtn.disabled = !streams.length;
      const curBadge = curStream ? (w.mode === 'dub' ? 'Dub' : (curStream.isSoftSub ? 'Soft Sub' : 'Hard Sub')) : '';
      popSrvBtn.title = streams.length ? `Server ${activeSym}${curBadge ? ` · ${curBadge}` : ''} (click to switch)` : 'No servers available';
    }

    const switchToServerKey = (srvKey) => {
      const info = srvList.find((sv) => sv.key === srvKey);
      if (!info || !info.entries.length) return;
      const curQ = formatQualityOnly(curStream?.quality || '');
      const exactQ = info.entries.find((x) => !isAutoStreamQuality(x.s?.quality, x.s) && formatQualityOnly(x.s?.quality || '') === curQ);
      const pick = exactQ || pickPreferredFixedEntry(info.entries);
      if (!pick) return;
      const chosen = streams[pick.idx];
      const subSel = document.getElementById('subtitleSelect');
      if (subSel && w.mode !== 'dub') {
        if (!chosen.isSoftSub) subSel.value = '-1';
        else if (subSel.value === '-1') {
          const prefIdx = pickPreferredSubtitleIndex(w.streamData?.subtitles || []);
          if (prefIdx >= 0) subSel.value = String(prefIdx);
        }
        state.watch.subType = chosen.isSoftSub ? 'soft' : 'hard';
      }
      state.watch.selectedStreamIdx = pick.idx;
      state.watch.preferredServer = srvKey;
      populateServerAndQualitySelects(streams, pick.idx);
      playSelectedStreamIndex(pick.idx);
      syncPwSelectorLabels();
      if (srvMenu) srvMenu.hidden = true;
      showPwHudToast(`Server ${info.symbol} · ${serverSubBadgeText(info)}`);
    };

    const switchToStreamIdx = (idx) => {
      if (Number.isNaN(idx) || !streams[idx]) return;
      const chosen = streams[idx];
      const subSel = document.getElementById('subtitleSelect');
      if (subSel && w.mode !== 'dub') {
        if (!chosen.isSoftSub) subSel.value = '-1';
        else if (subSel.value === '-1') {
          const prefIdx = pickPreferredSubtitleIndex(w.streamData?.subtitles || []);
          if (prefIdx >= 0) subSel.value = String(prefIdx);
        }
        state.watch.subType = chosen.isSoftSub ? 'soft' : 'hard';
      }
      state.watch.selectedStreamIdx = idx;
      state.watch.preferredServer = getStreamServerKey(chosen);
      populateServerAndQualitySelects(streams, idx);
      playSelectedStreamIndex(idx);
      syncPwSelectorLabels();
      if (srvMenu) srvMenu.hidden = true;
      const qLbl = isAutoStreamQuality(chosen.quality, chosen) ? 'Auto' : formatQualityOnly(chosen.quality);
      showPwHudToast(`Server ${srvMap.get(getStreamServerKey(chosen)) || 'α'} · ${qLbl}`);
    };

    if (srvMenuBody) {
      if (srvList.length) {
        srvMenuBody.innerHTML = srvList.map((sv) => {
          const isAct = sv.key === activeSrvKey;
          const subCls = w.mode === 'dub' ? 'is-dub' : (sv.hasSoft && sv.hasHard ? 'is-both' : (sv.hasSoft ? 'is-soft' : 'is-hard'));
          const fixedSorted = sv.entries
            .filter((x) => !isAutoStreamQuality(x.s?.quality, x.s))
            .sort((a, b) => qualityNumericValue(b.s?.quality) - qualityNumericValue(a.s?.quality));
          const pills = fixedSorted.map((x) => {
            const ql = formatQualityOnly(x.s?.quality);
            const tag = (sv.hasSoft && sv.hasHard && w.mode !== 'dub') ? ` ${x.s?.isSoftSub ? 'Soft' : 'Hard'}` : '';
            return `<button type="button" class="pw-pop-chip ${x.idx === w.selectedStreamIdx ? 'active' : ''}" data-pw-menu-idx="${x.idx}">${esc(ql + tag)}</button>`;
          }).join('') + sv.autoItems.map((x) => `<button type="button" class="pw-pop-chip ${x.idx === w.selectedStreamIdx ? 'active' : ''}" data-pw-menu-idx="${x.idx}">Auto</button>`).join('');
          return `
            <div class="pw-smenu-item ${isAct ? 'active' : ''}" data-pw-menu-srv="${esc(sv.key)}">
              <div class="pw-smenu-head">
                <span class="pw-smenu-sym">${esc(sv.symbol)}</span>
                <span class="pw-smenu-badge ${subCls}">${esc(serverSubBadgeText(sv))}</span>
              </div>
              <div class="pw-smenu-quals">${pills}</div>
            </div>`;
        }).join('');
        srvMenuBody.querySelectorAll('[data-pw-menu-srv]').forEach((card) => {
          card.addEventListener('click', (e) => {
            if (e.target.closest('[data-pw-menu-idx]')) return;
            const key = card.getAttribute('data-pw-menu-srv');
            if (key) switchToServerKey(key);
          });
        });
        srvMenuBody.querySelectorAll('[data-pw-menu-idx]').forEach((btn) => {
          btn.addEventListener('click', (e) => {
            e.stopPropagation();
            switchToStreamIdx(Number(btn.getAttribute('data-pw-menu-idx')));
          });
        });
      } else {
        srvMenuBody.innerHTML = '<div class="pw-smenu-empty">No servers available</div>';
      }
    }

    const qWrap = document.getElementById('pwPopQualChips');
    if (qWrap) {
      if (streams.length && curStream) {
        const onSrvFixed = streams
          .map((s, idx) => ({ s, idx }))
          .filter((x) => getStreamServerKey(x.s) === activeSrvKey && !isAutoStreamQuality(x.s?.quality, x.s))
          .sort((a, b) => qualityNumericValue(b.s?.quality) - qualityNumericValue(a.s?.quality));
        const onSrvAuto = streams
          .map((s, idx) => ({ s, idx }))
          .filter((x) => getStreamServerKey(x.s) === activeSrvKey && isAutoStreamQuality(x.s?.quality, x.s));
        const items = onSrvFixed.length ? onSrvFixed : [{ s: curStream, idx: w.selectedStreamIdx }];
        let html = items.map((x) => `<button type="button" class="pw-pop-chip ${x.idx === w.selectedStreamIdx ? 'active' : ''}" data-pw-pop-q="${x.idx}">${esc(formatQualityOnly(x.s?.quality))}</button>`).join('');
        if (onSrvAuto.length) {
          html += `<button type="button" class="pw-pop-chip ${onSrvAuto.some((a) => a.idx === w.selectedStreamIdx) ? 'active' : ''}" data-pw-pop-q="${onSrvAuto[0].idx}">Auto</button>`;
        }
        qWrap.innerHTML = html;
        qWrap.querySelectorAll('[data-pw-pop-q]').forEach((btn) => {
          btn.addEventListener('click', () => {
            const idx = Number(btn.getAttribute('data-pw-pop-q'));
            if (idx !== w.selectedStreamIdx) switchToStreamIdx(idx);
          });
        });
      } else {
        qWrap.innerHTML = '<span class="pw-pop-muted">—</span>';
      }
    }

    const popAudio = document.getElementById('pwPopAudioSel');
    const mainAudio = document.getElementById('audioModeSelect');
    if (popAudio && mainAudio) {
      popAudio.innerHTML = mainAudio.innerHTML;
      popAudio.value = mainAudio.value;
      popAudio.disabled = mainAudio.options.length <= 1;
    }

    const popSubTypeRow = document.getElementById('pwPopSubTypeRow');
    const popSubTypeSel = document.getElementById('pwPopSubTypeSel');
    const mainSubTypeSel = document.getElementById('subTypeSelect');
    if (popSubTypeRow) popSubTypeRow.hidden = w.mode === 'dub';
    if (popSubTypeSel && mainSubTypeSel) {
      popSubTypeSel.value = mainSubTypeSel.value;
      popSubTypeSel.disabled = mainSubTypeSel.disabled;
    }

    // Popover subtitle select
    const popSub = document.getElementById('pwPopSubSel');
    const mainSub = document.getElementById('subtitleSelect');
    if (popSub && mainSub) {
      popSub.innerHTML = mainSub.innerHTML;
      popSub.value = mainSub.value;
      popSub.disabled = mainSub.disabled;
    }

    // CC button & Subtitle menu toggle state (available in both Sub and Dub when subtitle tracks exist)
    const ccBtn = document.getElementById('pwCcBtn');
    const subOn = Boolean(mainSub && Number(mainSub.value) >= 0 && !mainSub.disabled);
    const hasSubs = Boolean((w.streamData?.subtitles || []).length);
    if (ccBtn) {
      ccBtn.classList.toggle('is-active', subOn);
      ccBtn.disabled = !hasSubs;
      ccBtn.title = !hasSubs
        ? 'No subtitles available'
        : (mainSub?.disabled ? 'Burned-in subtitles active' : 'Subtitle settings (C to toggle)');
    }
    const subMenuTog = document.getElementById('pwSubMenuToggle');
    if (subMenuTog) {
      subMenuTog.classList.toggle('is-on', subOn);
      subMenuTog.disabled = !hasSubs || Boolean(mainSub?.disabled);
      subMenuTog.setAttribute('aria-pressed', subOn ? 'true' : 'false');
    }

    const delayEl = document.getElementById('pwSubDelayVal');
    if (delayEl) {
      const d = Number(w.subDelay || 0);
      delayEl.textContent = `${d > 0 ? '+' : ''}${d.toFixed(1)}s`;
    }

    const autoBtn = document.getElementById('pwAutoNextToggle');
    if (autoBtn) {
      autoBtn.classList.toggle('is-on', Boolean(w.autoNext));
      autoBtn.setAttribute('aria-pressed', w.autoNext ? 'true' : 'false');
    }

    const speedSel = document.getElementById('pwPopSpeedSel');
    if (speedSel) speedSel.value = String(w.playbackSpeed || 1);

    document.querySelectorAll('[data-pw-fit]').forEach((chip) => {
      chip.classList.toggle('active', chip.getAttribute('data-pw-fit') === (w.videoFit || 'contain'));
    });
    document.querySelectorAll('[data-pw-sub-size]').forEach((chip) => {
      chip.classList.toggle('active', chip.getAttribute('data-pw-sub-size') === (w.subSize || 'md'));
    });
  }

  function showUpNextCard(fromEnded = false) {
    const w = state.watch;
    const epIdx = w.episodes.indexOf(w.currentEp);
    if (epIdx < 0 || epIdx >= w.episodes.length - 1) return;
    const nextEp = w.episodes[epIdx + 1];
    if (!nextEp) return;
    if (!fromEnded && w.upNextDismissedForEp === w.currentEp) return;

    const card = document.getElementById('pwUpNextCard');
    if (!card) return;
    const titleEl = document.getElementById('pwUpNextTitle');
    const epEl = document.getElementById('pwUpNextEp');
    const headEl = document.getElementById('pwUpNextHead');
    const barEl = document.getElementById('pwUpNextBar');
    if (titleEl) titleEl.textContent = w.title || 'Next Episode';
    if (epEl) epEl.textContent = `Episode ${nextEp}${w.mode === 'dub' ? ' · Dub' : ' · Sub'}`;

    const alreadyOpen = !card.hidden;
    card.hidden = false;

    if (fromEnded && w.autoNext && !w.upNextTimer) {
      let left = 8;
      w.upNextCountdown = left;
      if (headEl) headEl.textContent = `Up Next · ${left}s`;
      if (barEl) barEl.style.width = '100%';
      w.upNextTimer = setInterval(() => {
        if (state.route !== 'watch') { clearUpNextState(); return; }
        left--;
        w.upNextCountdown = left;
        if (headEl) headEl.textContent = `Up Next · ${Math.max(0, left)}s`;
        if (barEl) barEl.style.width = `${Math.max(0, (left / 8) * 100)}%`;
        if (left <= 0) {
          clearUpNextState();
          stepEpisode(1);
        }
      }, 1000);
    } else if (!alreadyOpen && !w.upNextTimer) {
      if (headEl) headEl.textContent = 'Up Next';
      if (barEl) barEl.style.width = '0%';
    }
  }

  function flashSeekOverlay(side) {
    const el = document.getElementById(side === 'back' ? 'pwSeekBackFlash' : 'pwSeekFwdFlash');
    if (!el) return;
    el.hidden = false;
    el.classList.remove('is-flash');
    void el.offsetWidth;
    el.classList.add('is-flash');
    clearTimeout(el.__t);
    el.__t = setTimeout(() => { el.hidden = true; el.classList.remove('is-flash'); }, 650);
  }

  function bindPwPlayerHud() {
    const shell = document.getElementById('playerShell');
    const video = document.getElementById('animeVideo');
    const hud = document.getElementById('pwHud');
    const playBtn = document.getElementById('pwPlayBtn');
    const timeLabel = document.getElementById('pwTimeLabel');
    const scrubWrap = document.getElementById('pwScrubWrap');
    const scrubTooltip = document.getElementById('pwScrubTooltip');
    const scrubBuf = document.getElementById('pwScrubBuffered');
    const scrubFill = document.getElementById('pwScrubFill');
    const scrubThumb = document.getElementById('pwScrubThumb');
    const fsBtn = document.getElementById('pwFsBtn');
    const popover = document.getElementById('pwSettingsPopover');
    if (!shell || !video || !hud) return;

    const PLAY_BIG_SVG = '<svg viewBox="0 0 24 24" width="30" height="30" fill="currentColor" aria-hidden="true"><path d="M8 5l11 7-11 7z"/></svg>';
    const PAUSE_BIG_SVG = '<svg viewBox="0 0 24 24" width="30" height="30" fill="currentColor" aria-hidden="true"><rect x="6" y="5" width="4.2" height="14" rx="1.2"/><rect x="13.8" y="5" width="4.2" height="14" rx="1.2"/></svg>';
    const FS_ENTER_SVG = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 9V5a1 1 0 0 1 1-1h4M20 9V5a1 1 0 0 0-1-1h-4M4 15v4a1 1 0 0 0 1 1h4M20 15v4a1 1 0 0 1-1 1h-4"/></svg>';
    const FS_EXIT_SVG = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 4v4a1 1 0 0 1-1 1H4M15 4v4a1 1 0 0 0 1 1h4M9 20v-4a1 1 0 0 0-1-1H4M15 20v-4a1 1 0 0 1 1-1h4"/></svg>';

    let isDragging = false;
    let lastTapAt = 0;
    let lastTapSide = '';
    let tapSingleTimer = null;

    const clearHudTimer = () => {
      if (state.watch.hudTimer) {
        clearTimeout(state.watch.hudTimer);
        state.watch.hudTimer = null;
      }
    };

    const syncHudVisibilityClass = () => {
      shell.classList.toggle('has-hud-open', !shell.classList.contains('hud-hidden'));
      updateTrackCueLinesForHud();
    };

    const scheduleHudHide = () => {
      clearHudTimer();
      syncHudVisibilityClass();
      const sMenu = document.getElementById('pwServerMenu');
      const subMenu = document.getElementById('pwSubMenu');
      if (video.paused || video.ended || isDragging || (popover && !popover.hidden) || (sMenu && !sMenu.hidden) || (subMenu && !subMenu.hidden)) return;
      state.watch.hudTimer = setTimeout(() => {
        const sm = document.getElementById('pwServerMenu');
        const ccm = document.getElementById('pwSubMenu');
        if (!video.paused && !video.ended && !isDragging && (!popover || popover.hidden) && (!sm || sm.hidden) && (!ccm || ccm.hidden)) {
          shell.classList.add('hud-hidden');
          syncHudVisibilityClass();
        }
      }, 3500);
    };

    const showHud = () => {
      shell.classList.remove('hud-hidden');
      syncHudVisibilityClass();
      scheduleHudHide();
    };

    const syncPlayIcon = () => {
      if (!playBtn) return;
      const playing = !video.paused && !video.ended;
      const nextState = playing ? 'pause' : 'play';
      const prevState = playBtn.dataset.iconState || '';
      if (prevState !== nextState) {
        playBtn.dataset.iconState = nextState;
        playBtn.innerHTML = `<span class="pw-play-glyph pw-icon-pop">${playing ? PAUSE_BIG_SVG : PLAY_BIG_SVG}</span>`;
      }
      playBtn.setAttribute('aria-label', playing ? 'Pause' : 'Play');
      shell.classList.toggle('is-playing', playing);
      if (!playing) setBufferSpinner(false);
    };

    const getBufferAheadEnd = () => {
      if (!video.buffered || !video.buffered.length) return 0;
      const cur = Math.max(0, Number(video.currentTime || 0));
      let bestEnd = cur;
      for (let i = 0; i < video.buffered.length; i++) {
        const s = video.buffered.start(i);
        const e = video.buffered.end(i);
        if (s <= cur + 2 && e > bestEnd) {
          bestEnd = e;
        }
      }
      return bestEnd;
    };

    const syncProgress = () => {
      const dur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : 0;
      const cur = Math.max(0, Number(video.currentTime || 0));
      const pct = dur > 0 ? Math.min(100, Math.max(0, (cur / dur) * 100)) : 0;
      const bufEnd = getBufferAheadEnd();
      const bufPct = dur > 0 ? Math.min(100, Math.max(pct, (bufEnd / dur) * 100)) : 0;
      if (timeLabel) timeLabel.textContent = `${formatClock(cur)} / ${formatClock(dur)}`;
      if (scrubBuf) scrubBuf.style.width = `${bufPct.toFixed(2)}%`;
      if (scrubFill) scrubFill.style.width = `${pct.toFixed(2)}%`;
      if (scrubThumb) scrubThumb.style.left = `${pct.toFixed(2)}%`;
      if (dur > 120 && dur - cur <= 30 && cur > 10) {
        showUpNextCard(false);
      } else if (dur > 0 && dur - cur > 35 && !state.watch.upNextTimer) {
        const card = document.getElementById('pwUpNextCard');
        if (card) card.hidden = true;
      }
    };

    const seekByClientX = (clientX) => {
      if (!scrubWrap) return;
      const dur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : 0;
      if (!dur) return;
      const rect = scrubWrap.getBoundingClientRect();
      const ratio = Math.min(1, Math.max(0, (clientX - rect.left) / Math.max(1, rect.width)));
      const target = ratio * dur;
      video.currentTime = target;
      if (scrubFill) scrubFill.style.width = `${(ratio * 100).toFixed(2)}%`;
      if (scrubThumb) scrubThumb.style.left = `${(ratio * 100).toFixed(2)}%`;
      if (timeLabel) timeLabel.textContent = `${formatClock(target)} / ${formatClock(dur)}`;
      if (scrubTooltip) {
        scrubTooltip.style.left = `${(ratio * 100).toFixed(2)}%`;
        scrubTooltip.textContent = formatClock(target);
        scrubTooltip.hidden = false;
      }
    };

    applyVideoFit(state.watch.videoFit || 'contain', false);
    setVideoSpeed(state.watch.playbackSpeed || 1, false);
    setVideoVolume(state.watch.volume, state.watch.muted, false);
    applySubSize(state.watch.subSize || 'md');
    syncPlayIcon();
    syncProgress();
    syncPwPopoverState();

    video.addEventListener('play', () => { clearUpNextState(); syncPlayIcon(); scheduleHudHide(); });
    video.addEventListener('pause', () => { syncPlayIcon(); clearHudTimer(); shell.classList.remove('hud-hidden'); syncHudVisibilityClass(); });
    video.addEventListener('ended', () => { syncPlayIcon(); clearHudTimer(); shell.classList.remove('hud-hidden'); syncHudVisibilityClass(); showUpNextCard(true); });
    video.addEventListener('timeupdate', () => {
      if (!isDragging) syncProgress();
      renderCustomSubtitleCue(video);
    });
    video.addEventListener('seeked', () => renderCustomSubtitleCue(video));
    video.addEventListener('progress', syncProgress);
    video.addEventListener('loadedmetadata', () => {
      try { video.playbackRate = state.watch.playbackSpeed || 1; } catch (_) { }
      syncProgress();
      renderCustomSubtitleCue(video);
    });
    video.addEventListener('durationchange', syncProgress);

    hud.addEventListener('click', (e) => {
      if (e.target.closest('button') || e.target.closest('#pwScrubWrap') || e.target.closest('input') || e.target.closest('#pwSettingsPopover') || e.target.closest('#pwServerMenu') || e.target.closest('#pwSubMenu') || e.target.closest('#pwUpNextCard')) return;
      const sMenu = document.getElementById('pwServerMenu');
      const subMenu = document.getElementById('pwSubMenu');
      if ((popover && !popover.hidden) || (sMenu && !sMenu.hidden) || (subMenu && !subMenu.hidden)) {
        if (popover) popover.hidden = true;
        if (sMenu) sMenu.hidden = true;
        if (subMenu) subMenu.hidden = true;
        scheduleHudHide();
        return;
      }
      const rect = shell.getBoundingClientRect();
      const side = (e.clientX - rect.left) < rect.width * 0.42 ? 'back' : ((e.clientX - rect.left) > rect.width * 0.58 ? 'fwd' : 'mid');
      const now = Date.now();
      if (side !== 'mid' && side === lastTapSide && (now - lastTapAt) < 280) {
        if (tapSingleTimer) { clearTimeout(tapSingleTimer); tapSingleTimer = null; }
        lastTapAt = 0;
        lastTapSide = '';
        state.watch.resumeTime = 0;
        if (side === 'back') {
          video.currentTime = Math.max(0, (video.currentTime || 0) - 10);
          flashSeekOverlay('back');
        } else {
          const maxT = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : (video.currentTime || 0) + 10;
          video.currentTime = Math.min(maxT, (video.currentTime || 0) + 10);
          flashSeekOverlay('fwd');
        }
        syncProgress();
        renderCustomSubtitleCue(video);
        showHud();
        return;
      }
      lastTapAt = now;
      lastTapSide = side;
      if (tapSingleTimer) clearTimeout(tapSingleTimer);
      tapSingleTimer = setTimeout(() => {
        tapSingleTimer = null;
        if (shell.classList.contains('hud-hidden')) {
          showHud();
        } else if (!video.paused && !video.ended) {
          clearHudTimer();
          shell.classList.add('hud-hidden');
          syncHudVisibilityClass();
        }
      }, side === 'mid' ? 0 : 190);
    });

    document.getElementById('pwBackBtn')?.addEventListener('click', () => {
      if (document.body.classList.contains('is-pw-fullscreen') || shell.classList.contains('is-pw-fullscreen')) {
        exitPwFullscreen();
        return;
      }
      const target = (state.prevRoute && state.prevRoute !== 'watch' && state.prevRoute !== 'reader') ? state.prevRoute : 'home';
      navigate(target);
    });

    document.getElementById('pwSettingsBtn')?.addEventListener('click', (e) => {
      e.stopPropagation();
      if (!popover) return;
      const sMenu = document.getElementById('pwServerMenu');
      const subMenu = document.getElementById('pwSubMenu');
      if (sMenu) sMenu.hidden = true;
      if (subMenu) subMenu.hidden = true;
      const willOpen = popover.hidden;
      popover.hidden = !willOpen;
      if (willOpen) {
        syncPwPopoverState();
        shell.classList.remove('hud-hidden');
        clearHudTimer();
        syncHudVisibilityClass();
      } else {
        scheduleHudHide();
      }
    });

    document.getElementById('pwServerBtn')?.addEventListener('click', (e) => {
      e.stopPropagation();
      const sMenu = document.getElementById('pwServerMenu');
      const subMenu = document.getElementById('pwSubMenu');
      if (!sMenu) return;
      if (popover) popover.hidden = true;
      if (subMenu) subMenu.hidden = true;
      const willOpen = sMenu.hidden;
      sMenu.hidden = !willOpen;
      if (willOpen) {
        syncPwPopoverState();
        shell.classList.remove('hud-hidden');
        clearHudTimer();
        syncHudVisibilityClass();
      } else {
        scheduleHudHide();
      }
    });

    document.getElementById('pwSubMenuCloseBtn')?.addEventListener('click', () => {
      const subMenu = document.getElementById('pwSubMenu');
      if (subMenu) subMenu.hidden = true;
      scheduleHudHide();
    });

    document.getElementById('pwServerMenuCloseBtn')?.addEventListener('click', () => {
      const sMenu = document.getElementById('pwServerMenu');
      if (sMenu) sMenu.hidden = true;
      scheduleHudHide();
    });

    document.getElementById('pwPopCloseBtn')?.addEventListener('click', () => {
      if (popover) popover.hidden = true;
      scheduleHudHide();
    });

    document.getElementById('pwPopAudioSel')?.addEventListener('change', (e) => {
      const mainAudio = document.getElementById('audioModeSelect');
      if (mainAudio) {
        mainAudio.value = e.target.value;
        mainAudio.dispatchEvent(new Event('change'));
      }
    });

    document.getElementById('pwPopSubTypeSel')?.addEventListener('change', (e) => {
      const mainSubType = document.getElementById('subTypeSelect');
      if (mainSubType) {
        mainSubType.value = e.target.value;
        mainSubType.dispatchEvent(new Event('change'));
      }
    });

    document.getElementById('pwPopSubSel')?.addEventListener('change', (e) => {
      const mainSub = document.getElementById('subtitleSelect');
      if (mainSub) {
        mainSub.value = e.target.value;
        mainSub.dispatchEvent(new Event('change'));
      } else {
        applySubtitleSelection(e.target.value);
      }
      syncPwPopoverState();
    });

    document.getElementById('pwPopSpeedSel')?.addEventListener('change', (e) => {
      setVideoSpeed(e.target.value, true);
    });

    document.getElementById('pwSubDelayMinus')?.addEventListener('click', () => {
      state.watch.subDelay = Math.max(-15, Math.round(((state.watch.subDelay || 0) - 0.5) * 10) / 10);
      renderCustomSubtitleCue(video);
      syncPwPopoverState();
      showPwHudToast(`Sub sync: ${state.watch.subDelay > 0 ? '+' : ''}${state.watch.subDelay.toFixed(1)}s`);
    });

    document.getElementById('pwSubDelayPlus')?.addEventListener('click', () => {
      state.watch.subDelay = Math.min(15, Math.round(((state.watch.subDelay || 0) + 0.5) * 10) / 10);
      renderCustomSubtitleCue(video);
      syncPwPopoverState();
      showPwHudToast(`Sub sync: ${state.watch.subDelay > 0 ? '+' : ''}${state.watch.subDelay.toFixed(1)}s`);
    });

    document.querySelectorAll('[data-pw-sub-size]').forEach((chip) => {
      chip.addEventListener('click', () => {
        applySubSize(chip.getAttribute('data-pw-sub-size'));
        showPwHudToast(`Subtitle size: ${chip.textContent.trim()}`);
      });
    });

    document.querySelectorAll('[data-pw-fit]').forEach((chip) => {
      chip.addEventListener('click', () => {
        applyVideoFit(chip.getAttribute('data-pw-fit'), true);
      });
    });

    document.getElementById('pwAutoNextToggle')?.addEventListener('click', () => {
      state.watch.autoNext = !state.watch.autoNext;
      try { localStorage.setItem('phi_auto_next', state.watch.autoNext ? '1' : '0'); } catch (_) { }
      syncPwPopoverState();
      showPwHudToast(state.watch.autoNext ? 'Auto-next: On' : 'Auto-next: Off');
    });

    document.getElementById('pwHudPrevBtn')?.addEventListener('click', () => stepEpisode(-1));
    document.getElementById('pwHudNextBtn')?.addEventListener('click', () => stepEpisode(1));
    document.getElementById('pwBottomNextBtn')?.addEventListener('click', () => stepEpisode(1));

    document.getElementById('pwUpNextWatchBtn')?.addEventListener('click', () => {
      clearUpNextState();
      stepEpisode(1);
    });
    const dismissUpNext = () => {
      state.watch.upNextDismissedForEp = state.watch.currentEp;
      clearUpNextState();
    };
    document.getElementById('pwUpNextCancelBtn')?.addEventListener('click', dismissUpNext);
    document.getElementById('pwUpNextCloseBtn')?.addEventListener('click', dismissUpNext);

    const toggleCaptionsQuick = () => {
      const mainSub = document.getElementById('subtitleSelect');
      const subs = state.watch.streamData?.subtitles || [];
      if (!subs.length) {
        toast('No subtitles available for this episode');
        return;
      }
      if (mainSub?.disabled) {
        toast('Burned-in (hard) subtitles are active on this server');
        return;
      }
      const curVal = Number(mainSub?.value ?? -1);
      if (curVal >= 0) {
        state.watch.subLastIdx = curVal;
        if (mainSub) mainSub.value = '-1';
        applySubtitleSelection('-1');
        showPwHudToast('Captions: Off');
      } else {
        const target = (state.watch.subLastIdx >= 0 && subs[state.watch.subLastIdx])
          ? state.watch.subLastIdx
          : pickPreferredSubtitleIndex(subs);
        if (target >= 0) {
          if (mainSub) {
            mainSub.disabled = false;
            mainSub.value = String(target);
          }
          applySubtitleSelection(String(target));
          showPwHudToast(`Captions: ${shortSubLabel(subs[target]?.label || subs[target]?.language || 'On')}`);
        }
      }
      syncPwSelectorLabels();
    };
    window.__phiToggleCaptions = toggleCaptionsQuick;

    document.getElementById('pwSubMenuToggle')?.addEventListener('click', () => {
      showHud();
      toggleCaptionsQuick();
    });

    document.getElementById('pwCcBtn')?.addEventListener('click', (e) => {
      e.stopPropagation();
      const subMenu = document.getElementById('pwSubMenu');
      const sMenu = document.getElementById('pwServerMenu');
      if (!subMenu) { toggleCaptionsQuick(); return; }
      if (popover) popover.hidden = true;
      if (sMenu) sMenu.hidden = true;
      const willOpen = subMenu.hidden;
      subMenu.hidden = !willOpen;
      if (willOpen) {
        syncPwPopoverState();
        shell.classList.remove('hud-hidden');
        clearHudTimer();
        syncHudVisibilityClass();
      } else {
        scheduleHudHide();
      }
    });

    document.getElementById('pwFitBtn')?.addEventListener('click', () => {
      showHud();
      cycleVideoFit();
    });

    document.getElementById('pwSpeedBtn')?.addEventListener('click', () => {
      showHud();
      const speeds = [0.5, 0.75, 1, 1.25, 1.5, 2];
      const cur = speeds.indexOf(Number(state.watch.playbackSpeed || 1));
      setVideoSpeed(speeds[(cur + 1) % speeds.length], true);
    });

    document.getElementById('pwMuteBtn')?.addEventListener('click', () => {
      showHud();
      const nowMuted = !(state.watch.muted || video.muted);
      setVideoVolume(nowMuted ? state.watch.volume : (state.watch.volume > 0 ? state.watch.volume : 1), nowMuted, true);
    });

    document.getElementById('pwVolSlider')?.addEventListener('input', (e) => {
      showHud();
      const val = Number(e.target.value) / 100;
      setVideoVolume(val, val === 0, false);
    });

    const pipBtn = document.getElementById('pwPipBtn');
    if (pipBtn) {
      if (!document.pictureInPictureEnabled || typeof video.requestPictureInPicture !== 'function') {
        pipBtn.hidden = true;
      } else {
        pipBtn.addEventListener('click', async () => {
          showHud();
          try {
            if (document.pictureInPictureElement) await document.exitPictureInPicture();
            else await video.requestPictureInPicture();
          } catch (_) {
            toast('Picture-in-Picture unavailable');
          }
        });
      }
    }

    document.getElementById('pwSeekBackBtn')?.addEventListener('click', () => {
      showHud();
      state.watch.resumeTime = 0;
      video.currentTime = Math.max(0, (video.currentTime || 0) - 10);
      flashSeekOverlay('back');
      syncProgress();
      renderCustomSubtitleCue(video);
    });

    document.getElementById('pwSeekFwdBtn')?.addEventListener('click', () => {
      showHud();
      state.watch.resumeTime = 0;
      const maxT = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : (video.currentTime || 0) + 10;
      video.currentTime = Math.min(maxT, (video.currentTime || 0) + 10);
      flashSeekOverlay('fwd');
      syncProgress();
      renderCustomSubtitleCue(video);
    });

    playBtn?.addEventListener('click', () => {
      if (video.paused || video.ended) {
        video.play().catch(() => { });
        showHud();
      } else {
        video.pause();
      }
    });

    if (scrubWrap) {
      const onPointerMove = (ev) => {
        if (!isDragging) return;
        const x = ev.touches ? ev.touches[0].clientX : ev.clientX;
        seekByClientX(x);
      };
      const onPointerEnd = () => {
        if (!isDragging) return;
        isDragging = false;
        if (scrubTooltip) scrubTooltip.hidden = true;
        window.removeEventListener('pointermove', onPointerMove);
        window.removeEventListener('pointerup', onPointerEnd);
        window.removeEventListener('touchmove', onPointerMove);
        window.removeEventListener('touchend', onPointerEnd);
        scheduleHudHide();
      };
      scrubWrap.addEventListener('pointermove', (ev) => {
        if (isDragging) return;
        const dur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : 0;
        if (!dur || !scrubTooltip) return;
        const rect = scrubWrap.getBoundingClientRect();
        const ratio = Math.min(1, Math.max(0, (ev.clientX - rect.left) / Math.max(1, rect.width)));
        scrubTooltip.style.left = `${(ratio * 100).toFixed(2)}%`;
        scrubTooltip.textContent = formatClock(ratio * dur);
        scrubTooltip.hidden = false;
      });
      scrubWrap.addEventListener('pointerleave', () => {
        if (!isDragging && scrubTooltip) scrubTooltip.hidden = true;
      });
      scrubWrap.addEventListener('pointerdown', (ev) => {
        isDragging = true;
        showHud();
        seekByClientX(ev.clientX);
        window.addEventListener('pointermove', onPointerMove);
        window.addEventListener('pointerup', onPointerEnd);
      });
      scrubWrap.addEventListener('touchstart', (ev) => {
        if (!ev.touches || !ev.touches.length) return;
        isDragging = true;
        showHud();
        seekByClientX(ev.touches[0].clientX);
        window.addEventListener('touchmove', onPointerMove, { passive: true });
        window.addEventListener('touchend', onPointerEnd);
      }, { passive: true });
    }

    const syncFsIcon = () => {
      if (!fsBtn) return;
      const inFs = shell.classList.contains('is-pw-fullscreen')
        || document.fullscreenElement === shell
        || document.webkitFullscreenElement === shell;
      fsBtn.innerHTML = inFs ? FS_EXIT_SVG : FS_ENTER_SVG;
      fsBtn.setAttribute('aria-label', inFs ? 'Exit fullscreen' : 'Enter fullscreen');
      updateTrackCueLinesForHud();
    };
    if (window.__pwFsChangeHandler) {
      document.removeEventListener('fullscreenchange', window.__pwFsChangeHandler);
      document.removeEventListener('webkitfullscreenchange', window.__pwFsChangeHandler);
    }
    window.__pwFsChangeHandler = () => {
      if (!document.fullscreenElement && !document.webkitFullscreenElement && !window.PsiAndroid) {
        document.body.classList.remove('is-pw-fullscreen');
        shell.classList.remove('is-pw-fullscreen');
      }
      syncFsIcon();
    };
    document.addEventListener('fullscreenchange', window.__pwFsChangeHandler);
    document.addEventListener('webkitfullscreenchange', window.__pwFsChangeHandler);

    fsBtn?.addEventListener('click', () => {
      showHud();
      togglePwFullscreen();
      syncFsIcon();
      setTimeout(syncProgress, 180);
      setTimeout(syncProgress, 400);
    });
  }

  function renderWatchSkeleton() {
    const w = state.watch;
    const d = w.detail || {};
    const key = `anime:${w.anilistId || w.miruroId}`;
    const saved = isBookmarked(key);
    const totalRanges = Math.max(1, Math.ceil(w.episodes.length / 50));
    const startIdx = w.epRangeIdx * 50;
    const sliceEps = w.episodes.slice(startIdx, startIdx + 50);

    document.body.classList.add('watch-immersive');

    const PW_BACK_SVG = '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M15 5l-7 7 7 7"/></svg>';
    const PW_SLIDERS_SVG = '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 7h10M18 7h2M4 17h4M12 17h8M16 5v4M10 15v4"/></svg>';
    const PW_PLAY_SVG = '<svg viewBox="0 0 24 24" width="30" height="30" fill="currentColor" aria-hidden="true"><path d="M8 5l11 7-11 7z"/></svg>';
    const PW_FS_SVG = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 9V5a1 1 0 0 1 1-1h4M20 9V5a1 1 0 0 0-1-1h-4M4 15v4a1 1 0 0 0 1 1h4M20 15v4a1 1 0 0 1-1 1h-4"/></svg>';
    const PW_PREV_SVG = '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 5v14M18 6l-9 6 9 6V6z"/></svg>';
    const PW_NEXT_SVG = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 6l9 6-9 6V6zM18 5v14"/></svg>';
    const PW_THEATER_SVG = '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="6" width="18" height="12" rx="2.2"/></svg>';
    const PW_BM_SVG = '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 4h12v16l-6-4-6 4V4z"/></svg>';
    const PW_BM_FILLED_SVG = '<svg class="phi-star-filled" viewBox="0 0 24 24" width="18" height="18" fill="currentColor" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" aria-hidden="true"><path d="M6 4h12v16l-6-4-6 4V4z"/></svg>';
    const PW_RST_SVG = '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>';
    const PW_CHEV_R_SVG = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 6l6 6-6 6"/></svg>';

    root.innerHTML = `
      <div class="watch-layout pw-watch-surface ${w.theater ? 'theater' : ''}" id="watchLayout">
        <div class="pw-main-col">
          <div class="player-shell pw-player-shell is-loading" id="playerShell" data-fit="${esc(w.videoFit || 'contain')}">
            <video id="animeVideo" poster="${esc(phiCoverSrc(d.bannerUrl || d.coverUrl, 'anime', d.malId || '', w.anilistId || '', w.title || ''))}" preload="auto" playsinline crossorigin="anonymous"></video>

            <div class="pw-seek-flash pw-seek-flash-back" id="pwSeekBackFlash" hidden>↺ −10s</div>
            <div class="pw-seek-flash pw-seek-flash-fwd" id="pwSeekFwdFlash" hidden>+10s ↻</div>
            <div class="pw-hud-toast" id="pwHudToast" hidden></div>

            <div class="pw-subtitle-overlay is-hud-up" id="pwSubtitleOverlay" data-sub-size="${esc(w.subSize || 'md')}" hidden>
              <div class="pw-subtitle-bubble" id="pwSubtitleBubble"></div>
            </div>

            <div class="pw-upnext-card" id="pwUpNextCard" hidden>
              <div class="pw-upnext-top">
                <div class="pw-upnext-meta">
                  <div class="pw-upnext-head" id="pwUpNextHead">Up Next</div>
                  <div class="pw-upnext-title" id="pwUpNextTitle">${esc(w.title)}</div>
                  <div class="pw-upnext-ep" id="pwUpNextEp">Episode</div>
                </div>
                <button class="pw-upnext-x" id="pwUpNextCloseBtn" type="button" aria-label="Dismiss">✕</button>
              </div>
              <div class="pw-upnext-track"><div class="pw-upnext-bar" id="pwUpNextBar"></div></div>
              <div class="pw-upnext-actions">
                <button class="pw-upnext-watch" id="pwUpNextWatchBtn" type="button">Watch Next ›</button>
                <button class="pw-upnext-cancel" id="pwUpNextCancelBtn" type="button">Cancel</button>
              </div>
            </div>

            <div class="pw-hud" id="pwHud">
              <div class="pw-hud-top">
                <div class="pw-hud-top-left">
                  <button class="pw-hud-circle" id="pwBackBtn" type="button" aria-label="Back">${PW_BACK_SVG}</button>
                  <div class="pw-hud-title-wrap">
                    <div class="pw-hud-title" id="pwHudTitle">${esc(w.title)}</div>
                    <div class="pw-hud-meta" id="pwHudMeta">EP ${esc(w.currentEp)}</div>
                  </div>
                </div>
                <div class="pw-hud-top-right">
                  <span class="pw-speed-badge-top" id="pwSpeedBadgeTop" hidden>1×</span>
                  <button class="pw-hud-circle" id="pwSettingsBtn" type="button" aria-label="Player settings" title="Quick settings">${PW_SLIDERS_SVG}</button>
                </div>
              </div>

              <div class="pw-hud-center">
                <button class="pw-hud-circle pw-hud-ep" id="pwHudPrevBtn" type="button" aria-label="Previous episode" title="Previous episode (P)">${PW_PREV_SVG}</button>
                <button class="pw-hud-circle pw-hud-seek" id="pwSeekBackBtn" type="button" aria-label="Back 10 seconds">−10</button>
                <button class="pw-hud-circle pw-hud-play" id="pwPlayBtn" type="button" aria-label="Play">${PW_PLAY_SVG}</button>
                <button class="pw-hud-circle pw-hud-seek" id="pwSeekFwdBtn" type="button" aria-label="Forward 10 seconds">+10</button>
                <button class="pw-hud-circle pw-hud-ep" id="pwHudNextBtn" type="button" aria-label="Next episode" title="Next episode (N)">${PW_NEXT_SVG}</button>
              </div>

              <div class="pw-hud-bottom">
                <div class="pw-scrub-wrap" id="pwScrubWrap" role="slider" aria-label="Seek timeline">
                  <div class="pw-scrub-tooltip" id="pwScrubTooltip" hidden>0:00</div>
                  <div class="pw-scrub-track" id="pwScrubTrack">
                    <div class="pw-scrub-buffered" id="pwScrubBuffered"></div>
                    <div class="pw-scrub-fill" id="pwScrubFill"></div>
                    <div class="pw-scrub-thumb" id="pwScrubThumb"></div>
                  </div>
                </div>
                <div class="pw-time-row">
                  <div class="pw-ctrl-left">
                    <button class="pw-hud-mini" id="pwMuteBtn" type="button" aria-label="Mute" title="Mute (M)">
                      <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.54 8.46a5 5 0 0 1 0 7.07"/><path d="M19.07 4.93a10 10 0 0 1 0 14.14"/></svg>
                    </button>
                    <input class="pw-vol-slider" id="pwVolSlider" type="range" min="0" max="100" value="${Math.round((w.muted ? 0 : w.volume) * 100)}" aria-label="Volume">
                    <span class="pw-time-label" id="pwTimeLabel">0:00 / 0:00</span>
                  </div>
                  <div class="pw-ctrl-right">
                    <button class="pw-hud-pill-btn pw-server-btn" id="pwServerBtn" type="button" title="Switch server">
                      <svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="4" width="18" height="6" rx="1.5"/><rect x="3" y="14" width="18" height="6" rx="1.5"/><circle cx="7" cy="7" r="0.8" fill="currentColor"/><circle cx="7" cy="17" r="0.8" fill="currentColor"/></svg>
                      <span class="pw-greek-mini" id="pwServerBtnLbl">α</span>
                    </button>
                    <button class="pw-hud-pill-btn" id="pwCcBtn" type="button" title="Toggle subtitles (C)">CC</button>
                    <button class="pw-hud-pill-btn pw-fit-btn" id="pwFitBtn" type="button" title="Screen size: Fit (Z)">
                      <svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 8V5a2 2 0 0 1 2-2h3M21 8V5a2 2 0 0 0-2-2h-3M3 16v3a2 2 0 0 0 2 2h3M21 16v3a2 2 0 0 1-2 2h-3"/></svg>
                      <span class="pw-fit-lbl">${esc(getVideoFitLabel(w.videoFit || 'contain'))}</span>
                    </button>
                    <button class="pw-hud-pill-btn pw-speed-btn" id="pwSpeedBtn" type="button" title="Playback speed ([ / ])">${(w.playbackSpeed || 1) === 1 ? '1×' : `${w.playbackSpeed}×`}</button>
                    <button class="pw-hud-next-btn" id="pwBottomNextBtn" type="button" title="Next episode (N)"><span>Next</span><span class="pw-next-ep-txt">EP</span>${PW_NEXT_SVG}</button>
                    <button class="pw-hud-mini pw-pip-btn" id="pwPipBtn" type="button" aria-label="Picture in Picture" title="Picture-in-Picture">
                      <svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="5" width="18" height="14" rx="2"/><rect x="12" y="12" width="6" height="4" rx="0.8" fill="currentColor"/></svg>
                    </button>
                    <button class="pw-hud-circle pw-hud-fs" id="pwFsBtn" type="button" aria-label="Enter fullscreen" title="Fullscreen (F)">${PW_FS_SVG}</button>
                  </div>
                </div>
              </div>

              <div class="pw-server-menu" id="pwServerMenu" hidden>
                <div class="pw-pop-head">
                  <span>Select Server</span>
                  <button type="button" id="pwServerMenuCloseBtn">Close</button>
                </div>
                <div class="pw-smenu-body" id="pwServerMenuBody">
                  <div class="pw-smenu-empty">Loading servers…</div>
                </div>
              </div>

              <div class="pw-sub-menu" id="pwSubMenu" hidden>
                <div class="pw-pop-head">
                  <span>Subtitles &amp; Captions</span>
                  <button type="button" id="pwSubMenuCloseBtn">Close</button>
                </div>
                <div class="pw-pop-body">
                  <div class="pw-pop-row">
                    <span>Captions</span>
                    <button type="button" class="pw-pop-toggle" id="pwSubMenuToggle" aria-pressed="false"><span></span></button>
                  </div>
                  <div class="pw-pop-row" id="pwPopSubTypeRow" ${w.mode === 'dub' ? 'hidden' : ''}>
                    <span>Sub type</span>
                    <select class="pw-pop-select" id="pwPopSubTypeSel" aria-label="Sub type">
                      <option value="auto" ${(w.subType || 'auto') === 'auto' ? 'selected' : ''}>Auto</option>
                      <option value="soft" ${w.subType === 'soft' ? 'selected' : ''}>Soft Sub</option>
                      <option value="hard" ${w.subType === 'hard' ? 'selected' : ''}>Hard Sub</option>
                    </select>
                  </div>
                  <div class="pw-pop-row">
                    <span>Language</span>
                    <select class="pw-pop-select" id="pwPopSubSel" aria-label="Subtitles"><option value="-1">Off</option></select>
                  </div>
                  <div class="pw-pop-row">
                    <span>Size</span>
                    <div class="pw-pop-chips">
                      <button type="button" class="pw-pop-chip ${(w.subSize || 'md') === 'sm' ? 'active' : ''}" data-pw-sub-size="sm">S</button>
                      <button type="button" class="pw-pop-chip ${(w.subSize || 'md') === 'md' ? 'active' : ''}" data-pw-sub-size="md">M</button>
                      <button type="button" class="pw-pop-chip ${(w.subSize || 'md') === 'lg' ? 'active' : ''}" data-pw-sub-size="lg">L</button>
                    </div>
                  </div>
                  <div class="pw-pop-row">
                    <span>Sync</span>
                    <div class="pw-pop-sync">
                      <button type="button" id="pwSubDelayMinus">−0.5s</button>
                      <span id="pwSubDelayVal">0.0s</span>
                      <button type="button" id="pwSubDelayPlus">+0.5s</button>
                    </div>
                  </div>
                </div>
              </div>

              <div class="pw-settings-popover" id="pwSettingsPopover" hidden>
                <div class="pw-pop-head">
                  <span>Player Settings</span>
                  <button type="button" id="pwPopCloseBtn">Close</button>
                </div>
                <div class="pw-pop-body">
                  <div class="pw-pop-row">
                    <span>Audio</span>
                    <select class="pw-pop-select" id="pwPopAudioSel" aria-label="Audio mode">
                      <option value="sub" ${w.mode === 'sub' ? 'selected' : ''}>Subtitled</option>
                      ${d.hasDub ? `<option value="dub" ${w.mode === 'dub' ? 'selected' : ''}>Dubbed</option>` : ''}
                    </select>
                  </div>
                  <div class="pw-pop-row">
                    <span>Quality</span>
                    <div class="pw-pop-chips" id="pwPopQualChips"><span class="pw-pop-muted">—</span></div>
                  </div>
                  <div class="pw-pop-row">
                    <span>Speed</span>
                    <select class="pw-pop-select" id="pwPopSpeedSel" aria-label="Playback speed">
                      <option value="0.5">0.5×</option>
                      <option value="0.75">0.75×</option>
                      <option value="1">1× (Normal)</option>
                      <option value="1.25">1.25×</option>
                      <option value="1.5">1.5×</option>
                      <option value="2">2×</option>
                    </select>
                  </div>
                  <div class="pw-pop-row">
                    <span>Auto-play next</span>
                    <button type="button" class="pw-pop-toggle ${w.autoNext ? 'is-on' : ''}" id="pwAutoNextToggle" aria-pressed="${w.autoNext ? 'true' : 'false'}"><span></span></button>
                  </div>
                </div>
              </div>
            </div>

            <div class="pw-buffer-spinner" id="pwBufferPill" role="status" aria-label="Buffering" hidden>
              <span class="pw-buf-ring"></span>
            </div>

            <div class="player-overlay-msg" id="playerOverlay">
              <div class="pw-buf-ring pw-buf-ring-lg" role="status" aria-label="Loading"></div>
            </div>
          </div>

          <div class="pw-scroll-pane" id="pwScrollPane">
          <div class="pw-body">
            <div class="pw-info-block">
              <h1 class="pw-title">${esc(w.title)}</h1>
              <div class="pw-meta" id="pwMetaLine">${esc(formatPwMetaText())}</div>
            </div>

            <div class="pw-transport">
              <button class="pw-prev-pill" id="prevEpBtn" type="button" aria-label="Previous episode">${PW_PREV_SVG}</button>
              <button class="pw-next-pill" id="nextEpBtn" type="button"><span>Next episode</span>${PW_NEXT_SVG}</button>
            </div>

            <div class="pw-actions">
              <button class="pw-action-btn" id="restartEpBtn" type="button" title="Restart current episode from 0:00">
                <span class="pw-action-icon">${PW_RST_SVG}</span>
                <span class="pw-action-label">Restart</span>
              </button>
              <button class="pw-action-btn ${saved ? 'is-saved' : ''}" id="bookmarkAnimeBtn" type="button" aria-pressed="${saved ? 'true' : 'false'}">
                <span class="pw-action-icon">${saved ? PW_BM_FILLED_SVG : PW_BM_SVG}</span>
                <span class="pw-action-label">${saved ? 'Saved' : 'Save'}</span>
              </button>
              <button class="pw-action-btn" id="downloadEpBtn" type="button">
                <span class="pw-action-icon">${PHI_DL_SVG}</span>
                <span class="pw-action-label">Download</span>
              </button>
              <button class="pw-action-btn ${w.theater ? 'is-active' : ''}" id="theaterBtn" type="button">
                <span class="pw-action-icon">${PW_THEATER_SVG}</span>
                <span class="pw-action-label">${w.theater ? 'Default' : 'Theater'}</span>
              </button>
            </div>

            <div class="pw-ext-bar" id="pwExtBar">
              ${(window.PsiAndroid && typeof window.PsiAndroid.openNativePlayer === 'function') ? `
              <button class="pw-ext-pill pw-ext-native" id="openNativePlayerBtn" type="button" title="Play in Native Media3 ExoPlayer">
                <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="6 4 20 12 6 20 6 4"/></svg>
                <span>Native Player</span>
              </button>` : ''}
              <button class="pw-ext-pill" id="openExternalPlayerBtn" type="button" title="Open in VLC, mpv, MX Player, or another app">
                <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/><polyline points="15 3 21 3 21 9"/><line x1="10" y1="14" x2="21" y2="3"/></svg>
                <span>External Player</span>
              </button>
            </div>

            <div hidden aria-hidden="true" id="pwBackingSelects">
              <select id="audioModeSelect" aria-label="Sub or Dub">
                <option value="sub" ${w.mode === 'sub' ? 'selected' : ''}>Subtitled</option>
                ${d.hasDub ? `<option value="dub" ${w.mode === 'dub' ? 'selected' : ''}>Dubbed</option>` : ''}
              </select>
              <select id="streamServerSelect" aria-label="Server"><option>α</option></select>
              <select id="subTypeSelect" aria-label="Soft sub or Hard sub">
                <option value="auto" ${(w.subType || 'auto') === 'auto' ? 'selected' : ''}>Auto</option>
                <option value="soft" ${w.subType === 'soft' ? 'selected' : ''}>Soft Sub</option>
                <option value="hard" ${w.subType === 'hard' ? 'selected' : ''}>Hard Sub</option>
              </select>
              <select id="streamQualitySelect" aria-label="Quality"><option>Loading...</option></select>
              <select id="autoQualitySelect" aria-label="Auto adaptive quality"><option value="off" selected>Off</option></select>
              <select id="subtitleSelect" aria-label="Subtitles"><option value="-1">Subtitles: Off</option></select>
            </div>

            <section class="pw-ep-strip-section" id="pwEpStripSection" aria-label="Episodes">
              <div class="pw-ep-strip-head">
                <span class="pw-ep-strip-title">Episodes (${w.episodes.length})</span>
                <span class="pw-ep-strip-cur" id="pwEpStripLabel">EP ${esc(w.currentEp)}</span>
              </div>
              ${totalRanges > 1 ? `
              <div class="pw-ep-ranges">
                ${Array.from({ length: totalRanges }, (_, idx) => {
      const first = w.episodes[idx * 50];
      const last = w.episodes[Math.min(w.episodes.length - 1, (idx + 1) * 50 - 1)];
      return `<button class="chip ${idx === w.epRangeIdx ? 'active' : ''}" data-range="${idx}" type="button">${esc(first)}–${esc(last)}</button>`;
    }).join('')}
              </div>` : ''}
              <div class="pw-ep-strip" id="pwEpStrip">
                ${sliceEps.map((ep) => `<button class="pw-ep-pill ${ep === w.currentEp ? 'active' : ''}" data-ep="${esc(ep)}" type="button"><span class="pw-ep-pill-num">Episode ${esc(ep)}</span><span class="pw-ep-pill-state">${ep === w.currentEp ? 'Playing' : 'Watch'}</span></button>`).join('')}
              </div>
            </section>

            <div id="watchSourceDiag"></div>

            ${w.episodes.length > 1 && w.currentEp !== w.episodes[0]
        ? `<div class="pw-extra-row"><button class="btn btn-sm" id="restartSeriesBtn" type="button" title="Start from Episode ${esc(w.episodes[0])}">${PHI_RESET_SVG}<span>Start from Ep ${esc(w.episodes[0])}</span></button></div>`
        : ''}

            <div style="display:none" aria-hidden="true">
              <code id="cliCmdText">${esc(buildPreviewCmd())}</code>
              <button id="copyCliBtn" type="button">Copy</button>
              <button id="launchMpvBtn" type="button">External</button>
            </div>
          </div>

          <div class="detail-panel pw-detail-panel">
            <img src="${esc(phiCoverSrc(d.coverUrl, 'anime', d.malId || '', w.anilistId || '', w.title || ''))}" alt="${esc(w.title)}" onerror="${phiImgErrAttr('anime', d.malId || '', w.anilistId || '', w.title || '')}">
            <div>
              <span class="eyebrow">${esc(d.format || 'TV')} • ${esc(d.status || '')} ${d.averageScore ? `• ★ ${(d.averageScore / 10).toFixed(1)}` : ''}</span>
              <h2 style="margin:6px 0 8px;font-family:var(--font-display)">${esc(w.title)}</h2>
              <div class="phi-summary-wrap">
                <p id="watchSummaryText" class="phi-summary-text ${(d.description || '').length > 220 ? 'is-clamped' : ''}" style="color:var(--text-muted);font-size:13px;line-height:1.6;margin:0">${esc(d.description || '')}</p>
                ${(d.description || '').length > 220 ? `<button class="phi-summary-toggle" id="watchSummaryToggle" type="button" aria-expanded="false"><span>More</span>${PHI_CHEV_SVG}</button>` : ''}
              </div>
              <div class="tag-list">
                ${(d.genres || []).map((g) => `<span class="tag">${esc(g)}</span>`).join('')}
              </div>
              <div class="phi-rel-wrap" id="relationsRow">
                ${renderRelationButtons(d)}
                <div class="btn-row" style="margin-top:10px">
                  <button class="btn btn-sm btn-cyan" id="findMangaMatchBtn" type="button">${PHI_BOOK_SVG}<span>Read Manga / Manhwa Version</span></button>
                </div>
              </div>
              <div id="watchTrackerMount"></div>
            </div>
          </div>
          </div>
        </div>

        <aside class="sidebar-panel pw-sidebar-panel">
          <div class="section-header" style="margin-bottom:0">
            <h2 style="font-size:16px">Episodes (${w.episodes.length})</h2>
            <span class="eyebrow" id="epPlayingLabel">EP ${esc(w.currentEp)}</span>
          </div>
          ${totalRanges > 1 ? `
          <div class="chip-group">
            ${Array.from({ length: totalRanges }, (_, idx) => {
          const first = w.episodes[idx * 50];
          const last = w.episodes[Math.min(w.episodes.length - 1, (idx + 1) * 50 - 1)];
          return `<button class="chip ${idx === w.epRangeIdx ? 'active' : ''}" data-range="${idx}" type="button">${esc(first)}–${esc(last)}</button>`;
        }).join('')}
          </div>` : ''}
          <div class="episode-grid" id="epGrid">
            ${sliceEps.map((ep) => `<button class="ep-btn ${ep === w.currentEp ? 'active' : ''}" data-ep="${esc(ep)}" type="button">${esc(ep)}</button>`).join('')}
          </div>
        </aside>
      </div>
    `;

    // Bind custom HUD & player events
    bindPwPlayerHud();

    // Bind transport & action events
    document.getElementById('prevEpBtn').addEventListener('click', () => stepEpisode(-1));
    document.getElementById('nextEpBtn').addEventListener('click', () => stepEpisode(1));
    document.getElementById('restartEpBtn').addEventListener('click', () => {
      const v = document.getElementById('animeVideo');
      state.watch.resumeTime = 0;
      if (v) {
        v.currentTime = 0;
        v.play().catch(() => { });
      }
      flushActiveProgress(false, true);
      toast('Restarted episode from 0:00');
    });
    document.getElementById('restartSeriesBtn')?.addEventListener('click', () => {
      const firstEp = state.watch.episodes[0] || '1';
      state.watch.epRangeIdx = 0;
      loadAnimeEpisode(firstEp, { resumeTime: 0 });
    });
    document.getElementById('audioModeSelect').addEventListener('change', async (e) => {
      const v = document.getElementById('animeVideo');
      const curPos = v && v.currentTime > 2 ? v.currentTime : (state.watch.resumeTime || 0);
      state.watch.mode = e.target.value;
      syncPwSelectorLabels();
      await loadAnimeEpisode(state.watch.currentEp, { resumeTime: curPos });
    });
    document.getElementById('subTypeSelect')?.addEventListener('change', (e) => {
      const nextType = e.target.value || 'auto';
      state.watch.subType = nextType;
      try { localStorage.setItem('phi_sub_type', nextType); } catch (_) { }
      const data = state.watch.streamData;
      const streams = data?.streams || [];
      if (!streams.length) {
        syncPwSelectorLabels();
        return;
      }
      if (nextType === 'soft' && !streams.some((s) => Boolean(s.isSoftSub))) {
        toast('No soft-sub stream available for this episode — staying on best source');
      } else if (nextType === 'hard' && !streams.some((s) => !s.isSoftSub)) {
        toast('No hard-sub stream available for this episode — staying on best source');
      }
      const nextIdx = pickStreamIdxForSubType(streams, nextType, '');
      const subSel = document.getElementById('subtitleSelect');
      const chosen = streams[nextIdx];
      if (subSel) {
        if (state.watch.mode === 'dub' || (chosen && !chosen.isSoftSub)) {
          subSel.value = '-1';
        } else {
          const prefIdx = pickPreferredSubtitleIndex(data.subtitles || []);
          subSel.value = prefIdx >= 0 ? String(prefIdx) : '-1';
        }
      }
      populateServerAndQualitySelects(streams, nextIdx);
      if (nextIdx !== state.watch.selectedStreamIdx) {
        playSelectedStreamIndex(nextIdx);
      } else if (subSel) {
        applySubtitleSelection(subSel.value);
      }
      syncPwSelectorLabels();
    });
    document.getElementById('streamServerSelect').addEventListener('change', (e) => {
      const serverKey = String(e.target.value || '');
      const streams = state.watch.streamData?.streams || [];
      const curStream = streams[state.watch.selectedStreamIdx];
      const curQ = formatQualityOnly(curStream?.quality || '');
      const onTarget = streams
        .map((s, idx) => ({ s, idx }))
        .filter((x) => getStreamServerKey(x.s) === serverKey);
      if (!onTarget.length) return;
      const exactQ = onTarget.find((x) => !isAutoStreamQuality(x.s?.quality, x.s) && formatQualityOnly(x.s?.quality || '') === curQ);
      const nextIdx = exactQ ? exactQ.idx : pickPreferredFixedEntry(onTarget).idx;
      const chosen = streams[nextIdx];
      const subSel = document.getElementById('subtitleSelect');
      if (subSel && chosen && state.watch.mode !== 'dub') {
        state.watch.subType = chosen.isSoftSub ? 'soft' : 'hard';
        if (!chosen.isSoftSub) {
          subSel.value = '-1';
        } else if (subSel.value === '-1') {
          const prefIdx = pickPreferredSubtitleIndex(state.watch.streamData?.subtitles || []);
          if (prefIdx >= 0) subSel.value = String(prefIdx);
        }
      }
      state.watch.selectedStreamIdx = nextIdx;
      state.watch.preferredServer = serverKey;
      populateServerAndQualitySelects(streams, nextIdx);
      playSelectedStreamIndex(nextIdx);
      syncPwSelectorLabels();
    });
    document.getElementById('streamQualitySelect')?.addEventListener('change', (e) => {
      const idx = Number(e.target.value);
      const streams = state.watch.streamData?.streams || [];
      if (!Number.isNaN(idx) && idx >= 0 && streams[idx]) {
        const chosen = streams[idx];
        const subSel = document.getElementById('subtitleSelect');
        if (subSel && state.watch.mode !== 'dub') {
          if (!chosen.isSoftSub) subSel.value = '-1';
          else if (subSel.value === '-1') {
            const prefIdx = pickPreferredSubtitleIndex(state.watch.streamData?.subtitles || []);
            if (prefIdx >= 0) subSel.value = String(prefIdx);
          }
        }
        state.watch.selectedStreamIdx = idx;
        populateServerAndQualitySelects(streams, idx);
        playSelectedStreamIndex(idx);
        syncPwSelectorLabels();
      }
    });
    document.getElementById('autoQualitySelect')?.addEventListener('change', (e) => {
      const val = String(e.target.value || 'off');
      const streams = state.watch.streamData?.streams || [];
      if (!streams.length) return;
      let nextIdx = -1;
      if (val === 'off') {
        const curSrv = getStreamServerKey(streams[state.watch.selectedStreamIdx]);
        const onSrv = streams
          .map((s, idx) => ({ s, idx }))
          .filter((x) => getStreamServerKey(x.s) === curSrv);
        nextIdx = onSrv.length ? pickPreferredFixedEntry(onSrv).idx : 0;
      } else {
        const parsed = Number(val);
        if (!Number.isNaN(parsed) && streams[parsed]) nextIdx = parsed;
      }
      if (nextIdx >= 0 && streams[nextIdx] && nextIdx !== state.watch.selectedStreamIdx) {
        state.watch.selectedStreamIdx = nextIdx;
        populateServerAndQualitySelects(streams, nextIdx);
        playSelectedStreamIndex(nextIdx);
        syncPwSelectorLabels();
      }
    });
    document.getElementById('subtitleSelect').addEventListener('change', (e) => {
      const val = e.target.value;
      const streams = state.watch.streamData?.streams || [];
      const curStream = streams[state.watch.selectedStreamIdx];
      if (Number(val) >= 0 && state.watch.mode !== 'dub' && curStream && !curStream.isSoftSub) {
        const softIdx = streams.findIndex((s) => Boolean(s.isSoftSub));
        if (softIdx >= 0) {
          state.watch.subType = 'soft';
          try { localStorage.setItem('phi_sub_type', 'soft'); } catch (_) { }
          state.watch.selectedStreamIdx = softIdx;
          populateServerAndQualitySelects(streams, softIdx);
          playSelectedStreamIndex(softIdx);
          syncPwSelectorLabels();
          return;
        }
      }
      applySubtitleSelection(val);
      syncPwSelectorLabels();
    });
    document.getElementById('theaterBtn').addEventListener('click', (e) => {
      state.watch.theater = !state.watch.theater;
      document.getElementById('watchLayout').classList.toggle('theater', state.watch.theater);
      const btn = e.currentTarget;
      btn.classList.toggle('is-active', state.watch.theater);
      const lbl = btn.querySelector('.pw-action-label');
      if (lbl) lbl.textContent = state.watch.theater ? 'Default' : 'Theater';
    });
    document.getElementById('copyCliBtn')?.addEventListener('click', async () => {
      const cmd = document.getElementById('cliCmdText').textContent;
      await navigator.clipboard?.writeText(cmd).catch(() => { });
      toast('Copied stream details');
    });
    document.getElementById('launchMpvBtn')?.addEventListener('click', launchExternalMpv);
    document.getElementById('openNativePlayerBtn')?.addEventListener('click', () => launchNativePlayer(false));
    document.getElementById('openExternalPlayerBtn')?.addEventListener('click', openExternalPlayerPicker);
    document.getElementById('downloadEpBtn').addEventListener('click', downloadCurrentEpisode);
    refreshDownloadButtonState();
    document.getElementById('watchSummaryToggle')?.addEventListener('click', (e) => {
      const btn = e.currentTarget;
      const p = document.getElementById('watchSummaryText');
      if (!p) return;
      const expanded = !p.classList.contains('is-clamped');
      p.classList.toggle('is-clamped', expanded);
      btn.classList.toggle('open', !expanded);
      btn.setAttribute('aria-expanded', !expanded ? 'true' : 'false');
      const sp = btn.querySelector('span');
      if (sp) sp.textContent = expanded ? 'More' : 'Less';
    });
    document.getElementById('bookmarkAnimeBtn').addEventListener('click', async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      try {
        await toggleBookmarkItem({
          key,
          mediaType: 'anime',
          miruroId: w.miruroId,
          anilistId: w.anilistId,
          title: w.title,
          coverUrl: d.coverUrl || '',
          episodeCount: w.episodes.length,
          progressLabel: `EP ${w.currentEp}`,
        });
        const isNowSaved = isBookmarked(key);
        btn.innerHTML = `<span class="pw-action-icon">${isNowSaved ? PW_BM_FILLED_SVG : PW_BM_SVG}</span><span class="pw-action-label">${isNowSaved ? 'Saved' : 'Save'}</span>`;
        btn.classList.toggle('is-saved', isNowSaved);
        btn.setAttribute('aria-pressed', isNowSaved ? 'true' : 'false');
        invalidateRecs('anime');
      } catch (err) {
        toast(`Could not update bookmark: ${err.message}`);
      } finally {
        btn.disabled = false;
      }
    });
    document.getElementById('findMangaMatchBtn').addEventListener('click', () => {
      runOmniSearch(w.title, 'all');
    });
    renderAndBindInlineTracker('watchTrackerMount', {
      key,
      mediaType: 'anime',
      anilistId: w.anilistId || 0,
      malId: Number(d.malId || 0),
      title: w.title,
      coverUrl: d.coverUrl || '',
      totalCount: w.episodes.length || Number(d.episodeCount || 0),
      currentProgress: Number(w.currentEp || 1) || 1,
    });
    root.querySelectorAll('[data-rel-type]').forEach((btn) => {
      btn.addEventListener('click', () => {
        if (btn.classList.contains('is-current')) return;
        const relTitle = btn.dataset.relTitle;
        const relType = btn.dataset.relType;
        const relFormat = String(btn.dataset.relFormat || '').toUpperCase();
        if (relType === 'ANIME') {
          openAnimeWatch({ kind: 'anime', anilistId: Number(btn.dataset.relId), title: relTitle });
        } else if (relFormat === 'NOVEL') {
          openNovelDetail({ id: `al:${btn.dataset.relId}`, anilistId: Number(btn.dataset.relId), source: 'anilist', title: relTitle });
        } else {
          runOmniSearch(relTitle, btn.dataset.relCountry === 'KR' ? 'manhwa' : 'manga');
        }
      });
    });
    // Enable smooth horizontal drag-scrolling on desktop/WebView season & adaptation rails
    root.querySelectorAll('.phi-season-rail').forEach((rail) => {
      let dragActive = false;
      let startX = 0;
      let startScroll = 0;
      let moved = false;
      rail.addEventListener('pointerdown', (e) => {
        if (e.pointerType === 'touch') return;
        dragActive = true;
        moved = false;
        startX = e.clientX;
        startScroll = rail.scrollLeft;
      });
      rail.addEventListener('pointermove', (e) => {
        if (!dragActive) return;
        const dx = e.clientX - startX;
        if (Math.abs(dx) > 4) moved = true;
        rail.scrollLeft = startScroll - dx;
      });
      const endDrag = () => { dragActive = false; };
      rail.addEventListener('pointerup', endDrag);
      rail.addEventListener('pointercancel', endDrag);
      rail.addEventListener('pointerleave', endDrag);
      rail.addEventListener('click', (e) => {
        if (moved) {
          e.preventDefault();
          e.stopPropagation();
          moved = false;
        }
      }, true);
    });
    root.querySelectorAll('[data-range]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.watch.epRangeIdx = Number(btn.dataset.range);
        renderWatchSkeleton();
        if (state.watch.streamData) applyStreamDataToUi(state.watch.streamData);
      });
    });
    root.querySelectorAll('[data-ep]').forEach((btn) => {
      btn.addEventListener('click', () => loadAnimeEpisode(btn.dataset.ep));
    });
    syncPwSelectorLabels();
  }

  function formatSeasonLabel(r) {
    const t = String(r?.title || '');
    const fmt = String(r?.format || '').toUpperCase();
    if (fmt === 'MOVIE') return 'Movie';
    if (fmt === 'OVA') return 'OVA';
    if (fmt === 'SPECIAL') return 'Special';
    const m = t.match(/\b(?:season|s)\s*(\d+)\b/i) || t.match(/\bpart\s*(\d+)\b/i);
    if (m) return /part/i.test(m[0]) ? `Part ${m[1]}` : `Season ${m[1]}`;
    if (Number(r?.seasonNumber || 0) > 0) return `Season ${r.seasonNumber}`;
    const rt = String(r?.relationType || '').toUpperCase();
    if (rt === 'PREQUEL') return 'Previous Season';
    if (rt === 'SEQUEL') return 'Next Season';
    return r?.format || 'Season';
  }

  function formatAdaptationLabel(r) {
    const fmt = String(r?.format || '').toUpperCase();
    const cc = String(r?.countryOfOrigin || '').toUpperCase();
    if (fmt === 'NOVEL') return 'Light Novel';
    if (cc === 'KR') return 'Manhwa';
    if (cc === 'CN') return 'Manhua';
    return 'Manga';
  }

  function renderSeasonCardHtml(r, badge, isCurrent = false) {
    const bg = r.bannerUrl || r.coverUrl || '/phi-card-placeholder.svg';
    const metaParts = [];
    if (r.seasonYear) metaParts.push(String(r.seasonYear));
    if (r.episodeCount) metaParts.push(`${r.episodeCount} ep`);
    else if (r.format && String(r.format).toUpperCase() !== 'TV') metaParts.push(String(r.format));
    if (isCurrent) metaParts.push('Watching');
    return `
      <button class="phi-season-card ${isCurrent ? 'is-current' : ''}" type="button"
        data-rel-id="${r.id}"
        data-rel-type="${esc(r.type || 'ANIME')}"
        data-rel-format="${esc(r.format || '')}"
        data-rel-country="${esc(r.countryOfOrigin || '')}"
        data-rel-title="${esc(r.title)}">
        <img class="phi-season-bg" src="${esc(phiCoverSrc(bg, (r.type || 'ANIME').toUpperCase() === 'ANIME' ? 'anime' : 'manga', r.malId || '', r.id || '', r.title || ''))}" alt="${esc(r.title)}" loading="lazy" decoding="async" onerror="${phiImgErrAttr((r.type || 'ANIME').toUpperCase() === 'ANIME' ? 'anime' : 'manga', r.malId || '', r.id || '', r.title || '')}">
        <span class="phi-season-scrim" aria-hidden="true"></span>
        <span class="phi-season-body">
          <span class="phi-season-badge">${esc(badge)}</span>
          <span class="phi-season-title">${esc(r.title)}</span>
          ${metaParts.length ? `<span class="phi-season-meta">${esc(metaParts.join(' · '))}</span>` : ''}
        </span>
      </button>
    `;
  }

  function renderRelationButtons(detailOrRels) {
    const d = Array.isArray(detailOrRels) ? { relations: detailOrRels } : (detailOrRels || {});
    let seasons = Array.isArray(d.animeSeasons) ? d.animeSeasons.filter((r) => {
      const st = String(r?.status || '').toUpperCase();
      return String(r?.type || '').toUpperCase() === 'ANIME' && st !== 'NOT_YET_RELEASED' && st !== 'CANCELLED';
    }) : [];
    let adaptations = Array.isArray(d.adaptations) ? d.adaptations.filter(Boolean) : [];

    // Fallback if an older cached detail object only has `relations`
    if (!seasons.length && !adaptations.length && Array.isArray(d.relations)) {
      seasons = d.relations.filter((r) => {
        const st = String(r?.status || '').toUpperCase();
        return String(r?.type || '').toUpperCase() === 'ANIME'
          && (r.relationType === 'PREQUEL' || r.relationType === 'SEQUEL')
          && st !== 'NOT_YET_RELEASED' && st !== 'CANCELLED';
      });
      adaptations = d.relations.filter((r) => String(r?.type || '').toUpperCase() === 'MANGA');
    }

    const seasonsHtml = seasons.length ? `
      <div class="phi-season-section">
        <div class="phi-season-rail-head">Seasons (${seasons.length})</div>
        <div class="phi-season-rail">
          ${seasons.map((r) => renderSeasonCardHtml(r, formatSeasonLabel(r), Boolean(r.isCurrent))).join('')}
        </div>
      </div>
    ` : '';

    const adaptHtml = adaptations.length ? `
      <div class="phi-season-section phi-adapt-section">
        <div class="phi-season-rail-head">Adaptation</div>
        <div class="phi-season-rail">
          ${adaptations.map((r) => renderSeasonCardHtml(r, formatAdaptationLabel(r), false)).join('')}
        </div>
      </div>
    ` : '';

    return `${seasonsHtml}${adaptHtml}`;
  }

  function buildPreviewCmd() {
    const w = state.watch;
    const q = w.quality && w.quality !== 'best' ? w.quality : 'Auto HD';
    return `${w.title} · Episode ${w.currentEp} · ${String(w.mode || 'sub').toUpperCase()} · ${q}`;
  }

  function setPlayerOverlay(message, showSpinner = false) {
    const ov = document.getElementById('playerOverlay');
    if (!ov) return;
    if (!message) {
      ov.style.display = 'none';
      return;
    }
    ov.style.display = 'flex';
    ov.innerHTML = `${showSpinner ? '<div class="spinner"></div>' : ''}<p>${esc(message)}</p>`;
  }

  function reportSourceFailureAsync(payload) {
    try {
      fetch('/api/netcompat/source/report-failure', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload || {}),
      }).catch(() => { });
    } catch (_) { }
  }

  function renderNoPlayableSourcesHtml(data, retryBtnId = 'retrySourcesBtn', offlineBtnId = 'emptyOfflineBtn', fgBtnId = 'emptyFgBtn') {
    const unavailable = data?.unavailableSources || [];
    const labels = [...new Set(unavailable.map((u) => u.label || u.category).filter(Boolean))];
    if (!labels.length && data?.primaryLabel) labels.push(data.primaryLabel);
    const hasFgEvidence = unavailable.some((u) => u.category === 'POSSIBLE_FILTERING');
    return `
      <div class="no-sources-box">
        <h3>No playable sources available</h3>
        <p>${esc(data?.emptyMessage || 'All registered sources are currently unavailable on this network. A network restriction, provider outage or connection problem may be responsible.')}</p>
        ${labels.length ? `<div class="no-sources-pills">${labels.slice(0, 5).map((l) => `<span class="fg-badge ${hasFgEvidence && /restriction/i.test(l) ? 'warn' : 'err'}">${esc(l)}</span>`).join('')}</div>` : ''}
        ${data?.primaryReason ? `<p style="font-size:11.5px;color:var(--text-dim)">${esc(data.primaryReason)}</p>` : ''}
        <div class="btn-row" style="justify-content:center;margin-top:8px">
          <button class="btn btn-sm btn-primary" id="${retryBtnId}" type="button">↻ Retry</button>
          <button class="btn btn-sm" id="${offlineBtnId}" type="button">Offline Library</button>
          <button class="btn btn-sm" id="${fgBtnId}" type="button">FortiGuard Diagnostics</button>
        </div>
        ${unavailable.length ? `
          <details class="source-diag-note" style="text-align:left;margin-top:12px">
            <summary>${unavailable.length} unavailable source${unavailable.length === 1 ? '' : 's'} — View diagnostics</summary>
            <ul class="source-diag-list">
              ${unavailable.slice(0, 12).map((u) => `<li><strong>${esc(shortServerName(u.server || u.provider || u.host))}</strong> (${esc(u.label || u.category)}): ${esc(u.reason || 'Unavailable')}</li>`).join('')}
            </ul>
          </details>` : ''}
      </div>
    `;
  }

  function renderWatchSourceDiag(unavailable) {
    const mount = document.getElementById('watchSourceDiag');
    if (!mount) return;
    const list = (unavailable || []).filter(Boolean);
    if (!list.length) {
      mount.innerHTML = '';
      return;
    }
    mount.innerHTML = `
      <details class="source-diag-note">
        <summary>${list.length} unavailable mirror${list.length === 1 ? '' : 's'} hidden from selector — View diagnostics</summary>
        <ul class="source-diag-list">
          ${list.slice(0, 12).map((u) => `<li><strong>${esc(shortServerName(u.server || u.provider || u.host))}</strong> (${esc(u.label || u.category || 'Unavailable')}): ${esc(u.reason || '')}</li>`).join('')}
        </ul>
      </details>
    `;
  }

  function showWatchNoPlayableOverlay(data) {
    stopLoadingCounter();
    const ov = document.getElementById('videoOverlay') || document.getElementById('playerOverlay');
    if (!ov) return;
    ov.style.display = 'flex';
    ov.innerHTML = renderNoPlayableSourcesHtml(data, 'watchRetrySourcesBtn', 'watchOfflineBtn', 'watchFgBtn');
    document.getElementById('watchRetrySourcesBtn')?.addEventListener('click', () => {
      loadAnimeEpisode(state.watch.currentEp, { forceRetry: true, resumeTime: state.watch.resumeTime || 0 });
    });
    document.getElementById('watchOfflineBtn')?.addEventListener('click', () => navigate('downloaded'));
    document.getElementById('watchFgBtn')?.addEventListener('click', () => openFortiGuardModal());
    const serverSelect = document.getElementById('streamServerSelect');
    if (serverSelect) {
      serverSelect.innerHTML = `<option value="">No verified sources</option>`;
      serverSelect.disabled = true;
    }
    renderWatchSourceDiag(data?.unavailableSources || []);
  }

  async function loadAnimeEpisode(ep, opts = {}) {
    const w = state.watch;
    const mySeq = ++w.loadSeq;
    const myRouteSeq = state.routeSeq;
    w.currentEp = String(ep);
    w.resumeTime = Math.max(0, Number(opts.resumeTime || 0));
    w.lastSavedAt = 0;
    w.lastSavedTime = -1;
    w.duration = 0;
    w.triedServers = new Set();
    w.fallbackLocked = false;
    w.playerGen = (w.playerGen || 0) + 1;
    w.bufferStallCount = 0;
    const epIdx = w.episodes.indexOf(w.currentEp);
    if (epIdx >= 0) {
      w.epRangeIdx = Math.floor(epIdx / 50);
    }
    document.querySelectorAll('#epGrid .ep-btn, #pwEpStrip .pw-ep-pill').forEach((b) => {
      const isAct = b.dataset.ep === w.currentEp;
      b.classList.toggle('active', isAct);
      const st = b.querySelector('.pw-ep-pill-state');
      if (st) st.textContent = isAct ? 'Playing' : 'Watch';
    });
    const lbl = document.getElementById('epPlayingLabel');
    if (lbl) lbl.textContent = `EP ${w.currentEp}`;
    const stripLbl = document.getElementById('pwEpStripLabel');
    if (stripLbl) stripLbl.textContent = `EP ${w.currentEp}`;
    const cmdEl = document.getElementById('cliCmdText');
    if (cmdEl) cmdEl.textContent = buildPreviewCmd();
    syncPwSelectorLabels();
    updatePreloadBadge('');
    destroyPlayer(true);
    state.watch.loadingPct = 8;
    startLoadingCounter(opts.forceRetry ? `Retesting sources for Episode ${ep}...` : `Loading Episode ${ep} (${w.mode.toUpperCase()})...`);

    try {
      let data = opts.preloadedData || null;
      if (data) {
        updateLoadingCounter(45, `Opening Episode ${ep}...`);
      } else {
        updateLoadingCounter(18, `Fetching sources for Episode ${ep}...`);
        const qs = new URLSearchParams({
          id: w.miruroId,
          ep: w.currentEp,
          mode: w.mode,
          quality: w.quality,
          title: w.title,
          nth: String(w.searchIndex),
        });
        if (opts.forceRetry) qs.set('forceRetry', '1');
        data = await api(`/api/anime/stream?${qs.toString()}`);
        updateLoadingCounter(52, `Sources ready — preparing player...`);
      }
      if (mySeq !== w.loadSeq || myRouteSeq !== state.routeSeq || state.route !== 'watch') return;
      if (data.mode) w.mode = data.mode;
      w.streamData = data;
      if (data.noPlayableSources || !(data.streams || []).length) {
        syncAudioModeSelect(data);
        showWatchNoPlayableOverlay(data);
        return;
      }
      applyStreamDataToUi(data);

      await recordProgress({
        key: `anime:${w.anilistId || w.miruroId}`,
        mediaType: 'anime',
        miruroId: w.miruroId,
        anilistId: String(w.anilistId || ''),
        title: w.title,
        searchIndex: w.searchIndex || 1,
        coverUrl: w.detail?.coverUrl || '',
        bannerUrl: w.detail?.bannerUrl || '',
        episodeCount: w.episodes.length,
        episode: w.currentEp,
        mode: w.mode,
        quality: w.quality,
        streamServer: w.preferredServer || shortServerName(data.streams?.[w.selectedStreamIdx]?.server || ''),
        playbackTime: Math.floor(w.resumeTime || 0),
        duration: Number(w.duration || 0),
        progressValue: w.currentEp,
        progressLabel: `EP ${w.currentEp}${w.resumeTime > 2 ? ` · ${formatClock(w.resumeTime)}` : ''}`,
      });
      if (mySeq === w.loadSeq && myRouteSeq === state.routeSeq && state.route === 'watch') {
        renderAndBindInlineTracker('watchTrackerMount', {
          key: `anime:${w.anilistId || w.miruroId}`,
          mediaType: 'anime',
          anilistId: w.anilistId || 0,
          malId: Number(w.detail?.malId || 0),
          title: w.title,
          coverUrl: w.detail?.coverUrl || '',
          totalCount: w.episodes.length || Number(w.detail?.episodeCount || 0),
          currentProgress: Number(w.currentEp || 1) || 1,
        });
      }
    } catch (err) {
      stopLoadingCounter();
      const m = err?.message || String(err);
      const isFirewall = /FortiGuard|network firewall/i.test(m);
      const is403 = /HTTP 403/i.test(m) && !isFirewall;
      const restricted = /UnknownHost|ConnectException|SocketTimeout|SSL|FortiGuard|network firewall|restricted/i.test(m);
      setPlayerOverlay(is403
        ? `Access denied by provider (HTTP 403). This was not identified as FortiGuard filtering. Your library and downloaded content remain accessible. (${sanitizeClientDiagText(m)})`
        : (restricted
          ? `Connection restricted or unavailable on this network. Your library and downloaded content remain accessible. (${sanitizeClientDiagText(m)})`
          : `Could not load Episode ${ep}: ${sanitizeClientDiagText(m)}`));
    }
  }

  function shortServerName(name) {
    return String(name || 'server').replace(/^[0-9a-f]{12,}-/i, '');
  }

  function shortSubLabel(label) {
    return String(label || '').replace(/\s*\(-\s*[^)]+\)/g, '').trim();
  }

  function syncAudioModeSelect(data) {
    const audioSelect = document.getElementById('audioModeSelect');
    const epHasDub = typeof data.hasDub === 'boolean'
      ? data.hasDub
      : (data.availableModes || []).includes('dub');
    if (!epHasDub && state.watch.mode === 'dub') {
      state.watch.mode = 'sub';
    }
    if (data.dubFallback) {
      toast(`No dub track available for Episode ${state.watch.currentEp}; switched to Subtitled`);
    }
    if (audioSelect) {
      audioSelect.innerHTML = `<option value="sub" ${state.watch.mode === 'sub' ? 'selected' : ''}>Subtitled</option>`
        + (epHasDub ? `<option value="dub" ${state.watch.mode === 'dub' ? 'selected' : ''}>Dubbed</option>` : '');
      audioSelect.value = state.watch.mode;
    }
    syncPwSelectorLabels();
  }

  function isVerifiedPlayableStream(s) {
    return Boolean(s && s.verifiedPlayable === true && s.verifiedFailed !== true);
  }

  function applyStreamDataToUi(data) {
    syncAudioModeSelect(data);
    const streams = data.streams || [];
    const serverSelect = document.getElementById('streamServerSelect');
    const subSelect = document.getElementById('subtitleSelect');
    const cmdEl = document.getElementById('cliCmdText');
    if (cmdEl) cmdEl.textContent = buildPreviewCmd();

    const verifiedStreams = streams.filter(isVerifiedPlayableStream);
    if (!verifiedStreams.length) {
      data.streams = [];
      data.noPlayableSources = true;
      showWatchNoPlayableOverlay({
        noPlayableSources: true,
        unavailableSources: data.unavailableSources || [],
        primaryLabel: 'Playback resource unavailable',
        primaryReason: 'No playback-verified sources were returned for this episode.',
      });
      return;
    }
    data.streams = verifiedStreams;
    const selIdx = pickStreamIdxForSubType(
      verifiedStreams,
      state.watch.subType || 'auto',
      state.watch.preferredServer,
      data.selected?.proxyUrl
    );
    state.watch.selectedStreamIdx = selIdx;
    state.watch.preferredServer = getStreamServerKey(verifiedStreams[selIdx]);
    populateServerAndQualitySelects(verifiedStreams, selIdx);
    renderWatchSourceDiag(data.unavailableSources || []);

    const subs = data.subtitles || [];
    const activeStream = verifiedStreams[state.watch.selectedStreamIdx];
    const hasHardInStreams = verifiedStreams.some((s) => !s.isSoftSub);
    if (state.watch.mode !== 'dub' && state.watch.subType === 'hard' && !hasHardInStreams && subs.length > 0) {
      state.watch.subType = 'soft';
      try { localStorage.setItem('phi_sub_type', 'soft'); } catch (_) { }
    }
    const isHardActive = state.watch.mode !== 'dub' && Boolean(
      hasHardInStreams && (state.watch.subType === 'hard' || (activeStream && !activeStream.isSoftSub))
    );
    if (subSelect) {
      subSelect.innerHTML = `<option value="-1">Subtitles: Off</option>` +
        subs.map((s, idx) => `<option value="${idx}">${esc(shortSubLabel(s.label || s.language))}</option>`).join('');
      if (state.watch.mode === 'dub' || isHardActive) {
        subSelect.value = '-1';
        subSelect.disabled = isHardActive;
      } else {
        subSelect.disabled = false;
        const prefIdx = pickPreferredSubtitleIndex(subs);
        subSelect.value = prefIdx >= 0 ? String(prefIdx) : '-1';
      }
    }

    playSelectedStreamIndex(state.watch.selectedStreamIdx);
    syncPwSelectorLabels();
    refreshDownloadButtonState();
  }

  function sanitizeClientDiagText(text) {
    return String(text || '')
      .replace(/https?:\/\/[^\s"'<>),;]+/gi, (u) => {
        try {
          const parsed = new URL(u);
          return `${parsed.protocol}//${parsed.host}/<redacted>`;
        } catch (_) {
          return '<redacted-url>';
        }
      })
      .replace(/([?&](?:token|access_token|auth|sig|signature|key|apikey|api_key|secret|password|pass|exp|expires|cookie)=)[^&#\s]+/gi, '$1<redacted>')
      .slice(0, 220);
  }

  function playSelectedStreamIndex(idx) {
    const data = state.watch.streamData;
    if (!data || !data.streams || !data.streams[idx]) return;
    const myLoadSeq = state.watch.loadSeq;
    const myRouteSeq = state.routeSeq;
    const myPlayerGen = (state.watch.playerGen || 0) + 1;
    state.watch.playerGen = myPlayerGen;
    state.watch.fallbackLocked = false;
    state.watch.selectedStreamIdx = idx;
    const stream = data.streams[idx];
    if (!isVerifiedPlayableStream(stream)) {
      const filtered = (data.streams || []).filter(isVerifiedPlayableStream);
      data.streams = filtered;
      if (filtered.length > 0) {
        const srvSel = document.getElementById('streamServerSelect');
        if (srvSel) {
          srvSel.disabled = false;
          srvSel.innerHTML = filtered.map((s, i) => {
            const latTag = s.latencyMs ? ` · ${s.latencyMs}ms` : '';
            return `<option value="${i}">${esc(s.quality)} · ${esc(shortServerName(s.server))} (${esc(s.format.toUpperCase())}${latTag})</option>`;
          }).join('');
          srvSel.value = '0';
        }
        playSelectedStreamIndex(0);
        return;
      }
      data.noPlayableSources = true;
      showWatchNoPlayableOverlay({
        noPlayableSources: true,
        unavailableSources: data.unavailableSources || [],
        primaryLabel: 'Playback resource unavailable',
        primaryReason: 'Rejected source without explicit playback verification.',
      });
      return;
    }
    state.watch.preferredServer = getStreamServerKey(stream);
    const video = document.getElementById('animeVideo');
    if (!video) return;

    if (video.currentTime > 2 && state.watch.resumeTime <= 0) {
      state.watch.resumeTime = video.currentTime;
    }

    destroyPlayer(true);
    setPlayerOverlay('');

    let fallbackTriggeredForGen = false;
    let mediaRecoveryAttempts = 0;
    let networkRecoveryAttempts = 0;
    let lastMediaRecoveryAt = 0;
    let activeHls = null;
    const isStalePlayer = () =>
      myPlayerGen !== state.watch.playerGen
      || myLoadSeq !== state.watch.loadSeq
      || myRouteSeq !== state.routeSeq
      || state.route !== 'watch';

    const initialResumeTarget = Number(state.watch.resumeTime || 0);
    let seekSettled = initialResumeTarget <= 2;
    const hlsHandlesStartPos = stream.format === 'hls' && window.Hls && window.Hls.isSupported();
    const applyResumeSeek = () => {
      if (seekSettled) return;
      const target = Number(state.watch.resumeTime || 0);
      const dur = Number(video.duration || 0);
      if (Number.isFinite(dur) && dur > 0) state.watch.duration = dur;
      if (target > 2 && (!dur || target < dur - 5)) {
        if (Math.abs((video.currentTime || 0) - target) > 4) {
          if (!hlsHandlesStartPos || video.readyState >= 1) {
            try { video.currentTime = target; } catch (_) { }
          }
        } else {
          seekSettled = true;
          state.watch.resumeTime = 0;
        }
      } else {
        seekSettled = true;
        state.watch.resumeTime = 0;
      }
    };

    const clearWaitingState = () => {
      if (state.watch.waitTimer) {
        clearTimeout(state.watch.waitTimer);
        state.watch.waitTimer = null;
      }
      stopLoadingCounter();
      setPlayerOverlay('');
      setBufferSpinner(false);
    };
    const scheduleWaitingPill = () => {
      if (isStalePlayer() || video.paused || video.ended) return;
      if (state.watch.waitTimer) return;
      state.watch.waitTimer = setTimeout(() => {
        state.watch.waitTimer = null;
        if (isStalePlayer() || video.paused || video.ended || video.readyState >= 3) return;
        setBufferSpinner(true);
      }, 380);
    };

    video.onloadedmetadata = applyResumeSeek;
    video.onloadeddata = clearWaitingState;
    video.oncanplay = () => {
      if (!seekSettled && !hlsHandlesStartPos) applyResumeSeek();
      clearWaitingState();
    };
    video.oncanplaythrough = clearWaitingState;
    video.onplaying = () => {
      const target = Number(state.watch.resumeTime || 0);
      if (!seekSettled && target > 2 && Math.abs((video.currentTime || 0) - target) > 6) {
        try { video.currentTime = target; } catch (_) { }
        return;
      }
      seekSettled = true;
      state.watch.resumeTime = 0;
      clearWaitingState();
    };
    video.ontimeupdate = () => {
      const now = Date.now();
      const t = Number(video.currentTime || 0);
      const dur = Number(video.duration || 0);
      if (Number.isFinite(dur) && dur > 0) state.watch.duration = dur;
      const pending = Number(state.watch.resumeTime || 0);
      if (pending > 2) {
        if (Math.abs(t - pending) <= 6) {
          seekSettled = true;
          state.watch.resumeTime = 0;
        } else {
          return;
        }
      }
      if (seekSettled && t > 2 && now - state.watch.lastSavedAt >= 5000 && Math.abs(t - state.watch.lastSavedTime) >= 4) {
        state.watch.lastSavedAt = now;
        state.watch.lastSavedTime = t;
        flushActiveProgress(false);
      }
      if (!video.paused && video.readyState >= 2) {
        stopLoadingCounter();
        setPlayerOverlay('');
        setBufferSpinner(false);
      }
    };
    video.onwaiting = scheduleWaitingPill;
    video.onprogress = () => {
      if (isStalePlayer()) return;
      const pill = document.getElementById('pwBufferPill');
      if (pill && !pill.hidden && video.readyState >= 3) {
        setBufferSpinner(false);
      }
    };
    video.onpause = () => {
      if (Number(state.watch.resumeTime || 0) <= 2 && seekSettled && video.currentTime > 1 && !video.ended) {
        state.watch.lastSavedAt = Date.now();
        state.watch.lastSavedTime = video.currentTime;
        flushActiveProgress(false);
      }
    };
    video.onseeked = () => {
      const pending = Number(state.watch.resumeTime || 0);
      if (pending > 2) {
        if (Math.abs((video.currentTime || 0) - pending) <= 6) {
          seekSettled = true;
          state.watch.resumeTime = 0;
        } else {
          return;
        }
      }
      if (video.currentTime >= 0) {
        state.watch.lastSavedAt = Date.now();
        state.watch.lastSavedTime = video.currentTime;
        flushActiveProgress(false);
      }
    };

    // Clear old <track> nodes, deduplicate overlapping identical cues, and normalize bottom margin
    const normalizeCueTextKey = (txt) => String(txt || '').replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim().toLowerCase();
    const normalizeTrackCues = (trackObj) => {
      if (!trackObj || !trackObj.cues || !trackObj.cues.length) return;
      const seen = [];
      const toRemove = [];
      for (let c = 0; c < trackObj.cues.length; c++) {
        const cue = trackObj.cues[c];
        try {
          if (typeof cue.text === 'string' && cue.text.includes('\n')) {
            const lines = cue.text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
            const hasDialogueDash = lines.some((l) => /^[-–—]/.test(l));
            if (!hasDialogueDash && lines.length >= 2) {
              cue.text = lines.join(' ');
            }
          }
          const key = normalizeCueTextKey(cue.text);
          const sTime = Number(cue.startTime || 0);
          const eTime = Number(cue.endTime || 0);
          if (key) {
            const isDup = seen.some((prev) =>
              prev.key === key && sTime <= prev.e + 0.15 && eTime >= prev.s - 0.15
            );
            if (isDup) {
              toRemove.push(cue);
              continue;
            }
            seen.push({ key, s: sTime, e: eTime });
          }
          cue.snapToLines = true;
          const shellEl = document.getElementById('playerShell');
          const hudOpen = shellEl?.classList.contains('has-hud-open') && !shellEl?.classList.contains('hud-hidden');
          const inFs = document.body.classList.contains('is-pw-fullscreen') || shellEl?.classList.contains('is-pw-fullscreen');
          cue.line = hudOpen ? (inFs ? -4 : -3) : -2;
          cue.position = 50;
          cue.size = 100;
          cue.align = 'center';
        } catch (_) { }
      }
      for (let i = toRemove.length - 1; i >= 0; i--) {
        try { trackObj.removeCue(toRemove[i]); } catch (_) { }
      }
    };

    clearVideoSubtitles(video);
    const subs = data.subtitles || [];
    const isDubMode = state.watch.mode === 'dub';
    const hasHardAvail = (data.streams || []).some((s) => !s.isSoftSub);
    const isSoftActive = !isDubMode && subs.length > 0 && (Boolean(stream.isSoftSub) || !hasHardAvail) && !(hasHardAvail && state.watch.subType === 'hard');
    const preferredSubIdx = pickPreferredSubtitleIndex(subs);
    const subSel = document.getElementById('subtitleSelect');
    const wantedIdx = subSel ? Number(subSel.value) : preferredSubIdx;
    if (isSoftActive) {
      const targetIdx = wantedIdx >= 0 && subs[wantedIdx] ? wantedIdx : preferredSubIdx;
      if (subSel && targetIdx >= 0) {
        subSel.disabled = false;
        subSel.value = String(targetIdx);
      }
      if (targetIdx >= 0) {
        loadCustomSubtitleTrack(targetIdx, { allowFallback: true });
      } else {
        applySubtitleSelection('-1');
      }
    } else {
      applySubtitleSelection('-1');
    }

    // Apply persisted volume/mute/playback speed instead of resetting them on every switch
    try {
      const savedVol = Number.isFinite(Number(state.watch.volume)) ? Number(state.watch.volume) : 1;
      video.volume = savedVol > 0 ? savedVol : 1;
      video.muted = Boolean(state.watch.muted) || savedVol === 0;
      video.playbackRate = Number(state.watch.playbackSpeed || 1);
    } catch (_) { }

    const selectPreferredHlsAudio = (hls) => {
      if (!hls || !hls.audioTracks || !hls.audioTracks.length) return;
      if (hls.audioTracks.length === 1) {
        if (hls.audioTrack !== 0) {
          try { hls.audioTrack = 0; } catch (_) { }
        }
        return;
      }
      const wantDub = state.watch.mode === 'dub';
      let idxFound = hls.audioTracks.findIndex((t) => {
        const meta = `${t.lang || ''} ${t.name || ''}`;
        return wantDub ? /\b(eng|en|english)\b/i.test(meta) : /\b(jpn|ja|japanese)\b/i.test(meta);
      });
      if (idxFound < 0) idxFound = hls.audioTracks.findIndex((t) => Boolean(t.default));
      if (idxFound < 0) idxFound = 0;
      if (hls.audioTrack !== idxFound) {
        try { hls.audioTrack = idxFound; } catch (_) { }
      }
    };

    const serverFailKey = (s) => getStreamServerKey(s);
    const triggerRuntimeAnimeFallback = (reasonText, category = 'API_FAILURE', label = 'Playback failed') => {
      if (isStalePlayer() || fallbackTriggeredForGen || state.watch.fallbackLocked) return;
      fallbackTriggeredForGen = true;
      state.watch.fallbackLocked = true;

      const savedPos = Math.max(Number(video.currentTime || 0), Number(state.watch.resumeTime || 0));
      if (savedPos > 1) {
        state.watch.resumeTime = savedPos;
        try { flushActiveProgress(false); } catch (_) { }
      }

      state.watch.triedServers = state.watch.triedServers || new Set();
      state.watch.triedServers.add(serverFailKey(stream));

      let safeHost = '';
      try { safeHost = stream.directUrl ? new URL(stream.directUrl).host : ''; } catch (_) { }
      const cleanReason = sanitizeClientDiagText(reasonText || 'Stream failed during playback.');

      // Report actual playback failure using host only (never raw signed URL/tokens)
      reportSourceFailureAsync({
        miruroId: state.watch.miruroId,
        ep: state.watch.currentEp,
        mode: state.watch.mode,
        host: safeHost,
        category,
        reason: `${shortServerName(stream.server)} failed during playback: ${cleanReason}`,
      });

      data.unavailableSources = data.unavailableSources || [];
      data.unavailableSources.push({
        provider: stream.provider || '',
        server: stream.server || '',
        host: safeHost,
        category,
        label,
        reason: cleanReason,
      });
      const remaining = (data.streams || []).filter((s) =>
        isVerifiedPlayableStream(s) && !state.watch.triedServers.has(serverFailKey(s))
      );
      data.streams = remaining;
      renderWatchSourceDiag(data.unavailableSources);

      const sel = document.getElementById('streamServerSelect');
      if (remaining.length > 0) {
        const { map: fbMap } = getServerSymbolMap(remaining);
        const fbSym = fbMap.get(getStreamServerKey(remaining[0])) || 'α';
        populateServerAndQualitySelects(remaining, 0);
        toast(`Mirror unavailable — switching to ${fbSym}${savedPos > 2 ? ` at ${formatClock(savedPos)}` : ''}`);
        state.watch.fallbackLocked = false;
        playSelectedStreamIndex(0);
      } else {
        state.watch.fallbackLocked = false;
        showWatchNoPlayableOverlay({
          noPlayableSources: true,
          unavailableSources: data.unavailableSources,
          primaryLabel: label || 'Playback resource unavailable',
          primaryReason: cleanReason || 'All verified mirrors failed during playback.',
          emptyMessage: 'All registered sources are currently unavailable on this network. A network restriction, provider outage or connection problem may be responsible.',
        });
      }
    };

    video.onerror = () => {
      if (isStalePlayer()) return;
      if (stream.format !== 'hls') {
        const mediaErrCode = video.error?.code || 0;
        if (mediaErrCode === 3 || mediaErrCode === 4) {
          triggerRuntimeAnimeFallback('Unsupported media format or decode failure.', 'UNSUPPORTED_FORMAT', 'Unsupported format');
        } else {
          triggerRuntimeAnimeFallback('Media element network error during playback.', 'API_FAILURE', 'Playback failed');
        }
      }
    };

    if (stream.format === 'hls') {
      if (window.Hls && window.Hls.isSupported()) {
        const qStr = String(stream.quality || '').trim();
        const isAutoStream = /^auto\b|^best$/i.test(qStr);
        const wantExplicit1080 = !isAutoStream && /\b1080/i.test(qStr);
        const hls = new window.Hls({
          enableWorker: true,
          lowLatencyMode: false,
          autoStartLoad: false,
          preferManagedMediaSource: false,
          startPosition: initialResumeTarget > 2 ? initialResumeTarget : -1,
          startLevel: -1,
          testBandwidth: false,
          abrEwmaDefaultEstimate: 1200000,
          abrBandWidthFactor: 0.85,
          abrBandWidthUpFactor: 0.45,
          capLevelToPlayerSize: false,
          forceKeyFrameOnDiscontinuity: true,
          stretchShortVideoTrack: false,
          maxFragLookUpTolerance: 0.25,
          maxAudioFramesDrift: 2,
          appendErrorMaxRetry: 5,
          maxBufferLength: 24,
          maxMaxBufferLength: 45,
          maxBufferSize: 45 * 1000 * 1000,
          maxBufferHole: 0.15,
          highBufferWatchdogPeriod: 2,
          nudgeOffset: 0.08,
          nudgeMaxRetry: 8,
          backBufferLength: 15,
          progressive: false,
          enableSoftwareAES: true,
          maxStarvationDelay: 4,
          maxLoadingDelay: 4,
          manifestLoadingTimeOut: 9000,
          manifestLoadingMaxRetry: 3,
          manifestLoadingRetryDelay: 500,
          manifestLoadingMaxRetryTimeout: 3500,
          levelLoadingTimeOut: 9000,
          levelLoadingMaxRetry: 3,
          levelLoadingRetryDelay: 500,
          levelLoadingMaxRetryTimeout: 3500,
          fragLoadingTimeOut: 12000,
          fragLoadingMaxRetry: 4,
          fragLoadingRetryDelay: 600,
          fragLoadingMaxRetryTimeout: 4500,
        });
        activeHls = hls;
        state.hls = hls;
        let firstSegReady = false;
        let fragCountLoaded = 0;
        let startedPlaybackAfterBuffer = false;
        startLoadingCounter('Connecting to video stream...');
        updateLoadingCounter(58, 'Connecting to video stream...');
        hls.on(window.Hls.Events.MEDIA_ATTACHED, () => {
          if (isStalePlayer() || state.hls !== activeHls) return;
          hls.loadSource(stream.proxyUrl);
        });
        hls.attachMedia(video);
        hls.on(window.Hls.Events.MANIFEST_PARSED, (_, parsed) => {
          if (isStalePlayer() || state.hls !== activeHls) return;
          if (parsed?.levels && parsed.levels.length > 1) {
            let pickLv = -1;
            if (!wantExplicit1080) {
              let bestScore = -1;
              parsed.levels.forEach((lv, i) => {
                const h = Number(lv.height || 0);
                if (h >= 360 && h <= 720 && h > bestScore) {
                  bestScore = h;
                  pickLv = i;
                }
              });
            }
            if (pickLv < 0) {
              pickLv = wantExplicit1080
                ? parsed.levels.reduce((best, lv, i, arr) => ((lv.height || 0) >= (arr[best].height || 0) ? i : best), 0)
                : parsed.levels.reduce((best, lv, i, arr) => (((lv.height > 0 ? lv.height : 9999) < (arr[best].height > 0 ? arr[best].height : 9999)) ? i : best), 0);
            }
            hls.startLevel = pickLv;
            hls.currentLevel = pickLv;
            hls.nextLevel = pickLv;
            if (!wantExplicit1080 && Number(parsed.levels[pickLv]?.height || 0) <= 720) {
              hls.autoLevelCapping = pickLv;
            }
          }
          hls.startLoad(initialResumeTarget > 2 ? initialResumeTarget : -1);
          // Prevent hls.js embedded subtitle tracks from stacking duplicate dialogue over our <track> elements
          try { hls.subtitleDisplay = false; hls.subtitleTrack = -1; } catch (_) { }
          updateLoadingCounter(72, 'Manifest ready...');
          selectPreferredHlsAudio(hls);
        });
        hls.on(window.Hls.Events.SUBTITLE_TRACKS_UPDATED, () => {
          if (isStalePlayer() || state.hls !== activeHls) return;
          try { hls.subtitleDisplay = false; hls.subtitleTrack = -1; } catch (_) { }
          const subSelEl = document.getElementById('subtitleSelect');
          if (subSelEl) applySubtitleSelection(subSelEl.value);
        });
        hls.on(window.Hls.Events.FRAG_LOAD_PROGRESS, (_, progData) => {
          if (isStalePlayer() || state.hls !== activeHls) return;
          const loaded = Number(progData?.stats?.loaded || progData?.frag?.stats?.loaded || 0);
          const total = Number(progData?.stats?.total || progData?.frag?.stats?.total || 0);
          const ratio = total > 0 ? Math.min(1, loaded / total) : 0;
          if (!firstSegReady) {
            const pct = Math.round(72 + ratio * 26);
            updateLoadingCounter(pct, 'Buffering...');
          }
        });
        hls.on(window.Hls.Events.FRAG_BUFFERED, () => {
          if (isStalePlayer() || state.hls !== activeHls) return;
          fragCountLoaded++;
          let bufferedAhead = 0;
          try {
            const refT = Math.max(Number(video.currentTime || 0), initialResumeTarget > 2 ? initialResumeTarget : 0);
            for (let i = 0; i < video.buffered.length; i++) {
              if (video.buffered.start(i) <= refT + 0.5 && video.buffered.end(i) > refT) {
                bufferedAhead = video.buffered.end(i) - refT;
                break;
              }
            }
          } catch (_) { }
          if (!firstSegReady && (fragCountLoaded >= 2 || bufferedAhead >= 2.5)) {
            firstSegReady = true;
            updateLoadingCounter(100, '');
            clearWaitingState();
            if (!startedPlaybackAfterBuffer) {
              startedPlaybackAfterBuffer = true;
              video.play().catch(() => { });
            }
          }
        });
        hls.on(window.Hls.Events.AUDIO_TRACKS_UPDATED, () => {
          if (isStalePlayer() || state.hls !== activeHls) return;
          selectPreferredHlsAudio(hls);
        });
        hls.on(window.Hls.Events.ERROR, (_, errData) => {
          if (isStalePlayer() || state.hls !== activeHls) return;
          const details = String(errData?.details || '');
          const httpCode = Number(errData?.response?.code || 0);

          // Non-fatal stalls/interruptions: nudge past tiny decoder gaps instead of freezing on a frame
          if (!errData.fatal) {
            if (/bufferStalled|bufferNudge/i.test(details)) {
              state.watch.bufferStallCount = (state.watch.bufferStallCount || 0) + 1;
              try {
                if (!video.paused && !video.ended && video.buffered && video.buffered.length > 0) {
                  const ct = Number(video.currentTime || 0);
                  for (let bi = 0; bi < video.buffered.length; bi++) {
                    const bs = video.buffered.start(bi);
                    const be = video.buffered.end(bi);
                    if (be > ct + 0.6 && bs > ct - 0.5 && bs <= ct + 0.6) {
                      video.currentTime = Math.max(ct + 0.08, bs + 0.05);
                      break;
                    }
                  }
                }
              } catch (_) { }
            }
            return;
          }

          // Unsupported format / codec errors: fail fast to next verified source
          if (/bufferAddCodecError|manifestIncompatibleCodecsError|manifestParsingError/i.test(details)) {
            triggerRuntimeAnimeFallback(`Unsupported format (${details})`, 'UNSUPPORTED_FORMAT', 'Unsupported format');
            return;
          }

          // Media decoding error: attempt recovery before abandoning source
          if (errData.type === window.Hls.ErrorTypes.MEDIA_ERROR) {
            const now = Date.now();
            if (mediaRecoveryAttempts < 2 && (now - lastMediaRecoveryAt > 1200)) {
              mediaRecoveryAttempts++;
              lastMediaRecoveryAt = now;
              try {
                // Only swap audio codec when error explicitly points to audio codec mismatch (prevents muting AAC audio)
                if (mediaRecoveryAttempts === 2 && /audio/i.test(details) && typeof hls.swapAudioCodec === 'function') {
                  hls.swapAudioCodec();
                }
                hls.recoverMediaError();
                return;
              } catch (_) { }
            }
            triggerRuntimeAnimeFallback(`Media decoding error (${details || 'decode'})`, 'UNSUPPORTED_FORMAT', 'Decoding error');
            return;
          }

          // Network error: distinguish temporary interruption vs provider HTTP rejection (403/404/410/5xx)
          if (errData.type === window.Hls.ErrorTypes.NETWORK_ERROR) {
            const isHardProviderFail = httpCode === 403 || httpCode === 404 || httpCode === 410 || httpCode >= 500;
            if (!isHardProviderFail && networkRecoveryAttempts < 1) {
              networkRecoveryAttempts++;
              const backoffMs = 550;
              setTimeout(() => {
                if (isStalePlayer() || state.hls !== activeHls) return;
                try { hls.startLoad(); } catch (_) {
                  triggerRuntimeAnimeFallback(`Network recovery failed (${details})`, 'TIMEOUT', 'Connection timeout');
                }
              }, backoffMs);
              return;
            }
            const cat = httpCode === 404 || httpCode === 410 ? 'MISSING_CONTENT'
              : (httpCode >= 500 ? 'PROVIDER_DOWN'
                : (httpCode === 403 ? 'HTTP_ERROR' : 'TIMEOUT'));
            const lbl = httpCode === 403 ? 'HTTP 403'
              : (httpCode >= 500 ? 'Provider unavailable'
                : (httpCode === 404 || httpCode === 410 ? 'Resource unavailable' : 'Connection timeout'));
            triggerRuntimeAnimeFallback(httpCode ? `HTTP ${httpCode} (${details})` : (details || 'Network error'), cat, lbl);
            return;
          }

          triggerRuntimeAnimeFallback(details || errData.type || 'Fatal HLS error', 'API_FAILURE', 'Playback failed');
        });
      } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
        video.src = stream.proxyUrl;
        video.onerror = () => {
          if (!isStalePlayer()) triggerRuntimeAnimeFallback('Native HLS playback failed.', 'API_FAILURE', 'Playback failed');
        };
        video.play().catch(() => { });
      } else {
        setPlayerOverlay('HLS playback is unsupported in this browser.');
      }
    } else {
      startLoadingCounter('Loading video file...');
      updateLoadingCounter(60, 'Buffering video...');
      video.src = stream.proxyUrl;
      video.play().catch(() => { });
    }

    video.onended = () => {
      if (isStalePlayer()) return;
      flushActiveProgress(false);
      showUpNextCard(true);
    };
  }

  function parseVttTimestamp(ts) {
    const clean = String(ts || '').trim().replace(',', '.');
    const parts = clean.split(':');
    if (parts.length === 3) {
      return Number(parts[0]) * 3600 + Number(parts[1]) * 60 + Number(parts[2]);
    }
    if (parts.length === 2) {
      return Number(parts[0]) * 60 + Number(parts[1]);
    }
    return NaN;
  }

  function sanitizeSubHtml(raw) {
    const text = String(raw || '').replace(/\r/g, '').trim();
    if (!text) return '';
    // Drop standalone ruby domain watermarks like <ruby><rt>kaa.lt</rt></ruby>
    const lower = text.toLowerCase();
    if (lower.includes('<ruby>') && lower.includes('<rt>') && /^[a-z0-9.-]+\.[a-z]{2,}$/i.test(text.replace(/<[^>]+>/g, '').trim())) {
      return '';
    }
    const stripped = text
      .replace(/<ruby>[\s\S]*?<\/ruby>/gi, '')
      .replace(/<v[^>]*>/gi, '')
      .replace(/<\/v>/gi, '')
      .replace(/<c[^>]*>/gi, '')
      .replace(/<\/c>/gi, '')
      .replace(/<\d{2}:\d{2}[:.]\d{2,3}>/g, '')
      .replace(/\{\\[^}]*\}/g, '');
    const tokens = [];
    const safe = stripped
      .replace(/<(\/?)(i|b|u)>/gi, (_, sl, tag) => {
        const idx = tokens.length;
        tokens.push(`<${sl ? '/' : ''}${tag.toLowerCase()}>`);
        return `__PHITOK${idx}__`;
      });
    let escaped = esc(safe).replace(/\n/g, '<br>');
    tokens.forEach((tok, idx) => {
      escaped = escaped.replace(`__PHITOK${idx}__`, tok);
    });
    return escaped.replace(/^(<br>)+|(<br>)+$/g, '').trim();
  }

  function parseWebVttCues(rawText) {
    const cues = [];
    if (!rawText) return cues;
    let text = String(rawText).replace(/\r\n/g, '\n').replace(/\r/g, '\n');
    if (text.startsWith('\uFEFF')) text = text.slice(1);
    const blocks = text.split(/\n{2,}/);
    const seen = [];
    for (const block of blocks) {
      const trimmed = block.trim();
      if (!trimmed || trimmed.startsWith('WEBVTT') || trimmed.startsWith('NOTE') || trimmed.startsWith('STYLE')) continue;
      const lines = trimmed.split('\n');
      const timeIdx = lines.findIndex((l) => l.includes('-->'));
      if (timeIdx < 0) continue;
      const timeLine = lines[timeIdx];
      const m = timeLine.match(/(\d{1,2}:\d{2}(?::\d{2})?[.,]\d{1,3})\s*-->\s*(\d{1,2}:\d{2}(?::\d{2})?[.,]\d{1,3})/);
      if (!m) continue;
      const start = parseVttTimestamp(m[1]);
      const end = parseVttTimestamp(m[2]);
      if (!Number.isFinite(start) || !Number.isFinite(end) || end <= start) continue;
      const rawBody = lines.slice(timeIdx + 1).join('\n');
      const html = sanitizeSubHtml(rawBody);
      if (!html) continue;
      const normKey = html.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim().toLowerCase();
      if (!normKey) continue;
      const isDup = seen.some((p) => p.k === normKey && start <= p.e + 0.15 && end >= p.s - 0.15);
      if (isDup) continue;
      seen.push({ k: normKey, s: start, e: end });
      cues.push({ start, end, html });
    }
    cues.sort((a, b) => a.start - b.start);
    return cues;
  }

  function renderCustomSubtitleCue(videoEl) {
    const ov = document.getElementById('pwSubtitleOverlay');
    const bub = document.getElementById('pwSubtitleBubble');
    if (!ov || !bub) return;
    const cues = state.watch.subCues || [];
    const mainSub = document.getElementById('subtitleSelect');
    if (!cues.length || !videoEl || (mainSub && (Number(mainSub.value) < 0 || mainSub.disabled))) {
      ov.hidden = true;
      bub.innerHTML = '';
      return;
    }
    const t = Number(videoEl.currentTime || 0) - Number(state.watch.subDelay || 0);
    const active = [];
    for (let i = 0; i < cues.length; i++) {
      const c = cues[i];
      if (c.start > t + 0.01) break;
      if (c.end >= t) active.push(c.html);
    }
    if (!active.length) {
      ov.hidden = true;
      bub.innerHTML = '';
      return;
    }
    const nextHtml = active.join('<br>');
    if (bub.innerHTML !== nextHtml) bub.innerHTML = nextHtml;
    updateTrackCueLinesForHud();
    ov.hidden = false;
  }

  async function loadCustomSubtitleTrack(idx, opts = {}) {
    const subs = state.watch.streamData?.subtitles || [];
    const target = subs[idx];
    const video = document.getElementById('animeVideo');
    const ov = document.getElementById('pwSubtitleOverlay');
    if (!target || !target.proxyUrl) {
      state.watch.subCues = [];
      if (ov) ov.hidden = true;
      return;
    }
    const seq = ++state.watch.subLoadSeq;
    const tried = opts.tried || new Set();
    tried.add(idx);
    try {
      const res = await fetch(target.proxyUrl, { cache: 'no-store' });
      if (seq !== state.watch.subLoadSeq) return;
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const text = await res.text();
      if (seq !== state.watch.subLoadSeq) return;
      const cues = parseWebVttCues(text);
      if (!cues.length) throw new Error('Empty subtitle track');
      state.watch.subCues = cues;
      state.watch.subLastIdx = idx;
      const subSel = document.getElementById('subtitleSelect');
      if (subSel && Number(subSel.value) !== idx) subSel.value = String(idx);
      renderCustomSubtitleCue(video);
      syncPwPopoverState();
    } catch (_) {
      if (seq !== state.watch.subLoadSeq) return;
      if (opts.allowFallback !== false) {
        const nextEng = subs.findIndex((s, i) => !tried.has(i) && /\b(en|eng|english)\b/i.test(`${s?.language || ''} ${s?.label || ''}`));
        if (nextEng >= 0) {
          loadCustomSubtitleTrack(nextEng, { allowFallback: true, tried });
          return;
        }
      }
      state.watch.subCues = [];
      if (ov) ov.hidden = true;
      syncPwPopoverState();
    }
  }

  function applySubtitleSelection(val) {
    const video = document.getElementById('animeVideo');
    const chosen = Number(val);
    if (video && video.textTracks) {
      for (let i = 0; i < video.textTracks.length; i++) {
        try { video.textTracks[i].mode = 'disabled'; } catch (_) { }
      }
    }
    if (Number.isNaN(chosen) || chosen < 0) {
      state.watch.subLoadSeq = (state.watch.subLoadSeq || 0) + 1;
      state.watch.subCues = [];
      const ov = document.getElementById('pwSubtitleOverlay');
      const bub = document.getElementById('pwSubtitleBubble');
      if (bub) bub.innerHTML = '';
      if (ov) ov.hidden = true;
      syncPwPopoverState();
      return;
    }
    loadCustomSubtitleTrack(chosen, { allowFallback: true });
    syncPwPopoverState();
  }

  function stepEpisode(delta) {
    const w = state.watch;
    const idx = w.episodes.indexOf(w.currentEp);
    if (idx < 0) return;
    const next = w.episodes[idx + delta];
    if (next) loadAnimeEpisode(next);
    else toast(delta > 0 ? 'Reached final available episode' : 'Already at first episode');
  }

  function getNativePlayerEnginePref() {
    try { return localStorage.getItem('phi_player_engine') || 'native_1080p'; } catch (_) { return 'native_1080p'; }
  }

  function getNativeDecoderPref() {
    try { return localStorage.getItem('phi_native_decoder') || 'auto'; } catch (_) { return 'auto'; }
  }

  function launchNativePlayer(isAuto = false) {
    if (!(window.PsiAndroid && typeof window.PsiAndroid.openNativePlayer === 'function')) {
      toast('Native player is only available on Android');
      return false;
    }
    const data = state.watch.streamData;
    const stream = data?.streams?.[state.watch.selectedStreamIdx];
    if (!stream) {
      if (!isAuto) toast('Load an episode stream first');
      return false;
    }
    const url = stream.proxyUrl || stream.directUrl || '';
    if (!url) {
      if (!isAuto) toast('Stream URL not available yet');
      return false;
    }
    const video = document.getElementById('animeVideo');
    const curSec = video && Number.isFinite(video.currentTime) && video.currentTime > 1
      ? video.currentTime
      : Number(state.watch.resumeTime || 0);
    if (video) {
      try { video.pause(); } catch (_) { }
    }
    const subs = (data.subtitles || []).map((s) => ({
      url: s.proxyUrl || s.directUrl || '',
      label: s.label || s.language || 'Subtitle',
      language: s.language || 'en',
      isDefault: Boolean(s.isDefault),
    })).filter((s) => Boolean(s.url));
    const idx = state.watch.episodes.indexOf(state.watch.currentEp);
    const args = {
      url,
      title: state.watch.title || 'Phi Player',
      episode: String(state.watch.currentEp || ''),
      quality: String(stream.quality || ''),
      format: String(stream.format || ''),
      referer: stream.referer || '',
      origin: stream.origin || '',
      decoderMode: getNativeDecoderPref(),
      resumeMs: Math.max(0, Math.round(curSec * 1000)),
      hasPrev: idx > 0,
      hasNext: idx >= 0 && idx < state.watch.episodes.length - 1,
      subtitles: subs,
    };
    try {
      const res = JSON.parse(window.PsiAndroid.openNativePlayer(JSON.stringify(args)) || '{}');
      if (res && res.ok === false) {
        if (!isAuto) toast(res.error || 'Could not start native player');
        return false;
      }
      return true;
    } catch (e) {
      if (!isAuto) toast('Could not launch native player');
      return false;
    }
  }

  window.__psiOnNativePlayerResult = (res) => {
    if (!res || typeof res !== 'object') return;
    if (res.decoderMode) {
      try { localStorage.setItem('phi_native_decoder', String(res.decoderMode)); } catch (_) { }
    }
    const posSec = Math.max(0, Number(res.positionMs || 0) / 1000);
    const durSec = Math.max(0, Number(res.durationMs || 0) / 1000);
    const video = document.getElementById('animeVideo');
    if (state.route === 'watch') {
      state.watch.resumeTime = posSec;
      if (durSec > 0) state.watch.duration = durSec;
      if (video && posSec > 0 && Number.isFinite(posSec)) {
        try { video.currentTime = posSec; } catch (_) { }
      }
      const key = makeMediaKey('anime', { miruroId: state.watch.miruroId, anilistId: state.watch.anilistId, title: state.watch.title });
      const payload = {
        key,
        mediaType: 'anime',
        miruroId: state.watch.miruroId || '',
        anilistId: Number(state.watch.anilistId || 0),
        title: state.watch.title || '',
        coverUrl: state.watch.detail?.coverUrl || '',
        episode: String(res.episode || state.watch.currentEp || ''),
        episodeCount: (state.watch.episodes || []).length,
        playbackTime: Math.round(posSec),
        duration: Math.round(durSec),
        progressLabel: `EP ${res.episode || state.watch.currentEp || ''}`,
        updatedAt: Date.now(),
      };
      if (payload.title && payload.playbackTime > 1) {
        recordProgress(payload).catch(() => { });
        const cur = state.library.continueItems || [];
        state.library = {
          ...state.library,
          continueItems: [payload, ...cur.filter((x) => x.key !== payload.key)].slice(0, 60),
        };
      }
      if (res.action === 'next') {
        stepEpisode(1);
      } else if (res.action === 'prev') {
        stepEpisode(-1);
      }
    }
  };

  function launchAndroidExternal(preferredPkg = '') {
    const data = state.watch.streamData;
    const stream = data?.streams?.[state.watch.selectedStreamIdx];
    if (!stream) {
      toast('Load an episode stream first');
      return;
    }
    const video = document.getElementById('animeVideo');
    if (video) { try { video.pause(); } catch (_) { } }
    const sub = (data.subtitles || []).find((s) => s.isDefault) || (data.subtitles || [])[0];
    // Prefer proxyUrl for VLC/generic chooser (works offline & avoids missing Referer header issues).
    const useDirect = (preferredPkg === 'is.xyz.mpv' || preferredPkg.startsWith('com.mxtech.videoplayer.'))
      && stream.directUrl && !String(stream.directUrl).startsWith('/api/downloads/');
    const url = useDirect ? stream.directUrl : (stream.proxyUrl || stream.directUrl || '');
    const subUrl = useDirect ? (sub?.directUrl || sub?.proxyUrl || '') : (sub?.proxyUrl || sub?.directUrl || '');
    const title = `${state.watch.title} Episode ${state.watch.currentEp}`;
    try {
      const res = JSON.parse(window.PsiAndroid.openExternalPlayer(
        url, title, stream.referer || '', stream.origin || '', subUrl, preferredPkg || ''
      ) || '{}');
      if (res && res.ok === false) toast(res.error || 'Could not open external player');
    } catch (e) {
      toast('Could not open external player');
    }
  }

  function openExternalPlayerPicker() {
    const data = state.watch.streamData;
    const stream = data?.streams?.[state.watch.selectedStreamIdx];
    if (!stream) {
      toast('Load an episode stream first');
      return;
    }
    if (!(window.PsiAndroid && typeof window.PsiAndroid.openExternalPlayer === 'function')) {
      launchExternalMpv();
      return;
    }
    let installed = [];
    try {
      installed = JSON.parse(window.PsiAndroid.getInstalledExternalPlayers?.() || '[]') || [];
    } catch (_) {
      installed = [];
    }
    document.getElementById('phiExtPlayerDialog')?.remove();
    const dlg = document.createElement('dialog');
    dlg.id = 'phiExtPlayerDialog';
    dlg.className = 'phi-ext-dialog';
    dlg.innerHTML = `
      <div class="phi-ext-sheet">
        <div class="phi-ext-head">
          <strong>Open in External Player</strong>
          <button type="button" class="icon-btn" id="phiExtCloseBtn" aria-label="Close">×</button>
        </div>
        <div class="phi-ext-list">
          ${installed.map((p) => `
            <button type="button" class="phi-ext-opt" data-pkg="${esc(p.pkg)}">
              <span>${esc(p.label)}</span>
              <small>${esc(p.pkg)}</small>
            </button>
          `).join('')}
          <button type="button" class="phi-ext-opt" data-pkg="">
            <span>Other video player…</span>
            <small>Open Android app chooser</small>
          </button>
        </div>
        ${installed.length === 0 ? `<p class="phi-ext-hint">Tip: Install VLC, mpv, or MX Player for best subtitle &amp; header support.</p>` : ''}
      </div>
    `;
    document.body.appendChild(dlg);
    dlg.querySelector('#phiExtCloseBtn')?.addEventListener('click', () => { dlg.close(); dlg.remove(); });
    dlg.addEventListener('click', (e) => { if (e.target === dlg) { dlg.close(); dlg.remove(); } });
    dlg.querySelectorAll('[data-pkg]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const pkg = btn.getAttribute('data-pkg') || '';
        dlg.close();
        dlg.remove();
        launchAndroidExternal(pkg);
      });
    });
    if (typeof dlg.showModal === 'function') dlg.showModal();
    else dlg.setAttribute('open', '');
  }

  async function launchExternalMpv() {
    if (window.PsiAndroid && typeof window.PsiAndroid.openExternalPlayer === 'function') {
      launchAndroidExternal('is.xyz.mpv');
      return;
    }
    const data = state.watch.streamData;
    const stream = data?.streams?.[state.watch.selectedStreamIdx];
    if (!stream) {
      toast('Load an episode stream first');
      return;
    }
    const sub = (data.subtitles || []).find((s) => s.isDefault) || (data.subtitles || [])[0];
    try {
      await api('/api/anime/launch-external', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          player: 'mpv',
          directUrl: stream.directUrl,
          referer: stream.referer || '',
          origin: stream.origin || '',
          subUrl: sub?.directUrl || '',
          title: `${state.watch.title} Episode ${state.watch.currentEp}`,
        }),
      });
      toast('Launched stream in external MPV');
    } catch (e) {
      toast(e.message);
    }
  }

  // ---------- Manga & Manhwa Detail + Reader ----------
  function formatRelativeTime(ts) {
    const n = Number(ts);
    if (!n || Number.isNaN(n)) return '';
    const diffSec = Math.max(0, Math.floor((Date.now() - n) / 1000));
    if (diffSec < 60) return 'just now';
    const mins = Math.floor(diffSec / 60);
    if (mins < 60) return `${mins}m ago`;
    const hrs = Math.floor(mins / 60);
    if (hrs < 24) return `${hrs}h ago`;
    const days = Math.floor(hrs / 24);
    if (days < 7) return `${days}d ago`;
    const wks = Math.floor(days / 7);
    if (wks < 5) return `${wks}w ago`;
    return `${Math.floor(days / 30)}mo ago`;
  }

  function getUniqueGroups(chapters) {
    const map = new Map();
    for (const c of chapters) {
      const gid = c.scanId || c.group || 'default';
      const gname = c.group || 'Scanlation';
      if (!map.has(gid)) map.set(gid, { id: gid, name: gname, count: 0, pageSum: 0, pageHits: 0, avgPages: 0 });
      const g = map.get(gid);
      g.count++;
      const p = Number(c.pages || 0);
      if (p > 0) {
        g.pageSum += p;
        g.pageHits++;
      }
    }
    for (const g of map.values()) {
      g.avgPages = g.pageHits > 0 ? Math.round(g.pageSum / g.pageHits) : 0;
    }
    return [...map.values()];
  }

  function findSavedChapterIndex(meta, chapters) {
    if (!meta || !chapters || !chapters.length) return -1;
    const chId = String(meta.chapterId || '').trim();
    const chNum = String(meta.chapter || meta.progressValue || '').trim();
    const scanId = String(meta.scanId || '').trim();
    const group = String(meta.group || '').trim().toLowerCase();

    if (chId) {
      const byId = chapters.findIndex((c) => c.id === chId && c.readable !== false);
      if (byId >= 0) return byId;
    }
    const matchesNum = (c) => {
      const cur = String(c.chapter || '').trim();
      if (!chNum) return false;
      if (cur === chNum) return true;
      const a = Number.parseFloat(cur);
      const b = Number.parseFloat(chNum);
      return !Number.isNaN(a) && !Number.isNaN(b) && Math.abs(a - b) < 1e-4;
    };
    if (chNum && (scanId || group)) {
      const byGroup = chapters.findIndex((c) =>
        c.readable !== false && matchesNum(c) && (
          (scanId && c.scanId === scanId)
          || (group && String(c.group || '').trim().toLowerCase() === group)
        )
      );
      if (byGroup >= 0) return byGroup;
    }
    if (chNum) {
      const byNum = chapters.findIndex((c) => c.readable !== false && matchesNum(c));
      if (byNum >= 0) return byNum;
    }
    return -1;
  }

  async function resumeMangaProgress(meta) {
    if (state.route === 'watch' || state.route === 'reader') {
      flushActiveProgress(true);
    }
    const comicId = meta.mangadexId;
    if (!comicId) return;
    state.route = 'manga-detail';
    setNavActive(meta.kind === 'manga' ? 'manga' : 'manhwa');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    state.detailChapterLimit = 120;
    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Resuming "${esc(meta.title)}"...</p></div>`;

    const [detail, chResInit] = await Promise.all([
      api(`/api/manga/detail?id=${encodeURIComponent(comicId)}`),
      api(`/api/manga/chapters?id=${encodeURIComponent(comicId)}&lang=en&order=asc`),
    ]);

    let chRes = chResInit;
    let chapters = chRes.chapters || [];
    let targetIdx = findSavedChapterIndex(meta, chapters);

    if (targetIdx < 0 && (detail.source === 'mangadex' || inferComicSource(comicId) === 'mangadex')) {
      const allRes = await api(`/api/manga/chapters?id=${encodeURIComponent(comicId)}&lang=all&order=asc`).catch(() => null);
      if (allRes && (allRes.chapters || []).length) {
        chRes = allRes;
        chapters = allRes.chapters || [];
        targetIdx = findSavedChapterIndex(meta, chapters);
      }
    }

    state.mangaDetail = detail;
    state.mangaChapters = chapters;
    state.mangaScanlators = chRes.scanlators || getUniqueGroups(chapters);

    if (targetIdx >= 0 && chapters[targetIdx]?.readable) {
      const matched = chapters[targetIdx];
      state.reader.lockGroup = meta.lockGroup !== false;
      state.reader.lockedGroupId = meta.scanId || matched.scanId || matched.group || meta.group || '';
      state.reader.lockedGroupName = meta.group || matched.group || '';
      state.detailGroupFilter = state.reader.lockedGroupId || '';

      await openChapterReader(targetIdx, meta.readerMode || undefined, false, {
        resumePosition: {
          pageIndex: Number(meta.pageIndex || 0),
          scrollY: Number(meta.scrollY || 0),
          scrollRatio: Number(meta.scrollRatio || 0),
          readerMode: meta.readerMode || '',
        },
      });
    } else {
      state.detailGroupFilter = meta.scanId || meta.group || '';
      state.reader.lockedGroupId = '';
      state.reader.lockedGroupName = '';
      renderMangaDetailView(chRes);
      if (meta.chapter) {
        toast(`Saved Ch.${meta.chapter} unavailable; showing all chapters`);
      }
    }
  }

  async function openMangaDetail(id, fallbackMeta = {}) {
    if (state.route === 'watch' || state.route === 'reader') {
      flushActiveProgress(true);
    }
    state.route = 'manga-detail';
    setNavActive(fallbackMeta.kind === 'manga' ? 'manga' : 'manhwa');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    state.detailChapterLimit = 120;
    state.reader.preferredSource = '';
    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading chapters &amp; scanlation groups...</p></div>`;

    const myRouteSeq = ++state.routeSeq;
    const chHintQs = `${fallbackMeta.title ? `&title=${encodeURIComponent(fallbackMeta.title)}` : ''}${fallbackMeta.kind ? `&type=${encodeURIComponent(fallbackMeta.kind)}` : ''}`;
    const [detail, chRes] = await Promise.all([
      api(`/api/manga/detail?id=${encodeURIComponent(id)}`),
      api(`/api/manga/chapters?id=${encodeURIComponent(id)}&lang=en&order=asc${chHintQs}`),
      refreshComicDownloadsQuiet(),
    ]);
    if (myRouteSeq !== state.routeSeq) return;

    state.mangaDetail = detail;
    state.mangaChapters = chRes.chapters || [];
    state.mangaGapMeta = {
      primaryTotal: Number(chRes.primaryTotal || state.mangaChapters.length),
      filledMissingCount: Number(chRes.filledMissingCount || 0),
      filledSources: chRes.filledSources || [],
      checkedAllSources: Boolean(chRes.checkedAllSources),
    };
    state.mangaScanlators = chRes.scanlators || getUniqueGroups(state.mangaChapters);
    state.detailGroupFilter = '';
    state.reader.lockedGroupId = '';
    state.reader.lockedGroupName = '';
    renderMangaDetailView(chRes);
  }

  async function refreshComicDownloadsQuiet() {
    try {
      state.comicDownloads = await api('/api/manga-downloads');
      return state.comicDownloads;
    } catch (_) {
      return state.comicDownloads;
    }
  }

  function buildOfflineJobMap() {
    const map = new Map();
    const jobs = state.comicDownloads?.jobs || [];
    for (const j of jobs) {
      if (j && j.chapterId) map.set(j.chapterId, j);
    }
    return map;
  }

  function findOfflineChapterStatus(chapterId) {
    const jobs = state.comicDownloads?.jobs || [];
    return jobs.find((j) => j.chapterId === chapterId) || null;
  }

  function getLastReadChapterNum(detail) {
    if (!detail) return 0;
    const key = `${detail.mediaType || 'manhwa'}:${detail.mangadexId}`;
    const cont = (state.library?.continueItems || []).find((c) => c.key === key);
    if (cont && (cont.chapter || cont.progressValue)) {
      const n = Number.parseFloat(cont.chapter || cont.progressValue);
      if (!Number.isNaN(n) && n > 0) return n;
    }
    const tr = (state.library?.trackedItems || {})[key];
    if (tr && Number(tr.progress || 0) > 0) return Number(tr.progress);
    const titleLow = String(detail.title || '').trim().toLowerCase();
    if (titleLow) {
      const byTitle = (state.library?.continueItems || []).find((c) => String(c.title || '').trim().toLowerCase() === titleLow && c.mediaType !== 'anime');
      if (byTitle && (byTitle.chapter || byTitle.progressValue)) {
        const n = Number.parseFloat(byTitle.chapter || byTitle.progressValue);
        if (!Number.isNaN(n) && n > 0) return n;
      }
    }
    return 0;
  }

  function buildDownloadModalChapters(sourceChapters, groupFilter, rangeMode, lastReadNum) {
    const readable = (sourceChapters || []).filter((c) => c && c.readable !== false);
    const sorted = [...readable].sort((a, b) => parseChapterNum(a.chapter, 0) - parseChapterNum(b.chapter, 0));
    let filtered = groupFilter ? sorted.filter((c) => (c.scanId || c.group) === groupFilter) : sorted;
    // Deduplicate by chapter number when "All groups" is chosen so we don't download 3 copies of Ch.1
    if (!groupFilter) {
      const groups = getUniqueGroups(sorted);
      const maxGrpCount = groups.reduce((m, g) => Math.max(m, g.count), 0);
      const groupScore = (g) => {
        let s = 0;
        if (maxGrpCount > 0 && g.count >= maxGrpCount * 0.6) s += 100;
        if (g.avgPages >= 4 && g.avgPages <= 45) s += 80;
        else if (g.avgPages > 45 && g.avgPages <= 80) s += 30;
        else if (g.avgPages > 80) s -= 20;
        s += Math.min(20, g.count / 10);
        return s;
      };
      const bestByGrp = new Map(groups.map((g) => [g.id, groupScore(g)]));
      const byNum = new Map();
      for (const c of sorted) {
        const k = String(c.chapter || c.id).trim();
        const gid = c.scanId || c.group || 'default';
        const prev = byNum.get(k);
        if (!prev) {
          byNum.set(k, c);
        } else {
          const prevGid = prev.scanId || prev.group || 'default';
          const curScore = bestByGrp.get(gid) || 0;
          const prevScore = bestByGrp.get(prevGid) || 0;
          if (curScore > prevScore) {
            byNum.set(k, c);
          } else if (curScore === prevScore) {
            const cp = Number(c.pages || 0);
            const pp = Number(prev.pages || 0);
            if (cp >= 4 && (pp < 4 || cp < pp)) byNum.set(k, c);
          }
        }
      }
      filtered = [...byNum.values()].sort((a, b) => parseChapterNum(a.chapter, 0) - parseChapterNum(b.chapter, 0));
    }
    if (rangeMode === 'all') return filtered;
    const unread = filtered.filter((c) => {
      const n = parseChapterNum(c.chapter, -1);
      return lastReadNum > 0 ? n > lastReadNum : true;
    });
    if (rangeMode === 'unread_all') return unread;
    const m = /^unread_(\d+)$/.exec(rangeMode);
    if (m) {
      const count = Number(m[1]);
      return unread.slice(0, count);
    }
    return unread;
  }

  function sourceLabelFor(src) {
    return ({
      atsu: 'Server 1 · Atsu (Multi-Scan)',
      weebcentral: 'Server 2 · WeebCentral',
      mangapill: 'Server 3 · MangaPill',
      mangadex: 'Server 4 · MangaDex',
      mgeko: 'Server 5 · Mgeko',
    })[src] || src;
  }

  const PHI_LINK_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg>';
  const PHI_SYNC_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="23 4 23 10 17 10"/><polyline points="1 20 1 14 7 14"/><path d="M3.51 9a9 9 0 0 1 14.85-3.36L23 10M1 14l4.64 4.36A9 9 0 0 0 20.49 15"/></svg>';
  const PHI_UPLOAD_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 21V9"/><polyline points="7 14 12 9 17 14"/><path d="M5 4h14"/></svg>';
  const PHI_CLOUD_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M18 10h-1.26A8 8 0 1 0 9 20h9a5 5 0 0 0 0-10z"/></svg>';
  const PHI_SPARK_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3l1.9 5.8L20 11l-6.1 2.2L12 19l-1.9-5.8L4 11l6.1-2.2L12 3z"/></svg>';
  const PHI_LIST_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><line x1="8" y1="6" x2="21" y2="6"/><line x1="8" y1="12" x2="21" y2="12"/><line x1="8" y1="18" x2="21" y2="18"/><circle cx="4" cy="6" r="1"/><circle cx="4" cy="12" r="1"/><circle cx="4" cy="18" r="1"/></svg>';
  const PHI_FILTER_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="22 3 2 3 10 12.46 10 19 14 21 14 12.46 22 3"/></svg>';
  const PHI_CHEV_SVG = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="6 9 12 15 18 9"/></svg>';
  const PHI_CHEV_L_SVG = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="15 18 9 12 15 6"/></svg>';
  const PHI_CHEV_R_SVG = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="9 18 15 12 9 6"/></svg>';
  const PHI_MORE_SVG = '<svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor" aria-hidden="true"><circle cx="12" cy="5" r="1.8"/><circle cx="12" cy="12" r="1.8"/><circle cx="12" cy="19" r="1.8"/></svg>';

  const PHI_PLAY_OUTLINE_SVG = '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" aria-hidden="true"><polygon points="8 5 19 12 8 19 8 5"/></svg>';
  const PHI_DL_SVG = '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3v12"/><polyline points="7 10 12 15 17 10"/><path d="M5 20h14"/></svg>';
  const PHI_CHK_SVG = '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="20 6 9 17 4 12"/></svg>';
  const PHI_BOOK_SVG = '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 5.5A2.5 2.5 0 0 1 4.5 3H12v17H4.5A2.5 2.5 0 0 0 2 22V5.5Z"/><path d="M22 5.5A2.5 2.5 0 0 0 19.5 3H12v17h7.5a2.5 2.5 0 0 1 2.5 2.5v-17Z"/></svg>';
  const PHI_TRASH_SVG = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6"/><path d="M14 11v6"/><path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"/></svg>';
  const PHI_CLOSE_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>';
  const PHI_PLAY_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="currentColor" aria-hidden="true"><polygon points="6,4 20,12 6,20"/></svg>';
  const PHI_PAUSE_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="currentColor" aria-hidden="true"><rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/></svg>';
  const PHI_PREV_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="19 20 9 12 19 4 19 20"/><line x1="5" y1="19" x2="5" y2="5"/></svg>';
  const PHI_NEXT_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="5 4 15 12 5 20 5 4"/><line x1="19" y1="5" x2="19" y2="19"/></svg>';
  const PHI_RESET_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><polyline points="3 3 3 8 8 8"/></svg>';
  const PHI_SWAP_SVG = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M7 16V4m0 0L3 8m4-4l4 4"/><path d="M17 8v12m0 0l4-4m-4 4l-4-4"/></svg>';
  const PHI_STAR_SVG = '<svg class="phi-star-filled" viewBox="0 0 24 24" width="15" height="15" fill="currentColor" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round" aria-hidden="true"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>';
  const PHI_STAR_OUTLINE_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" aria-hidden="true"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>';
  const PHI_SUN_SVG = '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32l1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41m11.32-11.32l1.41-1.41"/></svg>';
  const PHI_MOON_SVG = '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>';
  const PHI_HELP_SVG = '<svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg>';
  const PHI_PHONE_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="6" y="2" width="12" height="20" rx="2"/><line x1="12" y1="18" x2="12.01" y2="18"/></svg>';
  const PHI_SD_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 2h9l5 5v13a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z"/><line x1="8" y1="6" x2="8" y2="9"/><line x1="11" y1="6" x2="11" y2="9"/><line x1="14" y1="6" x2="14" y2="9"/></svg>';

  // Lock zoom strictly to manhwa/manga reader mode
  let lastZoomState = null;
  function syncViewportZoom() {
    const isReader = document.body.classList.contains('reader-immersive');
    if (lastZoomState === isReader) return;
    lastZoomState = isReader;
    const vp = document.querySelector('meta[name="viewport"]');
    if (vp) {
      vp.setAttribute('content', isReader
        ? 'width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes, viewport-fit=cover'
        : 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover');
    }
    try {
      window.PsiAndroid?.setZoomEnabled?.(isReader);
    } catch (_) { }
  }
  syncViewportZoom();
  try {
    new MutationObserver(syncViewportZoom).observe(document.body, { attributes: true, attributeFilter: ['class'] });
  } catch (_) { }

  async function openMangaDownloadModal(detail, initialChapters = []) {
    if (!mangaDownloadDialog || !mangaDownloadBody || !detail) return;
    const titleEl = document.getElementById('dlModalTitle');
    if (titleEl) titleEl.textContent = `Save ${detail.mediaType === 'manga' ? 'manga' : 'manhwa'}`;
    mangaDownloadBody.innerHTML = `<div class="loading-screen" style="padding:28px"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Checking storage &amp; chapter sources...</p></div>`;
    if (!mangaDownloadDialog.open) mangaDownloadDialog.showModal();

    const [storageRes] = await Promise.all([
      api('/api/storage/info').catch(() => ({ volumes: [{ id: 'internal', label: 'Internal Storage', freeBytes: 0, totalBytes: 0, removable: false, available: true }], defaultStorageId: 'internal', wifiOnly: false, isWifi: true })),
      refreshComicDownloadsQuiet(),
    ]);

    const volumes = storageRes.volumes || [];
    const hasSd = volumes.some((v) => v.removable);
    const modalState = {
      source: detail.source || inferComicSource(detail.mangadexId) || 'atsu',
      searchQuery: detail.title || '',
      matches: [{ mangadexId: detail.mangadexId, title: detail.title, source: detail.source || 'atsu' }],
      selectedComicId: detail.mangadexId || '',
      chapters: (initialChapters || []).map((c) => ({ ...c, source: detail.source || inferComicSource(detail.mangadexId, c.id) || 'atsu' })),
      groupFilter: state.detailGroupFilter || '',
      rangeMode: 'unread_10',
      customCount: '10',
      moreOpen: true,
      storageId: storageRes.defaultStorageId || volumes[0]?.id || 'internal',
      wifiOnly: Boolean(storageRes.wifiOnly),
      dataSaver: Boolean(state.reader.dataSaver),
      loadingSource: false,
      lastReadNum: getLastReadChapterNum(detail),
    };

    const loadSourceMatchesAndChapters = async (src, qOverride = '', autoPickFirst = true) => {
      modalState.loadingSource = true;
      modalState.source = src;
      renderDlSheet();
      try {
        if (src === (detail.source || inferComicSource(detail.mangadexId)) && !qOverride && initialChapters.length) {
          modalState.matches = [{ mangadexId: detail.mangadexId, title: detail.title, source: src }];
          modalState.selectedComicId = detail.mangadexId;
          modalState.chapters = initialChapters.map((c) => ({ ...c, source: src }));
          modalState.groupFilter = state.detailGroupFilter || '';
        } else {
          const query = (qOverride || modalState.searchQuery || detail.title || '').trim();
          modalState.searchQuery = query;
          const browse = await api(`/api/manga/browse?source=${encodeURIComponent(src)}&type=all&q=${encodeURIComponent(query)}&limit=10`);
          const items = browse.items || [];
          modalState.matches = items;
          if (autoPickFirst && items.length) {
            modalState.selectedComicId = items[0].mangadexId;
            const chData = await api(`/api/manga/chapters?id=${encodeURIComponent(items[0].mangadexId)}&lang=en&order=asc`);
            modalState.chapters = (chData.chapters || []).map((c) => ({ ...c, source: src }));
          } else if (!items.length) {
            modalState.selectedComicId = '';
            modalState.chapters = [];
          }
          modalState.groupFilter = '';
        }
      } catch (err) {
        toast(`Source error: ${err.message}`);
        modalState.chapters = [];
      } finally {
        modalState.loadingSource = false;
        renderDlSheet();
      }
    };

    const loadChaptersForComicId = async (cid) => {
      modalState.loadingSource = true;
      modalState.selectedComicId = cid;
      renderDlSheet();
      try {
        const chData = await api(`/api/manga/chapters?id=${encodeURIComponent(cid)}&lang=en&order=asc`);
        modalState.chapters = (chData.chapters || []).map((c) => ({ ...c, source: modalState.source }));
        modalState.groupFilter = '';
      } catch (err) {
        toast(`Could not load chapters: ${err.message}`);
        modalState.chapters = [];
      } finally {
        modalState.loadingSource = false;
        renderDlSheet();
      }
    };

    const renderDlSheet = () => {
      const groups = getUniqueGroups(modalState.chapters);
      const picked = buildDownloadModalChapters(modalState.chapters, modalState.groupFilter, modalState.rangeMode, modalState.lastReadNum);
      const offlineMap = buildOfflineJobMap();
      const alreadyDone = picked.filter((c) => offlineMap.get(c.id)?.status === 'completed').length;
      const toDownload = picked.length - alreadyDone;
      const estMbPerCh = modalState.dataSaver && modalState.source === 'mangadex' ? 1.8 : 4.2;
      const estTotalMb = Math.max(0, toDownload * estMbPerCh);
      const firstCh = picked[0]?.chapter;
      const lastCh = picked[picked.length - 1]?.chapter;
      const rangeSummary = picked.length
        ? `Ch.${esc(firstCh)}${picked.length > 1 ? ` – Ch.${esc(lastCh)}` : ''} · <strong>${toDownload} new</strong>${alreadyDone ? ` (${alreadyDone} saved)` : ''}`
        : `No matching unread chapters found`;

      const readableGroups = getUniqueGroups(modalState.chapters.filter((c) => c.readable));
      const maxGroupReadableCount = readableGroups.length
        ? Math.max(...readableGroups.map((g) => g.count))
        : modalState.chapters.filter((c) => c.readable).length;
      const totalReadableCount = maxGroupReadableCount;
      const unreadAllCount = buildDownloadModalChapters(modalState.chapters, modalState.groupFilter, 'unread_all', modalState.lastReadNum).length;
      const isWholeMode = modalState.rangeMode === 'all';
      const isUnreadAllMode = modalState.rangeMode === 'unread_all';
      const isCountMode = !isWholeMode && !isUnreadAllMode;
      const activeGroupObj = groups.find((g) => g.id === modalState.groupFilter);
      const countNum = String(modalState.customCount || '10');

      mangaDownloadBody.innerHTML = `
        <div class="m3-save-sheet">
          <div class="m3-save-subtitle">${esc(detail.title || '')}</div>

          <div class="m3-radio-list" role="radiogroup" aria-label="Chapters to download">
            <button class="m3-radio-row ${isWholeMode ? 'active' : ''}" type="button" data-dl-radio="all" role="radio" aria-checked="${isWholeMode}">
              <span class="m3-radio-dot" aria-hidden="true"></span>
              <span class="m3-radio-text">
                <strong>The whole ${detail.mediaType === 'manga' ? 'manga' : 'manhwa'}</strong>
                <small>${totalReadableCount} chapters</small>
              </span>
            </button>

            <button class="m3-radio-row ${isUnreadAllMode ? 'active' : ''}" type="button" data-dl-radio="unread_all" role="radio" aria-checked="${isUnreadAllMode}">
              <span class="m3-radio-dot" aria-hidden="true"></span>
              <span class="m3-radio-text">
                <strong>All unread${activeGroupObj ? ` (${esc(activeGroupObj.name)})` : ' chapters'}</strong>
                <small>${unreadAllCount} chapters${modalState.lastReadNum > 0 ? ` after Ch.${esc(modalState.lastReadNum)}` : ''}</small>
              </span>
            </button>

            <div class="m3-radio-row ${isCountMode ? 'active' : ''}" data-dl-radio="unread_${esc(countNum)}" role="radio" aria-checked="${isCountMode}" tabindex="0">
              <span class="m3-radio-dot" aria-hidden="true"></span>
              <span class="m3-radio-text">
                <strong>Next ${esc(countNum)} unread chapter${countNum === '1' ? '' : 's'}</strong>
                <small>${activeGroupObj ? esc(activeGroupObj.name) : 'Auto-deduplicated'}</small>
              </span>
              <select class="m3-inline-count" id="dlRangeSelect" aria-label="Chapters count">
                ${['1', '5', '10', '20', '30', '50', '100'].map((n) => `<option value="unread_${n}" ${modalState.rangeMode === `unread_${n}` || (isCountMode && countNum === n) ? 'selected' : ''}>${n}</option>`).join('')}
              </select>
            </div>
          </div>

          <div class="m3-save-hint">
            <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><line x1="12" y1="8" x2="12" y2="12"/><line x1="12" y1="16" x2="12.01" y2="16"/></svg>
            <span>${modalState.loadingSource ? 'Loading chapters from source...' : rangeSummary}${toDownload > 0 ? ` · ~${estTotalMb >= 1024 ? `${(estTotalMb / 1024).toFixed(1)} GB` : `${Math.round(estTotalMb)} MB`}` : ''}</span>
          </div>

          <label class="m3-switch-row">
            <span>Wi-Fi only${storageRes.isWifi === false ? ' (on mobile data)' : ''}</span>
            <input id="dlWifiOnlyChk" type="checkbox" ${modalState.wifiOnly ? 'checked' : ''}>
            <span class="m3-switch-track" aria-hidden="true"></span>
          </label>

          <label class="m3-switch-row">
            <span>Data Saver (smaller images)</span>
            <input id="dlDataSaverChk" type="checkbox" ${modalState.dataSaver ? 'checked' : ''}>
            <span class="m3-switch-track" aria-hidden="true"></span>
          </label>

          <button class="m3-more-toggle" type="button" id="dlMoreOptionsBtn" aria-expanded="${modalState.moreOpen}">
            <span>More options</span>
            <span class="m3-chevron ${modalState.moreOpen ? 'open' : ''}">${PHI_CHEV_SVG}</span>
          </button>

          ${modalState.moreOpen ? `
          <div class="m3-more-body">
            <div class="dl-field">
              <label>Destination directory</label>
              <div class="m3-select-box">
                <select id="dlStorageSelect" aria-label="Destination directory">
                  ${volumes.map((v) => `<option value="${esc(v.id)}" ${modalState.storageId === v.id ? 'selected' : ''} ${v.available === false ? 'disabled' : ''}>${esc(v.label)}${v.freeBytes > 0 ? ` (${formatBytes(v.freeBytes)} free)` : ''}</option>`).join('')}
                  ${!hasSd ? `<option value="" disabled>SD card (Not detected)</option>` : ''}
                </select>
              </div>
            </div>

            <div class="dl-field">
              <label>Manhwa / Manga source</label>
              <div class="m3-select-box">
                <select id="dlSourceSelect" aria-label="Download Source">
                  ${['atsu', 'weebcentral', 'mangapill', 'mangadex', 'mgeko'].map((s) => `<option value="${s}" ${modalState.source === s ? 'selected' : ''}>${esc(sourceLabelFor(s))}</option>`).join('')}
                </select>
              </div>
              ${modalState.source !== (detail.source || inferComicSource(detail.mangadexId)) ? `
              <div class="dl-source-row" style="margin-top:6px">
                <input id="dlAltSearchInput" type="search" value="${esc(modalState.searchQuery)}" placeholder="Search title on ${esc(modalState.source)}...">
                <button class="btn btn-sm" id="dlAltSearchBtn" type="button">Find</button>
              </div>
              ${modalState.matches.length ? `
              <div class="m3-select-box" style="margin-top:6px">
                <select id="dlAltMatchSelect" aria-label="Matched Series">
                  ${modalState.matches.map((m) => `<option value="${esc(m.mangadexId)}" ${modalState.selectedComicId === m.mangadexId ? 'selected' : ''}>${esc(m.title)}</option>`).join('')}
                </select>
              </div>` : ''}` : ''}
            </div>

            ${groups.length > 1 ? `
            <div class="dl-field">
              <label>Scanlation group</label>
              <div class="m3-select-box">
                <select id="dlGroupSelect" aria-label="Scanlation Group">
                  <option value="" ${!modalState.groupFilter ? 'selected' : ''}>Auto (fastest stitched group)</option>
                  ${groups.map((g) => `<option value="${esc(g.id)}" ${modalState.groupFilter === g.id ? 'selected' : ''}>${esc(g.name)} (${g.count} ch${g.avgPages > 1 ? ` · ~${g.avgPages}p/ch` : ''})</option>`).join('')}
                </select>
              </div>
            </div>` : ''}
          </div>` : ''}

          <div class="m3-dialog-actions">
            <button class="m3-text-btn" id="dlOpenOfflineTabBtn" type="button">Queue</button>
            <button class="m3-text-btn" id="dlCancelBtn" type="button">Cancel</button>
            <button class="m3-text-btn m3-text-primary" id="dlConfirmBtn" type="button" ${modalState.loadingSource || toDownload <= 0 ? 'disabled' : ''}>
              Save${toDownload > 0 ? ` (${toDownload})` : ''}
            </button>
          </div>
        </div>
      `;

      mangaDownloadBody.querySelectorAll('[data-dl-radio]').forEach((row) => {
        row.addEventListener('click', (e) => {
          if (e.target.closest('select')) return;
          const mode = row.dataset.dlRadio;
          modalState.rangeMode = mode;
          renderDlSheet();
        });
      });
      document.getElementById('dlMoreOptionsBtn')?.addEventListener('click', () => {
        modalState.moreOpen = !modalState.moreOpen;
        renderDlSheet();
      });
      document.getElementById('dlStorageSelect')?.addEventListener('change', (e) => {
        if (e.target.value) {
          modalState.storageId = e.target.value;
          renderDlSheet();
        }
      });
      document.getElementById('dlCancelBtn')?.addEventListener('click', () => {
        mangaDownloadDialog.close();
      });
      document.getElementById('dlSourceSelect')?.addEventListener('change', (e) => {
        loadSourceMatchesAndChapters(e.target.value, '', true);
      });
      document.getElementById('dlAltSearchBtn')?.addEventListener('click', () => {
        const q = document.getElementById('dlAltSearchInput')?.value || detail.title;
        loadSourceMatchesAndChapters(modalState.source, q, true);
      });
      document.getElementById('dlAltMatchSelect')?.addEventListener('change', (e) => {
        loadChaptersForComicId(e.target.value);
      });
      document.getElementById('dlGroupSelect')?.addEventListener('change', (e) => {
        modalState.groupFilter = e.target.value;
        renderDlSheet();
      });
      document.getElementById('dlRangeSelect')?.addEventListener('change', (e) => {
        modalState.rangeMode = e.target.value;
        modalState.customCount = String(e.target.value).replace('unread_', '');
        renderDlSheet();
      });
      document.getElementById('dlWifiOnlyChk')?.addEventListener('change', (e) => {
        modalState.wifiOnly = e.target.checked;
      });
      document.getElementById('dlDataSaverChk')?.addEventListener('change', (e) => {
        modalState.dataSaver = e.target.checked;
        renderDlSheet();
      });
      document.getElementById('dlOpenOfflineTabBtn')?.addEventListener('click', () => {
        mangaDownloadDialog.close();
        navigate('downloaded');
      });
      document.getElementById('dlConfirmBtn')?.addEventListener('click', async (e) => {
        const btn = e.currentTarget;
        btn.disabled = true;
        btn.textContent = 'Queuing...';
        try {
          const payload = {
            seriesKey: `${detail.mediaType || 'manhwa'}:${detail.mangadexId}`,
            mangadexId: detail.mangadexId || modalState.selectedComicId,
            title: detail.title,
            mediaType: detail.mediaType || 'manhwa',
            coverUrl: detail.coverUrl || '',
            source: modalState.source,
            storageId: modalState.storageId,
            wifiOnly: modalState.wifiOnly,
            dataSaver: modalState.dataSaver,
            chapters: picked.map((c) => ({
              id: c.id,
              chapter: c.chapter || '',
              title: c.title || '',
              group: c.group || '',
              pages: Number(c.pages || 0),
              source: inferComicSource(modalState.selectedComicId, c.id) || c.source || modalState.source,
            })),
          };
          const res = await api('/api/manga-downloads/enqueue', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload),
          });
          state.comicDownloads = res.summary || state.comicDownloads;
          mangaDownloadDialog.close();
          toast(`Queued ${res.added || 0} chapter${res.added === 1 ? '' : 's'} to ${res.storageLabel || 'storage'}${res.skipped ? ` (${res.skipped} skipped)` : ''}`);
          if (state.route === 'manga-detail') renderMangaDetailView({});
        } catch (err) {
          toast(`Download error: ${err.message}`);
          btn.disabled = false;
          renderDlSheet();
        }
      });
    };

    renderDlSheet();
  }

  async function quickDownloadSingleChapter(detail, ch) {
    if (!detail || !ch || !ch.readable) return;
    try {
      const source = inferComicSource(detail.mangadexId, ch.id) || ch.source || detail.source || 'atsu';
      const res = await api('/api/manga-downloads/enqueue', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          seriesKey: `${detail.mediaType || 'manhwa'}:${detail.mangadexId}`,
          mangadexId: detail.mangadexId,
          title: detail.title,
          mediaType: detail.mediaType || 'manhwa',
          coverUrl: detail.coverUrl || '',
          source,
          chapters: [{
            id: ch.id,
            chapter: ch.chapter || '',
            title: ch.title || '',
            group: ch.group || '',
            pages: Number(ch.pages || 0),
            source,
          }],
        }),
      });
      state.comicDownloads = res.summary || state.comicDownloads;
      toast(`Queued Ch.${ch.chapter || '?'} to ${res.storageLabel || 'storage'}`);
      if (state.route === 'manga-detail') renderMangaDetailView({});
    } catch (err) {
      toast(`Download error: ${err.message}`);
    }
  }

  async function openOfflineComicSeries(series, specificChapterId = '') {
    if (!series) return;
    const chList = (series.chapters || [])
      .filter((c) => c.status === 'completed')
      .map((c) => ({
        id: c.chapterId,
        chapter: c.chapter || '',
        title: c.chapterTitle || '',
        group: c.group || 'Offline',
        source: c.source || series.source || 'atsu',
        pages: Number(c.donePages || c.totalPages || 0),
        readable: true,
        offline: true,
        createdAt: c.completedAt || 0,
      }))
      .sort((a, b) => parseChapterNum(a.chapter, 0) - parseChapterNum(b.chapter, 0));
    if (!chList.length) {
      toast('No completed offline chapters available yet');
      return;
    }
    state.mangaDetail = {
      mangadexId: series.mangadexId || series.seriesKey.replace(/^[^:]+:/, ''),
      mediaType: series.mediaType || 'manhwa',
      source: series.source || 'atsu',
      title: series.title || 'Offline Comic',
      coverUrl: series.localCoverUrl || series.coverUrl || '',
      lastChapter: chList[chList.length - 1]?.chapter || String(chList.length),
      description: 'Reading from local offline storage.',
      authors: [],
      genres: [],
    };
    state.mangaChapters = chList;
    state.mangaScanlators = getUniqueGroups(chList);
    state.reader.lockedGroupId = '';
    state.reader.lockedGroupName = '';

    let targetIdx = 0;
    let resumePosition = null;
    const cont = (state.library.continueItems || []).find((c) => c.key === series.seriesKey || (series.mangadexId && c.mangadexId === series.mangadexId));
    if (specificChapterId) {
      const f = chList.findIndex((c) => c.id === specificChapterId);
      if (f >= 0) targetIdx = f;
      if (cont && chList[targetIdx] && (cont.chapterId === chList[targetIdx].id || String(cont.chapter) === String(chList[targetIdx].chapter))) {
        resumePosition = {
          readerMode: cont.readerMode || '',
          pageIndex: Number(cont.pageIndex || 0),
          scrollY: Number(cont.scrollY || 0),
          scrollRatio: Number(cont.scrollRatio || 0),
        };
      }
    } else if (cont) {
      const f = findSavedChapterIndex(cont, chList);
      if (f >= 0) {
        targetIdx = f;
        resumePosition = {
          readerMode: cont.readerMode || '',
          pageIndex: Number(cont.pageIndex || 0),
          scrollY: Number(cont.scrollY || 0),
          scrollRatio: Number(cont.scrollRatio || 0),
        };
      }
    }
    const mode = state.mangaDetail.mediaType === 'manga' ? 'single' : 'strip';
    await openChapterReader(targetIdx, mode, false, { preferOffline: true, resumePosition });
  }

  async function renderMangaDetailView(chRes) {
    state.route = 'manga-detail';
    destroyPlayer();
    topbar.classList.remove('reader-hidden');
    const d = state.mangaDetail;
    const allChapters = state.mangaChapters;
    const groups = getUniqueGroups(allChapters);
    const chapters = state.detailGroupFilter
      ? allChapters.filter((c) => (c.scanId || c.group) === state.detailGroupFilter)
      : allChapters;
    const hosted = chapters.filter((c) => c.readable);
    const key = `${d.mediaType}:${d.mangadexId}`;
    const saved = isBookmarked(key);
    const defaultMode = d.mediaType === 'manhwa' || d.mediaType === 'manhua' ? 'strip' : 'single';
    const contEntry = (state.library.continueItems || []).find((c) => c.key === key);
    const resumeIdx = contEntry ? findSavedChapterIndex(contEntry, allChapters) : -1;
    const resumeCh = resumeIdx >= 0 ? allChapters[resumeIdx] : null;
    const visibleChapters = chapters.slice(0, state.detailChapterLimit);
    const remainingChapters = Math.max(0, chapters.length - visibleChapters.length);
    const chIndexMap = new Map();
    for (let i = 0; i < allChapters.length; i++) chIndexMap.set(allChapters[i], i);
    const offlineMap = buildOfflineJobMap();

    const adapt = d.animeAdaptation;
    const adaptBtnHtml = adapt
      ? (adapt.status === 'NOT_YET_RELEASED'
        ? `<span class="tag" style="padding:9px 14px;border-color:rgba(251,191,36,0.35);color:var(--amber)">Anime Announced (${esc(adapt.format || 'TV')} · Not Yet Released)</span>`
        : `<button class="btn btn-cyan" id="checkAnimeAdaptBtn" type="button">▶ Watch Anime (${esc(adapt.format || 'TV')})</button>`)
      : `<span class="tag" style="padding:9px 14px">No Anime Adaptation</span>`;

    const sourceLabel = ({ atsu: 'Server 1 (Atsu)', weebcentral: 'Server 2 (WeebCentral)', mangapill: 'Server 3 (MangaPill)', mangadex: 'Server 4 (MangaDex)' })[d.source] || 'Server 1';
    const scoreDisplay = d.averageScore ? (d.averageScore / 10).toFixed(1) : '';
    const maxGroupTotal = groups.length ? Math.max(...groups.map((g) => g.count)) : allChapters.length;
    const readableByGroup = getUniqueGroups(allChapters.filter((c) => c.readable));
    const maxGroupReadable = readableByGroup.length ? Math.max(...readableByGroup.map((g) => g.count)) : allChapters.filter((c) => c.readable).length;
    const displayTotalChapters = state.detailGroupFilter ? chapters.length : maxGroupTotal;
    const displayReadableChapters = state.detailGroupFilter ? hosted.length : maxGroupReadable;
    const primaryReadBtn = resumeCh
      ? `<button class="btn btn-primary sheet-read-cta" id="resumeDetailBtn" type="button">${PHI_PLAY_SVG}<span>Resume Ch.${esc(resumeCh.chapter || contEntry.chapter || '?')}</span></button>`
      : (hosted.length
        ? `<button class="btn btn-primary sheet-read-cta" id="startReadingBtn" type="button">${PHI_PLAY_SVG}<span>Read ${hosted[0].chapter ? `Ch.${esc(hosted[0].chapter)}` : 'First'}</span></button>`
        : '');
    const secondaryStartBtn = (resumeCh && hosted.length)
      ? `<button class="btn btn-sm sheet-icon-btn" id="startReadingBtn" type="button" title="Start from Ch.${esc(hosted[0].chapter || '1')}" aria-label="Start from first chapter">${PHI_RESET_SVG}</button>`
      : '';

    root.innerHTML = `
      <div class="manga-detail-shell">
        ${d.coverUrl ? `<div class="detail-blur-bg" style="background-image:url('${esc(d.coverUrl)}')"></div>` : ''}
        <section class="manga-header manga-sample-header">
          <div class="manga-hero-row">
            <img class="manga-cover-img" src="${esc(phiCoverSrc(d.coverUrl, 'manga', d.malId || '', d.anilistId || '', d.title || ''))}" alt="${esc(d.title)}" onerror="${phiImgErrAttr('manga', d.malId || '', d.anilistId || '', d.title || '')}">
            <div class="manga-hero-info">
              <h1>${esc(d.title)}</h1>
              <div class="manga-hero-actions">
                <button class="btn manga-fav-pill ${saved ? 'is-saved' : ''}" id="bookmarkMangaBtn" type="button">${saved ? `${PHI_STAR_SVG}<span>Saved</span>` : `${PHI_STAR_OUTLINE_SVG}<span>Save</span>`}</button>
                <div class="manga-hero-badges">
                  ${scoreDisplay ? `<span class="manga-score-pill">★ ${esc(scoreDisplay)}</span>` : ''}
                  <button class="btn manga-round-icon-btn" id="downloadMangaBtn" type="button" title="Download chapters" aria-label="Download chapters">${PHI_DL_SVG}</button>
                </div>
              </div>
              <div class="manga-adapt-row">
                ${adaptBtnHtml}
              </div>
            </div>
          </div>

          <div class="manga-meta-card">
            <div class="meta-kv-row"><span class="meta-k">Source</span><span class="meta-v">${esc(sourceLabel)}</span></div>
            ${d.authors?.length ? `<div class="meta-kv-row"><span class="meta-k">Author</span><span class="meta-v meta-v-accent">${esc(d.authors.join(', '))}</span></div>` : ''}
            <div class="meta-kv-row"><span class="meta-k">Type</span><span class="meta-v">${esc((d.mediaType || 'manhwa').toUpperCase())}${d.seasonYear ? ` · ${esc(d.seasonYear)}` : ''}</span></div>
            <div class="meta-kv-row"><span class="meta-k">State</span><span class="meta-v">${esc(d.status || 'Unknown')}</span></div>
            <div class="meta-kv-row"><span class="meta-k">Chapters</span><span class="meta-v">${displayTotalChapters} chapters (${displayReadableChapters} readable)</span></div>
          </div>

          <div class="manga-desc-block">
            <div class="manga-desc-head"><span>Description</span></div>
            <p>${esc(d.description || 'No synopsis available.')}</p>
          </div>

          ${(d.genres || []).length ? `
          <div class="tag-list manga-genre-pills">
            ${(d.genres || []).slice(0, 12).map((g) => `<span class="tag">${esc(g)}</span>`).join('')}
          </div>` : ''}

          <div id="mangaTrackerMount"></div>
        </section>

        <section class="chapter-sheet">
          <div class="sheet-grab-handle" aria-hidden="true"></div>
          <div class="chapter-sheet-bar">
            <div class="sheet-left-actions">
              <button class="btn btn-sm sheet-icon-btn" id="reverseChBtn" type="button" title="Reverse Order" aria-label="Reverse chapter order">${PHI_SWAP_SVG}</button>
              <button class="btn btn-sm" id="checkMissingChBtn" type="button" title="Check all 5 sources for missing chapters">${PHI_SYNC_SVG}<span>Check Sources</span></button>
              ${d.source === 'mangadex' || !d.source ? `<button class="btn btn-sm" id="loadAllLangChBtn" type="button">All Lang</button>` : ''}
              ${groups.length > 1 ? `
                <select class="select-pill sheet-group-select" id="detailGroupSelect" aria-label="Filter Scanlation Group">
                  <option value="">All (${maxGroupTotal})</option>
                  ${groups.map((g) => `<option value="${esc(g.id)}" ${state.detailGroupFilter === g.id ? 'selected' : ''}>${esc(g.name)} (${g.count})</option>`).join('')}
                </select>` : ''}
              ${secondaryStartBtn}
            </div>
            <div class="sheet-right-cta">
              ${primaryReadBtn}
            </div>
          </div>

          ${groups.length > 1 ? `
          <div class="group-chip-strip" role="tablist" aria-label="Scanlation Groups">
            <button class="group-chip ${!state.detailGroupFilter ? 'active' : ''}" type="button" data-group-chip="">
              ${!state.detailGroupFilter ? '✓ ' : ''}All <span>${maxGroupTotal}</span>
            </button>
            ${groups.map((g) => `
              <button class="group-chip ${state.detailGroupFilter === g.id ? 'active' : ''}" type="button" data-group-chip="${esc(g.id)}">
                ${state.detailGroupFilter === g.id ? '✓ ' : ''}${esc(g.name)} <span>${g.count}</span>
              </button>`).join('')}
          </div>` : ''}

          ${(state.mangaGapMeta?.filledMissingCount > 0) ? `
          <p class="phi-filter-note" style="margin:0 0 8px">Auto-filled ${state.mangaGapMeta.filledMissingCount} missing chapter(s) from ${esc((state.mangaGapMeta.filledSources || []).map((s) => sourceLabelFor(s).split(' · ')[0]).join(', ') || 'mirror sources')}.</p>` : ''}

          ${chapters.length === 0 ? `<div class="empty-state">No chapters found for this title on ${esc(d.source || 'this source')}.</div>` : `
          <div class="chapter-list">
            ${visibleChapters.map((ch) => {
      const origIdx = chIndexMap.get(ch) ?? -1;
      const relTime = formatRelativeTime(ch.createdAt);
      return `
              <div class="chapter-row" data-ch-idx="${origIdx}">
                <div>
                  <strong>${ch.chapter ? `Chapter ${esc(ch.chapter)}` : 'Oneshot'}${ch.title ? ` — ${esc(ch.title)}` : ''}</strong>
                  <div class="chapter-row-meta">
                    ${ch.chapter ? `#${esc(ch.chapter)} · ` : ''}${relTime ? `${esc(relTime)} · ` : ''}${esc(ch.group)}${ch.readable ? ` · ${ch.pages}p` : ' · External'}
                  </div>
                </div>
                ${ch.readable
          ? (() => {
            const dlSt = offlineMap.get(ch.id)?.status || '';
            const dlIcon = dlSt === 'completed' ? PHI_CHK_SVG : (dlSt === 'downloading' || dlSt === 'queued' ? '…' : PHI_DL_SVG);
            const dlCls = dlSt === 'completed' ? 'is-done' : '';
            return `<div class="ch-row-actions">
                        <button class="ch-dl-btn ${dlCls}" type="button" data-dl-ch-idx="${origIdx}" title="${dlSt === 'completed' ? 'Saved offline' : 'Download this chapter'}">${dlIcon}</button>
                      </div>`;
          })()
          : `<a class="btn btn-sm btn-cyan" href="${esc(ch.externalUrl)}" target="_blank" rel="noopener noreferrer" onclick="event.stopPropagation()">Official ↗</a>`}
              </div>`;
    }).join('')}
          </div>
          ${remainingChapters > 0 ? `
          <div class="btn-row" style="justify-content:center;margin-top:14px">
            <button class="btn btn-sm" id="loadMoreChBtn" type="button">Show More (+${Math.min(200, remainingChapters)})</button>
            <button class="btn btn-sm" id="showAllChBtn" type="button">Show All (${chapters.length})</button>
          </div>` : ''}`}
        </section>
      </div>
    `;

    document.getElementById('resumeDetailBtn')?.addEventListener('click', () => {
      if (contEntry) safeRun(() => resumeMangaProgress(contEntry));
    });
    renderAndBindInlineTracker('mangaTrackerMount', {
      key,
      mediaType: d.mediaType || 'manhwa',
      anilistId: Number(d.anilistId || 0),
      malId: Number(d.malId || 0),
      mangadexId: d.mangadexId,
      title: d.title,
      coverUrl: d.coverUrl || '',
      totalCount: Number(d.lastChapter || chapters.length || 0),
      currentProgress: Math.max(1, Number(contEntry?.chapter || 0) || 1),
    });
    document.getElementById('loadMoreChBtn')?.addEventListener('click', () => {
      state.detailChapterLimit += 200;
      renderMangaDetailView(chRes);
    });
    document.getElementById('showAllChBtn')?.addEventListener('click', () => {
      state.detailChapterLimit = chapters.length;
      renderMangaDetailView(chRes);
    });

    document.getElementById('detailGroupSelect')?.addEventListener('change', (e) => {
      state.detailGroupFilter = e.target.value;
      renderMangaDetailView(chRes);
    });
    root.querySelectorAll('[data-group-chip]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.detailGroupFilter = btn.dataset.groupChip || '';
        renderMangaDetailView(chRes);
      });
    });
    document.getElementById('startReadingBtn')?.addEventListener('click', () => {
      const target = chapters.find((c) => c.readable);
      if (target) {
        const idx = allChapters.indexOf(target);
        openChapterReader(idx, defaultMode, true);
      }
    });
    document.getElementById('checkAnimeAdaptBtn')?.addEventListener('click', () => {
      if (adapt) {
        safeRun(() => openAnimeWatch({ kind: 'anime', anilistId: Number(adapt.id), title: adapt.title, coverUrl: adapt.coverUrl || d.coverUrl }));
      }
    });
    document.getElementById('downloadMangaBtn')?.addEventListener('click', () => {
      openMangaDownloadModal(d, allChapters);
    });
    root.querySelectorAll('[data-dl-ch-idx]').forEach((btn) => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        const ch = state.mangaChapters[Number(btn.dataset.dlChIdx)];
        if (ch) quickDownloadSingleChapter(d, ch);
      });
    });
    document.getElementById('bookmarkMangaBtn')?.addEventListener('click', async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      try {
        await toggleBookmarkItem({
          key,
          mediaType: d.mediaType,
          mangadexId: d.mangadexId,
          anilistId: d.anilistId || '',
          title: d.title,
          coverUrl: d.coverUrl || '',
          lastChapter: d.lastChapter || '',
        });
        const isNowSaved = isBookmarked(key);
        btn.innerHTML = isNowSaved ? `${PHI_STAR_SVG}<span>Saved</span>` : `${PHI_STAR_OUTLINE_SVG}<span>Save</span>`;
        btn.classList.toggle('is-saved', isNowSaved);
        btn.setAttribute('aria-pressed', isNowSaved ? 'true' : 'false');
        invalidateRecs('comics');
      } catch (err) {
        toast(`Could not update bookmark: ${err.message}`);
      } finally {
        btn.disabled = false;
      }
    });
    document.getElementById('checkMissingChBtn')?.addEventListener('click', async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      try {
        const res = await api(`/api/manga/chapters?id=${encodeURIComponent(d.mangadexId)}&lang=en&order=asc&fill=1&title=${encodeURIComponent(d.title || '')}&type=${encodeURIComponent(d.mediaType || '')}`);
        state.mangaChapters = res.chapters || [];
        state.mangaGapMeta = {
          primaryTotal: Number(res.primaryTotal || state.mangaChapters.length),
          filledMissingCount: Number(res.filledMissingCount || 0),
          filledSources: res.filledSources || [],
          checkedAllSources: Boolean(res.checkedAllSources),
        };
        state.mangaScanlators = res.scanlators || getUniqueGroups(state.mangaChapters);
        toast(res.filledMissingCount > 0
          ? `Found ${res.filledMissingCount} missing chapter(s) across mirrors`
          : 'All 5 sources checked — no extra chapters found');
        renderMangaDetailView(res);
      } catch (err) {
        toast(`Source check failed: ${err.message}`);
        btn.disabled = false;
      }
    });
    document.getElementById('reverseChBtn')?.addEventListener('click', () => {
      state.mangaChapters = [...state.mangaChapters].reverse();
      renderMangaDetailView(chRes);
    });
    document.getElementById('loadAllLangChBtn')?.addEventListener('click', async () => {
      const allRes = await api(`/api/manga/chapters?id=${encodeURIComponent(d.mangadexId)}&lang=all&order=asc`);
      state.mangaChapters = allRes.chapters || [];
      renderMangaDetailView(allRes);
    });
    root.querySelectorAll('.chapter-row').forEach((row) => {
      row.addEventListener('click', () => {
        const idx = Number(row.dataset.chIdx);
        const ch = state.mangaChapters[idx];
        if (ch?.readable) openChapterReader(idx, defaultMode, true);
        else if (ch?.externalUrl) window.open(ch.externalUrl, '_blank', 'noopener,noreferrer');
      });
    });
  }

  function saveReaderPrefs() {
    try { localStorage.setItem('psi_reader_prefs', JSON.stringify(state.reader.prefs)); } catch (_) { }
  }

  function resolveReaderMode(preferredMode) {
    const dir = state.reader.prefs.direction;
    if (dir === 'ltr') { state.reader.rtl = false; return 'single'; }
    if (dir === 'rtl') { state.reader.rtl = true; return 'single'; }
    if (dir === 'strip') return 'strip';
    const d = state.mangaDetail || {};
    const prefCfg = state.system?.config?.readerMode || 'auto';
    if (prefCfg !== 'auto') return prefCfg;
    return preferredMode || (d.mediaType === 'manhwa' || d.mediaType === 'manhua' ? 'strip' : 'single');
  }

  function fetchVerifiedComicPages(d, ch, opts = {}) {
    const pqs = new URLSearchParams({
      chapterId: ch.id,
      saver: String(state.reader.dataSaver),
      autoFallback: opts.autoFallback === false ? '0' : '1',
      title: d?.title || '',
      chapter: String(ch?.chapter || ''),
      type: d?.mediaType || 'all',
    });
    if (opts.preferSource) pqs.set('preferSource', String(opts.preferSource).toLowerCase());
    if (opts.preferOffline === false) pqs.set('preferOffline', '0');
    if (opts.forceRetry) pqs.set('forceRetry', '1');
    if (Array.isArray(opts.excludeSources) && opts.excludeSources.length) {
      pqs.set('excludeSources', opts.excludeSources.join(','));
    }
    return api(`/api/manga/pages?${pqs.toString()}`);
  }

  function isValidPrefetchedComicEntry(entry, chId) {
    if (!entry || entry.chapterId !== chId) return false;
    if (entry.verified !== true) return false;
    if (!Array.isArray(entry.pages) || entry.pages.length === 0) return false;
    if (Boolean(entry.saver) !== Boolean(state.reader.dataSaver)) return false;
    if (Number(entry.cacheGen || 0) !== Number(state.netCompatCacheGen || 0)) return false;
    const ttl = entry.offline ? (30 * 60_000) : 150_000;
    const age = Date.now() - Number(entry.verifiedAt || 0);
    return age >= 0 && age <= ttl;
  }

  async function openChapterReader(chapterIndex, preferredMode, lockToClickedGroup = false, opts = {}) {
    const d = state.mangaDetail;
    const ch = state.mangaChapters[chapterIndex];
    if (!ch || !ch.readable) return;

    const myRouteSeq = ++state.routeSeq;
    const myReaderSeq = ++state.reader.loadSeq;
    stopAutoScroll();
    state.route = 'reader';
    document.body.classList.add('reader-immersive');

    if (lockToClickedGroup || (state.reader.lockGroup && !state.reader.lockedGroupId)) {
      state.reader.lockedGroupId = ch.scanId || ch.group || '';
      state.reader.lockedGroupName = ch.group || '';
    }

    const resPos = opts.resumePosition || null;
    const mode = resPos?.readerMode && ['strip', 'single', 'double'].includes(resPos.readerMode)
      ? resPos.readerMode
      : resolveReaderMode(preferredMode);
    if (mode !== 'strip' && state.reader.prefs.direction === 'ltr') state.reader.rtl = false;
    else if (mode !== 'strip' && state.reader.prefs.direction === 'rtl') state.reader.rtl = true;

    state.reader.chapterId = ch.id;
    state.reader.chapterIndex = chapterIndex;
    state.reader.mode = mode;
    state.reader.pageIndex = 0;
    state.reader.pages = [];
    state.reader.hudVisible = true;
    state.reader.lastSavedAt = 0;
    state.reader.lastSavedPage = -1;
    state.reader.lastSavedScrollY = -1;
    state.reader.resumePageIndex = null;
    state.reader.resumeScrollY = null;
    state.reader.resumeScrollRatio = null;
    state.reader.restorePending = false;

    let pagesList = null;
    let activeSrc = d.source || inferComicSource(d.mangadexId, ch.id);
    if (!opts.excludeSources) {
      state.reader.failedSources = [];
    }
    const excludeList = Array.isArray(opts.excludeSources) ? opts.excludeSources : (state.reader.failedSources || []);
    const showNoComicSources = (errData) => {
      document.body.classList.remove('reader-immersive');
      topbar.classList.remove('reader-hidden');
      root.innerHTML = `<div class="empty-state" style="display:flex;justify-content:center">${renderNoPlayableSourcesHtml(errData, 'comicRetryBtn', 'comicOfflineBtn', 'comicFgBtn')}</div>`;
      document.getElementById('comicRetryBtn')?.addEventListener('click', () => {
        openChapterReader(chapterIndex, preferredMode, lockToClickedGroup, { ...opts, forceRetry: true, excludeSources: [] });
      });
      document.getElementById('comicOfflineBtn')?.addEventListener('click', () => navigate('downloaded'));
      document.getElementById('comicFgBtn')?.addEventListener('click', () => openFortiGuardModal());
    };

    const chSrc = String(d?.source || inferComicSource(d?.mangadexId, ch?.id) || '').toLowerCase();
    // Auto-route Atsu titles to WeebCentral (non-sliced) on Read/Ch.1 unless user explicitly chose Atsu or reading offline
    const wantedPrefSrc = opts.preferSource
      || state.reader.preferredSource
      || (!opts.preferOffline && chSrc === 'atsu' ? 'weebcentral' : '');
    const cachedPref = state.reader.prefetchedEntry;
    if (!opts.preferSource && !opts.forceRetry && !excludeList.length && isValidPrefetchedComicEntry(cachedPref, ch.id)) {
      pagesList = cachedPref.pages;
      activeSrc = cachedPref.source || activeSrc;
      state.reader.activeUnavailable = cachedPref.unavailableSources || [];
      if (cachedPref.fallbackUsed && cachedPref.source) {
        toast(`Switched to ${cachedPref.source}${cachedPref.latencyMs ? ` (verified · ${cachedPref.latencyMs}ms)` : ''}`);
      }
      state.reader.prefetchedEntry = null;
    } else {
      if (cachedPref && cachedPref.chapterId === ch.id) {
        state.reader.prefetchedEntry = null;
      }
      root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>${opts.forceRetry ? 'Verifying sources for ' : 'Loading '}Ch.${esc(ch.chapter || '')}${wantedPrefSrc ? ` (${esc(wantedPrefSrc)})` : ` (${esc(ch.group || 'Scanlation')})`}...</p></div>`;
      const data = await fetchVerifiedComicPages(d, ch, {
        forceRetry: opts.forceRetry,
        excludeSources: excludeList,
        preferSource: wantedPrefSrc,
        preferOffline: opts.preferOffline,
        autoFallback: opts.autoFallback,
      });
      if (myReaderSeq !== state.reader.loadSeq || myRouteSeq !== state.routeSeq || state.route !== 'reader') return;
      if (data.noPlayableSources || data.verified !== true || !(data.pages || []).length) {
        showNoComicSources(data);
        return;
      }
      state.netCompatCacheGen = Number(data.cacheGen || state.netCompatCacheGen || 0);
      if (data.fallbackUsed && data.source) {
        activeSrc = data.source;
        toast(`Switched to ${data.source}${data.latencyMs ? ` (verified · ${data.latencyMs}ms)` : ''}`);
      } else if (data.source) {
        activeSrc = data.source;
      }
      state.reader.activeUnavailable = data.unavailableSources || [];
      pagesList = data.pages || [];
    }
    state.reader.activeSource = activeSrc;
    state.reader.pages = pagesList;

    if (resPos) {
      if (mode === 'strip') {
        const sr = Number(resPos.scrollRatio || 0);
        const sy = Number(resPos.scrollY || 0);
        if (sr > 0.015 || sy > 24) {
          state.reader.resumeScrollRatio = sr > 0.015 ? sr : null;
          state.reader.resumeScrollY = sy > 24 ? sy : null;
          state.reader.restorePending = true;
        }
      } else {
        const pg = Math.max(0, Math.min(Math.max(0, pagesList.length - 1), Number(resPos.pageIndex || 0)));
        state.reader.pageIndex = pg;
      }
    }

    const initRatio = state.reader.resumeScrollRatio ? Number(state.reader.resumeScrollRatio) : 0;
    const initY = state.reader.resumeScrollY ? Number(state.reader.resumeScrollY) : 0;
    const initPage = state.reader.pageIndex || 0;
    const chNum = ch.chapter || String(chapterIndex + 1);
    const posBadge = mode === 'strip'
      ? (initRatio > 0.03 ? `${Math.round(initRatio * 100)}%` : '')
      : (pagesList.length > 0 && initPage > 0 ? `p.${initPage + 1}` : '');

    recordProgress({
      key: `${d.mediaType || 'manhwa'}:${d.mangadexId}`,
      mediaType: d.mediaType || 'manhwa',
      mangadexId: d.mangadexId,
      anilistId: d.anilistId || '',
      title: d.title,
      coverUrl: d.coverUrl || '',
      source: d.source || inferComicSource(d.mangadexId, ch.id),
      chapterId: ch.id,
      chapter: chNum,
      chapterTitle: ch.title || '',
      scanId: ch.scanId || '',
      group: ch.group || '',
      lockGroup: Boolean(state.reader.lockGroup),
      readerMode: mode,
      pageIndex: initPage,
      pageCount: pagesList.length,
      scrollY: initY,
      scrollRatio: Number(initRatio.toFixed(4)),
      progressValue: chNum,
      progressLabel: `Ch.${chNum}${ch.group ? ` · ${ch.group}` : ''}${posBadge ? ` · ${posBadge}` : ''}`,
    });

    renderReaderView();

    // Background prefetch next chapter using identical verification & fallback logic
    const nextIdx = getAdjacentChapterIndex(1);
    const nextCh = nextIdx >= 0 ? state.mangaChapters[nextIdx] : null;
    if (nextCh?.readable && nextCh.id !== ch.id) {
      setTimeout(async () => {
        if (state.route !== 'reader' || state.reader.chapterId !== ch.id) return;
        try {
          const pref = await fetchVerifiedComicPages(d, nextCh, { forceRetry: false, excludeSources: [] });
          if (state.route === 'reader' && state.reader.chapterId === ch.id
            && pref.verified === true && !pref.noPlayableSources
            && Array.isArray(pref.pages) && pref.pages.length > 0) {
            state.netCompatCacheGen = Number(pref.cacheGen || state.netCompatCacheGen || 0);
            state.reader.prefetchedEntry = {
              chapterId: nextCh.id,
              chapter: String(nextCh.chapter || ''),
              comicId: pref.comicId || d.mangadexId || '',
              source: pref.source || '',
              group: pref.group || nextCh.group || '',
              pages: pref.pages,
              unavailableSources: pref.unavailableSources || [],
              verified: true,
              verificationLevel: pref.verificationLevel || '',
              verifiedAt: Number(pref.verifiedAt || Date.now()),
              offline: Boolean(pref.offline),
              fallbackUsed: Boolean(pref.fallbackUsed),
              latencyMs: Number(pref.latencyMs || 0),
              cacheGen: Number(pref.cacheGen || state.netCompatCacheGen || 0),
              saver: Boolean(state.reader.dataSaver),
            };
          } else {
            state.reader.prefetchedEntry = null;
          }
        } catch (_) {
          state.reader.prefetchedEntry = null;
        }
      }, 650);
    }
  }

  function applyReaderVisualFilters() {
    const canvas = document.getElementById('readerCanvas');
    if (!canvas) return;
    const p = state.reader.prefs;
    const gray = Boolean(p.greyscale);
    const dim = Number(p.dimPercent || 0);
    // Avoid allocating a full-height WebView filter layer when no filter is active (prevents tile-memory clipping on long strips)
    if (!gray && dim <= 0) {
      canvas.style.filter = 'none';
    } else {
      const parts = [];
      if (gray) parts.push('grayscale(1)');
      if (dim > 0) parts.push(`brightness(${Math.max(0.25, 1 - dim / 100)})`);
      canvas.style.filter = parts.join(' ');
    }
  }

  function updateReaderProgressBar() {
    const bar = document.getElementById('readerProgressBar');
    if (!bar) return;
    const r = state.reader;
    let pct = 0;
    if (r.mode === 'strip') {
      const maxScroll = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      pct = Math.min(100, Math.max(0, (window.scrollY / maxScroll) * 100));
    } else {
      pct = r.pages.length ? ((r.pageIndex + 1) / r.pages.length) * 100 : 0;
    }
    bar.style.setProperty('--prog', `${pct.toFixed(1)}%`);
  }

  function parseChapterNum(chStr, fallback) {
    const parsed = Number.parseFloat(chStr);
    return Number.isNaN(parsed) ? fallback : parsed;
  }

  function getAdjacentChapterIndex(dir) {
    const r = state.reader;
    const list = state.mangaChapters;
    const cur = list[r.chapterIndex];
    if (!cur) return -1;

    // Normalize list sorted ascending by chapter number to navigate cleanly across group locks
    const ordered = list
      .map((c, idx) => ({ c, idx, num: parseChapterNum(c.chapter, idx) }))
      .filter((x) => x.c.readable)
      .sort((a, b) => a.num - b.num);

    const lockedId = r.lockGroup ? (r.lockedGroupId || cur.scanId || cur.group) : '';
    const pool = lockedId
      ? ordered.filter((x) => (x.c.scanId || x.c.group) === lockedId)
      : ordered;

    const curPos = pool.findIndex((x) => x.idx === r.chapterIndex);
    if (curPos >= 0) {
      const nextItem = pool[curPos + dir];
      return nextItem ? nextItem.idx : -1;
    }
    const curNum = Number.parseFloat(cur.chapter) || 0;
    if (dir > 0) {
      const found = pool.find((x) => x.num > curNum);
      return found ? found.idx : -1;
    } else {
      for (let i = pool.length - 1; i >= 0; i--) {
        if (pool[i].num < curNum) return pool[i].idx;
      }
      return -1;
    }
  }

  function preloadComicPagesAhead(startIdx, aheadCount = 6, prevCount = 0) {
    const r = state.reader;
    const pages = r.pages || [];
    if (!pages.length) return;
    if (!r.preloadedUrls || r.preloadedChapterId !== r.chapterId) {
      r.preloadedUrls = new Set();
      r.preloadedChapterId = r.chapterId;
    }
    const from = Math.max(0, startIdx - prevCount);
    const to = Math.min(pages.length - 1, startIdx + aheadCount);
    for (let i = from; i <= to; i++) {
      const url = pages[i];
      if (!url || r.preloadedUrls.has(url)) continue;
      r.preloadedUrls.add(url);
      if (r.mode === 'strip') {
        const imgEl = document.querySelector(`img[data-page-img="${i}"]`);
        if (imgEl && imgEl.getAttribute('loading') === 'lazy') {
          imgEl.setAttribute('loading', 'eager');
        }
      }
      const pre = new Image();
      pre.decoding = 'async';
      pre.src = url;
    }
  }

  function renderReaderView() {
    const d = state.mangaDetail;
    const r = state.reader;
    const p = r.prefs;
    const ch = state.mangaChapters[r.chapterIndex];
    const lastChNum = Number(d.lastChapter || 0);
    const totalChCount = (lastChNum > 0 ? String(d.lastChapter) : '') || new Set(state.mangaChapters.map((c) => c.chapter)).size || state.mangaChapters.length;
    const preloadAll = p.preloadMode === 'all';

    let pagesHtml = '';
    if (r.mode === 'strip') {
      pagesHtml = `<div class="reader-strip" style="--reader-width:${p.widthPx}px;--strip-gap:${p.stripGap}px">
        ${r.pages.map((url, idx) => `
          <div class="reader-page-slot is-loading" data-page-slot="${idx}">
            <div class="reader-page-loader" aria-hidden="true">
              <span class="reader-phi-flash"></span>
              <span class="reader-page-loader-label">Page ${idx + 1}</span>
            </div>
            <img data-page-img="${idx}" src="${esc(url)}" alt="Page ${idx + 1}" loading="${(preloadAll || idx < 6) ? 'eager' : 'lazy'}" decoding="async">
          </div>
        `).join('')}
      </div>`;
    } else if (r.mode === 'double') {
      const p1 = r.pages[r.pageIndex];
      const p2 = r.pages[r.pageIndex + 1];
      const imgs = r.rtl ? [p2, p1].filter(Boolean) : [p1, p2].filter(Boolean);
      pagesHtml = `<div class="reader-paged double" id="pagedCanvas">
        ${imgs.map((u) => `<img src="${esc(u)}" alt="Spread">`).join('')}
      </div>`;
    } else {
      pagesHtml = `<div class="reader-paged" id="pagedCanvas">
        ${r.pages[r.pageIndex] ? `<img src="${esc(r.pages[r.pageIndex])}" alt="Page ${r.pageIndex + 1}">` : ''}
      </div>`;
    }

    root.innerHTML = `
      <div class="reader-progress-bar pos-${esc(p.progressPos)}" id="readerProgressBar">
        <div class="reader-progress-fill"></div>
      </div>

      <div class="reader-canvas" id="readerCanvas">${pagesHtml}</div>

      <div class="reader-hud ${r.hudVisible ? '' : 'is-hidden'}" id="readerHud">
        <div class="reader-top-pill">
          <button class="reader-pill-btn" id="hudPrevChBtn" type="button" title="Previous Chapter">‹</button>
          <button class="reader-pill-btn" id="hudChaptersBtn" type="button" title="Chapters &amp; Scanlation Groups">
            <span>Ch.${esc(ch?.chapter || '?')}</span>
            <span class="reader-pill-muted">/ ${esc(totalChCount)}</span>
          </button>
          <button class="reader-pill-btn" id="hudNextChBtn" type="button" title="Next Chapter">›</button>
          <button class="reader-pill-btn" id="hudRestartChBtn" type="button" title="Restart chapter from beginning">↺</button>
          ${!r.comic?.offline ? `
          <label class="reader-provider-wrap" title="Switch provider">
            <select class="reader-provider-select" id="hudProviderSelect" aria-label="Comic provider">
              ${[
          ['weebcentral', 'WeebCentral'],
          ['mgeko', 'Mgeko'],
          ['mangapill', 'MangaPill'],
          ['mangadex', 'MangaDex'],
          ['atsu', 'Atsu'],
        ].map(([id, lbl]) => {
          const cur = String(r.activeSource || d.source || inferComicSource(d.mangadexId, ch?.id) || 'weebcentral').toLowerCase();
          return `<option value="${id}" ${cur === id ? 'selected' : ''}>${lbl}</option>`;
        }).join('')}
            </select>
          </label>` : ''}
        </div>

        <aside class="reader-side-dock" aria-label="Reader Quick Menu">
          <button class="dock-btn" id="dockHomeBtn" type="button" title="Home">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 10.5 12 3l9 7.5"/><path d="M5 9.5V20a1 1 0 0 0 1 1h4v-6h4v6h4a1 1 0 0 0 1-1V9.5"/></svg>
          </button>
          <button class="dock-btn" id="dockDetailBtn" type="button" title="${esc(d.title)} Details">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M2 5.5A2.5 2.5 0 0 1 4.5 3H12v17H4.5A2.5 2.5 0 0 0 2 22V5.5Z"/><path d="M22 5.5A2.5 2.5 0 0 0 19.5 3H12v17h7.5a2.5 2.5 0 0 1 2.5 2.5v-17Z"/></svg>
          </button>
          <button class="dock-btn" id="dockModeBtn" type="button" title="Switch Reading Mode (${esc(r.mode)})">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="4" y="4" width="16" height="16" rx="2"/><path d="M12 8v8m-3-3 3 3 3-3"/></svg>
          </button>
          <button class="dock-btn" id="dockChaptersBtn" type="button" title="Chapters &amp; Scanlation Groups">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="8" y1="6" x2="21" y2="6"/><line x1="8" y1="12" x2="21" y2="12"/><line x1="8" y1="18" x2="21" y2="18"/><circle cx="4" cy="6" r="1"/><circle cx="4" cy="12" r="1"/><circle cx="4" cy="18" r="1"/></svg>
          </button>
          <button class="dock-btn" id="dockFullscreenBtn" type="button" title="Fullscreen">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M8 3H5a2 2 0 0 0-2 2v3m18 0V5a2 2 0 0 0-2-2h-3m0 18h3a2 2 0 0 0 2-2v-3M3 16v3a2 2 0 0 0 2 2h3"/></svg>
          </button>
          <button class="dock-btn ${r.autoPlaying ? 'active' : ''}" id="dockAutoplayBtn" type="button" title="Autoplay / Auto-Scroll">
            ${r.autoPlaying
        ? `<svg viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/></svg>`
        : `<svg viewBox="0 0 24 24" fill="currentColor"><polygon points="6,4 20,12 6,20"/></svg>`}
          </button>
          <button class="dock-btn" id="dockSettingsBtn" type="button" title="Reader Settings">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.85 1 1.51 1H21a2 2 0 0 1 0 4h-.09c-.66 0-1.25.4-1.51 1Z"/></svg>
          </button>
          <button class="dock-btn" id="dockHelpBtn" type="button" title="Reader Controls Help">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><path d="M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg>
          </button>
        </aside>

        <div class="reader-hint-pill" aria-live="polite">
          <span class="reader-hint-icon">${PHI_HELP_SVG}</span>
          <span>Double-tap screen to hide/show controls</span>
        </div>
      </div>
    `;

    applyReaderVisualFilters();
    updateReaderProgressBar();

    // Runtime image fallback preserving exact chapter & page/scroll position
    const canvas = document.getElementById('readerCanvas');
    let failedImgCount = 0;
    let fallbackTriggered = false;
    const triggerComicRuntimeFallback = (failedPageIdx) => {
      if (fallbackTriggered || state.route !== 'reader') return;
      fallbackTriggered = true;
      const curSrc = state.reader.activeSource || d.source || inferComicSource(d.mangadexId, ch?.id);
      const nextExcluded = [...new Set([...(state.reader.failedSources || []), curSrc])];
      state.reader.failedSources = nextExcluded;

      reportSourceFailureAsync({
        chapterId: ch?.id || '',
        source: curSrc,
        category: 'API_FAILURE',
        reason: `Reader image load failed on ${curSrc} (page ${failedPageIdx + 1})`,
      });

      const maxScroll = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      const curRatio = state.reader.mode === 'strip' ? Math.min(1, Math.max(0, window.scrollY / maxScroll)) : 0;
      const curPage = state.reader.pageIndex || 0;
      toast(`Page failed on ${curSrc} — trying next verified source...`);
      openChapterReader(state.reader.chapterIndex, state.reader.mode, state.reader.lockGroup, {
        excludeSources: nextExcluded,
        resumePosition: { pageIndex: curPage, scrollY: window.scrollY, scrollRatio: curRatio },
      });
    };
    canvas?.querySelectorAll('img').forEach((imgEl, i) => {
      imgEl.addEventListener('error', () => {
        if (imgEl.dataset.fbCounted) return;
        imgEl.dataset.fbCounted = '1';
        failedImgCount++;
        if (i === 0 || failedImgCount >= 2) {
          triggerComicRuntimeFallback(i);
        }
      });
    });

    let lastTapMs = 0;
    const setHudVisible = (visible) => {
      state.reader.hudVisible = !!visible;
      document.getElementById('readerHud')?.classList.toggle('is-hidden', !state.reader.hudVisible);
    };
    const toggleHud = () => setHudVisible(!state.reader.hudVisible);

    // Double-tap toggles overlay in manhwa strip mode (default).
    // If user explicitly switched to single-tap in Reader Settings, honor single-tap.
    if (p.hideMode === 'single') {
      canvas.addEventListener('click', (e) => {
        if (e.target.closest('#readerHud')) return;
        if (r.mode !== 'strip') return;
        toggleHud();
      });
    } else {
      canvas.addEventListener('dblclick', (e) => {
        if (e.target.closest('#readerHud')) return;
        toggleHud();
      });
      canvas.addEventListener('touchend', (e) => {
        if (e.target.closest('#readerHud')) return;
        const now = Date.now();
        if (now - lastTapMs < 320) {
          e.preventDefault();
          toggleHud();
          lastTapMs = 0;
        } else {
          lastTapMs = now;
        }
      }, { passive: false });
    }

    document.getElementById('pagedCanvas')?.addEventListener('click', (e) => {
      if (e.target.closest('#readerHud')) return;
      // If HUD is visible, tapping the page dismisses it immediately instead of turning page
      if (state.reader.hudVisible) {
        setHudVisible(false);
        return;
      }
      const rect = e.currentTarget.getBoundingClientRect();
      const relX = (e.clientX - rect.left) / Math.max(1, rect.width);
      // Center zone (32%-68%) opens HUD; left/right edge flips page
      if (relX > 0.32 && relX < 0.68) {
        setHudVisible(true);
        return;
      }
      const leftHalf = relX < 0.5;
      const forward = !leftHalf;
      stepReaderPage(forward ? 1 : -1);
    });

    document.getElementById('hudPrevChBtn').addEventListener('click', () => stepChapter(-1));
    document.getElementById('hudNextChBtn').addEventListener('click', () => stepChapter(1));
    document.getElementById('hudRestartChBtn').addEventListener('click', () => restartCurrentChapter());
    const hudProvSel = document.getElementById('hudProviderSelect');
    if (hudProvSel) {
      hudProvSel.addEventListener('click', (e) => e.stopPropagation());
      hudProvSel.addEventListener('change', async (e) => {
        e.stopPropagation();
        const nextSrc = String(e.target.value || '').toLowerCase();
        const prevSrc = String(state.reader.activeSource || d.source || inferComicSource(d.mangadexId, ch?.id) || 'atsu').toLowerCase();
        if (!nextSrc || nextSrc === prevSrc || !ch) return;
        const maxScroll = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
        const curRatio = state.reader.mode === 'strip' ? Math.min(1, Math.max(0, window.scrollY / maxScroll)) : 0;
        const curPos = { pageIndex: state.reader.pageIndex || 0, scrollY: window.scrollY || 0, scrollRatio: curRatio };
        const provLabel = e.target.options[e.target.selectedIndex]?.textContent || nextSrc;
        hudProvSel.disabled = true;
        toast(`Switching to ${provLabel}...`);
        try {
          const data = await fetchVerifiedComicPages(d, ch, {
            preferSource: nextSrc,
            forceRetry: true,
            preferOffline: false,
            autoFallback: false,
          });
          if (state.route !== 'reader' || state.reader.chapterId !== ch.id) return;
          if (!data || data.noPlayableSources || data.verified !== true || !(data.pages || []).length) {
            hudProvSel.value = prevSrc;
            toast(`Ch.${ch.chapter || '?'} unavailable on ${provLabel}${data?.reason ? ` (${data.reason})` : ''}`);
            return;
          }
          state.reader.activeSource = data.source || nextSrc;
          state.reader.preferredSource = data.source || nextSrc;
          state.reader.pages = data.pages;
          state.reader.prefetchedEntry = null;
          if (state.reader.mode === 'strip') {
            state.reader.resumeScrollRatio = curPos.scrollRatio > 0.015 ? curPos.scrollRatio : null;
            state.reader.resumeScrollY = curPos.scrollY > 24 ? curPos.scrollY : null;
            state.reader.restorePending = Boolean(state.reader.resumeScrollRatio || state.reader.resumeScrollY);
          } else {
            state.reader.pageIndex = Math.max(0, Math.min(data.pages.length - 1, curPos.pageIndex));
          }
          toast(`Loaded Ch.${ch.chapter || '?'} from ${provLabel}`);
          renderReaderView();
        } catch (err) {
          hudProvSel.value = prevSrc;
          toast(`Failed switching to ${provLabel}: ${err.message}`);
        } finally {
          const liveSel = document.getElementById('hudProviderSelect');
          if (liveSel) liveSel.disabled = false;
        }
      });
    }
    document.getElementById('hudChaptersBtn').addEventListener('click', openReaderChaptersModal);
    document.getElementById('dockChaptersBtn').addEventListener('click', openReaderChaptersModal);
    document.getElementById('dockHomeBtn').addEventListener('click', () => navigate('home'));
    document.getElementById('dockDetailBtn').addEventListener('click', () => {
      flushActiveProgress(true);
      renderMangaDetailView({});
    });
    document.getElementById('dockModeBtn').addEventListener('click', () => {
      const order = ['strip', 'single', 'double'];
      const next = order[(order.indexOf(state.reader.mode) + 1) % order.length];
      state.reader.mode = next;
      state.reader.prefs.direction = next === 'strip' ? 'strip' : (state.reader.rtl ? 'rtl' : 'ltr');
      saveReaderPrefs();
      renderReaderView();
      flushActiveProgress(false);
      toast(`Reading mode: ${next}`);
    });
    document.getElementById('dockFullscreenBtn').addEventListener('click', () => {
      if (document.fullscreenElement) document.exitFullscreen?.().catch(() => { });
      else document.documentElement.requestFullscreen?.().catch(() => { });
    });
    document.getElementById('dockAutoplayBtn').addEventListener('click', toggleAutoScroll);
    document.getElementById('dockSettingsBtn').addEventListener('click', openReaderSettingsModal);
    document.getElementById('dockHelpBtn').addEventListener('click', () => {
      toast('Double-tap anywhere to show/hide menu · P/Space: Autoplay · ←/→: Prev/Next');
    });

    // Lookahead image preloading for smooth manga & manhwa reading
    if (r.mode === 'strip') {
      preloadComicPagesAhead(0, 8, 0);
      if (typeof IntersectionObserver === 'function') {
        const preObs = new IntersectionObserver((entries) => {
          entries.forEach((ent) => {
            if (!ent.isIntersecting) return;
            const idx = Number(ent.target?.dataset?.pageSlot || 0);
            preloadComicPagesAhead(idx, 6, 0);
          });
        }, { rootMargin: '900px 0px' });
        canvas?.querySelectorAll('.reader-page-slot').forEach((slot) => preObs.observe(slot));
      }
    } else {
      preloadComicPagesAhead(r.pageIndex, 5, 1);
    }

    // Wire non-stacking manhwa/manga strip image slots + pulsing grey Phi loader
    if (r.mode === 'strip') {
      canvas.querySelectorAll('.reader-page-slot').forEach((slot) => {
        const img = slot.querySelector('img[data-page-img]');
        const label = slot.querySelector('.reader-page-loader-label');
        const idx = Number(slot.dataset.pageSlot || 0);
        if (!img) return;
        let autoRetries = 0;
        const markLoaded = () => {
          slot.classList.remove('is-loading', 'is-error');
          slot.classList.add('is-loaded');
        };
        const retryImgLoad = () => {
          const baseSrc = String(img.getAttribute('data-orig-src') || img.getAttribute('src') || '');
          img.setAttribute('data-orig-src', baseSrc);
          const sep = baseSrc.includes('?') ? '&' : '?';
          img.addEventListener('load', markLoaded, { once: true });
          img.addEventListener('error', markError, { once: true });
          img.src = `${baseSrc}${sep}_r=${Date.now()}`;
        };
        const markError = () => {
          // Auto-retry transient upstream ECONNRESET / truncated image errors up to 2 times before showing Retry
          if (autoRetries < 2) {
            autoRetries++;
            setTimeout(retryImgLoad, 600 * autoRetries);
            return;
          }
          slot.classList.remove('is-loading', 'is-loaded');
          slot.classList.add('is-error');
          if (label) label.textContent = `Tap to retry page ${idx + 1}`;
        };
        if (img.complete) {
          if (img.naturalWidth > 0) markLoaded();
          else markError();
        } else {
          img.addEventListener('load', markLoaded, { once: true });
          img.addEventListener('error', markError, { once: true });
        }
        slot.addEventListener('click', (e) => {
          if (!slot.classList.contains('is-error')) return;
          e.stopPropagation();
          autoRetries = 0;
          slot.classList.remove('is-error');
          slot.classList.add('is-loading');
          if (label) label.textContent = `Page ${idx + 1}`;
          retryImgLoad();
        });
      });
    }

    if (r.mode === 'strip' && r.restorePending) {
      const applyScrollTarget = () => {
        if (state.route !== 'reader' || !state.reader.restorePending) return;
        const maxScroll = Math.max(0, document.documentElement.scrollHeight - window.innerHeight);
        let targetY = 0;
        if (state.reader.resumeScrollRatio != null && maxScroll > 40) {
          targetY = Math.round(Number(state.reader.resumeScrollRatio) * maxScroll);
        } else if (state.reader.resumeScrollY != null) {
          targetY = Number(state.reader.resumeScrollY);
        }
        if (targetY > 0) {
          window.scrollTo({ top: targetY, behavior: 'instant' });
          updateReaderProgressBar();
        }
      };

      const cancelRestore = () => {
        state.reader.restorePending = false;
        state.reader.resumeScrollRatio = null;
        state.reader.resumeScrollY = null;
      };
      const cancelOpts = { passive: true, once: true };
      window.addEventListener('wheel', cancelRestore, cancelOpts);
      window.addEventListener('touchstart', cancelRestore, cancelOpts);
      window.addEventListener('pointerdown', cancelRestore, cancelOpts);

      requestAnimationFrame(applyScrollTarget);
      let restoreSyncTimer = null;
      canvas.querySelectorAll('img').forEach((img) => {
        img.addEventListener('load', () => {
          if (!state.reader.restorePending) return;
          clearTimeout(restoreSyncTimer);
          restoreSyncTimer = setTimeout(applyScrollTarget, 45);
        }, { once: true });
      });
      setTimeout(() => {
        if (state.reader.restorePending) {
          applyScrollTarget();
          cancelRestore();
        }
      }, 2200);
    } else {
      window.scrollTo({ top: 0, behavior: 'instant' });
    }
  }

  function restartCurrentChapter() {
    const r = state.reader;
    stopAutoScroll();
    r.restorePending = false;
    r.resumeScrollRatio = null;
    r.resumeScrollY = null;
    r.pageIndex = 0;
    if (r.mode === 'strip') {
      window.scrollTo({ top: 0, behavior: 'instant' });
      updateReaderProgressBar();
    } else {
      renderReaderView();
    }
    flushActiveProgress(false, true);
    toast('Restarted chapter from the beginning');
  }

  function toggleAutoScroll() {
    const r = state.reader;
    if (r.autoPlaying) {
      stopAutoScroll();
      renderAutoplayButton();
      return;
    }
    r.autoPlaying = true;
    renderAutoplayButton();

    if (r.mode !== 'strip' || r.prefs.autoScrollMode === 'step') {
      const stepDelay = Math.max(1200, Math.round((300 / Math.max(40, r.prefs.autoScrollSpeed)) * 1800));
      r.autoStepTimer = setInterval(() => {
        if (state.route !== 'reader' || !state.reader.autoPlaying) {
          stopAutoScroll();
          return;
        }
        if (r.mode === 'strip') {
          window.scrollBy({ top: Math.round(window.innerHeight * 0.72), behavior: 'smooth' });
        } else {
          stepReaderPage(1);
        }
      }, stepDelay);
      return;
    }

    r.lastTick = performance.now();
    const tick = (now) => {
      if (state.route !== 'reader' || !state.reader.autoPlaying) return;
      const dt = Math.min(0.1, (now - r.lastTick) / 1000);
      r.lastTick = now;
      window.scrollBy(0, r.prefs.autoScrollSpeed * dt);
      if (window.scrollY + window.innerHeight >= document.documentElement.scrollHeight - 4) {
        stopAutoScroll();
        renderAutoplayButton();
        toast('Reached end of chapter');
        return;
      }
      r.autoRaf = requestAnimationFrame(tick);
    };
    r.autoRaf = requestAnimationFrame(tick);
  }

  function renderAutoplayButton() {
    const btn = document.getElementById('dockAutoplayBtn');
    if (!btn) return;
    btn.classList.toggle('active', state.reader.autoPlaying);
    btn.innerHTML = state.reader.autoPlaying
      ? `<svg viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/></svg>`
      : `<svg viewBox="0 0 24 24" fill="currentColor"><polygon points="6,4 20,12 6,20"/></svg>`;
  }

  function openReaderChaptersModal() {
    state.reader.modalSearch = '';
    renderReaderChaptersModalBody(true);
    readerChaptersDialog.showModal();
    requestAnimationFrame(() => {
      const activeItem = readerChaptersBody.querySelector('.ch-modal-item.active');
      if (activeItem && typeof activeItem.scrollIntoView === 'function') {
        try { activeItem.scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (_) {
          try { activeItem.scrollIntoView({ block: 'center' }); } catch (__) { }
        }
      }
    });
  }

  function renderReaderChaptersModalBody(focusCurrent = false) {
    const r = state.reader;
    const all = state.mangaChapters;
    const groups = getUniqueGroups(all);
    const activeCh = all[r.chapterIndex];
    const sub = document.getElementById('chaptersModalSub');
    if (sub) sub.textContent = r.lockGroup && r.lockedGroupName ? `Locked group: ${r.lockedGroupName}` : `${state.mangaDetail?.title || ''}`;

    let filtered = all.map((c, origIdx) => ({ c, origIdx })).filter(({ c }) => c.readable);
    if (r.modalGroupFilter) {
      filtered = filtered.filter(({ c }) => (c.scanId || c.group) === r.modalGroupFilter);
    }
    if (r.modalSearch.trim()) {
      const needle = r.modalSearch.trim().toLowerCase();
      filtered = filtered.filter(({ c }) =>
        String(c.chapter || '').toLowerCase().includes(needle)
        || String(c.title || '').toLowerCase().includes(needle)
        || String(c.group || '').toLowerCase().includes(needle)
      );
    }

    filtered.sort((a, b) => {
      let cmp = 0;
      if (r.modalSort === 'date') {
        cmp = Number(a.c.createdAt || 0) - Number(b.c.createdAt || 0);
      } else if (r.modalSort === 'group') {
        cmp = String(a.c.group || '').localeCompare(String(b.c.group || ''));
      } else {
        cmp = parseChapterNum(a.c.chapter, a.origIdx) - parseChapterNum(b.c.chapter, b.origIdx);
      }
      return r.modalAsc ? cmp : -cmp;
    });

    const pageSize = 20;
    const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
    if (focusCurrent && activeCh) {
      const activePos = filtered.findIndex(({ c }) => c.id === activeCh.id);
      if (activePos >= 0) {
        r.modalPage = Math.floor(activePos / pageSize) + 1;
      }
    }
    r.modalPage = Math.max(1, Math.min(r.modalPage, totalPages));
    const slice = filtered.slice((r.modalPage - 1) * pageSize, r.modalPage * pageSize);

    const maxBtns = 7;
    const halfWin = Math.floor(maxBtns / 2);
    let pgStart = Math.max(1, r.modalPage - halfWin);
    let pgEnd = Math.min(totalPages, pgStart + maxBtns - 1);
    pgStart = Math.max(1, pgEnd - maxBtns + 1);
    const pagerNums = [];
    for (let pg = pgStart; pg <= pgEnd; pg++) pagerNums.push(pg);

    readerChaptersBody.innerHTML = `
      <div class="modal-search-row">
        <input id="chModalSearch" type="search" placeholder="Filter chapter or group..." value="${esc(r.modalSearch)}">
        <select id="chModalGroup">
          <option value="">All groups</option>
          ${groups.map((g) => `<option value="${esc(g.id)}" ${r.modalGroupFilter === g.id ? 'selected' : ''}>${esc(g.name)} (${g.count})</option>`).join('')}
        </select>
      </div>

      <div class="seg-tabs">
        ${[
        ['chapter', 'Chapter'],
        ['date', 'Date'],
        ['group', 'Group'],
      ].map(([k, lbl]) => `
          <button class="seg-tab ${r.modalSort === k ? 'active' : ''}" data-ch-sort="${k}" type="button">
            ${r.modalSort === k ? (r.modalAsc ? '↑ ' : '↓ ') : ''}${lbl}
          </button>`).join('')}
      </div>

      <label class="lock-group-row">
        <input id="lockGroupChk" type="checkbox" ${r.lockGroup ? 'checked' : ''}>
        <span>Lock to this group when prev, next chap${r.lockedGroupName ? ` (<strong>${esc(r.lockedGroupName)}</strong>)` : ''}</span>
      </label>

      <div class="btn-row" style="margin-bottom:10px">
        <button class="btn btn-sm" id="modalRestartChBtn" type="button">${PHI_RESET_SVG}<span>Restart Ch.${esc(activeCh?.chapter || '?')}</span></button>
        <button class="btn btn-sm" id="modalRestartSeriesBtn" type="button">${PHI_RESET_SVG}<span>Start Ch. 1</span></button>
        <button class="btn btn-sm btn-cyan" id="modalDlSeriesBtn" type="button">${PHI_DL_SVG}<span>Download</span></button>
      </div>

      <div class="chapters-modal-list">
        ${slice.map(({ c, origIdx }) => {
        const isCur = activeCh && c.id === activeCh.id;
        const rel = formatRelativeTime(c.createdAt);
        return `
            <button class="ch-modal-item ${isCur ? 'active' : ''}" data-pick-ch="${origIdx}" type="button">
              <strong>Ch.${esc(c.chapter || '?')}${c.title ? ` — ${esc(c.title)}` : ''}</strong>
              <span class="ch-modal-meta">${esc(c.group)}${rel ? ` · ${esc(rel)}` : ''} · ${c.pages}p</span>
            </button>
          `;
      }).join('') || `<div class="empty-state">No chapters match filter.</div>`}
      </div>

      ${totalPages > 1 ? `
      <div class="pager-row">
        ${pgStart > 1 ? `<button class="pager-btn" data-ch-pg="${Math.max(1, r.modalPage - 1)}" type="button" aria-label="Previous page">‹</button>` : ''}
        ${pagerNums.map((pg) => `<button class="pager-btn ${r.modalPage === pg ? 'active' : ''}" data-ch-pg="${pg}" type="button">${pg}</button>`).join('')}
        ${pgEnd < totalPages ? `<button class="pager-btn" data-ch-pg="${Math.min(totalPages, r.modalPage + 1)}" type="button" aria-label="Next page">›</button>` : ''}
      </div>` : ''}
    `;

    document.getElementById('chModalSearch').addEventListener('input', (e) => {
      const inp = e.target;
      const selStart = typeof inp.selectionStart === 'number' ? inp.selectionStart : inp.value.length;
      const selEnd = typeof inp.selectionEnd === 'number' ? inp.selectionEnd : selStart;
      state.reader.modalSearch = inp.value;
      state.reader.modalPage = 1;
      renderReaderChaptersModalBody();
      const nextInp = document.getElementById('chModalSearch');
      if (nextInp) {
        nextInp.focus();
        try {
          nextInp.setSelectionRange(selStart, selEnd);
        } catch (_) { }
      }
    });
    document.getElementById('chModalGroup').addEventListener('change', (e) => {
      state.reader.modalGroupFilter = e.target.value;
      state.reader.modalPage = 1;
      renderReaderChaptersModalBody();
    });
    readerChaptersBody.querySelectorAll('[data-ch-sort]').forEach((b) => {
      b.addEventListener('click', () => {
        if (state.reader.modalSort === b.dataset.chSort) state.reader.modalAsc = !state.reader.modalAsc;
        else { state.reader.modalSort = b.dataset.chSort; state.reader.modalAsc = false; }
        renderReaderChaptersModalBody();
      });
    });
    document.getElementById('modalRestartChBtn')?.addEventListener('click', () => {
      readerChaptersDialog.close();
      restartCurrentChapter();
    });
    document.getElementById('modalDlSeriesBtn')?.addEventListener('click', () => {
      readerChaptersDialog.close();
      openMangaDownloadModal(state.mangaDetail, state.mangaChapters);
    });
    document.getElementById('modalRestartSeriesBtn')?.addEventListener('click', () => {
      readerChaptersDialog.close();
      const firstReadable = state.mangaChapters.findIndex((c) => c.readable);
      if (firstReadable >= 0) {
        safeRun(() => openChapterReader(firstReadable, state.reader.mode, true));
      }
    });
    document.getElementById('lockGroupChk').addEventListener('change', (e) => {
      state.reader.lockGroup = e.target.checked;
      if (e.target.checked && activeCh) {
        state.reader.lockedGroupId = activeCh.scanId || activeCh.group || '';
        state.reader.lockedGroupName = activeCh.group || '';
      }
      renderReaderChaptersModalBody();
    });
    readerChaptersBody.querySelectorAll('[data-pick-ch]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const idx = Number(btn.dataset.pickCh);
        readerChaptersDialog.close();
        safeRun(() => openChapterReader(idx, state.reader.mode, true));
      });
    });
    readerChaptersBody.querySelectorAll('[data-ch-pg]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.reader.modalPage = Number(btn.dataset.chPg);
        renderReaderChaptersModalBody();
      });
    });
  }

  function openReaderSettingsModal() {
    renderReaderSettingsModalBody();
    readerSettingsDialog.showModal();
  }

  function renderReaderSettingsModalBody() {
    const p = state.reader.prefs;
    readerSettingsBody.innerHTML = `
      <div class="setting-block">
        <span class="setting-label">Reading Direction</span>
        <div class="seg-btn-row cols-3">
          <button class="seg-btn ${p.direction === 'ltr' ? 'active' : ''}" data-dir="ltr" type="button">→| LTR</button>
          <button class="seg-btn ${p.direction === 'rtl' ? 'active' : ''}" data-dir="rtl" type="button">|← RTL</button>
          <button class="seg-btn ${p.direction === 'strip' || p.direction === 'auto' ? 'active' : ''}" data-dir="strip" type="button">↓ Strip</button>
        </div>
      </div>

      <div class="setting-block">
        <span class="setting-label">Strip Margin &amp; Width</span>
        <div class="stepper-row">
          <div class="stepper-box">
            <button id="gapDecBtn" type="button">−</button>
            <span id="gapValText">${p.stripGap}</span>
            <button id="gapIncBtn" type="button">+</button>
          </div>
          <button class="btn btn-sm" id="gapResetBtn" type="button">Reset</button>
        </div>
        <div class="range-row">
          <input id="setWidthRange" type="range" min="440" max="1280" step="20" value="${p.widthPx}">
          <span style="font-family:var(--font-mono);font-size:12px" id="widthValText">${p.widthPx}px</span>
        </div>
      </div>

      <div class="setting-block">
        <span class="setting-label">Auto-Scroll Mode</span>
        <div class="seg-btn-row cols-2">
          <button class="seg-btn ${p.autoScrollMode === 'continuous' ? 'active' : ''}" data-as-mode="continuous" type="button">◉ Continuous</button>
          <button class="seg-btn ${p.autoScrollMode === 'step' ? 'active' : ''}" data-as-mode="step" type="button">○ Step</button>
        </div>
        <div class="range-row">
          <input id="autoSpeedRange" type="range" min="40" max="420" step="10" value="${p.autoScrollSpeed}">
          <span style="font-family:var(--font-mono);font-size:12px" id="autoSpeedText">${p.autoScrollSpeed} px/s</span>
        </div>
      </div>

      <div class="setting-block">
        <span class="setting-label">Progress Bar</span>
        <div class="seg-btn-row cols-5">
          ${[
        ['left', '|←'],
        ['top', '⊤'],
        ['bottom', '⊥'],
        ['right', '→|'],
        ['none', '⊘'],
      ].map(([pos, icon]) => `<button class="seg-btn ${p.progressPos === pos ? 'active' : ''}" data-prog-pos="${pos}" type="button">${icon}</button>`).join('')}
        </div>
      </div>

      <div class="setting-block">
        <span class="setting-label">Preload Images</span>
        <div class="seg-btn-row cols-2">
          <button class="seg-btn ${p.preloadMode === 'some' ? 'active' : ''}" data-preload="some" type="button">Preload some</button>
          <button class="seg-btn ${p.preloadMode === 'all' ? 'active' : ''}" data-preload="all" type="button">Preload all</button>
        </div>
      </div>

      <div class="setting-block">
        <span class="setting-label">Hide Controls</span>
        <div class="seg-btn-row cols-2">
          <button class="seg-btn ${p.hideMode === 'single' ? 'active' : ''}" data-hide="single" type="button">Single tap</button>
          <button class="seg-btn ${p.hideMode === 'double' ? 'active' : ''}" data-hide="double" type="button">Double tap</button>
        </div>
      </div>

      <div class="setting-block">
        <label class="lock-group-row" style="border-bottom:none;padding:4px 0">
          <input id="greyscaleChk" type="checkbox" ${p.greyscale ? 'checked' : ''}>
          <span>Greyscale pages</span>
        </label>
        <span class="setting-label" style="margin-top:8px">Dim Pages</span>
        <div class="range-row">
          <input id="dimRange" type="range" min="0" max="70" step="5" value="${p.dimPercent}">
          <span style="font-family:var(--font-mono);font-size:12px" id="dimValText">${p.dimPercent}%</span>
        </div>
      </div>
    `;

    readerSettingsBody.querySelectorAll('[data-dir]').forEach((b) => {
      b.addEventListener('click', () => {
        p.direction = b.dataset.dir;
        state.reader.mode = resolveReaderMode();
        saveReaderPrefs();
        renderReaderView();
        renderReaderSettingsModalBody();
      });
    });
    document.getElementById('gapDecBtn').addEventListener('click', () => {
      p.stripGap = Math.max(0, p.stripGap - 4);
      saveReaderPrefs();
      document.getElementById('gapValText').textContent = p.stripGap;
      root.querySelector('.reader-strip')?.style.setProperty('--strip-gap', `${p.stripGap}px`);
    });
    document.getElementById('gapIncBtn').addEventListener('click', () => {
      p.stripGap = Math.min(64, p.stripGap + 4);
      saveReaderPrefs();
      document.getElementById('gapValText').textContent = p.stripGap;
      root.querySelector('.reader-strip')?.style.setProperty('--strip-gap', `${p.stripGap}px`);
    });
    document.getElementById('gapResetBtn').addEventListener('click', () => {
      p.stripGap = 0;
      p.widthPx = 820;
      saveReaderPrefs();
      renderReaderView();
      renderReaderSettingsModalBody();
    });
    document.getElementById('setWidthRange').addEventListener('input', (e) => {
      p.widthPx = Number(e.target.value);
      saveReaderPrefs();
      document.getElementById('widthValText').textContent = `${p.widthPx}px`;
      root.querySelector('.reader-strip')?.style.setProperty('--reader-width', `${p.widthPx}px`);
    });
    readerSettingsBody.querySelectorAll('[data-as-mode]').forEach((b) => {
      b.addEventListener('click', () => {
        p.autoScrollMode = b.dataset.asMode;
        saveReaderPrefs();
        renderReaderSettingsModalBody();
      });
    });
    document.getElementById('autoSpeedRange').addEventListener('input', (e) => {
      p.autoScrollSpeed = Number(e.target.value);
      saveReaderPrefs();
      document.getElementById('autoSpeedText').textContent = `${p.autoScrollSpeed} px/s`;
    });
    readerSettingsBody.querySelectorAll('[data-prog-pos]').forEach((b) => {
      b.addEventListener('click', () => {
        p.progressPos = b.dataset.progPos;
        saveReaderPrefs();
        const bar = document.getElementById('readerProgressBar');
        if (bar) bar.className = `reader-progress-bar pos-${p.progressPos}`;
        renderReaderSettingsModalBody();
      });
    });
    readerSettingsBody.querySelectorAll('[data-preload]').forEach((b) => {
      b.addEventListener('click', () => {
        p.preloadMode = b.dataset.preload;
        saveReaderPrefs();
        renderReaderSettingsModalBody();
      });
    });
    readerSettingsBody.querySelectorAll('[data-hide]').forEach((b) => {
      b.addEventListener('click', () => {
        p.hideMode = b.dataset.hide;
        saveReaderPrefs();
        renderReaderView();
        renderReaderSettingsModalBody();
      });
    });
    document.getElementById('greyscaleChk').addEventListener('change', (e) => {
      p.greyscale = e.target.checked;
      saveReaderPrefs();
      applyReaderVisualFilters();
    });
    document.getElementById('dimRange').addEventListener('input', (e) => {
      p.dimPercent = Number(e.target.value);
      saveReaderPrefs();
      document.getElementById('dimValText').textContent = `${p.dimPercent}%`;
      applyReaderVisualFilters();
    });
  }

  function stepReaderPage(dir) {
    const r = state.reader;
    if (r.mode === 'strip') return;
    const step = r.mode === 'double' ? 2 : 1;
    const next = r.pageIndex + dir * step;
    if (next < 0) {
      stepChapter(-1);
    } else if (next >= r.pages.length) {
      stepChapter(1);
    } else {
      r.pageIndex = next;
      renderReaderView();
      flushActiveProgress(false);
    }
  }

  function stepChapter(dir) {
    const idx = getAdjacentChapterIndex(dir);
    if (idx >= 0) {
      safeRun(() => openChapterReader(idx, state.reader.mode, false));
    } else if (state.reader.lockGroup && state.reader.lockedGroupName) {
      toast(`No ${dir > 0 ? 'next' : 'previous'} chapter for ${state.reader.lockedGroupName}`);
    } else {
      toast(dir > 0 ? 'No newer in-app chapter' : 'Already at first chapter');
    }
  }

  // ---------- Tracking Controls (AniList / MyAnimeList / Google / Local Statuses) ----------
  function getTrackStatusOptions(mediaType) {
    const isAnime = String(mediaType || '').toLowerCase() === 'anime';
    return [
      ['', 'Track: Not Added'],
      [isAnime ? 'watching' : 'reading', isAnime ? 'Watching' : 'Reading'],
      [isAnime ? 'plan_to_watch' : 'plan_to_read', isAnime ? 'Plan to Watch' : 'Plan to Read'],
      ['completed', 'Completed'],
      ['on_hold', 'On Hold'],
      ['dropped', 'Dropped'],
    ];
  }

  function formatTrackStatusLabel(status, mediaType) {
    const norm = String(status || '').toLowerCase();
    const match = getTrackStatusOptions(mediaType).find(([k]) => k === norm);
    return match ? match[1] : (norm || 'Tracked');
  }

  function getConnectedTrackerNames() {
    const t = state.trackers || {};
    const names = [];
    if (t.anilist?.connected) names.push('AniList');
    if (t.mal?.connected) names.push('MAL');
    if (t.google?.connected) names.push('Google');
    return names;
  }

  async function saveTrackedEntry(entry) {
    state.library = await api('/api/library/track', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(entry),
    });
    return state.library;
  }

  function clampTrackedProgress(progress, totalCount) {
    const p = Math.max(0, Math.floor(Number(progress || 0)));
    const tc = Math.max(0, Math.floor(Number(totalCount || 0)));
    return tc > 0 ? Math.min(p, tc) : p;
  }

  function renderAndBindInlineTracker(mountId, meta) {
    const mount = document.getElementById(mountId);
    if (!mount || !meta?.key) return;
    const isAnime = meta.mediaType === 'anime';
    const trackedMap = state.library?.trackedItems || {};
    const cur = trackedMap[meta.key] || {};
    const status = cur.status || '';
    const score = Math.round(Number(cur.score || 0));
    const totalCount = Math.max(0, Number(meta.totalCount || cur.totalCount || 0));
    const progress = clampTrackedProgress(cur.progress ?? (status ? meta.currentProgress : 0), totalCount);
    const atMax = totalCount > 0 && progress >= totalCount;
    const unit = isAnime ? 'Ep' : 'Ch';
    const connectedNames = getConnectedTrackerNames();
    const opts = getTrackStatusOptions(meta.mediaType);

    mount.innerHTML = `
      <div class="tracker-bar">
        <select class="select-pill" data-trk-status aria-label="Tracking Status">
          ${opts.map(([val, lbl]) => `<option value="${val}" ${status === val ? 'selected' : ''}>${esc(lbl)}</option>`).join('')}
        </select>
        <select class="select-pill" data-trk-score style="max-width:110px" aria-label="Score">
          <option value="0" ${score === 0 ? 'selected' : ''}>Score: —</option>
          ${[10, 9, 8, 7, 6, 5, 4, 3, 2, 1].map((n) => `<option value="${n}" ${score === n ? 'selected' : ''}>★ ${n}/10</option>`).join('')}
        </select>
        <button class="btn btn-sm" data-trk-inc type="button" ${atMax ? 'disabled' : ''} title="${atMax ? `At maximum (${progress}/${totalCount})` : `Increment tracked ${unit}`}">
          ${unit} ${progress}${totalCount ? `/${totalCount}` : ''}${atMax ? ' · Max' : ' (+1)'}
        </button>
        <button class="tracker-pill-tag ${connectedNames.length ? 'linked' : ''}" data-open-trackers type="button" title="Configure AniList / MyAnimeList / Google Sync">
          ${connectedNames.length ? `Synced: ${esc(connectedNames.join(' · '))}` : '+ Link AniList / MAL'}
        </button>
      </div>
    `;

    const buildPayload = (overrides = {}) => ({
      key: meta.key,
      mediaType: meta.mediaType,
      anilistId: Number(meta.anilistId || 0),
      malId: Number(meta.malId || 0),
      mangadexId: meta.mangadexId || '',
      title: meta.title || '',
      coverUrl: meta.coverUrl || '',
      totalCount,
      status: status || (isAnime ? 'watching' : 'reading'),
      progress,
      score,
      ...overrides,
    });

    mount.querySelector('[data-trk-status]').addEventListener('change', async (e) => {
      const nextStatus = e.target.value;
      const safeInitProg = clampTrackedProgress(progress || meta.currentProgress || 1, totalCount);
      await saveTrackedEntry(buildPayload({ status: nextStatus || 'remove', progress: safeInitProg }));
      toast(nextStatus ? `List updated: ${formatTrackStatusLabel(nextStatus, meta.mediaType)}` : 'Removed from tracked list');
      renderAndBindInlineTracker(mountId, meta);
    });
    mount.querySelector('[data-trk-score]').addEventListener('change', async (e) => {
      const nextScore = Number(e.target.value || 0);
      await saveTrackedEntry(buildPayload({ score: nextScore, status: status || (isAnime ? 'watching' : 'reading') }));
      toast(nextScore ? `Rated ★ ${nextScore}/10` : 'Cleared score');
      renderAndBindInlineTracker(mountId, meta);
    });
    mount.querySelector('[data-trk-inc]').addEventListener('click', async () => {
      if (totalCount > 0 && progress >= totalCount) {
        toast(`Already at limit (${progress}/${totalCount})`);
        return;
      }
      const nextProg = clampTrackedProgress(Math.max(1, progress + 1), totalCount);
      const nextStatus = (totalCount && nextProg >= totalCount) ? 'completed' : (status || (isAnime ? 'watching' : 'reading'));
      await saveTrackedEntry(buildPayload({ progress: nextProg, status: nextStatus }));
      toast(`Updated progress: ${unit} ${nextProg}`);
      renderAndBindInlineTracker(mountId, meta);
    });
    mount.querySelector('[data-open-trackers]').addEventListener('click', () => openTrackersModal());
  }

  // ---------- Release Schedule (Home Countdowns + Weekly Estimated Schedule) ----------
  function localDayKeyFromMs(ms) {
    const d = new Date(ms);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  }

  function getMondayStart(dateObj) {
    const d = new Date(dateObj.getFullYear(), dateObj.getMonth(), dateObj.getDate());
    const day = d.getDay(); // 0 Sun .. 6 Sat
    const diff = day === 0 ? -6 : (1 - day);
    d.setDate(d.getDate() + diff);
    return d;
  }

  function renderScheduleCard(item) {
    const airingMs = Number(item.airingAt || 0) > 0 ? Number(item.airingAt) * 1000 : Date.parse(item.airingIso || item.subTime || item.jpnTime || '');
    const validMs = Number.isFinite(airingMs) && airingMs > 0;
    const countdown = validMs ? formatCountdown(airingMs) : 'Check schedule';
    const d = validMs ? new Date(airingMs) : null;
    const dayStr = d ? d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false }) : '';
    const dowStr = d ? d.toLocaleDateString([], { weekday: 'short' }) : '';
    const openEp = validMs && airingMs <= Date.now() ? String(item.episode || 1) : '';
    return `
      <button class="schedule-card" type="button"
        data-sched-open="1"
        data-sched-id="${esc(item.anilistId || '')}"
        data-sched-title="${esc(item.title || '')}"
        data-sched-ep="${esc(openEp)}"
        data-sched-cover="${esc(item.imageUrl || item.coverUrl || '')}">
        <img src="${esc(phiCoverSrc(item.imageUrl || item.coverUrl, 'anime', item.malId || '', item.anilistId || '', item.title || ''))}" alt="${esc(item.title)}" loading="lazy" onerror="${phiImgErrAttr('anime', item.malId || '', item.anilistId || '', item.title || '')}">
        <div style="min-width:0;flex:1">
          <div style="font-weight:700;font-size:14px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(item.title)}</div>
          <div style="font-size:12px;color:var(--text-muted);margin:4px 0">
            ${item.episode ? `EP ${esc(item.episode)}` : 'Upcoming'} ${dowStr ? `· ${esc(dowStr)} ${esc(dayStr)}` : ''}
          </div>
          <div style="font-family:var(--font-mono);font-size:12px;color:var(--cyan)">${esc(countdown)}</div>
        </div>
      </button>
    `;
  }

  function bindScheduleCardClicks(container) {
    container.querySelectorAll('[data-sched-open]').forEach((btn) => {
      btn.addEventListener('click', () => {
        safeRun(() => openAnimeWatch({
          kind: 'anime',
          anilistId: Number(btn.dataset.schedId || 0),
          title: btn.dataset.schedTitle || '',
          episode: btn.dataset.schedEp || '',
          coverUrl: btn.dataset.schedCover || '',
        }));
      });
    });
  }

  function formatCountdown(tsOrIso) {
    const targetMs = typeof tsOrIso === 'number' ? tsOrIso : Date.parse(tsOrIso);
    if (!Number.isFinite(targetMs) || targetMs <= 0) return 'TBA';
    const ms = targetMs - Date.now();
    if (ms <= 0) {
      const agoMins = Math.floor(Math.abs(ms) / 60000);
      if (agoMins < 60) return agoMins <= 2 ? 'Airing now' : `Aired ${agoMins}m ago`;
      const agoHrs = Math.floor(agoMins / 60);
      return agoHrs < 24 ? `Aired ${agoHrs}h ago` : 'Aired';
    }
    const totalMins = Math.floor(ms / 60000);
    const hrs = Math.floor(totalMins / 60);
    const days = Math.floor(hrs / 24);
    const remH = hrs % 24;
    const mins = totalMins % 60;
    if (days > 0) return `Next in ${days}d ${remH}h`;
    if (remH > 0) return `Next in ${remH}h ${mins}m`;
    return `Next in ${Math.max(1, mins)}m`;
  }

  async function renderScheduleView(query = '') {
    state.route = 'schedule';
    setNavActive('schedule');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();

    const sState = state.schedule;
    sState.query = query;
    const today = new Date();
    const todayKey = localDayKeyFromMs(today.getTime());
    const monday = getMondayStart(today);
    monday.setDate(monday.getDate() + sState.weekOffset * 7);
    const days = Array.from({ length: 7 }, (_, i) => {
      const d = new Date(monday);
      d.setDate(monday.getDate() + i);
      return {
        dateObj: d,
        key: localDayKeyFromMs(d.getTime()),
        monthDay: d.toLocaleDateString('en-US', { month: 'short', day: '2-digit' }).toUpperCase(),
        dow: d.toLocaleDateString('en-US', { weekday: 'short' }).toUpperCase(),
      };
    });
    if (!sState.selectedDayKey || !days.some((x) => x.key === sState.selectedDayKey)) {
      sState.selectedDayKey = days.some((x) => x.key === todayKey) ? todayKey : days[0].key;
    }

    const weekStartSec = Math.floor(monday.getTime() / 1000) - 3600;
    const weekEndSec = Math.floor(monday.getTime() / 1000) + 7 * 86400 + 3600;
    const cacheKey = `${weekStartSec}|${weekEndSec}`;

    if (!query && !sState.weekCache.has(cacheKey)) {
      root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading weekly airing schedule...</p></div>`;
    }

    let items = [];
    if (query) {
      const res = await api(`/api/anime/nextep?q=${encodeURIComponent(query)}`);
      items = res.items || [];
    } else if (sState.weekCache.has(cacheKey)) {
      items = sState.weekCache.get(cacheKey);
    } else {
      const res = await api(`/api/schedule/week?start=${weekStartSec}&end=${weekEndSec}`);
      items = res.items || [];
      sState.weekCache.set(cacheKey, items);
    }

    const visibleRows = query
      ? items
      : items
        .filter((it) => localDayKeyFromMs(Number(it.airingAt || 0) * 1000) === sState.selectedDayKey)
        .sort((a, b) => Number(a.airingAt || 0) - Number(b.airingAt || 0));

    const nowClockStr = () => new Date().toLocaleString();

    root.innerHTML = `
      <section class="sched-board">
        <div class="sched-header">
          <div class="sched-title-row">
            <div class="sched-title-group">
              <h2>Estimated Schedule</h2>
              <span class="sched-clock" id="schedLiveClock">- Now: ${esc(nowClockStr())}</span>
            </div>
            <form id="schedSearchForm" class="sched-search-form">
              <input id="schedInput" class="select-pill" style="width:auto;min-width:175px" value="${esc(query)}" placeholder="Search anime countdown...">
              <button class="btn btn-sm btn-primary" type="submit">Find</button>
              ${(query || sState.weekOffset !== 0 || sState.selectedDayKey !== todayKey)
        ? `<button class="btn btn-sm" id="schedTodayBtn" type="button">Today</button>`
        : ''}
            </form>
          </div>

          ${!query ? `
          <div class="sched-week-bar" role="tablist" aria-label="Week days">
            <button class="sched-nav-btn" id="schedPrevWeekBtn" type="button" aria-label="Previous week">‹</button>
            ${days.map((d) => `
              <button class="sched-day-btn ${d.key === sState.selectedDayKey ? 'is-active' : ''} ${d.key === todayKey ? 'is-today' : ''}"
                data-sched-day="${esc(d.key)}" type="button" role="tab" aria-selected="${d.key === sState.selectedDayKey}">
                <span class="sched-date">${esc(d.monthDay)}</span>
                <span class="sched-dow">${esc(d.dow)}</span>
              </button>`).join('')}
            <button class="sched-nav-btn" id="schedNextWeekBtn" type="button" aria-label="Next week">›</button>
          </div>` : ''}
        </div>

        <div class="sched-list">
          ${visibleRows.length ? visibleRows.map((it) => {
          const ms = Number(it.airingAt || 0) * 1000;
          const d = new Date(ms);
          const timeTxt = d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false });
          const datePrefix = query ? `${d.toLocaleDateString([], { weekday: 'short', month: 'short', day: 'numeric' })} ` : '';
          const relTxt = formatCountdown(ms);
          const isFuture = ms > Date.now();
          const openEp = !isFuture ? String(it.episode || 1) : '';
          return `
              <div class="sched-row">
                <span class="sched-time">${esc(timeTxt)}</span>
                <div class="sched-main">
                  <div class="sched-title">${esc(it.title)}</div>
                  <div class="sched-subline ${isFuture ? 'upcoming' : ''}">
                    ${esc(datePrefix)}${esc(it.format || 'TV')} · ${esc(relTxt)}
                  </div>
                </div>
                <button class="sched-ep-btn" type="button"
                  data-sched-open="1"
                  data-sched-id="${esc(it.anilistId || '')}"
                  data-sched-title="${esc(it.title || '')}"
                  data-sched-ep="${esc(openEp)}"
                  data-sched-cover="${esc(it.coverUrl || '')}">
                  ▶ Episode ${esc(it.episode || 1)}
                </button>
              </div>`;
        }).join('') : `<div class="empty-state" style="margin:18px">No scheduled broadcasts found for this ${query ? 'search' : 'day'}.</div>`}
        </div>
      </section>
    `;

    stopScheduleClock();
    sState.clockTimer = setInterval(() => {
      if (state.route !== 'schedule') { stopScheduleClock(); return; }
      const el = document.getElementById('schedLiveClock');
      if (el) el.textContent = `- Now: ${nowClockStr()}`;
    }, 1000);

    bindScheduleCardClicks(root);
    document.getElementById('schedSearchForm').addEventListener('submit', (e) => {
      e.preventDefault();
      renderScheduleView(document.getElementById('schedInput').value.trim());
    });
    document.getElementById('schedTodayBtn')?.addEventListener('click', () => {
      sState.weekOffset = 0;
      sState.selectedDayKey = todayKey;
      renderScheduleView('');
    });
    document.getElementById('schedPrevWeekBtn')?.addEventListener('click', () => {
      sState.weekOffset -= 1;
      sState.selectedDayKey = '';
      renderScheduleView('');
    });
    document.getElementById('schedNextWeekBtn')?.addEventListener('click', () => {
      sState.weekOffset += 1;
      sState.selectedDayKey = '';
      renderScheduleView('');
    });
    root.querySelectorAll('[data-sched-day]').forEach((btn) => {
      btn.addEventListener('click', () => {
        sState.selectedDayKey = btn.dataset.schedDay;
        renderScheduleView('');
      });
    });
  }

  function ensureAnimeDownloadDialog() {
    let dlg = document.getElementById('animeDownloadDialog');
    if (dlg) return dlg;
    dlg = document.createElement('dialog');
    dlg.id = 'animeDownloadDialog';
    dlg.className = 'modal-dialog phi-anime-dl-dialog';
    dlg.innerHTML = `
      <div class="modal-header">
        <div>
          <span class="eyebrow">Download Episode</span>
          <h2 id="anDlTitle">Download</h2>
        </div>
        <button class="icon-close" id="closeAnimeDlBtn" type="button" aria-label="Close">✕</button>
      </div>
      <div class="modal-body" id="animeDlBody"></div>
    `;
    document.body.appendChild(dlg);
    dlg.querySelector('#closeAnimeDlBtn')?.addEventListener('click', () => dlg.close());
    dlg.addEventListener('click', (e) => {
      if (e.target === dlg) dlg.close();
    });
    return dlg;
  }

  async function startAnimeEpisodeDownload(stream, subUrl) {
    const w = state.watch;
    const btn = document.getElementById('downloadEpBtn');
    if (btn) { btn.disabled = true; setPwDownloadBtnHtml(PHI_DL_SVG, 'Starting...'); }
    try {
      await api('/api/downloads/start', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          miruroId: w.miruroId,
          anilistId: String(w.anilistId || ''),
          title: w.title,
          episode: w.currentEp,
          mode: w.mode,
          quality: stream.quality,
          coverUrl: w.detail?.coverUrl || '',
          directUrl: stream.directUrl,
          audioUrl: stream.audioUrl || '',
          format: stream.format,
          referer: stream.referer || '',
          origin: stream.origin || '',
          subUrl: subUrl || '',
        }),
      });
      toast(`Downloading ${w.title} EP ${w.currentEp} (${stream.quality || 'Auto'})...`);
      refreshDownloadButtonState();
    } catch (e) {
      toast(`Download failed: ${e.message}`);
      if (btn) { btn.disabled = false; setPwDownloadBtnHtml(PHI_DL_SVG, 'Download'); }
    }
  }

  async function runBulkAnimeDownloads(episodesToDl, opts) {
    const w = state.watch;
    const list = (episodesToDl || []).filter(Boolean);
    if (!list.length) return;
    let queued = 0;
    let failed = 0;
    let cursor = 0;
    const resolveWorkers = Math.min(6, list.length);
    toast(`Starting download of ${list.length} episode${list.length === 1 ? '' : 's'}...`);

    const worker = async () => {
      while (cursor < list.length) {
        const ep = String(list[cursor++]);
        try {
          const qs = new URLSearchParams({
            id: w.miruroId,
            ep,
            mode: w.mode,
            quality: opts.quality || 'best',
            title: w.title,
            nth: String(w.searchIndex || 1),
          });
          const epData = await api(`/api/anime/stream?${qs.toString()}`);
          const epStreams = (epData?.streams || []).filter(isVerifiedPlayableStream);
          if (!epStreams.length) { failed++; continue; }
          let pool = epStreams.map((s) => s);
          if (w.mode !== 'dub') {
            const typed = pool.filter((s) => opts.subType === 'soft' ? Boolean(s.isSoftSub) : !s.isSoftSub);
            if (typed.length) pool = typed;
          }
          const fixedPool = pool.filter((s) => !isAutoStreamQuality(s.quality, s));
          const pickFrom = fixedPool.length ? fixedPool : pool;
          let chosen = null;
          if (opts.quality && opts.quality !== 'best') {
            const wantNum = Number(String(opts.quality).replace(/\D+/g, ''));
            chosen = pickFrom.find((s) => qualityNumericValue(s.quality) === wantNum) || null;
          }
          if (!chosen) {
            for (const tgt of [720, 480, 1080, 360]) {
              chosen = pickFrom.find((s) => qualityNumericValue(s.quality) === tgt) || null;
              if (chosen) break;
            }
          }
          if (!chosen) chosen = pickFrom[0];
          let subUrl = '';
          if (w.mode !== 'dub' && chosen.isSoftSub && (epData.subtitles || []).length) {
            const epSubs = epData.subtitles;
            let matchedSub = null;
            if (opts.subLang) {
              matchedSub = epSubs.find((sb) => shortSubLabel(sb.label || sb.language).toLowerCase() === opts.subLang.toLowerCase());
            }
            if (!matchedSub) {
              const pIdx = pickPreferredSubtitleIndex(epSubs);
              matchedSub = pIdx >= 0 ? epSubs[pIdx] : epSubs[0];
            }
            subUrl = matchedSub?.directUrl || '';
          }
          await api('/api/downloads/start', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              miruroId: w.miruroId,
              anilistId: String(w.anilistId || ''),
              title: w.title,
              episode: ep,
              mode: w.mode,
              quality: chosen.quality,
              coverUrl: w.detail?.coverUrl || '',
              directUrl: chosen.directUrl,
              format: chosen.format,
              audioUrl: chosen.audioUrl || '',
              referer: chosen.referer || '',
              origin: chosen.origin || '',
              subUrl,
            }),
          });
          queued++;
          refreshDownloadButtonState();
        } catch (_) {
          failed++;
        }
      }
    };

    await Promise.all(Array.from({ length: resolveWorkers }, () => worker()));
    toast(failed > 0
      ? `Queued ${queued} episode${queued === 1 ? '' : 's'} (${failed} unavailable)`
      : `Queued ${queued} episode${queued === 1 ? '' : 's'}`);
    refreshDownloadButtonState();
  }

  function downloadCurrentEpisode() {
    const w = state.watch;
    const data = w.streamData;
    const allStreams = (data?.streams || []).filter(isVerifiedPlayableStream);
    if (!allStreams.length) {
      toast('Wait for the episode stream to load before downloading');
      return;
    }

    const dlg = ensureAnimeDownloadDialog();
    const titleEl = dlg.querySelector('#anDlTitle');
    const bodyEl = dlg.querySelector('#animeDlBody');
    const isDub = w.mode === 'dub';
    if (titleEl) titleEl.textContent = `${w.title}`;

    const hasSoft = allStreams.some((s) => Boolean(s.isSoftSub));
    const hasHard = allStreams.some((s) => !s.isSoftSub);
    const activeStream = allStreams[w.selectedStreamIdx] || allStreams[0];
    const { map: srvMap } = getServerSymbolMap(allStreams);
    const subs = data?.subtitles || [];
    const prefSubIdx = pickPreferredSubtitleIndex(subs);
    const allEps = (w.episodes || [w.currentEp]).map((e) => String(e));

    const fixedAvailHeights = Array.from(new Set(
      allStreams
        .filter((s) => !isAutoStreamQuality(s.quality, s))
        .map((s) => qualityNumericValue(s.quality))
        .filter((h) => h > 0)
    )).sort((a, b) => b - a);
    const defaultBulkQ = fixedAvailHeights.includes(720)
      ? '720'
      : (fixedAvailHeights.length ? String(fixedAvailHeights[0]) : 'best');

    const st = {
      tab: 'single',
      subType: isDub ? 'dub' : (activeStream?.isSoftSub ? (hasSoft ? 'soft' : 'hard') : (hasHard ? 'hard' : 'soft')),
      streamIdx: allStreams.indexOf(activeStream),
      subIdx: prefSubIdx >= 0 ? prefSubIdx : 0,
      bulkQuality: defaultBulkQ,
      bulkSubLang: (prefSubIdx >= 0 && subs[prefSubIdx]) ? shortSubLabel(subs[prefSubIdx].label || subs[prefSubIdx].language) : '',
      selectedEps: new Set([String(w.currentEp)]),
    };

    const qualitySortScore = (s) => {
      const m = String(s?.quality || '').match(/(\d{3,4})p/i);
      return m ? Number(m[1]) : 500;
    };

    const renderBody = () => {
      const pool = allStreams
        .map((s, idx) => ({ s, idx }))
        .filter(({ s }) => {
          if (isDub) return true;
          return st.subType === 'soft' ? Boolean(s.isSoftSub) : !s.isSoftSub;
        })
        .sort((a, b) => qualitySortScore(b.s) - qualitySortScore(a.s));

      if (!pool.some((x) => x.idx === st.streamIdx) && pool.length) {
        st.streamIdx = pool[0].idx;
      }

      const tabsHtml = `
        <div class="phi-an-dl-tabs" role="tablist">
          <button type="button" class="phi-an-dl-tab ${st.tab === 'single' ? 'active' : ''}" data-dl-tab="single" role="tab" aria-selected="${st.tab === 'single'}">EP ${esc(w.currentEp)}</button>
          <button type="button" class="phi-an-dl-tab ${st.tab === 'bulk' ? 'active' : ''}" data-dl-tab="bulk" role="tab" aria-selected="${st.tab === 'bulk'}">Bulk (${allEps.length})</button>
        </div>`;

      if (st.tab === 'bulk') {
        const orderedSel = allEps.filter((ep) => st.selectedEps.has(ep));
        const curIdx = Math.max(0, allEps.indexOf(String(w.currentEp)));
        bodyEl.innerHTML = `
          <div class="phi-an-dl-wrap">
            ${tabsHtml}
            <div class="phi-an-dl-group">
              <div class="phi-an-dl-bulk-head">
                <label class="phi-an-dl-label">Select Episodes</label>
                <span class="phi-an-dl-count">${orderedSel.length} selected</span>
              </div>
              <div class="phi-an-dl-quick">
                <button type="button" class="phi-an-dl-qbtn" data-bulk-q="all">All</button>
                <button type="button" class="phi-an-dl-qbtn" data-bulk-q="from">From EP ${esc(w.currentEp)}</button>
                <button type="button" class="phi-an-dl-qbtn" data-bulk-q="next5">Next 5</button>
                <button type="button" class="phi-an-dl-qbtn" data-bulk-q="next10">Next 10</button>
                <button type="button" class="phi-an-dl-qbtn" data-bulk-q="clear">Clear</button>
              </div>
              <div class="phi-an-dl-epgrid">
                ${allEps.map((ep) => `<button type="button" class="phi-an-dl-epbtn ${st.selectedEps.has(ep) ? 'active' : ''}" data-bulk-ep="${esc(ep)}">${esc(ep)}</button>`).join('')}
              </div>
            </div>

            ${!isDub ? `
            <div class="phi-an-dl-group">
              <label class="phi-an-dl-label">Subtitle Type</label>
              <div class="phi-an-dl-seg">
                <button type="button" class="phi-an-dl-seg-btn ${st.subType === 'soft' ? 'active' : ''}" data-dl-subtype="soft" ${!hasSoft ? 'disabled' : ''}>
                  Soft Sub
                  <small>${hasSoft ? 'Available on servers' : 'Unavailable'}</small>
                </button>
                <button type="button" class="phi-an-dl-seg-btn ${st.subType === 'hard' ? 'active' : ''}" data-dl-subtype="hard" ${!hasHard ? 'disabled' : ''}>
                  Hard Sub
                  <small>${hasHard ? 'Available on servers' : 'Unavailable'}</small>
                </button>
              </div>
            </div>` : ''}

            <div class="phi-an-dl-group">
              <label class="phi-an-dl-label" for="anDlBulkQSelect">Available Quality</label>
              <select class="select-pill phi-an-dl-select" id="anDlBulkQSelect">
                ${fixedAvailHeights.map((h) => `<option value="${h}" ${st.bulkQuality === String(h) ? 'selected' : ''}>${h}p</option>`).join('')}
                <option value="best" ${st.bulkQuality === 'best' ? 'selected' : ''}>Best available</option>
              </select>
            </div>

            ${(!isDub && st.subType === 'soft' && subs.length) ? `
            <div class="phi-an-dl-group">
              <label class="phi-an-dl-label" for="anDlBulkSubSelect">Preferred Subtitle</label>
              <select class="select-pill phi-an-dl-select" id="anDlBulkSubSelect">
                ${subs.map((sb) => {
          const lbl = shortSubLabel(sb.label || sb.language);
          return `<option value="${esc(lbl)}" ${lbl === st.bulkSubLang ? 'selected' : ''}>${esc(lbl)}</option>`;
        }).join('')}
              </select>
            </div>` : ''}

            <div class="phi-an-dl-actions">
              <button type="button" class="btn" id="anDlCancelBtn">Cancel</button>
              <button type="button" class="btn btn-primary" id="anDlBulkConfirmBtn" ${!orderedSel.length ? 'disabled' : ''}>${PHI_DL_SVG}<span>Download (${orderedSel.length})</span></button>
            </div>
          </div>
        `;
        bodyEl.querySelectorAll('[data-dl-tab]').forEach((b) => {
          b.addEventListener('click', () => { st.tab = b.dataset.dlTab; renderBody(); });
        });
        bodyEl.querySelectorAll('[data-bulk-q]').forEach((b) => {
          b.addEventListener('click', () => {
            const act = b.dataset.bulkQ;
            if (act === 'all') st.selectedEps = new Set(allEps);
            else if (act === 'from') st.selectedEps = new Set(allEps.slice(curIdx));
            else if (act === 'next5') st.selectedEps = new Set(allEps.slice(curIdx, curIdx + 5));
            else if (act === 'next10') st.selectedEps = new Set(allEps.slice(curIdx, curIdx + 10));
            else if (act === 'clear') st.selectedEps = new Set();
            renderBody();
          });
        });
        bodyEl.querySelectorAll('[data-bulk-ep]').forEach((b) => {
          b.addEventListener('click', () => {
            const ep = b.dataset.bulkEp;
            if (st.selectedEps.has(ep)) st.selectedEps.delete(ep);
            else st.selectedEps.add(ep);
            renderBody();
          });
        });
        bodyEl.querySelectorAll('[data-dl-subtype]').forEach((b) => {
          b.addEventListener('click', () => { st.subType = b.dataset.dlSubtype; renderBody(); });
        });
        bodyEl.querySelector('#anDlBulkQSelect')?.addEventListener('change', (e) => {
          st.bulkQuality = e.target.value;
        });
        bodyEl.querySelector('#anDlBulkSubSelect')?.addEventListener('change', (e) => {
          st.bulkSubLang = e.target.value;
        });
        bodyEl.querySelector('#anDlCancelBtn')?.addEventListener('click', () => dlg.close());
        bodyEl.querySelector('#anDlBulkConfirmBtn')?.addEventListener('click', () => {
          if (!orderedSel.length) return;
          const opts = { subType: st.subType, quality: st.bulkQuality, subLang: st.bulkSubLang };
          dlg.close();
          runBulkAnimeDownloads(orderedSel, opts);
        });
        return;
      }

      bodyEl.innerHTML = `
        <div class="phi-an-dl-wrap">
          ${tabsHtml}
          <div class="phi-an-dl-meta">${esc(isDub ? 'Dubbed audio' : 'Subtitled audio')} · Episode ${esc(w.currentEp)}</div>

          ${!isDub ? `
          <div class="phi-an-dl-group">
            <label class="phi-an-dl-label">Subtitle Type</label>
            <div class="phi-an-dl-seg">
              <button type="button" class="phi-an-dl-seg-btn ${st.subType === 'soft' ? 'active' : ''}" data-dl-subtype="soft" ${!hasSoft ? 'disabled' : ''}>
                Soft Sub
                <small>${hasSoft ? 'Selectable text' : 'Unavailable'}</small>
              </button>
              <button type="button" class="phi-an-dl-seg-btn ${st.subType === 'hard' ? 'active' : ''}" data-dl-subtype="hard" ${!hasHard ? 'disabled' : ''}>
                Hard Sub
                <small>${hasHard ? 'Burned-in video' : 'Unavailable'}</small>
              </button>
            </div>
          </div>` : ''}

          <div class="phi-an-dl-group">
            <label class="phi-an-dl-label">Available Quality</label>
            <div class="phi-an-dl-list">
              ${pool.filter(({ s }) => !isAutoStreamQuality(s.quality, s)).map(({ s, idx }) => {
        const sym = srvMap.get(getStreamServerKey(s)) || 'α';
        const qLabel = formatQualityOnly(s.quality);
        const fmt = String(s.format || 'hls').toUpperCase();
        const hasAud = Boolean(s.audioUrl) ? ' · Audio' : '';
        return `
                  <button type="button" class="phi-an-dl-opt ${st.streamIdx === idx ? 'active' : ''}" data-dl-stream="${idx}">
                    <span class="phi-an-dl-opt-main">${esc(qLabel)}</span>
                    <span class="phi-an-dl-opt-meta">Server ${esc(sym)} · ${esc(fmt)}${hasAud}</span>
                  </button>
                `;
      }).join('') || '<div class="empty-state">No fixed qualities for this subtitle type.</div>'}
            </div>
          </div>
          ${pool.some(({ s }) => isAutoStreamQuality(s.quality, s)) ? `
          <div class="phi-an-dl-group">
            <label class="phi-an-dl-label">Adaptive (Auto)</label>
            <div class="phi-an-dl-list">
              ${pool.filter(({ s }) => isAutoStreamQuality(s.quality, s)).map(({ s, idx }) => {
        const sym = srvMap.get(getStreamServerKey(s)) || 'α';
        const qLabel = formatQualityOnly(s.quality);
        const fmt = String(s.format || 'hls').toUpperCase();
        return `
                  <button type="button" class="phi-an-dl-opt ${st.streamIdx === idx ? 'active' : ''}" data-dl-stream="${idx}">
                    <span class="phi-an-dl-opt-main">${esc(qLabel)}</span>
                    <span class="phi-an-dl-opt-meta">Server ${esc(sym)} · ${esc(fmt)}</span>
                  </button>
                `;
      }).join('')}
            </div>
          </div>` : ''}

          ${(!isDub && st.subType === 'soft' && subs.length) ? `
          <div class="phi-an-dl-group">
            <label class="phi-an-dl-label" for="anDlSubSelect">Subtitle Language</label>
            <select class="select-pill phi-an-dl-select" id="anDlSubSelect">
              ${subs.map((sb, i) => `<option value="${i}" ${i === st.subIdx ? 'selected' : ''}>${esc(shortSubLabel(sb.label || sb.language))}</option>`).join('')}
            </select>
          </div>` : ''}

          <div class="phi-an-dl-actions">
            <button type="button" class="btn" id="anDlCancelBtn">Cancel</button>
            <button type="button" class="btn btn-primary" id="anDlConfirmBtn" ${!pool.length ? 'disabled' : ''}>${PHI_DL_SVG}<span>Download</span></button>
          </div>
        </div>
      `;

      bodyEl.querySelectorAll('[data-dl-tab]').forEach((b) => {
        b.addEventListener('click', () => { st.tab = b.dataset.dlTab; renderBody(); });
      });
      bodyEl.querySelectorAll('[data-dl-subtype]').forEach((b) => {
        b.addEventListener('click', () => {
          if (b.disabled) return;
          st.subType = b.dataset.dlSubtype;
          renderBody();
        });
      });
      bodyEl.querySelectorAll('[data-dl-stream]').forEach((b) => {
        b.addEventListener('click', () => {
          st.streamIdx = Number(b.dataset.dlStream);
          renderBody();
        });
      });
      bodyEl.querySelector('#anDlSubSelect')?.addEventListener('change', (e) => {
        st.subIdx = Number(e.target.value);
      });
      bodyEl.querySelector('#anDlCancelBtn')?.addEventListener('click', () => dlg.close());
      bodyEl.querySelector('#anDlConfirmBtn')?.addEventListener('click', () => {
        const chosenStream = allStreams[st.streamIdx];
        if (!chosenStream) return;
        const chosenSubUrl = (!isDub && st.subType === 'soft' && subs[st.subIdx])
          ? (subs[st.subIdx].directUrl || '')
          : '';
        dlg.close();
        startAnimeEpisodeDownload(chosenStream, chosenSubUrl);
      });
    };

    renderBody();
    if (!dlg.open) dlg.showModal();
  }

  async function refreshDownloadButtonState() {
    const btn = document.getElementById('downloadEpBtn');
    if (!btn || state.route !== 'watch') return;
    try {
      const res = await api('/api/downloads');
      const items = res.items || [];
      const w = state.watch;
      const match = items.find((d) =>
        d.title === w.title && String(d.episode) === String(w.currentEp) && d.mode === w.mode
      );
      if (!match) {
        btn.disabled = false;
        setPwDownloadBtnHtml(PHI_DL_SVG, 'Download');
        return;
      }
      if (match.status === 'completed') {
        btn.disabled = false;
        setPwDownloadBtnHtml(PHI_CHK_SVG, 'Downloaded');
      } else if (match.status === 'downloading' && Number(match.percent || 0) >= 100) {
        btn.disabled = false;
        setPwDownloadBtnHtml(PHI_CHK_SVG, 'Downloaded');
        setTimeout(refreshDownloadButtonState, 1200);
      } else if (match.status === 'downloading') {
        btn.disabled = true;
        setPwDownloadBtnHtml(PHI_DL_SVG, `${match.percent || 0}%`);
        setTimeout(refreshDownloadButtonState, 1200);
      } else {
        btn.disabled = false;
        setPwDownloadBtnHtml(PHI_RESET_SVG, 'Retry');
      }
    } catch (_) { }
  }

  function formatBytes(bytes) {
    const b = Number(bytes || 0);
    if (b < 1024) return `${b} B`;
    if (b < 1024 * 1024) return `${(b / 1024).toFixed(1)} KB`;
    if (b < 1024 * 1024 * 1024) return `${(b / (1024 * 1024)).toFixed(1)} MB`;
    return `${(b / (1024 * 1024 * 1024)).toFixed(1)} GB`;
  }

  function findAnimeContinueForDownload(dl) {
    if (!dl) return null;
    const list = state.library?.continueItems || [];
    return list.find((c) => {
      if (String(c.mediaType || '').toLowerCase() !== 'anime') return false;
      const epMatch = String(c.episode || '') === String(dl.episode || '');
      if (!epMatch) return false;
      if (c.miruroId && dl.miruroId && String(c.miruroId) === String(dl.miruroId)) return true;
      if (c.anilistId && dl.anilistId && String(c.anilistId) === String(dl.anilistId)) return true;
      return String(c.title || '').toLowerCase() === String(dl.title || '').toLowerCase();
    }) || null;
  }

  function renderDownloadsCards(items) {
    if (!items.length) return `<div class="phi-dl-empty">No local downloads yet.</div>`;
    return `<div class="phi-dl-list">${items.map((dl) => {
      const done = dl.status === 'completed' || (dl.status === 'downloading' && Number(dl.percent || 0) >= 100);
      const modeLbl = String(dl.mode || 'sub').toLowerCase();
      const qualLbl = dl.quality ? `, ${esc(dl.quality)}` : '';
      const metaLine = `Episode ${esc(dl.episode)}, ${esc(modeLbl)}${qualLbl}, ${formatBytes(dl.bytes)}`;
      const cont = done ? findAnimeContinueForDownload(dl) : null;
      const resumeSec = Number(cont?.playbackTime || 0);
      const durSec = Number(cont?.duration || 0);
      const resumePct = resumeSec > 2 && durSec > 10 ? Math.min(100, Math.max(3, Math.round((resumeSec / durSec) * 100))) : 0;
      return `
      <article class="phi-dl-card download-card">
        <img class="phi-dl-cover" src="${esc(phiCoverSrc(dl.coverUrl, 'anime', dl.malId || '', dl.anilistId || '', dl.title || ''))}" alt="${esc(dl.title)}" loading="lazy" onerror="${phiImgErrAttr('anime', dl.malId || '', dl.anilistId || '', dl.title || '')}">
        <div class="phi-dl-body">
          <div class="phi-dl-title" title="${esc(dl.title)}">${esc(dl.title)}</div>
          <div class="phi-dl-meta">${metaLine}</div>
          ${resumePct > 0 ? `<div class="phi-dl-prog"><span style="width:${resumePct}%"></span></div>` : ''}
          ${!done && dl.status === 'downloading' ? `
            <div class="phi-dl-prog"><span style="width:${Number(dl.percent || 0)}%"></span></div>
            <div class="phi-dl-status-txt">Downloading ${dl.doneSegments || 0}/${dl.totalSegments || '?'} (${dl.percent || 0}%)</div>
          ` : dl.status === 'failed' ? `
            <div class="phi-dl-status-txt is-err">Failed: ${esc(dl.error || 'Unknown error')}</div>
          ` : (resumeSec > 2 ? `<div class="phi-dl-status-txt" style="color:#38d5ee">Left at ${formatClock(resumeSec)}${durSec > 10 ? ` / ${formatClock(durSec)}` : ''}</div>` : '')}
          <div class="phi-dl-inline-actions">
            ${done && resumeSec > 2 ? `<button class="phi-dl-cont-pill" data-continue-local="${esc(dl.id)}" data-resume-sec="${Math.floor(resumeSec)}" type="button">${PHI_PLAY_SVG}<span>Continue ${formatClock(resumeSec)}</span></button>` : ''}
            <button class="phi-dl-del-link" data-del-local="${esc(dl.id)}" type="button">${PHI_TRASH_SVG}<span>Delete</span></button>
          </div>
        </div>
        ${done ? `<button class="phi-dl-round-btn" data-play-local="${esc(dl.id)}" type="button" aria-label="Play ${esc(dl.title)}">${PHI_PLAY_OUTLINE_SVG}</button>` : ''}
      </article>`;
    }).join('')}</div>`;
  }

  function bindDownloadCardActions(container, items, refreshFn) {
    container.querySelectorAll('[data-continue-local]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const dl = items.find((x) => x.id === btn.dataset.continueLocal);
        if (dl) openOfflineDownload(dl, { resumeTime: Number(btn.dataset.resumeSec || 0) });
      });
    });
    container.querySelectorAll('[data-play-local]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const dl = items.find((x) => x.id === btn.dataset.playLocal);
        if (!dl) return;
        const cont = findAnimeContinueForDownload(dl);
        openOfflineDownload(dl, { resumeTime: Number(cont?.playbackTime || 0) });
      });
    });
    container.querySelectorAll('[data-del-local]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        if (btn.disabled) return;
        const origHtml = btn.innerHTML;
        const card = btn.closest('.download-card');
        btn.disabled = true;
        btn.innerHTML = '<span class="phi-mini-spin" aria-hidden="true"></span><span>Deleting...</span>';
        if (card) card.classList.add('is-deleting');
        try {
          await api(`/api/downloads/delete?id=${encodeURIComponent(btn.dataset.delLocal)}`, { method: 'DELETE' });
          toast('Removed local download');
          refreshFn();
        } catch (err) {
          btn.disabled = false;
          btn.innerHTML = origHtml;
          if (card) card.classList.remove('is-deleting');
          toast(`Delete failed: ${err.message}`);
        }
      });
    });
  }

  function openOfflineDownload(dl, opts = {}) {
    if (state.route && state.route !== 'watch' && state.route !== 'reader') {
      state.prevRoute = state.route;
    }
    state.route = 'watch';
    state.routeSeq++;
    setNavActive('downloaded');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();

    const contMatch = (state.library.continueItems || []).find((c) =>
      (c.mediaType || '').toLowerCase() === 'anime'
      && String(c.title || '').toLowerCase() === String(dl.title || '').toLowerCase()
      && String(c.episode || '') === String(dl.episode || '')
    );
    const resumeT = Number(opts.resumeTime != null ? opts.resumeTime : (contMatch?.playbackTime || 0));

    state.watch = {
      ...state.watch,
      loadSeq: state.watch.loadSeq + 1,
      triedServers: new Set(),
      resumeTime: Math.max(0, resumeT),
      duration: Number(contMatch?.duration || 0),
      detail: { title: dl.title, coverUrl: dl.coverUrl, format: 'OFFLINE', status: 'LOCAL', genres: [], relations: [] },
      miruroId: dl.miruroId || '',
      anilistId: Number(dl.anilistId || 0),
      title: dl.title,
      searchIndex: 1,
      episodes: [String(dl.episode)],
      epRangeIdx: 0,
      currentEp: String(dl.episode),
      mode: dl.mode || 'sub',
      quality: dl.quality || 'best',
      streamData: {
        selected: { proxyUrl: dl.localUrl },
        streams: [{
          provider: 'local',
          server: 'offline-disk',
          quality: dl.quality || 'local',
          format: dl.format || 'hls',
          proxyUrl: dl.localUrl,
          directUrl: dl.localUrl,
          isSoftSub: Boolean(dl.localSubUrl),
          verifiedPlayable: true,
          verifiedFailed: false,
          verificationLevel: 'offline_disk',
          verifiedAt: Date.now(),
        }],
        subtitles: dl.localSubUrl ? [{
          language: 'en',
          label: 'English (Offline)',
          proxyUrl: dl.localSubUrl,
          isDefault: true,
        }] : [],
      },
      selectedStreamIdx: 0,
    };

    renderWatchSkeleton();
    applyStreamDataToUi(state.watch.streamData);

    // Automatically open downloaded 1080p episodes in Native ExoPlayer (avoids c2.qti.avc smearing)
    if (!opts.skipAutoNative
      && window.PsiAndroid
      && typeof window.PsiAndroid.openNativePlayer === 'function') {
      const eng = getNativePlayerEnginePref();
      const q = String(dl.quality || '').toLowerCase();
      if (eng === 'native_all' || (eng === 'native_1080p' && (q.includes('1080') || q.includes('2160') || q.includes('4k')))) {
        setTimeout(() => {
          if (state.route === 'watch' && state.watch.currentEp === String(dl.episode)) {
            launchNativePlayer(true);
          }
        }, 120);
      }
    }
  }

  function clearDlPollTimer() {
    if (state.dlPollTimer) {
      clearTimeout(state.dlPollTimer);
      state.dlPollTimer = null;
    }
  }

  function computeDownloadsSignature(items, comicRes) {
    const animeSig = items.map((d) => `${d.id}:${d.status}:${d.percent || 0}:${d.bytes || 0}`).join('|');
    const comicSig = (comicRes.series || []).map((s) => `${s.seriesKey}:${s.completedCount}:${s.downloadingCount}:${s.queuedCount}:${s.pausedCount}:${s.failedCount}:${s.totalBytes}`).join('|');
    const jobsSig = (comicRes.jobs || []).filter((j) => j.status === 'downloading').map((j) => `${j.id}:${j.percent || 0}:${j.donePages || 0}`).join('|');
    const volSig = (comicRes.storage || []).map((v) => `${v.id}:${v.freeBytes}:${v.usedByComics || 0}`).join('|');
    return `${comicRes.wifiOnly ? 1 : 0}:${comicRes.queuePaused ? 1 : 0}:${comicRes.isWifi ? 1 : 0}:${animeSig}#${comicSig}#${jobsSig}#${volSig}`;
  }

  async function renderDownloadedView(isPoll = false) {
    clearDlPollTimer();
    const mySeq = state.routeSeq;
    state.route = 'downloaded';
    setNavActive('downloaded');
    topbar.classList.remove('reader-hidden');
    if (!isPoll) destroyPlayer();
    const [res, comicRes, novelRes, libRes] = await Promise.all([
      api('/api/downloads').catch(() => ({ items: [] })),
      api('/api/manga-downloads').catch(() => ({ series: [], storage: [], jobs: [], totalBytes: 0, activeCount: 0, queuedCount: 0, failedCount: 0, pausedCount: 0, queuePaused: false, wifiOnly: false, isWifi: true })),
      api('/api/novel/downloads').catch(() => ({ items: [] })),
      api('/api/library').catch(() => null),
    ]);
    if (libRes) state.library = libRes;
    if (state.route !== 'downloaded' || state.routeSeq !== mySeq) return;
    state.comicDownloads = comicRes;
    const novelItems = novelRes.items || [];
    state.novelDownloads = novelItems;
    const items = res.items || [];
    const comicSeries = comicRes.series || [];
    const volumes = comicRes.storage || [];
    const hasActiveAnime = items.some((d) => d.status === 'downloading');
    const hasActiveComic = (comicRes.activeCount || 0) > 0 || (comicRes.queuedCount || 0) > 0;
    const animeBytes = items.reduce((sum, x) => sum + Number(x.bytes || 0), 0);
    const novelBytes = novelItems.reduce((sum, x) => sum + Number(x.bytes || 0), 0);
    const totalUsedBytes = animeBytes + Number(comicRes.totalBytes || 0) + novelBytes;

    const nextSig = computeDownloadsSignature(items, comicRes);
    const activeEl = document.activeElement;
    const interacting = isPoll && activeEl && root.contains(activeEl) && /^(INPUT|SELECT|TEXTAREA)$/.test(activeEl.tagName);
    if (isPoll && (interacting || nextSig === state.dlLastSig)) {
      if (hasActiveAnime || hasActiveComic) {
        state.dlPollTimer = setTimeout(() => {
          if (state.route === 'downloaded' && state.routeSeq === mySeq) renderDownloadedView(true);
        }, 1600);
      }
      return;
    }
    state.dlLastSig = nextSig;
    const prevScrollY = isPoll ? window.scrollY : 0;
    const savedChScroll = new Map();
    if (isPoll) {
      root.querySelectorAll('[data-dl-ch-scroll]').forEach((el) => {
        savedChScroll.set(el.dataset.dlChScroll, el.scrollTop);
      });
    }

    root.innerHTML = `
      <div class="phi-offline-page">
        <div class="phi-dl-sec-head">
          <h2 class="phi-italic-heading">Anime</h2>
          <div class="phi-dl-head-tools">
            ${(hasActiveComic || (comicRes.pausedCount || 0) > 0) ? `
              <button class="phi-dl-mini-pill" id="queuePauseResumeBtn" type="button">${comicRes.queuePaused || ((comicRes.activeCount || 0) === 0 && (comicRes.pausedCount || 0) > 0) ? `${PHI_PLAY_SVG}<span>Resume</span>` : `${PHI_PAUSE_SVG}<span>Pause</span>`}</button>` : ''}
            ${(comicRes.failedCount || 0) > 0 ? `<button class="phi-dl-mini-pill is-accent" id="queueRetryBtn" type="button">↻ Retry (${comicRes.failedCount})</button>` : ''}
            <button class="phi-dl-icon-pill" id="refreshDlBtn" type="button" aria-label="Refresh downloads" title="Refresh">${PHI_SYNC_SVG}</button>
          </div>
        </div>
        ${items.length
        ? renderDownloadsCards(items)
        : `<div class="phi-dl-empty">No downloaded anime episodes yet. Open any episode and tap <strong>Download</strong> to save it locally.</div>`}

        <div class="phi-dl-sec-head phi-dl-sec-spacer">
          <h2 class="phi-italic-heading">Manhwa and manga</h2>
        </div>
        ${comicSeries.length ? `
          <div class="phi-dl-list">
            ${comicSeries.map((s) => {
          const expanded = state.offlineExpandedKeys.has(s.seriesKey);
          const pct = s.chapterCount > 0 ? Math.round((s.completedCount / s.chapterCount) * 100) : 0;
          const isAllDone = s.chapterCount > 0 && s.completedCount >= s.chapterCount && !s.downloadingCount && !s.queuedCount && !s.pausedCount && !s.failedCount;
          const isSd = String(s.storageId || '').startsWith('sd');
          const chRows = s.chapters || [];
          const chWord = s.chapterCount === 1 ? 'chapter' : 'chapters';
          const metaLine = `${s.completedCount} of ${s.chapterCount} ${chWord}, ${formatBytes(s.totalBytes || 0)}${isSd ? ', SD' : ''}`;
          const comicCont = (state.library?.continueItems || []).find((c) => c.key === s.seriesKey || (s.mangadexId && c.mangadexId === s.mangadexId));
          const comicContPct = comicCont ? Math.min(100, Math.round(Number(comicCont.scrollRatio || 0) * 100)) : 0;
          return `
                <article class="phi-dl-card-wrap comic-dl-card">
                  <div class="phi-dl-card-inner">
                    <img class="phi-dl-cover" src="${esc(phiCoverSrc(s.localCoverUrl || s.coverUrl, 'manga', s.malId || '', s.anilistId || '', s.title || ''))}" alt="${esc(s.title)}" loading="lazy" onerror="${phiImgErrAttr('manga', s.malId || '', s.anilistId || '', s.title || '')}">
                    <div class="phi-dl-body">
                      <div class="phi-dl-title" title="${esc(s.title)}">${esc(s.title)}</div>
                      <div class="phi-dl-meta">${metaLine}</div>
                      ${isAllDone ? (comicContPct > 0 ? `<div class="phi-dl-prog"><span style="width:${comicContPct}%"></span></div>` : '') : `
                        <div class="phi-dl-prog"><span style="width:${pct}%"></span></div>
                        <div class="phi-dl-status-txt ${s.failedCount ? 'is-err' : ''}">${s.downloadingCount ? `Downloading ${pct}%` : (s.pausedCount ? 'Paused' : (s.failedCount ? `${s.failedCount} failed` : `${pct}% saved`))}</div>
                      `}
                      <div class="phi-dl-inline-actions">
                        ${comicCont && s.completedCount > 0 ? `<button class="phi-dl-cont-pill" type="button" data-read-offline="${esc(s.seriesKey)}">${PHI_BOOK_SVG}<span>Continue Ch. ${esc(comicCont.chapter || comicCont.progressValue || '1')}${comicContPct > 2 ? ` · ${comicContPct}%` : ''}</span></button>` : ''}
                        <button class="phi-dl-del-link" type="button" data-del-comic-series="${esc(s.seriesKey)}">${PHI_TRASH_SVG}<span>Delete</span></button>
                        ${chRows.length > 0 ? `<button class="phi-dl-ch-toggle ${expanded ? 'open' : ''}" type="button" data-toggle-ch-list="${esc(s.seriesKey)}" aria-expanded="${expanded ? 'true' : 'false'}"><span>${expanded ? 'Hide chapters' : 'Chapters'}</span>${PHI_CHEV_SVG}</button>` : ''}
                      </div>
                    </div>
                    <button class="phi-dl-round-btn" type="button" data-read-offline="${esc(s.seriesKey)}" ${s.completedCount > 0 ? '' : 'disabled'} aria-label="Read ${esc(s.title)}">${PHI_BOOK_SVG}</button>
                  </div>
                  ${expanded ? `
                    <div class="phi-dl-ch-list comic-dl-ch-list" data-dl-ch-scroll="${esc(s.seriesKey)}">
                      ${chRows.map((c, idx) => `
                        <div class="comic-dl-ch-item phi-dl-ch-row">
                          <span class="m3-ch-num ${c.status === 'completed' ? 'is-done' : ''}">${esc(c.chapter || String(idx + 1))}</span>
                          <span class="ch-info">Chapter ${esc(c.chapter || '?')}${c.status === 'downloading' ? ` · ${c.percent}%` : (c.status !== 'completed' ? ` · ${esc(c.status)}` : '')}</span>
                          <div class="btn-row" style="gap:4px;flex-wrap:nowrap">
                            ${c.status === 'completed' ? `<button class="m3-ch-icon-btn is-done" type="button" data-read-off-ch="${esc(s.seriesKey)}" data-ch-id="${esc(c.chapterId)}" title="Read offline">${PHI_CHK_SVG}</button>` : ''}
                            ${c.status === 'failed' || c.status === 'paused' ? `<button class="btn btn-sm" style="padding:3px 8px;min-height:32px" type="button" data-resume-job="${esc(c.id)}">↻</button>` : ''}
                            <button class="m3-ch-icon-btn" type="button" data-del-comic-ch="${esc(c.id)}" title="Delete chapter" aria-label="Delete chapter">${PHI_TRASH_SVG}</button>
                          </div>
                        </div>`).join('')}
                    </div>` : ''}
                </article>`;
        }).join('')}
          </div>
        ` : `<div class="phi-dl-empty">No downloaded manhwa or manga yet. Open any series and tap <strong>Download</strong> to save chapters offline.</div>`}

        <div class="phi-dl-sec-head phi-dl-sec-spacer">
          <h2 class="phi-italic-heading">Light novels</h2>
          <label class="phi-dl-mini-pill" style="cursor:pointer" title="Import local EPUB or TXT">
            ${PHI_UPLOAD_SVG}<span>Import EPUB</span>
            <input type="file" id="offNvImportInput" accept=".epub,.txt,application/epub+zip,text/plain" hidden>
          </label>
        </div>
        ${novelItems.length ? `
          <div class="phi-dl-list">
            ${novelItems.map((nv) => {
          const cnt = Number(nv.completedCount || nv.chapterCount || 0);
          const chWord = cnt === 1 ? 'chapter' : 'chapters';
          const metaLine = `${cnt} ${chWord}, ${formatBytes(nv.bytes || 0)}${nv.source === 'local' ? ', Local import' : ''}`;
          const nvCont = (state.library?.continueItems || []).find((c) => c.key === `novel:${nv.id}`);
          const nvPct = nvCont ? Math.min(100, Math.round(Number(nvCont.scrollRatio || 0) * 100)) : 0;
          return `
                <article class="phi-dl-card">
                  <img class="phi-dl-cover" src="${esc(phiCoverSrc(nv.coverUrl, 'novel', nv.malId || '', nv.anilistId || '', nv.title || ''))}" alt="${esc(nv.title)}" loading="lazy" onerror="${phiImgErrAttr('novel', nv.malId || '', nv.anilistId || '', nv.title || '')}">
                  <div class="phi-dl-body">
                    <div class="phi-dl-title" title="${esc(nv.title)}">${esc(nv.title)}</div>
                    <div class="phi-dl-meta">${metaLine}</div>
                    ${nvCont && nvPct > 0 ? `<div class="phi-dl-prog"><span style="width:${nvPct}%"></span></div>` : ''}
                    <div class="phi-dl-inline-actions">
                      ${nvCont ? `<button class="phi-dl-cont-pill" type="button" data-continue-novel="${esc(nv.id)}">${PHI_BOOK_SVG}<span>Continue Ch. ${esc(nvCont.chapter || nvCont.progressValue || '1')}${nvPct > 2 ? ` · ${nvPct}%` : ''}</span></button>` : ''}
                      <button class="phi-dl-del-link" type="button" data-del-novel="${esc(nv.id)}">${PHI_TRASH_SVG}<span>Delete</span></button>
                    </div>
                  </div>
                  <button class="phi-dl-round-btn" type="button" data-read-novel="${esc(nv.id)}" aria-label="Read ${esc(nv.title)}">${PHI_BOOK_SVG}</button>
                </article>`;
        }).join('')}
          </div>
        ` : `<div class="phi-dl-empty">No offline light novels yet. Open <strong>Novels</strong> to save chapters or import local <code>.epub</code> / <code>.txt</code> files.</div>`}

        <div class="phi-dl-sec-head phi-dl-sec-spacer">
          <h2 class="phi-italic-heading">Storage</h2>
        </div>
        <section class="phi-storage-card">
          ${volumes.length ? volumes.map((v) => {
          const usedPct = v.totalBytes > 0 ? Math.min(100, Math.max(2, Math.round(((v.totalBytes - v.freeBytes) / v.totalBytes) * 100))) : 0;
          const volName = v.removable ? 'SD card' : (v.label || 'Internal storage');
          return `
              <div class="phi-storage-vol">
                <div class="phi-storage-row">
                  <strong>${esc(volName)}</strong>
                  <span>${formatBytes(v.freeBytes)} free</span>
                </div>
                <div class="phi-storage-bar"><span style="width:${usedPct}%"></span></div>
              </div>`;
        }).join('') : `
            <div class="phi-storage-vol">
              <div class="phi-storage-row">
                <strong>Internal storage</strong>
                <span>${formatBytes(totalUsedBytes)} used</span>
              </div>
              <div class="phi-storage-bar"><span style="width:12%"></span></div>
            </div>
          `}
          <div class="phi-storage-note">Phi downloads use ${formatBytes(totalUsedBytes)}</div>
          <label class="phi-wifi-row">
            <span>Download on Wi-Fi only</span>
            <input id="offlineWifiOnlyChk" class="phi-wifi-chk" type="checkbox" ${comicRes.wifiOnly ? 'checked' : ''}>
          </label>
          ${comicRes.isWifi === false && comicRes.wifiOnly ? `<div class="phi-storage-warn">Paused on mobile data</div>` : ''}
        </section>
      </div>
    `;

    bindDownloadCardActions(root, items, renderDownloadedView);
    document.getElementById('refreshDlBtn')?.addEventListener('click', renderDownloadedView);
    document.getElementById('offlineWifiOnlyChk')?.addEventListener('change', async (e) => {
      await api('/api/manga-downloads/control', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'set_wifi_only', value: e.target.checked }),
      });
      toast(e.target.checked ? 'Wi-Fi only enabled' : 'Allowed downloads on mobile data');
      renderDownloadedView();
    });
    document.getElementById('queuePauseResumeBtn')?.addEventListener('click', async () => {
      const action = (comicRes.queuePaused || ((comicRes.activeCount || 0) === 0 && (comicRes.pausedCount || 0) > 0)) ? 'resume' : 'pause';
      await api('/api/manga-downloads/control', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action }),
      });
      toast(action === 'pause' ? 'Paused download queue' : 'Resumed download queue');
      renderDownloadedView();
    });
    document.getElementById('queueRetryBtn')?.addEventListener('click', async () => {
      await api('/api/manga-downloads/control', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'retry_failed' }),
      });
      toast('Retrying failed chapters');
      renderDownloadedView();
    });
    root.querySelectorAll('[data-read-offline]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const s = comicSeries.find((x) => x.seriesKey === btn.dataset.readOffline);
        if (s) safeRun(() => openOfflineComicSeries(s));
      });
    });
    root.querySelectorAll('[data-read-off-ch]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const s = comicSeries.find((x) => x.seriesKey === btn.dataset.readOffCh);
        if (s) safeRun(() => openOfflineComicSeries(s, btn.dataset.chId));
      });
    });
    root.querySelectorAll('[data-toggle-ch-list]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const k = btn.dataset.toggleChList;
        if (state.offlineExpandedKeys.has(k)) state.offlineExpandedKeys.delete(k);
        else state.offlineExpandedKeys.add(k);
        renderDownloadedView();
      });
    });
    root.querySelectorAll('[data-resume-job]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        await api('/api/manga-downloads/control', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'resume', id: btn.dataset.resumeJob }),
        });
        renderDownloadedView();
      });
    });
    root.querySelectorAll('[data-del-comic-ch]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        if (btn.disabled) return;
        const origHtml = btn.innerHTML;
        const row = btn.closest('.comic-dl-ch-item');
        btn.disabled = true;
        btn.innerHTML = '<span class="phi-mini-spin" aria-hidden="true"></span>';
        if (row) row.classList.add('is-deleting');
        try {
          await api(`/api/manga-downloads/delete?chapterId=${encodeURIComponent(btn.dataset.delComicCh)}`, { method: 'DELETE' });
          toast('Deleted offline chapter');
          renderDownloadedView();
        } catch (err) {
          btn.disabled = false;
          btn.innerHTML = origHtml;
          if (row) row.classList.remove('is-deleting');
          toast(`Delete failed: ${err.message}`);
        }
      });
    });
    document.getElementById('offNvImportInput')?.addEventListener('change', (e) => {
      const f = e.target.files?.[0];
      e.target.value = '';
      if (f) handleNovelFileImport(f);
    });
    root.querySelectorAll('[data-continue-novel]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const nv = novelItems.find((x) => x.id === btn.dataset.continueNovel);
        if (!nv) return;
        const cont = (state.library?.continueItems || []).find((c) => c.key === `novel:${nv.id}`);
        safeRun(() => openNovelDetail({
          id: nv.id,
          source: 'local',
          title: nv.title,
          coverUrl: nv.coverUrl || '',
          resumeChapterId: cont?.chapterId || '',
          resumeScrollRatio: Number(cont?.scrollRatio || 0),
        }));
      });
    });
    root.querySelectorAll('[data-read-novel]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const nv = novelItems.find((x) => x.id === btn.dataset.readNovel);
        if (!nv) return;
        const cont = (state.library?.continueItems || []).find((c) => c.key === `novel:${nv.id}`);
        safeRun(() => openNovelDetail({
          id: nv.id,
          source: 'local',
          title: nv.title,
          coverUrl: nv.coverUrl || '',
          resumeChapterId: cont?.chapterId || '',
          resumeScrollRatio: Number(cont?.scrollRatio || 0),
        }));
      });
    });
    root.querySelectorAll('[data-del-novel]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        if (btn.disabled) return;
        btn.disabled = true;
        try {
          await api(`/api/novel/downloads/delete?id=${encodeURIComponent(btn.dataset.delNovel)}`, { method: 'DELETE' });
          toast('Deleted offline light novel');
          renderDownloadedView();
        } catch (err) {
          btn.disabled = false;
          toast(`Delete failed: ${err.message}`);
        }
      });
    });
    root.querySelectorAll('[data-del-comic-series]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        if (btn.disabled) return;
        const origHtml = btn.innerHTML;
        const card = btn.closest('.comic-dl-card');
        btn.disabled = true;
        btn.innerHTML = '<span class="phi-mini-spin" aria-hidden="true"></span><span>Deleting...</span>';
        if (card) card.classList.add('is-deleting');
        try {
          await api(`/api/manga-downloads/delete?seriesKey=${encodeURIComponent(btn.dataset.delComicSeries)}`, { method: 'DELETE' });
          toast('Deleted downloaded series');
          renderDownloadedView();
        } catch (err) {
          btn.disabled = false;
          btn.innerHTML = origHtml;
          if (card) card.classList.remove('is-deleting');
          toast(`Delete failed: ${err.message}`);
        }
      });
    });

    if (isPoll) {
      const restore = () => {
        if (prevScrollY > 0) window.scrollTo(0, prevScrollY);
        savedChScroll.forEach((st, key) => {
          const el = root.querySelector(`[data-dl-ch-scroll="${CSS.escape ? CSS.escape(key) : key}"]`);
          if (el) el.scrollTop = st;
        });
      };
      restore();
      requestAnimationFrame(restore);
    }

    if (hasActiveAnime || hasActiveComic) {
      state.dlPollTimer = setTimeout(() => {
        if (state.route === 'downloaded' && state.routeSeq === mySeq) renderDownloadedView(true);
      }, 1600);
    }
  }

  // ---------- Light Novels: Catalog, Detail, EPUB Import & OLED Text Reader ----------
  function saveNovelPrefs() {
    try { localStorage.setItem('phi_novel_prefs', JSON.stringify(state.novelReader.prefs)); } catch (_) { }
  }

  function stopNovelTts() {
    state.novelReader.ttsPlaying = false;
    try { window.PsiAndroid?.ttsStop?.(); } catch (_) { }
    try { window.speechSynthesis?.cancel?.(); } catch (_) { }
    const btn = document.getElementById('nvTtsBtn');
    if (btn) {
      btn.classList.remove('is-active');
      const sp = btn.querySelector('span');
      if (sp) sp.textContent = 'Listen';
    }
  }

  function toggleNovelTts() {
    if (state.novelReader.ttsPlaying) {
      stopNovelTts();
      toast('Audio reading stopped');
      return;
    }
    const text = String(state.novelReader.plainText || '').trim();
    if (!text) {
      toast('Nothing to read aloud');
      return;
    }
    const rate = Number(state.novelReader.ttsRate || 1.0);
    const chunk = text.slice(0, 3800);
    state.novelReader.ttsPlaying = true;
    const btn = document.getElementById('nvTtsBtn');
    if (btn) {
      btn.classList.add('is-active');
      const sp = btn.querySelector('span');
      if (sp) sp.textContent = 'Stop';
    }
    if (window.PsiAndroid && typeof window.PsiAndroid.ttsSpeak === 'function') {
      window.PsiAndroid.ttsSpeak(chunk, rate);
      toast('Reading chapter aloud (device TTS)');
    } else if ('speechSynthesis' in window) {
      const utt = new SpeechSynthesisUtterance(chunk);
      utt.rate = rate;
      utt.onend = () => stopNovelTts();
      utt.onerror = () => stopNovelTts();
      window.speechSynthesis.cancel();
      window.speechSynthesis.speak(utt);
      toast('Reading chapter aloud');
    } else {
      stopNovelTts();
      toast('Text-to-speech unavailable on this device');
    }
  }

  function novelSourceLabel(src) {
    return ({
      anilist: 'AniList LN',
      royalroad: 'Royal Road',
      bakatsuki: 'Baka-Tsuki',
      ranobedb: 'RanobeDB',
      syosetu: 'Syosetu JP',
      local: 'Local',
    })[String(src || '').toLowerCase()] || String(src || 'Novel');
  }

  function buildNovelCardPayload(it) {
    return encodeURIComponent(JSON.stringify({
      id: it.id || (it.anilistId ? `al:${it.anilistId}` : ''),
      anilistId: Number(it.anilistId || 0),
      source: it.source || '',
      title: it.title || '',
      coverUrl: it.coverUrl || '',
    }));
  }

  function openExternalBrowserUrl(url) {
    if (!url || (!/^https?:\/\//i.test(url))) return;
    if (window.PsiAndroid && typeof window.PsiAndroid.openExternalUrl === 'function') {
      try { window.PsiAndroid.openExternalUrl(url); return; } catch (_) { }
    }
    window.open(url, '_blank', 'noopener,noreferrer');
  }

  async function handleNovelFileImport(file) {
    if (!file) return;
    if (file.size > 60 * 1024 * 1024) {
      toast('File too large (max 60 MB for in-app import)');
      return;
    }
    toast(`Importing ${file.name}...`);
    try {
      const resp = await fetch(`/api/novel/import?filename=${encodeURIComponent(file.name)}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/octet-stream' },
        body: file,
      });
      const res = await resp.json().catch(() => ({}));
      if (!resp.ok) throw new Error(res.error || `HTTP ${resp.status}`);
      state.novelDownloads = res.items || [];
      toast(`Imported "${res.series?.title || file.name}"`);
      if (res.series?.id) {
        openNovelDetail({ id: res.series.id, source: 'local', title: res.series.title });
      } else {
        renderNovelsCatalog();
      }
    } catch (err) {
      toast(`Import failed: ${err.message}`);
    }
  }

  async function renderNovelsCatalog() {
    const mySeq = state.routeSeq;
    state.route = 'novels';
    setNavActive('novels');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();

    const src = state.novelSource || 'anilist';
    const sort = state.novelSort || 'TRENDING_DESC';
    const q = (state.novelQuery || '').trim();

    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading light novels...</p></div>`;

    let items = [];
    let localItems = [];
    let errMsg = '';
    try {
      const params = new URLSearchParams({ source: src, sort, q, page: '1' });
      const res = await api(`/api/novel/catalog?${params.toString()}`);
      if (state.route !== 'novels' || state.routeSeq !== mySeq) return;
      items = res.items || [];
      localItems = res.localItems || [];
      state.novelDownloads = localItems;
    } catch (err) {
      if (state.route !== 'novels' || state.routeSeq !== mySeq) return;
      errMsg = err.message || 'Could not load novels';
      try {
        const dlRes = await api('/api/novel/downloads');
        localItems = dlRes.items || [];
        state.novelDownloads = localItems;
      } catch (_) { }
    }

    const sources = [
      ['anilist', 'Discovery'],
      ['royalroad', 'Royal Road'],
      ['bakatsuki', 'Baka-Tsuki'],
      ['ranobedb', 'RanobeDB'],
      ['syosetu', 'Syosetu JP'],
      ['local', `Local (${localItems.length})`],
    ];

    root.innerHTML = `
      <section class="phi-nv-page">
        <div class="phi-nv-head">
          <div>
            <h2 class="phi-italic-heading">Light Novels</h2>
            <p class="phi-nv-sub">Read web fiction, fan-translated light novels, or import your own EPUB/TXT</p>
          </div>
          <label class="phi-nv-import-btn" title="Import local EPUB or TXT file">
            ${PHI_UPLOAD_SVG}<span>Import EPUB/TXT</span>
            <input type="file" id="nvImportInput" accept=".epub,.txt,application/epub+zip,text/plain" hidden>
          </label>
        </div>

        <div class="phi-nv-chip-row" role="tablist" aria-label="Novel sources">
          ${sources.map(([k, lbl]) => `<button class="phi-lib-tab ${src === k ? 'active' : ''}" type="button" data-nv-src="${k}">${esc(lbl)}</button>`).join('')}
        </div>

        <form class="phi-nv-search-row" id="nvSearchForm">
          <input id="nvSearchInput" type="search" placeholder="Search ${esc(novelSourceLabel(src))}..." value="${esc(q)}">
          <button class="btn btn-sm btn-primary" type="submit">Search</button>
          ${q ? `<button class="btn btn-sm" type="button" id="nvSearchClear">Clear</button>` : ''}
        </form>

        ${src === 'anilist' && !q ? `
          <div class="phi-nv-sort-row">
            ${[
          ['TRENDING_DESC', 'Trending'],
          ['POPULARITY_DESC', 'Popular'],
          ['SCORE_DESC', 'Top Rated'],
        ].map(([k, lbl]) => `<button class="chip ${sort === k ? 'active' : ''}" type="button" data-nv-sort="${k}">${esc(lbl)}</button>`).join('')}
          </div>
        ` : ''}

        ${localItems.length && src !== 'local' && !q ? `
          <div class="phi-nv-local-strip">
            <div class="phi-dl-sec-head"><h3 class="phi-nv-sec-title">Saved &amp; Imported</h3></div>
            <div class="phi-nv-local-rail">
              ${localItems.slice(0, 8).map((nv) => `
                <button class="phi-nv-local-pill" type="button" data-open-novel="${buildNovelCardPayload({ ...nv, source: 'local' })}">
                  <span class="phi-nv-local-ico">${PHI_BOOK_SVG}</span>
                  <span><strong>${esc(nv.title)}</strong><small>${Number(nv.completedCount || nv.chapterCount || 0)} ch</small></span>
                </button>
              `).join('')}
            </div>
          </div>
        ` : ''}

        ${errMsg ? `<div class="phi-dl-empty">${esc(errMsg)}. Try switching source or reading imported offline novels.</div>` : ''}

        ${items.length ? `
          <div class="phi-nv-grid">
            ${items.map((it) => {
          const badge = it.source === 'local' ? 'LOCAL' : (it.language === 'ja' ? 'JP RAW' : novelSourceLabel(it.source).toUpperCase());
          const subRight = it.chapterCount ? `${it.chapterCount} ${it.metadataOnly ? 'vol' : 'ch'}` : (it.averageScore ? `★ ${(it.averageScore / 10).toFixed(1)}` : '');
          return `
                <button class="phi-nv-card" type="button" data-open-novel="${buildNovelCardPayload(it)}">
                  <div class="phi-nv-cover-wrap">
                    <img src="${esc(phiCoverSrc(it.coverUrl, 'novel', it.malId || '', it.anilistId || '', it.title || ''))}" alt="${esc(it.title)}" loading="lazy" onerror="${phiImgErrAttr('novel', it.malId || '', it.anilistId || '', it.title || '')}">
                    <span class="phi-nv-badge">${esc(badge)}</span>
                    ${subRight ? `<span class="phi-nv-subbadge">${esc(subRight)}</span>` : ''}
                  </div>
                  <div class="phi-nv-card-title">${esc(it.title)}</div>
                </button>`;
        }).join('')}
          </div>
        ` : (!errMsg ? `<div class="phi-dl-empty">${src === 'local' ? 'No offline novels yet. Tap <strong>Import EPUB/TXT</strong> above or download chapters from any online novel.' : 'No matching novels found.'}</div>` : '')}
      </section>
    `;

    document.getElementById('nvImportInput')?.addEventListener('change', (e) => {
      const f = e.target.files?.[0];
      e.target.value = '';
      if (f) handleNovelFileImport(f);
    });
    root.querySelectorAll('[data-nv-src]').forEach((b) => {
      b.addEventListener('click', () => {
        state.novelSource = b.dataset.nvSrc;
        renderNovelsCatalog();
      });
    });
    root.querySelectorAll('[data-nv-sort]').forEach((b) => {
      b.addEventListener('click', () => {
        state.novelSort = b.dataset.nvSort;
        renderNovelsCatalog();
      });
    });
    document.getElementById('nvSearchForm')?.addEventListener('submit', (e) => {
      e.preventDefault();
      state.novelQuery = document.getElementById('nvSearchInput')?.value || '';
      renderNovelsCatalog();
    });
    document.getElementById('nvSearchClear')?.addEventListener('click', () => {
      state.novelQuery = '';
      renderNovelsCatalog();
    });
    root.querySelectorAll('[data-open-novel]').forEach((el) => {
      el.addEventListener('click', () => {
        const meta = JSON.parse(decodeURIComponent(el.dataset.openNovel));
        safeRun(() => openNovelDetail(meta));
      });
    });
  }

  async function openNovelDetail(meta = {}) {
    const mySeq = ++state.routeSeq;
    state.route = 'novel-detail';
    setNavActive('novels');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    root.innerHTML = `<div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading novel details...</p></div>`;

    try {
      const params = new URLSearchParams();
      if (meta.id) params.set('id', meta.id);
      if (meta.source) params.set('source', meta.source);
      if (meta.title) params.set('title', meta.title);
      if (meta.anilistId) params.set('anilistId', String(meta.anilistId));
      const detail = await api(`/api/novel/detail?${params.toString()}`);
      if (state.route !== 'novel-detail' || state.routeSeq !== mySeq) return;
      state.novelDetail = detail;
      renderNovelDetailView(detail);
      if (meta.resumeChapterId) {
        const idx = (detail.chapters || []).findIndex((c) => c.id === meta.resumeChapterId);
        if (idx >= 0) openNovelReader(idx, { resumeScrollRatio: meta.resumeScrollRatio || 0 });
      }
    } catch (err) {
      if (state.route !== 'novel-detail' || state.routeSeq !== mySeq) return;
      root.innerHTML = `
        <section class="phi-nv-page">
          <button class="btn btn-sm" id="nvErrBackBtn" type="button">${PHI_CHEV_L_SVG}<span>Back to Novels</span></button>
          <div class="phi-dl-empty" style="margin-top:14px">Could not load novel: ${esc(err.message)}</div>
        </section>`;
      document.getElementById('nvErrBackBtn')?.addEventListener('click', () => navigate('novels'));
    }
  }

  function renderNovelDetailView(d) {
    if (!d) { navigate('novels'); return; }
    state.route = 'novel-detail';
    setNavActive('novels');
    topbar.classList.remove('reader-hidden');
    stopNovelTts();
    document.body.classList.remove('novel-immersive');

    const chapters = d.chapters || [];
    const matches = d.sourceMatches || [];
    const limit = state.novelChapterLimit || 120;
    const shown = chapters.slice(0, limit);
    const key = `novel:${d.id}`;
    const saved = isBookmarked(key);
    const canDownload = chapters.length > 0 && d.source !== 'local' && !d.metadataOnly;
    const nvCont = (state.library?.continueItems || []).find((c) => c.key === key);
    const nvResumeIdx = nvCont
      ? chapters.findIndex((c) => c.id === nvCont.chapterId || String(c.chapter) === String(nvCont.chapter))
      : -1;
    const nvResumeCh = nvResumeIdx >= 0 ? chapters[nvResumeIdx] : null;
    const nvResumePct = nvCont ? Math.min(100, Math.round(Number(nvCont.scrollRatio || 0) * 100)) : 0;
    const encodedTitle = encodeURIComponent(String(d.title || '').trim());
    const ranobeUrl = `https://ranobedb.org/series?q=${encodedTitle}`;
    const webnovelUrl = `https://www.webnovel.com/search?keywords=${encodedTitle}`;

    root.innerHTML = `
      <section class="phi-nv-page">
        <div class="phi-nv-det-top">
          <button class="phi-sync-back" id="nvDetBackBtn" type="button" aria-label="Back to Novels">${PHI_CHEV_L_SVG}</button>
          <span class="phi-nv-det-src">${esc(novelSourceLabel(d.source))}</span>
        </div>

        <div class="phi-nv-hero">
          <img class="phi-nv-hero-cover" src="${esc(phiCoverSrc(d.coverUrl, 'novel', d.malId || '', d.anilistId || '', d.title || ''))}" alt="${esc(d.title)}" onerror="${phiImgErrAttr('novel', d.malId || '', d.anilistId || '', d.title || '')}">
          <div class="phi-nv-hero-meta">
            <h2>${esc(d.title)}</h2>
            ${d.author ? `<div class="phi-nv-author">${esc(d.author)}</div>` : ''}
            <div class="phi-nv-tags">
              ${(d.genres || []).slice(0, 5).map((g) => `<span class="tag-pill">${esc(g)}</span>`).join('')}
              ${d.status ? `<span class="tag-pill">${esc(d.status)}</span>` : ''}
            </div>
            <div class="phi-nv-hero-actions">
              ${nvResumeCh
        ? `<button class="btn btn-primary" id="nvContinueReadBtn" type="button">${PHI_BOOK_SVG}<span>Continue Ch. ${esc(nvResumeCh.chapter || String(nvResumeIdx + 1))}${nvResumePct > 2 ? ` · ${nvResumePct}%` : ''}</span></button>
                   <button class="btn btn-sm" id="nvStartReadBtn" type="button">Ch. 1</button>`
        : (chapters.length ? `<button class="btn btn-primary" id="nvStartReadBtn" type="button">${PHI_BOOK_SVG}<span>Read Ch. 1</span></button>` : '')}
              <button class="btn btn-sm ${saved ? 'is-saved' : ''}" id="nvBmBtn" type="button">${saved ? PHI_STAR_SVG : PHI_STAR_OUTLINE_SVG}<span>${saved ? 'Saved' : 'Save'}</span></button>
              ${canDownload ? `<button class="btn btn-sm" id="nvDlBatchBtn" type="button">${PHI_DL_SVG}<span>Save Next 10</span></button>` : ''}
            </div>
          </div>
        </div>

        ${d.description ? `<p class="phi-nv-desc">${esc(d.description)}</p>` : ''}

        <div class="phi-nv-explore-links" aria-label="Explore this novel on external sites">
          <div class="phi-dl-sec-head"><h3 class="phi-nv-sec-title">Explore Title</h3></div>
          <div class="phi-nv-explore-grid">
            <button class="phi-nv-ext-btn" type="button" data-ext-url="${esc(ranobeUrl)}">
              <span>RanobeDB</span>
              <small>Database &amp; official links</small>
            </button>
            <button class="phi-nv-ext-btn" type="button" data-ext-url="${esc(webnovelUrl)}">
              <span>Webnovel</span>
              <small>Search on Webnovel</small>
            </button>
          </div>
        </div>

        ${matches.length ? `
          <div class="phi-nv-matches">
            <div class="phi-dl-sec-head"><h3 class="phi-nv-sec-title">Find Readable Chapters</h3></div>
            <div class="phi-dl-list">
              ${matches.map((m) => `
                <button class="phi-sync-row phi-nv-match-row" type="button" data-open-novel="${buildNovelCardPayload(m)}">
                  <span class="phi-sync-ico">${PHI_BOOK_SVG}</span>
                  <span class="phi-sync-meta">
                    <strong>${esc(m.title)}</strong>
                    <small>${esc(novelSourceLabel(m.source))} · Open chapters</small>
                  </span>
                  <span class="phi-sync-act">Read →</span>
                </button>`).join('')}
            </div>
          </div>
        ` : (d.metadataOnly ? `
          <div class="phi-dl-empty">
            No automatic English web match found on Royal Road or Baka-Tsuki for this licensed/catalog title.
            You can search <strong>Royal Road</strong>, <strong>Baka-Tsuki</strong>, <strong>Syosetu JP</strong>, or <strong>Import a local EPUB/TXT</strong> from the Novels tab.
          </div>
        ` : '')}

        ${chapters.length ? `
          <div class="phi-dl-sec-head" style="margin-top:8px">
            <h3 class="phi-nv-sec-title">Chapters (${chapters.length})</h3>
          </div>
          <div class="phi-nv-ch-list">
            ${shown.map((ch, idx) => `
              <button class="phi-nv-ch-row" type="button" data-nv-ch-idx="${idx}">
                <span class="phi-nv-ch-num">${esc(ch.chapter || String(idx + 1))}</span>
                <span class="phi-nv-ch-title">${esc(ch.title || `Chapter ${idx + 1}`)}</span>
                ${ch.offline ? `<span class="phi-nv-off-dot">Offline</span>` : ''}
              </button>`).join('')}
          </div>
          ${chapters.length > shown.length ? `<button class="btn btn-sm" id="nvMoreChBtn" type="button" style="align-self:center">Load more chapters (${chapters.length - shown.length} left)</button>` : ''}
        ` : ''}
      </section>
    `;

    document.getElementById('nvDetBackBtn')?.addEventListener('click', () => navigate('novels'));
    document.getElementById('nvContinueReadBtn')?.addEventListener('click', () => {
      if (nvResumeIdx >= 0) openNovelReader(nvResumeIdx, { resumeScrollRatio: Number(nvCont?.scrollRatio || 0) });
    });
    document.getElementById('nvStartReadBtn')?.addEventListener('click', () => openNovelReader(0));
    root.querySelectorAll('[data-ext-url]').forEach((btn) => {
      btn.addEventListener('click', () => openExternalBrowserUrl(btn.dataset.extUrl));
    });
    document.getElementById('nvMoreChBtn')?.addEventListener('click', () => {
      state.novelChapterLimit = limit + 150;
      renderNovelDetailView(d);
    });
    document.getElementById('nvBmBtn')?.addEventListener('click', async () => {
      await toggleBookmarkItem({
        key,
        mediaType: 'novel',
        mangadexId: d.id,
        anilistId: String(d.anilistId || ''),
        source: d.source || '',
        title: d.title,
        coverUrl: d.coverUrl || '',
        lastChapter: String(d.chapterCount || chapters.length || ''),
      });
      renderNovelDetailView(d);
    });
    document.getElementById('nvDlBatchBtn')?.addEventListener('click', async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      btn.querySelector('span').textContent = 'Saving...';
      try {
        const batch = chapters.filter((c) => !c.offline).slice(0, 10);
        if (!batch.length) {
          toast('First chapters are already saved offline');
          btn.disabled = false;
          btn.querySelector('span').textContent = 'Saved';
          return;
        }
        const res = await api('/api/novel/downloads/enqueue', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            series: {
              id: d.id, source: d.source, title: d.title, author: d.author || '',
              coverUrl: d.coverUrl || '', description: d.description || '', language: d.language || 'en',
            },
            chapters: batch,
          }),
        });
        toast(`Saved ${res.saved || 0} chapters offline${res.failed ? ` (${res.failed} failed)` : ''}`);
        openNovelDetail({ id: d.id, source: d.source, title: d.title });
      } catch (err) {
        btn.disabled = false;
        btn.querySelector('span').textContent = 'Save Next 10';
        toast(`Download failed: ${err.message}`);
      }
    });
    root.querySelectorAll('[data-open-novel]').forEach((el) => {
      el.addEventListener('click', () => {
        const meta = JSON.parse(decodeURIComponent(el.dataset.openNovel));
        safeRun(() => openNovelDetail(meta));
      });
    });
    root.querySelectorAll('[data-nv-ch-idx]').forEach((btn) => {
      btn.addEventListener('click', () => openNovelReader(Number(btn.dataset.nvChIdx)));
    });
  }

  async function openNovelReader(chapterIndex, opts = {}) {
    const d = state.novelDetail;
    const chapters = d?.chapters || [];
    if (!d || !chapters[chapterIndex]) return;
    const ch = chapters[chapterIndex];
    const mySeq = ++state.novelReader.loadSeq;
    stopNovelTts();
    state.route = 'novel-reader';
    setNavActive('novels');
    closeMediaModeArc();
    closeCollectionMenu();
    document.body.classList.add('novel-immersive');
    topbar.classList.add('reader-hidden');
    state.novelReader.chapterIndex = chapterIndex;
    state.novelReader.chapterId = ch.id;
    state.novelReader.hudVisible = true;
    state.novelReader.settingsOpen = false;

    root.innerHTML = `<div class="phi-nv-reader theme-${esc(state.novelReader.prefs.theme || 'oled')}"><div class="loading-screen"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading chapter...</p></div></div>`;

    try {
      const params = new URLSearchParams({
        seriesId: d.id || '',
        chapterId: ch.id || '',
        source: ch.source || d.source || '',
        url: ch.url || '',
        preferOffline: '1',
      });
      const data = await api(`/api/novel/chapter?${params.toString()}`);
      if (state.route !== 'novel-reader' || state.novelReader.loadSeq !== mySeq) return;
      state.novelReader.title = data.title || ch.title || `Chapter ${chapterIndex + 1}`;
      state.novelReader.html = data.html || '';
      const tmp = document.createElement('div');
      tmp.innerHTML = state.novelReader.html;
      state.novelReader.plainText = (tmp.innerText || tmp.textContent || '').trim();

      renderNovelReaderView(d, chapters, chapterIndex, opts.resumeScrollRatio || 0);
      recordProgress({
        key: `novel:${d.id}`,
        mediaType: 'novel',
        mangadexId: d.id,
        anilistId: String(d.anilistId || ''),
        source: d.source || '',
        title: d.title,
        coverUrl: d.coverUrl || '',
        chapterCount: chapters.length,
        lastChapter: String(chapters.length),
        chapterId: ch.id,
        chapter: String(ch.chapter || chapterIndex + 1),
        chapterTitle: state.novelReader.title,
        progressValue: String(ch.chapter || chapterIndex + 1),
        progressLabel: `Ch.${ch.chapter || chapterIndex + 1}`,
        scrollRatio: Number(opts.resumeScrollRatio || 0),
      });
    } catch (err) {
      if (state.route !== 'novel-reader' || state.novelReader.loadSeq !== mySeq) return;
      root.innerHTML = `
        <section class="phi-nv-page" style="padding-top:28px">
          <button class="btn btn-sm" id="nvRdErrBack" type="button">${PHI_CHEV_L_SVG}<span>Back</span></button>
          <div class="phi-dl-empty" style="margin-top:16px">Failed to load chapter: ${esc(err.message)}</div>
        </section>`;
      document.getElementById('nvRdErrBack')?.addEventListener('click', () => renderNovelDetailView(d));
    }
  }

  function renderNovelReaderView(d, chapters, idx, resumeRatio = 0) {
    const nr = state.novelReader;
    const p = nr.prefs;
    const hasPrev = idx > 0;
    const hasNext = idx + 1 < chapters.length;
    const ch = chapters[idx];

    root.innerHTML = `
      <div class="phi-nv-reader theme-${esc(p.theme)} font-${esc(p.fontFamily)}" id="nvReaderRoot">
        <div class="phi-nv-hud-top ${nr.hudVisible ? '' : 'is-hidden'}" id="nvHudTop">
          <button class="pw-hud-circle" id="nvBackBtn" type="button" aria-label="Back">${PHI_CHEV_L_SVG}</button>
          <div class="phi-nv-hud-title">
            <strong>${esc(d.title)}</strong>
            <small>${esc(nr.title)}</small>
          </div>
          <button class="pw-hud-circle" id="nvSettingsBtn" type="button" aria-label="Reading settings" style="font-size:15px">Aa</button>
        </div>

        <article class="phi-nv-article" id="nvArticle" style="font-size:${p.fontSize}px;line-height:${p.lineHeight};max-width:${p.widthPx}px;text-align:${p.align}">
          <h1 class="phi-nv-ch-heading">${esc(nr.title)}</h1>
          <div class="phi-nv-prose">${nr.html}</div>
          <div class="phi-nv-end-nav">
            ${hasPrev ? `<button class="btn btn-sm" id="nvEndPrev" type="button">${PHI_CHEV_L_SVG}<span>Previous</span></button>` : '<span></span>'}
            ${hasNext ? `<button class="btn btn-primary" id="nvEndNext" type="button"><span>Next Chapter</span>${PHI_CHEV_R_SVG}</button>` : `<button class="btn btn-sm" id="nvEndBack" type="button">Back to chapters</button>`}
          </div>
        </article>

        <div class="phi-nv-hud-bottom ${nr.hudVisible ? '' : 'is-hidden'}" id="nvHudBottom">
          <button class="phi-nv-tool" id="nvPrevBtn" type="button" ${hasPrev ? '' : 'disabled'}>${PHI_CHEV_L_SVG}<span>Prev</span></button>
          <button class="phi-nv-tool" id="nvTtsBtn" type="button">${PHI_PLAY_SVG}<span>Listen</span></button>
          <button class="phi-nv-tool" id="nvChBtn" type="button">${PHI_LIST_SVG}<span>${idx + 1}/${chapters.length}</span></button>
          <button class="phi-nv-tool" id="nvNextBtn" type="button" ${hasNext ? '' : 'disabled'}><span>Next</span>${PHI_CHEV_R_SVG}</button>
        </div>

        <div class="phi-nv-settings-sheet" id="nvSettingsSheet" hidden>
          <div class="phi-nv-set-row">
            <span>Text size</span>
            <div class="phi-nv-set-btns">
              <button type="button" data-nv-fs="-1">A−</button>
              <strong id="nvFsVal">${p.fontSize}px</strong>
              <button type="button" data-nv-fs="1">A+</button>
            </div>
          </div>
          <div class="phi-nv-set-row">
            <span>Spacing</span>
            <div class="phi-nv-set-btns">
              <button type="button" data-nv-lh="-0.1">−</button>
              <strong id="nvLhVal">${p.lineHeight.toFixed(2)}</strong>
              <button type="button" data-nv-lh="0.1">+</button>
            </div>
          </div>
          <div class="phi-nv-set-row">
            <span>Font</span>
            <div class="phi-nv-set-btns">
              <button type="button" class="${p.fontFamily === 'serif' ? 'active' : ''}" data-nv-font="serif">Serif</button>
              <button type="button" class="${p.fontFamily === 'sans' ? 'active' : ''}" data-nv-font="sans">Sans</button>
            </div>
          </div>
          <div class="phi-nv-set-row">
            <span>Theme</span>
            <div class="phi-nv-set-btns">
              <button type="button" class="${p.theme === 'oled' ? 'active' : ''}" data-nv-theme="oled">OLED</button>
              <button type="button" class="${p.theme === 'dark' ? 'active' : ''}" data-nv-theme="dark">Dark</button>
              <button type="button" class="${p.theme === 'sepia' ? 'active' : ''}" data-nv-theme="sepia">Sepia</button>
              <button type="button" class="${p.theme === 'light' ? 'active' : ''}" data-nv-theme="light">Light</button>
            </div>
          </div>
        </div>
      </div>
    `;

    const rootEl = document.getElementById('nvReaderRoot');
    const article = document.getElementById('nvArticle');
    const sheet = document.getElementById('nvSettingsSheet');

    const toggleHud = () => {
      nr.hudVisible = !nr.hudVisible;
      document.getElementById('nvHudTop')?.classList.toggle('is-hidden', !nr.hudVisible);
      document.getElementById('nvHudBottom')?.classList.toggle('is-hidden', !nr.hudVisible);
      if (!nr.hudVisible && sheet) sheet.hidden = true;
    };

    article?.addEventListener('click', (e) => {
      if (e.target.closest('button') || e.target.closest('a')) return;
      if (sheet && !sheet.hidden) { sheet.hidden = true; return; }
      toggleHud();
    });

    document.getElementById('nvBackBtn')?.addEventListener('click', () => { flushActiveProgress(false); renderNovelDetailView(d); });
    document.getElementById('nvChBtn')?.addEventListener('click', () => { flushActiveProgress(false); renderNovelDetailView(d); });
    document.getElementById('nvEndBack')?.addEventListener('click', () => { flushActiveProgress(false); renderNovelDetailView(d); });
    document.getElementById('nvPrevBtn')?.addEventListener('click', () => { flushActiveProgress(false); if (hasPrev) openNovelReader(idx - 1); });
    document.getElementById('nvNextBtn')?.addEventListener('click', () => { flushActiveProgress(false); if (hasNext) openNovelReader(idx + 1); });
    document.getElementById('nvEndPrev')?.addEventListener('click', () => { flushActiveProgress(false); if (hasPrev) openNovelReader(idx - 1); });
    document.getElementById('nvEndNext')?.addEventListener('click', () => { flushActiveProgress(false); if (hasNext) openNovelReader(idx + 1); });
    document.getElementById('nvTtsBtn')?.addEventListener('click', toggleNovelTts);
    document.getElementById('nvSettingsBtn')?.addEventListener('click', () => {
      if (sheet) sheet.hidden = !sheet.hidden;
    });

    sheet?.querySelectorAll('[data-nv-fs]').forEach((b) => b.addEventListener('click', () => {
      p.fontSize = Math.max(13, Math.min(30, p.fontSize + Number(b.dataset.nvFs)));
      saveNovelPrefs();
      if (article) article.style.fontSize = `${p.fontSize}px`;
      const lbl = document.getElementById('nvFsVal');
      if (lbl) lbl.textContent = `${p.fontSize}px`;
    }));
    sheet?.querySelectorAll('[data-nv-lh]').forEach((b) => b.addEventListener('click', () => {
      p.lineHeight = Math.max(1.3, Math.min(2.4, Number((p.lineHeight + Number(b.dataset.nvLh)).toFixed(2))));
      saveNovelPrefs();
      if (article) article.style.lineHeight = String(p.lineHeight);
      const lbl = document.getElementById('nvLhVal');
      if (lbl) lbl.textContent = p.lineHeight.toFixed(2);
    }));
    sheet?.querySelectorAll('[data-nv-font]').forEach((b) => b.addEventListener('click', () => {
      p.fontFamily = b.dataset.nvFont;
      saveNovelPrefs();
      rootEl?.classList.remove('font-serif', 'font-sans');
      rootEl?.classList.add(`font-${p.fontFamily}`);
      sheet.querySelectorAll('[data-nv-font]').forEach((x) => x.classList.toggle('active', x === b));
    }));
    sheet?.querySelectorAll('[data-nv-theme]').forEach((b) => b.addEventListener('click', () => {
      p.theme = b.dataset.nvTheme;
      saveNovelPrefs();
      rootEl?.classList.remove('theme-oled', 'theme-dark', 'theme-sepia', 'theme-light');
      rootEl?.classList.add(`theme-${p.theme}`);
      sheet.querySelectorAll('[data-nv-theme]').forEach((x) => x.classList.toggle('active', x === b));
    }));

    if (resumeRatio > 0.02) {
      requestAnimationFrame(() => {
        const maxS = Math.max(0, document.documentElement.scrollHeight - window.innerHeight);
        window.scrollTo(0, Math.round(maxS * resumeRatio));
      });
    } else {
      window.scrollTo(0, 0);
    }
  }

  function buildLibMetaLine(t) {
    const rawType = String(t.mediaType || 'anime').toLowerCase();
    const typeLabel = rawType === 'manhwa' ? 'Manhwa' : (rawType === 'manga' ? 'Manga' : 'Anime');
    const isAnime = rawType === 'anime';
    const totalCount = Math.max(0, Number(t.totalCount || 0));
    const curProg = clampTrackedProgress(t.progress, totalCount);
    const unitSing = isAnime ? 'episode' : 'chapter';
    const unitPlur = isAnime ? 'episodes' : 'chapters';
    if (t.status === 'completed') {
      if (totalCount > 0) return `${typeLabel}, ${curProg || totalCount} of ${totalCount} ${totalCount === 1 ? unitSing : unitPlur}`;
      if (curProg > 0) return `${typeLabel}, ${curProg} ${curProg === 1 ? unitSing : unitPlur}`;
      return `${typeLabel}, completed`;
    }
    if (t.status === 'plan_to_watch' || t.status === 'plan_to_read') {
      if (totalCount > 0) return `${typeLabel}, ${totalCount} ${totalCount === 1 ? unitSing : unitPlur}`;
      return `${typeLabel}, plan to ${isAnime ? 'watch' : 'read'}`;
    }
    if (curProg > 0 && totalCount > 0) return `${typeLabel}, ${unitSing} ${curProg} of ${totalCount}`;
    if (curProg > 0) return `${typeLabel}, ${unitSing} ${curProg}`;
    if (totalCount > 0) return `${typeLabel}, ${totalCount} ${totalCount === 1 ? unitSing : unitPlur}`;
    return `${typeLabel}, progress`;
  }

  function formatCompactStatusLabel(status, mediaType) {
    const s = String(status || '').toLowerCase();
    const isAnime = String(mediaType || '').toLowerCase() === 'anime';
    if (s === 'watching') return 'Watching';
    if (s === 'reading') return 'Reading';
    if (s === 'plan_to_watch' || s === 'plan_to_read') return 'Plan to';
    if (s === 'completed') return 'Completed';
    if (s === 'on_hold') return 'On hold';
    if (s === 'dropped') return 'Dropped';
    return isAnime ? 'Watching' : 'Reading';
  }

  function buildLibSelectOptions(mediaType) {
    const isAnime = String(mediaType || '').toLowerCase() === 'anime';
    return [
      [isAnime ? 'watching' : 'reading', isAnime ? 'Watching' : 'Reading'],
      [isAnime ? 'plan_to_watch' : 'plan_to_read', 'Plan to'],
      ['completed', 'Completed'],
      ['on_hold', 'On hold'],
      ['dropped', 'Dropped'],
      ['', 'Remove'],
    ];
  }

  function openTrackedItem(t, opts = {}) {
    if (!t) return;
    const isAnime = String(t.mediaType || '').toLowerCase() === 'anime';
    const isNovel = String(t.mediaType || '').toLowerCase() === 'novel';
    const epOrCh = opts.restart ? '1' : String(Math.max(1, Number(t.progress || 1)));
    if (isAnime) {
      safeRun(() => openAnimeWatch({
        kind: 'anime',
        anilistId: Number(t.anilistId || 0),
        title: t.title || '',
        episode: epOrCh,
        coverUrl: t.coverUrl || '',
      }));
    } else if (isNovel) {
      safeRun(() => openNovelDetail({
        id: t.mangadexId || (t.anilistId ? `al:${t.anilistId}` : ''),
        anilistId: Number(t.anilistId || 0),
        source: t.source || '',
        title: t.title || '',
        coverUrl: t.coverUrl || '',
      }));
    } else if (t.mangadexId) {
      safeRun(() => openMangaDetail(t.mangadexId, { kind: t.mediaType, title: t.title }));
    } else {
      safeRun(() => runOmniSearch(t.title || '', t.mediaType || 'all'));
    }
  }

  // ---------- Library, Trackers & Sync Hub ----------
  async function renderLibraryView() {
    state.route = 'library';
    setNavActive('library');
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    await refreshSystemAndLibrary();
    const cont = state.library.continueItems || [];
    const marks = state.library.bookmarks || [];
    const trkStatus = state.trackers || { anilist: {}, mal: {}, google: {} };
    const allTracked = Object.values(state.library.trackedItems || {})
      .sort((a, b) => Number(b.updatedAt || 0) - Number(a.updatedAt || 0));

    if (state.librarySyncOpen) {
      const al = trkStatus.anilist || {};
      const mal = trkStatus.mal || {};
      const gg = trkStatus.google || {};
      const anyConnected = Boolean(al.connected || mal.connected || gg.connected);

      root.innerHTML = `
        <section class="phi-sync-page">
          <div class="phi-sync-head">
            <button class="phi-sync-back" id="closeSyncViewBtn" type="button" aria-label="Back to library">${PHI_CHEV_L_SVG}</button>
            <h2 class="phi-italic-heading">Sync &amp; backup</h2>
          </div>

          <div class="phi-sync-group-label">Trackers</div>
          <div class="phi-sync-card">
            <button class="phi-sync-row" data-open-trk-modal type="button">
              <span class="phi-sync-ico">${PHI_LIST_SVG}</span>
              <span class="phi-sync-meta">
                <strong>AniList</strong>
                <small>${esc(al.connected ? (al.username || 'Connected') : 'Not linked')}</small>
              </span>
              <span class="phi-sync-act">${al.connected ? 'Manage' : 'Link'}</span>
            </button>
            <button class="phi-sync-row" data-open-trk-modal type="button">
              <span class="phi-sync-ico">${PHI_SPARK_SVG}</span>
              <span class="phi-sync-meta">
                <strong>MyAnimeList</strong>
                <small>${esc(mal.connected ? (mal.username || 'Connected') : 'Not linked')}</small>
              </span>
              <span class="phi-sync-act">${mal.connected ? 'Manage' : 'Link'}</span>
            </button>
            ${anyConnected ? `
              <button class="phi-sync-row" id="syncAllTrackersBtn" type="button">
                <span class="phi-sync-ico">${PHI_SYNC_SVG}</span>
                <span class="phi-sync-meta">
                  <strong>Sync all trackers</strong>
                  <small>Pull latest progress &amp; lists now</small>
                </span>
                <span class="phi-sync-act">Sync</span>
              </button>
            ` : ''}
          </div>

          <div class="phi-sync-group-label">Backup</div>
          <div class="phi-sync-card">
            <button class="phi-sync-row" data-open-trk-modal type="button">
              <span class="phi-sync-ico">${PHI_CLOUD_SVG}</span>
              <span class="phi-sync-meta">
                <strong>Google Drive</strong>
                <small>${esc(gg.connected ? (gg.email || 'Connected') : 'Back up your library')}</small>
              </span>
              <span class="phi-sync-act">${gg.connected ? 'Manage' : 'Connect'}</span>
            </button>
            <button class="phi-sync-row" id="exportLibBtn" type="button">
              <span class="phi-sync-ico">${PHI_DL_SVG}</span>
              <span class="phi-sync-meta">
                <strong>Export JSON</strong>
                <small>Save a copy to this phone</small>
              </span>
            </button>
            <button class="phi-sync-row" id="importLibBtn" type="button">
              <span class="phi-sync-ico">${PHI_UPLOAD_SVG}</span>
              <span class="phi-sync-meta">
                <strong>Import JSON</strong>
                <small>Restore from a file</small>
              </span>
            </button>
            <input type="file" id="importLibFile" accept=".json,application/json" hidden>
          </div>

          <div class="phi-sync-group-label">Danger zone</div>
          <div class="phi-sync-card">
            <button class="phi-sync-row is-danger" id="clearHistBtn" type="button">
              <span class="phi-sync-ico">${PHI_TRASH_SVG}</span>
              <span class="phi-sync-meta">
                <strong>Clear history</strong>
                <small>Asks you to confirm first</small>
              </span>
            </button>
          </div>
        </section>
      `;

      document.getElementById('closeSyncViewBtn')?.addEventListener('click', () => {
        state.librarySyncOpen = false;
        renderLibraryView();
      });
      root.querySelectorAll('[data-open-trk-modal]').forEach((b) => b.addEventListener('click', openTrackersModal));
      document.getElementById('syncAllTrackersBtn')?.addEventListener('click', async (e) => {
        const btn = e.currentTarget;
        const actEl = btn.querySelector('.phi-sync-act');
        btn.disabled = true;
        if (actEl) actEl.textContent = 'Syncing...';
        try {
          const res = await api('/api/trackers/sync', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ service: 'all' }),
          });
          state.trackers = res.status || state.trackers;
          state.library = res.library || state.library;
          toast(`Synced ${res.syncedCount || 0} entries from ${(res.syncedServices || []).join(', ') || 'accounts'}`);
          renderLibraryView();
        } catch (err) {
          toast(`Sync error: ${err.message}`);
          btn.disabled = false;
          if (actEl) actEl.textContent = 'Sync';
        }
      });
      document.getElementById('exportLibBtn')?.addEventListener('click', async () => {
        try {
          const res = await fetch('/api/library/export');
          const jsonText = await res.text();
          if (window.PsiAndroid?.exportJsonFile) {
            window.PsiAndroid.exportJsonFile('phi-library-backup.json', jsonText);
            toast('Library backup ready');
          } else {
            const blob = new Blob([jsonText], { type: 'application/json' });
            const url = URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.href = url;
            a.download = `phi-library-backup-${new Date().toISOString().slice(0, 10)}.json`;
            document.body.appendChild(a);
            a.click();
            a.remove();
            setTimeout(() => URL.revokeObjectURL(url), 1500);
            toast('Exported library backup JSON');
          }
        } catch (err) {
          toast(`Export failed: ${err.message}`);
        }
      });
      const importInput = document.getElementById('importLibFile');
      document.getElementById('importLibBtn')?.addEventListener('click', () => importInput?.click());
      importInput?.addEventListener('change', async (e) => {
        const file = e.target.files?.[0];
        if (!file) return;
        try {
          const text = await file.text();
          const parsed = JSON.parse(text);
          const res = await api('/api/library/import', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ ...parsed, mode: 'merge' }),
          });
          state.library = res.library || state.library;
          toast(`Imported ${res.importedContinue || 0} continue & ${res.importedBookmarks || 0} bookmarks`);
          renderLibraryView();
        } catch (err) {
          toast(`Import failed: ${err.message}`);
        } finally {
          e.target.value = '';
        }
      });
      document.getElementById('clearHistBtn')?.addEventListener('click', async () => {
        const ok = window.confirm('Clear all watch and reading history? This cannot be undone.');
        if (!ok) return;
        state.library = await api('/api/library', { method: 'DELETE' });
        toast('Watch & reading history cleared');
        renderLibraryView();
      });
      return;
    }

    const filterMap = {
      all: () => true,
      active: (t) => t.status === 'watching' || t.status === 'reading',
      plan: (t) => t.status === 'plan_to_watch' || t.status === 'plan_to_read',
      completed: (t) => t.status === 'completed',
      on_hold: (t) => t.status === 'on_hold',
      dropped: (t) => t.status === 'dropped',
    };
    const activeFilter = state.libraryFilter || 'all';
    const filteredTracked = allTracked.filter(filterMap[activeFilter] || filterMap.all);

    root.innerHTML = `
      <div class="phi-lib-page">
        <div class="phi-lib-top-bar">
          <div class="phi-lib-tabs" role="tablist" aria-label="Library filters">
            ${[
        ['all', `All ${allTracked.length}`],
        ['active', 'In progress'],
        ['plan', 'Plan to'],
        ['completed', 'Completed'],
        ['on_hold', 'On hold'],
        ['dropped', 'Dropped'],
      ].map(([k, lbl]) => `<button class="phi-lib-tab ${activeFilter === k ? 'active' : ''}" data-lib-filter="${k}" type="button" role="tab" aria-selected="${activeFilter === k ? 'true' : 'false'}">${esc(lbl)}</button>`).join('')}
          </div>
          <button class="phi-lib-sync-pill" id="openSyncViewBtn" type="button" aria-label="Sync and backup" title="Sync &amp; backup">${PHI_SYNC_SVG}<span>Sync</span></button>
        </div>

        ${filteredTracked.length ? `
          <div class="phi-lib-list">
            ${filteredTracked.map((t) => {
        const isAnime = String(t.mediaType || '').toLowerCase() === 'anime';
        const unit = isAnime ? 'Ep' : 'Ch';
        const totalCount = Math.max(0, Number(t.totalCount || 0));
        const curProg = clampTrackedProgress(t.progress, totalCount);
        const atMax = totalCount > 0 && curProg >= totalCount;
        const isCompleted = t.status === 'completed';
        const isPlan = t.status === 'plan_to_watch' || t.status === 'plan_to_read';
        const pct = isCompleted
          ? 100
          : (totalCount > 0
            ? Math.min(100, Math.round((curProg / totalCount) * 100))
            : (curProg > 0 ? 6 : 0));
        const opts = buildLibSelectOptions(t.mediaType);
        const statusLbl = formatCompactStatusLabel(t.status, t.mediaType);
        const actionBtnHtml = isCompleted
          ? `<button class="phi-lib-action-btn" data-card-trk-restart="${esc(t.key)}" type="button">${isAnime ? 'Rewatch' : 'Reread'}</button>`
          : isPlan
            ? `<button class="phi-lib-action-btn" data-card-trk-start="${esc(t.key)}" type="button">Start</button>`
            : `<button class="phi-lib-action-btn" data-card-trk-inc="${esc(t.key)}" type="button" ${atMax ? 'disabled' : ''}>${atMax ? 'Max' : `+1 ${unit}`}</button>`;
        return `
                <article class="phi-lib-card" data-tracked-key="${esc(t.key)}">
                  <img class="phi-lib-cover" src="${esc(phiCoverSrc(t.coverUrl, (t.mediaType || 'anime').toLowerCase() === 'anime' ? 'anime' : 'manga', t.malId || '', t.anilistId || '', t.title || ''))}" alt="${esc(t.title)}" data-trk-open="${esc(t.key)}" loading="lazy" onerror="${phiImgErrAttr((t.mediaType || 'anime').toLowerCase() === 'anime' ? 'anime' : 'manga', t.malId || '', t.anilistId || '', t.title || '')}">
                  <div class="phi-lib-body">
                    <div class="phi-lib-title-row">
                      <div class="phi-lib-title" title="${esc(t.title || t.key)}" data-trk-open="${esc(t.key)}">${esc(t.title || t.key)}</div>
                      <div class="phi-lib-more-wrap">
                        <button class="phi-lib-more-btn" type="button" data-lib-more="${esc(t.key)}" aria-label="More options for ${esc(t.title || 'item')}">${PHI_MORE_SVG}</button>
                        <div class="phi-lib-more-menu" data-lib-menu="${esc(t.key)}" hidden>
                          <button type="button" data-trk-open="${esc(t.key)}">Open series</button>
                          <button type="button" class="is-danger" data-lib-remove="${esc(t.key)}" data-lib-list="tracked" data-lib-title="${esc(t.title || 'item')}">Remove</button>
                        </div>
                      </div>
                    </div>
                    <div class="phi-lib-meta">${esc(buildLibMetaLine(t))}</div>
                    <div class="phi-lib-prog"><span style="width:${pct}%"></span></div>
                    <div class="phi-lib-controls">
                      <div class="phi-lib-select-wrap">
                        <span class="phi-lib-select-label">${esc(statusLbl)}</span>
                        ${PHI_CHEV_SVG}
                        <select class="phi-lib-select" data-card-trk-status="${esc(t.key)}" aria-label="Status for ${esc(t.title || 'item')}">
                          ${opts.map(([v, l]) => `<option value="${v}" ${t.status === v ? 'selected' : ''}>${esc(l)}</option>`).join('')}
                        </select>
                      </div>
                      ${actionBtnHtml}
                    </div>
                  </div>
                </article>`;
      }).join('')}
          </div>
        ` : `<div class="phi-dl-empty">No titles in this list yet. Watch or read any series, pick a status on its page, or tap <strong>Sync</strong> to import from AniList / MyAnimeList.</div>`}

        <section class="phi-lib-subsec">
          <div class="phi-dl-sec-head">
            <h2 class="phi-italic-heading">Continue</h2>
            <button class="phi-lib-link-btn" type="button" id="goDownloadedBtn">Offline →</button>
          </div>
          ${cont.length
        ? `<div class="grid-catalog phi-lib-uniform-grid">${cont.map((c) => renderMediaCard(c, c.mediaType, { removableList: 'continue', isContinue: true })).join('')}</div>`
        : `<div class="phi-dl-empty">Start watching an anime or reading a manga/manhwa to populate history.</div>`}
        </section>

        <section class="phi-lib-subsec">
          <div class="phi-dl-sec-head">
            <h2 class="phi-italic-heading">Bookmarks</h2>
            <span class="phi-lib-count-muted">${marks.length}</span>
          </div>
          ${marks.length
        ? `<div class="grid-catalog phi-lib-uniform-grid">${marks.map((b) => renderMediaCard(b, b.mediaType, { removableList: 'bookmark' })).join('')}</div>`
        : `<div class="phi-dl-empty">No bookmarks saved yet.</div>`}
        </section>
      </div>
    `;

    bindMediaCardClicks(root);
    document.getElementById('openSyncViewBtn')?.addEventListener('click', () => {
      state.librarySyncOpen = true;
      renderLibraryView();
      window.scrollTo(0, 0);
    });
    root.querySelectorAll('[data-lib-filter]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.libraryFilter = btn.dataset.libFilter;
        renderLibraryView();
      });
    });

    const closeAllMenus = () => {
      root.querySelectorAll('.phi-lib-more-menu').forEach((m) => { m.hidden = true; });
    };
    root.querySelectorAll('[data-lib-more]').forEach((btn) => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        const k = btn.dataset.libMore;
        const menu = root.querySelector(`[data-lib-menu="${CSS.escape ? CSS.escape(k) : k}"]`);
        const wasHidden = menu ? menu.hidden : true;
        closeAllMenus();
        if (menu) menu.hidden = !wasHidden;
      });
    });
    if (!root.__phiLibMenuDocBound) {
      root.__phiLibMenuDocBound = true;
      document.addEventListener('click', () => {
        root.querySelectorAll('.phi-lib-more-menu').forEach((m) => { m.hidden = true; });
      });
    }

    root.querySelectorAll('[data-trk-open]').forEach((el) => {
      el.addEventListener('click', () => {
        const key = el.dataset.trkOpen;
        openTrackedItem((state.library.trackedItems || {})[key]);
      });
    });
    root.querySelectorAll('[data-card-trk-restart]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const key = btn.dataset.cardTrkRestart;
        openTrackedItem((state.library.trackedItems || {})[key], { restart: true });
      });
    });
    root.querySelectorAll('[data-card-trk-start]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const key = btn.dataset.cardTrkStart;
        const cur = (state.library.trackedItems || {})[key];
        if (!cur) return;
        const isAnime = String(cur.mediaType || '').toLowerCase() === 'anime';
        const nextStatus = isAnime ? 'watching' : 'reading';
        await saveTrackedEntry({ ...cur, status: nextStatus, progress: Math.max(1, Number(cur.progress || 0)) });
        openTrackedItem({ ...cur, status: nextStatus, progress: Math.max(1, Number(cur.progress || 0)) });
      });
    });
    root.querySelectorAll('[data-card-trk-status]').forEach((sel) => {
      sel.addEventListener('change', async () => {
        const key = sel.dataset.cardTrkStatus;
        const cur = (state.library.trackedItems || {})[key];
        if (!cur) return;
        await saveTrackedEntry({ ...cur, status: sel.value || 'remove' });
        toast(sel.value ? `Updated status: ${formatTrackStatusLabel(sel.value, cur.mediaType)}` : 'Removed from tracked list');
        renderLibraryView();
      });
    });
    root.querySelectorAll('[data-card-trk-inc]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const key = btn.dataset.cardTrkInc;
        const cur = (state.library.trackedItems || {})[key];
        if (!cur) return;
        const tc = Math.max(0, Number(cur.totalCount || 0));
        const cp = clampTrackedProgress(cur.progress, tc);
        if (tc > 0 && cp >= tc) {
          toast(`Already at limit (${cp}/${tc})`);
          return;
        }
        const nextProg = clampTrackedProgress(Math.max(1, cp + 1), tc);
        const nextStatus = (tc && nextProg >= tc) ? 'completed' : cur.status;
        await saveTrackedEntry({ ...cur, progress: nextProg, status: nextStatus });
        toast(`Updated ${cur.title}: ${nextProg}`);
        renderLibraryView();
      });
    });
    root.querySelectorAll('[data-lib-remove]').forEach((btn) => {
      btn.addEventListener('click', async (e) => {
        e.stopPropagation();
        const key = btn.dataset.libRemove;
        const list = btn.dataset.libList || 'all';
        const title = btn.dataset.libTitle || 'item';
        state.library = await api('/api/library/remove', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ key, list }),
        });
        toast(`Removed "${title}" from Library`);
        renderLibraryView();
      });
    });
    document.getElementById('goDownloadedBtn')?.addEventListener('click', () => navigate('downloaded'));
  }

  async function openTrackersModal() {
    settingsDialog.classList.remove('fg-wide', 'settings-wide');
    const hdr = settingsDialog.querySelector('.modal-header');
    if (hdr) {
      const eb = hdr.querySelector('.eyebrow');
      const h2 = hdr.querySelector('h2');
      if (eb) eb.textContent = 'AniList · MyAnimeList · Google';
      if (h2) h2.textContent = 'Trackers & Cloud Sync';
    }
    state.trackers = await api('/api/trackers/status').catch(() => state.trackers || {});
    const t = state.trackers || {};
    const al = t.anilist || {};
    const mal = t.mal || {};
    const gg = t.google || {};
    const origin = window.location.origin;

    settingsModalBody.innerHTML = `
      <div class="tracker-connect-grid">
        <div class="tracker-connect-card">
          <h3>
            <span>AniList Sync</span>
            <span class="tracker-pill-tag ${al.connected ? 'linked' : ''}">${esc(al.connected ? (al.username || 'Connected') : 'Disconnected')}</span>
          </h3>
          <div style="font-size:12px;color:var(--text-muted);line-height:1.45">
            Two-way anime &amp; manga tracking via GraphQL. Enter an AniList OAuth Access Token (or open AniList implicit grant with your Client ID).
          </div>
          <div class="btn-row">
            <input id="alClientIdInput" style="flex:1;min-width:120px" placeholder="Optional AniList Client ID" value="">
            <button class="btn btn-sm" id="alAuthLaunchBtn" type="button">Authorize AniList</button>
          </div>
          <input id="alTokenInput" placeholder="Paste AniList Access Token or #access_token=... URL">
          <div class="btn-row">
            <button class="btn btn-sm btn-primary" id="alConnectBtn" type="button">Connect AniList</button>
            ${al.connected ? `<button class="btn btn-sm" id="alSyncBtn" type="button">${PHI_SYNC_SVG}<span>Sync Lists</span></button>` : ''}
            ${al.connected ? `<button class="btn btn-sm" id="alDiscBtn" type="button">Disconnect</button>` : ''}
          </div>
        </div>

        <div class="tracker-connect-card">
          <h3>
            <span>MyAnimeList (PKCE v2)</span>
            <span class="tracker-pill-tag ${mal.connected ? 'linked' : ''}">${esc(mal.connected ? (mal.username || 'Connected') : 'Disconnected')}</span>
          </h3>
          <div style="font-size:12px;color:var(--text-muted);line-height:1.45">
            Register an app on myanimelist.net/apiconfig (Redirect URI: <code>${esc(origin)}/api/trackers/mal/callback</code>) or paste a valid Bearer token.
          </div>
          <div class="btn-row">
            <input id="malClientIdInput" style="flex:1;min-width:120px" placeholder="MAL Client ID" value="${esc(mal.clientId || '')}">
            <button class="btn btn-sm" id="malPkceBtn" type="button">Start PKCE Sign-In</button>
          </div>
          <input id="malTokenOrCodeInput" placeholder="Paste Bearer Token or redirected ?code=... URL (for Android/manual)">
          <div class="btn-row">
            <button class="btn btn-sm btn-primary" id="malConnectBtn" type="button">Connect MAL</button>
            ${mal.connected ? `<button class="btn btn-sm" id="malSyncBtn" type="button">${PHI_SYNC_SVG}<span>Sync Lists</span></button>` : ''}
            ${mal.connected ? `<button class="btn btn-sm" id="malDiscBtn" type="button">Disconnect</button>` : ''}
          </div>
        </div>

        <div class="tracker-connect-card">
          <h3>
            <span>Google Account / Drive Cloud Sync</span>
            <span class="tracker-pill-tag ${gg.connected ? 'linked' : ''}">${esc(gg.connected ? (gg.email || 'Connected') : 'Disconnected')}</span>
          </h3>
          <div style="font-size:12px;color:var(--text-muted);line-height:1.45">
            Back up &amp; sync your full Phi library to Google Drive AppData using a Google OAuth token (<code>drive.appdata</code>), or use <strong>Export / Import JSON</strong> in Library to save directly to Drive on Android.
          </div>
          <input id="ggTokenInput" placeholder="Paste Google OAuth Access Token (drive.appdata + userinfo.email)">
          <div class="btn-row">
            <button class="btn btn-sm btn-primary" id="ggConnectBtn" type="button">Connect Google</button>
            ${gg.connected ? `<button class="btn btn-sm" id="ggSyncBtn" type="button">${PHI_CLOUD_SVG}<span>Sync Drive Now</span></button>` : ''}
            ${gg.connected ? `<button class="btn btn-sm" id="ggDiscBtn" type="button">Disconnect</button>` : ''}
          </div>
        </div>
      </div>
    `;

    document.getElementById('alAuthLaunchBtn').addEventListener('click', () => {
      const cid = document.getElementById('alClientIdInput').value.trim();
      if (!cid) { toast('Enter your AniList Client ID first'); return; }
      window.open(`https://anilist.co/api/v2/oauth/authorize?client_id=${encodeURIComponent(cid)}&response_type=token`, '_blank', 'noopener,noreferrer');
    });
    document.getElementById('alConnectBtn').addEventListener('click', async () => {
      const token = document.getElementById('alTokenInput').value.trim();
      if (!token) { toast('Paste an AniList access token first'); return; }
      try {
        state.trackers = await api('/api/trackers/connect', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ service: 'anilist', token }),
        });
        toast(`Connected AniList: ${state.trackers.anilist?.username}`);
        await openTrackersModal();
        if (state.route === 'library') renderLibraryView();
      } catch (err) { toast(`AniList error: ${err.message}`); }
    });
    document.getElementById('alSyncBtn')?.addEventListener('click', async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      try {
        const res = await api('/api/trackers/sync', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ service: 'anilist' }),
        });
        state.library = res.library || state.library;
        toast(`Synced ${res.syncedCount || 0} AniList entries`);
        if (state.route === 'library') renderLibraryView();
      } catch (err) { toast(`Sync error: ${err.message}`); }
      finally { btn.disabled = false; }
    });
    document.getElementById('alDiscBtn')?.addEventListener('click', async () => {
      state.trackers = await api('/api/trackers/disconnect', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ service: 'anilist' }),
      });
      toast('Disconnected AniList');
      await openTrackersModal();
      if (state.route === 'library') renderLibraryView();
    });

    document.getElementById('malPkceBtn').addEventListener('click', async () => {
      const cid = document.getElementById('malClientIdInput').value.trim();
      if (!cid) { toast('Enter your MAL Client ID first'); return; }
      try {
        const res = await api('/api/trackers/connect', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ service: 'mal', action: 'start-pkce', clientId: cid, redirectUri: `${origin}/api/trackers/mal/callback` }),
        });
        if (res.authUrl) window.open(res.authUrl, '_blank', 'noopener,noreferrer');
      } catch (err) { toast(`MAL PKCE error: ${err.message}`); }
    });
    document.getElementById('malConnectBtn').addEventListener('click', async () => {
      const raw = document.getElementById('malTokenOrCodeInput').value.trim();
      if (!raw) { toast('Paste MAL authorization code URL or Bearer token'); return; }
      try {
        const payload = raw.includes('code=')
          ? { service: 'mal', code: raw, redirectUri: `${origin}/api/trackers/mal/callback` }
          : { service: 'mal', token: raw };
        state.trackers = await api('/api/trackers/connect', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload),
        });
        toast(`Connected MAL: ${state.trackers.mal?.username}`);
        await openTrackersModal();
        if (state.route === 'library') renderLibraryView();
      } catch (err) { toast(`MAL error: ${err.message}`); }
    });
    document.getElementById('malSyncBtn')?.addEventListener('click', async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      try {
        const res = await api('/api/trackers/sync', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ service: 'mal' }),
        });
        state.library = res.library || state.library;
        toast(`Synced ${res.syncedCount || 0} MyAnimeList entries`);
        if (state.route === 'library') renderLibraryView();
      } catch (err) { toast(`MAL sync error: ${err.message}`); }
      finally { btn.disabled = false; }
    });
    document.getElementById('malDiscBtn')?.addEventListener('click', async () => {
      state.trackers = await api('/api/trackers/disconnect', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ service: 'mal' }),
      });
      toast('Disconnected MyAnimeList');
      await openTrackersModal();
      if (state.route === 'library') renderLibraryView();
    });

    document.getElementById('ggConnectBtn').addEventListener('click', async () => {
      const token = document.getElementById('ggTokenInput').value.trim();
      if (!token) { toast('Paste a Google OAuth Access Token first'); return; }
      try {
        state.trackers = await api('/api/trackers/connect', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ service: 'google', token }),
        });
        toast(`Connected Google: ${state.trackers.google?.email}`);
        await openTrackersModal();
        if (state.route === 'library') renderLibraryView();
      } catch (err) { toast(`Google auth error: ${err.message}`); }
    });
    document.getElementById('ggSyncBtn')?.addEventListener('click', async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      try {
        const res = await api('/api/trackers/sync', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ service: 'google', mode: 'sync' }),
        });
        state.library = res.library || state.library;
        toast('Synced library backup with Google Drive');
        if (state.route === 'library') renderLibraryView();
      } catch (err) { toast(`Drive sync error: ${err.message}`); }
      finally { btn.disabled = false; }
    });
    document.getElementById('ggDiscBtn')?.addEventListener('click', async () => {
      state.trackers = await api('/api/trackers/disconnect', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ service: 'google' }),
      });
      toast('Disconnected Google');
      await openTrackersModal();
      if (state.route === 'library') renderLibraryView();
    });

    if (!settingsDialog.open) settingsDialog.showModal();
  }

  // ---------- Phi Settings Modal ----------
  function fgStatusBadgeClass(status) {
    if (status === 'OK') return 'ok';
    if (status === 'POSSIBLE_FILTERING' || status === 'TIMEOUT' || status === 'PROXY_ERROR') return 'warn';
    if (status === 'UNTESTED') return '';
    return 'err';
  }

  async function openFortiGuardModal() {
    settingsDialog.classList.remove('settings-wide');
    settingsDialog.classList.add('fg-wide');
    const hdr = settingsDialog.querySelector('.modal-header');
    if (hdr) {
      const eb = hdr.querySelector('.eyebrow');
      const h2 = hdr.querySelector('h2');
      if (eb) eb.textContent = 'Network Compatibility & Diagnostics';
      if (h2) h2.textContent = 'FortiGuard';
    }
    settingsModalBody.innerHTML = `<div class="loading-screen" style="padding:26px"><img class="loading-gif" src="/loading.gif" alt="Loading..."><p>Loading network status...</p></div>`;
    if (!settingsDialog.open) settingsDialog.showModal();

    const renderFg = (data, testingNow = false) => {
      const cfg = data.config || {};
      const net = data.networkInfo || {};
      const providers = data.providers || [];
      const logs = data.logs || [];
      const diagOn = Boolean(cfg.diagnosticsEnabled);
      const gwActive = Boolean(data.gatewayActive);
      const hasFilt = Boolean(data.hasFilteringSignal);
      const filtText = data.lastRunAt
        ? (hasFilt ? `Possible filtering (${data.filteringCount})` : 'No filtering signatures')
        : 'Not tested yet';
      const filtCls = !data.lastRunAt ? '' : (hasFilt ? 'warn' : 'ok');
      const netLabel = `${net.transport || 'System Network'}${net.systemProxy ? ` · SysProxy ${net.systemProxy}` : ''}`;
      const lastTested = data.lastRunAt ? new Date(data.lastRunAt).toLocaleTimeString() : 'Never';
      const secretNote = data.secretBackend === 'android-keystore'
        ? 'Encrypted with Android Keystore'
        : 'Stored in separate local secret file';

      settingsModalBody.innerHTML = `
        <div class="fg-panel">
          <div class="btn-row" style="justify-content:space-between">
            <button class="btn btn-sm" id="fgBackBtn" type="button">← Back to Settings</button>
            <button class="btn btn-sm" id="fgOfflineBtn" type="button">Offline Library</button>
          </div>

          ${gwActive ? `
          <div class="fg-gateway-banner">
            <div>
              <strong>Approved Gateway Active:</strong> ${esc(data.gatewayLabel || `${cfg.gatewayHost}:${cfg.gatewayPort}`)}
              <div style="font-size:11.5px;color:var(--text-muted);margin-top:2px">Strict TLS certificate validation remains enabled. Loopback (127.0.0.1 / localhost) is always bypassed.</div>
            </div>
            <button class="btn btn-sm" id="fgQuickDisableGwBtn" type="button">Use Direct</button>
          </div>` : ''}

          <div class="fg-section">
            <div class="fg-toggle-row">
              <div>
                <strong>Enable Diagnostics</strong>
                <p>Manually activated. Off by default with zero background probes or startup overhead. Resets local diagnostics only; does not alter external network firewalls.</p>
              </div>
              <label class="fg-switch">
                <input id="fgDiagToggle" type="checkbox" ${diagOn ? 'checked' : ''}>
                <span>${diagOn ? 'ON' : 'OFF'}</span>
              </label>
            </div>
            <div class="fg-stats-grid">
              <div class="fg-stat-card">
                <span>Network</span>
                <strong title="${esc(netLabel)}">${esc(netLabel)}</strong>
              </div>
              <div class="fg-stat-card">
                <span>Restriction Check</span>
                <strong><span class="fg-badge ${filtCls}">${esc(filtText)}</span></strong>
              </div>
              <div class="fg-stat-card">
                <span>Outbound Route</span>
                <strong><span class="fg-badge ${gwActive ? 'warn' : 'ok'}">${gwActive ? esc(data.gatewayLabel) : 'Direct (Default)'}</span></strong>
              </div>
            </div>
          </div>

          <div class="fg-section">
            <div class="fg-section-head">
              <div>
                <span class="eyebrow" style="margin-bottom:4px;display:block">Network Compatibility</span>
                <h3>Provider Connectivity Status</h3>
              </div>
              <div class="btn-row">
                <button class="btn btn-sm" id="fgRetryFailedBtn" type="button" ${!diagOn || testingNow || !(data.unavailableCount > 0) ? 'disabled' : ''}>Retry Failed</button>
                <button class="btn btn-sm btn-primary" id="fgTestAllBtn" type="button" ${!diagOn || testingNow ? 'disabled' : ''}>
                  ${testingNow ? 'Testing...' : 'Test All Sources'}
                </button>
              </div>
            </div>
            <div class="fg-compat-summary">
              <div class="fg-compat-kv">
                <span>Total registered sources</span>
                <strong>${data.totalRegistered ?? providers.length}</strong>
              </div>
              <div class="fg-compat-kv">
                <span>Available</span>
                <strong class="ok">${data.availableCount ?? data.okCount ?? 0}</strong>
              </div>
              <div class="fg-compat-kv">
                <span>Unavailable</span>
                <strong class="${(data.unavailableCount ?? data.failCount ?? 0) > 0 ? 'err' : ''}">${data.unavailableCount ?? data.failCount ?? 0}</strong>
              </div>
              <div class="fg-compat-kv">
                <span>Playback-ready sources</span>
                <strong class="ok">${data.playbackReadyCount ?? 0}</strong>
              </div>
            </div>
            <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;font-size:11.5px;color:var(--text-muted)">
              <span>Last checked: <strong>${esc(data.lastRunAt ? formatRelativeTime(data.lastRunAt) || lastTested : 'Never')}</strong>${data.healthCache ? ` · Health cache: ${data.healthCache.okEntries || 0} OK (${data.healthCache.okTtlSec || 180}s) · ${data.healthCache.failEntries || 0} fail (${data.healthCache.failTtlSec || 30}s)` : ''}</span>
              <button class="btn btn-sm" id="fgResetCacheBtn" type="button" style="padding:3px 9px;font-size:11px">Reset Health Cache</button>
            </div>
            ${!diagOn ? `<div style="font-size:12px;color:var(--text-muted)">Enable Diagnostics above to run manual connectivity checks across all ${providers.length} registered sources. Failed checks never remove sources or library items.</div>` : ''}
            <div class="fg-table-wrap">
              <table class="fg-table">
                <thead>
                  <tr>
                    <th>Provider</th>
                    <th>Type</th>
                    <th>Status</th>
                    <th>Latency</th>
                    <th>Reliability</th>
                    <th>Details</th>
                  </tr>
                </thead>
                <tbody>
                  ${providers.map((p) => `
                    <tr>
                      <td><strong>${esc(p.name)}</strong><div style="font-size:10.5px;color:var(--text-dim);font-family:var(--font-mono)">${esc(p.host)}</div></td>
                      <td>${esc(p.category)}</td>
                      <td><span class="fg-badge ${fgStatusBadgeClass(p.status)}">${esc(p.statusLabel || p.status)}</span></td>
                      <td style="font-family:var(--font-mono)">${p.latencyMs ? `${p.latencyMs}ms` : '—'}</td>
                      <td style="font-family:var(--font-mono)">${typeof p.reliabilityPct === 'number' ? `${p.reliabilityPct}%` : '—'}</td>
                      <td class="fg-msg">${esc(p.message || '')}</td>
                    </tr>`).join('')}
                </tbody>
              </table>
            </div>
          </div>

          <form class="fg-section" id="fgGatewayForm">
            <div class="fg-toggle-row">
              <div>
                <strong>Approved Proxy / Gateway Configuration</strong>
                <p>Use only a gateway explicitly authorized by your network administrator. No public proxies, automatic tunneling, or TLS bypass.</p>
              </div>
              <label class="fg-switch">
                <input id="fgGwToggle" name="gatewayEnabled" type="checkbox" ${cfg.gatewayEnabled ? 'checked' : ''}>
                <span>${cfg.gatewayEnabled ? 'ACTIVE' : 'OFF'}</span>
              </label>
            </div>
            <div class="form-grid" style="margin:4px 0 0">
              <div class="field">
                <label>Protocol</label>
                <select name="gatewayType">
                  <option value="http" ${cfg.gatewayType !== 'socks' ? 'selected' : ''}>HTTP / HTTPS Gateway</option>
                  <option value="socks" ${cfg.gatewayType === 'socks' ? 'selected' : ''}>SOCKS5 Proxy</option>
                </select>
              </div>
              <div class="field">
                <label>Gateway Host / IP</label>
                <input name="gatewayHost" type="text" placeholder="proxy.your-org.local" value="${esc(cfg.gatewayHost || '')}" autocomplete="off">
              </div>
              <div class="field">
                <label>Port</label>
                <input name="gatewayPort" type="number" min="1" max="65535" placeholder="8080" value="${cfg.gatewayPort ? esc(cfg.gatewayPort) : ''}">
              </div>
              <div class="field">
                <label>Username (optional)</label>
                <input name="gatewayUsername" type="text" placeholder="Optional" value="${esc(cfg.gatewayUsername || '')}" autocomplete="off">
              </div>
              <div class="field">
                <label>Password (optional · ${esc(secretNote)})</label>
                <input name="gatewayPassword" type="password" placeholder="${cfg.hasPassword ? '•••••••• (Saved securely)' : 'Leave blank if none'}" autocomplete="new-password">
              </div>
              <div class="field">
                <label>Bypass Hosts (localhost always bypassed)</label>
                <input name="bypassHosts" type="text" placeholder="*.local, intranet.org" value="${esc(cfg.bypassHosts || '')}" autocomplete="off">
              </div>
            </div>
            ${cfg.hasPassword ? `
              <label style="display:inline-flex;align-items:center;gap:6px;font-size:12px;color:var(--text-muted);cursor:pointer">
                <input name="clearPassword" type="checkbox"> Clear saved gateway password
              </label>` : ''}
            <div class="btn-row" style="justify-content:space-between">
              <button class="btn btn-sm" id="fgDisableAllBtn" type="button">Reset Network Compatibility Settings</button>
              <button class="btn btn-sm btn-primary" type="submit">Save Gateway Config</button>
            </div>
          </form>

          <div class="fg-section">
            <div class="fg-section-head">
              <h3>Connection Logs (${logs.length})</h3>
              <button class="btn btn-sm" id="fgClearLogsBtn" type="button" ${logs.length ? '' : 'disabled'}>Clear Logs</button>
            </div>
            ${logs.length ? `
              <div class="fg-logs">
                ${logs.map((l) => `
                  <div class="fg-log-row">
                    <strong>[${esc(l.ts)}]</strong> ${esc(l.route)} · <strong>${esc(l.category)}</strong>${l.httpCode ? ` (${l.httpCode})` : ''}${l.latencyMs ? ` · ${l.latencyMs}ms` : ''} — ${esc(l.host || l.source)}: ${esc(l.message)}
                  </div>`).join('')}
              </div>` : `<div style="font-size:12px;color:var(--text-muted)">No connection events recorded yet. Secrets and credentials are never logged.</div>`}
          </div>

          <div style="font-size:12px;color:var(--text-muted)">
            Your saved library, bookmarks, watch/reading progress, and downloaded episodes/chapters remain completely accessible regardless of network status.
          </div>
        </div>
      `;

      document.getElementById('fgBackBtn')?.addEventListener('click', openSettingsModal);
      document.getElementById('fgOfflineBtn')?.addEventListener('click', () => {
        settingsDialog.classList.remove('fg-wide', 'settings-wide');
        settingsDialog.close();
        navigate('downloaded');
      });

      document.getElementById('fgDiagToggle')?.addEventListener('change', async (e) => {
        const nextOn = e.target.checked;
        try {
          const updated = await api('/api/netcompat/config', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ diagnosticsEnabled: nextOn }),
          });
          await refreshSystemAndLibraryQuiet();
          renderFg(updated, false);
          toast(nextOn ? 'FortiGuard diagnostics enabled' : 'FortiGuard diagnostics disabled');
        } catch (err) {
          e.target.checked = !nextOn;
          toast(err.message);
        }
      });

      document.getElementById('fgTestAllBtn')?.addEventListener('click', async () => {
        renderFg(data, true);
        try {
          const updated = await api('/api/netcompat/test', { method: 'POST' });
          renderFg(updated, false);
          toast(`Tested ${updated.totalRegistered || updated.providers?.length || 0} sources · ${updated.availableCount ?? updated.okCount ?? 0} available`);
        } catch (err) {
          toast(`Diagnostics error: ${err.message}`);
          renderFg(data, false);
        }
      });

      document.getElementById('fgRetryFailedBtn')?.addEventListener('click', async () => {
        renderFg(data, true);
        try {
          const updated = await api('/api/netcompat/test?failedOnly=1', { method: 'POST' });
          renderFg(updated, false);
          toast(`Retried failed sources · ${updated.availableCount ?? 0}/${updated.totalRegistered ?? 0} available`);
        } catch (err) {
          toast(`Retry error: ${err.message}`);
          renderFg(data, false);
        }
      });

      document.getElementById('fgResetCacheBtn')?.addEventListener('click', async () => {
        try {
          const updated = await api('/api/netcompat/cache/invalidate', { method: 'POST' });
          state.netCompatCacheGen = Number(updated.healthCache?.generation || (state.netCompatCacheGen + 1));
          state.reader.prefetchedEntry = null;
          renderFg(updated, false);
          toast('Source health cache reset');
        } catch (err) { toast(err.message); }
      });

      document.getElementById('fgQuickDisableGwBtn')?.addEventListener('click', async () => {
        try {
          const updated = await api('/api/netcompat/config', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ gatewayEnabled: false }),
          });
          await refreshSystemAndLibraryQuiet();
          renderFg(updated, false);
          toast('Switched back to direct networking');
        } catch (err) { toast(err.message); }
      });

      document.getElementById('fgDisableAllBtn')?.addEventListener('click', async () => {
        try {
          const updated = await api('/api/netcompat/config', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ disableAll: true }),
          });
          await refreshSystemAndLibraryQuiet();
          renderFg(updated, false);
          toast('Network compatibility settings reset to defaults');
        } catch (err) { toast(err.message); }
      });

      document.getElementById('fgGatewayForm')?.addEventListener('submit', async (e) => {
        e.preventDefault();
        const fd = new FormData(e.target);
        const payload = {
          gatewayEnabled: Boolean(fd.get('gatewayEnabled')),
          gatewayType: String(fd.get('gatewayType') || 'http'),
          gatewayHost: String(fd.get('gatewayHost') || '').trim(),
          gatewayPort: Number(fd.get('gatewayPort') || 0),
          gatewayUsername: String(fd.get('gatewayUsername') || '').trim(),
          gatewayPassword: String(fd.get('gatewayPassword') || ''),
          bypassHosts: String(fd.get('bypassHosts') || '').trim(),
          clearPassword: Boolean(fd.get('clearPassword')),
        };
        try {
          const updated = await api('/api/netcompat/config', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload),
          });
          await refreshSystemAndLibraryQuiet();
          renderFg(updated, false);
          toast(updated.gatewayActive ? `Approved gateway active: ${updated.gatewayLabel}` : 'Saved gateway config (direct mode)');
        } catch (err) {
          toast(`Gateway error: ${err.message}`);
        }
      });

      document.getElementById('fgClearLogsBtn')?.addEventListener('click', async () => {
        try {
          const updated = await api('/api/netcompat/logs/clear', { method: 'POST' });
          renderFg(updated, false);
          toast('Cleared connection logs');
        } catch (err) { toast(err.message); }
      });
    };

    try {
      const status = await api('/api/netcompat/status');
      renderFg(status, false);
    } catch (err) {
      settingsModalBody.innerHTML = `<div class="empty-state"><p>Could not load FortiGuard status: ${esc(err.message)}</p><button class="btn btn-sm" id="fgErrBack" type="button">← Back</button></div>`;
      document.getElementById('fgErrBack')?.addEventListener('click', openSettingsModal);
    }
  }

  async function refreshSystemAndLibraryQuiet() {
    try {
      const sys = await api('/api/system/status');
      state.system = sys;
      updateEngineBadge();
    } catch (_) { }
  }

  async function openSettingsModal() {
    settingsDialog.classList.remove('fg-wide', 'settings-wide');
    settingsDialog.classList.add('settings-wide');
    const hdr = settingsDialog.querySelector('.modal-header');
    if (hdr) {
      const eb = hdr.querySelector('.eyebrow');
      const h2 = hdr.querySelector('h2');
      if (eb) eb.textContent = 'Appearance & Playback';
      if (h2) h2.textContent = 'Phi Settings';
    }
    await refreshSystemAndLibrary();
    const s = state.system || {};
    const c = s.config || {};
    const nc = s.netCompat || {};
    const linked = getConnectedTrackerNames();
    const fgLabel = nc.gatewayActive ? 'Gateway Active' : (nc.diagnosticsEnabled ? 'Diagnostics On' : 'Off');
    const fgCls = nc.gatewayActive ? 'warn' : (nc.diagnosticsEnabled ? 'ok' : '');
    const effMode = getEffectiveThemeMode();
    const themeCardsHtml = PHI_THEMES.map((t) => {
      const p = effMode === 'light' ? t.light : t.dark;
      const isActive = t.id === state.themeName;
      return `
        <button class="theme-card ${isActive ? 'active' : ''}" type="button" data-theme-pick="${esc(t.id)}" aria-pressed="${isActive}">
          <span class="theme-mockup" style="background:${p.bg}">
            <span class="tm-check" aria-hidden="true">✓</span>
            <span class="tm-topbar" style="background:${p.bar}"></span>
            <span class="tm-card" style="background:${p.card}">
              <span class="tm-swatch"><i style="background:${p.s1}"></i><i style="background:${p.s2}"></i></span>
            </span>
            <span class="tm-bottom" style="background:${p.card}">
              <i class="tm-dot" style="background:${p.dot}"></i>
              <i class="tm-pill" style="background:${p.pill}"></i>
            </span>
          </span>
          <span class="theme-card-name">${esc(t.name)}</span>
        </button>
      `;
    }).join('');
    settingsModalBody.innerHTML = `
      <div class="appearance-section">
        <span class="appearance-label">Theme</span>
        <div class="theme-mode-seg" role="group" aria-label="Color Mode">
          ${[['system', 'System'], ['light', 'Light'], ['dark', 'Dark']].map(([m, label]) => `
            <button class="theme-mode-btn ${state.themeMode === m ? 'active' : ''}" type="button" data-theme-mode="${m}" aria-pressed="${state.themeMode === m}">
              ${state.themeMode === m ? '✓ ' : ''}${label}
            </button>
          `).join('')}
        </div>
        <div class="theme-grid" id="themePickerGrid" role="radiogroup" aria-label="Color Themes">
          ${themeCardsHtml}
        </div>
        <label class="anim-toggle-row" for="fluidAnimToggle">
          <div>
            <strong>Fluid Smooth Animations</strong>
            <small>Smooth spring transitions on tabs, modals, toolbars, and toasts</small>
          </div>
          <span class="phi-switch">
            <input type="checkbox" id="fluidAnimToggle" ${state.fluidAnim ? 'checked' : ''}>
            <span class="phi-switch-track"></span>
          </span>
        </label>
        <div class="perf-mode-block">
          <div class="perf-mode-meta">
            <strong>Visual Effects</strong>
            <small id="perfModeHint">${esc(getPerfModeHintText())}</small>
          </div>
          <div class="theme-mode-seg" role="group" aria-label="Visual Effects Mode">
            ${[['auto', 'Auto'], ['lite', 'Optimized'], ['full', 'Full']].map(([m, label]) => `
              <button class="theme-mode-btn ${getStoredPerfMode() === m ? 'active' : ''}" type="button" data-perf-pick="${m}" aria-pressed="${getStoredPerfMode() === m}">
                ${getStoredPerfMode() === m ? '✓ ' : ''}${label}
              </button>
            `).join('')}
          </div>
        </div>
      </div>
      <form id="settingsConfigForm">
        <div class="form-grid">
          <div class="field">
            <label>Default Stream Quality</label>
            <select name="defaultQuality">
              ${['best', '1080p', '720p', '480p', 'worst'].map((q) => `<option value="${q}" ${c.defaultQuality === q ? 'selected' : ''}>${q === 'best' ? 'Best Available' : q}</option>`).join('')}
            </select>
          </div>
          <div class="field">
            <label>Default Audio Track</label>
            <select name="defaultAudio">
              <option value="sub" ${c.defaultAudio === 'sub' ? 'selected' : ''}>Subtitled</option>
              <option value="dub" ${c.defaultAudio === 'dub' ? 'selected' : ''}>Dubbed</option>
            </select>
          </div>
          <div class="field">
            <label>Comic Reader Mode</label>
            <select name="readerMode">
              <option value="auto" ${c.readerMode === 'auto' ? 'selected' : ''}>Auto (Long-Strip / Paged)</option>
              <option value="strip" ${c.readerMode === 'strip' ? 'selected' : ''}>Always Long-Strip</option>
              <option value="single" ${c.readerMode === 'single' ? 'selected' : ''}>Always Single Page</option>
            </select>
          </div>
          <div class="field">
            <label>Image Compression (Data Saver)</label>
            <select name="dataSaver">
              <option value="false" ${!c.dataSaver ? 'selected' : ''}>High Quality (Original)</option>
              <option value="true" ${c.dataSaver ? 'selected' : ''}>Data Saver (Faster on Mobile)</option>
            </select>
          </div>
          ${(window.PsiAndroid && typeof window.PsiAndroid.openNativePlayer === 'function') ? `
          <div class="field">
            <label>Anime Player Engine</label>
            <select id="phiPlayerEngineSelect">
              <option value="native_1080p" ${getNativePlayerEnginePref() === 'native_1080p' ? 'selected' : ''}>Native ExoPlayer for 1080p (Recommended)</option>
              <option value="native_all" ${getNativePlayerEnginePref() === 'native_all' ? 'selected' : ''}>Always Native ExoPlayer</option>
              <option value="webview" ${getNativePlayerEnginePref() === 'webview' ? 'selected' : ''}>Built-in WebView Player</option>
            </select>
          </div>
          <div class="field">
            <label>Native Video Decoder</label>
            <select id="phiNativeDecoderSelect">
              <option value="auto" ${getNativeDecoderPref() === 'auto' ? 'selected' : ''}>Auto Safe (skips c2.qti.avc at 1080p)</option>
              <option value="sw" ${getNativeDecoderPref() === 'sw' ? 'selected' : ''}>Force Software (c2.android.avc)</option>
              <option value="hw" ${getNativeDecoderPref() === 'hw' ? 'selected' : ''}>Hardware Default</option>
            </select>
          </div>` : ''}
        </div>
        <div class="settings-entry-list">
          <button class="settings-entry-card" id="settingsFortiGuardBtn" type="button">
            <div>
              <strong>FortiGuard</strong>
              <small>Network compatibility and connectivity diagnostics.</small>
            </div>
            <span class="fg-badge ${fgCls}">${esc(fgLabel)}</span>
          </button>
          ${renderUpdateCardHtml()}
        </div>
        <div class="btn-row" style="justify-content:space-between;margin-top:16px">
          <button class="btn btn-sm" id="settingsTrackersBtn" type="button">
            ${PHI_LINK_SVG}<span>Trackers (${linked.length ? esc(linked.join(' · ')) : 'AniList / MAL / Google'})</span>
          </button>
          <button class="btn btn-primary" type="submit">Save Preferences</button>
        </div>
      </form>
    `;
    document.getElementById('settingsTrackersBtn').addEventListener('click', openTrackersModal);
    document.getElementById('settingsFortiGuardBtn').addEventListener('click', openFortiGuardModal);
    document.getElementById('phiPlayerEngineSelect')?.addEventListener('change', (e) => {
      try { localStorage.setItem('phi_player_engine', e.target.value); } catch (_) { }
      toast('Saved player engine preference');
    });
    document.getElementById('phiNativeDecoderSelect')?.addEventListener('change', (e) => {
      try { localStorage.setItem('phi_native_decoder', e.target.value); } catch (_) { }
      toast('Saved decoder preference');
    });
    bindUpdateCardEvents();

    const refreshThemePickerCards = () => {
      const m = getEffectiveThemeMode();
      settingsModalBody.querySelectorAll('[data-theme-mode]').forEach((b) => {
        const active = b.dataset.themeMode === state.themeMode;
        b.classList.toggle('active', active);
        b.setAttribute('aria-pressed', active ? 'true' : 'false');
        const label = b.dataset.themeMode === 'system' ? 'System' : (b.dataset.themeMode === 'light' ? 'Light' : 'Dark');
        b.textContent = (active ? '✓ ' : '') + label;
      });
      settingsModalBody.querySelectorAll('[data-theme-pick]').forEach((card) => {
        const t = PHI_THEMES.find((x) => x.id === card.dataset.themePick);
        if (!t) return;
        const p = m === 'light' ? t.light : t.dark;
        const active = t.id === state.themeName;
        card.classList.toggle('active', active);
        card.setAttribute('aria-pressed', active ? 'true' : 'false');
        const mock = card.querySelector('.theme-mockup');
        if (mock) mock.style.background = p.bg;
        const bar = card.querySelector('.tm-topbar');
        if (bar) bar.style.background = p.bar;
        const inner = card.querySelector('.tm-card');
        if (inner) inner.style.background = p.card;
        const sw = card.querySelectorAll('.tm-swatch > i');
        if (sw[0]) sw[0].style.background = p.s1;
        if (sw[1]) sw[1].style.background = p.s2;
        const bot = card.querySelector('.tm-bottom');
        if (bot) bot.style.background = p.card;
        const dot = card.querySelector('.tm-dot');
        if (dot) dot.style.background = p.dot;
        const pill = card.querySelector('.tm-pill');
        if (pill) pill.style.background = p.pill;
      });
    };

    settingsModalBody.querySelectorAll('[data-theme-mode]').forEach((btn) => {
      btn.addEventListener('click', () => {
        applyTheme(state.themeName, btn.dataset.themeMode, state.fluidAnim);
        refreshThemePickerCards();
      });
    });
    settingsModalBody.querySelectorAll('[data-theme-pick]').forEach((card) => {
      card.addEventListener('click', () => {
        applyTheme(card.dataset.themePick, state.themeMode, state.fluidAnim);
        refreshThemePickerCards();
      });
    });
    document.getElementById('fluidAnimToggle')?.addEventListener('change', (e) => {
      applyTheme(state.themeName, state.themeMode, Boolean(e.target.checked));
    });
    settingsModalBody.querySelectorAll('[data-perf-pick]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const picked = btn.dataset.perfPick || 'auto';
        applyPerfMode(picked);
        settingsModalBody.querySelectorAll('[data-perf-pick]').forEach((b) => {
          const active = b.dataset.perfPick === picked;
          b.classList.toggle('active', active);
          b.setAttribute('aria-pressed', active ? 'true' : 'false');
          const lbl = b.dataset.perfPick === 'auto' ? 'Auto' : (b.dataset.perfPick === 'lite' ? 'Optimized' : 'Full');
          b.textContent = (active ? '✓ ' : '') + lbl;
        });
        const hintEl = document.getElementById('perfModeHint');
        if (hintEl) hintEl.textContent = getPerfModeHintText();
      });
    });

    document.getElementById('settingsConfigForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const raw = Object.fromEntries(fd.entries());
      const payload = {
        ...raw,
        dataSaver: raw.dataSaver === 'true',
      };
      const res = await api('/api/system/config', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      state.system = res;
      state.watch.quality = res.config.defaultQuality;
      state.watch.mode = res.config.defaultAudio;
      state.reader.dataSaver = Boolean(res.config.dataSaver);
      updateEngineBadge();
      settingsDialog.close();
      toast('Saved Phi preferences');
    });

    if (!settingsDialog.open) settingsDialog.showModal();
  }

  // ---------- Offline Activity & Routing Helpers ----------
  const ONLINE_ONLY_ROUTES = new Set(['home', 'anime', 'manhwa', 'manga', 'schedule']);

  function isDeviceOffline() {
    if (window.PsiAndroid && typeof window.PsiAndroid.getNetworkTransport === 'function') {
      try {
        const t = String(window.PsiAndroid.getNetworkTransport() || '');
        if (t === 'Offline') return true;
        if (t && t !== 'Unknown') return false;
      } catch (_) { }
    }
    return navigator.onLine === false || Boolean(state.isDeviceOffline);
  }

  function renderOfflineScreenHtml(opts = {}) {
    const title = opts.title || "You're Offline";
    const desc = opts.description || 'Connection to the server is unavailable. Your downloaded episodes, offline chapters, and saved library are still accessible.';
    const detail = opts.detail ? sanitizeClientDiagText(opts.detail) : '';
    const showDiag = opts.showDiag !== false;
    return `
      <div class="phi-offline-screen" role="status" aria-live="polite">
        <div class="phi-offline-art-wrap">
          <img class="phi-offline-art" src="/phi-connection-lost.svg" alt="Connection to the server is broken">
        </div>
        <h2 class="phi-offline-title">${esc(title)}</h2>
        <p class="phi-offline-desc">${esc(desc)}</p>
        ${detail ? `<p class="phi-offline-detail">${esc(detail)}</p>` : ''}
        <div class="phi-offline-actions">
          <button class="btn btn-primary phi-offline-btn" id="phiOfflineRetryBtn" type="button">↻ Retry</button>
          <button class="btn phi-offline-btn" id="phiOfflineLibraryBtn" type="button">${PHI_DL_SVG}<span>Offline Library</span></button>
          ${showDiag ? `<button class="btn phi-offline-btn" id="phiOfflineDiagBtn" type="button">Diagnostics</button>` : ''}
        </div>
      </div>
      <div id="phiOfflineMediaMount" class="phi-offline-media-mount"></div>
    `;
  }

  async function mountOfflineDownloadedMedia(mountId = 'phiOfflineMediaMount') {
    const host = document.getElementById(mountId);
    if (!host) return;
    const [anRes, cmRes, nvRes, libRes] = await Promise.allSettled([
      api('/api/downloads'),
      api('/api/manga-downloads'),
      api('/api/novel/downloads'),
      api('/api/library'),
    ]);
    if (!document.getElementById(mountId)) return;
    if (libRes.status === 'fulfilled' && libRes.value) {
      state.library = libRes.value;
    }
    const animeItems = (anRes.status === 'fulfilled' ? (anRes.value?.items || []) : [])
      .filter((d) => d && d.status === 'completed');
    const comicSeries = (cmRes.status === 'fulfilled' ? (cmRes.value?.series || []) : [])
      .filter((s) => s && (s.chapters || []).some((c) => c.status === 'completed'));
    const novelItems = (nvRes.status === 'fulfilled' ? (nvRes.value?.items || []) : []);
    const manhwaSeries = comicSeries.filter((s) => {
      const mt = String(s.mediaType || '').toLowerCase();
      return mt === 'manhwa' || mt === 'manhua' || !mt;
    });
    const mangaSeries = comicSeries.filter((s) => String(s.mediaType || '').toLowerCase() === 'manga');
    const contItems = state.library?.continueItems || [];

    // Build Continue Watching & Reading items that are ACTUALLY available offline
    const offlineContinue = [];
    const seenCont = new Set();
    contItems.forEach((c) => {
      const mt = String(c.mediaType || '').toLowerCase();
      if (mt === 'anime') {
        const matchDl = animeItems.find((d) =>
          (c.miruroId && d.miruroId && c.miruroId === d.miruroId && String(d.episode) === String(c.episode))
          || (String(d.title || '').toLowerCase() === String(c.title || '').toLowerCase() && String(d.episode) === String(c.episode))
        );
        if (matchDl && !seenCont.has(c.key)) {
          seenCont.add(c.key);
          offlineContinue.push({ kind: 'anime', cont: c, dl: matchDl });
        }
      } else if (mt === 'novel') {
        const matchNv = novelItems.find((n) => `novel:${n.id}` === c.key || (c.mangadexId && n.id === c.mangadexId));
        if (matchNv && !seenCont.has(c.key)) {
          seenCont.add(c.key);
          offlineContinue.push({ kind: 'novel', cont: c, novel: matchNv });
        }
      } else {
        const matchSer = comicSeries.find((s) =>
          s.seriesKey === c.key || (c.mangadexId && s.mangadexId === c.mangadexId)
        );
        if (matchSer && !seenCont.has(c.key)) {
          seenCont.add(c.key);
          const doneChs = (matchSer.chapters || []).filter((ch) => ch.status === 'completed');
          const exactCh = doneChs.find((ch) => ch.chapterId === c.chapterId || String(ch.chapter) === String(c.chapter));
          offlineContinue.push({ kind: mt || 'manhwa', cont: c, series: matchSer, chId: exactCh?.chapterId || '' });
        }
      }
    });

    if (!animeItems.length && !manhwaSeries.length && !mangaSeries.length && !novelItems.length && !offlineContinue.length) {
      host.innerHTML = '';
      return;
    }

    const renderComicRail = (title, list, prefix) => {
      if (!list.length) return '';
      return `
        <section class="phi-rec-section">
          <div class="phi-rec-head">
            <div class="phi-rec-title-wrap">
              <h3>${esc(title)}</h3>
              <small>${list.length} series saved locally</small>
            </div>
          </div>
          <div class="phi-rec-rail">
            ${list.map((s, idx) => {
        const doneCount = (s.chapters || []).filter((c) => c.status === 'completed').length;
        const cov = s.localCoverUrl || s.coverUrl || '';
        return `
                <article class="phi-rec-card" data-off-${prefix}="${idx}">
                  <div class="phi-rec-poster">
                    <img src="${esc(cov || '/phi-card-placeholder.svg')}" alt="${esc(s.title)}" loading="lazy" decoding="async" onerror="this.onerror=null;this.src='/phi-card-placeholder.svg'">
                    <span class="phi-off-badge">${doneCount} ch</span>
                  </div>
                  <div class="phi-rec-card-title">${esc(s.title)}</div>
                </article>
              `;
      }).join('')}
          </div>
        </section>
      `;
    };

    const continueHtml = offlineContinue.length ? `
      <section class="phi-rec-section">
        <div class="phi-rec-head">
          <div class="phi-rec-title-wrap">
            <h3>Continue Watching &amp; Reading</h3>
            <small>Ready to resume offline</small>
          </div>
        </div>
        <div class="phi-rec-rail">
          ${offlineContinue.map((entry, idx) => {
      const c = entry.cont;
      const cov = entry.kind === 'anime'
        ? (entry.dl.coverUrl || c.coverUrl || '')
        : (entry.kind === 'novel'
          ? (entry.novel.coverUrl || c.coverUrl || '')
          : (entry.series.localCoverUrl || entry.series.coverUrl || c.coverUrl || ''));
      const badge = entry.kind === 'anime'
        ? `EP ${entry.dl.episode}${Number(c.playbackTime || 0) > 2 ? ` · ${formatClock(c.playbackTime)}` : ''}`
        : `Ch.${c.chapter || c.progressValue || '1'}`;
      const pct = entry.kind === 'anime'
        ? (Number(c.duration || 0) > 0 ? Math.min(100, Math.round((Number(c.playbackTime || 0) / Number(c.duration)) * 100)) : 0)
        : Math.min(100, Math.round(Number(c.scrollRatio || 0) * 100));
      return `
              <article class="phi-rec-card" data-off-cont="${idx}">
                <div class="phi-rec-poster">
                  <img src="${esc(cov || '/phi-card-placeholder.svg')}" alt="${esc(c.title)}" loading="lazy" decoding="async" onerror="this.onerror=null;this.src='/phi-card-placeholder.svg'">
                  <span class="phi-off-badge">${esc(badge)}</span>
                  ${pct > 0 ? `<div class="phi-off-prog"><span style="width:${pct}%"></span></div>` : ''}
                </div>
                <div class="phi-rec-card-title">${esc(c.title)}</div>
              </article>
            `;
    }).join('')}
        </div>
      </section>
    ` : '';

    const animeHtml = animeItems.length ? `
      <section class="phi-rec-section">
        <div class="phi-rec-head">
          <div class="phi-rec-title-wrap">
            <h3>Downloaded Anime</h3>
            <small>${animeItems.length} episode${animeItems.length === 1 ? '' : 's'} saved locally</small>
          </div>
        </div>
        <div class="phi-rec-rail">
          ${animeItems.map((dl, idx) => `
            <article class="phi-rec-card" data-off-anime="${idx}">
              <div class="phi-rec-poster">
                <img src="${esc(phiCoverSrc(dl.coverUrl, 'anime', dl.malId || '', dl.anilistId || '', dl.title || ''))}" alt="${esc(dl.title)}" loading="lazy" decoding="async" onerror="${phiImgErrAttr('anime', dl.malId || '', dl.anilistId || '', dl.title || '')}">
                <span class="phi-off-badge">EP ${esc(dl.episode)}</span>
              </div>
              <div class="phi-rec-meta">${esc(String(dl.mode || 'sub').toUpperCase())}${dl.quality ? ` · ${esc(dl.quality)}` : ''}</div>
              <div class="phi-rec-card-title">${esc(dl.title)}</div>
            </article>
          `).join('')}
        </div>
      </section>
    ` : '';

    const novelRailHtml = novelItems.length ? `
      <section class="phi-rec-section">
        <div class="phi-rec-head">
          <div class="phi-rec-title-wrap">
            <h3>Offline Light Novels</h3>
            <small>${novelItems.length} book${novelItems.length === 1 ? '' : 's'} saved locally</small>
          </div>
        </div>
        <div class="phi-rec-rail">
          ${novelItems.map((nv, idx) => `
            <article class="phi-rec-card" data-off-novel="${idx}">
              <div class="phi-rec-poster">
                <img src="${esc(phiCoverSrc(nv.coverUrl, 'novel', nv.malId || '', nv.anilistId || '', nv.title || ''))}" alt="${esc(nv.title)}" loading="lazy" decoding="async" onerror="${phiImgErrAttr('novel', nv.malId || '', nv.anilistId || '', nv.title || '')}">
                <span class="phi-off-badge">${Number(nv.completedCount || nv.chapterCount || 0)} ch</span>
              </div>
              <div class="phi-rec-card-title">${esc(nv.title)}</div>
            </article>
          `).join('')}
        </div>
      </section>
    ` : '';

    host.innerHTML = `
      <div class="phi-offline-media-head">
        <h2>Downloaded Media</h2>
        <button class="btn btn-sm" id="phiOffManageBtn" type="button">Manage</button>
      </div>
      ${continueHtml}
      ${animeHtml}
      ${renderComicRail('Downloaded Manhwa', manhwaSeries, 'manhwa')}
      ${renderComicRail('Downloaded Manga', mangaSeries, 'manga')}
      ${novelRailHtml}
    `;

    document.getElementById('phiOffManageBtn')?.addEventListener('click', () => navigate('downloaded'));
    host.querySelectorAll('[data-off-cont]').forEach((el) => {
      el.addEventListener('click', () => {
        const entry = offlineContinue[Number(el.dataset.offCont)];
        if (!entry) return;
        if (entry.kind === 'anime') {
          openOfflineDownload(entry.dl, { resumeTime: Number(entry.cont?.playbackTime || 0) });
        } else if (entry.kind === 'novel') {
          openNovelDetail({
            id: entry.novel.id,
            source: 'local',
            title: entry.novel.title,
            coverUrl: entry.novel.coverUrl || '',
            resumeChapterId: entry.cont?.chapterId || '',
            resumeScrollRatio: Number(entry.cont?.scrollRatio || 0),
          });
        } else {
          openOfflineComicSeries(entry.series, entry.chId || '');
        }
      });
    });
    host.querySelectorAll('[data-off-novel]').forEach((el) => {
      el.addEventListener('click', () => {
        const nv = novelItems[Number(el.dataset.offNovel)];
        if (!nv) return;
        const cont = contItems.find((c) => c.key === `novel:${nv.id}`);
        openNovelDetail({
          id: nv.id,
          source: 'local',
          title: nv.title,
          coverUrl: nv.coverUrl || '',
          resumeChapterId: cont?.chapterId || '',
          resumeScrollRatio: Number(cont?.scrollRatio || 0),
        });
      });
    });
    host.querySelectorAll('[data-off-anime]').forEach((el) => {
      el.addEventListener('click', () => {
        const dl = animeItems[Number(el.dataset.offAnime)];
        if (dl) openOfflineDownload(dl);
      });
    });
    host.querySelectorAll('[data-off-manhwa]').forEach((el) => {
      el.addEventListener('click', () => {
        const s = manhwaSeries[Number(el.dataset.offManhwa)];
        if (s) openOfflineComicSeries(s);
      });
    });
    host.querySelectorAll('[data-off-manga]').forEach((el) => {
      el.addEventListener('click', () => {
        const s = mangaSeries[Number(el.dataset.offManga)];
        if (s) openOfflineComicSeries(s);
      });
    });
  }

  function renderOfflineActivity(route, opts = {}) {
    const targetRoute = route || state.route || 'home';
    state.offlineActiveRoute = targetRoute;
    state.route = targetRoute;
    setNavActive(targetRoute);
    topbar.classList.remove('reader-hidden');
    destroyPlayer();
    root.innerHTML = renderOfflineScreenHtml(opts);
    document.getElementById('phiOfflineRetryBtn')?.addEventListener('click', () => {
      if (typeof opts.onRetry === 'function') {
        safeRun(() => opts.onRetry());
      } else {
        state.offlineActiveRoute = '';
        navigate(targetRoute, { forceOnlineRetry: true });
      }
    });
    document.getElementById('phiOfflineLibraryBtn')?.addEventListener('click', () => navigate('downloaded'));
    document.getElementById('phiOfflineDiagBtn')?.addEventListener('click', () => openFortiGuardModal());
    mountOfflineDownloadedMedia('phiOfflineMediaMount').catch(() => { });
  }

  // ---------- Routing & Global Events ----------
  async function safeRun(fn) {
    try {
      await fn();
    } catch (err) {
      const rawMsg = err?.message || String(err);
      const isFirewall = /FortiGuard|network firewall/i.test(rawMsg);
      const is403 = /HTTP 403/i.test(rawMsg) && !isFirewall;
      const isNet = isDeviceOffline() || /UnknownHost|ConnectException|SocketTimeout|SSL|FortiGuard|network firewall|Failed to fetch|NetworkError|HTTP 502|HTTP 503|HTTP 504/i.test(rawMsg);
      if (isNet || is403) {
        state.offlineActiveRoute = state.route || 'home';
        topbar.classList.remove('reader-hidden');
        destroyPlayer();
        root.innerHTML = renderOfflineScreenHtml({
          title: is403 ? 'Access Denied (HTTP 403)' : (isDeviceOffline() ? "You're Offline" : 'Connection Lost'),
          description: is403
            ? 'The provider returned HTTP 403 (access denied or bot protection). Your library and downloaded content remain accessible.'
            : 'Connection to the server is unavailable on this network. Your downloaded episodes, offline chapters, and saved library remain accessible.',
          detail: rawMsg,
          showDiag: true,
        });
      } else {
        root.innerHTML = `
          <div class="empty-state">
            <h3>Unable to Load</h3>
            <p>${esc(sanitizeClientDiagText(rawMsg))}</p>
            <div class="btn-row" style="justify-content:center;margin-top:12px">
              <button class="btn btn-sm btn-primary" id="phiOfflineRetryBtn" type="button">↻ Retry</button>
              <button class="btn btn-sm" id="phiOfflineLibraryBtn" type="button">Offline Library</button>
            </div>
          </div>
        `;
      }
      document.getElementById('phiOfflineRetryBtn')?.addEventListener('click', () => {
        state.offlineActiveRoute = '';
        safeRun(fn);
      });
      document.getElementById('phiOfflineLibraryBtn')?.addEventListener('click', () => navigate('downloaded'));
      document.getElementById('phiOfflineDiagBtn')?.addEventListener('click', () => openFortiGuardModal());
    }
  }

  function navigate(route, opts = {}) {
    if (state.route === 'watch' || state.route === 'reader') {
      flushActiveProgress(true);
    }
    clearDlPollTimer();
    state.watch.playerGen = (state.watch.playerGen || 0) + 1;
    state.watch.fallbackLocked = false;
    state.routeSeq++;

    if (ONLINE_ONLY_ROUTES.has(route) && isDeviceOffline()) {
      if (opts.forceOnlineRetry) {
        toast('Still offline — check Wi-Fi or mobile data');
      }
      renderOfflineActivity(route, {
        title: "You're Offline",
        description: 'Connection to the server is unavailable. Your downloaded episodes, offline chapters, and saved library are still accessible.',
        onRetry: () => navigate(route, { forceOnlineRetry: true }),
      });
      return;
    }

    closeMediaModeArc();
    closeCollectionMenu();
    state.offlineActiveRoute = '';
    if (route === 'home') safeRun(() => renderHome(Boolean(opts.forceOnlineRetry)));
    else if (route === 'anime') safeRun(() => renderAnimeCatalog());
    else if (route === 'manhwa') safeRun(() => renderMangaCatalog('manhwa'));
    else if (route === 'manga') safeRun(() => renderMangaCatalog('manga'));
    else if (route === 'novels') safeRun(() => renderNovelsCatalog());
    else if (route === 'schedule') safeRun(() => renderScheduleView(''));
    else if (route === 'downloaded') safeRun(() => renderDownloadedView());
    else if (route === 'library') {
      state.librarySyncOpen = false;
      safeRun(() => renderLibraryView());
    }
  }

  const sysColorSchemeMq = window.matchMedia ? window.matchMedia('(prefers-color-scheme: light)') : null;

  function getEffectiveThemeMode() {
    if (state.themeMode === 'system') {
      return sysColorSchemeMq?.matches ? 'light' : 'dark';
    }
    return state.themeMode === 'light' ? 'light' : 'dark';
  }

  function applyTheme(themeName = state.themeName, themeMode = state.themeMode, fluidAnim = state.fluidAnim) {
    if (themeName === 'yotsuba-light') { themeName = 'yotsuba'; themeMode = 'light'; }
    else if (themeName === 'yotsuba-dark') { themeName = 'yotsuba'; themeMode = 'dark'; }

    const validTheme = PHI_THEMES.find((t) => t.id === themeName) || PHI_THEMES[0];
    const validMode = ['system', 'light', 'dark'].includes(themeMode) ? themeMode : 'dark';
    const anim = Boolean(fluidAnim);

    state.themeName = validTheme.id;
    state.themeMode = validMode;
    state.fluidAnim = anim;
    const effMode = getEffectiveThemeMode();
    state.theme = `${validTheme.id}-${effMode}`;

    const rootEl = document.documentElement;
    rootEl.setAttribute('data-theme', validTheme.id);
    rootEl.setAttribute('data-mode', effMode);
    rootEl.setAttribute('data-fluid-anim', anim ? 'true' : 'false');
    rootEl.removeAttribute('data-style');

    try {
      localStorage.setItem('phi_theme_name', validTheme.id);
      localStorage.setItem('phi_theme_mode', validMode);
      localStorage.setItem('phi_fluid_anim', anim ? 'true' : 'false');
      localStorage.removeItem('phi_design_style');
      localStorage.setItem('psi_theme', state.theme);
    } catch (_) { }

    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      metaTheme.setAttribute('content', (effMode === 'light' ? validTheme.light : validTheme.dark).bg);
    }

    const lbl = document.getElementById('themeToggleLabel');
    const icon = document.getElementById('themeIcon');
    if (icon) icon.innerHTML = effMode === 'light' ? PHI_MOON_SVG : PHI_SUN_SVG;
    if (lbl) lbl.textContent = validTheme.name.split(' ')[0];
  }

  sysColorSchemeMq?.addEventListener?.('change', () => {
    if (state.themeMode === 'system') applyTheme(state.themeName, 'system', state.fluidAnim);
  });

  document.getElementById('themeToggleBtn')?.addEventListener('click', () => {
    const nextMode = getEffectiveThemeMode() === 'light' ? 'dark' : 'light';
    applyTheme(state.themeName, nextMode, state.fluidAnim);
  });

  mainNav?.querySelectorAll('.nav-pill').forEach((btn) => {
    btn.addEventListener('click', (e) => {
      if (btn.dataset.collectionTrigger) {
        e.stopPropagation();
        toggleCollectionMenu(btn);
        return;
      }
      navigate(btn.dataset.route);
    });
  });
  mobileNav?.querySelectorAll('.mb-nav-btn').forEach((btn) => {
    btn.addEventListener('click', (e) => {
      if (btn.dataset.collectionTrigger) {
        e.stopPropagation();
        toggleCollectionMenu(btn);
        return;
      }
      if (btn.dataset.modeTrigger) {
        e.stopPropagation();
        toggleMediaModeArc();
        return;
      }
      navigate(btn.dataset.route);
    });
  });
  document.getElementById('collectionMenuBackdrop')?.addEventListener('click', closeCollectionMenu);
  document.querySelectorAll('[data-collection-go]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const target = btn.dataset.collectionGo;
      closeCollectionMenu();
      if (target) navigate(target);
    });
  });
  document.getElementById('mediaModeBackdrop')?.addEventListener('click', closeMediaModeArc);
  document.getElementById('mediaModeHubBtn')?.addEventListener('click', closeMediaModeArc);
  document.querySelectorAll('[data-pick-mode]').forEach((el) => {
    const pick = () => {
      const mode = el.getAttribute('data-pick-mode');
      closeMediaModeArc();
      if (mode) navigate(mode);
    };
    el.addEventListener('click', pick);
    el.addEventListener('keydown', (ev) => {
      if (ev.key === 'Enter' || ev.key === ' ') { ev.preventDefault(); pick(); }
    });
  });
  document.getElementById('mobileScheduleBtn')?.addEventListener('click', () => navigate('schedule'));
  document.getElementById('brandBtn').addEventListener('click', () => navigate('home'));

  // ---------- Live Search Suggestions ----------
  const suggestClientCache = new Map();
  let suggestDebounceTimer = null;
  let suggestAbort = null;
  let suggestFocusIdx = -1;
  let lastSuggestItems = [];

  function hideSuggestions() {
    if (searchSuggestions) searchSuggestions.hidden = true;
    suggestFocusIdx = -1;
  }

  function renderSuggestions(items, q, loading = false) {
    if (!searchSuggestions) return;
    if (loading) {
      searchSuggestions.innerHTML = `<div class="suggest-status">Finding matches for "${esc(q)}"...</div>`;
      searchSuggestions.hidden = false;
      return;
    }
    lastSuggestItems = items || [];
    suggestFocusIdx = -1;
    if (!lastSuggestItems.length) {
      searchSuggestions.innerHTML = `
        <div class="suggest-status">No instant matches for "${esc(q)}". Press Enter to search all catalogs.</div>
      `;
      searchSuggestions.hidden = false;
      return;
    }
    searchSuggestions.innerHTML = lastSuggestItems.map((it, idx) => {
      const kind = (it.mediaType || (it.episodeCount || it.episodes ? 'anime' : 'manhwa')).toLowerCase();
      const score = it.averageScore ? `★ ${(it.averageScore / 10).toFixed(1)}` : '';
      const sub = kind === 'anime'
        ? (it.episodeCount ? `${it.episodeCount} eps` : (it.format || 'Anime'))
        : (it.lastChapter ? `Ch. ${it.lastChapter}` : (it.seasonYear ? `${it.seasonYear}` : 'Series'));
      return `
        <button class="suggest-item" type="button" data-suggest-idx="${idx}" role="option">
          <img class="suggest-thumb" src="${esc(phiCoverSrc(it.coverUrl, (it.kind || it.mediaType || 'anime').toLowerCase() === 'anime' ? 'anime' : 'manga', it.malId || '', it.anilistId || '', it.title || ''))}" alt="" loading="lazy" onerror="${phiImgErrAttr((it.kind || it.mediaType || 'anime').toLowerCase() === 'anime' ? 'anime' : 'manga', it.malId || '', it.anilistId || '', it.title || '')}">
          <div class="suggest-info">
            <div class="suggest-title">${esc(it.title)}</div>
            <div class="suggest-meta">
              <span class="suggest-badge ${esc(kind)}">${esc(kind)}</span>
              ${sub ? `<span>${esc(sub)}</span>` : ''}
              ${score ? `<span>${esc(score)}</span>` : ''}
            </div>
          </div>
        </button>
      `;
    }).join('') + `
      <button class="suggest-footer" type="button" id="suggestSeeAllBtn">
        Search all results for "${esc(q)}" →
      </button>
    `;
    searchSuggestions.hidden = false;

    searchSuggestions.querySelectorAll('[data-suggest-idx]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const picked = lastSuggestItems[Number(btn.dataset.suggestIdx)];
        hideSuggestions();
        if (!picked) return;
        const kind = (picked.mediaType || 'manhwa').toLowerCase();
        if (kind === 'anime') {
          safeRun(() => openAnimeWatch({
            miruroId: picked.miruroId || '',
            anilistId: picked.anilistId || 0,
            title: picked.title || '',
            searchIndex: picked.searchIndex || 1,
            coverUrl: picked.coverUrl || '',
          }));
        } else {
          safeRun(() => openMangaDetail(picked.mangadexId || '', {
            mangadexId: picked.mangadexId || '',
            anilistId: picked.anilistId || 0,
            title: picked.title || '',
            coverUrl: picked.coverUrl || '',
          }));
        }
      });
    });
    document.getElementById('suggestSeeAllBtn')?.addEventListener('click', () => {
      hideSuggestions();
      safeRun(() => runOmniSearch(q, searchScope.value));
    });
  }

  async function fetchLiveSuggestions() {
    const q = (omniInput.value || '').trim();
    if (q.length < 2) {
      hideSuggestions();
      return;
    }
    const scope = searchScope.value || 'all';
    const src = state.mangaSource || 'atsu';
    const cKey = `${scope}|${src}|${q.toLowerCase()}`;
    if (suggestClientCache.has(cKey)) {
      renderSuggestions(suggestClientCache.get(cKey), q, false);
      return;
    }
    if (suggestAbort) suggestAbort.abort();
    suggestAbort = new AbortController();
    renderSuggestions([], q, true);
    try {
      const res = await fetch(
        `/api/search/suggest?q=${encodeURIComponent(q)}&scope=${encodeURIComponent(scope)}&source=${encodeURIComponent(src)}`,
        { signal: suggestAbort.signal }
      );
      if (!res.ok) return;
      const data = await res.json();
      if ((omniInput.value || '').trim() !== q) return;
      const items = data.items || [];
      suggestClientCache.set(cKey, items);
      renderSuggestions(items, q, false);
    } catch (err) {
      if (err?.name !== 'AbortError') hideSuggestions();
    }
  }

  function scheduleSuggestions() {
    clearTimeout(suggestDebounceTimer);
    const q = (omniInput.value || '').trim();
    if (q.length < 2) {
      hideSuggestions();
      return;
    }
    suggestDebounceTimer = setTimeout(fetchLiveSuggestions, 210);
  }

  omniInput.addEventListener('input', scheduleSuggestions);
  const mobileSearchToggleBtn = document.getElementById('mobileSearchToggleBtn');
  if (mobileSearchToggleBtn) {
    const closeMobileSearch = () => {
      topbar.classList.remove('is-search-open');
      mobileSearchToggleBtn.setAttribute('aria-expanded', 'false');
    };
    mobileSearchToggleBtn.addEventListener('click', (e) => {
      e.stopPropagation();
      const willOpen = !topbar.classList.contains('is-search-open');
      topbar.classList.toggle('is-search-open', willOpen);
      mobileSearchToggleBtn.setAttribute('aria-expanded', String(willOpen));
      if (willOpen) {
        setTimeout(() => omniInput.focus(), 80);
      } else {
        omniInput.blur();
      }
    });
    document.getElementById('omniSearchForm')?.addEventListener('submit', () => {
      if (window.innerWidth <= 768) closeMobileSearch();
    });
    document.addEventListener('click', (e) => {
      if (window.innerWidth > 768) return;
      if (!topbar.classList.contains('is-search-open')) return;
      if (e.target.closest('#topbar')) return;
      closeMobileSearch();
    });
    omniInput.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && window.innerWidth <= 768) closeMobileSearch();
    });
  }
  omniInput.addEventListener('focus', () => {
    if ((omniInput.value || '').trim().length >= 2) fetchLiveSuggestions();
  });
  omniInput.addEventListener('keydown', (e) => {
    if (searchSuggestions.hidden) return;
    const rows = [...searchSuggestions.querySelectorAll('.suggest-item')];
    if (e.key === 'ArrowDown' && rows.length) {
      e.preventDefault();
      suggestFocusIdx = (suggestFocusIdx + 1) % rows.length;
      rows.forEach((r, i) => r.classList.toggle('is-focused', i === suggestFocusIdx));
    } else if (e.key === 'ArrowUp' && rows.length) {
      e.preventDefault();
      suggestFocusIdx = (suggestFocusIdx - 1 + rows.length) % rows.length;
      rows.forEach((r, i) => r.classList.toggle('is-focused', i === suggestFocusIdx));
    } else if (e.key === 'Enter' && suggestFocusIdx >= 0 && rows[suggestFocusIdx]) {
      e.preventDefault();
      rows[suggestFocusIdx].click();
    } else if (e.key === 'Escape') {
      hideSuggestions();
    }
  });
  searchScope.addEventListener('change', () => {
    if ((omniInput.value || '').trim().length >= 2) fetchLiveSuggestions();
  });
  document.addEventListener('click', (e) => {
    if (searchWrap && !searchWrap.contains(e.target)) hideSuggestions();
  });

  omniForm.addEventListener('submit', (e) => {
    e.preventDefault();
    hideSuggestions();
    safeRun(() => runOmniSearch(omniInput.value, searchScope.value));
  });
  document.getElementById('openSettingsBtn').addEventListener('click', openSettingsModal);
  document.getElementById('closeSettingsBtn').addEventListener('click', () => {
    settingsDialog.classList.remove('fg-wide', 'settings-wide');
    settingsDialog.close();
  });
  document.getElementById('closeReaderChaptersBtn').addEventListener('click', () => readerChaptersDialog.close());
  document.getElementById('closeReaderSettingsBtn').addEventListener('click', () => readerSettingsDialog.close());
  document.getElementById('closeMangaDownloadBtn')?.addEventListener('click', () => mangaDownloadDialog?.close());
  window.addEventListener('scroll', () => {
    if (state.route === 'reader') {
      updateReaderProgressBar();
      if (!state.reader.restorePending && state.reader.mode === 'strip') {
        clearTimeout(readerSaveTimer);
        readerSaveTimer = setTimeout(() => {
          if (state.route === 'reader' && Math.abs((window.scrollY || 0) - state.reader.lastSavedScrollY) >= 80) {
            state.reader.lastSavedScrollY = window.scrollY || 0;
            flushActiveProgress(false);
          }
        }, 1600);
      }
    } else if (state.route === 'novel-reader') {
      clearTimeout(readerSaveTimer);
      readerSaveTimer = setTimeout(() => {
        if (state.route === 'novel-reader') flushActiveProgress(false);
      }, 1200);
    }
  }, { passive: true });

  window.__psiFlushProgress = () => flushActiveProgress(true);
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden') {
      flushActiveProgress(true);
    }
  });
  window.addEventListener('pagehide', () => flushActiveProgress(true));

  document.addEventListener('keydown', (e) => {
    const tag = document.activeElement?.tagName;
    if (tag === 'INPUT' || tag === 'SELECT' || tag === 'TEXTAREA') return;

    if (state.route === 'watch') {
      const video = document.getElementById('animeVideo');
      if (!video) return;
      const k = e.key.toLowerCase();
      if (e.key === ' ' || k === 'k') { e.preventDefault(); video.paused ? video.play().catch(() => { }) : video.pause(); }
      else if (e.key === 'ArrowRight' || k === 'l') {
        e.preventDefault();
        state.watch.resumeTime = 0;
        video.currentTime = Math.min(Number.isFinite(video.duration) && video.duration > 0 ? video.duration : video.currentTime + 10, video.currentTime + 10);
        flashSeekOverlay('fwd');
        renderCustomSubtitleCue(video);
      } else if (e.key === 'ArrowLeft' || k === 'j') {
        e.preventDefault();
        state.watch.resumeTime = 0;
        video.currentTime = Math.max(0, video.currentTime - 10);
        flashSeekOverlay('back');
        renderCustomSubtitleCue(video);
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        setVideoVolume(Math.min(1, Number(state.watch.volume || 0) + 0.1), false, true);
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        const nv = Math.max(0, Number(state.watch.volume || 0) - 0.1);
        setVideoVolume(nv, nv === 0, true);
      } else if (k === 'm') {
        const nowMuted = !(state.watch.muted || video.muted);
        setVideoVolume(state.watch.volume > 0 ? state.watch.volume : 1, nowMuted, true);
      } else if (k === 'c') {
        if (typeof window.__phiToggleCaptions === 'function') window.__phiToggleCaptions();
      } else if (k === 'z') {
        cycleVideoFit();
      } else if (e.key === '[') {
        const speeds = [0.5, 0.75, 1, 1.25, 1.5, 2];
        const idx = Math.max(0, speeds.indexOf(Number(state.watch.playbackSpeed || 1)) - 1);
        setVideoSpeed(speeds[idx], true);
      } else if (e.key === ']') {
        const speeds = [0.5, 0.75, 1, 1.25, 1.5, 2];
        const cur = speeds.indexOf(Number(state.watch.playbackSpeed || 1));
        const idx = Math.min(speeds.length - 1, (cur < 0 ? 2 : cur) + 1);
        setVideoSpeed(speeds[idx], true);
      } else if (k === 'n') {
        stepEpisode(1);
      } else if (k === 'p') {
        stepEpisode(-1);
      } else if (k === 'f') {
        e.preventDefault();
        togglePwFullscreen();
      } else if (e.key === 'Escape') {
        const pop = document.getElementById('pwSettingsPopover');
        const sm = document.getElementById('pwServerMenu');
        const subM = document.getElementById('pwSubMenu');
        if ((pop && !pop.hidden) || (sm && !sm.hidden) || (subM && !subM.hidden)) {
          if (pop) pop.hidden = true;
          if (sm) sm.hidden = true;
          if (subM) subM.hidden = true;
          return;
        }
        const shell = document.getElementById('playerShell');
        if (document.body.classList.contains('is-pw-fullscreen') || shell?.classList.contains('is-pw-fullscreen')) {
          exitPwFullscreen();
        }
      }
    } else if (state.route === 'reader') {
      if (e.key === 'ArrowRight' || e.key.toLowerCase() === 'j') {
        if (state.reader.mode === 'strip') stepChapter(1);
        else stepReaderPage(1);
      } else if (e.key === 'ArrowLeft' || e.key.toLowerCase() === 'k') {
        if (state.reader.mode === 'strip') stepChapter(-1);
        else stepReaderPage(-1);
      } else if (e.key.toLowerCase() === 'h') {
        state.reader.hudVisible = !state.reader.hudVisible;
        document.getElementById('readerHud')?.classList.toggle('is-hidden', !state.reader.hudVisible);
      } else if (e.key.toLowerCase() === 'p' || (e.key === ' ' && state.reader.mode === 'strip')) {
        e.preventDefault();
        toggleAutoScroll();
      }
    }
  });

  window.__psiHandleBack = () => {
    const modeArc = document.getElementById('mediaModeArc');
    if (modeArc && !modeArc.hidden) { closeMediaModeArc(); return true; }
    const colMenu = document.getElementById('collectionMenu');
    if (colMenu && !colMenu.hidden) { closeCollectionMenu(); return true; }
    const anDlDlg = document.getElementById('animeDownloadDialog');
    if (anDlDlg?.open) { anDlDlg.close(); return true; }
    const dlDlg = document.getElementById('mangaDownloadDialog');
    if (dlDlg?.open) { dlDlg.close(); return true; }
    const chDlg = document.getElementById('readerChaptersDialog');
    if (chDlg?.open) { chDlg.close(); return true; }
    const rsDlg = document.getElementById('readerSettingsDialog');
    if (rsDlg?.open) { rsDlg.close(); return true; }
    if (settingsDialog?.open) { settingsDialog.close(); return true; }
    if (searchSuggestions && !searchSuggestions.hidden) { hideSuggestions(); return true; }
    if (state.route === 'novel-reader') {
      stopNovelTts();
      document.body.classList.remove('novel-immersive');
      safeRun(() => renderNovelDetailView(state.novelDetail));
      return true;
    }
    if (state.route === 'novel-detail') {
      navigate('novels');
      return true;
    }
    if (state.route === 'reader') {
      flushActiveProgress(true);
      safeRun(() => renderMangaDetailView({}));
      return true;
    }
    if (state.route === 'watch') {
      const shell = document.getElementById('playerShell');
      if (document.body.classList.contains('is-pw-fullscreen') || shell?.classList.contains('is-pw-fullscreen')) {
        exitPwFullscreen();
        return true;
      }
      flushActiveProgress(true);
      const target = (state.prevRoute && state.prevRoute !== 'watch' && state.prevRoute !== 'reader') ? state.prevRoute : 'home';
      navigate(target);
      return true;
    }
    if (state.route === 'library' && state.librarySyncOpen) {
      state.librarySyncOpen = false;
      renderLibraryView();
      return true;
    }
    if (state.route !== 'home') {
      navigate('home');
      return true;
    }
    return false;
  };

  function handleDeviceOfflineDetected() {
    state.isDeviceOffline = true;
    try { suggestClientCache.clear(); } catch (_) { }
    state.reader.prefetchedEntry = null;
    if (ONLINE_ONLY_ROUTES.has(state.route)) {
      renderOfflineActivity(state.route, {
        title: "You're Offline",
        description: 'Connection to the server is unavailable. Your downloaded episodes, offline chapters, and saved library are still accessible.',
        onRetry: () => navigate(state.route, { forceOnlineRetry: true }),
      });
    } else if (state.route === 'watch' && state.watch.streamData?.streams?.[0]?.server !== 'offline-disk') {
      toast('Connection lost — offline downloads remain available');
    } else if (state.route === 'reader' && !state.reader.comic?.offline) {
      toast('Connection lost — offline chapters remain available');
    }
  }

  function handleDeviceOnlineRestored(transport = '') {
    state.isDeviceOffline = false;
    state.netCompatCacheGen = (state.netCompatCacheGen || 0) + 1;
    state.reader.prefetchedEntry = null;
    fetch('/api/netcompat/cache/invalidate', { method: 'POST' }).catch(() => { });
    if (state.offlineActiveRoute && ONLINE_ONLY_ROUTES.has(state.offlineActiveRoute)) {
      const target = state.offlineActiveRoute;
      state.offlineActiveRoute = '';
      navigate(target, { forceOnlineRetry: true });
      return;
    }
    if (state.route === 'home' && state.homeData?.offline) {
      renderHome(true).catch(() => { });
    } else if (transport && transport !== 'Offline' && state.route === 'watch' && state.watch.streamData?.noPlayableSources) {
      toast(`Network changed (${transport}) — tap Retry to retest sources`);
    }
  }

  window.__psiOnAppResume = () => {
    if (isDeviceOffline()) {
      handleDeviceOfflineDetected();
    } else if (state.offlineActiveRoute && ONLINE_ONLY_ROUTES.has(state.offlineActiveRoute)) {
      handleDeviceOnlineRestored('');
    } else if (state.route === 'home' && state.homeData?.offline) {
      renderHome(true).catch(() => { });
    }
  };
  window.__psiOnNetworkChanged = (transport) => {
    try { suggestClientCache.clear(); } catch (_) { }
    state.netCompatCacheGen = (state.netCompatCacheGen || 0) + 1;
    state.reader.prefetchedEntry = null;
    if (transport === 'Offline') {
      handleDeviceOfflineDetected();
    } else {
      handleDeviceOnlineRestored(transport);
    }
  };
  window.addEventListener('offline', () => {
    handleDeviceOfflineDetected();
  });
  window.addEventListener('online', () => {
    handleDeviceOnlineRestored('');
  });

  // Global fallback: any broken card/cover/poster image swaps to phi-card-placeholder.svg
  document.addEventListener('error', (e) => {
    const img = e.target;
    if (!img || img.tagName !== 'IMG') return;
    if (img.dataset.phiPhApplied === '1') return;
    if (img.closest('.reader-page-slot') || img.closest('#pagedCanvas')) return;
    const src = String(img.getAttribute('src') || '');
    if (src.includes('phi-card-placeholder.svg') || src.includes('phi-connection-lost.svg') || src.includes('loading.gif') || src.includes('logo-nav.png')) return;
    img.dataset.phiPhApplied = '1';
    img.src = '/phi-card-placeholder.svg';
  }, true);

  // ---------- In-App OTA Updater (Android) ----------
  const PHI_UPDATE_CHECK_KEY = 'phi_last_update_check';
  const phiUpdate = {
    manual: false,
    checking: false,
    downloading: false,
    installedVersion: '1.0.0',
    installedCode: 1,
    available: false,
    latestVersion: '',
    latestCode: 0,
    apkUrl: '',
    sha256: '',
    notes: '',
    progressPct: 0,
    doneBytes: 0,
    totalBytes: 0,
    status: 'idle',
    message: '',
  };

  function isPhiAndroidUpdaterAvailable() {
    return Boolean(window.PsiAndroid && typeof window.PsiAndroid.checkForAppUpdate === 'function');
  }

  function syncInstalledVersionFromBridge() {
    if (!window.PsiAndroid || typeof window.PsiAndroid.getAppVersion !== 'function') return;
    try {
      const info = JSON.parse(window.PsiAndroid.getAppVersion() || '{}');
      if (info.versionName) phiUpdate.installedVersion = String(info.versionName);
      if (info.versionCode) phiUpdate.installedCode = Number(info.versionCode) || 1;
    } catch (_) { }
  }

  function formatUpdateBytes(bytes) {
    const b = Number(bytes) || 0;
    if (b <= 0) return '0 B';
    if (b < 1024 * 1024) return `${(b / 1024).toFixed(0)} KB`;
    return `${(b / (1024 * 1024)).toFixed(1)} MB`;
  }

  function getUpdateStatusLine() {
    if (phiUpdate.status === 'checking') return 'Checking GitHub Releases...';
    if (phiUpdate.status === 'downloading') {
      const sizeTxt = phiUpdate.totalBytes > 0
        ? `${formatUpdateBytes(phiUpdate.doneBytes)} / ${formatUpdateBytes(phiUpdate.totalBytes)} (${phiUpdate.progressPct}%)`
        : `${formatUpdateBytes(phiUpdate.doneBytes)}`;
      return `Downloading v${phiUpdate.latestVersion || ''} — ${sizeTxt}`;
    }
    if (phiUpdate.status === 'verifying') return 'Verifying SHA-256 checksum...';
    if (phiUpdate.status === 'permission_required') {
      return phiUpdate.message || "Allow 'Install unknown apps' for Phi, then tap Install Update.";
    }
    if (phiUpdate.status === 'installing') return 'Opening Android installer...';
    if (phiUpdate.status === 'available') {
      return `Update available: v${phiUpdate.latestVersion} (installed v${phiUpdate.installedVersion})`;
    }
    if (phiUpdate.status === 'latest') {
      return phiUpdate.message || `You're on the latest version (v${phiUpdate.installedVersion})`;
    }
    if (phiUpdate.status === 'error') {
      return phiUpdate.message || 'Unable to check for updates.';
    }
    return `Installed version: v${phiUpdate.installedVersion}`;
  }

  function renderUpdateCardHtml() {
    syncInstalledVersionFromBridge();
    const supported = isPhiAndroidUpdaterAvailable();
    const badgeCls = phiUpdate.available ? 'warn' : (phiUpdate.status === 'latest' ? 'ok' : '');
    const badgeTxt = phiUpdate.available
      ? `v${phiUpdate.latestVersion} ready`
      : (phiUpdate.status === 'latest' ? 'Up to date' : `v${phiUpdate.installedVersion}`);
    const showBar = phiUpdate.status === 'downloading' || phiUpdate.status === 'verifying';
    const barPct = phiUpdate.status === 'verifying' ? 100 : Math.max(0, Math.min(100, phiUpdate.progressPct || 0));
    const showInstallBtn = supported && (phiUpdate.status === 'permission_required');
    const showUpdateBtn = supported && phiUpdate.available && !phiUpdate.downloading && !showInstallBtn;
    const checkLabel = phiUpdate.checking ? 'Checking...' : 'Check for Updates';
    return `
      <div class="phi-update-card" id="phiUpdateCard">
        <div class="phi-update-head">
          <div>
            <strong>App Updates</strong>
            <small id="phiUpdateStatusText">${esc(supported ? getUpdateStatusLine() : 'Automatic OTA updates run inside the Phi Android app.')}</small>
          </div>
          <span class="fg-badge ${badgeCls}" id="phiUpdateBadge">${esc(badgeTxt)}</span>
        </div>
        ${showBar ? `
          <div class="phi-update-progress-track" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${barPct}">
            <div class="phi-update-progress-fill" style="width:${barPct}%"></div>
          </div>
        ` : ''}
        ${supported ? `
          <div class="phi-update-actions">
            <button class="btn btn-sm" id="phiCheckUpdateBtn" type="button" ${phiUpdate.checking || phiUpdate.downloading ? 'disabled' : ''}>${esc(checkLabel)}</button>
            ${showUpdateBtn ? `<button class="btn btn-sm btn-primary" id="phiDownloadUpdateBtn" type="button">Update Now</button>` : ''}
            ${showInstallBtn ? `<button class="btn btn-sm btn-primary" id="phiInstallUpdateBtn" type="button">Install Update</button>` : ''}
          </div>
        ` : ''}
      </div>
    `;
  }

  function syncUpdateCardUi() {
    const existing = document.getElementById('phiUpdateCard');
    if (!existing) return;
    const wrap = document.createElement('div');
    wrap.innerHTML = renderUpdateCardHtml().trim();
    const next = wrap.firstElementChild;
    if (next) {
      existing.replaceWith(next);
      bindUpdateCardEvents();
    }
  }

  function triggerPhiUpdateCheck(manual) {
    if (!isPhiAndroidUpdaterAvailable() || phiUpdate.checking || phiUpdate.downloading) return;
    phiUpdate.manual = Boolean(manual);
    phiUpdate.checking = true;
    phiUpdate.status = 'checking';
    phiUpdate.message = '';
    syncUpdateCardUi();
    try {
      localStorage.setItem(PHI_UPDATE_CHECK_KEY, String(Date.now()));
    } catch (_) { }
    try {
      window.PsiAndroid.checkForAppUpdate();
    } catch (e) {
      phiUpdate.checking = false;
      phiUpdate.status = 'error';
      phiUpdate.message = e?.message || String(e);
      syncUpdateCardUi();
    }
  }

  function bindUpdateCardEvents() {
    document.getElementById('phiCheckUpdateBtn')?.addEventListener('click', () => triggerPhiUpdateCheck(true));
    document.getElementById('phiDownloadUpdateBtn')?.addEventListener('click', () => {
      if (!isPhiAndroidUpdaterAvailable() || !phiUpdate.apkUrl || phiUpdate.downloading) return;
      phiUpdate.downloading = true;
      phiUpdate.status = 'downloading';
      phiUpdate.progressPct = 0;
      phiUpdate.doneBytes = 0;
      phiUpdate.totalBytes = 0;
      phiUpdate.message = 'Connecting to GitHub Releases...';
      syncUpdateCardUi();
      try {
        window.PsiAndroid.downloadAndInstallUpdate(phiUpdate.apkUrl, phiUpdate.sha256 || '');
      } catch (e) {
        phiUpdate.downloading = false;
        phiUpdate.status = 'error';
        phiUpdate.message = e?.message || String(e);
        syncUpdateCardUi();
      }
    });
    document.getElementById('phiInstallUpdateBtn')?.addEventListener('click', () => {
      if (!window.PsiAndroid || typeof window.PsiAndroid.installDownloadedUpdate !== 'function') return;
      try {
        window.PsiAndroid.installDownloadedUpdate();
      } catch (e) {
        phiUpdate.status = 'error';
        phiUpdate.message = e?.message || String(e);
        syncUpdateCardUi();
      }
    });
  }

  window.__onPhiUpdateCheck = (payload) => {
    const p = payload || {};
    phiUpdate.checking = false;
    if (p.installedVersion) phiUpdate.installedVersion = String(p.installedVersion);
    if (p.installedCode) phiUpdate.installedCode = Number(p.installedCode) || phiUpdate.installedCode;
    if (p.ok) {
      if (p.updateAvailable) {
        phiUpdate.available = true;
        phiUpdate.latestVersion = String(p.latestVersion || '');
        phiUpdate.latestCode = Number(p.latestCode) || 0;
        phiUpdate.apkUrl = String(p.apkUrl || '');
        phiUpdate.sha256 = String(p.sha256 || '');
        phiUpdate.notes = String(p.notes || '');
        phiUpdate.status = 'available';
        phiUpdate.message = '';
        toast(`Phi v${phiUpdate.latestVersion} is available — open Settings to update`);
      } else {
        phiUpdate.available = false;
        phiUpdate.status = 'latest';
        phiUpdate.message = p.message || `You're on the latest version (v${phiUpdate.installedVersion})`;
        if (phiUpdate.manual) toast(phiUpdate.message);
      }
    } else {
      phiUpdate.available = false;
      phiUpdate.status = 'error';
      phiUpdate.message = p.error || 'Could not check for updates.';
      if (phiUpdate.manual) toast(phiUpdate.message);
    }
    phiUpdate.manual = false;
    syncUpdateCardUi();
  };

  window.__onPhiUpdateProgress = (pct, done, total, status, message) => {
    phiUpdate.progressPct = Number(pct) || 0;
    phiUpdate.doneBytes = Number(done) || 0;
    phiUpdate.totalBytes = Number(total) || 0;
    phiUpdate.status = String(status || 'downloading');
    phiUpdate.message = String(message || '');
    if (phiUpdate.status === 'error' || phiUpdate.status === 'permission_required' || phiUpdate.status === 'installing') {
      phiUpdate.downloading = false;
      if (phiUpdate.status === 'error' || phiUpdate.status === 'permission_required') {
        toast(phiUpdate.message || 'Update interrupted');
      }
    }
    syncUpdateCardUi();
  };

  // ---------- Adaptive Performance Mode (Auto-optimizes Android 12 or lower) ----------
  const PHI_PERF_MODE_KEY = 'phi_perf_mode';

  function detectAndroidSdkInt() {
    if (window.PsiAndroid && typeof window.PsiAndroid.getAndroidSdkInt === 'function') {
      try {
        const sdk = Number(window.PsiAndroid.getAndroidSdkInt());
        if (sdk > 0) return sdk;
      } catch (_) { }
    }
    return 0;
  }

  function isAndroid12OrLower() {
    const sdk = detectAndroidSdkInt();
    if (sdk > 0) return sdk <= 32;
    const ua = navigator.userAgent || '';
    const m = ua.match(/Android\s+(\d+)/i);
    if (m) return Number(m[1]) <= 12;
    return false;
  }

  function getStoredPerfMode() {
    try {
      const m = localStorage.getItem(PHI_PERF_MODE_KEY) || 'auto';
      return ['auto', 'lite', 'full'].includes(m) ? m : 'auto';
    } catch (_) {
      return 'auto';
    }
  }

  function getEffectivePerfMode(mode = getStoredPerfMode()) {
    if (mode === 'lite') return 'lite';
    if (mode === 'full') return 'full';
    return isAndroid12OrLower() ? 'lite' : 'full';
  }

  function getPerfModeHintText() {
    const mode = getStoredPerfMode();
    const sdk = detectAndroidSdkInt();
    if (mode === 'lite') return 'Optimized — disables heavy blurs for smoother scrolling.';
    if (mode === 'full') return 'Full visuals — frosted glass blur & backdrops enabled.';
    if (sdk > 0 && sdk <= 32) return `Auto (Android 12 or lower detected, API ${sdk}): Optimized for smoothness.`;
    if (sdk >= 33) return `Auto (Android 13+ detected, API ${sdk}): Full visuals enabled.`;
    return isAndroid12OrLower()
      ? 'Auto (Android 12 or lower detected): Optimized for smoothness.'
      : 'Auto: Full visuals enabled.';
  }

  function applyPerfMode(mode = getStoredPerfMode()) {
    const safeMode = ['auto', 'lite', 'full'].includes(mode) ? mode : 'auto';
    const eff = getEffectivePerfMode(safeMode);
    document.documentElement.setAttribute('data-perf-mode', eff);
    try {
      localStorage.setItem(PHI_PERF_MODE_KEY, safeMode);
    } catch (_) { }
    return eff;
  }

  (async function init() {
    applyPerfMode();
    applyTheme(state.themeName, state.themeMode, state.fluidAnim);
    try {
      const hash = window.location.hash || '';
      if (hash.includes('access_token=')) {
        const hp = new URLSearchParams(hash.replace(/^#/, ''));
        const alTok = hp.get('access_token');
        if (alTok) {
          history.replaceState(null, '', window.location.pathname + window.location.search);
          api('/api/trackers/connect', {
            method: 'POST', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ service: 'anilist', token: alTok }),
          }).then((st) => {
            state.trackers = st;
            toast(`Connected AniList: ${st.anilist?.username || 'OK'}`);
          }).catch(() => { });
        }
      }
      refreshSystemAndLibrary().catch(() => { });
      await renderHome();
      if (isPhiAndroidUpdaterAvailable()) {
        syncInstalledVersionFromBridge();
        const lastCheck = Number(localStorage.getItem(PHI_UPDATE_CHECK_KEY) || 0);
        if (!lastCheck || (Date.now() - lastCheck > 24 * 60 * 60 * 1000)) {
          setTimeout(() => triggerPhiUpdateCheck(false), 3500);
        }
      }
    } catch (err) {
      root.innerHTML = `<div class="empty-state"><h3>Startup Error</h3><p>${esc(err.message)}</p></div>`;
    }
  })();
})();
