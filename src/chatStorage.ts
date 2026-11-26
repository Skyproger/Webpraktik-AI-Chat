import { parseResponse, type AskResponse } from './api'

export type Turn = { id?: string; question: string } & (
  | { state: 'pending' | 'error' }
  | { state: 'complete'; response: AskResponse }
)

export interface Conversation {
  id: string
  pinned: boolean
  turns: Turn[]
}

export function toggleConversationPin(conversations: Conversation[], id: string): Conversation[] {
  return conversations.map(chat => chat.id === id ? { ...chat, pinned: !chat.pinned } : chat)
}

export function groupConversations(conversations: Conversation[]) {
  return {
    pinned: conversations.filter(chat => chat.pinned),
    recent: conversations.filter(chat => !chat.pinned),
  }
}

const storageKey = 'webpraktik.chat-history.v1'

function readTurn(value: unknown): Turn {
  if (typeof value !== 'object' || value === null
    || !('question' in value) || typeof value.question !== 'string') {
    throw new Error('Некорректное сообщение')
  }
  const question = value.question
  const id = 'id' in value && typeof value.id === 'string' ? value.id : undefined
  if ('state' in value && value.state === 'complete' && 'response' in value) {
    return { ...(id && { id }), question, state: 'complete', response: parseResponse(value.response) }
  }
  return { ...(id && { id }), question, state: 'error' }
}

function parseConversations(value: unknown): Conversation[] {
  if (!Array.isArray(value)) throw new Error('Некорректная история чатов')
  return value.flatMap((item: unknown) => {
    if (typeof item !== 'object' || item === null || !('id' in item) || typeof item.id !== 'string'
      || !('turns' in item) || !Array.isArray(item.turns) || !item.turns.length) return []
    return [{ id: item.id, pinned: 'pinned' in item && item.pinned === true, turns: item.turns.map(readTurn) }]
  })
}

export function parseAccountHistory(value: unknown) {
  if (typeof value !== 'object' || value === null || !('chats' in value)
    || !('user' in value) || typeof value.user !== 'object' || value.user === null
    || !('login' in value.user) || typeof value.user.login !== 'string'
    || !('name' in value.user) || typeof value.user.name !== 'string') {
    throw new Error('Некорректная история аккаунта')
  }
  return { login: value.user.login, name: value.user.name, conversations: parseConversations(value.chats) }
}

export function readHistory(): Conversation[] {
  try {
    return parseConversations(JSON.parse(localStorage.getItem(storageKey) ?? '[]'))
  } catch {
    return []
  }
}

export function saveHistory(conversations: Conversation[]) {
  try {
    localStorage.setItem(storageKey, JSON.stringify(conversations))
  } catch {
    // The current tab can keep using its in-memory history.
  }
}
