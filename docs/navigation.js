const menu = document.querySelector('.mobile-nav');
if (menu) {
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape' && menu.open) {
      menu.open = false;
      menu.querySelector('summary').focus();
    }
  });
  document.addEventListener('click', event => {
    if (menu.open && !menu.contains(event.target)) menu.open = false;
  });
}

function updateCopyrightYear() {
  const year = String(new Date().getFullYear());
  document.querySelectorAll('[data-current-year]').forEach(element => {
    element.textContent = year;
    element.dateTime = year;
  });
}
updateCopyrightYear();
window.addEventListener('pageshow', updateCopyrightYear);
document.addEventListener('visibilitychange', updateCopyrightYear);
