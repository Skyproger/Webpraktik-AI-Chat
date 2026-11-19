package ru.webpraktik.assistant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** Synthetic demo accounts from corpus/users.yaml. One shared password from DEMO_PASSWORD. */
public final class Users {

    public record User(String login, String name, String role) {
    }

    private final Map<String, User> byLogin;
    private final byte[] password;

    private Users(Map<String, User> byLogin, String password) {
        this.byLogin = byLogin;
        this.password = password.getBytes(StandardCharsets.UTF_8);
    }

    public static Users load(Path path, String password) {
        Object loaded;
        try {
            loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException(path + ": cannot read accounts: " + e.getMessage());
        }
        if (!(loaded instanceof Map<?, ?> root) || !(root.get("users") instanceof List<?> items) || items.isEmpty()) {
            throw new IllegalArgumentException(path + ": 'users' must be a non-empty list");
        }
        Map<String, User> users = new LinkedHashMap<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> fields) || !(fields.get("login") instanceof String login)
                    || !(fields.get("name") instanceof String name) || !(fields.get("role") instanceof String role)) {
                throw new IllegalArgumentException(path + ": every user needs 'login', 'name' and 'role'");
            }
            if (users.put(login, new User(login, name, role)) != null) {
                throw new IllegalArgumentException(path + ": login '" + login + "' is repeated");
            }
        }
        return new Users(users, password);
    }

    public Collection<User> all() {
        return byLogin.values();
    }

    public Optional<User> authenticate(String login, String candidate) {
        User user = login == null ? null : byLogin.get(login);
        boolean matches = candidate != null
                && MessageDigest.isEqual(password, candidate.getBytes(StandardCharsets.UTF_8));
        return user != null && matches ? Optional.of(user) : Optional.empty();
    }
}
