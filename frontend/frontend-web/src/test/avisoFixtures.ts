import { vi } from 'vitest'

import type {
  ExecucoesDoDiaResponse,
  ItemExecucaoResponse,
  StatusExecucao,
} from '../execucao/api/execucaoApi'

export function itemAviso(
  id = 'b-1',
  horaInicio: string | null = '14:00',
  status: StatusExecucao = 'NAO_INICIADO',
  titulo = 'Estudar Kotlin',
): ItemExecucaoResponse {
  return {
    bloco: { id, duracaoMinutos: 30, ordem: 1, horaInicio },
    tarefaResumo: {
      id: `t-${id}`,
      titulo,
      prioridade: 'MEDIA',
      status: 'PENDENTE',
      duracaoMinutos: 30,
    },
    execucao: {
      id: null,
      blocoPlanoId: id,
      status,
      iniciadoEm: null,
      concluidoEm: null,
      abortadoEm: null,
    },
  }
}

export function diaAprovado(...itens: ItemExecucaoResponse[]): ExecucoesDoDiaResponse {
  return { planoAprovado: { id: 'p-1', data: '2026-12-24', versao: 1 }, itens }
}

/** Instala `Notification` e `navigator.serviceWorker` falsos. Desfaça com `removerNotificacao`. */
export function instalarNotificacao(permissao: NotificationPermission = 'granted') {
  const visiveis = [{ close: vi.fn() }, { close: vi.fn() }]
  const registration = {
    showNotification: vi.fn().mockResolvedValue(undefined),
    getNotifications: vi.fn().mockResolvedValue(visiveis),
  }
  const notification = {
    permission: permissao,
    requestPermission: vi.fn<() => Promise<NotificationPermission>>(),
  }
  notification.requestPermission.mockImplementation(async () => notification.permission)
  vi.stubGlobal('Notification', notification)
  Object.defineProperty(navigator, 'serviceWorker', {
    configurable: true,
    value: {
      ready: Promise.resolve(registration),
      getRegistration: vi.fn().mockResolvedValue(registration),
      register: vi.fn().mockResolvedValue(registration),
    },
  })
  return { notification, registration, visiveis }
}

export function removerNotificacao() {
  vi.unstubAllGlobals()
  Reflect.deleteProperty(navigator, 'serviceWorker')
}
