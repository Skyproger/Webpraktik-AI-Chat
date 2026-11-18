import type { Conversation } from './chatStorage'
import { Icon } from './icons'

export function ChatHistory({ conversations, activeId, onSelect }: {
  conversations: Conversation[]
  activeId?: string
  onSelect: (id: string) => void
}) {
  const wideScreen = matchMedia('(min-width: 661px)')

  return <details className="history" aria-label="История чатов" open={wideScreen.matches}>
    <summary title="История чатов">
      <Icon name="clock" size={17} /><span>История чатов</span><Icon name="down" size={13} />
    </summary>
    <ul>
      {conversations.length === 0 && <li className="history-empty">Здесь появятся ваши чаты</li>}
      {conversations.map(chat => {
        const title = chat.turns[0].question
        return <li key={chat.id}><button type="button" title={title} aria-current={chat.id === activeId ? 'true' : undefined} onClick={event => {
          onSelect(chat.id)
          if (!wideScreen.matches) event.currentTarget.closest('details')?.removeAttribute('open')
        }}>
          {title}
        </button></li>
      })}
    </ul>
  </details>
}
