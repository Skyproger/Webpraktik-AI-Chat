import { useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { Chat } from './Chat'
import { ChatHistory } from './ChatHistory'
import { Checklist, Documents, Meetings } from './Sections'
import { isDemo, loginUrl } from './api'
import { Icon, Mark, type IconName } from './icons'
import { useChat } from './useChat'
import './styles.css'

const navigation = [
  { id: 'chat', title: 'Чат', icon: 'chat' },
  { id: 'documents', title: 'Документы', icon: 'file' },
  { id: 'tasks', title: 'Задачи', icon: 'tasks' },
  { id: 'meetings', title: 'Встречи', icon: 'calendar' },
  { id: 'onboarding', title: 'Онбординг', icon: 'cap' },
] as const satisfies readonly { id: string; title: string; icon: IconName }[]

function readHash() {
  return location.hash.slice(1)
}

const localAccount = 'newcomer'

function App() {
  const [route, setRoute] = useState(readHash)
  const [completed, setCompleted] = useState<number[]>([])
  const chat = useChat(localAccount)
  const [sectionId, documentId] = route.split('/')
  const section = (isDemo ? navigation.find(item => item.id === sectionId) : null) ?? navigation[0]

  useEffect(() => {
    function onHashChange() { setRoute(readHash()) }
    window.addEventListener('hashchange', onHashChange)
    return () => window.removeEventListener('hashchange', onHashChange)
  }, [])

  function openChat() {
    location.hash = 'chat'
    setRoute('chat')
  }

  function toggleStep(index: number) {
    setCompleted(previous => previous.includes(index)
      ? previous.filter(step => step !== index)
      : [...previous, index])
  }

  return <div className="layout">
    <aside className="sidebar">
      <a className="brand" href="#chat"><Mark /><span>Корпоративный<br />ассистент</span></a>
      <button className="primary new-chat" aria-label="Новый чат" disabled={!chat.historyReady} onClick={() => { chat.newChat(); openChat() }}><Icon name="plus" size={22} /><span>Новый чат</span></button>
      <nav aria-label="Разделы">
        {(isDemo ? navigation : navigation.slice(0, 1)).map(item => <a key={item.id} href={'#' + item.id} aria-current={section.id === item.id ? 'page' : undefined} title={item.title}><Icon name={item.icon} /><span>{item.title}</span></a>)}
      </nav>
      <ChatHistory
        conversations={chat.conversations}
        onTogglePin={id => void chat.togglePin(id)}
        activeId={section.id === 'chat' ? chat.chatId : undefined}
        onSelect={id => { chat.selectChat(id); openChat() }}
      />
      <div className="sidebar-footer"><span className="company-icon">В</span><span><strong>Вебпрактик</strong><small>Рабочее пространство</small></span></div>
    </aside>
    <main className="main">
      <header className="topbar">
        <div className="breadcrumb"><span>Рабочее пространство</span><span aria-hidden="true">/</span><strong>{section.title}</strong></div>
        <details className="profile">
          <summary aria-label="Профиль сотрудника">
            <span className="user-mark"><Icon name="user" size={17} /></span>
            <span>Профиль</span>
            <Icon name="down" size={14} />
          </summary>
          <div className="profile-card">
            <strong>{chat.profile?.name ?? 'Сотрудник'}</strong>
            <small>ООО «Вебпрактик»</small>
            {loginUrl && <a className="secondary section-action" href={loginUrl}>Сменить аккаунт</a>}
          </div>
        </details>
      </header>
      {section.id === 'chat' ? <Chat chat={chat} /> : <div className="section-page page">
        {section.id === 'documents' && <Documents account={localAccount} documentId={documentId} />}
        {(section.id === 'tasks' || section.id === 'onboarding') && <Checklist completed={completed} toggle={toggleStep} onboarding={section.id === 'onboarding'} ask={question => { openChat(); void chat.submit(question) }} />}
        {section.id === 'meetings' && <Meetings />}
      </div>}
    </main>
  </div>
}

createRoot(document.getElementById('root')!).render(<App />)
