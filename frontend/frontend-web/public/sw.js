// Só instalação e toque no aviso. Sem handler de fetch e sem Cache API: assim um deploy novo nunca fica preso.
self.addEventListener('install', (event) => {
  event.waitUntil(self.skipWaiting())
})

self.addEventListener('activate', (event) => {
  event.waitUntil(self.clients.claim())
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  event.waitUntil(
    self.clients
      .matchAll({ type: 'window', includeUncontrolled: true })
      .then(([janela]) => (janela ? janela.focus() : self.clients.openWindow(event.notification.data?.url ?? '/plano'))),
  )
})
