(function () {
  try {
    var key = 'controle-rotina:theme'
    var pref = localStorage.getItem(key) || 'system'
    var dark =
      pref === 'dark' ||
      (pref !== 'light' &&
        window.matchMedia('(prefers-color-scheme: dark)').matches)
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light')
  } catch (e) {
    /* ignore */
  }
})()
