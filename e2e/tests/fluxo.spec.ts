import { expect, test, type Page } from '@playwright/test'

const SENHA = 'Senha@e2e-1234'

async function coletarViolacoes(page: Page): Promise<string[]> {
  const violacoes: string[] = []
  await page.exposeFunction('registrarViolacao', (v: string) => violacoes.push(v))
  await page.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', (e) => {
      void (window as unknown as { registrarViolacao: (v: string) => void }).registrarViolacao(
        `${e.violatedDirective} ${e.blockedURI}`,
      )
    })
  })
  return violacoes
}

for (const tema of ['light', 'dark'] as const) {
  test(`deve cadastrar, gerar, aprovar e concluir sem violação de CSP no tema ${tema}`, async ({ page }) => {
    const violacoes = await coletarViolacoes(page)
    await page.addInitScript((t) => localStorage.setItem('controle-rotina:theme', t), tema)
    const email = `e2e-${tema}-${Date.now()}@example.com`
    const titulo = `Escrever relatorio ${tema}`

    await page.goto('/cadastro')
    await expect(page.locator('html')).toHaveAttribute('data-theme', tema)
    await page.getByLabel('Nome', { exact: true }).fill('Pessoa E2E')
    await page.getByLabel('Email', { exact: true }).fill(email)
    await page.getByLabel('Senha', { exact: true }).fill(SENHA)
    await page.getByLabel('Confirmar senha', { exact: true }).fill(SENHA)
    await page.getByRole('button', { name: 'Criar conta', exact: true }).click()

    await expect(page).toHaveURL(/\/login$/)
    await page.getByLabel('Email', { exact: true }).fill(email)
    await page.getByLabel('Senha', { exact: true }).fill(SENHA)
    const login = page.waitForResponse((r) => r.url().endsWith('/auth/login'))
    await page.getByRole('button', { name: 'Entrar', exact: true }).click()
    const { accessToken } = await (await login).json()
    await expect(page).toHaveURL(/\/tarefas$/)

    // Recarregar prova que o cookie de refresh funciona em http://localhost.
    await page.reload()
    await expect(page).toHaveURL(/\/tarefas$/)

    const novaTarefa = page.getByRole('textbox', { name: 'Adicionar tarefa' })
    await novaTarefa.fill(`${titulo} amanhã`)
    await page.getByRole('button', { name: 'Adicionar', exact: true }).click()
    await expect(page.getByText('Tarefa criada')).toBeVisible()
    await expect(page.getByRole('link', { name: titulo })).toBeVisible()

    // Conta nova só tem capacidade de seg a sex: garante 4h hoje para o teste passar também no fim de semana.
    const hoje = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(new Date())
    const capacidade = await page.request.post('/capacidades/overrides', {
      headers: { Authorization: `Bearer ${accessToken}`, Accept: 'application/json' },
      data: { data: hoje, horas: 4 },
    })
    expect(capacidade.status()).toBe(201)

    await page.goto('/plano')
    await page.getByRole('button', { name: 'Gerar plano de hoje' }).click()

    const plano = page.getByRole('region', { name: 'Plano do dia' })
    const bloco = plano.getByRole('listitem').filter({ hasText: titulo })
    await expect(bloco).toBeVisible()
    await page.getByRole('button', { name: 'Aprovar plano' }).click()
    await expect(page.getByText('Aprovado', { exact: true })).toBeVisible()

    await page.getByRole('button', { name: `Concluir direto ${titulo}` }).click()
    await expect(bloco.getByText('Concluído', { exact: true })).toBeVisible()

    const fonteCarregada = await page.evaluate(async () => {
      await document.fonts.ready
      return [...document.fonts].some((f) => f.family.includes('Plus Jakarta') && f.status === 'loaded')
    })
    expect(fonteCarregada, 'fonte do Google não carregou').toBe(true)
    expect(violacoes).toEqual([])
  })
}

test('deve bloquear script de outra origem', async ({ page }) => {
  const violacoes = await coletarViolacoes(page)
  await page.route('https://externo.example.com/x.js', (rota) =>
    rota.fulfill({ contentType: 'text/javascript', body: 'window.externoRodou = true' }),
  )
  await page.goto('/login')

  const carregou = await page.evaluate(
    () =>
      new Promise<boolean>((resolve) => {
        const script = document.createElement('script')
        script.src = 'https://externo.example.com/x.js'
        script.onload = () => resolve(true)
        script.onerror = () => resolve(false)
        document.head.append(script)
      }),
  )

  expect(carregou).toBe(false)
  expect(await page.evaluate(() => 'externoRodou' in window)).toBe(false)
  await expect.poll(() => violacoes.join()).toContain('script-src')
})
