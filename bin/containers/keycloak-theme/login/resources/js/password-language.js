document.addEventListener('DOMContentLoaded', () => {
  const language = new URLSearchParams(location.hash.slice(1)).get('password-language');
  if (language !== 'de' && language !== 'en') return;

  history.replaceState(history.state, '', location.pathname + location.search);
  if (document.documentElement.lang === language) return;

  for (const link of document.querySelectorAll('#kc-locale a[href]')) {
    const url = new URL(link.href);
    if (url.origin === location.origin && url.searchParams.get('kc_locale') === language) {
      location.replace(url.href);
      return;
    }
  }
});
