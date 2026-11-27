import { useEffect, useRef } from 'react'
import { isDemo, safeSourceUrl } from './api'
import { questions } from './demo'
import { Icon, Mark, type IconName } from './icons'
import { useChat } from './useChat'

const suggestions: { icon: IconName; title: string; question: string }[] = [
  { icon: 'file', title: 'Шаблон брифа', question: questions.brief },
  { icon: 'lock', title: 'Согласование скидки', question: questions.discount },
  { icon: 'cap', title: 'Первая неделя', question: questions.onboarding },
]

export function Chat({ chat }: { chat: ReturnType<typeof useChat> }) {
  const { turns, draft, setDraft, submit, pending } = chat
  const latest = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (turns.length) latest.current?.scrollIntoView({ block: 'nearest' })
  }, [turns])

  return <section className="chat page">
    <div className="chat-scroll">
      <div className="chat-content">
        {turns.length === 0 && <div className="chat-intro">
          <Mark className="hero-mark" />
          <h1>Чем могу помочь?</h1>
          <p>Найду нужную информацию в корпоративных документах,<br className="wide-break" /> регламентах и инструкциях.</p>
        </div>}
        {isDemo && <div className="suggestions" aria-label="Примеры вопросов">
          {suggestions.map(suggestion => <button className="suggestion" key={suggestion.title} disabled={pending} onClick={() => void submit(suggestion.question)}>
            <span className="suggestion-top"><Icon name={suggestion.icon} size={18} /><Icon name="arrow" size={16} /></span>
            <strong>{suggestion.title}</strong>
            <span>{suggestion.question}</span>
          </button>)}
        </div>}
        <div className="turns" aria-live="polite" aria-relevant="additions text">
          {turns.map((turn, index) => <div className="turn" key={turn.id ?? index}>
            <div className="question-row"><p>{turn.question}</p><span className="user-mark"><Icon name="user" size={17} /></span></div>
            <div className="answer-row">
              <Mark />
              <div className="answer-card">
                <strong className="answer-label">Ассистент</strong>
                {turn.state === 'pending' && <p className="pending"><span /> Ищу в доступных материалах…</p>}
                {turn.state === 'error' && <>
                  <p>Не удалось получить ответ. Попробуйте ещё раз.</p>
                  <button className="secondary retry" disabled={pending} onClick={() => void submit(turn.question, index)}>Повторить запрос</button>
                </>}
                {turn.state === 'complete' && <>
                  <p>{turn.response.answer}</p>
                  {turn.response.sources.length > 0 && <div className="sources">
                    <strong>Источники ({turn.response.sources.length})</strong>
                    {turn.response.sources.map(source => <a className="source" key={source.document_id} href={safeSourceUrl(source.url)} target={isDemo ? undefined : '_blank'} rel={isDemo ? undefined : 'noopener noreferrer'}>
                      <span className="tile"><Icon name="file" size={19} /></span>
                      <span>{source.title}{isDemo && <small>Учебный документ</small>}</span>
                      <Icon name="external" size={17} />
                    </a>)}
                  </div>}
                </>}
              </div>
            </div>
          </div>)}
          <div ref={latest} />
        </div>
      </div>
    </div>
    <footer className="chat-footer">
      {!chat.historyReady && <div className="footer-note" role="status">
        {chat.historyState === 'error'
          ? <>Не удалось загрузить историю. <button className="secondary" onClick={chat.retryHistory}>Повторить</button></>
          : 'Загружаем историю чатов…'}
      </div>}
      {chat.pinError && <p className="footer-note" role="alert">Не удалось сохранить закрепление. Попробуйте ещё раз.</p>}
      <form className="composer" onSubmit={event => { event.preventDefault(); void submit(draft) }}>
        <Icon name="chat" size={21} />
        <input aria-label="Вопрос ассистенту" placeholder="Задать вопрос ассистенту…" value={draft} maxLength={1500} onChange={event => setDraft(event.target.value)} />
        <button className="primary" disabled={!chat.historyReady || pending || !draft.trim()}><Icon name="send" size={17} /><span>Отправить</span></button>
      </form>
      {isDemo && <div className="footer-note"><Icon name="lock" size={13} /> Учебные данные · запросы обрабатываются в браузере</div>}
    </footer>
  </section>
}
