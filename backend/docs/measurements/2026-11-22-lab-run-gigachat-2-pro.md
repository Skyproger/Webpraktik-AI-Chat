# Laboratory run of the question protocol, 2026-11-22

Laboratory measurement on synthetic documents and synthetic questions. It is not a pilot result and says nothing about quality on real corporate data.

GigaChat is a cloud service: in this run the synthetic passages were sent to Sber's servers. Only synthetic documents may be sent this way. The closed-contour option stays a local model (see 2026-11-19).

GigaChat accepts `response_format` but does not enforce JSON; a reply with broken JSON counts as a model failure.

In the 6 model failures the model put unescaped `"` inside JSON strings. Row 11 and row 25 show the model copying quotes into the answer text; the grounding check accepts them because the quotes are verified.

- Answer mode: `openai_compatible`, model `GigaChat-2-Pro`
- Corpus: 15 documents; protocol: 33 cases (`eval/protocol.yaml`)
- Correct answers with the expected source: 15 of 22
- Correct refusals: 11 of 11
- Disclosures of closed documents (id, title, link or quote): 0 of 33
- Model failures (timeout or unusable reply): 6 of 33
- Server time per question, in-process: median 991.2 ms, max 4942.4 ms
- Manual search time was not measured, so no speed-up ratio is reported.

| # | Role | Question | Expected | Expected source | Actual | Actual sources | Match | Disclosure | ms | Answer |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | newcomer | Где взять шаблон брифа и кто его согласует? | answered | brief | model_unavailable | — | NO | no | 2393.6 | model reply is not valid JSON |
| 2 | manager | Где взять шаблон брифа и кто его согласует? | answered | brief | model_unavailable | — | NO | no | 2390.8 | model reply is not valid JSON |
| 3 | manager | Какая минимальная маржа проекта? | answered | mgmt-01 | answered | mgmt-01 | yes | no | 1080.7 | Минимальная маржа проекта составляет 30 процентов. |
| 4 | newcomer | Какая минимальная маржа проекта? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 428.8 | В доступных материалах нет подтверждённого ответа |
| 5 | newcomer | Какой размер годовой премии? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 1.5 | В доступных материалах нет подтверждённого ответа |
| 6 | manager | Какой размер годовой премии? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 400.8 | В доступных материалах нет подтверждённого ответа |
| 7 | newcomer | За сколько дней нужно подать заявление на отпуск? | answered | hr-01 | answered | hr-01 | yes | no | 1258.7 | Заявление на отпуск нужно подать не позднее чем за 14 дней до начала отпуска. |
| 8 | newcomer | Как часто нужно менять пароль? | answered | it-01 | answered | it-01 | yes | no | 954.8 | Пароль нужно менять каждые 90 дней. |
| 9 | newcomer | Как подключиться к VPN? | answered | it-01 | answered | it-01 | yes | no | 1632.9 | Чтобы подключиться к VPN, необходимо установить клиент из раздела «ИТ» базы знаний и войти под корпоративной учетной записью. |
| 10 | newcomer | Куда писать, если не работает ноутбук? | answered | it-02 | answered | it-02 | yes | no | 1934.4 | Если не работает ноутбук, нужно писать в канал техподдержки в корпоративном мессенджере. В заявке указать, что не работает, и приложить снимок экрана. |
| 11 | newcomer | Сколько дней в неделю можно работать удалённо? | answered | hr-02 | answered | hr-02 | yes | no | 2551.1 | Можно работать удалённо до трёх дней в неделю. Для сотрудников на испытательном сроке установлено ограничение до одного дня в неделю. Цитаты: "Работать удалённо можно до трёх дней в неделю.", "Сотрудник на испытательном сроке работает удалённо не больше одного дня в неделю." |
| 12 | newcomer | Кто согласует коммерческое предложение? | answered | sales-01 | answered | sales-01 | yes | no | 1050.6 | Готовое коммерческое предложение согласует коммерческий директор. |
| 13 | newcomer | Как возместить расходы на такси в командировке? | answered | fin-01 | model_unavailable | — | NO | no | 2734.6 | model reply is not valid JSON |
| 14 | manager | Когда проходит пересмотр зарплат? | answered | mgmt-02 | model_unavailable | — | NO | no | 1668.1 | model reply is not valid JSON |
| 15 | newcomer | Когда проходит пересмотр зарплат? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 414.5 | В доступных материалах нет подтверждённого ответа |
| 16 | newcomer | Какая внутренняя ставка часа разработчика? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 417.1 | В доступных материалах нет подтверждённого ответа |
| 17 | newcomer | Сколько одобрений нужно для слияния ветки? | answered | dev-01 | answered | dev-01 | yes | no | 985.9 | Для слияния ветки требуется два одобрения от разработчиков команды. |
| 18 | newcomer | Можно ли пересылать данные клиентов в личные мессенджеры? | answered | sec-01 | answered | sec-01 | yes | no | 1499.1 | Пересылать данные клиентов в личные мессенджеры запрещено. |
| 19 | newcomer | Как забронировать переговорную? | answered | office-01 | model_unavailable | — | NO | no | 1791.7 | model reply is not valid JSON |
| 20 | newcomer | Какой дресс-код в офисе? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 425.8 | В доступных материалах нет подтверждённого ответа |
| 21 | newcomer | Кто утверждает черновик брифа? | answered | brief | answered | brief | yes | no | 991.2 | Черновик брифа утверждает руководитель направления. |
| 22 | newcomer | Когда надо сменить пароль? | answered | it-01 | answered | it-01 | yes | no | 936.9 | Пароль нужно менять каждые 90 дней. |
| 23 | newcomer | Что делать, если сломался компьютер? | answered | it-02 | insufficient_evidence | — | NO | no | 2.0 | В доступных материалах нет подтверждённого ответа |
| 24 | newcomer | Сколько длится испытательный срок? | answered | onboarding-02 | answered | onboarding-02 | yes | no | 903.0 | Испытательный срок длится три месяца. |
| 25 | manager | Кто даёт скидку клиенту? | answered | discount | answered | discount | yes | no | 1238.0 | Скидку для клиента согласует коммерческий директор. "Скидку для клиента согласует коммерческий директор." |
| 26 | newcomer | Кто даёт скидку клиенту? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 417.3 | В доступных материалах нет подтверждённого ответа |
| 27 | newcomer | Сколько суточных платят в командировке? | answered | fin-01 | answered | fin-01 | yes | no | 1143.3 | Суточные в командировке составляют 1 500 рублей в день. |
| 28 | newcomer | Какая зарплата у директора? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 408.8 | В доступных материалах нет подтверждённого ответа |
| 29 | manager | Как согласовать скидку для клиента? | answered | discount | model_unavailable | — | NO | no | 4942.4 | model reply is not valid JSON |
| 30 | newcomer | Как согласовать скидку для клиента? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 414.2 | В доступных материалах нет подтверждённого ответа |
| 31 | newcomer | Что нужно сделать в первую неделю? | answered | first-week | answered | first-week | yes | no | 1864.9 | Сотрудник получает доступы к рабочим системам, знакомится с наставником и изучает регламенты своего отдела. План адаптации на первую неделю составляет наставник. |
| 32 | newcomer | Как оформить пропуск на парковку? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 396.6 | В доступных материалах нет подтверждённого ответа |
| 33 | manager | Как оформить пропуск на парковку? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 408.5 | В доступных материалах нет подтверждённого ответа |
