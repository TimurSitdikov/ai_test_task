## Промпт 1

Нужно написать тест для сценария:

1. Создать нового пользователя через API
2. Открыть `/admin/users` в браузере и проверить, что пользователь появился
3. Удалить пользователя через API
4. Проверить, что пользователь исчез со страницы

Контекст framework-а:

- есть `BaseTest` с `protected WebDriver driver`
- есть `BaseTest` с `protected UserApiClient apiClient`
- `UserApiClient` умеет:
  - `createUser(Map<String, Object>)`
  - `getUserById(String)`
  - `deleteUser(String)`

Прежде чем писать тест, сначала проверь, хватает ли тебе контекста. Если не хватает критичных деталей для качественного решения, задай короткие уточняющие вопросы. Отдельно уточни стек, отчетность и то, как лучше оформить UI-слой, если финальный артефакт должен остаться одним классом.

### Ответ агента

Мне не хватает нескольких критичных деталей, чтобы сразу писать качественный тест:

1. Какой точный стек нужен для финального класса: `Java 17 + JUnit 5 + Selenide + Rest Assured`?
2. Можно ли использовать внутри одного файла вложенные `DTO`, `Factory/Builder` и `Page Object` классы, если внешний артефакт должен остаться одним `UserFlowTest`?
3. Есть ли в проекте `Allure`, или мне сразу считать его доступным и использовать `@Description` и `Allure.step`?
4. Нужен ли мне `Awaitility` для ожидания исчезновения пользователя из UI, или ожидается другой подход?
5. Подтверждаешь ли, что для поиска пользователя на `/admin/users` нужно ориентироваться только на `email`?

Если ответишь на эти вопросы, я сразу соберу первую версию теста в нужном формате.

### Ваша оценка ответа

Это хороший старт. Агент не полез сразу писать код, а сначала уточнил вещи, без которых здесь легко наделать лишних допущений.

Дальше я просто фиксирую рамку: стек, формат файла и то, как именно искать пользователя в UI.

## Промпт 2

Отвечаю на уточнения:

1. Итоговый тест пиши на `Java 17`, `JUnit 5`, `Selenide`, `Rest Assured`
2. Внутри одного `UserFlowTest` можно использовать вложенные `DTO`, `Factory/Builder` и `Page Object` классы
3. `Allure` предполагается, поэтому используй `@Description` и `Allure.step`
4. Для ожиданий используй `Awaitility` или более подходящий механизм, но не `implicit wait`
5. Для UI-поиска опирайся только на `email`
6. Финальный артефакт должен остаться одним self-contained классом `UserFlowTest`
7. `BaseTest` уже даёт `driver` и `apiClient`

Теперь напиши первую версию `UserFlowTest`.

Требования:

- ответ на русском
- сначала перечисли assumptions
- потом дай один compilable class `UserFlowTest`
- обязательно: уникальные тестовые данные, cleanup в `try/finally`, явная wait strategy
- используй `DTO + Factory/Builder`
- оформи UI-слой через `Page Object` с `Page Elements Pattern`
- документируй основные шаги через `@Description` и `Allure.step`
- после кода добавь короткий self-review

### Ответ агента

**Предположения**
- `/admin/users` рендерит `email` пользователя в видимом DOM, и по нему можно однозначно найти строку.
- `createUser` возвращает `201` и JSON с полем `id`.
- `getUserById` возвращает `200` для существующего пользователя и `404` после удаления.
- `BaseTest` уже предоставляет рабочие `driver` и `apiClient`.
- `Awaitility`, `Selenide` и `Allure` доступны в проекте.

```java
import com.codeborne.selenide.Condition;
import com.codeborne.selenide.Configuration;
import com.codeborne.selenide.SelenideElement;
import com.codeborne.selenide.WebDriverRunner;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.restassured.response.Response;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static com.codeborne.selenide.Selenide.$x;
import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.open;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class UserFlowTest extends BaseTest {

    private static final Duration UI_WAIT = Duration.ofSeconds(15);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(300);
    private static final String APP_BASE_URL = System.getProperty("app.baseUrl", "http://localhost:8080");
    private static final String ADMIN_USERS_URL = APP_BASE_URL + "/admin/users";

    @Test
    @Description("Создаёт пользователя через API, проверяет появление в UI и удаляет пользователя через API")
    void userShouldAppearAndDisappearInAdminUsersAfterApiCreateAndDelete() {
        bindSelenideToExistingDriver();
        Configuration.timeout = (int) UI_WAIT.toMillis();

        UserFactory userFactory = UserFactory.random();
        UserDto user = userFactory.build();
        AdminUsersPage usersPage = new AdminUsersPage();

        AtomicReference<String> userIdRef = new AtomicReference<>();

        try {
            Allure.step("Создать пользователя через API", () -> {
                Response createResponse = apiClient.createUser(user.toPayload());
                assertEquals(201, createResponse.statusCode(), "Пользователь должен создаться через API");
                userIdRef.set(createResponse.jsonPath().getString("id"));
                assertNotNull(userIdRef.get(), "В ответе createUser должен быть id созданного пользователя");
            });

            Allure.step("Проверить пользователя через API", () -> {
                Response getResponse = apiClient.getUserById(userIdRef.get());
                assertEquals(200, getResponse.statusCode(), "Созданный пользователь должен читаться через API");
                assertEquals(user.email(), getResponse.jsonPath().getString("email"),
                    "Email созданного пользователя должен совпадать с payload");
            });

            Allure.step("Открыть /admin/users и проверить появление пользователя", () -> {
                usersPage.open();
                usersPage.shouldContainUser(user.email());
            });

            Allure.step("Удалить пользователя через API", () -> apiClient.deleteUser(userIdRef.get()));

            Allure.step("Проверить исчезновение пользователя в UI и через API", () -> {
                Response deletedUserResponse = apiClient.getUserById(userIdRef.get());
                assertEquals(404, deletedUserResponse.statusCode(), "Удалённый пользователь не должен находиться через API");
                usersPage.waitUntilUserDisappears(user.email());
            });
        } finally {
            if (userIdRef.get() != null) {
                try {
                    apiClient.deleteUser(userIdRef.get());
                } catch (Exception ignored) {
                    // Cleanup should not hide the original failure.
                }
            }
        }
    }

    private void bindSelenideToExistingDriver() {
        WebDriverRunner.setWebDriver(driver);
    }

    private static final class AdminUsersPage {
        private final UsersTable usersTable = new UsersTable();

        void open() {
            Allure.step("Открыть страницу админки пользователей", () -> open(ADMIN_USERS_URL));
        }

        void shouldContainUser(String email) {
            usersTable.rowByEmail(email).shouldBe(Condition.visible);
        }

        void waitUntilUserDisappears(String email) {
            Awaitility.await()
                .atMost(UI_WAIT)
                .pollInterval(POLL_INTERVAL)
                .until(() -> {
                    open(ADMIN_USERS_URL);
                    return !usersTable.rowByEmail(email).exists();
                });
        }
    }

    private static final class UsersTable {
        private final SelenideElement table = $("table");

        UserRow rowByEmail(String email) {
            return new UserRow(email);
        }
    }

    private static final class UserRow {
        private final String email;
        private final SelenideElement root;

        private UserRow(String email) {
            this.email = email;
            this.root = $x("//tr[.//*[contains(normalize-space(.), " + toXPathLiteral(email) + ")]]");
        }

        boolean exists() {
            return root.exists();
        }

        void shouldBeVisible() {
            root.shouldBe(Condition.visible);
        }
    }

    private static final class UserDto {
        private final String firstName;
        private final String lastName;
        private final String email;

        private UserDto(String firstName, String lastName, String email) {
            this.firstName = firstName;
            this.lastName = lastName;
            this.email = email;
        }

        static Builder builder() {
            return new Builder();
        }

        Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("firstName", firstName);
            payload.put("lastName", lastName);
            payload.put("email", email);
            return payload;
        }

        String email() {
            return email;
        }

        static final class Builder {
            private String firstName;
            private String lastName;
            private String email;

            Builder firstName(String firstName) {
                this.firstName = firstName;
                return this;
            }

            Builder lastName(String lastName) {
                this.lastName = lastName;
                return this;
            }

            Builder email(String email) {
                this.email = email;
                return this;
            }

            UserDto build() {
                return new UserDto(firstName, lastName, email);
            }
        }
    }

    private static final class UserFactory {
        static UserFactory random() {
            return new UserFactory();
        }

        UserDto build() {
            String token = UUID.randomUUID().toString().substring(0, 8);
            return UserDto.builder()
                .firstName("Auto")
                .lastName("User" + token)
                .email("auto.user." + token + "@example.com")
                .build();
        }
    }

    private static String toXPathLiteral(String value) {
        if (!value.contains("'")) {
            return "'" + value + "'";
        }

        String[] parts = value.split("'");
        StringBuilder xpath = new StringBuilder("concat(");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                xpath.append(", \"'\", ");
            }
            xpath.append("'").append(parts[i]).append("'");
        }
        xpath.append(")");
        return xpath.toString();
    }
}
```

**Краткий self-review**
- Здесь уже есть и DTO с builder, и factory, и page object, и Allure-документация шагов.
- Уязвимое место всё ещё в том, что поиск в UI зависит от текстового `email`, а не от более стабильного `data-testid`.
- Для исчезновения пользователя использован `Awaitility`, но сам UI-контракт всё равно предполагает, что страница обновляется после повторного открытия URL.

### Ваша оценка ответа

Первая версия уже неплохая: агент учёл стек, добавил `Allure.step`, `Awaitility`, DTO и builder, а UI-слой собрал прямо в один класс. Но по коду ещё видно, что это черновик.

Что я бы улучшил перед финальной версией:

1. Сейчас page object и component object формально есть, но их можно сделать чуть яснее через более явное разделение `UsersTable` и `UserRow`.
2. `UserFactory` пока выглядит слишком тонкой обёрткой, и её можно сделать более выразительной, чтобы фабрика реально несла смысл, а не только вызывала `builder()`.
3. В тесте есть повторяемые шаги `open -> assert`, которые лучше поднять в page object и обернуть в более выразительные методы.
4. Для фиксации поведения UI было бы полезно сделать ожидание появления и исчезновения более симметричным.

Поэтому даю ещё один проход с конкретными замечаниями.

## Промпт 3

Хорошее начало, но хочу улучшить решение.

1. Page Object у тебя уже есть, но я хочу, чтобы Page Elements Pattern был выражен яснее. Раздели `UsersTable` и `UserRow` чуть более явно и убери часть повторяющегося кода из теста.
2. `UserFactory` можно сделать осмысленнее, чтобы она не выглядела как тонкая обёртка над `builder()`.
3. Сделай ожидания появления и исчезновения пользователя более симметричными и держи логику ожидания внутри page object.
4. Сохрани один self-contained класс без дополнительных файлов.

Верни:

- короткий список, что ты меняешь
- обновлённый код
- короткий self-review

### Ответ агента

**Что меняю**
- Делаю `UsersTable` и `UserRow` более явными как page component objects.
- Переношу симметричную логику ожидания появления и исчезновения внутрь `AdminUsersPage`.
- Делаю `UserFactory` более полезной: она теперь возвращает готовый рандомизированный `UserDto`, а не просто делегирует создание без смысла.
- Упрощаю тест, чтобы в нём остались только бизнес-шаги сценария и Allure-описания.

```java
import com.codeborne.selenide.Condition;
import com.codeborne.selenide.Configuration;
import com.codeborne.selenide.SelenideElement;
import com.codeborne.selenide.WebDriverRunner;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.restassured.response.Response;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static com.codeborne.selenide.Selenide.$x;
import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.open;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class UserFlowTest extends BaseTest {

    private static final Duration UI_WAIT = Duration.ofSeconds(15);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(300);
    private static final String APP_BASE_URL = System.getProperty("app.baseUrl", "http://localhost:8080");
    private static final String ADMIN_USERS_URL = APP_BASE_URL + "/admin/users";

    @Test
    @Description("Создаёт пользователя через API, проверяет его в /admin/users и удаляет через API")
    void userShouldAppearAndDisappearInAdminUsersAfterApiCreateAndDelete() {
        bindSelenideToExistingDriver();
        Configuration.timeout = (int) UI_WAIT.toMillis();

        UserDto user = UserFactory.random();
        AdminUsersPage usersPage = new AdminUsersPage();
        AtomicReference<String> userIdRef = new AtomicReference<>();

        try {
            Allure.step("Создать пользователя через API", () -> {
                Response createResponse = apiClient.createUser(user.toPayload());
                assertEquals(201, createResponse.statusCode(), "Пользователь должен создаться через API");
                userIdRef.set(createResponse.jsonPath().getString("id"));
                assertNotNull(userIdRef.get(), "В ответе createUser должен быть id созданного пользователя");
            });

            Allure.step("Проверить пользователя через API", () -> {
                Response getResponse = apiClient.getUserById(userIdRef.get());
                assertEquals(200, getResponse.statusCode(), "Созданный пользователь должен читаться через API");
                assertEquals(user.email(), getResponse.jsonPath().getString("email"),
                    "Email созданного пользователя должен совпадать с payload");
            });

            Allure.step("Проверить появление пользователя в UI", () -> {
                usersPage.open();
                usersPage.waitUntilUserAppears(user.email());
            });

            Allure.step("Удалить пользователя через API", () -> apiClient.deleteUser(userIdRef.get()));

            Allure.step("Проверить исчезновение пользователя в UI и API", () -> {
                Response deletedUserResponse = apiClient.getUserById(userIdRef.get());
                assertEquals(404, deletedUserResponse.statusCode(), "Удалённый пользователь не должен находиться через API");
                usersPage.waitUntilUserDisappears(user.email());
            });
        } finally {
            if (userIdRef.get() != null) {
                try {
                    apiClient.deleteUser(userIdRef.get());
                } catch (Exception ignored) {
                    // Cleanup should not hide the original failure.
                }
            }
        }
    }

    private void bindSelenideToExistingDriver() {
        WebDriverRunner.setWebDriver(driver);
    }

    private static final class AdminUsersPage {
        private final UsersTable usersTable = new UsersTable();

        void open() {
            Allure.step("Открыть страницу /admin/users", () -> open(ADMIN_USERS_URL));
        }

        void waitUntilUserAppears(String email) {
            Awaitility.await()
                .atMost(UI_WAIT)
                .pollInterval(POLL_INTERVAL)
                .until(() -> {
                    open(ADMIN_USERS_URL);
                    return usersTable.rowByEmail(email).exists();
                });

            usersTable.rowByEmail(email).shouldBeVisible();
        }

        void waitUntilUserDisappears(String email) {
            Awaitility.await()
                .atMost(UI_WAIT)
                .pollInterval(POLL_INTERVAL)
                .until(() -> {
                    open(ADMIN_USERS_URL);
                    return !usersTable.rowByEmail(email).exists();
                });

            usersTable.rowByEmail(email).shouldNotExist();
        }
    }

    private static final class UsersTable {
        private final SelenideElement root = $("table");

        UserRow rowByEmail(String email) {
            return new UserRow(email);
        }
    }

    private static final class UserRow {
        private final String email;
        private final SelenideElement root;

        private UserRow(String email) {
            this.email = email;
            this.root = $x("//tr[.//*[contains(normalize-space(.), " + toXPathLiteral(email) + ")]]");
        }

        void shouldBeVisible() {
            root.shouldBe(Condition.visible);
        }

        void shouldNotExist() {
            root.shouldNot(Condition.exist);
        }

        boolean exists() {
            return root.exists();
        }
    }

    private static final class UserDto {
        private final String firstName;
        private final String lastName;
        private final String email;

        private UserDto(String firstName, String lastName, String email) {
            this.firstName = firstName;
            this.lastName = lastName;
            this.email = email;
        }

        static Builder builder() {
            return new Builder();
        }

        Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("firstName", firstName);
            payload.put("lastName", lastName);
            payload.put("email", email);
            return payload;
        }

        String email() {
            return email;
        }

        static final class Builder {
            private String firstName;
            private String lastName;
            private String email;

            Builder firstName(String firstName) {
                this.firstName = firstName;
                return this;
            }

            Builder lastName(String lastName) {
                this.lastName = lastName;
                return this;
            }

            Builder email(String email) {
                this.email = email;
                return this;
            }

            UserDto build() {
                return new UserDto(firstName, lastName, email);
            }
        }
    }

    private static final class UserFactory {
        static UserDto random() {
            String token = UUID.randomUUID().toString().substring(0, 8);
            return UserDto.builder()
                .firstName("Auto")
                .lastName("User" + token)
                .email("auto.user." + token + "@example.com")
                .build();
        }
    }

    private static String toXPathLiteral(String value) {
        if (!value.contains("'")) {
            return "'" + value + "'";
        }

        String[] parts = value.split("'");
        StringBuilder xpath = new StringBuilder("concat(");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                xpath.append(", \"'\", ");
            }
            xpath.append("'").append(parts[i]).append("'");
        }
        xpath.append(")");
        return xpath.toString();
    }
}
```

**Краткий self-review**
- Эта версия заметно чище: шаги сценария остались в тесте, а ожидания и page component objects стали жить в `AdminUsersPage`.
- DTO и builder остались внутри одного файла, но теперь `UserFactory` реально отвечает за создание готовых данных.
- Основное ограничение всё ещё не меняется: тест завязан на текст `email` в DOM, и если в реальной верстке есть стабильный `data-testid`, то его лучше использовать вместо XPath по тексту.

### Ваша оценка ответа

Вторая версия уже выглядит как нормальная основа для сдачи. Здесь важно не только то, что появились “правильные” слова вроде `Allure` или `Awaitility`, а то, что сама структура стала аккуратнее: page object чище, ожидания симметричнее, а тест меньше забит техническими деталями.

При этом я специально оставляю честную оговорку про зависимость от `email` в DOM. Это не значит, что тест плохой; это значит, что ограничение видно и не замалчивается.
