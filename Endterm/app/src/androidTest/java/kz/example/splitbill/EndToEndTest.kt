package kz.example.splitbill

import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import kz.example.splitbill.notifications.DebtNotifier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * Walks through the app like a user: guest → registration → bill → debt → reminder → offline → sign-out → another account.
 * Screens, navigation, Room, WorkManager and notifications are real; only the servers are fake (see TestApp.kt).
 * Screenshots are saved to the external files directory of the app (docs/screenshots was made from them).
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class EndToEndTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val server get() = ((context.applicationContext as SplitBillApp).container as TestContainer).server
    private val notifications = context.getSystemService(NotificationManager::class.java)

    // ---- Helpers ----

    private fun waitFor(text: String) = rule.waitUntil("\"$text\" did not appear", 10_000) {
        rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    private fun button(text: String) = rule.onAllNodes(hasText(text, substring = true) and hasClickAction()).onFirst()
    private fun tap(text: String) { waitFor(text); button(text).performClick() }
    private fun tapIcon(description: String) = rule.onNodeWithContentDescription(description).performClick()
    private fun type(label: String, text: String) = rule.onNode(hasText(label) and hasSetTextAction()).performTextReplacement(text)
    private fun tab(name: String) = tap(name)

    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(600) // the end of animations and of the keyboard transition
        val file = File(context.getExternalFilesDir("screenshots"), "$name.png")
        file.outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun register(name: String, email: String) {
        tab("Профиль")
        tap("Создать аккаунт")
        waitFor("Повторите пароль")
        type("Имя", name)
        type("Email", email)
        type("Пароль", PASSWORD)
        type("Повторите пароль", PASSWORD)
        Espresso.closeSoftKeyboard()
        shot("register")
        button("Создать аккаунт").performScrollTo().performClick()
        waitFor("Пока нет счетов")
    }

    private fun signOut() {
        tab("Профиль")
        waitFor("Выйти из аккаунта")
        button("Выйти из аккаунта").performScrollTo().performClick()
        rule.onNode(hasText("Выйти") and hasClickAction()).performClick()
        waitFor("Быстрый расчёт")
    }

    private fun createBillWithDebt(title: String, friend: String, price: String) {
        tapIcon("Новый счёт")
        waitFor("Участники")
        type("Название", title)
        tap("Новый друг")
        type("Имя", friend)
        rule.onAllNodes(hasText("Сохранить") and hasClickAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performClick()
        waitFor("2 выбрано")
        Espresso.closeSoftKeyboard()
        shot("bill-editor")
        button("Создать счёт").performScrollTo().performClick()
        waitFor("Кто сколько платит")
        tapIcon("Добавить позицию")
        waitFor("Кто разделяет")
        type("Название", "Ужин")
        type("Цена, ₸", price)
        Espresso.closeSoftKeyboard()
        shot("item-editor")
        rule.onNode(hasText("Добавить") and hasClickAction()).performScrollTo().performClick()
        waitFor("осталось")
    }

    @Before fun prepare() {
        server.online = true
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
    }

    @After fun finish() = server.auth.signOut()

    // ---- Scenarios ----

    @Test fun a_guestCalculatesConvertsAndIsStoppedAtPrivateScreens() {
        waitFor("Быстрый расчёт")
        type("Общая сумма на всех, ₸", "12000")
        Espresso.closeSoftKeyboard()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("В валюту"))
        rule.onAllNodesWithText("6", substring = true).onFirst().assertIsDisplayed()
        tap("В валюту")
        waitFor("26,40 USD") // 12 000 + 10 % = 13 200 ₸ at 500 ₸ per dollar
        tapIcon("Назад")
        waitFor("Сохранять счета и долги")
        tap("Сохранять счета и долги")
        waitFor("Нужен аккаунт")
        tapIcon("Назад")
        tab("Счета")
        waitFor("Нужен аккаунт")
    }

    @Test fun b_userManagesBillsProfileRemindersAndAccountsAreIsolated() {
        // Wrong password first: an understandable error and no session.
        tab("Профиль")
        tap("Войти")
        type("Email", "aisultan@example.com")
        type("Пароль", "wrong-pass1")
        Espresso.closeSoftKeyboard()
        button("Войти").performClick()
        waitFor("Неверный email или пароль")
        shot("login-error")
        tapIcon("Назад")

        register("Айсултан", "aisultan@example.com")
        shot("bills-empty")
        createBillWithDebt("Ужин в кафе", "Дана", "12000")
        shot("bill-detail")

        // Balances and friends
        tapIcon("Назад")
        waitFor("Осталось вернуть")
        shot("bills")
        tab("Балансы")
        waitFor("Мой баланс")
        shot("balances")
        tab("Друзья")
        waitFor("всего потрачено")
        shot("friends")

        // Profile: remote data, editing
        tab("Профиль")
        waitFor("aisultan@example.com")
        tapIcon("Изменить имя")
        type("Имя", "Айсултан Х.")
        rule.onNode(hasText("Сохранить") and hasClickAction()).performClick()
        waitFor("Имя сохранено")
        shot("profile")

        // The worker sends a real notification with the numbers from the database.
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Имя сохранено").fetchSemanticsNodes().isEmpty() }
        notifications.cancelAll()
        button("Проверить долги сейчас").performScrollTo().performClick()
        waitFor("Уведомление отправлено")
        rule.waitUntil(5_000) { notifications.activeNotifications.isNotEmpty() }
        val posted = notifications.activeNotifications.single()
        assertEquals(DebtNotifier.CHANNEL_ID, posted.notification.channelId)
        val text = posted.notification.extras.getCharSequence("android.text").toString().replace(' ', ' ')
        assertEquals("1 невозвращённый долг на сумму 6 600 ₸", text)

        // A tap on it opens Balances.
        device.openNotification()
        val item = device.wait(Until.findObject(By.textContains("невозвращённый долг")), 5_000)
        assertNotNull("The notification is not in the shade", item)
        Thread.sleep(800)
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            File(context.getExternalFilesDir("screenshots"), "notification.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        item.click()
        waitFor("Мой баланс")

        // Offline: the cached profile stays, and local bills can still be changed.
        server.online = false
        tab("Профиль")
        waitFor("Показана сохранённая копия")
        waitFor("Айсултан Х.")
        shot("profile-offline")
        tab("Счета")
        tap("Ужин в кафе")
        waitFor("осталось")
        tap("Рассчитаться")
        waitFor("Кто кому должен")
        tap("Все вернули")
        waitFor("Все рассчитались")
        shot("settle")
        server.online = true
        tapIcon("Назад")
        waitFor("Кто сколько платит")

        // Trash and history
        tapIcon("Удалить счёт")
        tap("В корзину")
        waitFor("Пока нет счетов")
        tab("История")
        waitFor("перемещён в корзину")
        shot("history")
        tap("Корзина")
        waitFor("Восстановить")
        shot("trash")
        tap("Восстановить")
        waitFor("восстановлен")
        tab("Счета")
        waitFor("Ужин в кафе")

        // Another account on the same device sees nothing of this.
        signOut()
        assertTrue("The reminder must disappear after signing out", notifications.activeNotifications.isEmpty())
        tab("Счета")
        waitFor("Нужен аккаунт")
        register("Борис", "boris@example.com")
        rule.onAllNodesWithText("Ужин в кафе").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        tab("История")
        waitFor("История пуста")
        tab("Друзья")
        waitFor("Борис")
        assertTrue(rule.onAllNodesWithText("Дана").fetchSemanticsNodes().isEmpty())
        Espresso.pressBackUnconditionally() // back to the start tab, not to a screen of the first user
        waitFor("Пока нет счетов")

        // The first user returns and finds the bill.
        signOut()
        tab("Профиль")
        tap("Войти")
        type("Email", "aisultan@example.com")
        type("Пароль", PASSWORD)
        Espresso.closeSoftKeyboard()
        button("Войти").performClick()
        waitFor("Ужин в кафе")
    }

    @Test fun c_screenSurvivesRecreation() {
        register("Вера", "vera@example.com")
        tapIcon("Новый счёт")
        waitFor("Участники")
        type("Название", "Черновик")
        rule.activityRule.scenario.recreate() // the same as a rotation
        waitFor("Черновик")
    }

    private companion object {
        const val PASSWORD = "secret123"
    }
}
