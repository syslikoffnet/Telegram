package org.telegram.utils.glass.source;

import android.graphics.Canvas;

import androidx.annotation.NonNull;

public interface GlassSource {
    void draw(@NonNull Canvas canvas, float left, float top, float right, float bottom);

    default long getGenerationId() {
        return 0;
    }

    /**
     * Есть ли у источника уже захваченное содержимое. Пока его нет, drawable
     * не должен рисовать кадр: фон и жидкая линза по пустой сцене дают
     * тёмную вспышку на первом кадре (видно на тёмных обоях).
     */
    default boolean hasContent() {
        return true;
    }
}
