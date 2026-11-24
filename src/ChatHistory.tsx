import { useId, useState } from 'react'
import type { Conversation } from './chatStorage'
import { Icon } from './icons'

export function ChatHistory({ conversations, activeId, onSelect }: {
  conversations: Conversation[]
  activeId?: string
  onSelect: (id: string) => void
}) {
  const [expanded, setExpanded] = useState(() => matchMedia('(min-width: 661px)').matches)
  const panelId = useId()

  return <section className="history" aria-label="История чатов" data-expanded={expanded}>
    <button className="history-toggle" type="button" aria-expanded={expanded} aria-controls={panelId} onClick={() => setExpanded(previous => !previous)}>
      <Icon name="clock" size={17} /><span>История чатов</span><Icon name="down" size={13} />
    </button>
    <div className="history-panel" id={panelId} inert={!expanded}>
    <ul>
      {conversations.length === 0 && <li className="history-empty">Здесь появятся ваши чаты</li>}
      {conversations.map(chat => {
        const title = chat.turns[0].question
        return <li key={chat.id}><button type="button" title={title} aria-current={chat.id === activeId ? 'true' : undefined} onClick={() => {
          onSelect(chat.id)
          if (!matchMedia('(min-width: 661px)').matches) setExpanded(false)
        }}>
          {title}
        </button></li>
      })}
    </ul>
    </div>
  </section>
}
