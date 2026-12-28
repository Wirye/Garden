package com.example.garden.repository.skipMarks

/**
 * Ищет опенинг и эндинг в самом видео. Сюда подключается ИИ: достаточно передать свою реализацию
 * в SkipMarksRepositoryImpl (см. App.skipMarksRepository), остальное уже работает.
 */
fun interface SkipMarksDetector {
    /**
     * Вызывается в фоне, для каждого файла один раз: ответ запоминается.
     *
     * @param path путь ("/...") или uri ("content://...") локального видео
     * @return что нашлось; пустой [SkipMarks], если пропускать нечего
     * @throws Exception если проверить не вышло: тогда файл проверят снова, когда его откроют в следующий раз
     */
    suspend fun detect(path: String): SkipMarks
}
