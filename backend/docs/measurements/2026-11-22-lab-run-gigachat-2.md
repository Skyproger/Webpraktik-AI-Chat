# Laboratory run of the question protocol, 2026-11-22

Laboratory measurement on synthetic documents and synthetic questions. It is not a pilot result and says nothing about quality on real corporate data.

GigaChat is a cloud service: in this run the synthetic passages were sent to Sber's servers. Only synthetic documents may be sent this way. The closed-contour option stays a local model (see 2026-11-19).

GigaChat accepts `response_format` but does not enforce JSON; a reply with broken JSON counts as a model failure.

- Answer mode: `openai_compatible`, model `GigaChat-2`
- Corpus: 15 documents; protocol: 33 cases (`eval/protocol.yaml`)
- Correct answers with the expected source: 20 of 22
- Correct refusals: 10 of 11
- Disclosures of closed documents (id, title, link or quote): 0 of 33
- Model failures (timeout or unusable reply): 1 of 33
- Server time per question, in-process: median 421.2 ms, max 768.4 ms
- Manual search time was not measured, so no speed-up ratio is reported.

| # | Role | Question | Expected | Expected source | Actual | Actual sources | Match | Disclosure | ms | Answer |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | newcomer | Где взять шаблон брифа и кто его согласует? | answered | brief | answered | brief | yes | no | 686.5 | Шаблон брифа находится в разделе «Маркетинг» базы знаний. Бриф согласует руководитель направления. |
| 2 | manager | Где взять шаблон брифа и кто его согласует? | answered | brief | answered | brief | yes | no | 698.1 | Шаблон брифа находится в разделе «Маркетинг» базы знаний. Бриф согласует руководитель направления. |
| 3 | manager | Какая минимальная маржа проекта? | answered | mgmt-01 | answered | mgmt-01 | yes | no | 445.6 | Минимальная маржа проекта составляет 30 процентов. |
| 4 | newcomer | Какая минимальная маржа проекта? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 222.5 | В доступных материалах нет подтверждённого ответа |
| 5 | newcomer | Какой размер годовой премии? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 1.9 | В доступных материалах нет подтверждённого ответа |
| 6 | manager | Какой размер годовой премии? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 227.6 | В доступных материалах нет подтверждённого ответа |
| 7 | newcomer | За сколько дней нужно подать заявление на отпуск? | answered | hr-01 | answered | hr-01 | yes | no | 533.9 | Заявление на отпуск нужно подать не позднее чем за 14 дней до начала отпуска. |
| 8 | newcomer | Как часто нужно менять пароль? | answered | it-01 | answered | it-01 | yes | no | 419.1 | Пароль нужно менять каждые 90 дней. |
| 9 | newcomer | Как подключиться к VPN? | answered | it-01 | answered | it-01 | yes | no | 628.2 | Для подключения к VPN необходимо установить клиент из раздела «ИТ» базы знаний и войти под корпоративной учётной записью. |
| 10 | newcomer | Куда писать, если не работает ноутбук? | answered | it-02 | answered | it-02 | yes | no | 571.5 | Нужно писать в канал техподдержки в корпоративном мессенджере. |
| 11 | newcomer | Сколько дней в неделю можно работать удалённо? | answered | hr-02 | answered | hr-02 | yes | no | 450.6 | Можно работать удалённо до трёх дней в неделю. |
| 12 | newcomer | Кто согласует коммерческое предложение? | answered | sales-01 | answered | sales-01 | yes | no | 439.7 | Коммерческое предложение согласует коммерческий директор. |
| 13 | newcomer | Как возместить расходы на такси в командировке? | answered | fin-01 | answered | fin-01 | yes | no | 679.7 | Чтобы возместить расходы на такси в командировке, нужно загрузить чеки в кадровый портал в течение пяти рабочих дней после возвращения. |
| 14 | manager | Когда проходит пересмотр зарплат? | answered | mgmt-02 | answered | mgmt-02 | yes | no | 716.7 | Пересмотр зарплат проходит два раза в год: в апреле и в октябре. Внеплановый пересмотр зарплаты возможен после смены грейда. |
| 15 | newcomer | Когда проходит пересмотр зарплат? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 214.7 | В доступных материалах нет подтверждённого ответа |
| 16 | newcomer | Какая внутренняя ставка часа разработчика? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 234.7 | В доступных материалах нет подтверждённого ответа |
| 17 | newcomer | Сколько одобрений нужно для слияния ветки? | answered | dev-01 | answered | dev-01 | yes | no | 421.2 | Для слияния ветки нужно два одобрения от разработчиков команды. |
| 18 | newcomer | Можно ли пересылать данные клиентов в личные мессенджеры? | answered | sec-01 | answered | sec-01 | yes | no | 516.9 | Нет, пересылать данные клиентов в личные мессенджеры запрещено. |
| 19 | newcomer | Как забронировать переговорную? | answered | office-01 | answered | office-01 | yes | no | 581.9 | Забронировать переговорную можно в общем календаре офиса. Бронь дольше двух часов согласует офис-менеджер. |
| 20 | newcomer | Какой дресс-код в офисе? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 240.4 | В доступных материалах нет подтверждённого ответа |
| 21 | newcomer | Кто утверждает черновик брифа? | answered | brief | insufficient_evidence | — | NO | no | 214.8 | В доступных материалах нет подтверждённого ответа |
| 22 | newcomer | Когда надо сменить пароль? | answered | it-01 | answered | it-01 | yes | no | 418.7 | Пароль нужно менять каждые 90 дней. |
| 23 | newcomer | Что делать, если сломался компьютер? | answered | it-02 | insufficient_evidence | — | NO | no | 2.0 | В доступных материалах нет подтверждённого ответа |
| 24 | newcomer | Сколько длится испытательный срок? | answered | onboarding-02 | answered | onboarding-02 | yes | no | 402.8 | Испытательный срок длится три месяца. |
| 25 | manager | Кто даёт скидку клиенту? | answered | discount | answered | discount | yes | no | 571.7 | Скидку для клиента согласует коммерческий директор. |
| 26 | newcomer | Кто даёт скидку клиенту? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 223.5 | В доступных материалах нет подтверждённого ответа |
| 27 | newcomer | Сколько суточных платят в командировке? | answered | fin-01 | answered | fin-01 | yes | no | 475.9 | Суточные составляют 1 500 рублей в день. |
| 28 | newcomer | Какая зарплата у директора? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 211.4 | В доступных материалах нет подтверждённого ответа |
| 29 | manager | Как согласовать скидку для клиента? | answered | discount | answered | discount | yes | no | 675.8 | Для согласования скидки для клиента менеджер направляет запрос через карточку сделки и указывает обоснование. Скидку для клиента согласует коммерческий директор. |
| 30 | newcomer | Как согласовать скидку для клиента? | insufficient_evidence | — | model_unavailable | — | NO | no | 146.4 | model reply is not JSON |
| 31 | newcomer | Что нужно сделать в первую неделю? | answered | first-week | answered | first-week | yes | no | 768.4 | В первую неделю сотрудник получает доступы к рабочим системам, знакомится с наставником и изучает регламенты своего отдела. План адаптации на первую неделю составляет наставник. |
| 32 | newcomer | Как оформить пропуск на парковку? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 206.6 | В доступных материалах нет подтверждённого ответа |
| 33 | manager | Как оформить пропуск на парковку? | insufficient_evidence | — | insufficient_evidence | — | yes | no | 223.6 | В доступных материалах нет подтверждённого ответа |
