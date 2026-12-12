package kz.example.splitbill.model

/** Input rules for sign-in, registration and the profile. Each function returns an error text or null. */
object AuthValidator {
    const val MIN_PASSWORD = 8
    const val MAX_NAME = 30
    private val emailPattern = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]{2,}$""")

    fun name(value: String): String? = when {
        value.isBlank() -> "Введите имя"
        value.trim().length > MAX_NAME -> "Не длиннее $MAX_NAME символов"
        else -> null
    }

    fun email(value: String): String? = when {
        value.isBlank() -> "Введите email"
        !emailPattern.matches(value.trim()) -> "Неверный формат email"
        else -> null
    }

    fun newPassword(value: String): String? = when {
        value.isEmpty() -> "Введите пароль"
        value.length < MIN_PASSWORD -> "Минимум $MIN_PASSWORD символов"
        value.none(Char::isLetter) || value.none(Char::isDigit) -> "Нужны и буквы, и цифры"
        else -> null
    }

    /** On sign-in only presence is checked: the server decides whether the password is right. */
    fun existingPassword(value: String): String? = if (value.isEmpty()) "Введите пароль" else null

    fun confirmation(password: String, repeated: String): String? = when {
        repeated.isEmpty() -> "Повторите пароль"
        repeated != password -> "Пароли не совпадают"
        else -> null
    }
}
