import com.codeborne.selenide.Condition;
import com.codeborne.selenide.ElementsCollection;
import com.codeborne.selenide.Selenide;
import com.codeborne.selenide.SelenideElement;
import com.codeborne.selenide.WebDriverRunner;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.restassured.response.Response;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.WebDriver;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static com.codeborne.selenide.CollectionCondition.sizeGreaterThan;
import static com.codeborne.selenide.Selenide.$$x;
import static com.codeborne.selenide.Selenide.open;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class UserFlowTest extends BaseTest {

    private static final Duration UI_TIMEOUT = Duration.ofSeconds(20);
    private static final Duration UI_POLL_INTERVAL = Duration.ofMillis(500);
    private static final String APP_BASE_URL = System.getProperty("app.base.url", "http://localhost:8080");

    @Test
    @Description("Create a user via API, verify it appears on /admin/users, delete it via API and verify it disappears from the page")
    void userShouldAppearAndDisappearOnAdminUsersPageAfterApiCreateAndDelete() {
        UserData userData = UserData.random();
        AdminUsersPage adminUsersPage = new AdminUsersPage(driver, APP_BASE_URL);

        String userId = null;
        try {
            userId = Allure.step("Create a new user via API", () -> createUser(userData));

            Allure.step("Open /admin/users in browser", adminUsersPage::open);
            Allure.step("Verify that the created user appears on the page", () ->
                adminUsersPage.waitUntilUserAppears(userData.email())
            );

            String createdUserId = userId;
            Allure.step("Delete the user via API", () -> deleteUser(createdUserId));
            userId = null;

            Allure.step("Verify that the deleted user disappears from the page", () ->
                adminUsersPage.waitUntilUserDisappears(userData.email())
            );
        } finally {
            if (userId != null) {
                try {
                    String userIdForCleanup = userId;
                    Allure.step("Cleanup: delete created user if the scenario failed before deletion", () ->
                        deleteUser(userIdForCleanup)
                    );
                } catch (Exception ignored) {
                    // Cleanup must not hide the original failure.
                }
            }
        }
    }

    private String createUser(UserData userData) {
        Response createResponse = apiClient.createUser(userData.toPayload());
        assertEquals(201, createResponse.statusCode(), "User should be created successfully via API");

        String userId = createResponse.jsonPath().getString("id");
        assertNotNull(userId, "Create user response should contain created user id");

        Response existingUserResponse = apiClient.getUserById(userId);
        assertEquals(200, existingUserResponse.statusCode(), "Created user should be available via API");
        return userId;
    }

    private void deleteUser(String userId) {
        Response deleteResponse = apiClient.deleteUser(userId);
        assertEquals(204, deleteResponse.statusCode(), "User should be deleted successfully via API");

        Response deletedUserResponse = apiClient.getUserById(userId);
        assertEquals(404, deletedUserResponse.statusCode(), "Deleted user should not be available via API");
    }

    private static final class AdminUsersPage {
        private static final String RELATIVE_URL = "/admin/users";
        private static final String USER_ROWS_XPATH = "//*[self::tr or self::li or self::div][.//*[contains(normalize-space(.), '@')] or contains(normalize-space(.), '@')]";

        private final String pageUrl;

        private AdminUsersPage(WebDriver driver, String appBaseUrl) {
            WebDriverRunner.setWebDriver(driver);
            this.pageUrl = appBaseUrl + RELATIVE_URL;
        }

        private void open() {
            open(pageUrl);
            userRows().shouldHave(sizeGreaterThan(0));
        }

        private void waitUntilUserAppears(String email) {
            Awaitility.await("User should appear on /admin/users")
                .atMost(UI_TIMEOUT)
                .pollInterval(UI_POLL_INTERVAL)
                .ignoreExceptions()
                .until(() -> userEmailCell(email).isDisplayed());
        }

        private void waitUntilUserDisappears(String email) {
            Awaitility.await("User should disappear from /admin/users")
                .atMost(UI_TIMEOUT)
                .pollInterval(UI_POLL_INTERVAL)
                .ignoreExceptions()
                .until(() -> !userEmailCell(email).exists());
        }

        private UserEmailCell userEmailCell(String email) {
            return new UserEmailCell(email);
        }

        private ElementsCollection userRows() {
            return $$x(USER_ROWS_XPATH);
        }
    }

    private static final class UserEmailCell {
        private final String email;

        private UserEmailCell(String email) {
            this.email = email;
        }

        private boolean exists() {
            Selenide.refresh();
            return element().exists();
        }

        private boolean isDisplayed() {
            Selenide.refresh();
            element().shouldBe(Condition.visible);
            return true;
        }

        private SelenideElement element() {
            return $$x("//*[normalize-space(.)=" + toXPathLiteral(email) + "]").first();
        }
    }

    private static final class UserData {
        private final String email;
        private final String firstName;
        private final String lastName;

        private UserData(String email, String firstName, String lastName) {
            this.email = email;
            this.firstName = firstName;
            this.lastName = lastName;
        }

        private static UserData random() {
            String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            return new UserData(
                "qa-user-" + suffix + "@example.com",
                "QA",
                "Automation" + suffix
            );
        }

        private String email() {
            return email;
        }

        private Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("email", email);
            payload.put("firstName", firstName);
            payload.put("lastName", lastName);
            return payload;
        }
    }

    private static String toXPathLiteral(String value) {
        if (!value.contains("'")) {
            return "'" + value + "'";
        }

        if (!value.contains("\"")) {
            return "\"" + value + "\"";
        }

        StringBuilder builder = new StringBuilder("concat(");
        char[] characters = value.toCharArray();
        for (int index = 0; index < characters.length; index++) {
            char current = characters[index];
            if (index > 0) {
                builder.append(", ");
            }
            if (current == '\'') {
                builder.append('"').append(current).append('"');
            } else {
                builder.append('\'').append(current).append('\'');
            }
        }
        builder.append(')');
        return builder.toString();
    }
}