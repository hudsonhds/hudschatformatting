package com.crimsonwarpedcraft.hudschatformatting;

import dev.faststats.bukkit.BukkitMetrics;
import dev.faststats.core.data.Metric;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Handles FastStats lifecycle and metric registration.
 */
final class FastStatsManager {

  private static final int FASTSTATS_MIN_JAVA_VERSION = 17;
  private static final String TOKEN_PATTERN = "[a-z0-9]{32}";
  private static final String METRICS_ENABLED_PATH = "metrics.faststats.enabled";
  private static final String FASTSTATS_TOKEN = "";

  private final HudsChatFormattingPlugin plugin;
  private final boolean speakCommandAvailable;
  private BukkitMetrics metrics;
  private boolean warningLogged;

  FastStatsManager(final HudsChatFormattingPlugin plugin) {
    this.plugin = plugin;
    this.speakCommandAvailable = plugin.getCommand("speak") != null;
  }

  void initialize() {
    if (this.metrics != null) {
      return;
    }

    final FileConfiguration config = this.plugin.getConfig();
    if (!config.getBoolean(METRICS_ENABLED_PATH, true)) {
      return;
    }

    final String token = FASTSTATS_TOKEN.trim();
    if (token.isEmpty()) {
      return;
    }

    if (Runtime.version().feature() < FASTSTATS_MIN_JAVA_VERSION) {
      warnOnce("FastStats disabled: Java 17+ is required.");
      return;
    }
    if (!token.matches(TOKEN_PATTERN)) {
      warnOnce("FastStats disabled: token is invalid.");
      return;
    }

    try {
      this.metrics = BukkitMetrics.factory()
          .token(token)
          .addMetric(Metric.string("plugin_version", this::getPluginVersion))
          .addMetric(Metric.string("server_software", this::getServerSoftware))
          .addMetric(Metric.string("minecraft_version", this::getMinecraftVersion))
          .addMetric(Metric.string("java_version", this::getJavaVersion))
          .addMetric(Metric.bool("placeholderapi_hooked", this::isPlaceholderApiHooked))
          .addMetric(Metric.bool("chat_formatting_enabled", this::isChatFormattingEnabled))
          .addMetric(Metric.bool("chat_filter_enabled", this::isChatFilterEnabled))
          .addMetric(Metric.bool(
              "join_message_customization_enabled", this::isJoinMessageCustomizationEnabled))
          .addMetric(Metric.bool(
              "leave_message_customization_enabled", this::isLeaveMessageCustomizationEnabled))
          .addMetric(Metric.bool(
              "death_message_customization_enabled", this::isDeathMessageCustomizationEnabled))
          .addMetric(Metric.bool(
              "advancement_message_customization_enabled",
              this::isAdvancementMessageCustomizationEnabled))
          .addMetric(Metric.bool("speak_feature_enabled", this::isSpeakFeatureEnabled))
          .addMetric(Metric.bool(
              "permission_chat_color_enabled", this::isPermissionChatColorEnabled))
          .addMetric(Metric.bool(
              "permission_chat_format_enabled", this::isPermissionChatFormatEnabled))
          .addMetric(Metric.number("blocked_filter_words", this::getBlockedFilterWordCount))
          .addMetric(Metric.number("replacement_filter_rules", this::getReplacementFilterRuleCount))
          .addMetric(Metric.number("online_player_count", this::getOnlinePlayerCount))
          .addMetric(Metric.number("loaded_world_count", this::getLoadedWorldCount))
          .create(this.plugin);
      this.metrics.ready();
    } catch (Throwable ex) {
      this.metrics = null;
      warnOnce("FastStats disabled: initialization failed.");
    }
  }

  void shutdown() {
    if (this.metrics == null) {
      return;
    }

    try {
      this.metrics.shutdown();
    } catch (Throwable ex) {
      warnOnce("FastStats warning: shutdown failed.");
    } finally {
      this.metrics = null;
    }
  }

  private String getPluginVersion() {
    try {
      return this.plugin.getPluginMeta().getVersion();
    } catch (Throwable ex) {
      return this.plugin.getDescription().getVersion();
    }
  }

  private String getServerSoftware() {
    return this.plugin.getServer().getName();
  }

  private String getMinecraftVersion() {
    try {
      return this.plugin.getServer().getMinecraftVersion();
    } catch (Throwable ex) {
      final String bukkitVersion = this.plugin.getServer().getBukkitVersion();
      final int separator = bukkitVersion.indexOf('-');
      return separator < 0 ? bukkitVersion : bukkitVersion.substring(0, separator);
    }
  }

  private String getJavaVersion() {
    return System.getProperty("java.version", "unknown");
  }

  private Boolean isPlaceholderApiHooked() {
    return this.plugin.isPlaceholderApiEnabled();
  }

  private Boolean isChatFormattingEnabled() {
    final String format = this.plugin.getConfig().getString("chat.format");
    return format != null && !format.isBlank();
  }

  private Boolean isChatFilterEnabled() {
    return this.plugin.getConfig().getBoolean("chat.filter.enabled", true);
  }

  private Boolean isJoinMessageCustomizationEnabled() {
    return this.plugin.getConfig().getBoolean("messages.join.enabled", true);
  }

  private Boolean isLeaveMessageCustomizationEnabled() {
    return this.plugin.getConfig().getBoolean("messages.leave.enabled", true);
  }

  private Boolean isDeathMessageCustomizationEnabled() {
    return this.plugin.getConfig().getBoolean("messages.death.enabled", true);
  }

  private Boolean isAdvancementMessageCustomizationEnabled() {
    return this.plugin.getConfig().getBoolean("messages.advancement.enabled", true);
  }

  private Boolean isSpeakFeatureEnabled() {
    return this.speakCommandAvailable;
  }

  private Boolean isPermissionChatColorEnabled() {
    return isPermissionSettingEnabled(
        "permissions.chat-color", "hudschatformatting.chat.color");
  }

  private Boolean isPermissionChatFormatEnabled() {
    return isPermissionSettingEnabled(
        "permissions.chat-format", "hudschatformatting.chat.format");
  }

  private boolean isPermissionSettingEnabled(final String path, final String fallback) {
    final String configured = this.plugin.getConfig().getString(path);
    final String resolved = (configured == null || configured.isBlank()) ? fallback : configured;
    return !resolved.isBlank();
  }

  private Number getBlockedFilterWordCount() {
    return this.plugin.getConfig().getStringList("chat.filter.blocked-keywords").size();
  }

  private Number getReplacementFilterRuleCount() {
    final ConfigurationSection section = this.plugin.getConfig().getConfigurationSection(
        "chat.filter.replacements");
    if (section == null) {
      return 0;
    }
    return section.getKeys(false).size();
  }

  private Number getOnlinePlayerCount() {
    return this.plugin.getServer().getOnlinePlayers().size();
  }

  private Number getLoadedWorldCount() {
    return this.plugin.getServer().getWorlds().size();
  }

  private void warnOnce(final String message) {
    if (this.warningLogged) {
      return;
    }
    this.warningLogged = true;
    this.plugin.getLogger().warning(message);
  }
}
