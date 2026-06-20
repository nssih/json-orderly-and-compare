package com.json.tool.util;

import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.Nullable;

public class NotificationHelper {

    private static final String GROUP_ID = "JsonCompare";

    public static void info(@Nullable Project project, String content) {
        notify(project, content, NotificationType.INFORMATION);
    }

    public static void warn(@Nullable Project project, String content) {
        notify(project, content, NotificationType.WARNING);
    }

    public static void error(@Nullable Project project, String content) {
        notify(project, content, NotificationType.ERROR);
    }

    private static void notify(@Nullable Project project, String content, NotificationType type) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup(GROUP_ID)
                .createNotification(content, type)
                .notify(project);
    }
}
