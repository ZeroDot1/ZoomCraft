/* Local navigation and low-priority, same-origin page prefetching. */
const menu = document.querySelector('.mobile-nav');
if (menu) {
  document.addEventListener('keydown', async event => {
    if (event.key === 'Escape' && menu.open) {
      menu.open = false;
      menu.querySelector('summary')?.focus();
    }
  });
  document.addEventListener('pointerdown', async event => {
    if (menu.open && !menu.contains(event.target)) menu.open = false;
  });
  menu.addEventListener('click', async event => {
    if (event.target.closest('a')) menu.open = false;
  });
  const desktop = matchMedia('(width > 78rem)');
  desktop.addEventListener('change', async event => {
    if (event.matches) menu.open = false;
  });
}

async function updateCopyrightYear() {
  const year = String(new Date().getFullYear());
  document.querySelectorAll('[data-current-year]').forEach(element => {
    element.textContent = year;
    element.dateTime = year;
  });
}

const base = new URL('.', import.meta.url);
const fetched = new Set();
const active = new Map();
let pointerTimer, focusTimer;
function eligiblePage(link) {
  if (!link || link.hasAttribute('download') || (link.target && link.target !== '_self')) return null;
  const url = new URL(link.href, location.href);
  if (url.origin !== location.origin || !url.pathname.startsWith(base.pathname)
      || !url.pathname.endsWith('.html') || url.search || url.hash
      || url.pathname === location.pathname
      || (location.pathname === base.pathname && url.pathname === base.pathname + 'index.html')) return null;
  return url.href;
}

async function prefetchPage(url) {
  const network = navigator.connection;
  if (!url || fetched.has(url) || active.has(url) || active.size >= 2 || fetched.size >= 8
      || network?.saveData || /(^|-)2g$/.test(network?.effectiveType || '')
      || matchMedia('(prefers-reduced-data: reduce)').matches) return;
  const controller = new AbortController();
  active.set(url, controller);
  try {
    const response = await fetch(url, {
      signal: controller.signal, mode: 'same-origin', redirect: 'error',
      credentials: 'same-origin', cache: 'default', priority: 'low'
    });
    if (!response.ok || !response.headers.get('content-type')?.includes('text/html')) {
      await response.body?.cancel();
      return;
    }
    const size = Number(response.headers.get('content-length'));
    if (size > 512_000) {
      await response.body?.cancel();
      return;
    }
    await response.arrayBuffer();
    fetched.add(url);
  } catch {
    // Navigation remains available if a speculative request fails.
  } finally {
    active.delete(url);
  }
}

function scheduleIntent(event) {
  if (event.type === 'pointerover' && event.pointerType !== 'mouse') return;
  const url = eligiblePage(event.target.closest?.('a[href]'));
  if (!url) return;
  if (event.type === 'focusin') {
    clearTimeout(focusTimer);
    focusTimer = setTimeout(async () => await prefetchPage(url), 150);
  } else {
    clearTimeout(pointerTimer);
    pointerTimer = setTimeout(async () => await prefetchPage(url), 150);
  }
}
document.addEventListener('pointerover', async event => scheduleIntent(event));
document.addEventListener('focusin', async event => scheduleIntent(event));
document.addEventListener('pointerout', async event => {
  const link = event.target.closest?.('a[href]');
  if (link && !link.contains(event.relatedTarget)) clearTimeout(pointerTimer);
});
document.addEventListener('focusout', async event => {
  if (!event.target.contains(event.relatedTarget)) clearTimeout(focusTimer);
});
window.addEventListener('pagehide', async () => {
  clearTimeout(pointerTimer);
  clearTimeout(focusTimer);
  for (const controller of active.values()) controller.abort();
});
await updateCopyrightYear();
window.addEventListener('pageshow', updateCopyrightYear);
document.addEventListener('visibilitychange', async () => {
  if (document.visibilityState === 'visible') await updateCopyrightYear();
});
