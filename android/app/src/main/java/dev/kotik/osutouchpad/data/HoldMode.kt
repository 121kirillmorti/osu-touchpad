package dev.kotik.osutouchpad.data

/**
 * Как фиксировать клавишу «на удержание».
 *
 * Off       — клавиша зажата только пока палец на кнопке (обычный тап).
 * Swipe     — потяни палец вниз по кнопке: клавиша залипнет, тап отпустит.
 * LongPress — подержи палец 0.4 с: клавиша залипнет, тап отпустит.
 */
enum class HoldMode(val label: String, val hint: String) {
    Off("Выкл", "Клавиша держится, только пока палец на кнопке"),
    Swipe("Свайп", "Потяни палец вниз — клавиша зафиксируется, тап отпустит"),
    LongPress("Долгое", "Подержи 0.4 с — клавиша зафиксируется, тап отпустит");

    companion object {
        fun from(value: String?): HoldMode = entries.firstOrNull { it.name == value } ?: Swipe
    }
}
