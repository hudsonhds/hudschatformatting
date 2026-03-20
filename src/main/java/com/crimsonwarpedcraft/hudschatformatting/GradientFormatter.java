package com.crimsonwarpedcraft.hudschatformatting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Applies configurable gradients using the &amp;G{id} or &amp;Gid syntax.
 */
final class GradientFormatter {

  private static final String GRADIENTS_ENABLED_PATH = "chat.gradients.enabled";
  private static final String GRADIENTS_CYCLE_LENGTH_PATH = "chat.gradients.cycle-length";
  private static final String GRADIENTS_PRESETS_PATH = "chat.gradients.presets";
  private static final int DEFAULT_CYCLE_LENGTH = 12;
  private static final String LEGACY_CODES = "0123456789abcdefklmnorx";

  private static final Map<String, String> NAMED_COLORS = createNamedColors();
  private static final List<String> DEFAULT_COLOR_SUGGESTIONS = List.of(
      "green",
      "purple",
      "blue",
      "red",
      "aqua",
      "gold",
      "orange",
      "pink",
      "#00FF66",
      "#7A5CFF");

  private GradientFormatter() {}

  static String apply(final String input, final FileConfiguration config) {
    if (input == null || input.isEmpty()) {
      return input;
    }
    if (!config.getBoolean(GRADIENTS_ENABLED_PATH, true)) {
      return input;
    }

    final Map<String, List<ColorStop>> presets = getConfiguredGradients(config);
    if (presets.isEmpty()) {
      return input;
    }
    final int cycleLength = Math.max(2, config.getInt(GRADIENTS_CYCLE_LENGTH_PATH,
        DEFAULT_CYCLE_LENGTH));

    final StringBuilder output = new StringBuilder(input.length() + 32);
    int index = 0;
    while (index < input.length()) {
      if (!isGradientMarker(input, index)) {
        output.append(input.charAt(index));
        index++;
        continue;
      }

      final ParsedGradientId parsed = parseGradientId(input, index + 2, presets.keySet());
      if (parsed == null) {
        output.append(input.charAt(index));
        index++;
        continue;
      }

      final List<ColorStop> gradient = presets.get(parsed.id().toLowerCase(Locale.ENGLISH));
      if (gradient == null || gradient.size() < 2) {
        output.append(input.charAt(index));
        index++;
        continue;
      }

      final int resetIndex = findResetCode(input, parsed.nextIndex());
      final String segment = resetIndex >= 0
          ? input.substring(parsed.nextIndex(), resetIndex)
          : input.substring(parsed.nextIndex());
      output.append(applyGradient(segment, gradient, cycleLength));

      if (resetIndex >= 0) {
        output.append("&r");
        index = resetIndex + 2;
      } else {
        index = input.length();
      }
    }
    return output.toString();
  }

  static String normalizeColorToken(final String token) {
    if (token == null) {
      return null;
    }

    String normalized = token.trim().toLowerCase(Locale.ENGLISH);
    if (normalized.isEmpty()) {
      return null;
    }

    if (normalized.startsWith("#")) {
      normalized = normalized.substring(1);
    }
    if (normalized.matches("[0-9a-f]{6}")) {
      return "#" + normalized.toUpperCase(Locale.ENGLISH);
    }

    normalized = normalized.replace('-', '_').replace(' ', '_');
    return NAMED_COLORS.get(normalized);
  }

  static List<String> colorSuggestions() {
    return DEFAULT_COLOR_SUGGESTIONS;
  }

  static List<String> getGradientIds(final FileConfiguration config) {
    final ConfigurationSection section = config.getConfigurationSection(GRADIENTS_PRESETS_PATH);
    if (section == null) {
      return Collections.emptyList();
    }

    final List<String> ids = new ArrayList<>(section.getKeys(false));
    ids.sort(String::compareToIgnoreCase);
    return ids;
  }

  private static Map<String, String> createNamedColors() {
    final Map<String, String> colors = new LinkedHashMap<>();
    colors.put("black", "#000000");
    colors.put("white", "#FFFFFF");
    colors.put("gray", "#808080");
    colors.put("grey", "#808080");
    colors.put("silver", "#C0C0C0");
    colors.put("red", "#FF5555");
    colors.put("dark_red", "#AA0000");
    colors.put("green", "#55FF55");
    colors.put("dark_green", "#00AA00");
    colors.put("lime", "#55FF55");
    colors.put("blue", "#5555FF");
    colors.put("dark_blue", "#0000AA");
    colors.put("aqua", "#55FFFF");
    colors.put("cyan", "#55FFFF");
    colors.put("dark_aqua", "#00AAAA");
    colors.put("yellow", "#FFFF55");
    colors.put("gold", "#FFAA00");
    colors.put("orange", "#FF8800");
    colors.put("pink", "#FF77FF");
    colors.put("purple", "#AA00AA");
    colors.put("magenta", "#FF55FF");
    return Collections.unmodifiableMap(colors);
  }

  private static Map<String, List<ColorStop>> getConfiguredGradients(
      final FileConfiguration config) {
    final ConfigurationSection section = config.getConfigurationSection(GRADIENTS_PRESETS_PATH);
    if (section == null) {
      return Collections.emptyMap();
    }

    final Map<String, List<ColorStop>> gradients = new LinkedHashMap<>();
    for (final String rawId : section.getKeys(false)) {
      if (rawId == null || rawId.isBlank()) {
        continue;
      }
      final String id = rawId.toLowerCase(Locale.ENGLISH);
      final List<String> rawColors = getConfiguredColorList(section, rawId);
      final List<ColorStop> parsed = new ArrayList<>();
      for (final String rawColor : rawColors) {
        final String normalized = normalizeColorToken(rawColor);
        if (normalized == null) {
          continue;
        }
        parsed.add(parseHexColor(normalized));
      }
      if (parsed.size() >= 2) {
        gradients.put(id, parsed);
      }
    }
    return gradients;
  }

  private static List<String> getConfiguredColorList(
      final ConfigurationSection section, final String key) {
    final Object raw = section.get(key);
    if (raw instanceof List<?> list) {
      final List<String> colors = new ArrayList<>();
      for (final Object value : list) {
        if (value == null) {
          continue;
        }
        colors.add(value.toString());
      }
      return colors;
    }
    if (raw instanceof String string) {
      return List.of(string);
    }
    return Collections.emptyList();
  }

  private static ColorStop parseHexColor(final String hexColor) {
    final int value = Integer.parseInt(hexColor.substring(1), 16);
    final int red = (value >> 16) & 255;
    final int green = (value >> 8) & 255;
    final int blue = value & 255;
    return new ColorStop(red, green, blue);
  }

  private static boolean isGradientMarker(final String input, final int index) {
    return index + 1 < input.length()
        && input.charAt(index) == '&'
        && Character.toLowerCase(input.charAt(index + 1)) == 'g';
  }

  private static ParsedGradientId parseGradientId(
      final String input, final int start, final Set<String> configuredIds) {
    if (start >= input.length() || configuredIds.isEmpty()) {
      return null;
    }

    if (input.charAt(start) == '{') {
      final int close = input.indexOf('}', start + 1);
      if (close <= start + 1) {
        return null;
      }
      final String id = input.substring(start + 1, close).trim().toLowerCase(Locale.ENGLISH);
      if (id.isEmpty() || !configuredIds.contains(id)) {
        return null;
      }
      return new ParsedGradientId(id, close + 1);
    }

    String bestMatch = null;
    int bestLength = -1;
    for (final String configuredId : configuredIds) {
      if (configuredId.isEmpty()) {
        continue;
      }
      if (!input.regionMatches(true, start, configuredId, 0, configuredId.length())) {
        continue;
      }
      if (configuredId.length() > bestLength) {
        bestLength = configuredId.length();
        bestMatch = configuredId;
      }
    }
    if (bestMatch == null) {
      return null;
    }
    return new ParsedGradientId(bestMatch, start + bestMatch.length());
  }

  private static int findResetCode(final String input, final int start) {
    for (int i = Math.max(0, start); i + 1 < input.length(); i++) {
      if (input.charAt(i) == '&' && Character.toLowerCase(input.charAt(i + 1)) == 'r') {
        return i;
      }
    }
    return -1;
  }

  private static String applyGradient(
      final String segment, final List<ColorStop> gradient, final int cycleLength) {
    if (segment.isEmpty()) {
      return segment;
    }

    final StringBuilder output = new StringBuilder(segment.length() * 14);
    int visibleIndex = 0;
    for (int i = 0; i < segment.length(); i++) {
      final char current = segment.charAt(i);
      if (current == '&' && i + 1 < segment.length() && isLegacyCode(segment.charAt(i + 1))) {
        output.append('&').append(segment.charAt(i + 1));
        i++;
        continue;
      }

      appendHexColorCode(output, colorAt(gradient, visibleIndex, cycleLength));
      output.append(current);
      visibleIndex++;
    }
    return output.toString();
  }

  private static boolean isLegacyCode(final char code) {
    return LEGACY_CODES.indexOf(Character.toLowerCase(code)) >= 0;
  }

  private static ColorStop colorAt(
      final List<ColorStop> gradient, final int index, final int cycleLength) {
    final double progress = (index % cycleLength) / (double) cycleLength;
    final int segments = gradient.size();
    final double scaled = progress * segments;
    final int segmentIndex = (int) Math.floor(scaled);
    final double localProgress = scaled - segmentIndex;

    final ColorStop from = gradient.get(segmentIndex % segments);
    final ColorStop to = gradient.get((segmentIndex + 1) % segments);
    final int red = interpolate(from.red(), to.red(), localProgress);
    final int green = interpolate(from.green(), to.green(), localProgress);
    final int blue = interpolate(from.blue(), to.blue(), localProgress);
    return new ColorStop(red, green, blue);
  }

  private static int interpolate(final int from, final int to, final double progress) {
    return (int) Math.round(from + ((to - from) * progress));
  }

  private static void appendHexColorCode(final StringBuilder output, final ColorStop color) {
    final String hex = String.format(
        Locale.ENGLISH, "%02X%02X%02X", color.red(), color.green(), color.blue());
    output.append("&x");
    for (int i = 0; i < hex.length(); i++) {
      output.append('&').append(hex.charAt(i));
    }
  }

  private record ColorStop(int red, int green, int blue) {}

  private record ParsedGradientId(String id, int nextIndex) {}
}
