// Sharing stays local until a visitor chooses a destination.
const bar = document.querySelector('.share-bar');
if (bar) {
  const full = `${bar.dataset.shareText} ${bar.dataset.shareUrl}`;
  const status = bar.querySelector('.share-status');
  const fallback = bar.querySelector('.share-fallback');
  const de = document.documentElement.lang === 'de';
  const copied = de ? 'Text und Link kopiert.' : 'Text and link copied.';
  const manual = de ? 'Bitte den Text im Feld kopieren.' : 'Please copy the text from the field.';
  const showFallback = () => {
    fallback.hidden = false;
    fallback.open = true;
    const field = fallback.querySelector('textarea');
    field.focus();
    field.select();
    status.textContent = manual;
  };
  async function copyText() {
    try {
      if (!navigator.clipboard?.writeText) throw new Error('Clipboard unavailable');
      await navigator.clipboard.writeText(full);
      status.textContent = copied;
      return true;
    } catch {
      showFallback();
      return false;
    }
  }
  bar.querySelector('button[data-share-copy]').addEventListener('click', async () => await copyText());
  for (const link of bar.querySelectorAll('[data-share-copy]')) {
    if (link.tagName === 'A') {
      link.addEventListener('click', async () => {
        const ok = await copyText();
        if (ok && link.dataset.shareCopy === 'instagram') {
          status.textContent = de
            ? 'Text kopiert. Für einen Instagram-Beitrag ein Bild hinzufügen und den Text einfügen.'
            : 'Text copied. Add an image and paste the caption in an Instagram post.';
        }
      });
    }
  }
  bar.querySelector('[data-share-signal]').addEventListener('click', async () => {
    if (navigator.share) {
      try {
        await navigator.share({text: full});
        return;
      } catch (error) {
        if (error.name === 'AbortError') return;
      }
    }
    await copyText();
    if (status.textContent === copied) {
      status.textContent = de ? 'Kopiert. Jetzt in Signal einfügen.' : 'Copied. Paste into Signal.';
    }
  });
  const host = bar.querySelector('[data-mastodon-host]');
  const mastodon = bar.querySelector('[data-mastodon-link]');
  host.addEventListener('input', async () => {
    const value = host.value.trim().replace(/^https:\/\//i, '').replace(/\/$/, '');
    // Accept a public domain name only, preventing executable URLs and paths.
    const valid = /^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/i.test(value);
    mastodon.hidden = !valid;
    if (valid) {
      const url = new URL(`https://${value}/share`);
      url.searchParams.set('text', full);
      mastodon.href = url.href;
    } else {
      mastodon.removeAttribute('href');
    }
  });
}
