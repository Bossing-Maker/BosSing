package com.example.midikaraokeplayer.desktop.server

/**
 * HTML/CSS/JS templates served by [DesktopKaraokeHttpServer] for the Mobile Remote (`/`)
 * and Web Stage Mirror (`/stage`).
 */
internal object DesktopKaraokeHtmlTemplates {
    fun buildRemoteHtml(): String {
        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover">
  <title>BOS-SING KARAOKE PC — Mobile Remote 2.0</title>
  <style>
    :root {
      --bg: #080B12;
      --card-bg: #0F1626;
      --card-bg-alt: #151E33;
      --card-border: #24334F;
      --accent-blue: #00BFFF;
      --accent-green: #00F5A0;
      --accent-gold: #FFD700;
      --accent-red: #FF5252;
      --text-main: #E8EDF5;
      --text-dim: #92A1B5;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }
    html, body { max-width: 100%; overflow-x: hidden; }
    body {
      background: var(--bg);
      color: var(--text-main);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      padding-bottom: calc(70px + env(safe-area-inset-bottom, 0px));
      min-height: 100vh;
      line-height: 1.3;
    }

    /* Compact Sticky Top Header (~80px) — Never Blocks Viewport */
    header {
      background: rgba(8, 11, 18, 0.96);
      backdrop-filter: blur(12px);
      -webkit-backdrop-filter: blur(12px);
      border-bottom: 1.5px solid var(--card-border);
      padding: 7px 10px 6px 10px;
      position: sticky;
      top: 0;
      z-index: 100;
    }
    .header-inner { max-width: 580px; margin: 0 auto; }
    .brand {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 6px;
      flex-wrap: nowrap;
      margin-bottom: 5px;
    }
    .logo {
      font-size: 0.9rem;
      font-weight: 900;
      color: var(--accent-blue);
      letter-spacing: 0.3px;
      white-space: nowrap;
      display: flex;
      align-items: center;
      gap: 5px;
      min-width: 0;
    }
    .logo span { color: var(--accent-gold); }
    .brand-pills {
      display: flex;
      align-items: center;
      gap: 5px;
      flex-shrink: 0;
    }
    .host-pill, .role-badge, .deck-toggle-pill {
      background: #131B2E;
      border: 1px solid #304263;
      border-radius: 999px;
      padding: 3px 7px;
      font-size: 0.68rem;
      font-weight: 800;
      color: #D7E0EC;
      display: inline-flex;
      align-items: center;
      gap: 4px;
      white-space: nowrap;
      cursor: pointer;
    }
    .host-pill.live { border-color: rgba(0,245,160,0.65); color: var(--accent-green); cursor: default; }
    .role-badge.admin {
      border-color: var(--accent-gold);
      color: var(--accent-gold);
      background: rgba(255, 215, 0, 0.14);
      box-shadow: 0 0 8px rgba(255, 215, 0, 0.22);
    }
    .deck-toggle-pill { border-color: rgba(0,191,255,0.65); color: var(--accent-blue); }
    .deck-toggle-pill.active { background: rgba(0,191,255,0.16); }
    .pulse-dot { width: 6px; height: 6px; background: var(--accent-green); border-radius: 50%; box-shadow: 0 0 6px var(--accent-green); flex-shrink: 0; }

    /* Ultra-Slim Sticky Now-Playing Strip */
    .mini-now-bar {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      background: #111829;
      border: 1px solid #243452;
      border-radius: 9px;
      padding: 5px 8px;
    }
    .mini-now-meta { flex: 1; min-width: 0; }
    .now-title {
      font-size: 0.84rem;
      font-weight: 800;
      color: #FFF;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .now-meta {
      font-size: 0.69rem;
      color: var(--text-dim);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      margin-top: 1px;
    }
    .mini-now-actions { display: flex; align-items: center; gap: 4px; flex-shrink: 0; }
    .btn-mini-ctrl {
      background: #18233A;
      border: 1px solid var(--accent-blue);
      color: var(--accent-blue);
      border-radius: 7px;
      padding: 5px 8px;
      font-size: 0.72rem;
      font-weight: 800;
      cursor: pointer;
      white-space: nowrap;
    }
    .btn-mini-ctrl:active { transform: scale(0.94); }
    .progress-bar-bg { width: 100%; height: 3px; background: #1A2438; border-radius: 2px; margin-top: 5px; overflow: hidden; }
    .progress-bar-fill { height: 100%; background: linear-gradient(90deg, var(--accent-blue), var(--accent-green)); width: 0%; transition: width 0.25s; }

    /* Scrollable Main Container */
    .container { max-width: 580px; margin: 8px auto; padding: 0 9px; }

    /* Compact Collapsible Remote Deck (Scrolls Naturally — Zero Viewport Overlap) */
    .deck-card {
      background: var(--card-bg);
      border: 1.5px solid var(--card-border);
      border-radius: 12px;
      padding: 8px;
      margin-bottom: 8px;
    }
    .deck-card.collapsed { display: none; }
    .deck-controls { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 5px; }
    .deck-controls + .deck-controls { margin-top: 5px; }
    .btn-deck {
      background: var(--card-bg-alt);
      border: 1px solid rgba(0,191,255,0.65);
      color: var(--accent-blue);
      border-radius: 7px;
      padding: 7px 3px;
      font-weight: 800;
      font-size: 0.71rem;
      text-align: center;
      cursor: pointer;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .btn-deck:active { background: var(--accent-blue); color: #080B12; }
    .btn-stop { border-color: rgba(255,82,82,0.75); color: var(--accent-red); }
    .btn-stop:active { background: var(--accent-red); color: #FFF; }
    .btn-locked { opacity: 0.62; border-style: dashed !important; }

    /* Compact Check-In Strip */
    .checkin-bar {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 6px;
      margin-bottom: 8px;
      background: linear-gradient(135deg, rgba(0,191,255,0.08), rgba(0,245,160,0.07));
      border: 1px solid #2A3F66;
      border-radius: 9px;
      padding: 5px 8px;
    }
    .checkin-pill {
      display: flex;
      align-items: center;
      gap: 6px;
      font-size: 0.78rem;
      font-weight: 800;
      color: var(--accent-gold);
      cursor: pointer;
      flex: 1;
      min-width: 0;
    }
    #singerDisplayName { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .checkin-actions { display: flex; align-items: center; gap: 5px; flex-shrink: 0; }
    .btn-mini-pill {
      background: #162035;
      border: 1px solid var(--accent-blue);
      color: var(--accent-blue);
      border-radius: 7px;
      padding: 4px 8px;
      font-size: 0.7rem;
      font-weight: 800;
      cursor: pointer;
      white-space: nowrap;
    }
    .btn-mini-pill.gold { border-color: var(--accent-gold); color: var(--accent-gold); }

    /* Dare & Battle Banners */
    .dare-banner {
      display: none;
      margin-bottom: 8px;
      background: linear-gradient(90deg, rgba(255,82,82,0.18), rgba(255,145,0,0.14));
      border: 1.5px solid #FF5252;
      border-radius: 9px;
      padding: 6px 9px;
      font-size: 0.74rem;
      color: #FFE5E5;
    }
    .battle-hype-deck {
      display: none;
      margin-bottom: 8px;
      background: linear-gradient(135deg, rgba(0,245,255,0.10), rgba(255,23,68,0.10));
      border: 1.5px solid #FF9100;
      border-radius: 10px;
      padding: 8px 9px;
    }
    .battle-score-row { display: flex; justify-content: space-between; align-items: center; gap: 6px; font-size: 0.75rem; font-weight: 800; margin-bottom: 6px; }
    .battle-vote-btns { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; }
    .btn-vote-p1 { background: rgba(0,245,255,0.15); border: 1.5px solid #00F5FF; color: #E0FCFF; border-radius: 7px; padding: 7px 6px; font-weight: 900; font-size: 0.75rem; cursor: pointer; }
    .btn-vote-p2 { background: rgba(255,23,68,0.15); border: 1.5px solid #FF5252; color: #FFE5EA; border-radius: 7px; padding: 7px 6px; font-weight: 900; font-size: 0.75rem; cursor: pointer; }
    .btn-vote-p1.voted { background: #00F5FF; color: #080B12; }
    .btn-vote-p2.voted { background: #FF5252; color: #FFF; }

    /* Tabs */
    .tab-content { display: none; }
    .tab-content.active { display: block; }

    /* Songbook & Search */
    .battle-assign-bar {
      background: var(--card-bg);
      border: 1px solid #2A3B5E;
      border-radius: 9px;
      padding: 6px 9px;
      margin-bottom: 7px;
    }
    .battle-assign-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; margin-top: 6px; }
    .battle-input {
      background: #090D18;
      border: 1px solid #35496E;
      border-radius: 7px;
      padding: 6px 9px;
      color: #FFF;
      font-size: 0.78rem;
      outline: none;
      width: 100%;
    }
    .search-row { display: flex; gap: 6px; align-items: center; margin-bottom: 6px; }
    .search-box {
      width: 100%;
      background: var(--card-bg);
      border: 1.5px solid var(--accent-blue);
      border-radius: 9px;
      padding: 8px 11px;
      color: #FFF;
      font-size: 14px;
      outline: none;
      min-width: 0;
    }
    .btn-songbook-link {
      background: rgba(255,215,0,0.14);
      border: 1px solid rgba(255,215,0,0.6);
      color: var(--accent-gold);
      border-radius: 9px;
      padding: 8px 10px;
      font-size: 0.72rem;
      font-weight: 800;
      text-decoration: none;
      white-space: nowrap;
      flex-shrink: 0;
    }
    .cat-chips-row, .alpha-strip {
      display: flex;
      gap: 5px;
      overflow-x: auto;
      padding-bottom: 5px;
      margin-bottom: 4px;
      scrollbar-width: none;
    }
    .cat-chips-row::-webkit-scrollbar, .alpha-strip::-webkit-scrollbar { display: none; }
    .cat-chip {
      background: #141B2D;
      border: 1px solid #2A3B5E;
      color: #CBD5E1;
      border-radius: 999px;
      padding: 4px 10px;
      font-size: 0.7rem;
      font-weight: 800;
      white-space: nowrap;
      cursor: pointer;
      flex-shrink: 0;
    }
    .cat-chip.active { background: var(--accent-blue); color: #080B12; border-color: var(--accent-blue); }
    .alpha-chip {
      background: #0E1528;
      border: 1px solid #25334F;
      color: #9AA8BC;
      border-radius: 6px;
      padding: 3px 7px;
      font-size: 0.69rem;
      font-weight: 800;
      white-space: nowrap;
      cursor: pointer;
      flex-shrink: 0;
    }
    .alpha-chip.active { background: var(--accent-gold); color: #080B12; border-color: var(--accent-gold); }

    /* Readable Two-Row Song Cards — Zero Title Truncation Overlap */
    .song-card {
      background: var(--card-bg);
      border: 1px solid var(--card-border);
      border-radius: 10px;
      padding: 8px 10px;
      margin-bottom: 6px;
      display: flex;
      flex-direction: column;
      gap: 6px;
    }
    .song-card-top {
      display: flex;
      align-items: flex-start;
      justify-content: space-between;
      gap: 6px;
    }
    .song-info { flex: 1; min-width: 0; }
    .song-num-pill {
      display: inline-block;
      background: #17233D;
      color: var(--accent-green);
      font-family: "Courier New", monospace;
      font-size: 0.72rem;
      font-weight: 800;
      padding: 1px 5px;
      border-radius: 4px;
      margin-right: 5px;
      vertical-align: middle;
    }
    .song-name {
      font-size: 0.87rem;
      font-weight: 700;
      color: #FFF;
      word-break: break-word;
    }
    .song-card-bottom {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
    }
    .song-artist {
      font-size: 0.73rem;
      color: var(--text-dim);
      flex: 1;
      min-width: 0;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .song-actions { display: flex; align-items: center; gap: 5px; flex-shrink: 0; }
    .btn-fav {
      background: transparent;
      border: none;
      font-size: 1.05rem;
      cursor: pointer;
      padding: 1px 3px;
      line-height: 1;
      color: #607D8B;
      flex-shrink: 0;
    }
    .btn-fav.active { color: #E91E63; }
    .btn-act {
      border: none;
      border-radius: 6px;
      padding: 5px 9px;
      font-size: 0.72rem;
      font-weight: 800;
      cursor: pointer;
      white-space: nowrap;
    }
    .btn-act-rsv { background: var(--accent-green); color: #080B12; }
    .btn-act-play { background: var(--accent-blue); color: #080B12; }
    .btn-act:active { transform: scale(0.95); }

    /* Live Queue Tab */
    .queue-item {
      background: var(--card-bg);
      border: 1px solid var(--card-border);
      border-radius: 10px;
      padding: 8px 10px;
      margin-bottom: 6px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 6px;
    }
    .queue-rank { font-size: 1rem; font-weight: 900; color: var(--accent-gold); width: 26px; flex-shrink: 0; text-align: center; }
    .queue-meta { flex: 1; min-width: 0; }
    .queue-singer { font-size: 0.7rem; color: var(--accent-green); font-weight: 700; margin-top: 2px; }
    .queue-btns { display: flex; align-items: center; gap: 4px; flex-shrink: 0; }
    .btn-queue-ctrl {
      background: #161D2E;
      border: 1px solid var(--card-border);
      color: #FFF;
      border-radius: 6px;
      width: 28px;
      height: 28px;
      font-weight: 800;
      cursor: pointer;
    }
    .btn-del { color: var(--accent-red); border-color: rgba(255,82,82,0.45); }

    /* Party & Compact DJ Soundboard Tab */
    .party-card {
      background: var(--card-bg);
      border: 1px solid var(--card-border);
      border-radius: 12px;
      padding: 10px;
      margin-bottom: 8px;
    }
    .party-title {
      font-size: 0.8rem;
      font-weight: 900;
      color: var(--accent-blue);
      margin-bottom: 7px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 6px;
    }
    .react-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 6px; }
    .btn-react {
      background: #151E32;
      border: 1px solid #2A3B5E;
      border-radius: 9px;
      padding: 7px 3px;
      color: #FFF;
      font-size: 0.69rem;
      font-weight: 800;
      cursor: pointer;
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 2px;
    }
    .btn-react span { font-size: 1.2rem; }
    .btn-react:active { transform: scale(0.93); border-color: var(--accent-gold); }

    /* Compact 2x4 Horizontal Pill DJ Soundboard */
    .dj-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 7px; }
    .dj-pad {
      border-radius: 10px;
      padding: 11px 8px;
      text-align: center;
      cursor: pointer;
      border: 1.5px solid;
      font-weight: 900;
      font-size: 0.82rem;
      letter-spacing: 0.3px;
      display: flex;
      flex-direction: row;
      align-items: center;
      justify-content: center;
      gap: 7px;
      box-shadow: 0 3px 10px rgba(0,0,0,0.35);
      user-select: none;
      white-space: nowrap;
      overflow: hidden;
    }
    .dj-pad:active { transform: scale(0.96); filter: brightness(1.25); }
    .dj-pad span { font-size: 1.2rem; line-height: 1; }
    .pad-airhorn { background: #26110D; border-color: #FF5722; color: #FF8A65; }
    .pad-laugh { background: #221D0D; border-color: #FFC107; color: #FFE082; }
    .pad-buzzer { background: #260C14; border-color: #E91E63; color: #F48FB1; }
    .pad-fahhh { background: #1C0F2B; border-color: #AB47BC; color: #E1BEE7; }
    .pad-buseng { background: #0A2229; border-color: #00BCD4; color: #80DEEA; }
    .pad-2beses { background: #0E1B2E; border-color: #2196F3; color: #90CAF9; }
    .pad-kupal { background: #26140A; border-color: #FF9100; color: #FFD180; }
    .pad-iyot { background: #290B1A; border-color: #FF1744; color: #FF80AB; }

    .star-row { display: flex; justify-content: center; gap: 7px; margin: 6px 0; }
    .btn-star { background: #161F33; border: 1.5px solid #2C3D5E; color: #64748B; border-radius: 9px; width: 42px; height: 38px; font-size: 1.3rem; cursor: pointer; }
    .btn-star.active-star { background: rgba(255,215,0,0.16); border-color: var(--accent-gold); color: var(--accent-gold); box-shadow: 0 0 10px rgba(255,215,0,0.32); }
    .greet-presets { display: flex; flex-wrap: wrap; gap: 5px; margin-bottom: 7px; }
    .btn-preset { background: #151E32; border: 1px solid #2C4166; color: #E2E8F0; border-radius: 999px; padding: 4px 9px; font-size: 0.7rem; font-weight: 700; cursor: pointer; }

    /* Teleprompter Tab — Pixel-Aligned Gold Sweep */
    .tele-card {
      background: #000;
      border: 2px solid var(--accent-blue);
      border-radius: 14px;
      padding: 20px 12px;
      text-align: center;
      min-height: 240px;
      display: flex;
      flex-direction: column;
      justify-content: center;
      position: relative;
      overflow: hidden;
    }
    .tele-line-wrap { width: 100%; overflow: hidden; margin-bottom: 12px; text-align: center; }
    .tele-line-1 {
      font-size: 1.45rem;
      font-weight: 900;
      color: var(--accent-blue);
      position: relative;
      display: inline-block;
      line-height: 1.25;
      white-space: nowrap;
      max-width: 100%;
    }
    .tele-swept {
      position: absolute;
      top: 0;
      left: 0;
      color: var(--accent-gold);
      white-space: nowrap;
      overflow: hidden;
      width: 0%;
      text-shadow: 0 0 14px rgba(255,215,0,0.75);
      pointer-events: none;
    }
    .tele-line-2 { font-size: 1.08rem; font-weight: 700; color: var(--text-dim); word-break: break-word; }
    .tele-countdown { display: flex; justify-content: center; gap: 10px; margin-bottom: 14px; }
    .tele-ball { width: 38px; height: 38px; border-radius: 50%; background: #162035; color: #FFF; font-size: 1.15rem; font-weight: 900; display: flex; align-items: center; justify-content: center; border: 2px solid #23304A; }
    .tele-ball.active { background: var(--accent-gold); color: #080B12; border-color: #FFF; transform: scale(1.12); box-shadow: 0 0 16px var(--accent-gold); }

    /* Numpad Tab */
    .numpad-display { background: #000; border: 1.5px solid var(--accent-green); border-radius: 11px; padding: 10px; text-align: center; margin-bottom: 8px; }
    .numpad-digits { font-family: "Courier New", monospace; font-size: 2rem; font-weight: 900; color: var(--accent-green); letter-spacing: 4px; }
    .numpad-preview { font-size: 0.78rem; color: var(--accent-gold); min-height: 18px; margin-top: 3px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .numpad-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 7px; }
    .btn-key { background: #141A29; border: 1.5px solid var(--card-border); color: #FFF; border-radius: 9px; padding: 12px 0; font-size: 1.25rem; font-weight: 800; cursor: pointer; text-align: center; }
    .btn-key:active { background: var(--accent-blue); color: #080B12; }
    .btn-key-del { background: #26161C; border-color: rgba(255,82,82,0.5); color: #FF8A80; font-size: 0.9rem; }
    .btn-key-play { background: #0B2533; border-color: var(--accent-blue); color: var(--accent-blue); font-size: 0.9rem; }
    .btn-key-rsv { background: #0A2B1D; border-color: var(--accent-green); color: var(--accent-green); font-size: 0.9rem; }

    /* Bottom Navigation Bar */
    nav {
      position: fixed;
      bottom: 0;
      left: 0;
      width: 100%;
      background: rgba(8, 11, 18, 0.98);
      backdrop-filter: blur(14px);
      -webkit-backdrop-filter: blur(14px);
      border-top: 1.5px solid var(--card-border);
      display: flex;
      justify-content: space-around;
      padding: 4px 2px calc(6px + env(safe-area-inset-bottom, 0px)) 2px;
      z-index: 100;
    }
    .nav-btn {
      background: transparent;
      border: none;
      color: var(--text-dim);
      display: flex;
      flex-direction: column;
      align-items: center;
      font-size: 0.65rem;
      font-weight: 700;
      gap: 2px;
      cursor: pointer;
      flex: 1;
      padding: 4px 0;
      position: relative;
      min-width: 0;
    }
    .nav-btn span { font-size: 1.15rem; line-height: 1.1; }
    .nav-btn.active { color: var(--accent-blue); }
    .badge-count {
      position: absolute;
      top: 1px;
      left: 55%;
      background: var(--accent-gold);
      color: #080B12;
      font-size: 0.6rem;
      font-weight: 900;
      border-radius: 999px;
      padding: 1px 4px;
      border: 1.5px solid var(--bg);
      line-height: 1.1;
    }

    /* Modals & Roulette */
    .modal-overlay { display: none; position: fixed; inset: 0; background: rgba(8, 11, 18, 0.88); backdrop-filter: blur(6px); -webkit-backdrop-filter: blur(6px); z-index: 250; padding: 12px; align-items: center; justify-content: center; }
    .modal-overlay.open { display: flex; }
    .modal-card { background: var(--card-bg); border: 1.5px solid var(--accent-gold); border-radius: 14px; width: 100%; max-width: 370px; overflow: hidden; box-shadow: 0 12px 32px rgba(0,0,0,0.8); }
    .modal-card.compact-singer-modal { max-width: 310px; border-radius: 12px; }
    .modal-header { background: linear-gradient(90deg, #1F1808, #131A2C); border-bottom: 1px solid var(--accent-gold); padding: 10px 14px; display: flex; align-items: center; justify-content: space-between; }
    .modal-card.compact-singer-modal .modal-header { padding: 8px 12px; }
    .modal-header h2 { font-size: 0.96rem; color: var(--accent-gold); }
    .modal-card.compact-singer-modal .modal-header h2 { font-size: 0.88rem; }
    .btn-close { background: transparent; border: none; color: #FFF; font-size: 1.1rem; cursor: pointer; padding: 2px 6px; }
    .modal-body { padding: 14px; }
    .modal-card.compact-singer-modal .modal-body { padding: 10px 12px; }
    .btn-admin-unlock { width: 100%; background: linear-gradient(135deg, #FFD700, #FF9100); color: #080B12; border: none; border-radius: 9px; padding: 10px; font-weight: 900; font-size: 0.85rem; cursor: pointer; }
    .btn-admin-logout { width: 100%; background: #26161C; color: #FF8A80; border: 1px solid rgba(255,82,82,0.5); border-radius: 9px; padding: 9px; font-weight: 800; font-size: 0.82rem; cursor: pointer; }
    .roulette-modes { display: grid; grid-template-columns: repeat(3, 1fr); gap: 5px; margin-bottom: 8px; }
    .btn-rmode { background: #141B2D; border: 1.2px solid #2B3B5E; color: #CBD5E1; border-radius: 8px; padding: 6px 4px; font-size: 0.7rem; font-weight: 800; cursor: pointer; }
    .btn-rmode.active { border-color: #E040FB; color: #FFF; background: rgba(224,64,251,0.22); }
    .roulette-result-box { display: none; margin-top: 8px; background: #090E1C; border: 1.5px solid #00E5FF; border-radius: 10px; padding: 9px; text-align: left; }
    .avatar-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 5px; margin-bottom: 8px; }
    .avatar-opt { background: #161F33; border: 1.5px solid #2B3B5E; border-radius: 8px; padding: 5px 4px; font-size: 1.1rem; cursor: pointer; text-align: center; }
    .avatar-opt.selected { border-color: var(--accent-gold); background: rgba(255,215,0,0.16); }
    .roster-row { display: flex; align-items: center; justify-content: space-between; padding: 6px 8px; background: #141B2D; border: 1px solid #25334F; border-radius: 8px; margin-bottom: 5px; font-size: 0.82rem; }

    /* Toast Notification */
    .toast {
      position: fixed;
      bottom: calc(68px + env(safe-area-inset-bottom, 0px));
      left: 50%;
      transform: translateX(-50%);
      background: var(--accent-green);
      color: #080B12;
      padding: 7px 16px;
      border-radius: 999px;
      font-weight: 800;
      font-size: 0.8rem;
      opacity: 0;
      transition: opacity 0.25s;
      pointer-events: none;
      z-index: 200;
      box-shadow: 0 4px 16px rgba(0,245,160,0.45);
      max-width: 90vw;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .toast.show { opacity: 1; }
  </style>
</head>
<body>
  <header>
    <div class="header-inner">
      <div class="brand">
        <div class="logo">🎤 BOS-SING KARAOKE <span>PC</span></div>
        <div class="brand-pills">
          <div id="roleBadge" class="role-badge guest" onclick="openAdminModal()" title="Tap to unlock Host Admin">
            <span id="roleIcon">👤</span><span id="roleText">GUEST</span>
          </div>
          <div class="host-pill" id="coinStatusPill" onclick="sendCtrl('insert_coin')" style="border-color:var(--accent-gold); color:var(--accent-gold);">🪙 Freeplay</div>
          <div class="host-pill live"><div class="pulse-dot"></div> LIVE</div>
          <button type="button" class="deck-toggle-pill active" id="btnToggleDeck" onclick="toggleRemoteDeck()">🎛️ Deck ▾</button>
        </div>
      </div>
      <div class="mini-now-bar">
        <div class="mini-now-meta">
          <div class="now-title" id="nowPlayingTitle">SELECT A SONG</div>
          <div class="now-meta" id="nowPlayingArtist">Host: Standby</div>
        </div>
        <div class="mini-now-actions">
          <button type="button" class="btn-mini-ctrl" onclick="sendCtrl('play_pause')" title="Play / Pause">⏯</button>
          <button type="button" class="btn-mini-ctrl" id="btnMiniSkip" onclick="sendCtrl('next')" title="Skip Song">🔒 ⏭</button>
        </div>
      </div>
      <div class="progress-bar-bg"><div class="progress-bar-fill" id="nowProgress"></div></div>
    </div>
  </header>

  <div class="container">
    <!-- SCROLLABLE COMPACT REMOTE DECK (Toggleable via Header 🎛️ Deck) -->
    <div class="deck-card" id="remoteDeckCard">
      <div class="deck-controls">
        <button class="btn-deck" onclick="sendCtrl('prev')">⏮ PREV</button>
        <button class="btn-deck" onclick="sendCtrl('play_pause')">⏯ PLAY</button>
        <button class="btn-deck btn-stop" id="btnStopRemote" onclick="sendCtrl('stop')">🔒 STOP</button>
        <button class="btn-deck" id="btnSkipRemote" onclick="sendCtrl('next')">🔒 SKIP</button>
      </div>
      <div class="deck-controls">
        <button class="btn-deck" onclick="sendCtrl('key_down')">♭ KEY -</button>
        <button class="btn-deck" onclick="sendCtrl('key_up')">♯ KEY +</button>
        <button class="btn-deck" onclick="sendCtrl('tempo_down')">🐢 TEM -</button>
        <button class="btn-deck" onclick="sendCtrl('tempo_up')">🐇 TEM +</button>
      </div>
      <div class="deck-controls" id="deckAudioRow">
        <button class="btn-deck" id="btnMelodyRemote" onclick="sendCtrl('cycle_melody')" style="grid-column: span 4;">🎵 Guide: AUTO</button>
        <button class="btn-deck" id="btnMuteRemote" onclick="sendCtrl('toggle_mute')" style="display:none;">🔊 MUTE</button>
        <button class="btn-deck" id="btnVolDownRemote" onclick="sendCtrl('vol_down')" style="display:none;">🔉 VOL -</button>
        <button class="btn-deck" id="btnVolUpRemote" onclick="sendCtrl('vol_up')" style="display:none;">🔊 VOL +</button>
      </div>
      <div class="deck-controls">
        <button class="btn-deck" onclick="sendCtrl('cycle_bgv')">🎬 BGV</button>
        <button class="btn-deck" onclick="triggerFx('horn')">🎺 HORN</button>
        <button class="btn-deck" onclick="openRouletteModal()" style="border-color:#E040FB; color:#F3B3FF;">🎡 WHEEL</button>
        <button class="btn-deck" id="btnCoinRemote" onclick="sendCtrl('insert_coin')" style="border-color:var(--accent-gold); color:var(--accent-gold);">🪙 +Coin</button>
      </div>
      <div class="deck-controls" id="deckAdminSynthRow" style="display:none;">
        <button class="btn-deck" id="btnSynthEngineRemote" onclick="sendCtrl('toggle_synth_engine')" style="grid-column: span 4; border-color:var(--accent-gold); color:var(--accent-gold);">🎛️ Synth: RUSTYSYNTH</button>
      </div>
    </div>

    <div class="dare-banner" id="activeDareBanner"></div>
    <div class="battle-hype-deck" id="battleHypeDeck">
      <div class="battle-score-row">
        <span style="color:#00F5FF;" id="battleP1Status">P1: 0 pts</span>
        <span style="color:#FFD700; font-size:0.7rem;">DUET BATTLE VOTES</span>
        <span style="color:#FF5252;" id="battleP2Status">P2: 0 pts</span>
      </div>
      <div class="battle-vote-btns">
        <button class="btn-vote-p1" id="btnVoteP1" onclick="voteBattle(1)">VOTE P1 (0)</button>
        <button class="btn-vote-p2" id="btnVoteP2" onclick="voteBattle(2)">VOTE P2 (0)</button>
      </div>
    </div>

    <!-- COMPACT GUEST CHECK-IN STRIP -->
    <div class="checkin-bar">
      <div class="checkin-pill" onclick="openCheckInModal()">
        <span id="singerAvatarDisplay">🎤</span>
        <span id="singerDisplayName">Guest (Tap to Check In)</span>
      </div>
      <div class="checkin-actions">
        <button class="btn-mini-pill gold" onclick="openCheckInModal()">Check In</button>
        <button class="btn-mini-pill" onclick="openRosterModal()">👥 <span id="rosterCountLabel">0</span></button>
      </div>
    </div>

    <!-- TAB 1: SONGBOOK -->
    <div class="tab-content active" id="tab-songs">
      <div class="battle-assign-bar">
        <div style="display:flex; align-items:center; justify-content:space-between; gap:6px;">
          <span style="font-size:0.73rem; font-weight:800; color:#FF9100;">⚔️ Duet Battle (P1 vs P2)</span>
          <label style="font-size:0.72rem; font-weight:800; color:#00F5A0; display:flex; align-items:center; gap:5px; cursor:pointer;">
            <input type="checkbox" id="battleReserveToggle" onchange="onBattleToggleChanged()"> Enable P1 vs P2
          </label>
        </div>
        <div class="battle-assign-grid" id="battleAssignInputs" style="display:none;">
          <input type="text" class="battle-input" id="battleP1Input" placeholder="Player 1 (Cyan)" value="Player 1">
          <input type="text" class="battle-input" id="battleP2Input" placeholder="Player 2 (Red)" value="Player 2">
        </div>
      </div>
      <div class="search-row">
        <input type="text" class="search-box" id="searchBox" placeholder="Search 47,000+ songs, artists, or #..." oninput="resetAndSearch()">
        <a href="/songbook" target="_blank" class="btn-songbook-link">📖 Book</a>
      </div>
      <div class="cat-chips-row" id="catChipsRow">
        <button class="cat-chip active" onclick="selectCategoryFilter('ALL', '', this)">ALL</button>
        <button class="cat-chip" onclick="selectCategoryFilter('FAVORITES', '', this)">❤️ FAVS</button>
        <button class="cat-chip" onclick="selectCategoryFilter('RECENT', '', this)">🕘 RECENT</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'popular', this)">POPULAR</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'opm', this)">OPM</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'rock90s', this)">ROCK</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'duet', this)">DUETS</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'hugot', this)">BALLADS</button>
      </div>
      <div class="alpha-strip" id="alphaStrip">
        <button class="alpha-chip active" onclick="selectAlphaFilter('ALL', this)">ALL</button>
        ${(('A'..'Z').map { ch -> """<button class="alpha-chip" onclick="selectAlphaFilter('$ch', this)">$ch</button>""" } + """<button class="alpha-chip" onclick="selectAlphaFilter('#', this)">#</button>""").joinToString("")}
      </div>
      <div id="songsList"></div>
      <div id="songsLoadMoreWrap" style="display:none; text-align:center; padding:8px 0 12px 0;">
        <button class="btn-mini-pill" onclick="loadMoreSongs()">Load More Songs</button>
      </div>
    </div>

    <!-- TAB 2: LIVE QUEUE -->
    <div class="tab-content" id="tab-queue">
      <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:8px;">
        <span style="font-size:0.86rem; font-weight:800; color:var(--accent-gold);">📋 RESERVATION PLAYLIST</span>
        <div id="adminQueueActions" style="display:none;">
          <button class="btn-act" style="background:#26161C; color:#FF8A80;" onclick="clearAllQueue()">Clear All</button>
        </div>
      </div>
      <div id="queueList"></div>
    </div>

    <!-- TAB 3: PARTY CROWD (Reactions + DJ Soundboard + Rating + TV Greeting + Roulette) -->
    <div class="tab-content" id="tab-party">
      <div class="party-card">
        <div class="party-title">
          <span>🔥 LIVE STAGE REACTIONS</span>
          <span id="partyComboBadge" style="color:var(--accent-gold); font-size:0.72rem;">Ready</span>
        </div>
        <div class="react-grid">
          <button class="btn-react" onclick="sendReaction('🔥','Fire')"><span>🔥</span>Fire</button>
          <button class="btn-react" onclick="sendReaction('👏','Clap')"><span>👏</span>Clap</button>
          <button class="btn-react" onclick="sendReaction('❤️','Heart')"><span>❤️</span>Heart</button>
          <button class="btn-react" onclick="sendReaction('⭐','Star')"><span>⭐</span>Star</button>
          <button class="btn-react" onclick="sendReaction('😂','Laugh')"><span>😂</span>Laugh</button>
          <button class="btn-react" onclick="sendReaction('🎺','Horn')"><span>🎺</span>AirHorn</button>
          <button class="btn-react" onclick="sendReaction('🎉','Party')"><span>🎉</span>Party</button>
          <button class="btn-react" onclick="sendReaction('👑','Boss')"><span>👑</span>Boss</button>
        </div>
      </div>

      <div class="party-card" id="tab-drops">
        <div class="party-title">
          <span>🎛️ PARTY DJ SOUNDBOARD</span>
          <span style="color:var(--text-dim); font-size:0.68rem;">Tap to drop FX</span>
        </div>
        <div class="dj-grid">
          <div class="dj-pad pad-airhorn" onclick="triggerFx('horn')"><span>🎺</span>AIRHORN</div>
          <div class="dj-pad pad-laugh" onclick="triggerFx('laugh')"><span>😂</span>LAUGH</div>
          <div class="dj-pad pad-buzzer" onclick="triggerFx('buzzer')"><span>🚨</span>BUZZER</div>
          <div class="dj-pad pad-fahhh" onclick="triggerFx('fahhh')"><span>💥</span>FAHHH</div>
          <div class="dj-pad pad-buseng" onclick="triggerFx('buseng')"><span>🌟</span>BUSENG</div>
          <div class="dj-pad pad-2beses" onclick="triggerFx('2beses')"><span>⚡</span>2 BESES</div>
          <div class="dj-pad pad-kupal" onclick="triggerFx('kupal')"><span>😈</span>KUPAL</div>
          <div class="dj-pad pad-iyot" onclick="triggerFx('iyot')"><span>🔥</span>IYOT</div>
        </div>
      </div>

      <div class="party-card">
        <div class="party-title">
          <span>⭐ CROWD JUDGE RATING</span>
          <span id="crowdRatingLiveText" style="color:var(--accent-green); font-size:0.72rem;">No votes yet</span>
        </div>
        <div class="star-row">
          <button class="btn-star" onclick="submitJudgeRating(1)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(2)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(3)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(4)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(5)">★</button>
        </div>
        <div id="judgeFeedback" style="text-align:center; font-size:0.72rem; color:var(--text-dim);">Tap 1-5 stars to rate the current singer!</div>
      </div>

      <div class="party-card">
        <div class="party-title"><span>💌 TV GREETING MARQUEE</span></div>
        <div class="greet-presets">
          <button class="btn-preset" onclick="sendGreetingMsg('Happy Birthday! 🎉')">🎂 Birthday</button>
          <button class="btn-preset" onclick="sendGreetingMsg('Cheers! Tagay na! 🍻')">🍻 Cheers!</button>
          <button class="btn-preset" onclick="sendGreetingMsg('Encore! One More Song! 🎤')">🎤 Encore!</button>
          <button class="btn-preset" onclick="sendGreetingMsg('Birit Pa More! 🔥')">🔥 Birit Pa!</button>
        </div>
        <div style="display:flex; gap:6px;">
          <input type="text" class="search-box" id="greetingInput" placeholder="Send a shoutout to the TV stage..." style="flex:1; padding:7px 10px; font-size:13px;" onkeydown="if(event.key==='Enter') sendGreetingFromInput()">
          <button class="btn-act btn-act-rsv" style="padding:0 12px;" onclick="sendGreetingFromInput()">SEND</button>
        </div>
      </div>

      <div class="party-card" style="border-color:#E040FB;">
        <div class="party-title" style="color:#F3B3FF;">
          <span>🎡 SONG ROULETTE / MYSTERY WHEEL</span>
          <span id="partyRouletteBadge" style="color:var(--accent-gold); font-size:0.72rem;">ALL-IN</span>
        </div>
        <div style="font-size:0.73rem; color:var(--text-dim); margin-bottom:7px;">Spin the Neon Wheel on TV Stage for a Mystery Song, Singer, 1v1 Dare, or Duet Battle!</div>
        <div style="display:grid; grid-template-columns:1fr 1fr; gap:6px;">
          <button class="btn-act" style="background:linear-gradient(135deg,#E040FB,#00BFFF); color:#080B12; padding:8px;" onclick="openRouletteModal()">🎡 OPEN WHEEL</button>
          <button class="btn-act" style="background:#162035; border:1px solid #E040FB; color:#F3B3FF; padding:8px;" onclick="quickStageRouletteAction('roulette_spin')">⚡ QUICK SPIN</button>
        </div>
      </div>
    </div>

    <!-- TAB 4: TELEPROMPTER -->
    <div class="tab-content" id="tab-lyrics">
      <div class="tele-card">
        <div class="tele-countdown" id="teleCountdown" style="display:none;">
          <div class="tele-ball" id="tcd4">4</div>
          <div class="tele-ball" id="tcd3">3</div>
          <div class="tele-ball" id="tcd2">2</div>
          <div class="tele-ball" id="tcd1">1</div>
        </div>
        <div class="tele-line-wrap" id="teleLineWrap">
          <div class="tele-line-1" id="teleLine1">
            <span id="teleBase">♪ SELECT A SONG ♪</span>
            <span class="tele-swept" id="teleSwept">♪ SELECT A SONG ♪</span>
          </div>
        </div>
        <div class="tele-line-2" id="teleLine2"></div>
      </div>
    </div>

    <!-- TAB 5: NUMPAD -->
    <div class="tab-content" id="tab-numpad">
      <div class="numpad-display">
        <div class="numpad-digits" id="numpadDigits">000000</div>
        <div class="numpad-preview" id="numpadPreview">Enter 6-digit song number</div>
      </div>
      <div class="numpad-grid">
        <button class="btn-key" onclick="pressNum('1')">1</button>
        <button class="btn-key" onclick="pressNum('2')">2</button>
        <button class="btn-key" onclick="pressNum('3')">3</button>
        <button class="btn-key" onclick="pressNum('4')">4</button>
        <button class="btn-key" onclick="pressNum('5')">5</button>
        <button class="btn-key" onclick="pressNum('6')">6</button>
        <button class="btn-key" onclick="pressNum('7')">7</button>
        <button class="btn-key" onclick="pressNum('8')">8</button>
        <button class="btn-key" onclick="pressNum('9')">9</button>
        <button class="btn-key btn-key-del" onclick="delNum()">DEL</button>
        <button class="btn-key" onclick="pressNum('0')">0</button>
        <button class="btn-key btn-key-del" onclick="clearNum()">CLR</button>
        <button class="btn-key btn-key-play" style="grid-column: span 1;" onclick="commitNum('play')">▶ PLAY</button>
        <button class="btn-key btn-key-rsv" style="grid-column: span 2;" onclick="commitNum('rsv')">＋ RESERVE</button>
      </div>
    </div>

    <!-- TAB 6: FAVORITES -->
    <div class="tab-content" id="tab-favs">
      <div style="font-size:0.86rem; font-weight:800; color:var(--accent-green); margin-bottom:8px;">❤️ MY FAVORITE SONGS</div>
      <div id="favsList"></div>
    </div>
  </div>

  <nav>
    <button class="nav-btn active" id="btn-tab-songs" onclick="switchTab('songs')"><span>🎵</span>Songbook</button>
    <button class="nav-btn" id="btn-tab-queue" onclick="switchTab('queue')"><span>📋</span>Queue<div class="badge-count" id="queueBadge" style="display:none;">0</div></button>
    <button class="nav-btn" id="btn-tab-party" onclick="switchTab('party')"><span>🎉</span>Party</button>
    <button class="nav-btn" id="btn-tab-lyrics" onclick="switchTab('lyrics')"><span>🎤</span>Lyrics</button>
    <button class="nav-btn" id="btn-tab-numpad" onclick="switchTab('numpad')"><span>🔢</span>Numpad</button>
    <button class="nav-btn" id="btn-tab-favs" onclick="switchTab('favs')"><span>❤️</span>Favs</button>
  </nav>

  <!-- GUEST CHECK-IN MODAL -->
  <div class="modal-overlay" id="checkInModal" onclick="if(event.target===this) closeCheckInModal()">
    <div class="modal-card compact-singer-modal" style="border-color:var(--accent-blue);">
      <div class="modal-header" style="border-bottom-color:var(--accent-blue);">
        <h2 style="color:var(--accent-blue);">🎤 Guest Singer Check-In</h2>
        <button class="btn-close" onclick="closeCheckInModal()">✕</button>
      </div>
      <div class="modal-body">
        <div style="font-size:0.72rem; color:var(--text-dim); margin-bottom:6px; line-height:1.3;">Pick a badge &amp; singer name — auto-fills queue &amp; shoutouts.</div>
        <div class="avatar-grid" id="avatarPickerGrid">
          <div class="avatar-opt selected" data-avatar="🎤" onclick="selectAvatar('🎤', this)">🎤</div>
          <div class="avatar-opt" data-avatar="🔥" onclick="selectAvatar('🔥', this)">🔥</div>
          <div class="avatar-opt" data-avatar="👑" onclick="selectAvatar('👑', this)">👑</div>
          <div class="avatar-opt" data-avatar="⭐" onclick="selectAvatar('⭐', this)">⭐</div>
          <div class="avatar-opt" data-avatar="🎧" onclick="selectAvatar('🎧', this)">🎧</div>
        </div>
        <input type="text" class="search-box" id="checkInNameInput" placeholder="Enter your singer name..." style="border-color:var(--accent-green); padding:7px 10px; font-size:0.84rem; margin-bottom:8px;" onkeydown="if(event.key==='Enter') submitCheckIn()">
        <button type="button" class="btn-admin-unlock" style="background:linear-gradient(135deg,#00F5A0,#00BFFF); padding:8px 10px; font-size:0.8rem;" onclick="submitCheckIn()">CHECK IN TO PARTY</button>
      </div>
    </div>
  </div>

  <!-- GUEST ROSTER MODAL -->
  <div class="modal-overlay" id="rosterModal" onclick="if(event.target===this) closeRosterModal()">
    <div class="modal-card compact-singer-modal" style="border-color:var(--accent-green);">
      <div class="modal-header" style="border-bottom-color:var(--accent-green);">
        <h2 style="color:var(--accent-green);">👥 Checked-In Guests</h2>
        <button class="btn-close" onclick="closeRosterModal()">✕</button>
      </div>
      <div class="modal-body" id="rosterModalBody" style="max-height:48vh; overflow-y:auto;"></div>
    </div>
  </div>

  <!-- ROULETTE MODAL -->
  <div class="modal-overlay" id="rouletteModal" onclick="if(event.target===this) closeRouletteModal()">
    <div class="modal-card" style="border-color:#E040FB; max-width:390px;">
      <div class="modal-header" style="border-bottom-color:#E040FB; background:linear-gradient(90deg, #250A2E, #131A2C);">
        <h2 style="color:#F3B3FF;">🎡 Song Roulette &amp; Dare Wheel</h2>
        <button class="btn-close" onclick="closeRouletteModal()">✕</button>
      </div>
      <div class="modal-body" style="max-height:78vh; overflow-y:auto;">
        <div class="roulette-modes">
          <button class="btn-rmode" data-rmode="song" onclick="selectRouletteMode('song')">🎵 Song</button>
          <button class="btn-rmode" data-rmode="singer" onclick="selectRouletteMode('singer')">🎤 Singer</button>
          <button class="btn-rmode" data-rmode="dare" onclick="selectRouletteMode('dare')">🎯 1v1 Dare</button>
          <button class="btn-rmode" data-rmode="battle" onclick="selectRouletteMode('battle')">⚔️ Battle</button>
          <button class="btn-rmode active" data-rmode="all" onclick="selectRouletteMode('all')" style="grid-column: span 2;">✨ All-In Chaos</button>
        </div>
        <div id="rouletteDareConfig" style="margin-bottom:8px;">
          <input type="text" class="battle-input" id="rouletteDareTitle" placeholder="Custom dare title (optional)..." style="margin-bottom:5px;">
          <div style="display:grid; grid-template-columns:2fr 1fr; gap:5px;">
            <input type="text" class="battle-input" id="rouletteDarePenalty" placeholder="Penalty (e.g. 1 Shot)">
            <input type="number" class="battle-input" id="rouletteTargetScore" value="80" min="50" max="100" placeholder="Target">
          </div>
        </div>
        <div style="text-align:center; margin:4px 0 8px 0;">
          <canvas id="rouletteWheelCanvas" width="220" height="220" style="max-width:220px;"></canvas>
        </div>
        <button type="button" class="btn-admin-unlock" id="btnSpinRoulette" style="background:linear-gradient(135deg,#E040FB,#00E5FF);" onclick="spinRoulette()">🎡 SPIN THE WHEEL!</button>
        <div class="roulette-result-box" id="rouletteResultBox">
          <div id="rouletteResCategory" style="font-size:0.74rem; font-weight:900; color:#00E5FF;"></div>
          <div id="rouletteResSinger" style="font-size:0.9rem; font-weight:900; color:#FFD700; margin-top:3px;"></div>
          <div id="rouletteResSong" style="font-size:0.84rem; font-weight:800; color:#FFF; margin-top:3px;"></div>
          <div id="rouletteResDare" style="font-size:0.75rem; color:#FF9E9E; margin-top:4px;"></div>
          <div style="display:grid; grid-template-columns:1fr 1fr; gap:6px; margin-top:8px;">
            <button type="button" class="btn-act btn-act-rsv" style="padding:8px;" onclick="commitRouletteResult(false)">＋ QUEUE SONG</button>
            <button type="button" class="btn-act btn-act-play" style="padding:8px;" onclick="commitRouletteResult(true)">▶ PLAY NOW</button>
          </div>
        </div>
      </div>
    </div>
  </div>

  <!-- ADMIN MODAL -->
  <div class="modal-overlay" id="adminModal" onclick="if(event.target===this) closeAdminModal()">
    <div class="modal-card">
      <div class="modal-header">
        <h2>👑 Host Admin Login</h2>
        <button class="btn-close" onclick="closeAdminModal()">✕</button>
      </div>
      <div class="modal-body">
        <div id="adminModalLoginSection">
          <div style="font-size:0.78rem; color:var(--text-dim); margin-bottom:10px; line-height:1.4;">
            Enter the Host Admin password to unlock Master Volume, Priority RSV, Skip, Stop, and Queue Management.
          </div>
          <input type="password" class="search-box" id="adminPasswordInput" placeholder="Enter Host Password (BosSingAdmin)" style="border-color:var(--accent-gold); margin-bottom:10px;" onkeydown="if(event.key==='Enter') submitAdminPassword()">
          <button type="button" class="btn-admin-unlock" onclick="submitAdminPassword()">👑 UNLOCK HOST CONTROL</button>
        </div>
        <div id="adminModalActiveSection" style="display:none; text-align:center; padding:8px 0;">
          <div style="font-size:1.05rem; font-weight:800; color:var(--accent-gold); margin-bottom:6px;">👑 Host Admin Active</div>
          <div style="font-size:0.78rem; color:var(--text-dim); margin-bottom:14px;">You have full Host Admin privileges on this device.</div>
          <button type="button" class="btn-deck" id="btnAdminModalSynth" onclick="sendCtrl('toggle_synth_engine')" style="width:100%; padding:10px; margin-bottom:10px; border-color:var(--accent-gold); color:var(--accent-gold);">🎛️ Synth: RUSTYSYNTH</button>
          <button type="button" class="btn-admin-logout" onclick="logoutAdmin()">Log Out to Guest Mode</button>
        </div>
      </div>
    </div>
  </div>

  <div class="toast" id="toast">Song Reserved!</div>

  <script>
    let searchTimer = null;
    let searchSeq = 0;
    let searchAbortCtrl = null;
    let numpadTimer = null;
    let numpadSeq = 0;
    let numpadBuffer = '';
    let currentQueue = [];
    let latestPresence = [];
    let isAdmin = false;
    let isDeckOpen = localStorage.getItem('bossing_deck_open') !== '0';
    let adminKey = sessionStorage.getItem('bossing_admin_key') || '';
    let activeServerSessionId = '';
    let favorites = [];
    try { favorites = JSON.parse(localStorage.getItem('bossing_favs') || '[]') || []; } catch (_) { favorites = []; }
    let clientId = sessionStorage.getItem('bossing_client_id');
    if (!clientId) {
      clientId = 'web_' + Math.random().toString(36).slice(2, 10) + '_' + Date.now();
      sessionStorage.setItem('bossing_client_id', clientId);
    }
    let checkedInName = localStorage.getItem('bossing_singer') || '';
    let checkedInAvatar = localStorage.getItem('bossing_avatar') || '🎤';
    let lastRatedSongKey = '';
    let hasRatedCurrentSong = false;
    let myBattleVote = 0;
    let currentRouletteMode = 'all';
    let lastRouletteSpinData = null;
    let rouletteWheelAngle = 0;
    let rouletteSpinAnim = null;
    let isRouletteSpinning = false;

    function applyDeckVisibility() {
      const card = document.getElementById('remoteDeckCard');
      const btn = document.getElementById('btnToggleDeck');
      if (card) card.classList.toggle('collapsed', !isDeckOpen);
      if (btn) {
        btn.classList.toggle('active', isDeckOpen);
        btn.innerText = isDeckOpen ? '🎛️ Deck ▾' : '🎛️ Deck ▸';
      }
    }

    function toggleRemoteDeck() {
      isDeckOpen = !isDeckOpen;
      try { localStorage.setItem('bossing_deck_open', isDeckOpen ? '1' : '0'); } catch (_) {}
      applyDeckVisibility();
    }

    function getCurrentSingerName() {
      return (checkedInName && checkedInName.trim()) ? checkedInName.trim() : 'Guest';
    }

    function onBattleToggleChanged() {
      const enabled = !!document.getElementById('battleReserveToggle')?.checked;
      const box = document.getElementById('battleAssignInputs');
      if (box) box.style.display = enabled ? 'grid' : 'none';
    }

    function getBattlePayloadParams() {
      const enabled = !!document.getElementById('battleReserveToggle')?.checked;
      if (!enabled) return {};
      const p1 = (document.getElementById('battleP1Input')?.value || '').trim() || 'Player 1';
      const p2 = (document.getElementById('battleP2Input')?.value || '').trim() || 'Player 2';
      return { battleP1: p1, battleP2: p2, singerName: p1 + ' vs ' + p2 };
    }

    async function voteBattle(player) {
      vibrate([30]);
      try {
        const res = await fetch('/api/battle/vote', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ player: player, clientId: clientId })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          myBattleVote = player;
          showToast('Voted for Player ' + player + '!');
          updateStatus();
        } else {
          showToast(data.error || 'Could not submit battle vote');
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    const WHEEL_SEGMENTS = [
      { label: '90s Rock', color: '#FF4081' },
      { label: 'OPM Love', color: '#E91E63' },
      { label: 'Party Dance', color: '#00E676' },
      { label: 'Anthems', color: '#FFD700' },
      { label: 'Bossing VIP', color: '#00E5FF' },
      { label: 'Wildcard', color: '#448AFF' }
    ];

    function drawRouletteCanvas(angleDeg) {
      const canvas = document.getElementById('rouletteWheelCanvas');
      if (!canvas) return;
      const ctx = canvas.getContext('2d');
      const w = canvas.width, h = canvas.height;
      const cx = w / 2, cy = h / 2, r = (w / 2) - 14;
      ctx.clearRect(0, 0, w, h);
      const segRad = (Math.PI * 2) / WHEEL_SEGMENTS.length;
      const rot = (angleDeg * Math.PI) / 180;
      WHEEL_SEGMENTS.forEach((seg, i) => {
        const a0 = rot + i * segRad;
        const a1 = a0 + segRad;
        ctx.beginPath();
        ctx.moveTo(cx, cy);
        ctx.arc(cx, cy, r, a0, a1);
        ctx.closePath();
        ctx.fillStyle = seg.color;
        ctx.fill();
        ctx.strokeStyle = '#0B1020';
        ctx.lineWidth = 2;
        ctx.stroke();

        ctx.save();
        ctx.translate(cx, cy);
        ctx.rotate(a0 + segRad / 2);
        ctx.fillStyle = '#080B12';
        ctx.font = 'bold 11px sans-serif';
        ctx.textAlign = 'right';
        ctx.fillText(seg.label, r - 10, 4);
        ctx.restore();
      });
      ctx.beginPath();
      ctx.arc(cx, cy, 22, 0, Math.PI * 2);
      ctx.fillStyle = '#0E1320';
      ctx.fill();
      ctx.strokeStyle = '#E040FB';
      ctx.lineWidth = 3;
      ctx.stroke();
      ctx.fillStyle = '#FFF';
      ctx.font = 'bold 10px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('SPIN', cx, cy + 4);

      ctx.beginPath();
      ctx.moveTo(cx - 10, 4);
      ctx.lineTo(cx + 10, 4);
      ctx.lineTo(cx, 20);
      ctx.closePath();
      ctx.fillStyle = '#FFD700';
      ctx.fill();
    }

    function openRouletteModal() {
      const mod = document.getElementById('rouletteModal');
      if (mod) mod.classList.add('open');
      selectRouletteMode(currentRouletteMode);
      drawRouletteCanvas(rouletteWheelAngle);
      fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'open_roulette:' + currentRouletteMode, clientId: clientId })
      }).catch(() => {});
    }

    function closeRouletteModal() {
      const mod = document.getElementById('rouletteModal');
      if (mod) mod.classList.remove('open');
      fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'close_roulette', clientId: clientId })
      }).catch(() => {});
    }

    function selectRouletteMode(mode) {
      currentRouletteMode = mode || 'all';
      document.querySelectorAll('.btn-rmode').forEach(b => {
        b.classList.toggle('active', b.getAttribute('data-rmode') === currentRouletteMode);
      });
      const dareBox = document.getElementById('rouletteDareConfig');
      if (dareBox) {
        dareBox.style.display = (currentRouletteMode === 'dare' || currentRouletteMode === 'all') ? 'block' : 'none';
      }
    }

    async function quickStageRouletteAction(act) {
      try {
        await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: act, mode: currentRouletteMode, clientId: clientId })
        });
        showToast('Stage Wheel triggered!');
        updateStatus();
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function spinRoulette() {
      if (isRouletteSpinning) return;
      const spinBtn = document.getElementById('btnSpinRoulette');
      isRouletteSpinning = true;
      if (spinBtn) {
        spinBtn.disabled = true;
        spinBtn.innerText = '🎡 SPINNING...';
      }
      try {
        const title = (document.getElementById('rouletteDareTitle')?.value || '').trim();
        const penalty = (document.getElementById('rouletteDarePenalty')?.value || '').trim();
        const target = parseInt(document.getElementById('rouletteTargetScore')?.value || '80', 10) || 80;
        const res = await fetch('/api/roulette/spin', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            mode: currentRouletteMode,
            dareTitle: title,
            penalty: penalty,
            targetScore: target,
            clientId: clientId
          })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok || data.success === false) {
          showToast(data.error || 'Roulette spin failed');
          isRouletteSpinning = false;
          if (spinBtn) { spinBtn.disabled = false; spinBtn.innerText = '🎡 SPIN THE WHEEL!'; }
          return;
        }
        lastRouletteSpinData = data;
        const segIdx = data.segmentIndex || 0;
        const startAngle = rouletteWheelAngle;
        const targetAngle = startAngle + 1440 + (270 - (segIdx * 60 + 30) - (startAngle % 360) + 360) % 360;
        const t0 = performance.now();
        if (rouletteSpinAnim) cancelAnimationFrame(rouletteSpinAnim);
        function anim(now) {
          const p = Math.min(1, (now - t0) / 1400);
          const eased = 1 - Math.pow(1 - p, 3);
          rouletteWheelAngle = startAngle + (targetAngle - startAngle) * eased;
          drawRouletteCanvas(rouletteWheelAngle);
          if (p < 1) {
            rouletteSpinAnim = requestAnimationFrame(anim);
          } else {
            isRouletteSpinning = false;
            if (spinBtn) { spinBtn.disabled = false; spinBtn.innerText = '🎡 SPIN THE WHEEL!'; }
            renderRouletteResult(data);
          }
        }
        rouletteSpinAnim = requestAnimationFrame(anim);
      } catch (_) {
        isRouletteSpinning = false;
        if (spinBtn) { spinBtn.disabled = false; spinBtn.innerText = '🎡 SPIN THE WHEEL!'; }
        showToast('Connection error — please retry');
      }
    }

    function renderRouletteResult(data) {
      const box = document.getElementById('rouletteResultBox');
      if (!box || !data || !data.song) return;
      box.style.display = 'block';
      document.getElementById('rouletteResCategory').innerText = (data.modeBadge || data.mode || '').toUpperCase() + ' • ' + (data.challenge?.title || '');
      const singerTxt = (data.battleP1 && data.battleP2)
        ? ('⚔️ DUEL: ' + data.battleP1 + ' VS ' + data.battleP2)
        : (data.mode === 'song' ? '🎤 ANY SINGER' : ('🎤 SINGER: ' + (data.singer || 'Guest')));
      document.getElementById('rouletteResSinger').innerText = singerTxt;
      document.getElementById('rouletteResSong').innerText = '#' + String(data.song.number).padStart(6, '0') + ' ' + data.song.title + ' — ' + data.song.artist;
      const dEl = document.getElementById('rouletteResDare');
      if (data.dare) {
        dEl.style.display = 'block';
        dEl.innerText = '🎯 DARE (' + data.dare.targetScore + '+ pts): ' + data.dare.title + ' | Penalty: ' + (data.dare.penalty || data.dare.penaltyDesc || '');
      } else {
        dEl.style.display = 'none';
      }
    }

    async function commitRouletteResult(playImmediately) {
      const d = lastRouletteSpinData;
      if (!d || !d.song) return;
      const payload = {
        songNumber: d.song.number,
        singerName: d.singer || getCurrentSingerName(),
        battleP1: d.battleP1 || null,
        battleP2: d.battleP2 || null,
        dare: d.dare || null,
        clientId: clientId,
        adminKey: adminKey
      };
      const endpoint = playImmediately ? '/api/play_now' : '/api/reserve';
      try {
        const res = await fetch(endpoint, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload)
        });
        const out = await res.json().catch(() => ({}));
        if (res.ok && out.success !== false) {
          showToast(playImmediately ? ('Playing Roulette Pick #' + d.song.number) : ('Queued Roulette Pick #' + d.song.number));
          closeRouletteModal();
          updateStatus();
        } else {
          showToast(out.message || out.error || 'Could not apply roulette pick');
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    function refreshCheckInBar() {
      const avEl = document.getElementById('singerAvatarDisplay');
      const nameEl = document.getElementById('singerDisplayName');
      if (avEl) avEl.innerText = checkedInAvatar || '🎤';
      if (nameEl) nameEl.innerText = checkedInName ? checkedInName : 'Guest (Tap to Check In)';
    }

    function openCheckInModal() {
      const inp = document.getElementById('checkInNameInput');
      if (inp) inp.value = checkedInName || '';
      document.querySelectorAll('#avatarPickerGrid .avatar-opt').forEach(node => {
        node.classList.toggle('selected', node.getAttribute('data-avatar') === checkedInAvatar);
      });
      const mod = document.getElementById('checkInModal');
      if (mod) mod.classList.add('open');
      if (inp) setTimeout(() => inp.focus(), 100);
    }

    function closeCheckInModal() {
      const mod = document.getElementById('checkInModal');
      if (mod) mod.classList.remove('open');
    }

    function selectAvatar(av, el) {
      checkedInAvatar = av;
      document.querySelectorAll('#avatarPickerGrid .avatar-opt').forEach(node => node.classList.remove('selected'));
      if (el) el.classList.add('selected');
    }

    async function submitCheckIn() {
      const inp = document.getElementById('checkInNameInput');
      const name = inp ? inp.value.trim() : '';
      if (!name) {
        showToast('Please enter your singer name');
        return;
      }
      const oldName = checkedInName || '';
      try {
        const res = await fetch('/api/checkin', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ singerName: name, avatar: checkedInAvatar, clientId: clientId, oldName: oldName })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          checkedInName = name;
          localStorage.setItem('bossing_singer', checkedInName);
          localStorage.setItem('bossing_avatar', checkedInAvatar);
          refreshCheckInBar();
          closeCheckInModal();
          showToast('Checked in as ' + checkedInAvatar + ' ' + checkedInName + '!');
          updateStatus();
        } else {
          showToast(data.error || 'Could not check in');
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    function openRosterModal() {
      renderRosterModal();
      const mod = document.getElementById('rosterModal');
      if (mod) mod.classList.add('open');
    }

    function closeRosterModal() {
      const mod = document.getElementById('rosterModal');
      if (mod) mod.classList.remove('open');
    }

    function renderRosterModal() {
      const bodyEl = document.getElementById('rosterModalBody');
      if (!bodyEl) return;
      if (!latestPresence || latestPresence.length === 0) {
        bodyEl.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:16px;">No guests checked in yet.</div>';
        return;
      }
      bodyEl.innerHTML = latestPresence.map(g => {
        const name = g.singerName || g.name || 'Guest';
        const av = g.avatar || '🎤';
        const dot = g.isOnline ? '<span style="color:var(--accent-green);">● Online</span>' : '<span style="color:var(--text-dim);">○ Away</span>';
        const rmBtn = (isAdmin && name && name !== 'Guest')
          ? '<button class="btn-act" style="background:#26161C; color:#FF8A80;" onclick="removeSingerFromRoster(\'' + escapeJs(name) + '\')">Remove</button>'
          : '';
        return '<div class="roster-row">' +
          '<div style="min-width:0; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;"><span style="font-size:1.05rem; margin-right:6px;">' + escapeHtml(av) + '</span><b>' + escapeHtml(name) + '</b> <span style="font-size:0.7rem; margin-left:6px;">' + dot + '</span></div>' +
          rmBtn +
        '</div>';
      }).join('');
    }

    async function removeSingerFromRoster(singerName) {
      if (!isAdmin) return;
      try {
        const res = await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'remove_singer', singerName: singerName, adminKey: adminKey, clientId: clientId })
        });
        if (res.ok) {
          showToast('Removed ' + singerName);
          updateStatus();
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    function normalizeSingerForOwnership(raw) {
      var s = (raw || '').trim();
      try {
        var leadRe = new RegExp('^[^\\\\p{L}\\\\p{N}]+', 'u');
        var tailRe = new RegExp('[^\\\\p{L}\\\\p{N}]+$', 'u');
        return s.replace(leadRe, '').replace(tailRe, '').trim().toLowerCase();
      } catch (e) {
        return s.replace(/^[^a-zA-Z0-9]+|[^a-zA-Z0-9]+$/g, '').trim().toLowerCase();
      }
    }

    function isQueueOwner(itemSinger) {
      const normItem = normalizeSingerForOwnership(itemSinger);
      const normMe = normalizeSingerForOwnership(getCurrentSingerName());
      return !!normItem && !!normMe && normItem === normMe;
    }

    function setAdminState(active) {
      isAdmin = !!active;
      const badge = document.getElementById('roleBadge');
      const roleIcon = document.getElementById('roleIcon');
      const roleText = document.getElementById('roleText');
      if (badge && roleIcon && roleText) {
        badge.className = isAdmin ? 'role-badge admin' : 'role-badge guest';
        roleIcon.innerText = isAdmin ? '👑' : '👤';
        roleText.innerText = isAdmin ? 'ADMIN' : 'GUEST';
      }
      const btnStop = document.getElementById('btnStopRemote');
      if (btnStop) {
        btnStop.innerText = isAdmin ? '⏹ STOP' : '🔒 STOP';
        btnStop.classList.toggle('btn-locked', !isAdmin);
      }
      const btnSkip = document.getElementById('btnSkipRemote');
      if (btnSkip) {
        btnSkip.innerText = isAdmin ? '⏭ SKIP' : '🔒 SKIP';
        btnSkip.classList.toggle('btn-locked', !isAdmin);
      }
      const btnMiniSkip = document.getElementById('btnMiniSkip');
      if (btnMiniSkip) {
        btnMiniSkip.innerText = isAdmin ? '⏭' : '🔒 ⏭';
        btnMiniSkip.classList.toggle('btn-locked', !isAdmin);
      }
      const melBtn = document.getElementById('btnMelodyRemote');
      const muteBtn = document.getElementById('btnMuteRemote');
      const volDownBtn = document.getElementById('btnVolDownRemote');
      const volUpBtn = document.getElementById('btnVolUpRemote');
      if (melBtn) melBtn.style.gridColumn = isAdmin ? 'span 1' : 'span 4';
      [muteBtn, volDownBtn, volUpBtn].forEach(el => {
        if (el) el.style.display = isAdmin ? 'block' : 'none';
      });
      const synthRow = document.getElementById('deckAdminSynthRow');
      if (synthRow) synthRow.style.display = isAdmin ? 'grid' : 'none';
      const qActions = document.getElementById('adminQueueActions');
      if (qActions) qActions.style.display = isAdmin ? 'block' : 'none';
      const loginSec = document.getElementById('adminModalLoginSection');
      const activeSec = document.getElementById('adminModalActiveSection');
      if (loginSec && activeSec) {
        loginSec.style.display = isAdmin ? 'none' : 'block';
        activeSec.style.display = isAdmin ? 'block' : 'none';
      }
      document.querySelectorAll('.btn-priority-rsv').forEach(btn => {
        btn.innerText = isAdmin ? '⚡ 1st' : '🔒 1st';
        btn.classList.toggle('btn-locked', !isAdmin);
      });
      if (document.getElementById('tab-queue').classList.contains('active')) {
        renderQueue();
      }
      if (document.getElementById('rosterModal').classList.contains('open')) {
        renderRosterModal();
      }
    }

    function openAdminModal() {
      const loginSec = document.getElementById('adminModalLoginSection');
      const activeSec = document.getElementById('adminModalActiveSection');
      if (loginSec && activeSec) {
        loginSec.style.display = isAdmin ? 'none' : 'block';
        activeSec.style.display = isAdmin ? 'block' : 'none';
      }
      const inp = document.getElementById('adminPasswordInput');
      if (inp && !isAdmin) {
        inp.value = '';
        setTimeout(() => inp.focus(), 120);
      }
      const mod = document.getElementById('adminModal');
      if (mod) mod.classList.add('open');
    }

    function closeAdminModal() {
      const mod = document.getElementById('adminModal');
      if (mod) mod.classList.remove('open');
    }

    async function checkAdminToken(key) {
      if (!key) return false;
      try {
        const res = await fetch('/api/admin/verify', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ key: key })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success) {
          activeServerSessionId = data.sessionId || activeServerSessionId;
          return true;
        }
      } catch (_) {}
      return false;
    }

    async function initAdminMode() {
      const urlParams = new URLSearchParams(window.location.search);
      const urlKey = urlParams.get('admin_key') || urlParams.get('admin');
      if (urlKey) {
        adminKey = urlKey;
        sessionStorage.setItem('bossing_admin_key', adminKey);
      } else {
        adminKey = sessionStorage.getItem('bossing_admin_key') || '';
      }
      localStorage.removeItem('bossing_admin_key');
      if (adminKey && await checkAdminToken(adminKey)) {
        setAdminState(true);
      } else {
        if (adminKey) {
          adminKey = '';
          sessionStorage.removeItem('bossing_admin_key');
        }
        setAdminState(false);
      }
      if (urlParams.has('admin_login') && !isAdmin) {
        setTimeout(openAdminModal, 250);
      }
    }

    async function submitAdminPassword() {
      const inp = document.getElementById('adminPasswordInput');
      const pass = inp ? inp.value.trim() : '';
      if (!pass) {
        showToast('Please enter Host Password');
        return;
      }
      try {
        const res = await fetch('/api/admin/verify', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ password: pass })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success) {
          adminKey = pass;
          activeServerSessionId = data.sessionId || '';
          sessionStorage.setItem('bossing_admin_key', adminKey);
          setAdminState(true);
          closeAdminModal();
          showToast('👑 Host Admin Unlocked!');
          updateStatus();
        } else {
          showToast('❌ ' + (data.message || 'Incorrect Host Password'));
        }
      } catch (_) {
        showToast('Verification failed');
      }
    }

    function logoutAdmin(showMsg = true, msg = 'Switched to Guest Mode') {
      adminKey = '';
      activeServerSessionId = '';
      sessionStorage.removeItem('bossing_admin_key');
      localStorage.removeItem('bossing_admin_key');
      setAdminState(false);
      closeAdminModal();
      if (showMsg) showToast(msg);
      updateStatus();
    }

    refreshCheckInBar();
    applyDeckVisibility();

    function switchTab(tabId) {
      const targetId = (tabId === 'drops') ? 'party' : tabId;
      document.querySelectorAll('.tab-content').forEach(el => el.classList.remove('active'));
      document.querySelectorAll('.nav-btn').forEach(el => el.classList.remove('active'));
      const content = document.getElementById('tab-' + targetId);
      const btn = document.getElementById('btn-tab-' + targetId);
      if (content) content.classList.add('active');
      if (btn) btn.classList.add('active');
      if (targetId === 'queue') renderQueue();
      if (targetId === 'favs') renderFavorites();
      if (targetId === 'lyrics') fitTeleLine();
    }

    let activeRemoteFilter = 'ALL';
    let activeRemoteCategory = '';
    let activeRemoteLetter = 'ALL';
    let activeRemotePage = 0;
    const REMOTE_PAGE_LIMIT = 40;

    function selectCategoryFilter(filterMode, category, btnEl) {
      activeRemoteFilter = filterMode || 'ALL';
      activeRemoteCategory = category || '';
      activeRemotePage = 0;
      document.querySelectorAll('.cat-chip').forEach(b => b.classList.remove('active'));
      if (btnEl) btnEl.classList.add('active');
      onSearch();
    }

    function selectAlphaFilter(letter, btnEl) {
      activeRemoteLetter = letter || 'ALL';
      activeRemotePage = 0;
      document.querySelectorAll('.alpha-chip').forEach(b => b.classList.remove('active'));
      if (btnEl) btnEl.classList.add('active');
      onSearch();
    }

    function resetAndSearch() {
      activeRemotePage = 0;
      onSearch();
    }

    function loadMoreSongs() {
      activeRemotePage += 1;
      onSearch(true);
    }

    function onSearch(append) {
      clearTimeout(searchTimer);
      searchTimer = setTimeout(async () => {
        const mySeq = ++searchSeq;
        if (searchAbortCtrl) {
          try { searchAbortCtrl.abort(); } catch (_) {}
        }
        let fetchOpts = {};
        if (typeof AbortController !== 'undefined') {
          searchAbortCtrl = new AbortController();
          fetchOpts = { signal: searchAbortCtrl.signal };
        }
        const q = (document.getElementById('searchBox')?.value || '').trim();
        const url = '/api/songs?q=' + encodeURIComponent(q) +
          '&letter=' + encodeURIComponent(activeRemoteLetter) +
          '&category=' + encodeURIComponent(activeRemoteCategory) +
          '&filter=' + encodeURIComponent(activeRemoteFilter) +
          '&page=' + activeRemotePage +
          '&limit=' + REMOTE_PAGE_LIMIT;
        const container = document.getElementById('songsList');
        const loadMoreWrap = document.getElementById('songsLoadMoreWrap');
        try {
          const res = await fetch(url, fetchOpts);
          if (mySeq !== searchSeq) return;
          const list = await res.json();
          if (mySeq !== searchSeq) return;
          if (!append && (!list || list.length === 0)) {
            container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:18px;">No songs found</div>';
            if (loadMoreWrap) loadMoreWrap.style.display = 'none';
            return;
          }
          const html = (list || []).map(s => {
            const isFav = !!s.isFavorite || favorites.some(f => f.number === s.number);
            return '<div class="song-card">' +
              '<div class="song-card-top">' +
                '<div class="song-info">' +
                  '<div class="song-name"><span class="song-num-pill">#' + String(s.number).padStart(6, '0') + '</span>' + escapeHtml(s.title) + '</div>' +
                '</div>' +
                '<button class="btn-fav ' + (isFav ? 'active' : '') + '" onclick="toggleFav(' + s.number + ', \'' + escapeJs(s.title) + '\', \'' + escapeJs(s.artist) + '\')">' + (isFav ? '❤️' : '🤍') + '</button>' +
              '</div>' +
              '<div class="song-card-bottom">' +
                '<div class="song-artist">' + escapeHtml(s.artist) + '</div>' +
                '<div class="song-actions">' +
                  '<button class="btn-act btn-act-play" onclick="playNow(' + s.number + ', \'' + escapeJs(s.title) + '\')">▶ Sing</button>' +
                  '<button class="btn-act btn-priority-rsv' + (isAdmin ? '' : ' btn-locked') + '" style="background:var(--accent-gold); color:#080B12;" onclick="reserve(' + s.number + ', \'' + escapeJs(s.title) + '\', true)">' + (isAdmin ? '⚡ 1st' : '🔒 1st') + '</button>' +
                  '<button class="btn-act btn-act-rsv" onclick="reserve(' + s.number + ', \'' + escapeJs(s.title) + '\', false)">＋ RSV</button>' +
                '</div>' +
              '</div>' +
            '</div>';
          }).join('');
          if (append) {
            container.insertAdjacentHTML('beforeend', html);
          } else {
            container.innerHTML = html;
          }
          if (loadMoreWrap) {
            loadMoreWrap.style.display = (list && list.length >= REMOTE_PAGE_LIMIT) ? 'block' : 'none';
          }
        } catch (err) {
          if (err && err.name === 'AbortError') return;
          if (!append && container && !container.innerHTML) {
            container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:18px;">Unable to load songbook — check connection</div>';
          }
        }
      }, 110);
    }

    async function reserve(num, title, isFirst) {
      if (isFirst && !isAdmin) {
        showToast('🔒 Host Admin required for Priority RSV');
        openAdminModal();
        return;
      }
      const battleParams = getBattlePayloadParams();
      const singer = battleParams.singerName || getCurrentSingerName();
      try {
        const res = await fetch('/api/reserve', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            songNumber: num,
            singerName: singer,
            battleP1: battleParams.battleP1 || null,
            battleP2: battleParams.battleP2 || null,
            isFirst: !!isFirst,
            adminKey: adminKey
          })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          showToast((isFirst ? 'Priority Reserved #' : 'Reserved #') + num + ' ' + title);
          vibrate([30]);
          updateStatus();
        } else if (res.status === 403) {
          showToast('🔒 ' + (data.error || 'Host Admin required'));
          openAdminModal();
        } else {
          showToast(data.error || data.message || '⚠️ Insert coin to reserve!');
          vibrate([60, 40, 60]);
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function playNow(num, title) {
      const battleParams = getBattlePayloadParams();
      const singer = battleParams.singerName || getCurrentSingerName();
      try {
        const res = await fetch('/api/play_now', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            songNumber: num,
            singerName: singer,
            battleP1: battleParams.battleP1 || null,
            battleP2: battleParams.battleP2 || null,
            clientId: clientId,
            adminKey: adminKey
          })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          showToast('Playing #' + num + ' ' + title);
          vibrate([40, 30, 40]);
          updateStatus();
        } else {
          showToast(data.error || data.message || '⚠️ Insert coin to play!');
          vibrate([60, 40, 60]);
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function sendReaction(emoji, label) {
      vibrate([28]);
      try {
        const res = await fetch('/api/reaction', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ emoji: emoji, label: label, sender: getCurrentSingerName(), clientId: clientId })
        });
        const data = await res.json().catch(() => ({}));
        if (res.status === 429) {
          showToast('Slow down a bit!');
        } else if (res.ok) {
          showToast(emoji + ' ' + label + (data.comboCount >= 3 ? ' (' + data.comboCount + 'x HYPE!)' : ''));
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function sendGreetingMsg(msg) {
      const clean = (msg || '').trim();
      if (!clean) {
        showToast('Enter a shoutout message first');
        return;
      }
      try {
        const res = await fetch('/api/greeting', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ message: clean, senderName: getCurrentSingerName(), clientId: clientId })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          const inp = document.getElementById('greetingInput');
          if (inp) inp.value = '';
          showToast('💌 Shoutout queued for TV Stage!');
        } else {
          showToast(data.error || 'Could not send greeting');
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    function sendGreetingFromInput() {
      const inp = document.getElementById('greetingInput');
      if (inp) sendGreetingMsg(inp.value);
    }

    async function submitJudgeRating(stars) {
      if (hasRatedCurrentSong) {
        showToast('You already rated this performance!');
        return;
      }
      vibrate([35, 30, 35]);
      try {
        const res = await fetch('/api/rate', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ rating: stars, clientId: clientId, guestName: getCurrentSingerName() })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          hasRatedCurrentSong = true;
          document.querySelectorAll('.btn-star').forEach((btn, i) => {
            btn.classList.toggle('active-star', i < stars);
          });
          const fb = document.getElementById('judgeFeedback');
          if (fb) fb.innerText = 'Rated ' + stars + '/5 Stars — Thank you, Judge!';
          showToast('⭐ Rated ' + stars + '/5 Stars!');
          updateStatus();
        } else {
          showToast(data.error || 'Rating failed');
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function triggerFx(name) {
      vibrate([45]);
      try {
        const res = await fetch('/api/soundfx', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ sound: name })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          showToast('DJ Drop: ' + name.toUpperCase() + ' 💥');
        } else {
          showToast('FX file not found: ' + name.toUpperCase());
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function toggleFav(num, title, artist) {
      const idx = favorites.findIndex(f => f.number === num);
      const nextFav = idx < 0;
      if (!nextFav) {
        favorites.splice(idx, 1);
        showToast('Removed from Favorites');
      } else {
        favorites.push({ number: num, title: title, artist: artist });
        showToast('Added to Favorites ❤️');
      }
      localStorage.setItem('bossing_favs', JSON.stringify(favorites));
      if (document.getElementById('tab-favs')?.classList.contains('active')) {
        renderFavorites();
      }
      try {
        await fetch('/api/songs/favorite', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ songNumber: num, favorite: nextFav })
        });
      } catch (e) {}
      activeRemotePage = 0;
      onSearch();
    }

    function renderFavorites() {
      const container = document.getElementById('favsList');
      if (favorites.length === 0) {
        container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:20px;">No favorite songs saved yet.<br>Tap ❤️ on any song to save!</div>';
        return;
      }
      container.innerHTML = favorites.map(s =>
        '<div class="song-card">' +
          '<div class="song-card-top">' +
            '<div class="song-info">' +
              '<div class="song-name"><span class="song-num-pill">#' + String(s.number).padStart(6, '0') + '</span>' + escapeHtml(s.title) + '</div>' +
            '</div>' +
            '<button class="btn-fav active" onclick="toggleFav(' + s.number + ', \'' + escapeJs(s.title) + '\', \'' + escapeJs(s.artist) + '\')">❤️</button>' +
          '</div>' +
          '<div class="song-card-bottom">' +
            '<div class="song-artist">' + escapeHtml(s.artist) + '</div>' +
            '<div class="song-actions">' +
              '<button class="btn-act btn-act-play" onclick="playNow(' + s.number + ', \'' + escapeJs(s.title) + '\')">▶ Sing</button>' +
              '<button class="btn-act btn-act-rsv" onclick="reserve(' + s.number + ', \'' + escapeJs(s.title) + '\')">＋ RSV</button>' +
            '</div>' +
          '</div>' +
        '</div>'
      ).join('');
    }

    function renderQueue() {
      const container = document.getElementById('queueList');
      if (!currentQueue || currentQueue.length === 0) {
        container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:24px;">No songs in queue.<br>Browse songbook to reserve!</div>';
        return;
      }
      container.innerHTML = currentQueue.map((q, idx) => {
        const canRemove = isAdmin || isQueueOwner(q.singerName);
        const battleTag = q.isBattle ? ' <span style="color:#FF9100; font-weight:900;">[BATTLE]</span>' : '';
        const dareTag = q.dare ? ' <span style="color:#FF5252; font-weight:900;">[DARE ' + q.dare.targetScore + '+]</span>' : '';
        return '<div class="queue-item">' +
          '<div class="queue-rank">#' + (idx + 1) + '</div>' +
          '<div class="queue-meta">' +
            '<div class="song-name">#' + String(q.number).padStart(6, '0') + ' ' + escapeHtml(q.title) + battleTag + dareTag + '</div>' +
            '<div class="song-artist">' + escapeHtml(q.artist) + '</div>' +
            '<div class="queue-singer">👤 ' + escapeHtml(q.singerName || 'Guest') + '</div>' +
          '</div>' +
          '<div class="queue-btns">' +
            (isAdmin && idx > 0 ? '<button class="btn-queue-ctrl" onclick="moveQueue(' + idx + ',' + (idx - 1) + ')">▲</button>' : '') +
            (isAdmin && idx < currentQueue.length - 1 ? '<button class="btn-queue-ctrl" onclick="moveQueue(' + idx + ',' + (idx + 1) + ')">▼</button>' : '') +
            (canRemove ? '<button class="btn-queue-ctrl btn-del" onclick="removeQueue(' + idx + ')">✕</button>' : '') +
          '</div>' +
        '</div>';
      }).join('');
    }

    async function removeQueue(idx) {
      try {
        const res = await fetch('/api/queue/remove', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ index: idx, singerName: getCurrentSingerName(), adminKey: adminKey })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
          showToast('Removed from queue');
          updateStatus();
        } else {
          showToast('🔒 ' + (data.error || 'Only Host Admin or owner can remove'));
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function moveQueue(from, to) {
      if (!isAdmin) {
        openAdminModal();
        return;
      }
      try {
        const res = await fetch('/api/queue/move', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ fromIndex: from, toIndex: to, adminKey: adminKey })
        });
        if (res.status === 403) {
          openAdminModal();
          return;
        }
        updateStatus();
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    async function clearAllQueue() {
      if (!isAdmin) {
        openAdminModal();
        return;
      }
      if (!confirm('Clear all queued songs?')) return;
      try {
        const res = await fetch('/api/queue/clear', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ adminKey: adminKey })
        });
        if (res.ok) {
          showToast('Queue cleared');
          updateStatus();
        } else {
          const data = await res.json().catch(() => ({}));
          showToast('🔒 ' + (data.error || 'Host Admin required'));
        }
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    function pressNum(d) {
      if (numpadBuffer.length < 6) {
        numpadBuffer += d;
        updateNumpadDisplay();
        vibrate([20]);
      }
    }
    function delNum() {
      if (numpadBuffer.length > 0) {
        numpadBuffer = numpadBuffer.slice(0, -1);
        updateNumpadDisplay();
      }
    }
    function clearNum() {
      numpadBuffer = '';
      updateNumpadDisplay();
    }
    function updateNumpadDisplay() {
      document.getElementById('numpadDigits').innerText = numpadBuffer.padStart(6, '0');
      const num = parseInt(numpadBuffer, 10);
      clearTimeout(numpadTimer);
      if (!num || num <= 0) {
        document.getElementById('numpadPreview').innerText = 'Enter 6-digit song number';
        return;
      }
      const mySeq = ++numpadSeq;
      numpadTimer = setTimeout(async () => {
        try {
          const res = await fetch('/api/songs?q=' + num + '&limit=8');
          const list = await res.json();
          if (mySeq !== numpadSeq) return;
          const exact = Array.isArray(list) ? (list.find(x => x.number === num) || list[0]) : null;
          if (exact) {
            document.getElementById('numpadPreview').innerText = '🎵 #' + String(exact.number).padStart(6, '0') + ' ' + exact.title + ' — ' + exact.artist;
          } else {
            document.getElementById('numpadPreview').innerText = 'Song #' + numpadBuffer;
          }
        } catch (_) {
          if (mySeq === numpadSeq) {
            document.getElementById('numpadPreview').innerText = 'Song #' + numpadBuffer;
          }
        }
      }, 90);
    }
    async function commitNum(action) {
      const num = parseInt(numpadBuffer, 10);
      if (!num || num <= 0) return;
      if (action === 'play') {
        await playNow(num, '#' + num);
      } else {
        await reserve(num, '#' + num, false);
      }
      numpadBuffer = '';
      updateNumpadDisplay();
    }

    async function sendCtrl(action) {
      const adminOnlyActions = ['stop', 'next', 'skip', 'next_song', 'clear_queue', 'toggle_mute', 'mute', 'vol_down', 'vol_up', 'toggle_synth_engine', 'synth_engine'];
      if (!isAdmin && (adminOnlyActions.includes(action) || action.startsWith('vol_'))) {
        showToast('🔒 Host Admin login required');
        openAdminModal();
        return;
      }
      vibrate([25]);
      try {
        const res = await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: action, singerName: getCurrentSingerName(), adminKey: adminKey })
        });
        const data = await res.json().catch(() => ({}));
        if (res.status === 403 || data.success === false) {
          showToast('🔒 ' + (data.error || 'Host Admin required'));
          if (res.status === 403) openAdminModal();
          return;
        }
        updateStatus();
      } catch (_) {
        showToast('Connection error — please retry');
      }
    }

    let toastTimer = null;
    function showToast(msg) {
      const t = document.getElementById('toast');
      if (!t) return;
      t.innerText = msg;
      t.className = 'toast show';
      clearTimeout(toastTimer);
      toastTimer = setTimeout(() => { t.className = 'toast'; }, 1800);
    }

    function vibrate(pattern) {
      try { if (navigator.vibrate) navigator.vibrate(pattern); } catch(e) {}
    }

    function escapeHtml(s) {
      return (s || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    }
    function escapeJs(s) {
      return (s || '').replace(/\\/g, '\\\\').replace(/'/g, "\\'").replace(/\r/g, '').replace(/\n/g, ' ');
    }

    function fitTeleLine() {
      const wrap = document.getElementById('teleLineWrap');
      const line1 = document.getElementById('teleLine1');
      if (!wrap || !line1) return;
      const avail = wrap.clientWidth;
      if (!avail) return;
      let sz = 23;
      line1.style.fontSize = sz + 'px';
      while (line1.scrollWidth > avail && sz > 13) {
        sz -= 1;
        line1.style.fontSize = sz + 'px';
      }
    }

    async function updateStatus() {
      try {
        const res = await fetch('/api/status?clientId=' + encodeURIComponent(clientId) + '&singer=' + encodeURIComponent(checkedInName || '') + '&avatar=' + encodeURIComponent(checkedInAvatar || '🎤'));
        const d = await res.json();

        if (d.sessionId) {
          if (activeServerSessionId && d.sessionId !== activeServerSessionId && isAdmin) {
            logoutAdmin(true, 'Host restarted — switched to Guest Mode');
            return;
          }
          activeServerSessionId = d.sessionId;
        }

        // Sync roster & party indicators
        latestPresence = Array.isArray(d.guestPresence) ? d.guestPresence : [];
        const rcEl = document.getElementById('rosterCountLabel');
        if (rcEl) rcEl.innerText = String(latestPresence.length);
        if (document.getElementById('rosterModal')?.classList.contains('open')) {
          renderRosterModal();
        }
        const comboEl = document.getElementById('partyComboBadge');
        if (comboEl) {
          comboEl.innerText = (d.reactionCombo && d.reactionCombo >= 3) ? ('🔥 ' + d.reactionCombo + 'x HYPE!') : 'Ready';
        }
        const crEl = document.getElementById('crowdRatingLiveText');
        if (crEl && d.crowdRating) {
          crEl.innerText = d.crowdRating.count > 0
            ? ('⭐ ' + d.crowdRating.average.toFixed(1) + '/5 (' + d.crowdRating.count + ' votes)')
            : 'No votes yet';
        }
        const songKey = (d.currentNumber || 0) + '|' + (d.currentSong || '');
        if (songKey !== lastRatedSongKey) {
          lastRatedSongKey = songKey;
          hasRatedCurrentSong = false;
          myBattleVote = 0;
          document.querySelectorAll('.btn-star').forEach(btn => btn.classList.remove('active-star'));
          const fb = document.getElementById('judgeFeedback');
          if (fb) fb.innerText = 'Tap 1-5 stars to rate the current singer!';
        }

        // Active Party Dare Banner
        const dareEl = document.getElementById('activeDareBanner');
        if (dareEl) {
          if (d.activeDare) {
            dareEl.style.display = 'block';
            dareEl.innerText = '🎯 DARE ' + d.activeDare.targetScore + '+ PTS • ' + d.activeDare.title + ' — ' + (d.activeDare.penalty || d.activeDare.penaltyDesc || '');
          } else {
            dareEl.style.display = 'none';
          }
        }

        // Live Crowd Duet Battle Hype Deck
        const battleDeck = document.getElementById('battleHypeDeck');
        if (battleDeck) {
          if (d.isBattle) {
            battleDeck.style.display = 'block';
            const p1 = d.battleP1 || 'Player 1';
            const p2 = d.battleP2 || 'Player 2';
            const v1 = d.battleVotes1 || 0;
            const v2 = d.battleVotes2 || 0;
            document.getElementById('battleP1Status').innerText = p1 + ': ' + (d.duetPlayer1Score || 0) + ' pts';
            document.getElementById('battleP2Status').innerText = p2 + ': ' + (d.duetPlayer2Score || 0) + ' pts';
            const b1 = document.getElementById('btnVoteP1');
            const b2 = document.getElementById('btnVoteP2');
            b1.innerText = 'VOTE ' + p1 + ' (' + v1 + ')';
            b2.innerText = 'VOTE ' + p2 + ' (' + v2 + ')';
            b1.classList.toggle('voted', myBattleVote === 1);
            b2.classList.toggle('voted', myBattleVote === 2);
          } else {
            battleDeck.style.display = 'none';
          }
        }

        const prBadge = document.getElementById('partyRouletteBadge');
        if (prBadge && d.rouletteMode) {
          prBadge.innerText = String(d.rouletteMode).toUpperCase();
        }

        // Header Mini Now Playing Bar
        if (d.currentSong) {
          document.getElementById('nowPlayingTitle').innerText = d.currentSong;
          const kStr = d.currentKey ? ' [Key ' + (d.currentKey > 0 ? '+' : '') + d.currentKey + ']' : '';
          const tStr = d.currentTempo ? ' [Tem ' + (d.currentTempo > 0 ? '+' : '') + (d.currentTempo * 2) + '%]' : '';
          const vPct = Math.round((d.volume || 0) * 100);
          const vStr = d.isMuted ? ' [MUTED]' : ' [Vol ' + vPct + '%]';
          const singerStr = d.currentSinger ? ('🎤 ' + d.currentSinger + ' • ') : '';
          document.getElementById('nowPlayingArtist').innerText = singerStr + (d.currentArtist || 'Playing') + kStr + tStr + vStr;
        } else {
          document.getElementById('nowPlayingTitle').innerText = 'SELECT A SONG';
          document.getElementById('nowPlayingArtist').innerText = 'Host: Standby';
        }

        // Deck Melody Guide, Mute & Coin Mode
        const gMode = d.melodyGuideMode || (d.isMelodyMuted ? 'OFF' : 'AUTO');
        const melBtn = document.getElementById('btnMelodyRemote');
        if (melBtn) {
          melBtn.innerText = '🎵 Guide: ' + gMode;
          melBtn.style.color = (gMode === 'OFF') ? 'var(--accent-gold)' : 'var(--accent-blue)';
          melBtn.style.borderColor = (gMode === 'OFF') ? 'var(--accent-gold)' : 'var(--accent-blue)';
        }

        const muteBtn = document.getElementById('btnMuteRemote');
        if (muteBtn) {
          muteBtn.innerText = d.isMuted ? '🔇 MUTED' : '🔊 MUTE';
          muteBtn.style.color = d.isMuted ? 'var(--accent-red)' : 'var(--accent-blue)';
          muteBtn.style.borderColor = d.isMuted ? 'var(--accent-red)' : 'var(--accent-blue)';
        }

        const synthEngine = (d.synthEngine || 'RUSTYSYNTH').toUpperCase();
        const bassAvail = !!d.isBassMidiAvailable;
        const usingBass = !!d.isUsingBassMidi;
        const synthLabel = usingBass
          ? '🎛️ Synth: BASSMIDI HD'
          : (synthEngine === 'BASSMIDI' && !bassAvail)
            ? '🎛️ Synth: BASS (No DLL — Fallback)'
            : '🎛️ Synth: ' + synthEngine;
        const synthColor = usingBass ? 'var(--accent-green)' : (synthEngine === 'BASSMIDI' ? 'var(--accent-gold)' : 'var(--accent-blue)');
        ['btnSynthEngineRemote', 'btnAdminModalSynth'].forEach(btnId => {
          const sb = document.getElementById(btnId);
          if (sb) {
            sb.innerText = synthLabel;
            sb.style.color = synthColor;
            sb.style.borderColor = synthColor;
          }
        });

        const coinEl = document.getElementById('coinStatusPill');
        if (coinEl) {
          if (d.isCoinMode) {
            coinEl.innerText = '🪙 ' + (d.coinCredits || 0);
            coinEl.style.borderColor = (d.coinCredits > 0) ? 'var(--accent-gold)' : 'var(--accent-red)';
            coinEl.style.color = (d.coinCredits > 0) ? 'var(--accent-gold)' : 'var(--accent-red)';
          } else {
            coinEl.innerText = '🪙 Free';
            coinEl.style.borderColor = 'var(--accent-green)';
            coinEl.style.color = 'var(--accent-green)';
          }
        }

        if (d.durationMs > 0) {
          const pct = Math.min(100, Math.max(0, Math.round((d.currentPositionMs / d.durationMs) * 100)));
          document.getElementById('nowProgress').style.width = pct + '%';
        } else {
          document.getElementById('nowProgress').style.width = '0%';
        }

        // Queue Badge & Sync
        currentQueue = d.queuedSongs || [];
        const badge = document.getElementById('queueBadge');
        if (currentQueue.length > 0) {
          badge.innerText = currentQueue.length;
          badge.style.display = 'block';
        } else {
          badge.style.display = 'none';
        }
        if (document.getElementById('tab-queue').classList.contains('active')) {
          renderQueue();
        }

        // Teleprompter
        const t1 = d.activeLine || (d.isPlaying ? '♪ ♪ ♪' : '♪ SELECT A SONG ♪');
        const t2 = d.nextLine || '';
        const baseEl = document.getElementById('teleBase');
        const sweptEl = document.getElementById('teleSwept');
        if (baseEl && baseEl.innerText !== t1) {
          baseEl.innerText = t1;
          if (sweptEl) sweptEl.innerText = t1;
          fitTeleLine();
        } else if (sweptEl && sweptEl.innerText !== t1) {
          sweptEl.innerText = t1;
        }
        document.getElementById('teleLine2').innerText = t2;
        const sweepPct = Math.round((d.sweepProgress || 0) * 100);
        if (sweptEl) sweptEl.style.width = sweepPct + '%';

        const tcdBox = document.getElementById('teleCountdown');
        const cd = d.countdownRemaining || 0;
        if (cd > 0) {
          tcdBox.style.display = 'flex';
          for (let i = 1; i <= 4; i++) {
            const ball = document.getElementById('tcd' + i);
            if (ball) ball.className = (i === cd) ? 'tele-ball active' : 'tele-ball';
          }
        } else {
          tcdBox.style.display = 'none';
        }
      } catch(e) {}
    }

    async function runStatusPollLoop() {
      await updateStatus();
      setTimeout(runStatusPollLoop, 220);
    }

    window.addEventListener('resize', fitTeleLine);
    initAdminMode();
    onSearch();
    runStatusPollLoop(); // Sequential polling prevents socket queue saturation over Wi-Fi
  </script>
</body>
</html>
""".trimIndent()
    }

    fun buildStageHtml(): String {
        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>BosSingKaraokePC Stage View</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body { background: #000; overflow: hidden; width: 100vw; height: 100vh; font-family: "Segoe UI", sans-serif; color: #FFF; }
    #bgv { position: absolute; width: 100%; height: 100%; object-fit: cover; z-index: 1; filter: brightness(0.7); }
    .stage-overlay { position: absolute; top: 0; left: 0; width: 100%; height: 100%; z-index: 10; display: flex; flex-direction: column; justify-content: space-between; padding: 28px 48px 66px 48px; pointer-events: none; }
    .marquee-pill { align-self: center; background: rgba(0,0,0,0.75); border: 2px solid #00BFFF; border-radius: 30px; padding: 8px 32px; color: #FFF; font-size: 1.25rem; font-weight: 700; box-shadow: 0 4px 20px rgba(0,191,255,0.4); }
    .intro-banner { position: absolute; top: 72px; left: 50%; transform: translateX(-50%); z-index: 15; background: linear-gradient(180deg, rgba(31,15,8,0.94), rgba(15,23,42,0.94)); border: 1.6px solid #FFD700; border-radius: 14px; padding: 8px 18px; text-align: center; box-shadow: 0 0 20px rgba(255,215,0,0.4); display: none; min-width: 240px; max-width: min(440px, 78vw); }
    .intro-badge { display: inline-block; background: linear-gradient(90deg, #FF9100, #FFD700); color: #080B12; font-size: 0.68rem; font-weight: 900; padding: 2px 9px; border-radius: 999px; letter-spacing: 0.8px; margin-bottom: 3px; }
    .intro-singer { font-size: 1.25rem; font-weight: 900; color: #FFD700; margin-bottom: 1px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .intro-song { font-size: 0.86rem; font-weight: 600; color: #E8EDF5; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .upnext-banner { position: absolute; top: 84px; left: 50%; transform: translateX(-50%); z-index: 14; background: rgba(11,19,38,0.92); border: 2px solid #00E5FF; border-radius: 999px; padding: 8px 20px; display: none; align-items: center; gap: 10px; box-shadow: 0 0 20px rgba(0,229,255,0.4); max-width: 85vw; }
    .upnext-badge { background: linear-gradient(90deg, #FFD700, #FF9100); color: #0B101C; font-size: 0.78rem; font-weight: 900; padding: 3px 10px; border-radius: 999px; }
    .upnext-text { font-size: 1rem; font-weight: 700; color: #FFF; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .upnext-cta { font-size: 0.78rem; font-weight: 800; color: #00E676; border: 1px solid rgba(0,230,118,0.6); border-radius: 999px; padding: 2px 9px; }
    .countdown-box { align-self: center; display: flex; gap: 18px; margin-top: 20px; }
    .countdown-ball { width: 64px; height: 64px; border-radius: 50%; background: #162035; color: #FFF; font-size: 1.8rem; font-weight: 900; display: flex; align-items: center; justify-content: center; border: 3px solid #23304A; transition: 0.2s; }
    .countdown-ball.active { background: #FFD700; color: #080B12; border-color: #FFF; transform: scale(1.18); box-shadow: 0 0 24px #FFD700; }
    .lyrics-container { width: 100%; text-align: center; margin-bottom: 32px; }
    .lyric-line-1 { font-size: 3.2rem; font-weight: 900; position: relative; display: inline-block; color: #00BFFF; text-shadow: -3px -3px 0 #000, 3px -3px 0 #000, -3px 3px 0 #000, 3px 3px 0 #000; letter-spacing: 1px; }
    .lyric-swept { position: absolute; top: 0; left: 0; color: #FFD700; overflow: hidden; white-space: nowrap; width: 0%; text-shadow: -3px -3px 0 #442200, 3px -3px 0 #442200, -3px 3px 0 #442200, 3px 3px 0 #442200; }
    .lyric-line-2 { font-size: 2.1rem; font-weight: 700; color: #CFD8DC; margin-top: 14px; text-shadow: -2px -2px 0 #000, 2px -2px 0 #000, -2px 2px 0 #000, 2px 2px 0 #000; }
    .score-card { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); z-index: 25; background: rgba(8, 11, 18, 0.92); border: 3px solid #FFD700; border-radius: 28px; padding: 36px 64px; text-align: center; box-shadow: 0 0 40px rgba(255,215,0,0.6); display: none; }
    .score-title { color: #00BFFF; font-size: 1.6rem; font-weight: 800; margin-bottom: 8px; letter-spacing: 2px; }
    .score-digits { font-family: "Courier New", monospace; font-size: 6.5rem; font-weight: 900; color: #FFD700; text-shadow: 0 0 30px #FFD700; margin: 4px 0; }
    .score-stars { color: #00F5A0; font-size: 2.4rem; margin-bottom: 12px; }
    .score-greet { color: #FFF; font-size: 1.5rem; font-weight: 700; }
    .score-crowd-pill { margin-top: 14px; display: none; background: rgba(255,215,0,0.12); border: 1.5px solid #FFD700; border-radius: 999px; padding: 6px 18px; color: #FFD700; font-size: 1rem; font-weight: 800; }
    .reaction-layer { position: absolute; inset: 0; z-index: 18; pointer-events: none; overflow: hidden; }
    .reaction-particle { position: absolute; bottom: 14%; text-align: center; animation: floatReaction 2.5s linear forwards; }
    .reaction-emoji { font-size: 2.6rem; filter: drop-shadow(0 0 10px rgba(0,245,160,0.6)); }
    .reaction-sender { margin-top: 2px; background: rgba(14,20,36,0.88); border: 1px solid #00BFFF; border-radius: 10px; padding: 2px 8px; font-size: 0.72rem; font-weight: 700; color: #00F5A0; white-space: nowrap; }
    @keyframes floatReaction {
      0% { transform: translateY(0) scale(0.5); opacity: 0; }
      15% { transform: translateY(-60px) scale(1.2); opacity: 1; }
      75% { transform: translateY(-340px) scale(1.0); opacity: 1; }
      100% { transform: translateY(-480px) scale(1.15); opacity: 0; }
    }
    .combo-badge { position: absolute; right: 28px; bottom: 72px; z-index: 20; display: none; align-items: center; gap: 6px; padding: 8px 16px; border-radius: 16px; border: 1.5px solid #FFF; background: linear-gradient(90deg, #D50000, #FF6D00, #FFD600); color: #FFF; font-size: 1rem; font-weight: 900; box-shadow: 0 0 18px rgba(255,145,0,0.7); }
    .stage-dare-badge { position: absolute; top: 82px; left: 50%; transform: translateX(-50%); z-index: 16; display: none; align-items: center; gap: 10px; background: rgba(34,10,16,0.92); border: 2px solid #FF5252; border-radius: 999px; padding: 6px 18px; color: #FFE5E5; font-size: 0.9rem; font-weight: 800; box-shadow: 0 0 16px rgba(255,82,82,0.45); max-width: 82vw; }
    .stage-battle-bar { position: absolute; top: 128px; left: 50%; transform: translateX(-50%); z-index: 15; display: none; flex-direction: column; gap: 5px; width: min(640px, 86vw); background: rgba(13,19,34,0.90); border: 1.5px solid #283750; border-radius: 12px; padding: 8px 14px; }
    .stage-battle-row { display: flex; justify-content: space-between; align-items: center; font-size: 0.88rem; font-weight: 800; }
    .stage-battle-tracks { display: flex; align-items: center; gap: 8px; }
    .stage-battle-track { flex: 1; height: 10px; background: #161E2E; border-radius: 6px; overflow: hidden; }
    .stage-battle-fill-p1 { height: 100%; background: linear-gradient(90deg, #00B4D8, #00F5FF); width: 2%; }
    .stage-battle-fill-p2 { height: 100%; background: linear-gradient(90deg, #FF5252, #FF1744); width: 2%; margin-left: auto; }
    .score-battle-match { margin-top: 12px; display: none; background: rgba(16,24,42,0.92); border: 1.5px solid #FF9100; border-radius: 14px; padding: 10px 16px; font-size: 0.96rem; }
    .score-dare-verdict { margin-top: 10px; display: none; border-radius: 12px; padding: 8px 14px; font-size: 0.92rem; font-weight: 800; }
    .greeting-bar { position: absolute; left: 32px; right: 32px; bottom: 14px; z-index: 22; height: 44px; display: none; align-items: center; gap: 12px; padding: 0 14px; border-radius: 22px; background: rgba(15,23,42,0.94); border: 2px solid #FFD700; box-shadow: 0 0 18px rgba(255,215,0,0.4); overflow: hidden; }
    .greeting-badge { flex-shrink: 0; background: linear-gradient(90deg, #FFB300, #FF6D00); color: #080B12; font-size: 0.78rem; font-weight: 900; padding: 4px 10px; border-radius: 10px; letter-spacing: 0.8px; }
    .greeting-track { flex: 1; overflow: hidden; white-space: nowrap; }
    .greeting-text { display: inline-block; padding-left: 100%; font-size: 1.05rem; font-weight: 700; color: #FFF; animation: marqueeScroll 8s linear infinite; }
    @keyframes marqueeScroll {
      0% { transform: translateX(0); }
      100% { transform: translateX(-100%); }
    }
  </style>
</head>
<body>
  <video id="bgv" autoplay loop muted playsinline src="/api/bgv"></video>

  <div class="stage-overlay">
    <div class="marquee-pill" id="marqueeText">BOS-SING ARCADIA KARAOKE</div>

    <div class="countdown-box" id="countdownBox" style="display:none;">
      <div class="countdown-ball" id="cd4">4</div>
      <div class="countdown-ball" id="cd3">3</div>
      <div class="countdown-ball" id="cd2">2</div>
      <div class="countdown-ball" id="cd1">1</div>
    </div>

    <div class="lyrics-container">
      <div>
        <div class="lyric-line-1" id="line1">
          <span id="line1Base">SELECT A SONG</span>
          <span class="lyric-swept" id="line1Swept">SELECT A SONG</span>
        </div>
      </div>
      <div class="lyric-line-2" id="line2"></div>
    </div>
  </div>

  <div class="intro-banner" id="introBanner">
    <div class="intro-badge">NEXT ON STAGE</div>
    <div class="intro-singer" id="introSinger">NOW SINGING</div>
    <div class="intro-song" id="introSong"></div>
  </div>

  <div class="upnext-banner" id="upNextBanner">
    <span class="upnext-badge">UP NEXT</span>
    <span class="upnext-text" id="upNextText"></span>
    <span class="upnext-cta">Grab the mic!</span>
  </div>

  <div class="stage-dare-badge" id="stageDareBadge"></div>
  <div class="stage-battle-bar" id="stageBattleBar">
    <div class="stage-battle-row">
      <span style="color:#00F5FF;" id="stageBattleP1Label">Player 1</span>
      <span style="color:#FFD700; font-size:0.78rem;" id="stageBattleVotesLabel">VOTES: 0 vs 0</span>
      <span style="color:#FF5252;" id="stageBattleP2Label">Player 2</span>
    </div>
    <div class="stage-battle-tracks">
      <div class="stage-battle-track"><div class="stage-battle-fill-p1" id="stageBattleP1Fill"></div></div>
      <span style="color:#FFD700; font-weight:900; font-size:0.78rem;">VS</span>
      <div class="stage-battle-track"><div class="stage-battle-fill-p2" id="stageBattleP2Fill"></div></div>
    </div>
  </div>

  <div class="reaction-layer" id="reactionLayer"></div>
  <div class="combo-badge" id="comboBadge">0x HYPE!</div>

  <div class="greeting-bar" id="greetingBar">
    <div class="greeting-badge" id="greetingBadge">GREETING</div>
    <div class="greeting-track"><span class="greeting-text" id="greetingText"></span></div>
  </div>

  <div class="score-card" id="scoreCard">
    <div class="score-title">* BOS-SING ARCADIA SCORE *</div>
    <div class="score-digits" id="scoreVal">98</div>
    <div class="score-stars" id="scoreStars">★★★★★</div>
    <div class="score-greet" id="scoreGreet">WHAT A NICE VOICE!</div>
    <div class="score-battle-match" id="scoreBattleMatch"></div>
    <div class="score-dare-verdict" id="scoreDareVerdict"></div>
    <div class="score-crowd-pill" id="scoreCrowdRating"></div>
  </div>

  <script>
    const seenReactionIds = new Set();
    let lastGreetingId = '';

    function spawnReaction(r) {
      const layer = document.getElementById('reactionLayer');
      if (!layer) return;
      const el = document.createElement('div');
      el.className = 'reaction-particle';
      const xPct = Math.max(58, Math.min(90, Math.round((r.startXFraction || 0.78) * 100)));
      el.style.left = xPct + '%';
      const emojiDiv = document.createElement('div');
      emojiDiv.className = 'reaction-emoji';
      emojiDiv.innerText = r.emoji || r.label || '*';
      el.appendChild(emojiDiv);
      if (r.senderName) {
        const nameDiv = document.createElement('div');
        nameDiv.className = 'reaction-sender';
        nameDiv.innerText = r.senderName;
        el.appendChild(nameDiv);
      }
      layer.appendChild(el);
      setTimeout(() => el.remove(), 2600);
    }

    async function poll() {
      try {
        const res = await fetch('/api/status');
        const d = await res.json();

        // Marquee
        if (d.currentSong && d.currentSong !== 'SELECT A SONG') {
          const num = String(d.currentNumber).padStart(6, '0');
          const singerSuffix = d.currentSinger ? (' [' + d.currentSinger + ']') : '';
          document.getElementById('marqueeText').innerText = '[' + num + '] ' + d.currentSong + ' - ' + d.currentArtist + singerSuffix;
        } else {
          document.getElementById('marqueeText').innerText = 'BOS-SING ARCADIA KARAOKE';
        }

        // Stage Intro Banner
        const introEl = document.getElementById('introBanner');
        if (d.isIntroVisible && d.currentSong && d.currentSong !== 'SELECT A SONG') {
          introEl.style.display = 'block';
          document.getElementById('introSinger').innerText = d.currentSinger || 'NOW SINGING';
          document.getElementById('introSong').innerText = d.currentSong + (d.currentArtist ? (' - ' + d.currentArtist) : '');
        } else {
          introEl.style.display = 'none';
        }

        // Up Next Alert Banner
        const upEl = document.getElementById('upNextBanner');
        if (d.isUpNextVisible && d.upNext) {
          upEl.style.display = 'flex';
          const sName = d.upNext.singerName ? (d.upNext.singerName + ' - ') : '';
          document.getElementById('upNextText').innerText = sName + "'" + d.upNext.title + "'";
        } else {
          upEl.style.display = 'none';
        }

        // Live Reactions + Combo
        if (Array.isArray(d.liveReactions)) {
          d.liveReactions.forEach(r => {
            if (r.id && !seenReactionIds.has(r.id)) {
              seenReactionIds.add(r.id);
              spawnReaction(r);
            }
          });
          if (seenReactionIds.size > 150) seenReactionIds.clear();
        }
        const comboEl = document.getElementById('comboBadge');
        if ((d.reactionCombo || 0) >= 3) {
          comboEl.style.display = 'flex';
          comboEl.innerText = d.reactionCombo + 'x HYPE!';
        } else {
          comboEl.style.display = 'none';
        }

        // TV Greeting Marquee
        const gBar = document.getElementById('greetingBar');
        if (d.currentGreeting) {
          gBar.style.display = 'flex';
          if (d.currentGreeting.id !== lastGreetingId) {
            lastGreetingId = d.currentGreeting.id;
            const gSender = d.currentGreeting.senderName ? (' -- from ' + d.currentGreeting.senderName) : '';
            document.getElementById('greetingBadge').innerText = d.currentGreeting.type === 'CHECK_IN' ? 'WELCOME' : 'GREETING';
            document.getElementById('greetingText').innerText = d.currentGreeting.message + gSender;
          }
        } else {
          gBar.style.display = 'none';
          lastGreetingId = '';
        }

        // Countdown
        const cdBox = document.getElementById('countdownBox');
        if (d.countdownRemaining > 0 && !d.isScoreVisible) {
          cdBox.style.display = 'flex';
          [1,2,3,4].forEach(n => {
            const el = document.getElementById('cd' + n);
            el.className = (n === d.countdownRemaining) ? 'countdown-ball active' : 'countdown-ball';
          });
        } else {
          cdBox.style.display = 'none';
        }

        // Lyrics
        if (!d.isScoreVisible) {
          const l1 = d.activeLine || (d.isPlaying ? '♪ ♪ ♪' : 'SELECT A SONG TO SING');
          const l2 = d.nextLine || '';
          document.getElementById('line1Base').innerText = l1;
          document.getElementById('line1Swept').innerText = l1;
          document.getElementById('line2').innerText = l2;
          const sweepPct = Math.round((d.sweepProgress || 0) * 100);
          document.getElementById('line1Swept').style.width = sweepPct + '%';
        }

        // Active Party Dare Badge & Live Duet Battle Bar
        const sdBadge = document.getElementById('stageDareBadge');
        if (d.activeDare && !d.isScoreVisible) {
          sdBadge.style.display = 'flex';
          sdBadge.innerText = '[TARGET ' + d.activeDare.targetScore + '+ PTS] ' + d.activeDare.title + ' - Penalty: ' + (d.activeDare.penalty || d.activeDare.penaltyDesc || '');
        } else {
          sdBadge.style.display = 'none';
        }

        const sbBar = document.getElementById('stageBattleBar');
        if (d.isBattle && !d.isScoreVisible) {
          sbBar.style.display = 'flex';
          const p1 = d.battleP1 || 'Player 1';
          const p2 = d.battleP2 || 'Player 2';
          const s1 = d.duetPlayer1Score || 0;
          const s2 = d.duetPlayer2Score || 0;
          document.getElementById('stageBattleP1Label').innerText = p1 + ' | ' + s1;
          document.getElementById('stageBattleP2Label').innerText = s2 + ' | ' + p2;
          document.getElementById('stageBattleVotesLabel').innerText = 'CROWD VOTES: ' + (d.battleVotes1 || 0) + ' vs ' + (d.battleVotes2 || 0);
          document.getElementById('stageBattleP1Fill').style.width = Math.max(2, Math.min(100, s1)) + '%';
          document.getElementById('stageBattleP2Fill').style.width = Math.max(2, Math.min(100, s2)) + '%';
        } else {
          sbBar.style.display = 'none';
        }

        // Score Card + Battle Match Breakdown + Dare Verdict + Crowd Rating
        const sc = document.getElementById('scoreCard');
        if (d.isScoreVisible && d.scoreResult) {
          sc.style.display = 'block';
          document.getElementById('scoreVal').innerText = d.scoreResult.score;
          document.getElementById('scoreStars').innerText = '★'.repeat(d.scoreResult.trophyCount || 5);
          document.getElementById('scoreGreet').innerText = d.scoreResult.greeting;

          const bmEl = document.getElementById('scoreBattleMatch');
          const bm = d.scoreResult.battleMatch;
          if (bm) {
            bmEl.style.display = 'block';
            const winBanner = bm.winnerIndex === 0 ? 'DRAW MATCH!' : ('WINNER: ' + bm.winnerName);
            bmEl.innerHTML = '<div style="color:#FFD700;font-weight:900;margin-bottom:4px;">' + winBanner + '</div>' +
              '<div><span style="color:#00F5FF;font-weight:800;">' + bm.singer1 + ': ' + bm.score1 + ' pts</span> (base ' + bm.baseScore1 + ' +' + bm.bonus1 + ', ' + bm.votes1 + ' votes) &nbsp;VS&nbsp; ' +
              '<span style="color:#FF5252;font-weight:800;">' + bm.singer2 + ': ' + bm.score2 + ' pts</span> (base ' + bm.baseScore2 + ' +' + bm.bonus2 + ', ' + bm.votes2 + ' votes)</div>';
          } else {
            bmEl.style.display = 'none';
          }

          const dvEl = document.getElementById('scoreDareVerdict');
          const dv = d.scoreResult.dareEvaluation;
          if (dv) {
            dvEl.style.display = 'block';
            dvEl.style.background = dv.passed ? 'rgba(0,230,118,0.16)' : 'rgba(255,82,82,0.18)';
            dvEl.style.border = dv.passed ? '1.5px solid #00E676' : '1.5px solid #FF5252';
            dvEl.style.color = dv.passed ? '#A7F3D0' : '#FFB4B4';
            dvEl.innerText = dv.verdictTitle + ' — ' + dv.verdictDetail;
          } else {
            dvEl.style.display = 'none';
          }

          const crowdEl = document.getElementById('scoreCrowdRating');
          if (d.crowdRating && d.crowdRating.count > 0) {
            crowdEl.style.display = 'inline-block';
            const praise = d.crowdRating.praise ? (' - ' + d.crowdRating.praise) : '';
            crowdEl.innerText = 'CROWD RATING: ' + Number(d.crowdRating.average).toFixed(1) + ' / 5.0 (' + d.crowdRating.count + ' votes)' + praise;
          } else {
            crowdEl.style.display = 'none';
          }
        } else {
          sc.style.display = 'none';
        }
      } catch(e) {}
    }
    async function runStagePollLoop() {
      await poll();
      setTimeout(runStagePollLoop, 70);
    }
    runStagePollLoop(); // Sequential stage lyric polling without overlapping socket pileups
    window.addEventListener('click', () => {
      const v = document.getElementById('bgv');
      if (v) v.play().catch(()=>{});
    });
  </script>
</body>
</html>
""".trimIndent()
    }
}
