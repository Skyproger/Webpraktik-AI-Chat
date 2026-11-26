import { availableDocuments, matchDemoQuestion, type Account } from './demo'

export interface Source {
  document_id: string
  title: string
  url: string
}

export type AskResponse =
  | { status: 'answered'; answer: string; sources: Source[] }
  | { status: 'insufficient_evidence'; answer: string; sources: Source[] }

export const insufficientAnswer = 'В доступных материалах нет подтверждённого ответа'
const endpoint = import.meta.env.VITE_ASK_URL?.trim()
const askUrl = endpoint ? new URL(endpoint, location.href) : undefined
export const isDemo = !askUrl
export const loginUrl = askUrl && new URL('../login', askUrl).href
let simulateFailure = isDemo && import.meta.env.VITE_DEMO_ERROR_ONCE === 'true'

function isSource(value: unknown): value is Source {
  return typeof value === 'object' && value !== null
    && 'document_id' in value && typeof value.document_id === 'string'
    && 'title' in value && typeof value.title === 'string'
    && 'url' in value && typeof value.url === 'string'
}

export function safeSourceUrl(value: string) {
  try {
    const url = new URL(value, location.href)
    if (url.protocol === 'https:' || url.protocol === 'http:') return url.href
  } catch {
    return undefined
  }
}

export function parseResponse(value: unknown): AskResponse {
  if (typeof value !== 'object' || value === null
    || !('status' in value)
    || (value.status !== 'answered' && value.status !== 'insufficient_evidence')
    || !('answer' in value) || typeof value.answer !== 'string'
    || !('sources' in value) || !Array.isArray(value.sources) || !value.sources.every(isSource)) {
    throw new Error('Некорректный ответ сервера')
  }
  if (value.status === 'insufficient_evidence') return insufficientResponse()
  return { status: value.status, answer: value.answer, sources: value.sources.filter(source => safeSourceUrl(source.url)) }
}

function insufficientResponse(): AskResponse {
  return { status: 'insufficient_evidence', answer: insufficientAnswer, sources: [] }
}

function shortWait(signal: AbortSignal) {
  return new Promise<void>((resolve, reject) => {
    signal.throwIfAborted()
    const timer = window.setTimeout(() => {
      signal.removeEventListener('abort', abort)
      resolve()
    }, 280)
    function abort() {
      window.clearTimeout(timer)
      reject(signal.reason)
    }
    signal.addEventListener('abort', abort, { once: true })
  })
}

type SavedTurn = { chatId: string; turnId: string; login: string }

async function serverRequest(url: URL, signal: AbortSignal, body?: object): Promise<unknown> {
  const response = await fetch(url, {
    credentials: 'include',
    ...(body && {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    }),
    signal: AbortSignal.any([signal, AbortSignal.timeout(15_000)]),
  })
  if (response.status === 401 && loginUrl) location.replace(loginUrl)
  if (!response.ok) throw new Error('Запрос не выполнен')
  return response.json()
}

export async function loadAccountHistory(signal: AbortSignal) {
  return serverRequest(new URL('chats', askUrl), signal)
}

export async function setAccountPin(chatId: string, login: string, pinned: boolean, signal: AbortSignal) {
  await serverRequest(new URL(`chats/${encodeURIComponent(chatId)}/pin`, askUrl), signal, {
    account_login: login,
    pinned,
  })
}

export async function ask(question: string, account: Account, signal: AbortSignal, savedTurn?: SavedTurn): Promise<AskResponse> {
  if (askUrl) {
    const body = savedTurn
      ? { question, chat_id: savedTurn.chatId, turn_id: savedTurn.turnId, account_login: savedTurn.login }
      : { question }
    return parseResponse(await serverRequest(askUrl, signal, body))
  }

  await shortWait(signal)
  if (simulateFailure) {
    simulateFailure = false
    throw new Error('Учебный сбой')
  }
  const match = matchDemoQuestion(question)
  if (!match || !availableDocuments(account).some(document => document.id === match.document.id)) {
    return insufficientResponse()
  }
  const { id, title } = match.document
  return {
    status: 'answered',
    answer: match.answer,
    sources: [{ document_id: id, title, url: '#documents/' + id }],
  }
}
