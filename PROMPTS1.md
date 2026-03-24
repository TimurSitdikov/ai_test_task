## Промпт 1

Проведи code review двух классов из фрагмента тестового framework-а для QA Automation. Нужен review в формате finding-first, на русском языке, с severity (`High/Medium/Low`) и фокусом на:

- correctness
- reliability
- maintainability
- readiness for parallel CI

Сначала перечисли замечания по `UserApiClient.java`, затем по `BaseTest.java`. Не начинай с длинного вступления. После списка замечаний добавь короткий блок `Рекомендуемые следующие шаги`.

Контекст:

```java
public class UserApiClient {
    private static UserApiClient instance;
    private final String baseUrl;
    private int timeout = 5000;

    private UserApiClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public static UserApiClient getInstance(String baseUrl) {
        if (instance == null) {
            instance = new UserApiClient(baseUrl);
        }
        return instance;
    }

    public Response createUser(Map<String, Object> payload) {
        return given()
            .baseUri(baseUrl)
            .contentType(ContentType.JSON)
            .body(payload)
            .when()
            .post("/api/v1/users");
    }

    public Response getUserById(String userId) {
        return given()
            .baseUri(baseUrl)
            .pathParam("id", userId)
            .when()
            .get("/api/v1/users/{id}");
    }

    public void deleteUser(String userId) {
        given()
            .baseUri(baseUrl)
            .when()
            .delete("/api/v1/users/" + userId);
    }
}
```

```java
@ExtendWith(SeleniumExtension.class)
public class BaseTest {

    protected WebDriver driver;
    protected UserApiClient apiClient;

    @BeforeEach
    void setUp() {
        System.setProperty("webdriver.chrome.driver", "/usr/local/bin/chromedriver");
        driver = new ChromeDriver();
        driver.manage().timeouts().implicitlyWait(Duration.ofSeconds(10));
        apiClient = UserApiClient.getInstance("http://localhost:8080");
    }

    @AfterEach
    void tearDown() {
        driver.quit();
    }
}
```

### Ответ агента

По видимому фрагменту я бы отметил такие проблемы.

## `UserApiClient.java`

- **High**: `getInstance(String baseUrl)` реализует singleton и сохраняет первый созданный экземпляр в статике. Это делает клиент общим для всех тестов и скрывает факт, что последующие вызовы с другим `baseUrl` будут проигнорированы.
- **Medium**: Поле `timeout` объявлено, но в коде нигде не используется. Это вводит в заблуждение: создаётся впечатление, что клиент поддерживает конфигурируемый timeout, хотя фактически это не так.
- **Medium**: Методы `createUser()` и `getUserById()` собирают запросы каждый раз заново, без общей request specification. Из-за этого в текущем виде сложно централизованно добавить общие headers, logging или конфигурацию.
- **Medium**: `deleteUser()` ничего не возвращает. По этому контракту нельзя напрямую проверить, что удаление прошло успешно по статус-коду или телу ответа.
- **Low**: В методах нет явного контракта по ожидаемым статусам или валидации ответа. Для тестового API-слоя это делает отладку менее удобной.

## `BaseTest.java`

- **High**: `driver` создаётся вручную в `@BeforeEach`, но `tearDown()` не защищён от случая, когда `setUp()` упадёт до инициализации `driver`. В таком сценарии `driver.quit()` сам станет дополнительной ошибкой.
- **High**: `implicitlyWait(Duration.ofSeconds(10))` в базовом классе делает поведение UI-тестов менее предсказуемым, особенно если позже где-то появятся explicit waits.
- **High**: Путь до `chromedriver` захардкожен через `System.setProperty("webdriver.chrome.driver", "/usr/local/bin/chromedriver")`. Это плохо переносится между локальной машиной и CI.
- **High**: `apiClient` создаётся через `UserApiClient.getInstance("http://localhost:8080")`, то есть URL окружения тоже захардкожен на уровне тестовой базы.
- **Low**: `@ExtendWith(SeleniumExtension.class)` рядом с ручным созданием `ChromeDriver` выглядит как потенциально избыточная связка. По фрагменту нельзя доказать, что это ошибка, но как минимум здесь неочевидно разделение ответственности.

## Ограничения и assumptions

Я оценивал только показанный фрагмент. Я не делаю выводов о наличии Page Object, внешней конфигурации, CI-параллелизма или helper-слоёв за пределами этих двух файлов.

## Рекомендуемые следующие шаги

1. Убрать singleton из `UserApiClient` и сделать его обычным экземпляром или фабрикой.
2. Вынести `baseUrl`, путь до драйвера и другие параметры окружения из кода в конфиг.
3. Убрать `implicit wait` из базового слоя и определить явную wait strategy на уровне тестов.
4. Сделать `tearDown()` null-safe.
5. После этого уже смотреть, как лучше стандартизировать API-спецификацию и жизненный цикл драйвера.

### Ваша оценка ответа

Ответ нормальный: он держится за то, что реально видно в коде, и не делает вид, что знает весь проект. Для такого фрагмента это правильный подход.

Я бы только усилил два места. Во-первых, в `BaseTest` проблема не только в переносимости, но и в том, что там смешано сразу несколько ответственностей. Во-вторых, про `deleteUser()` стоило чуть жёстче проговорить, что `void`-контракт прямо мешает проверять удаление.

## Промпт 2

Собери итоговый code review в более финальном формате для сдачи:

- сохрани severity
- сгруппируй замечания по темам `Корректность`, `Надёжность`, `Масштабируемость`
- добавь короткое объяснение, почему эти проблемы важны именно для QA Automation framework
- заверши блоком `Что исправлять первым`

Не переписывай замечания в слишком общем стиле: важна конкретика по этим двум классам.

### Ответ агента

## Корректность

- **High**: `UserApiClient.getInstance(String baseUrl)` сохраняет первый переданный `baseUrl` и игнорирует последующие. Это может привести к запросам не в то окружение, если тесты используют разные конфигурации.
- **Medium**: `deleteUser()` не возвращает `Response`, поэтому тесты не могут напрямую проверить результат удаления.
- **Medium**: Поле `timeout` существует, но фактически не используется. Код создаёт ложное ожидание, что timeout уже управляется.

## Надёжность

- **High**: `implicitlyWait(Duration.ofSeconds(10))` в базовом классе ухудшает предсказуемость UI-тестов и делает взаимодействие с explicit waits менее прозрачным.
- **Medium**: `tearDown()` не защищён от ситуации, когда `driver` не был успешно создан. В этом случае вторичная ошибка может скрыть первичную причину падения.
- **Medium**: Захардкоженный путь до `chromedriver` делает запуск хрупким и плохо переносимым между локальной средой и CI.
- **Medium**: Захардкоженный `baseUrl` в `UserApiClient.getInstance("http://localhost:8080")` делает фреймворк менее гибким для разных окружений.

## Масштабируемость

- **High**: Singleton `UserApiClient` создаёт shared state, который опасен для параллельного запуска.
- **High**: `BaseTest` вручную создаёт `ChromeDriver`, но не задаёт архитектуру `driver lifecycle` для `per-test` или `per-thread` сценариев.
- **Medium**: Повторная сборка REST-запросов без общей `RequestSpecification` усложнит масштабирование API-слоя, когда появятся общие headers, auth, logging и timeout-конфигурация.
- **Low**: Сочетание `@ExtendWith(SeleniumExtension.class)` и ручного создания `ChromeDriver` выглядит как потенциальное дублирование ответственности, хотя по фрагменту нельзя утверждать это наверняка.

## Почему это важно для QA Automation framework

Эти проблемы влияют не только на стиль кода, но и на стабильность тестов в CI, воспроизводимость результатов и удобство поддержки. Для автотестов хрупкий базовый слой быстро превращается во флейки, долгий дебаг и дорогие правки при смене окружения.

## Что исправлять первым

1. Убрать singleton и shared state из API-клиента.
2. Вынести конфигурацию окружения, включая `baseUrl` и путь до драйвера, из кода.
3. Убрать implicit wait из `BaseTest` и зафиксировать явную wait strategy.
4. Сделать `tearDown()` null-safe.
5. Затем стандартизировать `RequestSpecification` и `driver lifecycle`.

### Ваша оценка ответа

Вторая итерация выглядит лучше как финальная версия: она собраннее и понятнее читается.

Из того, что я бы ещё поправил, только формулировку про `SeleniumExtension`: по этому фрагменту это скорее спорное место, чем явный баг. В остальном такую версию уже можно брать в сдачу.
