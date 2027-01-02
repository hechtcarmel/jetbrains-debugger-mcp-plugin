package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.startup

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.McpConstants
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.server.McpServerService
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.settings.McpSettings
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.util.IdeProductInfo
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.wm.ToolWindowManager
import org.jetbrains.annotations.TestOnly
import java.util.concurrent.atomic.AtomicBoolean

class McpServerStartupActivity : ProjectActivity {

    companion object {
        private val LOG = logger<McpServerStartupActivity>()

        /**
         * The activity runs once per opened project, but the "Server started" balloon is
         * application-scoped news: showing it again on every project open is pure noise.
         * Guarded per application session (the flag resets with the plugin classloader).
         */
        private val serverStartedBalloonShown = AtomicBoolean(false)

        fun shouldShowServerStartedBalloon(): Boolean =
            serverStartedBalloonShown.compareAndSet(false, true)

        @TestOnly
        fun resetServerStartedBalloonForTests() {
            serverStartedBalloonShown.set(false)
        }
    }

    override suspend fun execute(project: Project) {
        LOG.info("MCP Server startup activity executing for project: ${project.name}")

        try {
            // Claim the one-time v2 migration notice, including the no-notice decision.
            val settings = McpSettings.getInstance()
            val migrationNotificationShown = settings.consumeV2MigrationNotification()
            if (migrationNotificationShown) {
                showMigrationNotification(project)
            }

            // Start the MCP server. The service constructor deliberately does not bind the
            // socket (the tool window may construct the service on the EDT); this activity is
            // the single place that requests the actual start.
            val mcpService = McpServerService.getInstance()
            mcpService.ensureStarted()
            val serverUrl = mcpService.getServerUrl()
            val serverError = mcpService.getServerError()

            if (serverError != null) {
                // Server failed to start (e.g., port in use)
                LOG.warn("MCP Server failed to start: ${serverError.message}")
                // Notification is already shown by McpServerService
            } else if (serverUrl != null) {
                LOG.info("MCP Server available at: $serverUrl")

                // Show the balloon at most once per application session, and not on the
                // project open that already showed the migration notification
                if (!migrationNotificationShown && shouldShowServerStartedBalloon()) {
                    NotificationGroupManager.getInstance()
                        .getNotificationGroup(McpConstants.NOTIFICATION_GROUP_ID)
                        .createNotification(
                            McpConstants.PLUGIN_NAME,
                            "Server started at $serverUrl",
                            NotificationType.INFORMATION
                        )
                        .notify(project)
                }
            }

        } catch (e: Exception) {
            LOG.error("Failed to start MCP Server", e)

            NotificationGroupManager.getInstance()
                .getNotificationGroup(McpConstants.NOTIFICATION_GROUP_ID)
                .createNotification(
                    McpConstants.PLUGIN_NAME,
                    "Error: ${e.message ?: "Unknown error"}",
                    NotificationType.ERROR
                )
                .notify(project)
        }
    }

    /**
     * Shows a notification to users upgrading from v1.x about the breaking changes.
     */
    private fun showMigrationNotification(project: Project) {
        val serverName = IdeProductInfo.getServerName()
        val port = McpSettings.getInstance().serverPort

        NotificationGroupManager.getInstance()
            .getNotificationGroup(McpConstants.NOTIFICATION_GROUP_ID)
            .createNotification(
                "MCP Server v2.0 - Reinstall Required",
                """
                    The server URL has changed. Please reinstall using the <b>"Install on Coding Agents"</b> button in the Debugger MCP Server tool window.
                    <br><br>
                    <b>New server name:</b> <code>$serverName</code><br>
                    <b>New port:</b> <code>$port</code>
                """.trimIndent(),
                NotificationType.WARNING
            )
            .addAction(object : NotificationAction("Open Tool Window") {
                override fun actionPerformed(e: AnActionEvent, notification: Notification) {
                    ToolWindowManager.getInstance(project)
                        .getToolWindow(McpConstants.TOOL_WINDOW_ID)
                        ?.show()
                    notification.expire()
                }
            })
            .notify(project)
    }
}
