import { parseResponse, type AskResponse } from './api'

export type Turn = { question: string } & (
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
  if ('state' in value && value.state === 'complete' && 'response' in value) {
    return { question, state: 'complete', response: parseResponse(value.response) }
  }
  return { question, state: 'error' }
}

export function readHistory(): Conversation[] {
  try {
    const saved: unknown = JSON.parse(localStorage.getItem(storageKey) ?? '[]')
    if (!Array.isArray(saved)) return []
    return saved.flatMap((item: unknown) => {
      if (typeof item !== 'object' || item === null || !('id' in item) || typeof item.id !== 'string'
        || !('turns' in item) || !Array.isArray(item.turns) || !item.turns.length) return []
      return [{ id: item.id, pinned: 'pinned' in item && item.pinned === true, turns: item.turns.map(readTurn) }]
    })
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
