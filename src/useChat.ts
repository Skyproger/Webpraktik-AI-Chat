import { useEffect, useRef, useState } from 'react'
import { ask, isDemo, loadAccountHistory, setAccountPin } from './api'
import { parseAccountHistory, readHistory, saveHistory, toggleConversationPin, type Turn } from './chatStorage'
import type { Account } from './demo'

const emptyTurns: Turn[] = []

type AccountHistory =
  | { state: 'loading' | 'error' }
  | { state: 'ready'; login: string; name: string }

export function useChat(account: Account) {
  const [conversations, setConversations] = useState(() => isDemo ? readHistory() : [])
  const [chatId, setChatId] = useState(() => conversations[0]?.id ?? crypto.randomUUID())
  const [drafts, setDrafts] = useState<Record<string, string>>({})
  const [history, setHistory] = useState<AccountHistory>({ state: 'loading' })
  const [loadAttempt, setLoadAttempt] = useState(0)
  const [pinError, setPinError] = useState(false)
  const active = useRef(new Set<string>())
  const pendingPins = useRef(new Set<string>())
  const profile = history.state === 'ready' ? history : undefined
  const historyReady = isDemo || profile !== undefined
  const turns = conversations.find(chat => chat.id === chatId)?.turns ?? emptyTurns

  useEffect(() => {
    if (isDemo) saveHistory(conversations)
  }, [conversations])

  useEffect(() => {
    if (isDemo) return
    const controller = new AbortController()

    async function load() {
      try {
        const { login, name, conversations } = parseAccountHistory(await loadAccountHistory(controller.signal))
        if (controller.signal.aborted) return
        setConversations(conversations)
        setChatId(conversations[0]?.id ?? crypto.randomUUID())
        setHistory({ state: 'ready', login, name })
      } catch {
        if (!controller.signal.aborted) setHistory({ state: 'error' })
      }
    }

    void load()
    return () => controller.abort()
  }, [loadAttempt])

  useEffect(() => {
    if (isDemo) return
    function onPageShow(event: PageTransitionEvent) {
      if (event.persisted) location.reload()
    }
    window.addEventListener('pageshow', onPageShow)
    return () => window.removeEventListener('pageshow', onPageShow)
  }, [])

  function retryHistory() {
    setHistory({ state: 'loading' })
    setLoadAttempt(previous => previous + 1)
  }

  function setDraft(value: string) {
    setDrafts(previous => ({ ...previous, [chatId]: value }))
  }

  async function submit(input: string, retryIndex?: number) {
    const question = input.trim()
    if (!question || !historyReady || active.current.has(chatId)) return
    active.current.add(chatId)
    const controller = new AbortController()
    if (retryIndex === undefined) setDraft('')

    const index = retryIndex ?? turns.length
    const id = turns[index]?.id ?? crypto.randomUUID()
    function setTurn(update: Turn) {
      const turn = { ...update, id }
      setConversations(previous => {
        if (!previous.some(chat => chat.id === chatId)) {
          return [{ id: chatId, pinned: false, turns: [turn] }, ...previous]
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
      const savedTurn = profile && { chatId, login: profile.login, turnId: id }
      const response = await ask(question, account, controller.signal, savedTurn)
      setTurn({ question, state: 'complete', response })
    } catch {
      setTurn({ question, state: 'error' })
    } finally {
      active.current.delete(chatId)
    }
  }

  async function togglePin(id: string) {
    if (isDemo) {
      setConversations(previous => toggleConversationPin(previous, id))
      return
    }

    const selected = conversations.find(chat => chat.id === id)
    if (!selected || !profile || pendingPins.current.has(id)) return
    const pinned = !selected.pinned
    pendingPins.current.add(id)
    setPinError(false)
    try {
      await setAccountPin(id, profile.login, pinned, new AbortController().signal)
      setConversations(previous => previous.map(chat => chat.id === id ? { ...chat, pinned } : chat))
    } catch {
      setPinError(true)
    } finally {
      pendingPins.current.delete(id)
    }
  }

  function newChat() {
    setChatId(crypto.randomUUID())
  }

  return {
    chatId, conversations, turns, profile, historyReady, historyState: history.state, retryHistory, pinError, draft: drafts[chatId] ?? '',
    setDraft, submit, newChat, togglePin, selectChat: setChatId,
    pending: turns.some(turn => turn.state === 'pending'),
  }
}
