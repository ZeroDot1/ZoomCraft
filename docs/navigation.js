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
void updateCopyrightYear();
window.addEventListener('pageshow', updateCopyrightYear);
document.addEventListener('visibilitychange', async () => {
  if (document.visibilityState === 'visible') await updateCopyrightYear();
});
