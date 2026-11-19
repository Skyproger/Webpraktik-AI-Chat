package ru.webpraktik.assistant;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * HTML pages: login (the interface has no login screen), document pages opened from source
 * links, and the entry page. Document pages apply the same role check as the search.
 */
@RestController
public class PageController {

    private static final MediaType HTML = MediaType.parseMediaType("text/html;charset=UTF-8");
    private static final String STYLE = """
            <style>
            body{font:16px/1.55 system-ui,sans-serif;color:#1c2330;background:#f5f6f8;margin:0}
            main{max-width:760px;margin:40px auto;padding:32px 36px;background:#fff;border:1px solid #e2e5ea;border-radius:12px}
            h1{font-size:24px;margin:0 0 4px} h2{font-size:18px;margin:28px 0 8px} .muted{color:#6b7482;font-size:14px}
            section{padding:2px 12px;margin:0 -12px;border-radius:8px} section:target{background:#fff4c2}
            label{display:block;margin:16px 0 4px;font-size:14px} select,input{font:inherit;padding:8px 10px;width:100%;box-sizing:border-box;border:1px solid #c9ced6;border-radius:8px}
            button{font:inherit;margin-top:20px;padding:9px 18px;border:0;border-radius:8px;background:#2456d6;color:#fff;cursor:pointer}
            .error{color:#b3261e} a{color:#2456d6} ul{padding-left:22px}
            </style>""";

    private final Settings settings;
    private final Store store;
    private final Users users;
    private final SessionStore sessions;

    public PageController(Settings settings, Store store, Users users, SessionStore sessions) {
        this.settings = settings;
        this.store = store;
        this.users = users;
        this.sessions = sessions;
    }

    @GetMapping("/")
    public ResponseEntity<?> home(HttpServletRequest request) {
        Optional<Users.User> user = sessions.user(request);
        if (user.isEmpty()) {
            return redirect("/login");
        }
        if (!settings.frontendDist.isEmpty()) {
            Path index = Path.of(settings.frontendDist, "index.html");
            if (Files.isRegularFile(index)) {
                return ResponseEntity.ok().contentType(HTML).body(new FileSystemResource(index));
            }
        }
        StringBuilder list = new StringBuilder();
        for (Store.DocumentInfo document : store.listDocuments(user.get().role())) {
            list.append("<li><a href=\"").append(esc(document.url())).append("\">").append(esc(document.title()))
                    .append("</a> <span class=\"muted\">версия ").append(esc(document.version())).append("</span></li>");
        }
        return page(200, "Демо-сервер ассистента", """
                <h1>Демо-сервер ассистента</h1>
                <p class="muted">Вы вошли как %s. Интерфейс чата на этом адресе не подключён (FRONTEND_DIST не задан).</p>
                <h2>Доступные учебные документы</h2>
                <ul>%s</ul>
                <form method="post" action="/logout"><button>Сменить пользователя</button></form>
                """.formatted(esc(user.get().name()), list));
    }

    @GetMapping("/login")
    public ResponseEntity<?> loginPage(@RequestParam(required = false) String error) {
        StringBuilder options = new StringBuilder();
        for (Users.User user : users.all()) {
            options.append("<option value=\"").append(esc(user.login())).append("\">").append(esc(user.name()))
                    .append(" — ").append(esc(user.login())).append("</option>");
        }
        return page(200, "Вход", """
                <h1>Вход в демо</h1>
                <p class="muted">Учебные учётные записи. Данные синтетические.</p>
                %s
                <form method="post" action="/login">
                  <label for="login">Учётная запись</label><select id="login" name="login">%s</select>
                  <label for="password">Пароль</label><input id="password" name="password" type="password" required autofocus>
                  <button>Войти</button>
                </form>
                """.formatted(error == null ? "" : "<p class=\"error\">Неверный логин или пароль.</p>", options));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(HttpServletRequest request, @RequestParam(required = false) String login,
                                   @RequestParam(required = false) String password) {
        Optional<Users.User> user = users.authenticate(login, password);
        if (user.isEmpty()) {
            return redirect("/login?error");
        }
        sessions.end(SessionStore.token(request));
        String token = sessions.create(user.get());
        return ResponseEntity.status(303).location(URI.create(settings.frontendUrl))
                .header(HttpHeaders.SET_COOKIE,
                        ApiController.sessionCookie(token, settings, sessions.ttl().toSeconds()).toString())
                .build();
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request) {
        sessions.end(SessionStore.token(request));
        return ResponseEntity.status(303).location(URI.create("/login"))
                .header(HttpHeaders.SET_COOKIE, ApiController.sessionCookie("", settings, 0).toString())
                .build();
    }

    @GetMapping("/documents/{id}")
    public ResponseEntity<?> document(HttpServletRequest request, @PathVariable String id) {
        Optional<Users.User> user = sessions.user(request);
        if (user.isEmpty()) {
            return redirect("/login");
        }
        Store.StoredDocument document = store.getDocument(id, user.get().role());
        if (document == null) {
            // The same page for a missing and for a closed document.
            return page(404, "Документ недоступен", "<h1>Документ недоступен</h1>"
                    + "<p>Документ не найден среди доступных вам материалов.</p>");
        }
        StringBuilder body = new StringBuilder();
        body.append("<h1>").append(esc(document.title())).append("</h1><p class=\"muted\">Учебный документ · версия ")
                .append(esc(document.version())).append("</p>");
        for (Corpus.Section section : document.sections()) {
            body.append("<section id=\"").append(section.anchor()).append("\">");
            if (!section.heading().isEmpty()) {
                body.append("<h2>").append(esc(section.heading())).append("</h2>");
            }
            body.append(renderText(section.text())).append("</section>");
        }
        return page(200, document.title(), body.toString());
    }

    private static String renderText(String text) {
        StringBuilder html = new StringBuilder();
        for (String block : text.split("\\R\\s*\\R")) {
            String[] lines = block.strip().split("\\R");
            boolean list = lines.length > 0 && java.util.Arrays.stream(lines).allMatch(l -> l.strip().matches("^([-*•]|\\d+[.)])\\s+.*"));
            if (list) {
                html.append("<ul>");
                for (String line : lines) {
                    html.append("<li>").append(esc(line.strip().replaceFirst("^([-*•]|\\d+[.)])\\s+", ""))).append("</li>");
                }
                html.append("</ul>");
            } else {
                html.append("<p>").append(esc(String.join(" ", lines))).append("</p>");
            }
        }
        return html.toString();
    }

    private static ResponseEntity<?> redirect(String location) {
        return ResponseEntity.status(303).location(URI.create(location)).build();
    }

    private static ResponseEntity<?> page(int status, String title, String body) {
        String html = "<!doctype html><html lang=\"ru\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>" + esc(title)
                + "</title>" + STYLE + "</head><body><main>" + body + "</main></body></html>";
        return ResponseEntity.status(status).contentType(HTML).body(html);
    }

    private static String esc(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
