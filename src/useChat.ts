import { useEffect, useRef, useState } from 'react'
import { ask, isDemo } from './api'
import { readHistory, saveHistory, type Turn } from './chatStorage'
import type { Account } from './demo'

const emptyTurns: Turn[] = []

export function useChat(account: Account) {
  const [conversations, setConversations] = useState(() => isDemo ? readHistory() : [])
  const [chatId, setChatId] = useState(() => conversations[0]?.id ?? crypto.randomUUID())
  const [drafts, setDrafts] = useState<Record<string, string>>({})
  const active = useRef(new Set<string>())
  const turns = conversations.find(chat => chat.id === chatId)?.turns ?? emptyTurns

  useEffect(() => {
    if (isDemo) saveHistory(conversations)
  }, [conversations])

  function setDraft(value: string) {
    setDrafts(previous => ({ ...previous, [chatId]: value }))
  }

  async function submit(input: string, retryIndex?: number) {
    const question = input.trim()
    if (!question || active.current.has(chatId)) return
    active.current.add(chatId)
    const controller = new AbortController()
    if (retryIndex === undefined) setDraft('')

    const index = retryIndex ?? turns.length
    function setTurn(turn: Turn) {
      setConversations(previous => {
        if (!previous.some(chat => chat.id === chatId)) {
          return [{ id: chatId, turns: [turn] }, ...previous]
        }
        return previous.map(chat => {
          if (chat.id !== chatId) return chat
          const updatedTurns = [...chat.turns]
          updatedTurns[index] = turn
          return { ...chat, turns: updatedTurns }
        })
      })
    }

    setTurn({ question, state: 'pending' })
    try {
      const response = await ask(question, account, controller.signal)
      setTurn({ question, state: 'complete', response })
    } catch {
      setTurn({ question, state: 'error' })
    } finally {
      active.current.delete(chatId)
    }
  }

  function newChat() {
    setChatId(crypto.randomUUID())
  }

  return {
    chatId, conversations, turns, draft: drafts[chatId] ?? '',
    setDraft, submit, newChat, selectChat: setChatId,
    pending: turns.some(turn => turn.state === 'pending'),
  }
}
