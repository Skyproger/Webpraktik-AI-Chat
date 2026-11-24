import { useId, useRef, useState } from 'react'
import { groupConversations, type Conversation } from './chatStorage'
import { Icon } from './icons'

interface HistoryActions {
  activeId?: string
  onSelect: (id: string) => void
  onTogglePin: (id: string, button: HTMLButtonElement) => void
  restorePinFocus: (id: string, button: HTMLButtonElement | null) => void
}

function HistoryGroup({ kind, conversations, activeId, onSelect, onTogglePin, restorePinFocus }: HistoryActions & {
  kind: 'pinned' | 'recent'
  conversations: Conversation[]
}) {
  const titleId = useId()
  const title = kind === 'recent' ? 'Недавние' : 'Закреплённые'

  return <section data-history-group={kind} aria-labelledby={titleId}>
    <h2 className="history-group-title" id={titleId}>{title}</h2>
    <ul>
      {conversations.length === 0 && <li className="history-empty">Здесь появятся ваши чаты</li>}
      {conversations.map(chat => {
        const name = chat.turns[0].question
        return <li className="history-entry" key={chat.id}>
          <div className="history-row">
            <button type="button" className="history-chat" title={name} aria-current={chat.id === activeId ? 'true' : undefined} onClick={() => onSelect(chat.id)}>
              {name}
            </button>
            <button
              type="button"
              className="history-pin"
              title={chat.pinned ? 'Открепить чат' : 'Закрепить чат'}
              aria-label={`Закрепить чат «${name}»`}
              aria-pressed={chat.pinned}
              ref={button => restorePinFocus(chat.id, button)}
              onClick={event => onTogglePin(chat.id, event.currentTarget)}
            >
              <Icon name="pin" size={15} />
            </button>
          </div>
        </li>
      })}
    </ul>
  </section>
}

export function ChatHistory({ conversations, activeId, onSelect, onTogglePin }: {
  conversations: Conversation[]
  activeId?: string
  onSelect: (id: string) => void
  onTogglePin: (id: string) => void
}) {
  const [expanded, setExpanded] = useState(() => matchMedia('(min-width: 661px)').matches)
  const panelId = useId()
  const pinToFocus = useRef<string | null>(null)
  const { pinned, recent } = groupConversations(conversations)

  const actions: HistoryActions = {
    activeId,
    onSelect(id) {
      onSelect(id)
      if (!matchMedia('(min-width: 661px)').matches) setExpanded(false)
    },
    onTogglePin(id, button) {
      if (document.activeElement === button) pinToFocus.current = id
      onTogglePin(id)
    },
    restorePinFocus(id, button) {
      if (button && pinToFocus.current === id) {
        pinToFocus.current = null
        button.focus()
      }
    },
  }

  return <section className="history" aria-label="История чатов" data-expanded={expanded}>
    <button className="history-toggle" type="button" aria-label="История чатов" aria-expanded={expanded} aria-controls={panelId} onClick={() => setExpanded(previous => !previous)}>
      <Icon name="clock" size={17} /><span>История чатов</span><Icon name="down" size={13} />
    </button>
    <div className="history-viewport">
      <div className="history-panel" id={panelId} inert={!expanded}>
        <div className="history-groups">
          {pinned.length > 0 && <HistoryGroup key="pinned" kind="pinned" conversations={pinned} {...actions} />}
          <HistoryGroup key="recent" kind="recent" conversations={recent} {...actions} />
        </div>
      </div>
    </div>
  </section>
}
