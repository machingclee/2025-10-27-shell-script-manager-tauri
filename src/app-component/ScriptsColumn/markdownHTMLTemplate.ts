import { escapeHtml } from "@/lib/inlineLatex";

export default function markdownHTMLTemplate(props: {
    scriptName: string;
    titleHtml?: string;
    bodyHtml: string;
    useMathFont?: boolean;
}) {
    const { bodyHtml, scriptName, titleHtml, useMathFont = false } = props;
    const escapedScriptName = escapeHtml(scriptName);
    const renderedTitleHtml = titleHtml ?? escapedScriptName;
    const mathFontLink = useMathFont
        ? `\n  <link rel="stylesheet" href="https://cdn.jsdelivr.net/gh/dreampulse/computer-modern-web-font@master/font/Serif/cmun-serif.css" />`
        : "";
    const mathFontCss = useMathFont
        ? `\n    #md-content-inner { font-family: "Computer Modern Serif", "Latin Modern Roman", Georgia, "Times New Roman", "PingFang TC", "Hiragino Sans", serif; }\n    #md-content-inner code:not(pre code) { font-size: 0.78em; }\n    #md-content-inner pre code, #md-content-inner pre code.hljs { font-size: 0.82em; }`
        : "";
    return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <base target="_blank" />
  <title>${escapedScriptName}</title>
  <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/highlight.js/11.9.0/styles/github.min.css" />${mathFontLink}
  <style>
    html, body { height: 100%; }
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; margin: 0; background: #ffffff; color: #1f2328; line-height: 1.7; overflow: hidden; }
    #page { display: flex; flex-direction: row; height: 100%; min-height: 0; overflow: hidden; }
    #md-content { flex: 1; min-width: 0; height: 100%; overflow-y: auto; }
    #md-content-inner { max-width: 860px; margin: 40px auto; padding: 0 24px; }${mathFontCss}
    #toc-sidebar { flex-shrink: 0; width: 320px; height: 100%; display: none; flex-direction: column; background: #ffffff; border-right: 1px solid rgba(0,0,0,0.10); overflow: hidden; }
    #toc-sidebar.toc-open, #toc-sidebar.toc-collapsed { display: flex; }
    #toc-sidebar-head { display: flex; align-items: center; gap: 6px; padding: 6px 8px; flex-shrink: 0; border-bottom: 1px solid rgba(0,0,0,0.08); cursor: pointer; }
    #toc-sidebar.toc-collapsed { width: auto !important; height: auto; align-self: flex-start; background: transparent; border-right: none; }
    #toc-sidebar.toc-collapsed #toc-sidebar-head { border-bottom: none; }
    #toc-sidebar-head:hover { background: rgba(150,150,150,0.40); }
    #toc-sidebar-toggle { display: flex; background: transparent; border: none; padding: 2px 4px; line-height: 1; color: rgb(50,50,50); pointer-events: none; }
    #toc-sidebar-title { font-weight: 600; opacity: 0.6; font-size: 0.75em; text-transform: uppercase; letter-spacing: 0.05em; }
    #toc-sidebar-body { position: relative; flex: 1; min-height: 0; }
    #toc-sidebar-scroll { height: 100%; overflow-y: auto; overflow-x: hidden; scrollbar-width: none; padding: 8px 12px 10px; }
    #toc-sidebar-scroll::-webkit-scrollbar { display: none; }
    #toc-sidebar-thumb { position: absolute; right: 2px; width: 6px; border-radius: 3px; background: rgba(0,0,0,0.22); }
    #toc-sidebar ul { margin: 0; padding: 0; list-style: none; }
    #toc-sidebar li.toc-active { background: rgba(37,99,235,0.10); border-radius: 4px; }
    #toc-sidebar li.toc-active > a { font-weight: 600; }
    #toc-sidebar-resize { position: absolute; top: 0; right: 0; bottom: 0; width: 6px; cursor: col-resize; }
    #toc-sidebar-resize:hover { background: rgba(0,0,0,0.12); }
    h1, h2, h3, h4, h5, h6 { line-height: 1.35; }
    h1 { font-size: 2em; font-weight: 700; border-bottom: 1px solid #d0d7de; padding-bottom: 0.3em; margin-top: 0.67em; margin-bottom: 0.67em; }
    .title-name-tag { display: inline-flex; align-items: center; vertical-align: middle; position: relative; top: -0.08em; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; font-size: 0.6em; font-weight: 600; line-height: 1.3; padding: 0.16em 0.45em; margin-right: 0.45em; border-radius: 0.25em; background-color: #e5e7eb; color: #374151; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
    h2 { font-size: 1.75em; font-weight: 700; border-bottom: 1px solid #d0d7de; padding-bottom: 0.2em; margin-top: 0.75em; margin-bottom: 0.5em; }
    h3 { font-size: 1.5em; font-weight: 600; margin-top: 0.75em; margin-bottom: 0.5em; }
    h4 { font-size: 1.25em; font-weight: 600; margin-top: 0.5em; margin-bottom: 0.5em; }
    h5 { font-size: 1.1em; font-weight: 600; margin-top: 0.5em; margin-bottom: 0.5em; }
    h6 { font-size: 1em; font-weight: 600; margin-top: 0.5em; margin-bottom: 0.5em; }
    p { margin-top: 0.5em; margin-bottom: 0.5em; }
    a { color: #0969da; text-decoration: underline; }
    ul, ol { padding-left: 2em; margin-top: 0.5em; margin-bottom: 0.5em; }
    ul { list-style-type: disc; }
    ol { list-style-type: decimal; }
    li { display: list-item; padding-left: 0.5em; line-height: 1.4; }
    ul.contains-task-list { padding-left: 2em; }
    li.task-list-item { list-style: none; padding-left: 0; }
    li.task-list-item > p { display: block; margin-top: 0.5em; margin-bottom: 0.5em; }
    input[type="checkbox"] {
      appearance: none; -webkit-appearance: none;
      width: 16px; height: 16px;
      margin-top: -2px; margin-right: -1.5em; margin-left: 0;
      cursor: pointer;
      border: 2px solid #999; border-radius: 3px;
      background-color: transparent;
      position: relative; left: -2em;
      display: inline-flex; align-items: center; justify-content: center;
      vertical-align: middle; flex-shrink: 0;
    }
    li:not(.task-list-item) { margin-left: -0.5em !important; }
    img { border-radius: 4px; }
    input[type="checkbox"]:checked,
    input[type="checkbox"][checked] { background-color: rgb(59,130,246); border-color: rgb(59,130,246); background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 16 16'%3E%3Cpath fill='white' d='M13.854 3.646a.5.5 0 0 1 0 .708l-7 7a.5.5 0 0 1-.708 0l-3.5-3.5a.5.5 0 1 1 .708-.708L6.5 10.293l6.646-6.647a.5.5 0 0 1 .708 0z'/%3E%3C/svg%3E"); background-repeat: no-repeat; background-position: center; background-size: 11px; }
    code, pre { font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace; }
    code:not(pre code) { background: #f6f8fa; border: 1px solid #d0d7de; padding: 2px 6px; border-radius: 4px; font-size: 0.82em; white-space: pre-wrap; word-break: break-word; }
    pre { background: #f6f8fa; border: 1px solid #d0d7de; border-radius: 6px; padding: 16px; overflow: auto; margin-top: 0.5em; margin-bottom: 0.5em; }
    details { margin-top: 0.5em; margin-bottom: 0.5em; }
    summary { cursor: pointer; user-select: none; }
    details[open] > summary { margin-bottom: 0.4em; }
    pre code, pre code.hljs { background: transparent; padding: 0; font-size: 0.85em; }
    .code-block { position: relative; margin-top: 0.5em; margin-bottom: 0.5em; }
    .code-block > pre { margin-top: 0; margin-bottom: 0; padding-right: 72px; }
    .code-copy-btn {
      position: absolute; top: 6px; right: 6px; z-index: 2;
      appearance: none; -webkit-appearance: none;
      border: 1px solid #d0d7de; background: rgba(255,255,255,0.92); color: #1f2328;
      border-radius: 4px; padding: 4px 6px; cursor: pointer;
      font: 500 11px/1 -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
    }
    .code-copy-btn:hover { background: #f3f4f6; }
    #code-ctx {
      position: fixed; z-index: 40; min-width: 196px;
      background: #fff; border: 1px solid #d0d7de; border-radius: 6px;
      box-shadow: 0 8px 24px rgba(0,0,0,0.12); padding: 4px;
    }
    #code-ctx button {
      display: block; width: 100%; text-align: left; background: transparent;
      border: none; border-radius: 4px; padding: 6px 10px; cursor: pointer;
      font: 13px/1.4 -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
      color: #1f2328;
    }
    #code-ctx button:hover { background: #f6f8fa; }
    #code-ctx .code-ctx-sep { border-top: 1px solid #d0d7de; margin: 4px 2px; }
    .code-copied-note {
      position: fixed; right: 16px; bottom: 16px; z-index: 50;
      background: #16a34a; color: #fff; border-radius: 6px; padding: 8px 12px;
      font: 13px/1.2 -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
    }
    blockquote { border-left: 4px solid #d0d7de; margin-left: 0; padding-left: 1em; color: #57606a; }
    table { border-collapse: collapse; width: 100%; margin-top: 0.5em; margin-bottom: 0.5em; }
    th, td { border: 1px solid #d0d7de; padding: 8px 12px; }
    th { background: #f6f8fa; font-weight: 600; }
    img { max-width: 100%; border-radius: 4px; }
    mjx-container { display: inline; }
    mjx-container[jax="SVG"] { direction: ltr; }
    mjx-container > svg { display: inline; vertical-align: baseline; overflow: visible; min-height: 1px; min-width: 1px; }
    mjx-container[display="true"] { display: block; text-align: center; margin: 1em 0; }
    mjx-container[jax="SVG"] path[data-c], mjx-container[jax="SVG"] use[data-c] { stroke-width: 3; }
    .cb-print {
      display: inline-flex; align-items: center; justify-content: center;
      width: 16px; height: 16px;
      margin-top: -2px; margin-right: -1.5em; margin-left: 0;
      border: 2px solid #999; border-radius: 3px;
      background-color: transparent;
      position: relative; left: -2em;
      vertical-align: middle; flex-shrink: 0; box-sizing: border-box;
      font-size: 11px; font-weight: 900; line-height: 1;
      color: transparent;
      -webkit-print-color-adjust: exact; print-color-adjust: exact;
    }
    .cb-print.cb-checked {
      border-color: rgb(59,130,246);
      background-color: rgb(59,130,246);
      color: white;
    }
    @media print {
      * {
        -webkit-print-color-adjust: exact !important;
        print-color-adjust: exact !important;
      }
      html, body { height: auto; overflow: visible; }
      #page { display: block; height: auto; overflow: visible; }
      #md-content { height: auto; overflow: visible; }
      #md-content-inner { max-width: none; margin: 0; padding: 0; }
      #toc-sidebar { display: none !important; }
      body { font-size: 12px; }
      pre { white-space: pre-wrap; word-break: break-word; overflow: visible; }
      .code-block > pre { padding-right: 16px; }
      tr, blockquote, img, mjx-container[display="true"] { break-inside: avoid; }
      h1, h2, h3, h4, h5, h6 { break-after: avoid; }
      .code-copy-btn, #code-ctx, .code-copied-note { display: none !important; }
      /* WebKit PDF printing inflates MathJax's stroke-width: 3 screen-hinting
         outline on glyph paths/uses, making all LaTeX math render bold.
         Adding an identity transform on inline SVGs also avoids WebKit's
         integer-pixel baseline snapping during PDF output. */
      mjx-container[jax="SVG"] path[data-c],
      mjx-container[jax="SVG"] use[data-c] {
        stroke: none !important;
        stroke-width: 0 !important;
      }
      mjx-container:not([display="true"]) > svg {
        transform: translateY(0);
      }
      input[type="checkbox"] {
        -webkit-print-color-adjust: exact !important;
        print-color-adjust: exact !important;
      }
    }
  </style>
</head>
<body>
  <div id="page">
    <aside id="toc-sidebar">
      <div id="toc-sidebar-head" role="button" title="Hide contents" aria-pressed="true" aria-label="Hide contents">
        <span id="toc-sidebar-toggle">
          <svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12h-8"/><path d="M21 6H8"/><path d="M21 18h-8"/><path d="M3 6v4c0 1.1.9 2 2 2h3"/><path d="M3 10v6c0 1.1.9 2 2 2h3"/></svg>
        </span>
        <span id="toc-sidebar-title">Contents</span>
      </div>
      <div id="toc-sidebar-body">
        <div id="toc-sidebar-scroll"></div>
        <div id="toc-sidebar-thumb" hidden></div>
        <div id="toc-sidebar-resize" title="Drag to resize"></div>
      </div>
    </aside>
    <main id="md-content">
      <div id="md-content-inner">
        <h1 style="margin-top:0">${renderedTitleHtml}</h1>
        ${bodyHtml}
      </div>
    </main>
  </div>
</body>
<script>
  document.querySelectorAll('img').forEach(function(img) {
    if (img.parentElement && img.parentElement.tagName !== 'A') {
      var a = document.createElement('a');
      a.href = img.src;
      a.target = '_blank';
      a.rel = 'noopener noreferrer';
      img.parentNode.insertBefore(a, img);
      a.appendChild(img);
    }
  });

  document.querySelectorAll('input[type="checkbox"]').forEach(function(cb) {
    if (cb.checked || cb.hasAttribute('checked')) {
      cb.style.backgroundColor = 'rgb(59,130,246)';
      cb.style.borderColor = 'rgb(59,130,246)';
    }
  });

  // Print-safe checkboxes: swap <input> for <span> before printing,
  // restore after. Unicode ✓ is plain text and always prints in Chrome PDF.
  var _printBacks = [];
  window.addEventListener('beforeprint', function() {
    _printBacks = [];
    document.querySelectorAll('input[type="checkbox"]').forEach(function(cb, i) {
      var isChecked = cb.checked || cb.hasAttribute('checked');
      var span = document.createElement('span');
      span.className = 'cb-print' + (isChecked ? ' cb-checked' : '');
      span.textContent = isChecked ? '\u2713' : '';
      span.dataset.printIdx = String(i);
      _printBacks.push({ node: cb, parent: cb.parentNode, next: cb.nextSibling });
      cb.parentNode.replaceChild(span, cb);
    });
  });
  window.addEventListener('afterprint', function() {
    document.querySelectorAll('span.cb-print').forEach(function(span) {
      var idx = parseInt(span.dataset.printIdx || '0', 10);
      var orig = _printBacks[idx];
      if (orig && orig.parent) {
        if (orig.next) { orig.parent.insertBefore(orig.node, orig.next); }
        else { orig.parent.appendChild(orig.node); }
        span.parentNode && span.parentNode.removeChild(span);
      }
    });
    _printBacks = [];
  });

  // Contents column sits beside the document, in the same row as the preview.
  // It appears once the document is scrolled, built from the document's own
  // headings so it does not depend on an inline [TOC] block.
  (function() {
    var sidebar = document.getElementById('toc-sidebar');
    var content = document.getElementById('md-content');
    var scroll = document.getElementById('toc-sidebar-scroll');
    var thumb = document.getElementById('toc-sidebar-thumb');
    var toggle = document.getElementById('toc-sidebar-head');
    var title = document.getElementById('toc-sidebar-title');
    var body = document.getElementById('toc-sidebar-body');
    var resize = document.getElementById('toc-sidebar-resize');
    if (!sidebar || !content || !scroll || !thumb || !toggle || !resize) return;

    var headingNodes = document.querySelectorAll('h1[id], h2[id], h3[id], h4[id], h5[id], h6[id]');
    var headings = [];
    for (var h = 0; h < headingNodes.length; h++) {
      if (headingNodes[h].closest('#toc-sidebar')) continue;
      headings.push(headingNodes[h]);
    }
    if (headings.length === 0) return;

    var minLevel = 6;
    for (var k = 0; k < headings.length; k++) {
      minLevel = Math.min(minLevel, parseInt(headings[k].tagName.charAt(1), 10));
    }
    var list = document.createElement('ul');
    for (var n = 0; n < headings.length; n++) {
      var heading = headings[n];
      var level = parseInt(heading.tagName.charAt(1), 10);
      var li = document.createElement('li');
      li.style.paddingLeft = ((level - minLevel) * 16) + 'px';
      li.style.lineHeight = '1.8';
      li.style.listStyle = 'none';
      li.style.marginLeft = '0';
      li.style.overflowWrap = 'anywhere';
      var link = document.createElement('a');
      link.href = '#' + heading.id;
      link.target = '_self';
      link.style.color = 'rgb(37,99,235)';
      link.style.textDecoration = 'none';
      link.style.fontSize = '0.9em';
      link.textContent = heading.textContent;
      li.appendChild(link);
      list.appendChild(li);
    }
    scroll.appendChild(list);

    var inline = document.querySelector('[data-inline-toc]');
    var enabled = true;
    var MIN_WIDTH = 140;
    var MAX_WIDTH = 480;

    function applyState() {
      // With an inline contents block, wait until its bottom edge has scrolled
      // past the top of the document pane. Otherwise show on any scroll.
      var containerTop = content.getBoundingClientRect().top;
      var scrolledOut = inline
        ? inline.getBoundingClientRect().bottom - containerTop < 0
        : content.scrollTop > 0;
      // A manual hide stays hidden. Scrolling the contents away must not open it.
      var show = scrolledOut && enabled;
      sidebar.classList.toggle('toc-open', show);
      sidebar.classList.toggle('toc-collapsed', scrolledOut && !enabled);
      if (body) body.hidden = !enabled;
      if (title) title.hidden = !enabled;
      toggle.title = enabled ? 'Hide contents' : 'Show contents';
      toggle.setAttribute('aria-label', toggle.title);
      toggle.setAttribute('aria-pressed', enabled ? 'true' : 'false');

      // The current section is the last heading within the lead distance of the
      // viewport top, so the highlight moves before the heading arrives.
      var ACTIVE_LEAD = 100;
      var activeId = null;
      for (var i = 0; i < headings.length; i++) {
        if (headings[i].getBoundingClientRect().top - containerTop <= ACTIVE_LEAD) activeId = headings[i].id;
        else break;
      }
      var previous = scroll.querySelector('li.toc-active');
      if (previous) previous.classList.remove('toc-active');
      if (activeId) {
        var links = scroll.querySelectorAll('a[href]');
        for (var j = 0; j < links.length; j++) {
          if (links[j].getAttribute('href') === '#' + activeId) {
            var item = links[j].parentElement;
            item.classList.add('toc-active');
            if (show && enabled) item.scrollIntoView({ block: 'nearest' });
            break;
          }
        }
      }
      if (show && enabled) updateThumb();
    }

    var THUMB_MIN = 24;
    function updateThumb() {
      var scrollable = scroll.scrollHeight - scroll.clientHeight;
      if (scrollable <= 1) { thumb.hidden = true; return; }
      var height = Math.max(THUMB_MIN, (scroll.clientHeight / scroll.scrollHeight) * scroll.clientHeight);
      var top = (scroll.scrollTop / scrollable) * (scroll.clientHeight - height);
      thumb.hidden = false;
      thumb.style.height = height + 'px';
      thumb.style.top = top + 'px';
    }

    scroll.addEventListener('scroll', updateThumb, { passive: true });
    content.addEventListener('scroll', applyState, { passive: true });
    // Scroll events are not delivered reliably in every browser that opens
    // these files, so poll the geometry directly. The update is idempotent.
    setInterval(applyState, 150);
    window.addEventListener('resize', applyState);
    toggle.addEventListener('click', function() { enabled = !enabled; applyState(); });

    var drag = null;
    thumb.addEventListener('mousedown', function(e) {
      e.preventDefault();
      var scrollable = scroll.scrollHeight - scroll.clientHeight;
      var track = scroll.clientHeight - thumb.offsetHeight;
      drag = { y: e.clientY, top: scroll.scrollTop, scrollable: scrollable, track: track };
    });
    window.addEventListener('mousemove', function(e) {
      if (!drag || drag.track <= 0) return;
      scroll.scrollTop = drag.top + ((e.clientY - drag.y) / drag.track) * drag.scrollable;
    });
    window.addEventListener('mouseup', function() { drag = null; });

    var resizing = null;
    resize.addEventListener('mousedown', function(e) {
      e.preventDefault();
      resizing = { x: e.clientX, width: sidebar.offsetWidth };
      document.body.style.cursor = 'col-resize';
      document.body.style.userSelect = 'none';
    });
    window.addEventListener('mousemove', function(e) {
      if (!resizing) return;
      var next = resizing.width + (e.clientX - resizing.x);
      next = Math.min(MAX_WIDTH, Math.max(MIN_WIDTH, Math.round(next)));
      sidebar.style.width = next + 'px';
      updateThumb();
    });
    window.addEventListener('mouseup', function() {
      if (!resizing) return;
      resizing = null;
      document.body.style.cursor = '';
      document.body.style.userSelect = '';
    });

    applyState();
  })();

  // Copy button on every fenced block. sh/bash blocks also get Execute actions,
  // which hand the command back to the app through its URL scheme.
  (function() {
    function isShellCode(code) {
      var classes = (code.className || "").split(/\\s+/);
      for (var i = 0; i < classes.length; i++) {
        var lang = classes[i].toLowerCase().replace(/^(language|lang)-/, "");
        if (lang === "sh" || lang === "bash") return true;
      }
      return false;
    }
    function blockText(code) {
      return (code.textContent || "").replace(/\\n$/, "");
    }
    function flashCopied(button) {
      if (button) {
        var prev = button.textContent;
        button.textContent = "Copied";
        setTimeout(function() { button.textContent = prev; }, 1500);
        return;
      }
      var note = document.createElement("div");
      note.className = "code-copied-note";
      note.textContent = "Copied";
      document.body.appendChild(note);
      setTimeout(function() { note.remove(); }, 1200);
    }
    function copyText(text, button) {
      function ok() { flashCopied(button); }
      function fallback() {
        var ta = document.createElement("textarea");
        ta.value = text;
        ta.setAttribute("readonly", "");
        ta.style.position = "fixed";
        ta.style.left = "-9999px";
        document.body.appendChild(ta);
        ta.select();
        try { document.execCommand("copy"); ok(); } catch (e) {}
        ta.remove();
      }
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(ok).catch(fallback);
      } else {
        fallback();
      }
    }
    function openShellLink(mode, text) {
      window.location.href = "tauri-shellscript-manager://exec?mode=" +
        encodeURIComponent(mode) + "&command=" + encodeURIComponent(text);
    }

    var menu = document.createElement("div");
    menu.id = "code-ctx";
    menu.hidden = true;
    document.body.appendChild(menu);
    function hideMenu() { menu.hidden = true; }
    function showMenu(x, y, text) {
      menu.innerHTML = "";
      function item(label, fn) {
        var b = document.createElement("button");
        b.type = "button";
        b.textContent = label;
        b.addEventListener("click", function(ev) {
          ev.preventDefault();
          ev.stopPropagation();
          hideMenu();
          fn();
        });
        menu.appendChild(b);
      }
      item("Copy", function() { copyText(text, null); });
      var sep = document.createElement("div");
      sep.className = "code-ctx-sep";
      menu.appendChild(sep);
      item("Execute", function() { openShellLink("run", text); });
      item("Execute in new shell", function() { openShellLink("shell", text); });
      menu.hidden = false;
      var left = Math.max(8, Math.min(x, window.innerWidth - menu.offsetWidth - 8));
      var top = Math.max(8, Math.min(y, window.innerHeight - menu.offsetHeight - 8));
      menu.style.left = left + "px";
      menu.style.top = top + "px";
    }
    document.addEventListener("click", hideMenu);
    document.addEventListener("keydown", function(e) { if (e.key === "Escape") hideMenu(); });
    window.addEventListener("scroll", hideMenu, true);

    document.querySelectorAll("pre").forEach(function(pre) {
      var code = pre.querySelector("code");
      if (!code || pre.parentElement && pre.parentElement.classList.contains("code-block")) return;
      var wrap = document.createElement("div");
      wrap.className = "code-block";
      pre.parentNode.insertBefore(wrap, pre);
      wrap.appendChild(pre);
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "code-copy-btn";
      btn.textContent = "Copy";
      btn.title = "Copy";
      btn.addEventListener("click", function(e) {
        e.preventDefault();
        e.stopPropagation();
        hideMenu();
        copyText(blockText(code), btn);
      });
      wrap.appendChild(btn);
      if (!isShellCode(code)) return;
      wrap.addEventListener("contextmenu", function(e) {
        e.preventDefault();
        showMenu(e.clientX, e.clientY, blockText(code));
      });
    });
  })();
</script>
</html>`;
}
