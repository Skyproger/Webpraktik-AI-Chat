import { useState } from 'react'
import { availableDocuments, onboardingSteps, questions, type Account } from './demo'
import { Icon } from './icons'

export function Documents({ account, documentId }: { account: Account; documentId?: string }) {
  const [search, setSearch] = useState('')
  const documents = availableDocuments(account)
  const selected = documents.find(document => document.id === documentId)

  if (documentId) return <section className="detail">
    <a className="back" href="#documents"><Icon name="back" size={17} /> Все документы</a>
    {selected ? <article className="panel document">
      <span className="tag">{selected.category}</span>
      <h1>{selected.title}</h1>
      <p className="muted">Учебный документ · ООО «Вебпрактик»</p>
      {selected.sections.map(section => <section key={section.title}><h2>{section.title}</h2><p>{section.text}</p></section>)}
    </article> : <div className="panel document"><h1>Документ недоступен</h1><p>Откройте список доступных документов.</p></div>}
  </section>

  const query = search.trim().toLocaleLowerCase('ru')
  const filtered = documents.filter(document => [document.title, document.category, document.description].some(value => value.toLocaleLowerCase('ru').includes(query)))
  return <>
    <div className="section-heading"><h1>Документы</h1><p>Учебные регламенты и памятки, доступные вашему аккаунту.</p></div>
    <div className="filter"><Icon name="search" size={19} /><input aria-label="Поиск по документам" placeholder="Найти документ…" value={search} onChange={event => setSearch(event.target.value)} /></div>
    <div className="panel rows">
      {filtered.length === 0 && <p className="empty">Документы не найдены.</p>}
      {filtered.map(document => <a className="item-row" key={document.id} href={'#documents/' + document.id}>
        <span className="tile"><Icon name="file" /></span>
        <span className="item-text"><strong>{document.title}</strong><small>{document.description}</small></span>
        <span className="tag">{document.category}</span><Icon name="arrow" size={18} />
      </a>)}
    </div>
  </>
}

export function Checklist({ completed, toggle, onboarding, ask }: {
  completed: number[]
  toggle: (index: number) => void
  onboarding: boolean
  ask: (question: string) => void
}) {
  return <>
    <div className="section-heading">
      <h1>{onboarding ? 'Онбординг' : 'Задачи'}</h1>
      <p>{onboarding ? 'Первые шаги в команде «Вебпрактик».' : 'Отмечайте выполненные задачи первой недели.'}</p>
    </div>
    {onboarding && <div className="panel progress-card">
      <div><strong>Первая неделя</strong><span>{completed.length} из {onboardingSteps.length} выполнено</span></div>
      <progress aria-label="Прогресс онбординга" value={completed.length} max={onboardingSteps.length} />
    </div>}
    <div className="panel rows">
      {onboardingSteps.map((step, index) => <label className="item-row checklist-row" key={step.title}>
        <input type="checkbox" checked={completed.includes(index)} onChange={() => toggle(index)} />
        <span className="item-text"><strong>{step.title}</strong><small>{step.detail}</small></span>
      </label>)}
    </div>
    {onboarding && <button className="secondary section-action" onClick={() => ask(questions.onboarding)}><Icon name="chat" size={17} /> Спросить ассистента о первой неделе</button>}
  </>
}

const meetingTemplates = [
  { title: 'Знакомство с наставником', duration: '30 минут', description: 'Обсудить план адаптации, нужные доступы и первые задачи.' },
  { title: 'Итоги первой недели', duration: '20 минут', description: 'Обсудить прогресс, открытые вопросы и план на следующую неделю.' },
]

export function Meetings() {
  const [selected, setSelected] = useState<number | null>(null)
  const meeting = selected === null ? null : meetingTemplates[selected]
  return <>
    <div className="section-heading"><h1>Встречи</h1><p>Шаблоны встреч с наставником для первой недели.</p></div>
    <div className="panel rows">
      {meetingTemplates.map((template, index) => <button className="item-row meeting-row" key={template.title} aria-expanded={selected === index} aria-controls="meeting-agenda" onClick={() => setSelected(selected === index ? null : index)}>
        <span className="tile"><Icon name="calendar" /></span>
        <span className="item-text"><strong>{template.title}</strong><small>{template.duration} · Наставник и сотрудник</small></span>
        <Icon name="down" size={18} />
      </button>)}
    </div>
    <div id="meeting-agenda">{meeting && <article className="panel document agenda"><h2>Повестка встречи</h2><p>{meeting.description}</p></article>}</div>
  </>
}
