# Запуск с локальной моделью на Windows 11

Компьютер: Windows 11, видеокарта NVIDIA с 16 ГБ памяти (RTX 5080 подходит).
Всё работает на этом компьютере. Вопросы и тексты документов никуда не уходят.

Модель: `t-tech/T-lite-it-2.1` от Т-Банка, лицензия Apache 2.0, 8 млрд параметров.
Мы берём вариант `Q8_0` с Hugging Face, файл весит 8,7 ГБ.
Модель запускает программа [Ollama](https://ollama.com). Наш сервер обращается к Ollama по адресу
`http://127.0.0.1:11434/v1`.

Все команды вводи в PowerShell.

## 1. Установить программы (один раз)

```powershell
winget install Git.Git
winget install EclipseAdoptium.Temurin.21.JDK
winget install OpenJS.NodeJS.LTS
winget install Ollama.Ollama
```

Закрой PowerShell и открой снова. Проверь версии:

```powershell
java -version     # должно быть 21.x
node -v           # 22.12 или новее
ollama -v
```

## 2. Скачать модель (один раз, 8,7 ГБ)

```powershell
ollama pull hf.co/t-tech/T-lite-it-2.1-GGUF:Q8_0
ollama run hf.co/t-tech/T-lite-it-2.1-GGUF:Q8_0 "Ответь одним словом: столица России?"
ollama ps
```

Модель качается с Hugging Face: сервер моделей Ollama (`registry.ollama.ai`) у нас не отвечал
(`TLS handshake timeout`).

В колонке `PROCESSOR` команда `ollama ps` должна показать `100% GPU`.
Если там `CPU`, обнови драйвер NVIDIA.

Ollama выгружает модель из памяти через 5 минут без вопросов. После этого первый вопрос ждёт,
пока модель загрузится снова. Чтобы на показе модель всё время была в памяти, выполни:

```powershell
setx OLLAMA_KEEP_ALIVE 24h
```

Потом закрой Ollama через значок в трее и запусти её снова.

## 3. Скачать проект и собрать интерфейс (один раз и после каждого `git pull`)

```powershell
git clone https://github.com/Skyproger/GRANT.git
cd GRANT
git switch backend
npm ci
Set-Content .env.local "VITE_ASK_URL=/api/ask"
npm run build
```

## 4. Настроить и собрать сервер (один раз, сборку повторять после `git pull`)

```powershell
cd backend
Copy-Item .env.example .env
notepad .env
```

Впиши в `.env` эти строки и сохрани файл:

```
DEMO_PASSWORD=<придумай пароль для демо-аккаунтов>
FRONTEND_DIST=../dist
LLM_PROVIDER=openai_compatible
LLM_BASE_URL=http://127.0.0.1:11434/v1
LLM_MODEL=hf.co/t-tech/T-lite-it-2.1-GGUF:Q8_0
```

Собери сервер:

```powershell
.\mvnw.cmd -q -DskipTests package
```

## 5. Запустить

Ollama должна работать (значок в трее). Из папки `backend` выполни:

```powershell
java -jar target\assistant-backend.jar
```

Дождись строки `Model hf.co/t-tech/T-lite-it-2.1-GGUF:Q8_0 is ready`. При старте сервер задаёт модели один
короткий вопрос. Так модель загружается заранее, и первый вопрос пользователя не ждёт.

Открой <http://127.0.0.1:8080/>. Аккаунты: `newcomer` (новичок) и `manager` (менеджер),
пароль из `.env`. Чтобы сменить пользователя, открой <http://127.0.0.1:8080/login>.
Сервер останавливается клавишами `Ctrl+C`.

Проверь сценарий показа:

1. `newcomer` спрашивает «Где взять шаблон брифа и кто его согласует?». Ассистент отвечает и даёт
   ссылку на «Работа с брифами».
2. `newcomer` спрашивает «Как согласовать скидку для клиента?». Ассистент отвечает
   «В доступных материалах нет подтверждённого ответа».
3. `manager` задаёт тот же вопрос. Ассистент отвечает и даёт ссылку на «Согласование клиентских скидок».

## 6. Прогнать 33 вопроса и сохранить отчёт

Из папки `backend` выполни:

```powershell
java -jar target\assistant-backend.jar eval --out docs\measurements\lab-run-t-lite.md
```

Последняя строка выглядит так: `answers 20/22, refusals 11/11, disclosures 0/33, model failures 0/33`.
Цифры у тебя будут свои. Переименуй файл в `ГГГГ-ММ-ДД-lab-run-t-lite.md` с датой прогона и
закоммить его или пришли файл разработчику 1. Это лабораторный замер на синтетических данных.

## Если что-то не работает

| Что видишь | Причина | Что сделать |
|---|---|---|
| `Model ... is not ready: model request failed: ConnectException` | Ollama не запущена | Запусти Ollama, перезапусти сервер |
| `Model ... is not ready: model request failed: HTTP 404` | Имя модели в `.env` не совпадает с `ollama list` | Скопируй имя из `ollama list` в `LLM_MODEL` |
| Интерфейс пишет «Не удалось получить ответ» | Модель не ответила за 12 секунд (`LLM_TIMEOUT_S`) | Проверь, что `ollama ps` показывает `100% GPU`, и задай вопрос снова |
| `Port 8080 was already in use` | Порт 8080 занят другой программой | Добавь `PORT=8090` в `.env` и открой `http://127.0.0.1:8090/` |
| После входа браузер снова открывает `/login` | Адрес открыт как `localhost`, а вход был на `127.0.0.1` | Везде пиши `127.0.0.1` |
| В окне PowerShell русский текст нечитаем | Кодировка консоли | Используй `eval --out ФАЙЛ` и открой файл |
