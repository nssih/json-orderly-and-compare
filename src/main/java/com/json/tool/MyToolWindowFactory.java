package com.json.tool;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import com.json.tool.ui.JsonComparePanel;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;

public class MyToolWindowFactory implements ToolWindowFactory {

    @Override
    public boolean shouldBeAvailable(@NotNull Project project) {
        return true;
    }

    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        JsonComparePanel panel = new JsonComparePanel(project);
        Content content = ContentFactory.getInstance().createContent(panel, null, false);
        toolWindow.getContentManager().addContent(content);
        toolWindow.setShowStripeButton(true);

        SwingUtilities.invokeLater(() -> panel.focusJsonInput1());
    }

    public static class HideOnStartup implements StartupActivity.DumbAware {
        @Override
        public void runActivity(@NotNull Project project) {
            SwingUtilities.invokeLater(() -> {
                ToolWindow tw = ToolWindowManager.getInstance(project).getToolWindow("MyToolWindow");
                if (tw != null && tw.isVisible()) {
                    tw.hide();
                }
            });
        }
    }
}
