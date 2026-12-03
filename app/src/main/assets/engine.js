const FBX = {
  collect(texts, max) {
    const t = texts.split('|').map(s => s.trim().toLowerCase()).filter(Boolean);
    const out = [];
    for (const a of document.querySelectorAll('a[href]')) {
      const x = (a.innerText || a.textContent || '').trim().toLowerCase();
      if (t.includes(x) && !out.includes(a.href)) out.push(a.href);
      if (out.length >= max) break;
    }
    return out;
  },
  fill(sel, text) {
    const e = document.querySelector(sel);
    if (!e) return false;
    e.focus();
    e.value = text;
    e.dispatchEvent(new Event('input', { bubbles: true }));
    e.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  },
  submit(sel) {
    const e = document.querySelector(sel);
    if (!e) return false;
    e.click();
    return true;
  }
};