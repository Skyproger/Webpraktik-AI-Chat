import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'

const data = new Map()
const originalStorage = Object.getOwnPropertyDescriptor(globalThis, 'localStorage')
const server = await createServer({ server: { middlewareMode: true, ws: false }, appType: 'custom' })
after(async () => {
  await server.close()
  if (originalStorage) Object.defineProperty(globalThis, 'localStorage', originalStorage)
  else delete globalThis.localStorage
})

const { groupConversations, readHistory, saveHistory, toggleConversationPin } = await server.ssrLoadModule('/src/chatStorage.ts')
const key = 'webpraktik.chat-history.v1'
const turns = [{ question: 'Где шаблон брифа?', state: 'error' }]
const chat = (id, pinned = false) => ({ id, pinned, turns })
const ids = conversations => conversations.map(({ id }) => id)

before(() => {
  Object.defineProperty(globalThis, 'localStorage', {
    configurable: true,
    value: {
      getItem: key => data.get(key) ?? null,
      setItem: (key, value) => data.set(key, value),
    },
  })
})

test('Открепление возвращает чат на прежнее место среди недавних даже после создания нового чата', () => {
  const initial = [chat('latest'), chat('middle'), chat('oldest', true)]
  const withPin = toggleConversationPin(initial, 'middle')
  const groups = groupConversations(withPin)
  assert.deepEqual(ids(groups.pinned), ['middle', 'oldest'])
  assert.deepEqual(ids(groups.recent), ['latest'])
  assert.equal(initial[1].pinned, false)

  const withNewChat = [chat('new'), ...withPin]
  const restored = groupConversations(toggleConversationPin(withNewChat, 'middle'))
  assert.deepEqual(ids(restored.pinned), ['oldest'])
  assert.deepEqual(ids(restored.recent), ['new', 'latest', 'middle'])
  assert.deepEqual(restored.recent[2].turns, turns)
})

test('Закрепление переживает перезагрузку локальной истории и не ломает старые чаты', () => {
  data.set(key, JSON.stringify([{ id: 'legacy', turns }, chat('recent')]))
  const history = readHistory()
  assert.deepEqual(history, [chat('legacy'), chat('recent')])

  saveHistory(toggleConversationPin(history, 'legacy'))
  assert.deepEqual(readHistory(), [chat('legacy', true), chat('recent')])

  saveHistory(toggleConversationPin(readHistory(), 'legacy'))
  assert.deepEqual(readHistory(), [chat('legacy'), chat('recent')])
})
