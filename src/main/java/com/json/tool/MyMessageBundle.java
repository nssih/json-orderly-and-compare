package com.json.tool;

import com.intellij.DynamicBundle;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.PropertyKey;

import java.util.function.Supplier;

public final class MyMessageBundle {
    private static final String BUNDLE = "messages.MyMessageBundle";
    private static final DynamicBundle INSTANCE = new DynamicBundle(MyMessageBundle.class, BUNDLE);

    private MyMessageBundle() {
    }

    public static @Nls @NotNull String message(@PropertyKey(resourceBundle = BUNDLE) @NotNull String key, @NotNull Object @NotNull ... params) {
        return INSTANCE.getMessage(key, params);
    }

    public static @NotNull Supplier<@Nls String> lazyMessage(@PropertyKey(resourceBundle = BUNDLE) @NotNull String key, @NotNull Object @NotNull ... params) {
        return INSTANCE.getLazyMessage(key, params);
    }
}